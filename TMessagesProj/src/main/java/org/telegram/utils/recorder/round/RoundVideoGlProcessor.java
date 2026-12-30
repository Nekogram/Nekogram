package org.telegram.utils.recorder.round;

import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.EGLExt;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLES30;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Size;
import android.view.Choreographer;
import android.view.Surface;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.tlgen.*;
import org.telegram.utils.roundvideo.RoundVideoDualLayout;
import org.telegram.utils.roundvideo.RoundVideoShapes;
import org.telegram.utils.roundvideo.RoundVideoTimeline;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;

final class RoundVideoGlProcessor {

    public interface FrameTimingListener {
        void onFrameSubmitted(long presentationTimeUs, long submittedNs);
    }

    interface ErrorListener {
        void onError(@NonNull Exception error);
    }

    /** A small copy of an encoded frame, delivered on the GL thread. */
    interface KeyframeListener {
        void onKeyframe(long presentationTimeUs, @NonNull Bitmap bitmap);
    }

    private static final long KEYFRAME_INTERVAL_NS = 250_000_000L;
    private volatile KeyframeListener keyframeListener;
    private int keyframeSize;
    private int keyframeTexture;
    private int keyframeFrameBuffer;
    private int keyframePixelBuffer;
    /** The readback without a pixel buffer: GLES30.glReadPixels into a buffer offset needs API 24. */
    private ByteBuffer keyframeBytes;
    private boolean keyframesUnavailable;
    private long lastKeyframeNs = Long.MIN_VALUE;
    private long pendingKeyframeUs = -1;
    private int keyframeCount;

    private static final int EGL_RECORDABLE_ANDROID = 0x3142;
    private static final boolean ENABLE_BLOCKING_GPU_TIMING = false;
    private static final int GPU_TIMING_SAMPLE_INTERVAL = 30;
    private static final int OUTPUT_SIZE_CHECK_INTERVAL = 60;
    private static final long FRAME_GAP_SIZE_CHECK_NS = 50_000_000L;
    private static final long SWITCH_FRAME_DELAY_MS = 33L;
    private static final long SWITCH_LIVE_FALLBACK_DELAY_MS = 70L;
    private static final float SWITCH_OVERDUE_BLUR_GROWTH = 0.35f;
    private static final int SWITCH_MIN_REVEAL_MS = 210;
    private static final int SWITCH_MAX_REVEAL_MS = 300;

    private static final int SWITCH_NONE = 0;
    private static final int SWITCH_BLUR_OLD = 1;
    private static final int SWITCH_WAIT_NEW = 2;
    private static final int SWITCH_CROSSFADE = 3;
    private static final int SWITCH_UNBLUR_NEW = 4;

    private Size inputSize;
    private Size primaryInputSize;
    private Size secondaryInputSize;
    private final Surface outputSurface;
    private final Surface previewOutputSurface;
    private final boolean dualInputEnabled;
    private final int outputSize;
    private final boolean compositionEnabled;
    private final RoundVideoDiagnostics diagnostics;
    private int sourceCropSize;
    private int primarySourceCropSize;
    private int secondarySourceCropSize;
    private boolean cameraTimestampRealtime;
    private boolean primaryTimestampRealtime;
    private boolean secondaryTimestampRealtime;
    private volatile long presentationTimeOriginNs;
    private volatile long presentationTimeLimitNs = Long.MAX_VALUE;
    private final FrameTimingListener frameTimingListener;
    private final ErrorListener errorListener;

    private HandlerThread thread;
    private Handler handler;
    private SurfaceTexture inputSurfaceTexture;
    private Surface cameraSurface;
    private SurfaceTexture secondaryInputSurfaceTexture;
    private Surface secondaryCameraSurface;

    private EGLDisplay eglDisplay = EGL14.EGL_NO_DISPLAY;
    private EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
    private EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;
    private EGLSurface previewEglSurface = EGL14.EGL_NO_SURFACE;

    private int textureId;
    private int secondaryTextureId;
    private volatile boolean secondaryInputActive;
    private int outputWidth;
    private int outputHeight;
    private int previewOutputWidth;
    private int previewOutputHeight;
    private final int[] eglSurfaceValue = new int[1];
    private final float[] textureMatrix = new float[16];
    private final float[] secondaryTextureMatrix = new float[16];
    private RoundVideoOverlayRenderer overlayRenderer;
    // dual camera: the other camera as a circle in the frame (shown and encoded), see RoundVideoPipRenderer
    private RoundVideoPipRenderer pipRenderer;
    private RoundVideoShapeRenderer shapeRenderer;
    // a switch the user asked for turns over (screen and file), see RoundVideoTurnRenderer
    private RoundVideoTurnRenderer turnRenderer;
    // the turn draws its own outline on screen: the view leaves it unclipped meanwhile, and GL cuts a moment longer
    private volatile long turnViewUntilNs, turnCutUntilNs;
    private static final long TURN_VIEW_TAIL_NS = 150_000_000L, TURN_CUT_TAIL_NS = 400_000_000L;
    private long liveFlipStartNs;
    private static final long PREVIEW_REVEAL_NS = 420_000_000L;
    private static final float PREVIEW_REVEAL_RADIUS_PX = 36f;
    /** -1: on the first preview frame; 0: off; else when it started. */
    private long previewRevealStartNs;
    private static final long STARTUP_BLACK_TIMEOUT_NS = 600_000_000L;
    private static final int STARTUP_BLACK_MAX_CHANNEL = 8;
    private long firstActiveFrameNs;
    private int startupBlackFrames;
    private long switchBlackSinceNs;

    /** A just-opened camera's first frames can be pure black: the recording starts at its first real picture. */
    private boolean isStartupBlackFrame(int cameraTexture, @NonNull float[] matrix) {
        final long now = SystemClock.elapsedRealtimeNanos();
        if (firstActiveFrameNs == 0L) firstActiveFrameNs = now;
        if (now - firstActiveFrameNs > STARTUP_BLACK_TIMEOUT_NS) return false;
        final boolean black = overlayRenderer.probeCameraFrameMax(cameraTexture, matrix) <= STARTUP_BLACK_MAX_CHANNEL;
        if (black) {
            startupBlackFrames++;
        } else if (startupBlackFrames > 0) {
            diagnostics.log("startup black frames skipped: count=" + startupBlackFrames
                    + ", elapsedMs=" + (now - firstActiveFrameNs) / 1_000_000f);
        }
        return black;
    }

    /** The first live frames on screen come into focus out of the placeholder's blur (not in the file). */
    void setPreviewReveal(boolean enabled) {
        previewRevealStartNs = enabled ? -1L : 0L;
    }
    private boolean liveFlipOldSecondary;
    private volatile float[] shapeRadii; // null: the circle
    private float[] uploadedRadii;
    private volatile boolean pipOn;
    private volatile float pipCx, pipCy, pipR, pipAlpha = 1f, pipSwap;
    private int gpuTimingFrame;
    private int outputSizeCheckFrame;
    private long lastFrameTime;
    private long firstCameraTimestamp = -1;
    private long firstPresentationTime;
    private long lastPresentationTime = -1;
    /** The encoder and the file count in microseconds: a smaller step gives two frames one time. */
    private static final long MIN_FRAME_STEP_NS = 1_000L;
    private boolean hasCameraFrame;
    private boolean hasNewCameraFrame;
    private boolean newCameraSessionReady;
    private int switchState;
    private long switchStageStartNs;
    private long cameraSwitchStartNs;
    private long switchCrossfadeDurationNs;
    private long switchUnblurDurationNs;
    private int switchExpectedWaitMs;
    private float switchOldBlurRadiusPx;
    private RoundVideoSession.CameraFacing switchFromFacing;
    private RoundVideoSession.CameraFacing switchToFacing;
    private int swapTimingFrames;
    private long swapTimingTotalNs;
    private long swapTimingMaxNs;
    private long inputFrames;
    private long primaryInputFrames;
    private boolean switchFlips;
    private volatile boolean flipArmed;

    /** Only a switch the user asked for flips: the camera applied at the open is a plain cut. */
    public void armFlip() {
        flipArmed = true;
        turnCutUntilNs = SystemClock.elapsedRealtimeNanos() + 3_000_000_000L; // (cut from the tap: the view may let go any time)
    }
    private long secondaryInputFrames;
    private long preOriginFrames;
    private long submittedFrames;
    private int syntheticFrames;
    private int largeFrameGaps;
    private long maximumFrameGapNs;
    private int gpuTimingSamples;
    private long gpuTimingTotalNs;
    private long gpuTimingMaxNs;
    private long glStartedNs;

    private volatile boolean started;
    /** Display rotation applied to the camera quad; see RoundVideoOverlayRenderer. */
    private volatile int displayRotation;
    private volatile boolean recordingStarted;
    private volatile Runnable firstFrameListener;
    private Runnable dualSwitchFrameListener;
    private boolean firstFrameReported;
    private volatile RuntimeException initializationError;

    private final Runnable switchFrameRunnable = this::drawSwitchFrame;

    RoundVideoGlProcessor(
            @NonNull Size inputSize,
            @NonNull Surface outputSurface,
            int outputSize,
            int sourceCropSize,
            boolean cameraTimestampRealtime,
            boolean compositionEnabled,
            @NonNull RoundVideoDiagnostics diagnostics,
            long presentationTimeOriginNs,
            @Nullable FrameTimingListener frameTimingListener,
            @Nullable ErrorListener errorListener
    ) {
        this(
                inputSize,
                outputSurface,
                null,
                false,
                outputSize,
                sourceCropSize,
                cameraTimestampRealtime,
                compositionEnabled,
                diagnostics,
                presentationTimeOriginNs,
                frameTimingListener,
                errorListener
        );
    }

    RoundVideoGlProcessor(
            @NonNull Size inputSize,
            @NonNull Surface outputSurface,
            @Nullable Surface previewOutputSurface,
            boolean dualInputEnabled,
            int outputSize,
            int sourceCropSize,
            boolean cameraTimestampRealtime,
            boolean compositionEnabled,
            @NonNull RoundVideoDiagnostics diagnostics,
            long presentationTimeOriginNs,
            @Nullable FrameTimingListener frameTimingListener,
            @Nullable ErrorListener errorListener
    ) {
        this.inputSize = inputSize;
        this.primaryInputSize = inputSize;
        this.secondaryInputSize = inputSize;
        this.outputSurface = outputSurface;
        this.previewOutputSurface = previewOutputSurface;
        this.dualInputEnabled = dualInputEnabled;
        this.outputSize = outputSize;
        this.sourceCropSize = sourceCropSize;
        this.primarySourceCropSize = sourceCropSize;
        this.secondarySourceCropSize = sourceCropSize;
        this.cameraTimestampRealtime = cameraTimestampRealtime;
        this.primaryTimestampRealtime = cameraTimestampRealtime;
        this.secondaryTimestampRealtime = cameraTimestampRealtime;
        this.compositionEnabled = compositionEnabled;
        this.diagnostics = diagnostics;
        outputWidth = outputSize;
        outputHeight = outputSize;
        this.presentationTimeOriginNs = presentationTimeOriginNs;
        this.recordingStarted = presentationTimeOriginNs != 0;
        this.frameTimingListener = frameTimingListener;
        this.errorListener = errorListener;
    }

    /**
     * The recording is as wide as the round and {@code frameHeight} tall, which packs both cameras when it is taller
     * than the round, and writes how it is shown, as {@code state} asks, into {@code log}. Before {@link #start()}.
     */
    void setDisplay(int frameHeight, @NonNull RoundVideoDisplayState state, @NonNull RoundVideoDisplayLog log, @NonNull Runnable syncFrameRequest) {
        outputWidth = outputSize;
        outputHeight = frameHeight;
        packable = frameHeight > outputSize;
        displayState = state;
        displayLog = log;
        this.syncFrameRequest = syncFrameRequest;
    }

    private RoundVideoDisplayState displayState;
    private RoundVideoDisplayLog displayLog;
    private Runnable syncFrameRequest;
    /** The frame has slots: one picture goes into the big one. */
    private boolean packable;
    private final ArrayList<TLGen_VideoMessageTrackEvent> displayEvents = new ArrayList<>();
    private final int[] slotRect = new int[3];
    private final FloatBuffer[] slotCoordinates = new FloatBuffer[2];
    private final int[] slotCoordinatesKey = new int[2];
    private long primaryLastFrameNs, secondaryLastFrameNs;
    private boolean displayStarted;
    /** Dual was on when the segment began: the window is already out, so the packing that follows the second
     *  camera's first frames is a cut, not the window rolling out. */
    private boolean packOnArrival;
    /** Both cameras are in the frame, input {@link #cameraA} as the metadata's primary track. */
    private boolean packed;
    private int cameraA;
    private int bigSlotInput;
    private boolean shownPip, shownSwapped, shownAtCorner;
    private int shownShape, shownCorner;
    private float movedX, movedY;
    private long lastMoveNs, unpackAtNs, swapSettledAtNs;

    private static final long CAMERA_STALL_NS = 500_000_000L;
    private static final long PIP_SETTLE_NS = RoundVideoTimeline.TRANSITION_MS * 1_000_000L;
    private static final long SWAP_SETTLE_NS = RoundVideoDualLayout.SWAP_DURATION_MS * 1_000_000L;
    private static final long MOVE_INTERVAL_NS = 100_000_000L;
    private static final float MOVE_STEP = 0.01f;

    /** Brings the frame's packing and the metadata to what the UI shows, for the frame at {@code presentationTime}. */
    private void updateDisplay(long presentationTime) {
        final RoundVideoDisplayState state = displayState;
        if (state == null || displayLog == null) {
            return;
        }
        final long now = SystemClock.elapsedRealtimeNanos();
        final int active = secondaryInputActive ? 1 : 0;
        final int layoutFlags = state.layout;
        final boolean stateDual = (layoutFlags & RoundVideoDisplayState.DUAL) != 0;
        final boolean stateSwapped = (layoutFlags & RoundVideoDisplayState.SWAPPED) != 0;
        final boolean capable = packable && dualInputEnabled && secondaryTextureId != 0
                && now - primaryLastFrameNs < CAMERA_STALL_NS && now - secondaryLastFrameNs < CAMERA_STALL_NS;
        final boolean dual = stateDual && capable;
        final boolean first = !displayStarted;
        displayStarted = true;
        if (first) {
            packOnArrival = stateDual;
        }
        boolean mapChanged = first;

        if (dual) {
            unpackAtNs = 0;
            if (!packed) {
                packed = true;
                cameraA = active;
                bigSlotInput = stateSwapped ? 1 - active : active;
                mapChanged = true;
            }
        } else if (packed) {
            if (!capable || unpackAtNs != 0 && presentationTime >= unpackAtNs) {
                packed = false;
                unpackAtNs = 0;
                mapChanged = true;
            } else if (unpackAtNs == 0) {
                unpackAtNs = presentationTime + Math.max(PIP_SETTLE_NS, SWAP_SETTLE_NS) + MOVE_INTERVAL_NS;
            }
        }
        final boolean swapped = packed && (stateSwapped ^ (active != cameraA));
        final int mainInput = swapped ? 1 - cameraA : cameraA;
        if (packed && bigSlotInput != mainInput && presentationTime >= swapSettledAtNs) {
            bigSlotInput = mainInput;
            mapChanged = true;
        }
        if (mapChanged) {
            emitDisplay(true, trackMap());
            if (!first && syncFrameRequest != null) {
                syncFrameRequest.run();
            }
        }

        final boolean pip = packed && dual;
        if (first || pip != shownPip || swapped != shownSwapped) {
            if (swapped != shownSwapped) {
                swapSettledAtNs = presentationTime + SWAP_SETTLE_NS;
            }
            shownPip = pip;
            shownSwapped = swapped;
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout layout = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout();
            layout.swapped = swapped;
            layout.pip = pip;
            emitDisplay(first || !capable || packOnArrival, layout);
        }
        if (!stateDual || packed) {
            packOnArrival = false;
        }

        final int shape = state.shape;
        if (first || shape != shownShape) {
            shownShape = shape;
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape data = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape();
            data.shape = shapeOf(shape);
            emitDisplay(first, data);
        }

        if (state.dragging && packed) {
            final float x = state.pipX, y = state.pipY;
            if (presentationTime - lastMoveNs >= MOVE_INTERVAL_NS && Math.abs(x - movedX) + Math.abs(y - movedY) > MOVE_STEP) {
                lastMoveNs = presentationTime;
                movedX = x;
                movedY = y;
                shownAtCorner = false;
                RoundVideoFramePacking.slot(bigSlotInput == mainInput ? RoundVideoFramePacking.BIG : RoundVideoFramePacking.SMALL, outputSize, outputHeight, slotRect);
                final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove move = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove();
                move.x = Math.round(x * slotRect[2] * 10);
                move.y = Math.round(y * slotRect[2] * 10);
                emitDisplay(false, move);
            }
        } else if (first || !shownAtCorner || state.corner != shownCorner) {
            shownAtCorner = true;
            shownCorner = state.corner;
            movedX = movedY = -1;
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner corner = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner();
            corner.left = RoundVideoDualLayout.isLeft(shownCorner);
            corner.bottom = RoundVideoDualLayout.isBottom(shownCorner);
            emitDisplay(first, corner);
        }
    }

    /** A turn or a switch draws one picture into the big slot: the metadata stops describing two cameras at once. */
    private void unpackWholeFrame() {
        if (!packed || displayLog == null) {
            return;
        }
        packed = false;
        unpackAtNs = 0;
        emitDisplay(true, trackMap());
        if (shownPip || shownSwapped) {
            shownPip = false;
            shownSwapped = false;
            emitDisplay(true, new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout());
        }
        if (syncFrameRequest != null) {
            syncFrameRequest.run();
        }
    }

    private TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap trackMap() {
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap map = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap();
        if (!packed) {
            if (!packable) {
                map.primary = RoundVideoFramePacking.track(0, 0, outputWidth);
                return map;
            }
            RoundVideoFramePacking.slot(RoundVideoFramePacking.BIG, outputSize, outputHeight, slotRect);
            map.primary = RoundVideoFramePacking.track(slotRect[0], slotRect[1], slotRect[2]);
            return map;
        }
        RoundVideoFramePacking.slot(bigSlotInput == cameraA ? RoundVideoFramePacking.BIG : RoundVideoFramePacking.SMALL, outputSize, outputHeight, slotRect);
        map.primary = RoundVideoFramePacking.track(slotRect[0], slotRect[1], slotRect[2]);
        RoundVideoFramePacking.slot(bigSlotInput == cameraA ? RoundVideoFramePacking.SMALL : RoundVideoFramePacking.BIG, outputSize, outputHeight, slotRect);
        map.secondary = RoundVideoFramePacking.track(slotRect[0], slotRect[1], slotRect[2]);
        return map;
    }

    private static TLGen_VideoMessageShape shapeOf(int shape) {
        switch (shape) {
            case RoundVideoShapes.HEART:
                return TLGen_VideoMessageShape.videoMessageShapeHeart;
            case RoundVideoShapes.HEXAGON:
                return TLGen_VideoMessageShape.videoMessageShapeHexagon;
            case RoundVideoShapes.SQUIRCLE:
                return TLGen_VideoMessageShape.videoMessageShapeSquircle;
            default:
                return TLGen_VideoMessageShape.videoMessageShapeCircle;
        }
    }

    private void emitDisplay(boolean instant, TLGen_VideoMessageTrackEventData data) {
        final TLGen_VideoMessageTrackEvent event = new TLGen_VideoMessageTrackEvent();
        event.instant = instant;
        event.data = data;
        displayEvents.add(event);
    }

    private void flushDisplayEvents(long presentationTime) {
        final RoundVideoDisplayLog log = displayLog;
        if (log == null || displayEvents.isEmpty()) {
            return;
        }
        for (int i = 0; i < displayEvents.size(); i++) {
            final TLGen_VideoMessageTrackEvent event = displayEvents.get(i);
            log.add(presentationTime / 1000L, event.instant, event.data);
        }
        displayEvents.clear();
    }

    private int pictureWidth() {
        return packable ? outputSize : outputWidth;
    }

    private int pictureHeight() {
        return packable ? outputSize : outputHeight;
    }

    /** Before one picture goes into the big slot (GL's origin) of a packable frame: the rest black. */
    private void clearAroundPicture() {
        if (!packable) return;
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glClearColor(0f, 0f, 0f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
    }

    /** Both cameras into their slots of the frame, the gutters black. */
    private void drawPacked() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, outputWidth, outputHeight);
        GLES20.glClearColor(0f, 0f, 0f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        drawSlot(bigSlotInput, RoundVideoFramePacking.BIG);
        drawSlot(1 - bigSlotInput, RoundVideoFramePacking.SMALL);
    }

    private void drawSlot(int input, int slot) {
        final Size size = input == 1 ? secondaryInputSize : primaryInputSize;
        final int crop = input == 1 ? secondarySourceCropSize : primarySourceCropSize;
        final float[] matrix = input == 1 ? secondaryTextureMatrix : textureMatrix;
        if (size == null || (input == 1 ? secondaryInputFrames : primaryInputFrames) == 0) {
            return;
        }
        final boolean swapAxes = RoundVideoOverlayRenderer.swapsTextureAxes(matrix);
        final int key = ((size.getWidth() * 31 + size.getHeight()) * 31 + crop) * 31 + displayRotation * 2 + (swapAxes ? 1 : 0);
        if (slotCoordinates[input] == null || slotCoordinatesKey[input] != key) {
            slotCoordinates[input] = RoundVideoOverlayRenderer.createCameraTextureBuffer(size, crop, swapAxes, displayRotation);
            slotCoordinatesKey[input] = key;
        }
        RoundVideoFramePacking.slot(slot, outputSize, outputHeight, slotRect);
        overlayRenderer.renderCameraSlot(input == 1 ? secondaryTextureId : textureId, matrix, slotCoordinates[input],
                slotRect[0], outputHeight - slotRect[1] - slotRect[2], slotRect[2]);
    }

    @NonNull
    public Surface start() {
        if (started) {
            return cameraSurface;
        }

        CountDownLatch latch = new CountDownLatch(1);
        thread = new HandlerThread("RoundVideoGlProcessor");
        thread.start();
        glStartedNs = System.nanoTime();
        diagnostics.log("GL processor start requested: input=" + inputSize
                + ", crop=" + sourceCropSize
                + ", output=" + outputSize + "x" + outputSize
                + ", filter=" + inputFilterName()
                + ", composition=" + compositionEnabled
                + ", dualInput=" + dualInputEnabled
                + ", glPreview=" + (previewOutputSurface != null));
        handler = new Handler(thread.getLooper());
        handler.post(() -> {
            try {
                initializeGl();
                started = true;
            } catch (RuntimeException e) {
                initializationError = e;
                releaseGl();
            } finally {
                latch.countDown();
            }
        });

        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            stop();
            throw new IllegalStateException("GL initialization was interrupted", e);
        }

        if (initializationError != null) {
            RuntimeException error = initializationError;
            initializationError = null;
            stop();
            throw error;
        }
        handler.post(this::prewarmPrograms);
        return cameraSurface;
    }

    /** The shape, PiP and turn programs compiled while the camera opens, not on their first frame. */
    private void prewarmPrograms() {
        if (!started) return;
        try {
            if (shapeRenderer == null) shapeRenderer = new RoundVideoShapeRenderer();
            if (dualInputEnabled && pipRenderer == null) pipRenderer = new RoundVideoPipRenderer();
            if (turnRenderer == null) turnRenderer = new RoundVideoTurnRenderer();
        } catch (RuntimeException e) {
            reportError(e);
        }
    }

    public void stop() {
        Handler currentHandler = handler;
        HandlerThread currentThread = thread;
        if (currentHandler != null) {
            currentHandler.removeCallbacks(switchFrameRunnable);
        }
        handler = null;
        thread = null;
        started = false;

        if (currentHandler == null || currentThread == null) {
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        currentHandler.post(() -> {
            try {
                releaseGl();
            } finally {
                currentThread.quitSafely();
                latch.countDown();
            }
        });
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @NonNull
    public Surface getCameraSurface() {
        if (cameraSurface == null) {
            throw new IllegalStateException("GL processor is not started");
        }
        return cameraSurface;
    }

    @NonNull
    public Surface getSecondaryCameraSurface() {
        if (!dualInputEnabled || secondaryCameraSurface == null) {
            throw new IllegalStateException("Secondary GL camera surface is unavailable");
        }
        return secondaryCameraSurface;
    }

    /**
     * The dual PiP, from the UI thread: centre and radius in the frame's units (0…1, y down), opacity, and
     * the swap's progress (0: the active camera is the main picture, 1: the other one is, the active one in the PiP).
     */
    public void setDualPip(boolean on, float cx, float cy, float radius, float alpha, float swap) {
        pipCx = cx;
        pipCy = cy;
        pipR = radius;
        pipAlpha = alpha;
        pipSwap = swap;
        pipOn = on;
        if (on && (cx != lastPipCx || cy != lastPipCy || radius != lastPipR)) pipAnimUntilMs = SystemClock.uptimeMillis() + 120L;
        lastPipCx = cx;
        lastPipCy = cy;
        lastPipR = radius;
        final Handler h = handler;
        if (h != null && on && (swap > 0.001f && swap < 0.999f || pipAnimUntilMs > SystemClock.uptimeMillis()) && !swapTickPosted) {
            swapTickPosted = true;
            h.post(swapTick);
        }
    }

    // the swap on screen at the display's rate: between camera frames the preview is redrawn from the
    // cameras' last frames (the swap's geometry moves every display frame; the file keeps the camera's frames)
    private volatile boolean swapTickPosted;
    private int lastPreviewTexture;
    private final float[] lastPreviewMatrix = new float[16];
    // (paced by the display's vsync on the GL thread's looper: a fixed timer drifts against it, the steps go uneven)
    private final Choreographer.FrameCallback swapFrame = frameTimeNanos -> {
        swapVsyncNs = frameTimeNanos;
        atMidFrame(frameTimeNanos, this::swapTickRun);
    };

    /** Draws half a frame after the vsync: the view latches the preview on its own vsync, and a frame swapped at
     *  the same moment races it and can be replaced before it is shown. */
    private void atMidFrame(long frameTimeNanos, Runnable r) {
        final Handler h = handler;
        if (h == null) return;
        h.postAtTime(() -> {
            tickVsyncNs = frameTimeNanos;
            r.run();
            tickVsyncNs = 0L;
        }, frameTimeNanos / 1_000_000L + MID_FRAME_MS);
    }

    private long tickVsyncNs;

    /** A vsync-paced preview frame carries its vsync's time: the view takes it on its next frame, not one later. */
    private void stampPreview() {
        final long ts = tickVsyncNs != 0L ? tickVsyncNs : System.nanoTime();
        EGLExt.eglPresentationTimeANDROID(eglDisplay, previewEglSurface, ts);
        if (!pipOn) {
            pipCutFirstNs = 0L;
            pipCutShown = false;
        } else if (pipCutFirstNs == 0L) {
            pipCutFirstNs = ts;
        }
    }

    // the first preview frame GL drew with the PiP (and its own cut), and whether the view has shown it
    private volatile long pipCutFirstNs;
    private volatile boolean pipCutShown;

    boolean isPipCutShown() {
        return pipCutShown;
    }

    private static final long MID_FRAME_MS = 8L;
    private final Runnable swapTick = () -> {
        swapVsyncNs = 0L;
        swapTickRun();
    };
    private long swapVsyncNs;
    private volatile long swapStartUptimeMs;
    private volatile float swapFrom, swapTo;
    private int swapTicks;
    private volatile int swapShown;

    /** The view took a new preview frame (UI thread). */
    void onPreviewShown(long timestampNs) {
        final long first = pipCutFirstNs;
        if (first != 0L && timestampNs >= first) pipCutShown = true;
        if (!swapTickPosted) return;
        swapShown++;
        if (timestampNs != swapShownLastTs) swapShownDistinct++;
        swapShownLastTs = timestampNs;
    }

    private volatile int swapShownDistinct;
    private long swapShownLastTs;

    private long swapRenderNsTotal, swapRenderNsMax;
    private float lastPipCx, lastPipCy, lastPipR;
    private volatile long pipAnimUntilMs;

    /** The screen is drawn on vsync from the cameras' last frames: the swap, and the PiP moving (out, back, a drag). */
    private boolean previewTicking() {
        return dualSwapping() || pipOn && dualInputEnabled && secondaryTextureId != 0 && SystemClock.uptimeMillis() < pipAnimUntilMs;
    }

    /** The swap's own clock: from → to over durationMs since startUptimeMs, on the model's ease. The
     *  GL thread takes its progress from it at each vsync (the UI thread's value lagged behind at half the rate). */
    public void setDualSwapTimeline(float from, float to, long startUptimeMs) {
        swapFrom = from;
        swapTo = to;
        swapStartUptimeMs = startUptimeMs;
        final Handler h = handler;
        if (h != null && !swapTickPosted) {
            swapTickPosted = true;
            h.post(swapTick);
        }
    }

    /** The swap's progress now (the timeline's while it runs, else the UI's value). */
    private float swapProgress() {
        final long start = swapStartUptimeMs;
        if (start == 0L) return pipSwap;
        // (the elapsed time in long first: the clock's absolute value in a float steps by 32 ms)
        final long elapsedUs = swapVsyncNs != 0L && drawingPreview ? swapVsyncNs / 1_000L - start * 1_000L : (SystemClock.uptimeMillis() - start) * 1_000L;
        final float s = Math.max(0f, Math.min(1f, elapsedUs / 1000f / RoundVideoDualLayout.SWAP_DURATION_MS));
        if (s >= 1f) return swapTo;
        return swapFrom + (swapTo - swapFrom) * RoundVideoDualLayout.swapEase(s);
    }

    private void swapTickRun() {
        if (!started || !previewTicking() || lastPreviewTexture == 0) {
            if (swapTicks > 0) {
                diagnostics.log("swap ticks=" + swapTicks + ", shown=" + swapShown + ", distinct=" + swapShownDistinct + ", renderAvgMs=" + (swapRenderNsTotal / swapTicks) / 1e6f
                        + ", renderMaxMs=" + swapRenderNsMax / 1e6f);
            }
            swapShown = 0;
            swapShownDistinct = 0;
            swapTicks = 0;
            swapRenderNsTotal = swapRenderNsMax = 0L;
            if (swapStartUptimeMs != 0L && SystemClock.uptimeMillis() - swapStartUptimeMs > RoundVideoDualLayout.SWAP_DURATION_MS) swapStartUptimeMs = 0L;
            swapTickPosted = false;
            return;
        }
        try {
            final long t0 = System.nanoTime();
            renderPreview(lastPreviewTexture, lastPreviewMatrix);
            final long dt = System.nanoTime() - t0;
            swapTicks++;
            swapRenderNsTotal += dt;
            swapRenderNsMax = Math.max(swapRenderNsMax, dt);
        } catch (RuntimeException e) {
            swapTickPosted = false;
            reportError(e);
            return;
        }
        try {
            Choreographer.getInstance().postFrameCallback(swapFrame);
        } catch (RuntimeException e) {
            if (handler != null) handler.postDelayed(swapTick, 8L);
            else swapTickPosted = false;
        }
    }

    /** The shape's radii (RoundVideoShapes.SAMPLES of them, ≤ 1), or null for the plain circle. The array
     *  is taken as given (pass a new one per change). */
    public void setShapeRadii(@Nullable float[] radii) {
        shapeRadii = radii;
    }

    /** What the window spends on a frame with the preview in it: the turn gives it frames no faster than that. */
    public void setWindowFrameCost(long costNs) {
        windowFrameCostNs = costNs;
    }

    private volatile long windowFrameCostNs;

    private volatile boolean previewShapeByView;

    /** The switch's turn is on screen (and a moment after): the view must not clip it to the still shape. */
    boolean isShapeTurning() {
        return turnActive() && turnFramesOnScreen >= 2 || SystemClock.elapsedRealtimeNanos() < turnViewUntilNs;
    }

    // (the view lets go of its clip only once the turn's own, cut, frame is on screen)
    private volatile int turnFramesOnScreen;

    private boolean turnActive() {
        return switchState != SWITCH_NONE && switchFlips || liveFlipStartNs != 0;
    }

    private void endTurn(long now) {
        turnFramesOnScreen = 0;
        turnViewUntilNs = now + TURN_VIEW_TAIL_NS;
        turnCutUntilNs = now + TURN_CUT_TAIL_NS;
    }

    private int shapeRadiiTexture() {
        final float[] radii = shapeRadii;
        if (radii == null) return 0;
        if (shapeRenderer == null) shapeRenderer = new RoundVideoShapeRenderer();
        if (radii != uploadedRadii) {
            shapeRenderer.uploadRadii(radii);
            uploadedRadii = radii;
        }
        return shapeRenderer.radiiTextureId();
    }

    void setPreviewShapeByView(boolean byView) {
        previewShapeByView = byView;
    }

    /** Cuts the preview to the shape, unless the view clips it; the swap mid-flight draws its own outlines. */
    private void cutPreviewShape(int width, int height) {
        if (swapMidFlight()) return;
        final boolean turnCut = turnActive() || SystemClock.elapsedRealtimeNanos() < turnCutUntilNs;
        if (previewShapeByView && !turnCut) return;
        float[] radii = shapeRadii;
        // the circle too, when the view isn't clipping it (the PiP reaches past it / around the turn)
        if (radii == null && (pipOn || turnCut)) radii = RoundVideoShapes.profile(RoundVideoShapes.CIRCLE);
        if (radii == null) return;
        if (shapeRenderer == null) shapeRenderer = new RoundVideoShapeRenderer();
        if (radii != uploadedRadii) {
            shapeRenderer.uploadRadii(radii);
            uploadedRadii = radii;
        }
        shapeRenderer.cut(width, height);
    }

    /** Draws the other camera over the main picture into the current target (width × height). */
    private void drawDualPip(int activeTexture, @NonNull float[] activeMatrix, int width, int height, boolean overShape) {
        if (!pipOn || !dualInputEnabled || secondaryTextureId == 0) return;
        final boolean activeIsSecondary = secondaryInputActive;
        if ((activeIsSecondary ? primaryInputFrames : secondaryInputFrames) == 0) return; // no frame from it yet
        if (pipRenderer == null) pipRenderer = new RoundVideoPipRenderer();
        final int otherTexture = activeIsSecondary ? textureId : secondaryTextureId;
        final float[] otherMatrix = activeIsSecondary ? textureMatrix : secondaryTextureMatrix;
        final Size otherSize = activeIsSecondary ? primaryInputSize : secondaryInputSize;
        final int otherCrop = activeIsSecondary ? primarySourceCropSize : secondarySourceCropSize;
        final Size activeSize = inputSize;
        final int activeCrop = sourceCropSize;
        if (otherSize == null || activeSize == null) return;
        final float k = Math.max(0f, Math.min(1f, swapProgress()));
        final float alpha = pipAlpha;
        if (k <= 0.001f || k >= 0.999f) {
            // at rest: the main picture is the background (under the shape's cut), the PiP on top of the cut, free to
            // reach past the shape (iOS); swapped, the other camera is the background
            if (k >= 0.999f) {
                if (!overShape) {
                    pipRenderer.draw(otherTexture, otherMatrix, otherSize, otherCrop, displayRotation,
                            0.5f, 0.5f, 1.5f, 1f, false, width, height);
                } else {
                    pipRenderer.draw(activeTexture, activeMatrix, activeSize, activeCrop, displayRotation,
                            pipCx, pipCy, pipR, alpha, true, width, height);
                }
            } else if (overShape) {
                pipRenderer.draw(otherTexture, otherMatrix, otherSize, otherCrop, displayRotation,
                        pipCx, pipCy, pipR, alpha, true, width, height);
            }
            return;
        }
        if (overShape) {
            return;
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, width, height);
        GLES20.glClearColor(0f, 0f, 0f, 0f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        final int radiiTexture = shapeRadiiTexture();
        RoundVideoDualLayout.swap(k, pipCx, pipCy, pipR, crossG, crossS);
        final float layerFade = RoundVideoDualLayout.swapLayerFade(k);
        if (layerFade > 0f) {
            pipRenderer.draw(otherTexture, otherMatrix, otherSize, otherCrop, displayRotation,
                    crossG[0], crossG[1], crossG[2], alpha, true, width, height, radiiTexture, k);
        }
        pipRenderer.draw(activeTexture, activeMatrix, activeSize, activeCrop, displayRotation,
                crossS[0], crossS[1], crossS[2], 1f, true, width, height, radiiTexture, 1f - k);
        if (layerFade < 1f) {
            pipRenderer.draw(otherTexture, otherMatrix, otherSize, otherCrop, displayRotation,
                    crossG[0], crossG[1], crossG[2], alpha * (1f - layerFade), layerFade <= 0f, width, height, radiiTexture, k);
        }
    }

    private final float[] crossG = new float[3], crossS = new float[3];

    /** The swap's picture is drawn whole (its own outlines, no shape cut over it): strictly between its ends. */
    private boolean swapMidFlight() {
        if (!pipOn || !dualInputEnabled || secondaryTextureId == 0) return false;
        final float k = swapProgress();
        return k > 0.001f && k < 0.999f;
    }

    /** The dual swap runs (its timeline, or the UI's progress between its ends). */
    private boolean dualSwapping() {
        if (!pipOn || !dualInputEnabled || secondaryTextureId == 0) return false;
        final long start = swapStartUptimeMs;
        if (start != 0L && SystemClock.uptimeMillis() - start < RoundVideoDualLayout.SWAP_DURATION_MS) return true;
        final float k = swapProgress();
        return k > 0.001f && k < 0.999f;
    }

    private boolean drawingPreview;

    public void setSecondaryInputActive(boolean secondary) {
        setSecondaryInputActive(secondary, null);
    }

    public void setSecondaryInputActive(
            boolean secondary,
            @Nullable Runnable firstSelectedFrameListener
    ) {
        Handler currentHandler = handler;
        if (!started || currentHandler == null) return;
        currentHandler.post(() -> {
            if (!dualInputEnabled) return;
            // both cameras run: the switch is the sticker flip with both faces live (as on iOS)
            if (!pipOn && secondary != secondaryInputActive && recordingStarted
                    && flipArmed && primaryInputFrames > 0 && secondaryInputFrames > 0) {
                flipArmed = false;
                liveFlipStartNs = SystemClock.elapsedRealtimeNanos();
                liveFlipOldSecondary = secondaryInputActive;
            }
            secondaryInputActive = secondary;
            inputSize = secondary ? secondaryInputSize : primaryInputSize;
            sourceCropSize = secondary
                    ? secondarySourceCropSize
                    : primarySourceCropSize;
            cameraTimestampRealtime = secondary
                    ? secondaryTimestampRealtime
                    : primaryTimestampRealtime;
            if (overlayRenderer != null) {
                overlayRenderer.updateInputConfiguration(inputSize, sourceCropSize);
            }
            firstCameraTimestamp = -1;
            dualSwitchFrameListener = firstSelectedFrameListener;
            diagnostics.log("GL dual input selected: input=" + (secondary ? 1 : 0));
        });
    }

    public void beginCameraSwitch(
            @NonNull RoundVideoSession.CameraFacing from,
            @NonNull RoundVideoSession.CameraFacing to
    ) {
        Handler currentHandler = handler;
        if (!started || currentHandler == null) {
            return;
        }
        currentHandler.post(() -> {
            if (!started || switchState != SWITCH_NONE || !hasCameraFrame) {
                return;
            }
            overlayRenderer.captureSwitchFrame(textureId, textureMatrix, false);
            hasNewCameraFrame = false;
            newCameraSessionReady = false;
            switchOldBlurRadiusPx = 0f;
            switchState = SWITCH_BLUR_OLD;
            cameraSwitchStartNs = switchStageStartNs = SystemClock.elapsedRealtimeNanos();
            // the camera chosen before the open is applied just after it: that switch is a plain blur, not a flip
            switchFlips = flipArmed;
            flipArmed = false;
            turnClockStartNs = turnNewSinceNs = turnFileFrameNs = turnScreenFrameNs = 0L;
            switchFromFacing = from;
            switchToFacing = to;
            configureSwitchTiming(RoundVideoSwitchTimingStore.getAverageMs(from, to));
            diagnostics.log("synthetic camera switch started: from=" + from
                    + ", to=" + to
                    + ", expectedWaitMs=" + switchExpectedWaitMs
                    + ", targetBlurRadiusPx=" + overlayRenderer.getSwitchTargetBlurRadiusPx()
                    + ", overdueBlurGrowth=" + SWITCH_OVERDUE_BLUR_GROWTH
                    + ", revealMs="
                    + (switchCrossfadeDurationNs + switchUnblurDurationNs) / 1_000_000L);
            firstCameraTimestamp = -1;
            currentHandler.removeCallbacks(switchFrameRunnable);
            currentHandler.post(switchFrameRunnable);
        });
    }

    public void setFirstFrameListener(@Nullable Runnable listener) {
        firstFrameListener = listener;
    }

    public void onCameraSessionConfigured() {
        Handler currentHandler = handler;
        if (!started || currentHandler == null) return;
        currentHandler.post(() -> {
            if (switchState != SWITCH_NONE) {
                newCameraSessionReady = true;
            }
        });
    }

    public void startRecording(long timeOriginNs) {
        if (timeOriginNs <= 0) {
            throw new IllegalArgumentException("Invalid recording time origin");
        }
        presentationTimeOriginNs = timeOriginNs;
        firstCameraTimestamp = -1;
        firstPresentationTime = 0;
        lastPresentationTime = -1;
        presentationTimeLimitNs = Long.MAX_VALUE;
        recordingStarted = true;
    }

    public void stopRecordingAt(long presentationTimeUs) {
        presentationTimeLimitNs = Math.max(0, presentationTimeUs) * 1000L;
        Handler currentHandler = handler;
        if (currentHandler != null) {
            currentHandler.removeCallbacks(switchFrameRunnable);
        }
    }

    public void updateInputConfiguration(
            @NonNull Size size,
            int cropSize,
            boolean timestampRealtime
    ) {
        Handler currentHandler = handler;
        if (!started || currentHandler == null) {
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        RuntimeException[] error = new RuntimeException[1];
        currentHandler.post(() -> {
            try {
                inputSize = size;
                primaryInputSize = size;
                secondaryInputSize = size;
                sourceCropSize = cropSize;
                primarySourceCropSize = cropSize;
                secondarySourceCropSize = cropSize;
                cameraTimestampRealtime = timestampRealtime;
                primaryTimestampRealtime = timestampRealtime;
                secondaryTimestampRealtime = timestampRealtime;
                if (inputSurfaceTexture != null) {
                    inputSurfaceTexture.setDefaultBufferSize(size.getWidth(), size.getHeight());
                }
                if (secondaryInputSurfaceTexture != null) {
                    secondaryInputSurfaceTexture.setDefaultBufferSize(
                            size.getWidth(),
                            size.getHeight()
                    );
                }
                setInputTextureFilter();
                if (overlayRenderer != null) {
                    overlayRenderer.updateInputConfiguration(size, cropSize);
                }
                diagnostics.log("GL input updated: input=" + size
                        + ", crop=" + cropSize
                        + ", filter=" + inputFilterName());
            } catch (RuntimeException e) {
                error[0] = e;
            } finally {
                latch.countDown();
            }
        });
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Input size update was interrupted", e);
        }
        if (error[0] != null) {
            throw error[0];
        }
    }

    /**
     * Rotates the recorded and previewed frame by the display rotation (0, 90, 180 or 270
     * degrees) so a device held in landscape records an upright picture. Safe before start.
     */
    public void setDisplayRotation(int degrees) {
        displayRotation = degrees;
        Handler currentHandler = handler;
        if (!started || currentHandler == null) return;
        currentHandler.post(() -> {
            if (overlayRenderer != null) overlayRenderer.setDisplayRotation(degrees);
        });
    }

    public void configureSecondaryInput(
            @NonNull Size size,
            int cropSize,
            boolean timestampRealtime
    ) {
        Handler currentHandler = handler;
        if (!started || !dualInputEnabled || currentHandler == null) return;
        CountDownLatch latch = new CountDownLatch(1);
        RuntimeException[] error = new RuntimeException[1];
        currentHandler.post(() -> {
            try {
                secondaryInputSize = size;
                secondarySourceCropSize = cropSize;
                secondaryTimestampRealtime = timestampRealtime;
                if (secondaryInputSurfaceTexture != null) {
                    secondaryInputSurfaceTexture.setDefaultBufferSize(
                            size.getWidth(),
                            size.getHeight()
                    );
                }
                if (secondaryTextureId != 0) {
                    setInputTextureFilter(secondaryTextureId, cropSize);
                }
                diagnostics.log("GL secondary input configured: input=" + size
                        + ", crop=" + cropSize
                        + ", filter=" + inputFilterName(cropSize)
                        + ", timestampRealtime=" + timestampRealtime);
            } catch (RuntimeException e) {
                error[0] = e;
            } finally {
                latch.countDown();
            }
        });
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Secondary input update was interrupted", e);
        }
        if (error[0] != null) throw error[0];
    }

    private void initializeGl() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
            throw new IllegalStateException("Unable to get EGL display");
        }

        int[] versions = new int[2];
        if (!EGL14.eglInitialize(eglDisplay, versions, 0, versions, 1)) {
            throw new IllegalStateException("Unable to initialize EGL");
        }

        int[] configAttributes = {
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
        };
        EGLConfig[] configs = new EGLConfig[1];
        int[] configCount = new int[1];
        if (!EGL14.eglChooseConfig(
                eglDisplay,
                configAttributes,
                0,
                configs,
                0,
                configs.length,
                configCount,
                0
        ) || configCount[0] == 0) {
            throw new IllegalStateException("Unable to choose EGL config");
        }

        int[] contextAttributes = {
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
        };
        eglContext = EGL14.eglCreateContext(
                eglDisplay,
                configs[0],
                EGL14.EGL_NO_CONTEXT,
                contextAttributes,
                0
        );
        checkEglObject(eglContext != EGL14.EGL_NO_CONTEXT, "Unable to create EGL context");

        int[] surfaceAttributes = {EGL14.EGL_NONE};
        eglSurface = EGL14.eglCreateWindowSurface(
                eglDisplay,
                configs[0],
                outputSurface,
                surfaceAttributes,
                0
        );
        checkEglObject(eglSurface != EGL14.EGL_NO_SURFACE, "Unable to create EGL surface");
        if (previewOutputSurface != null) {
            previewEglSurface = EGL14.eglCreateWindowSurface(
                    eglDisplay,
                    configs[0],
                    previewOutputSurface,
                    surfaceAttributes,
                    0
            );
            checkEglObject(
                    previewEglSurface != EGL14.EGL_NO_SURFACE,
                    "Unable to create preview EGL surface"
            );
            previewOutputWidth = querySurfaceValue(previewEglSurface, EGL14.EGL_WIDTH);
            previewOutputHeight = querySurfaceValue(previewEglSurface, EGL14.EGL_HEIGHT);
        }

        makeCurrent();
        diagnostics.log("GL initialized: egl=" + versions[0] + "." + versions[1]
                + ", vendor=" + GLES20.glGetString(GLES20.GL_VENDOR)
                + ", renderer=" + GLES20.glGetString(GLES20.GL_RENDERER)
                + ", version=" + GLES20.glGetString(GLES20.GL_VERSION)
                + ", elapsedMs=" + elapsedMs(glStartedNs));
        createInputSurface();
        overlayRenderer = new RoundVideoOverlayRenderer(
                outputSize,
                Math.min(previewOutputWidth, previewOutputHeight),
                inputSize,
                sourceCropSize,
                compositionEnabled
        );
        overlayRenderer.setDisplayRotation(displayRotation);
        GLES20.glViewport(0, 0, outputSize, outputSize);
    }

    private void createInputSurface() {
        int[] textures = new int[dualInputEnabled ? 2 : 1];
        GLES20.glGenTextures(textures.length, textures, 0);
        textureId = textures[0];
        configureExternalTexture(textureId);

        inputSurfaceTexture = new SurfaceTexture(textureId);
        inputSurfaceTexture.setDefaultBufferSize(inputSize.getWidth(), inputSize.getHeight());
        inputSurfaceTexture.setOnFrameAvailableListener(
                surfaceTexture -> drawFrame(false),
                handler
        );
        cameraSurface = new Surface(inputSurfaceTexture);
        if (dualInputEnabled) {
            secondaryTextureId = textures[1];
            configureExternalTexture(secondaryTextureId);
            secondaryInputSurfaceTexture = new SurfaceTexture(secondaryTextureId);
            secondaryInputSurfaceTexture.setDefaultBufferSize(
                    inputSize.getWidth(),
                    inputSize.getHeight()
            );
            secondaryInputSurfaceTexture.setOnFrameAvailableListener(
                    surfaceTexture -> drawFrame(true),
                    handler
            );
            secondaryCameraSurface = new Surface(secondaryInputSurfaceTexture);
        }
    }

    private void configureExternalTexture(int id) {
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, id);
        setInputTextureFilter(id, sourceCropSize);
        GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_S,
                GLES20.GL_CLAMP_TO_EDGE
        );
        GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_T,
                GLES20.GL_CLAMP_TO_EDGE
        );
    }

    private void setInputTextureFilter() {
        setInputTextureFilter(textureId, primarySourceCropSize);
        if (secondaryTextureId != 0) {
            setInputTextureFilter(secondaryTextureId, secondarySourceCropSize);
        }
    }

    private void setInputTextureFilter(int id, int cropSize) {
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, id);
        int filter = cropSize == outputSize ? GLES20.GL_NEAREST : GLES20.GL_LINEAR;
        GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MIN_FILTER,
                filter
        );
        GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MAG_FILTER,
                filter
        );
    }

    private void drawFrame(boolean secondary) {
        SurfaceTexture surfaceTexture = secondary
                ? secondaryInputSurfaceTexture
                : inputSurfaceTexture;
        if (!started || surfaceTexture == null) {
            return;
        }
        try {
            float[] matrix = secondary ? secondaryTextureMatrix : textureMatrix;
            int cameraTexture = secondary ? secondaryTextureId : textureId;
            surfaceTexture.updateTexImage();
            surfaceTexture.getTransformMatrix(matrix);
            long timestamp = surfaceTexture.getTimestamp();
            inputFrames++;
            long inputCount;
            if (secondary) {
                inputCount = ++secondaryInputFrames;
                secondaryLastFrameNs = SystemClock.elapsedRealtimeNanos();
            } else {
                inputCount = ++primaryInputFrames;
                primaryLastFrameNs = SystemClock.elapsedRealtimeNanos();
            }
            if (inputCount == 1) {
                diagnostics.log("first GL input frame: input=" + (secondary ? 1 : 0)
                        + ", cameraTimestampNs=" + timestamp
                        + ", elapsedMs=" + elapsedMs(glStartedNs));
            }
            if (secondary != secondaryInputActive) return;
            if (!recordingStarted) {
                Runnable listener = firstFrameListener;
                if (!firstFrameReported && listener != null && !isStartupBlackFrame(cameraTexture, matrix)) {
                    firstFrameReported = true;
                    listener.run();
                }
                renderPreviewAndNotify(cameraTexture, matrix);
                return;
            }
            if (cameraTimestampRealtime && timestamp < presentationTimeOriginNs) {
                renderPreviewAndNotify(cameraTexture, matrix);
                preOriginFrames++;
                if (preOriginFrames == 1) {
                    diagnostics.log("dropping pre-origin camera frame: deltaUs="
                            + (timestamp - presentationTimeOriginNs) / 1000L);
                }
                return;
            }
            long frameTime = SystemClock.elapsedRealtimeNanos();
            if (lastFrameTime != 0) {
                long gapNs = frameTime - lastFrameTime;
                maximumFrameGapNs = Math.max(maximumFrameGapNs, gapNs);
                if (gapNs > FRAME_GAP_SIZE_CHECK_NS) largeFrameGaps++;
            }
            if (lastFrameTime == 0
                    || frameTime - lastFrameTime > FRAME_GAP_SIZE_CHECK_NS
                    || outputSizeCheckFrame++ % OUTPUT_SIZE_CHECK_INTERVAL == 0) {
                updateOutputSize();
            }
            lastFrameTime = frameTime;
            if (liveFlipStartNs != 0) {
                drawLiveFlip(cameraTexture, matrix, timestamp);
                return;
            }
            if (switchState != SWITCH_NONE) {
                renderPreviewAndNotify(cameraTexture, matrix);
                if (!newCameraSessionReady) {
                    return;
                }
                if (!hasNewCameraFrame) {
                    // a just-opened camera's first frames can be pure black: the turn keeps the old face
                    // until a real picture
                    final long nowNs = SystemClock.elapsedRealtimeNanos();
                    if (overlayRenderer.probeCameraFrameMax(cameraTexture, matrix) <= STARTUP_BLACK_MAX_CHANNEL) {
                        if (switchBlackSinceNs == 0L) switchBlackSinceNs = nowNs;
                        if (nowNs - switchBlackSinceNs < STARTUP_BLACK_TIMEOUT_NS) return;
                    }
                    if (switchBlackSinceNs != 0L) diagnostics.log("switch black frames skipped: ms=" + (nowNs - switchBlackSinceNs) / 1_000_000f);
                    switchBlackSinceNs = 0L;
                }
                boolean firstNewFrame = !hasNewCameraFrame;
                overlayRenderer.captureSwitchFrame(cameraTexture, matrix, true);
                hasNewCameraFrame = true;
                if (firstNewFrame) {
                    long now = SystemClock.elapsedRealtimeNanos();
                    long waitNs = now - cameraSwitchStartNs;
                    int updatedAverageMs = RoundVideoSwitchTimingStore.recordAndGetAverageMs(
                            switchFromFacing,
                            switchToFacing,
                            Math.round(waitNs / 1_000_000f)
                    );
                    diagnostics.log("camera switch first new frame: waitMs="
                            + waitNs / 1_000_000f
                            + ", rollingAverageMs=" + updatedAverageMs);
                    switchState = SWITCH_CROSSFADE;
                    switchStageStartNs = now;
                }
                if ((switchState == SWITCH_CROSSFADE || switchState == SWITCH_UNBLUR_NEW) && !switchFlips) {
                    Handler currentHandler = handler;
                    if (currentHandler != null) {
                        currentHandler.removeCallbacks(switchFrameRunnable);
                    }
                    drawSwitchFrame();
                }
                return;
            }

            hasCameraFrame = true;
            final long presentationTime = getCameraPresentationTime(timestamp);
            updateDisplay(presentationTime);
            boolean measureGpu = ENABLE_BLOCKING_GPU_TIMING
                    && diagnostics.isEnabled()
                    && gpuTimingFrame++ % GPU_TIMING_SAMPLE_INTERVAL == 0;
            long gpuStartTime = 0;
            if (measureGpu) {
                GLES20.glFinish();
                gpuStartTime = System.nanoTime();
            }

            if (packed) {
                drawPacked();
            } else {
                clearAroundPicture();
                overlayRenderer.render(
                        cameraTexture,
                        matrix,
                        frameTime,
                        pictureWidth(),
                        pictureHeight()
                );
            }

            if (measureGpu) {
                GLES20.glFinish();
                long gpuTimeNs = System.nanoTime() - gpuStartTime;
                gpuTimingSamples++;
                gpuTimingTotalNs += gpuTimeNs;
                gpuTimingMaxNs = Math.max(gpuTimingMaxNs, gpuTimeNs);
                diagnostics.log("GPU pipeline sample: currentMs=" + gpuTimeNs / 1_000_000f
                        + ", averageMs="
                        + gpuTimingTotalNs / (float) gpuTimingSamples / 1_000_000f
                        + ", maxMs=" + gpuTimingMaxNs / 1_000_000f);
            }

            if (presentationTime < presentationTimeLimitNs) {
                submitFrame(presentationTime);
            }
            renderPreviewAndNotify(cameraTexture, matrix);
        } catch (RuntimeException e) {
            reportError(e);
        }
    }

    private void renderPreviewAndNotify(int cameraTexture, @NonNull float[] matrix) {
        if (switchState == SWITCH_NONE) renderPreview(cameraTexture, matrix);
        Runnable selectedFrameListener = dualSwitchFrameListener;
        if (selectedFrameListener != null) {
            dualSwitchFrameListener = null;
            selectedFrameListener.run();
        }
    }

    private void renderPreview(int cameraTexture, @NonNull float[] matrix) {
        if (previewEglSurface == EGL14.EGL_NO_SURFACE || overlayRenderer == null) return;
        if (matrix != lastPreviewMatrix && swapTickPosted && previewTicking()) {
            // mid-swap the screen is drawn on vsync only (the tick, from the cameras' last frames): a
            // camera frame just updates them, an extra draw between vsyncs only made the steps uneven
            lastPreviewTexture = cameraTexture;
            System.arraycopy(matrix, 0, lastPreviewMatrix, 0, 16);
            return;
        }
        if (matrix != lastPreviewMatrix) {
            lastPreviewTexture = cameraTexture;
            System.arraycopy(matrix, 0, lastPreviewMatrix, 0, 16);
        }
        if (!EGL14.eglMakeCurrent(
                eglDisplay,
                previewEglSurface,
                previewEglSurface,
                eglContext
        )) {
            dropPreview("make current");
            return;
        }
        try {
            drawPreview(cameraTexture, matrix);
            if (!EGL14.eglSwapBuffers(eglDisplay, previewEglSurface)) dropPreview("swap");
        } finally {
            makeCurrent();
        }
    }

    /** The screen's surface can go away mid-recording; the file does not depend on it, so only the preview stops. */
    private void dropPreview(@NonNull String step) {
        diagnostics.log("preview surface lost: step=" + step + ", error=0x" + Integer.toHexString(EGL14.eglGetError()));
        makeCurrent();
        EGL14.eglDestroySurface(eglDisplay, previewEglSurface);
        previewEglSurface = EGL14.EGL_NO_SURFACE;
    }

    private void drawPreview(int cameraTexture, @NonNull float[] matrix) {
        overlayRenderer.renderPreview(
                cameraTexture,
                matrix,
                previewOutputWidth,
                previewOutputHeight
        );
        drawingPreview = true;
        drawDualPip(cameraTexture, matrix, previewOutputWidth, previewOutputHeight, false); // on screen
        cutPreviewShape(previewOutputWidth, previewOutputHeight);
        drawDualPip(cameraTexture, matrix, previewOutputWidth, previewOutputHeight, true);
        drawingPreview = false;
        if (previewRevealStartNs > 0L || previewRevealStartNs < 0L && firstFrameReported) {
            final long now = SystemClock.elapsedRealtimeNanos();
            if (previewRevealStartNs < 0L) {
                previewRevealStartNs = now;
                diagnostics.log("preview reveal started");
            }
            final float t = (now - previewRevealStartNs) / (float) PREVIEW_REVEAL_NS;
            if (t >= 1f) {
                previewRevealStartNs = 0L;
            } else {
                final float sharp = smoothStep(t);
                overlayRenderer.renderPreviewReveal(cameraTexture, matrix, PREVIEW_REVEAL_RADIUS_PX * (1f - sharp),
                        clamp01((1f - sharp) * 3f), previewOutputWidth, previewOutputHeight);
            }
        }
        stampPreview();
    }

    private int querySurfaceValue(EGLSurface surface, int attribute) {
        if (!EGL14.eglQuerySurface(
                eglDisplay,
                surface,
                attribute,
                eglSurfaceValue,
                0
        )) {
            return outputSize;
        }
        return Math.max(1, eglSurfaceValue[0]);
    }

    private void drawSwitchFrame() {
        if (!started || switchState == SWITCH_NONE) {
            return;
        }
        unpackWholeFrame();
        if (switchFlips) {
            drawStickerFlipFrame();
            return;
        }
        try {
            long now = SystemClock.elapsedRealtimeNanos();
            float newBlur = 1f;
            float mix = 0f;
            long elapsed = now - switchStageStartNs;

            if (switchState == SWITCH_BLUR_OLD) {
                switchOldBlurRadiusPx = getSwitchOldBlurRadiusPx(now);
                if (elapsed >= getExpectedSwitchWaitNs()) {
                    switchState = hasNewCameraFrame ? SWITCH_CROSSFADE : SWITCH_WAIT_NEW;
                    switchStageStartNs = now;
                }
            } else if (switchState == SWITCH_WAIT_NEW) {
                switchOldBlurRadiusPx = getSwitchOldBlurRadiusPx(now);
            } else if (switchState == SWITCH_CROSSFADE
                    || switchState == SWITCH_UNBLUR_NEW) {
                if (elapsed < switchCrossfadeDurationNs) {
                    float progress = smoothStep(
                            elapsed / (float) switchCrossfadeDurationNs
                    );
                    mix = progress;
                } else {
                    switchState = SWITCH_UNBLUR_NEW;
                    mix = 1f;
                    long unblurElapsed = elapsed - switchCrossfadeDurationNs;
                    newBlur = 1f - smoothStep(
                            unblurElapsed / (float) switchUnblurDurationNs
                    );
                }
            }

            clearAroundPicture();
            overlayRenderer.renderSwitch(
                    switchOldBlurRadiusPx,
                    newBlur,
                    mix,
                    pictureWidth(),
                    pictureHeight()
            );
            syntheticFrames++;
            long presentationTime = getRealtimePresentationTime();
            if (presentationTime < presentationTimeLimitNs) {
                submitFrame(presentationTime);
            }
            long revealDurationNs = switchCrossfadeDurationNs + switchUnblurDurationNs;
            if (switchState == SWITCH_UNBLUR_NEW && elapsed >= revealDurationNs) {
                overlayRenderer.finishCameraSwitch(now);
                switchState = SWITCH_NONE;
                diagnostics.log("synthetic camera switch completed: elapsedMs="
                        + (now - cameraSwitchStartNs) / 1_000_000f
                        + ", syntheticFrames=" + syntheticFrames);
            }
            if (switchState != SWITCH_NONE
                    && handler != null) {
                boolean liveReveal = hasNewCameraFrame
                        && (switchState == SWITCH_CROSSFADE
                        || switchState == SWITCH_UNBLUR_NEW);
                long remainingNs = liveReveal
                        ? revealDurationNs - elapsed
                        : getExpectedSwitchWaitNs() - elapsed;
                long maximumDelayMs = liveReveal
                        ? SWITCH_LIVE_FALLBACK_DELAY_MS
                        : SWITCH_FRAME_DELAY_MS;
                long remainingMs = switchState == SWITCH_WAIT_NEW
                        ? SWITCH_FRAME_DELAY_MS
                        : Math.max(1L, (remainingNs + 999_999L) / 1_000_000L);
                handler.postDelayed(
                        switchFrameRunnable,
                        Math.min(maximumDelayMs, remainingMs)
                );
            }
        } catch (RuntimeException e) {
            switchState = SWITCH_NONE;
            reportError(e);
        }
    }

    /**
     * The switch with the sticker flip: the circle turns over from the tap, the frozen old picture on its front,
     * blurring as it goes; its back is that picture blurred until the other camera's first frame, which then
     * fades in over it. The screen takes frames as fast as the window draws them, the file at its own rate.
     */
    private void drawStickerFlipFrame() {
        try {
            final long now = SystemClock.elapsedRealtimeNanos();
            switchOldBlurRadiusPx = getSwitchOldBlurRadiusPx(now);
            // the turn starts at the tap: its edge-on middle hides the switch; a late camera leaves the blurred last
            // frame on the back until its first frame
            final long frameNs = tickVsyncNs != 0L ? tickVsyncNs : System.nanoTime();
            final boolean first = turnClockStartNs == 0L;
            // asked for before the frame is drawn: a long frame is late itself but does not skip the next vsync
            postTurnVsync();
            final boolean toScreen = first || frameNs - turnScreenFrameNs >= turnScreenStepNs() - TURN_STEP_SLACK_NS;
            final boolean toFile = now - turnFileFrameNs >= TURN_FILE_STEP_NS;
            final float g = first ? 0f : Math.min(1f, Math.max(0f, (frameNs - turnClockStartNs) / (RoundVideoTurnRenderer.DURATION_MS * 1_000_000f)));
            if (turnRenderer == null) turnRenderer = new RoundVideoTurnRenderer();
            final int radiiTexture = shapeRadiiTexture();
            if (hasNewCameraFrame && turnNewSinceNs == 0L) turnNewSinceNs = g < 0.5f ? -1L : now;
            final float newShown = turnNewSinceNs == 0L ? 0f : turnNewSinceNs < 0L ? 1f
                    : smoothStep(Math.min(1f, (now - turnNewSinceNs) / (float) TURN_NEW_FADE_NS));
            // the front goes out of focus as it turns away, whatever the camera's wait
            final float oldBlur = smoothStep(Math.min(1f, g * 2f));
            final boolean done = g >= 1f && newShown >= 1f;
            if (!toScreen && !toFile && !done) return;
            if ((toScreen || done) && previewEglSurface != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(eglDisplay, previewEglSurface, previewEglSurface, eglContext)) {
                turnScreenFrameNs = frameNs;
                overlayRenderer.renderTurn(turnRenderer, g, oldBlur, newShown, radiiTexture, previewOutputWidth, previewOutputHeight, false);
                stampPreview();
                EGL14.eglSwapBuffers(eglDisplay, previewEglSurface);
                turnFramesOnScreen++;
                makeCurrent();
            }
            if (done || toFile) {
                turnFileFrameNs = now;
                clearAroundPicture();
                overlayRenderer.renderTurn(turnRenderer, g, oldBlur, newShown, 0, pictureWidth(), pictureHeight(), true);
                syntheticFrames++;
                final long presentationTime = getRealtimePresentationTime();
                if (presentationTime < presentationTimeLimitNs) {
                    submitFrame(presentationTime);
                }
            }
            if (first) turnClockStartNs = System.nanoTime();
            if (done) {
                overlayRenderer.finishCameraSwitch(now);
                switchState = SWITCH_NONE;
                endTurn(now);
                diagnostics.log("shape turn completed: elapsedMs=" + (now - cameraSwitchStartNs) / 1_000_000f);
            }
        } catch (RuntimeException e) {
            switchState = SWITCH_NONE;
            reportError(e);
        }
    }

    // The turn's clock runs on the display's frame times and starts once its first frame is drawn: that frame
    // pays for the first use of the surfaces, and the turn would open with a jump.
    private long turnClockStartNs;
    // the new camera's first frame: 0 none yet, below 0 it was there before the back came into view
    private long turnNewSinceNs;
    private static final long TURN_NEW_FADE_NS = 160_000_000L;
    // the file takes the turn at its own frame rate: a frame per vsync holds the turn back on the encoder
    private long turnFileFrameNs;
    private static final long TURN_FILE_STEP_NS = 30_000_000L;
    // The screen takes the turn no faster than the window draws a frame: frames it cannot keep up with queue up,
    // come out late and are dropped unevenly.
    private long turnScreenFrameNs;
    private static final long TURN_STEP_SLACK_NS = 2_000_000L;
    private static final long TURN_SCREEN_STEP_MAX_NS = 50_000_000L;
    private static final float WINDOW_FRAME_COST_MARGIN = 1.25f;

    private long turnScreenStepNs() {
        return Math.min(TURN_SCREEN_STEP_MAX_NS, (long) (windowFrameCostNs * WINDOW_FRAME_COST_MARGIN));
    }

    // the turns (the sticker flip, the dual-active live flip) drawn on the display's vsync on this thread's
    // looper: a fixed timer or the camera's rate drifts against the panel, the steps go uneven
    private boolean turnVsyncPosted;
    private final Choreographer.FrameCallback turnVsync = frameTimeNanos -> atMidFrame(frameTimeNanos, this::turnTick);

    private void turnTick() {
        turnVsyncPosted = false;
        if (!started) return;
        if (switchFlips && switchState != SWITCH_NONE) {
            drawSwitchFrame();
        } else if (liveFlipStartNs != 0) {
            drawLiveFlipPreview();
            postTurnVsync();
        }
    }

    private void postTurnVsync() {
        if (turnVsyncPosted) return;
        turnVsyncPosted = true;
        try {
            Choreographer.getInstance().postFrameCallback(turnVsync);
        } catch (RuntimeException e) {
            turnVsyncPosted = false;
            if (handler != null) handler.postDelayed(switchFrameRunnable, 16L);
        }
    }

    private void drawLiveFlipPreview() {
        if (turnRenderer == null || previewEglSurface == EGL14.EGL_NO_SURFACE) return;
        final float g = Math.min(1f, (SystemClock.elapsedRealtimeNanos() - liveFlipStartNs) / (RoundVideoTurnRenderer.DURATION_MS * 1_000_000f));
        if (EGL14.eglMakeCurrent(eglDisplay, previewEglSurface, previewEglSurface, eglContext)) {
            overlayRenderer.renderTurn(turnRenderer, g, 0f, 1f, shapeRadiiTexture(), previewOutputWidth, previewOutputHeight, false);
            stampPreview();
            EGL14.eglSwapBuffers(eglDisplay, previewEglSurface);
            turnFramesOnScreen++;
            makeCurrent();
        }
    }

    /** One frame of the dual-active switch: old camera on the sheet's front, new on its back, both live. */
    private void drawLiveFlip(int newTexture, @NonNull float[] newMatrix, long timestamp) {
        unpackWholeFrame();
        final long now = SystemClock.elapsedRealtimeNanos();
        final float g = Math.min(1f, (now - liveFlipStartNs) / (RoundVideoTurnRenderer.DURATION_MS * 1_000_000f));
        if (turnRenderer == null) turnRenderer = new RoundVideoTurnRenderer();
        final boolean old2 = liveFlipOldSecondary;
        final Size oldSize = old2 ? secondaryInputSize : primaryInputSize;
        final int oldCrop = old2 ? secondarySourceCropSize : primarySourceCropSize;
        final boolean sameConfig = oldSize != null && oldSize.equals(inputSize) && oldCrop == sourceCropSize;
        if (!sameConfig && oldSize != null) overlayRenderer.updateInputConfiguration(oldSize, oldCrop);
        overlayRenderer.captureFlipFace(old2 ? secondaryTextureId : textureId, old2 ? secondaryTextureMatrix : textureMatrix, false);
        if (!sameConfig && oldSize != null) overlayRenderer.updateInputConfiguration(inputSize, sourceCropSize);
        overlayRenderer.captureFlipFace(newTexture, newMatrix, true);
        clearAroundPicture();
        overlayRenderer.renderTurn(turnRenderer, g, 0f, 1f, 0, pictureWidth(), pictureHeight(), true);
        final long presentationTime = getCameraPresentationTime(timestamp);
        if (presentationTime < presentationTimeLimitNs) {
            submitFrame(presentationTime);
        }
        if (!turnVsyncPosted) {
            drawLiveFlipPreview();
            postTurnVsync();
        }
        final Runnable selectedFrameListener = dualSwitchFrameListener;
        if (selectedFrameListener != null) {
            dualSwitchFrameListener = null;
            selectedFrameListener.run();
        }
        if (g >= 1f) {
            liveFlipStartNs = 0;
            endTurn(now);
        }
    }

    private void reportError(@NonNull RuntimeException error) {
        diagnostics.error("GL error", error);
        if (errorListener != null) errorListener.onError(error);
    }

    private long getCameraPresentationTime(long cameraTimestamp) {
        long presentationTime = cameraTimestamp;
        if (presentationTimeOriginNs != 0) {
            if (cameraTimestampRealtime) {
                presentationTime = Math.max(0, cameraTimestamp - presentationTimeOriginNs);
            } else {
                if (firstCameraTimestamp < 0) {
                    firstCameraTimestamp = cameraTimestamp;
                    firstPresentationTime = getRealtimePresentationTime();
                }
                presentationTime = firstPresentationTime
                        + Math.max(0, cameraTimestamp - firstCameraTimestamp);
            }
        }
        return Math.max(presentationTime, lastPresentationTime + MIN_FRAME_STEP_NS);
    }

    private long getRealtimePresentationTime() {
        long presentationTime = presentationTimeOriginNs == 0
                ? lastPresentationTime + 33_333_333L
                : Math.max(0, SystemClock.elapsedRealtimeNanos() - presentationTimeOriginNs);
        return Math.max(presentationTime, lastPresentationTime + MIN_FRAME_STEP_NS);
    }

    /** Every {@link #KEYFRAME_INTERVAL_NS} of the encoded timeline a size x size copy of the encoded frame is read
     *  back asynchronously (blit + pixel buffer, collected on the next frame). */
    void setKeyframeListener(int size, @Nullable KeyframeListener listener) {
        keyframeSize = size;
        keyframeListener = listener;
    }

    private void requestKeyframe(long presentationTime) {
        if (keyframeListener == null || keyframesUnavailable || keyframeSize <= 0 || pendingKeyframeUs >= 0) return;
        if (lastKeyframeNs != Long.MIN_VALUE && presentationTime - lastKeyframeNs < KEYFRAME_INTERVAL_NS) return;
        if (keyframeFrameBuffer == 0 && !createKeyframeTarget()) {
            keyframesUnavailable = true;
            return;
        }
        lastKeyframeNs = presentationTime;
        final int s = keyframeSize;
        final boolean scissor = GLES20.glIsEnabled(GLES20.GL_SCISSOR_TEST);
        if (scissor) GLES20.glDisable(GLES20.GL_SCISSOR_TEST);
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 0);
        GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, keyframeFrameBuffer);
        if (packable) {
            RoundVideoFramePacking.slot(RoundVideoFramePacking.BIG, outputSize, outputHeight, slotRect);
            final int bottom = outputHeight - slotRect[1] - slotRect[2];
            GLES30.glBlitFramebuffer(slotRect[0], bottom, slotRect[0] + slotRect[2], bottom + slotRect[2], 0, s, s, 0, GLES20.GL_COLOR_BUFFER_BIT, GLES20.GL_LINEAR);
        } else {
            GLES30.glBlitFramebuffer(0, 0, outputWidth, outputHeight, 0, s, s, 0, GLES20.GL_COLOR_BUFFER_BIT, GLES20.GL_LINEAR);
        }
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, keyframeFrameBuffer);
        if (keyframePixelBuffer != 0) {
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, keyframePixelBuffer);
            GLES30.glReadPixels(0, 0, s, s, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, 0);
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0);
        } else {
            keyframeBytes.position(0);
            GLES20.glReadPixels(0, 0, s, s, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, keyframeBytes);
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        if (scissor) GLES20.glEnable(GLES20.GL_SCISSOR_TEST);
        if (keyframeCount == 0) {
            final int error = GLES20.glGetError();
            if (error != GLES20.GL_NO_ERROR) {
                diagnostics.log("keyframes unavailable: readback error=0x" + Integer.toHexString(error));
                keyframesUnavailable = true;
                return;
            }
        }
        pendingKeyframeUs = presentationTime / 1000L;
    }

    private void collectKeyframe() {
        if (pendingKeyframeUs < 0) return;
        final long presentationTimeUs = pendingKeyframeUs;
        pendingKeyframeUs = -1;
        final int s = keyframeSize;
        final boolean mapped = keyframePixelBuffer != 0;
        if (mapped) GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, keyframePixelBuffer);
        try {
            final ByteBuffer pixels;
            if (mapped) {
                pixels = (ByteBuffer) GLES30.glMapBufferRange(GLES30.GL_PIXEL_PACK_BUFFER, 0, s * s * 4, GLES30.GL_MAP_READ_BIT);
            } else {
                pixels = keyframeBytes;
                pixels.position(0);
            }
            final KeyframeListener listener = keyframeListener;
            if (pixels != null && listener != null) {
                final Bitmap bitmap = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
                bitmap.copyPixelsFromBuffer(pixels);
                bitmap.setHasAlpha(false);
                keyframeCount++;
                listener.onKeyframe(presentationTimeUs, bitmap);
            }
            if (mapped && pixels != null) GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER);
        } catch (RuntimeException e) {
            diagnostics.log("keyframe readback failed: " + e);
            keyframesUnavailable = true;
        } finally {
            if (mapped) GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0);
        }
    }

    private boolean createKeyframeTarget() {
        final String version = GLES20.glGetString(GLES20.GL_VERSION);
        if (version == null || !version.startsWith("OpenGL ES 3")) {
            diagnostics.log("keyframes unavailable: " + version);
            return false;
        }
        final int s = keyframeSize;
        final int[] ids = new int[1];
        GLES20.glGenTextures(1, ids, 0);
        keyframeTexture = ids[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, keyframeTexture);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, s, s, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
        GLES20.glGenFramebuffers(1, ids, 0);
        keyframeFrameBuffer = ids[0];
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, keyframeFrameBuffer);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, keyframeTexture, 0);
        final int status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        if (Build.VERSION.SDK_INT >= 24) {
            GLES20.glGenBuffers(1, ids, 0);
            keyframePixelBuffer = ids[0];
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, keyframePixelBuffer);
            GLES30.glBufferData(GLES30.GL_PIXEL_PACK_BUFFER, s * s * 4, null, GLES30.GL_STREAM_READ);
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0);
        } else {
            keyframeBytes = ByteBuffer.allocateDirect(s * s * 4).order(ByteOrder.nativeOrder());
        }
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            diagnostics.log("keyframes unavailable: framebuffer status=0x" + Integer.toHexString(status));
            releaseKeyframeTarget();
            return false;
        }
        return true;
    }

    private void releaseKeyframeTarget() {
        final int[] ids = new int[1];
        if (keyframePixelBuffer != 0) {
            ids[0] = keyframePixelBuffer;
            GLES20.glDeleteBuffers(1, ids, 0);
            keyframePixelBuffer = 0;
        }
        if (keyframeFrameBuffer != 0) {
            ids[0] = keyframeFrameBuffer;
            GLES20.glDeleteFramebuffers(1, ids, 0);
            keyframeFrameBuffer = 0;
        }
        if (keyframeTexture != 0) {
            ids[0] = keyframeTexture;
            GLES20.glDeleteTextures(1, ids, 0);
            keyframeTexture = 0;
        }
    }

    private void submitFrame(long presentationTime) {
        lastPresentationTime = presentationTime;
        try {
            collectKeyframe();
            requestKeyframe(presentationTime);
        } catch (RuntimeException e) {
            diagnostics.log("keyframe capture failed: " + e);
            keyframesUnavailable = true;
            pendingKeyframeUs = -1;
        }
        EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, presentationTime);
        long swapStartNs = System.nanoTime();
        if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
            throw new IllegalStateException("Unable to swap EGL buffers: 0x"
                    + Integer.toHexString(EGL14.eglGetError()));
        }
        long submittedNs = System.nanoTime();
        submittedFrames++;
        flushDisplayEvents(presentationTime);
        recordSwapTiming(submittedNs - swapStartNs);
        if (frameTimingListener != null) {
            frameTimingListener.onFrameSubmitted(presentationTime / 1000L, submittedNs);
        }
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private static float smoothStep(float value) {
        float clamped = clamp01(value);
        return clamped * clamped * (3f - 2f * clamped);
    }

    private static float easeOutQuart(float value) {
        float inverse = 1f - clamp01(value);
        return 1f - inverse * inverse * inverse * inverse;
    }

    private float getSwitchOldBlurRadiusPx(long nowNs) {
        long elapsedNs = Math.max(0L, nowNs - cameraSwitchStartNs);
        long expectedNs = getExpectedSwitchWaitNs();
        float targetRadius = overlayRenderer.getSwitchTargetBlurRadiusPx();
        if (elapsedNs <= expectedNs) {
            return targetRadius * easeOutQuart(elapsedNs / (float) expectedNs);
        }
        float overdue = (elapsedNs - expectedNs) / (float) expectedNs;
        return targetRadius * (float) Math.sqrt(
                1f + SWITCH_OVERDUE_BLUR_GROWTH * Math.log1p(overdue)
        );
    }

    private long getExpectedSwitchWaitNs() {
        return Math.max(SWITCH_FRAME_DELAY_MS, switchExpectedWaitMs) * 1_000_000L;
    }

    private void configureSwitchTiming(int expectedWaitMs) {
        switchExpectedWaitMs = expectedWaitMs;
        int revealMs = clamp(
                SWITCH_MAX_REVEAL_MS - Math.max(0, expectedWaitMs - 400) * 3 / 20,
                SWITCH_MIN_REVEAL_MS,
                SWITCH_MAX_REVEAL_MS
        );
        int crossfadeMs = revealMs * 45 / 100;
        switchCrossfadeDurationNs = crossfadeMs * 1_000_000L;
        switchUnblurDurationNs = (revealMs - crossfadeMs) * 1_000_000L;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    @NonNull
    private String inputFilterName() {
        return inputFilterName(sourceCropSize);
    }

    @NonNull
    private String inputFilterName(int cropSize) {
        return cropSize == outputSize ? "NEAREST" : "LINEAR";
    }

    private static long elapsedMs(long startedNs) {
        return (System.nanoTime() - startedNs) / 1_000_000L;
    }

    private void recordSwapTiming(long durationNs) {
        swapTimingFrames++;
        swapTimingTotalNs += durationNs;
        swapTimingMaxNs = Math.max(swapTimingMaxNs, durationNs);
        if (swapTimingFrames % GPU_TIMING_SAMPLE_INTERVAL == 0) {
            diagnostics.log("encoder swap: average="
                    + swapTimingTotalNs / (float) swapTimingFrames / 1_000_000f
                    + " ms, max=" + swapTimingMaxNs / 1_000_000f + " ms");
        }
    }

    private void makeCurrent() {
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            throw new IllegalStateException("Unable to make EGL context current: 0x"
                    + Integer.toHexString(EGL14.eglGetError()));
        }
    }

    private void updateOutputSize() {
        if (!EGL14.eglQuerySurface(
                eglDisplay,
                eglSurface,
                EGL14.EGL_WIDTH,
                eglSurfaceValue,
                0
        )) {
            return;
        }
        int width = eglSurfaceValue[0];
        if (!EGL14.eglQuerySurface(
                eglDisplay,
                eglSurface,
                EGL14.EGL_HEIGHT,
                eglSurfaceValue,
                0
        )) {
            return;
        }
        int height = eglSurfaceValue[0];
        if (width > 0 && height > 0 && (width != outputWidth || height != outputHeight)) {
            outputWidth = width;
            outputHeight = height;
            diagnostics.log("EGL output size changed: " + width + "x" + height);
        }
        if (previewEglSurface != EGL14.EGL_NO_SURFACE) {
            previewOutputWidth = querySurfaceValue(previewEglSurface, EGL14.EGL_WIDTH);
            previewOutputHeight = querySurfaceValue(previewEglSurface, EGL14.EGL_HEIGHT);
        }
    }

    private void releaseGl() {
        if (keyframeFrameBuffer != 0) {
            try {
                collectKeyframe();
                releaseKeyframeTarget();
            } catch (RuntimeException ignore) {
            }
            diagnostics.log("keyframes captured: " + keyframeCount);
        }
        if (turnRenderer != null) {
            try {
                turnRenderer.release();
            } catch (RuntimeException ignore) {
            }
            turnRenderer = null;
        }
        if (pipRenderer != null) {
            try {
                pipRenderer.release();
            } catch (RuntimeException ignore) {
            }
            pipRenderer = null;
        }
        if (shapeRenderer != null) {
            try {
                shapeRenderer.release();
            } catch (RuntimeException ignore) {
            }
            shapeRenderer = null;
            uploadedRadii = null;
        }
        long elapsedNs = glStartedNs == 0 ? 0 : System.nanoTime() - glStartedNs;
        diagnostics.log("GL summary: inputFrames=" + inputFrames
                + ", inputFps=" + frameRate(inputFrames, elapsedNs)
                + ", primaryInputFrames=" + primaryInputFrames
                + ", secondaryInputFrames=" + secondaryInputFrames
                + ", preOriginFrames=" + preOriginFrames
                + ", submittedFrames=" + submittedFrames
                + ", submittedFps=" + frameRate(submittedFrames, elapsedNs)
                + ", syntheticFrames=" + syntheticFrames
                + ", largeFrameGaps=" + largeFrameGaps
                + ", maxFrameGapMs=" + maximumFrameGapNs / 1_000_000f
                + ", gpuSamples=" + gpuTimingSamples
                + ", gpuAverageMs=" + (gpuTimingSamples == 0 ? "n/a"
                : gpuTimingTotalNs / (float) gpuTimingSamples / 1_000_000f)
                + ", gpuMaxMs=" + gpuTimingMaxNs / 1_000_000f
                + ", swapAverageMs=" + (swapTimingFrames == 0 ? "n/a"
                : swapTimingTotalNs / (float) swapTimingFrames / 1_000_000f)
                + ", swapMaxMs=" + swapTimingMaxNs / 1_000_000f);
        if (handler != null) {
            handler.removeCallbacks(switchFrameRunnable);
        }
        if (eglDisplay != EGL14.EGL_NO_DISPLAY
                && eglSurface != EGL14.EGL_NO_SURFACE
                && eglContext != EGL14.EGL_NO_CONTEXT) {
            EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext);
        }

        if (inputSurfaceTexture != null) {
            inputSurfaceTexture.setOnFrameAvailableListener(null);
        }
        if (secondaryInputSurfaceTexture != null) {
            secondaryInputSurfaceTexture.setOnFrameAvailableListener(null);
        }
        if (cameraSurface != null) {
            cameraSurface.release();
            cameraSurface = null;
        }
        if (inputSurfaceTexture != null) {
            inputSurfaceTexture.release();
            inputSurfaceTexture = null;
        }
        if (secondaryCameraSurface != null) {
            secondaryCameraSurface.release();
            secondaryCameraSurface = null;
        }
        if (secondaryInputSurfaceTexture != null) {
            secondaryInputSurfaceTexture.release();
            secondaryInputSurfaceTexture = null;
        }
        if (overlayRenderer != null) {
            overlayRenderer.release();
            overlayRenderer = null;
        }
        if (textureId != 0) {
            GLES20.glDeleteTextures(1, new int[]{textureId}, 0);
            textureId = 0;
        }
        if (secondaryTextureId != 0) {
            GLES20.glDeleteTextures(1, new int[]{secondaryTextureId}, 0);
            secondaryTextureId = 0;
        }

        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(
                    eglDisplay,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
            );
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface);
            }
            if (previewEglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, previewEglSurface);
            }
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext);
            }
            EGL14.eglReleaseThread();
            EGL14.eglTerminate(eglDisplay);
        }

        eglDisplay = EGL14.EGL_NO_DISPLAY;
        eglContext = EGL14.EGL_NO_CONTEXT;
        eglSurface = EGL14.EGL_NO_SURFACE;
        previewEglSurface = EGL14.EGL_NO_SURFACE;
    }

    private static void checkEglObject(boolean valid, @NonNull String message) {
        if (!valid) {
            throw new IllegalStateException(message + ": 0x"
                    + Integer.toHexString(EGL14.eglGetError()));
        }
    }

    @NonNull
    private static String frameRate(long frames, long elapsedNs) {
        return elapsedNs <= 0 ? "n/a" : String.valueOf(frames * 1_000_000_000.0 / elapsedNs);
    }
}
