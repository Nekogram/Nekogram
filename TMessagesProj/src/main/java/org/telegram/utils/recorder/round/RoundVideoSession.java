package org.telegram.utils.recorder.round;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.TextureView;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import org.telegram.tlgen.*;
import org.telegram.ui.Components.VideoPlayer;
import org.telegram.utils.roundvideo.RoundVideoDualLayout;
import org.telegram.utils.roundvideo.RoundVideoEffect;
import org.telegram.utils.roundvideo.RoundVideoShapes;
import org.telegram.utils.roundvideo.RoundVideoTimeline;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Records, previews, trims and produces a Telegram-style round video.
 *
 * <p>All public methods must be called on the main thread. UI callbacks are delivered on the
 * main thread. Output callbacks are serialized on a dedicated background thread. The host must
 * pause, finish or release an active session before losing foreground camera access.</p>
 */
public final class RoundVideoSession {

    /** Square resolution written by the video encoder. */
    public enum OutputResolution {
        /** 480 x 480 output. */
        P480(480),
        /** 360 x 360 output. */
        P360(360);

        private final int size;

        OutputResolution(int size) {
            this.size = size;
        }

        /** Returns the encoded width and height in pixels. */
        public int getSize() {
            return size;
        }
    }

    /** Preferred Camera2 source resolution relative to the encoded output. */
    public enum CameraResolution {
        /** Uses a source crop twice the output size. */
        HIGH,
        /** Uses a 720 crop for 480 output or tries 540 then 480 for 360 output. */
        MEDIUM,
        /** Prefers a source crop equal to the output size. */
        LOW
    }

    /** Camera selected for the next or current recording segment. */
    public enum CameraFacing {
        /** User-facing camera. */
        FRONT,
        /** World-facing camera. */
        BACK
    }

    /** Requested video capture and encoder frame rate. */
    public enum FrameRate {
        /** Records at 30 frames per second. */
        FPS_30(30),
        /** Requests 60 fps through regular AE ranges and falls back when either camera lacks it. */
        FPS_60(60);

        private final int value;

        FrameRate(int value) {
            this.value = value;
        }

        /** Returns the requested frames per second. */
        public int getValue() {
            return value;
        }
    }

    /** High-level lifecycle state of the session. */
    public enum State {
        /** The session is configured but has not started. */
        IDLE,
        /** Camera and codecs are being prepared. */
        STARTING,
        /** Camera and audio are being recorded. */
        RECORDING,
        /** The current segment is being finalized for preview. */
        PAUSING,
        /** The recorded snapshot is available for playback and trimming. */
        PREVIEWING,
        /** A selected range is being prepared for another segment. */
        RESUMING,
        /** The final file is being completed or rebuilt. */
        FINISHING,
        /** The final output is ready. */
        COMPLETED,
        /** An unrecoverable error ended the session. */
        ERROR,
        /** Resources were released and temporary output was cancelled. */
        RELEASED
    }

    /** Flash implementation available for the selected camera. */
    public enum FlashType {
        /** No flash implementation is available. */
        NONE,
        /** Camera2 torch mode is available. */
        TORCH,
        /** The host can provide a white-screen flash. */
        SCREEN
    }

    /** Reason why a previously announced output generation must no longer be uploaded. */
    public enum OutputInvalidationReason {
        /** A trim operation replaced the uploaded prefix. */
        TRIMMED,
        /** The final output was rebuilt without an audio track. */
        AUDIO_REMOVED,
        /** The user cancelled the recording. */
        CANCELLED,
        /** A fatal processing error invalidated the output. */
        ERROR
    }

    /** Receives state and playback events used by the UI. */
    public interface Listener {
        /** Called whenever the public state snapshot changes. */
        default void onStateChanged(@NonNull StateInfo stateInfo) {}

        /** Called when camera-specific controls become available or change. */
        default void onCameraCapabilitiesChanged(@NonNull CameraCapabilities capabilities) {}

        /** Called before the active Camera2 device starts changing. */
        default void onCameraSwitchStarted(@NonNull CameraFacing facing) {}

        /** Called after the requested camera capture session has been configured. */
        default void onCameraSwitchCompleted(@NonNull CameraFacing facing) {}

        /** Called when the preview renders the first frame from the switched camera. */
        default void onCameraSwitchFirstFrame() {}

        default void onLivePreviewFirstFrame() {}

        /** Called after a playable snapshot has been attached to the preview TextureView. */
        default void onPreviewReady(long durationMs, long trimStartMs, long trimEndMs) {}

        /** Called when recorded-video playback renders its first frame. */
        default void onPreviewFirstFrame() {}

        /** Called when recorded-video playback starts or pauses. */
        default void onPreviewPlaybackChanged(boolean playing) {}

        /** Called at most thirty times per second while recorded-video playback is active. */
        default void onPreviewProgress(long positionMs, long durationMs) {}

        /** Called after the final output generation has been completed. */
        default void onCompleted(@NonNull Result result) {}

        /** Called after an unrecoverable camera, codec, playback or file error. */
        default void onError(@NonNull Exception error) {}
    }

    /** Receives stable ranges of the growing MP4 output. */
    public interface OutputListener {
        /** Called before ranges from a new output generation are announced. */
        default void onOutputStarted(long outputId, @NonNull File file) {}

        /** Called when the specified immutable file range is ready to be read and uploaded. */
        default void onBytesAvailable(
                long outputId,
                @NonNull File file,
                long offset,
                long length
        ) {}

        /** Called when all data previously announced for an output generation is obsolete. */
        default void onOutputInvalidated(
                long outputId,
                @NonNull OutputInvalidationReason reason
        ) {}

        /** Called after the final MP4 metadata has been written. */
        default void onOutputCompleted(
                long outputId,
                @NonNull File file,
                long finalSize,
                long durationMs,
                boolean hasAudio
        ) {}

        /** Called when an output generation cannot be written. */
        default void onOutputError(long outputId, @NonNull Exception error) {}
    }

    /** Applies and restores the UI implementation of the front-camera screen flash. */
    public interface ScreenFlashController {
        /** Enables or disables the white overlay and maximum window brightness. */
        void setScreenFlashEnabled(boolean enabled);
    }

    /** Builds an immutable round-video session configuration. */
    public static final class Builder {
        private final Context context;
        private final TextureView previewView;
        private File outputDirectory;
        private CameraFacing initialFacing;
        private OutputResolution outputResolution;
        private CameraResolution cameraResolution;
        private FrameRate frameRate;
        private int videoBitrate;
        private long maximumDurationMs = DEFAULT_MAXIMUM_DURATION_MS;
        private boolean compositionEnabled = true;
        private boolean appendOnlyOutput;
        private boolean displayMetadata;
        private Listener listener;
        private OutputListener outputListener;
        private ScreenFlashController screenFlashController;

        /** Creates a builder attached to a UI-owned preview TextureView. */
        public Builder(@NonNull Context context, @NonNull TextureView previewView) {
            this.context = context;
            this.previewView = previewView;
        }

        /** Sets the camera opened for the first recording segment. */
        public @NonNull Builder setInitialFacing(@NonNull CameraFacing facing) {
            initialFacing = facing;
            return this;
        }

        /** Sets the required square encoder resolution. */
        public @NonNull Builder setOutputResolution(@NonNull OutputResolution resolution) {
            outputResolution = resolution;
            return this;
        }

        /** Sets the required AVC bitrate in bits per second. */
        public @NonNull Builder setVideoBitrate(int bitrate) {
            videoBitrate = bitrate;
            return this;
        }

        /** Sets the preferred camera source tier. */
        public @NonNull Builder setCameraResolution(@NonNull CameraResolution resolution) {
            cameraResolution = resolution;
            return this;
        }

        /** Sets the required capture frame-rate policy. */
        public @NonNull Builder setFrameRate(@NonNull FrameRate rate) {
            frameRate = rate;
            return this;
        }

        /** Sets the maximum retained recording duration. */
        public @NonNull Builder setMaximumDurationMs(long durationMs) {
            maximumDurationMs = durationMs;
            return this;
        }

        /** Enables the circular blur, dimming and Telegram overlays. */
        public @NonNull Builder setCompositionEnabled(boolean enabled) {
            compositionEnabled = enabled;
            return this;
        }

        /**
         * Makes every byte reported to the output listener final: the MP4 data is split into
         * closed mdat boxes instead of one box whose header is patched when the file finishes.
         * Needed only for an encrypted upload, which cannot re-send the first part; many small
         * mdat boxes make streaming players read the whole file before they reach the moov box.
         */
        public @NonNull Builder setAppendOnlyOutput(boolean enabled) {
            appendOnlyOutput = enabled;
            return this;
        }

        /**
         * Records how the round is shown (shapes, both cameras) as display metadata of the file, in larger frames on
         * devices that can show both cameras; otherwise one camera in a plain round.
         */
        public @NonNull Builder setDisplayMetadataEnabled(boolean enabled) {
            displayMetadata = enabled;
            return this;
        }

        /** Sets the directory used for output generations and preview snapshots. */
        public @NonNull Builder setOutputDirectory(@NonNull File directory) {
            outputDirectory = directory;
            return this;
        }

        /** Sets the required listener receiving main-thread session events. */
        public @NonNull Builder setListener(@NonNull Listener value) {
            listener = value;
            return this;
        }

        /** Sets the required listener receiving serialized growing-file events. */
        public @NonNull Builder setOutputListener(@NonNull OutputListener value) {
            outputListener = value;
            return this;
        }

        /** Sets the optional host implementation of the front-camera screen flash. */
        public @NonNull Builder setScreenFlashController(@Nullable ScreenFlashController value) {
            screenFlashController = value;
            return this;
        }

        /** Validates the required options and creates the session. */
        public @NonNull RoundVideoSession build() {
            if (initialFacing == null) throw new IllegalStateException("Initial camera is required");
            if (outputResolution == null) throw new IllegalStateException("Output resolution is required");
            if (videoBitrate <= 0) throw new IllegalStateException("Video bitrate is required");
            if (cameraResolution == null) throw new IllegalStateException("Camera resolution is required");
            if (frameRate == null) throw new IllegalStateException("Frame rate is required");
            if (maximumDurationMs <= 0) throw new IllegalStateException("Invalid duration limit");
            if (listener == null) throw new IllegalStateException("Session listener is required");
            if (outputListener == null) throw new IllegalStateException("Output listener is required");
            return new RoundVideoSession(this);
        }
    }

    /** Immutable state used to drive UI controls and recording progress. */
    public static final class StateInfo {
        private final State state;
        private final long recordedDurationMs;
        private final long recordingStartedAtRealtimeMs;
        private final long maximumDurationMs;
        private final long trimStartMs;
        private final long trimEndMs;
        private final boolean previewPlaying;
        private final boolean cameraSwitching;
        private final boolean flashEnabled;
        private final float zoomProgress;

        private StateInfo(
                State state,
                long recordedDurationMs,
                long recordingStartedAtRealtimeMs,
                long maximumDurationMs,
                long trimStartMs,
                long trimEndMs,
                boolean previewPlaying,
                boolean cameraSwitching,
                boolean flashEnabled,
                float zoomProgress
        ) {
            this.state = state;
            this.recordedDurationMs = recordedDurationMs;
            this.recordingStartedAtRealtimeMs = recordingStartedAtRealtimeMs;
            this.maximumDurationMs = maximumDurationMs;
            this.trimStartMs = trimStartMs;
            this.trimEndMs = trimEndMs;
            this.previewPlaying = previewPlaying;
            this.cameraSwitching = cameraSwitching;
            this.flashEnabled = flashEnabled;
            this.zoomProgress = zoomProgress;
        }

        /** Returns the high-level lifecycle state. */
        public @NonNull State getState() { return state; }

        /** Returns the duration committed before the active recording segment. */
        public long getRecordedDurationMs() { return recordedDurationMs; }

        /** Returns the elapsed-realtime origin of the active recording segment. */
        public long getRecordingStartedAtRealtimeMs() { return recordingStartedAtRealtimeMs; }

        /** Returns the hard recording-duration limit. */
        public long getMaximumDurationMs() { return maximumDurationMs; }

        /** Returns the selected preview range start. */
        public long getTrimStartMs() { return trimStartMs; }

        /** Returns the selected preview range end. */
        public long getTrimEndMs() { return trimEndMs; }

        /** Returns whether the recorded preview is playing. */
        public boolean isPreviewPlaying() { return previewPlaying; }

        /** Returns whether an active camera change is in progress. */
        public boolean isCameraSwitching() { return cameraSwitching; }

        /** Returns whether torch or screen flash is enabled. */
        public boolean isFlashEnabled() { return flashEnabled; }

        /** Returns normalized zoom in the inclusive range from zero to one. */
        public float getZoomProgress() { return zoomProgress; }

        /** Returns whether recording can be paused now. */
        public boolean canPauseRecording() { return state == State.RECORDING; }

        /** Returns whether another recording segment can be started. */
        public boolean canResumeRecording() {
            return state == State.PREVIEWING && trimEndMs - trimStartMs < maximumDurationMs;
        }

        /** Returns whether playback and trimming controls are available. */
        public boolean canControlPreview() { return state == State.PREVIEWING; }

        /** Returns whether zoom, flash and live camera switching are available. */
        public boolean canControlCamera() { return state == State.RECORDING && !cameraSwitching; }

        /** Returns whether the current recording can be finalized. */
        public boolean canFinish() { return state == State.RECORDING || state == State.PREVIEWING; }
    }

    /** Immutable capabilities of the selected Camera2 device. */
    public static final class CameraCapabilities {
        private final CameraFacing requestedFacing;
        private final CameraFacing activeFacing;
        private final CameraResolution requestedResolution;
        private final CameraResolution activeResolution;
        private final FrameRate requestedFrameRate;
        private final FrameRate activeFrameRate;
        private final FlashType flashType;
        private final float maximumZoomRatio;

        private CameraCapabilities(
                CameraFacing requestedFacing,
                CameraFacing activeFacing,
                CameraResolution requestedResolution,
                CameraResolution activeResolution,
                FrameRate requestedFrameRate,
                FrameRate activeFrameRate,
                FlashType flashType,
                float maximumZoomRatio
        ) {
            this.requestedFacing = requestedFacing;
            this.activeFacing = activeFacing;
            this.requestedResolution = requestedResolution;
            this.activeResolution = activeResolution;
            this.requestedFrameRate = requestedFrameRate;
            this.activeFrameRate = activeFrameRate;
            this.flashType = flashType;
            this.maximumZoomRatio = maximumZoomRatio;
        }

        /** Returns the camera requested for the current or next segment. */
        public @NonNull CameraFacing getRequestedFacing() { return requestedFacing; }

        /** Returns the configured camera, or null before Camera2 is ready. */
        public @Nullable CameraFacing getActiveFacing() { return activeFacing; }

        /** Returns the source resolution requested when the session was created. */
        public @NonNull CameraResolution getRequestedResolution() { return requestedResolution; }

        /** Returns the selected source resolution, or null before Camera2 is ready. */
        public @Nullable CameraResolution getActiveResolution() { return activeResolution; }

        /** Returns the frame-rate policy requested when the session was created. */
        public @NonNull FrameRate getRequestedFrameRate() { return requestedFrameRate; }

        /** Returns the negotiated frame rate, or null before Camera2 is ready. */
        public @Nullable FrameRate getActiveFrameRate() { return activeFrameRate; }

        /** Returns the flash implementation available for the configured camera. */
        public @NonNull FlashType getFlashType() { return flashType; }

        /** Returns the maximum zoom ratio exposed by the normalized zoom control. */
        public float getMaximumZoomRatio() { return maximumZoomRatio; }

        /** Returns whether the configured camera supports zoom. */
        public boolean isZoomSupported() { return maximumZoomRatio > 1f; }
    }

    /** Immutable description of the completed output file. */
    public static final class Result {
        private final long outputId;
        private final File file;
        private final long durationMs;
        private final boolean hasAudio;
        private final FrameRate frameRate;
        private final int frameWidth;
        private final int frameHeight;
        private final TLGen_VideoMessageDisplayMetadata displayMetadata;

        private Result(
                long outputId,
                File file,
                long durationMs,
                boolean hasAudio,
                FrameRate frameRate,
                int frameWidth,
                int frameHeight,
                @Nullable TLGen_VideoMessageDisplayMetadata displayMetadata
        ) {
            this.outputId = outputId;
            this.file = file;
            this.durationMs = durationMs;
            this.hasAudio = hasAudio;
            this.frameRate = frameRate;
            this.frameWidth = frameWidth;
            this.frameHeight = frameHeight;
            this.displayMetadata = displayMetadata;
        }

        public int getFrameWidth() { return frameWidth; }

        public int getFrameHeight() { return frameHeight; }

        /** Returns how the round is shown, or null for a plain round. */
        public @Nullable TLGen_VideoMessageDisplayMetadata getDisplayMetadata() { return displayMetadata; }

        /** Returns the final output generation identifier. */
        public long getOutputId() { return outputId; }

        /** Returns the finalized MP4 file. */
        public @NonNull File getFile() { return file; }

        /** Returns the finalized media duration. */
        public long getDurationMs() { return durationMs; }

        /** Returns whether the final MP4 contains an audio track. */
        public boolean hasAudio() { return hasAudio; }

        /** Returns the negotiated frame rate used by the encoder. */
        public @NonNull FrameRate getFrameRate() { return frameRate; }
    }

    private static final long DEFAULT_MAXIMUM_DURATION_MS = 60_000L;
    /** Timescale of the video track MP4Builder writes, the unit of the display events' pts. */
    private static final int VIDEO_TIMESCALE = 90_000;
    private static final long MINIMUM_TRIM_DURATION_MS = 800L;
    private static final long PREVIEW_PROGRESS_DELAY_MS = 33L;

    private final Context context;
    private final TextureView previewView;
    private final File outputDirectory;
    private final Listener listener;
    private final OutputListener outputListener;
    private final ScreenFlashController screenFlashController;
    private final Object outputLock = new Object();
    private final Matrix identityPreviewTransform = new Matrix();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService fileExecutor = Executors.newSingleThreadExecutor(
            runnable -> new Thread(runnable, "RoundVideoFiles")
    );
    private final ExecutorService outputExecutor = Executors.newSingleThreadExecutor(
            runnable -> new Thread(runnable, "RoundVideoOutput")
    );
    private final RoundVideoCameraController cameraController;
    private final RoundVideoDisplayState displayState = new RoundVideoDisplayState();
    @Nullable
    private final RoundVideoDisplayLog displayLog;
    private final RoundVideoDiagnostics diagnostics;
    private final OutputResolution outputResolution;
    private final int videoBitrate;
    private final CameraResolution requestedCameraResolution;
    private final FrameRate requestedFrameRate;
    private final boolean compositionEnabled;
    private final boolean appendOnlyOutput;
    private final long maximumDurationMs;

    private State state = State.IDLE;
    private CameraFacing requestedFacing;
    private CameraFacing activeFacing;
    private CameraResolution activeCameraResolution;
    private FrameRate activeFrameRate;
    private FlashType flashType = FlashType.NONE;
    private float maximumZoomRatio = 1f;
    private float zoomProgress;
    private boolean flashEnabled;
    private boolean flashRestoreAfterSwitch;
    private CameraFacing mainFacing;
    private boolean screenFlashEnabled;
    private boolean cameraSwitching;
    private boolean previewPlaying;
    private boolean finishAfterCameraStops;
    private boolean finishWithAudio;
    private boolean cancelAfterCameraStops;
    private boolean pauseAfterRecordingStarts;
    private boolean cameraStopPending;
    private boolean cleanupStarted;
    /** The host released the session while FINISHING; resources go once the output completes. */
    private boolean releaseAfterCompletion;
    private volatile boolean cancelRequested;
    private long recordedDurationMs;
    private long recordingStartedAtRealtimeMs;
    private static final int MAX_KEYFRAMES = 48;
    private final ArrayList<Bitmap> keyframes = new ArrayList<>();
    private final ArrayList<Long> keyframeTimesUs = new ArrayList<>();
    private long keyframeSpacingUs;
    private long trimStartMs;
    private long trimEndMs;
    private long nextOutputId = 1;
    private long previewSnapshotStartedNs;
    private long previewSourceDurationMs;
    private int pauseCount;
    private int resumeCount;
    private int cameraSwitchCount;
    private boolean summaryLogged;
    private volatile OutputGeneration outputGeneration;
    private volatile RoundVideoMp4Writer writer;
    private volatile File previewFile;
    private ExoPlayer player;

    private final Runnable durationLimitRunnable = () -> {
        if (state == State.RECORDING) pauseRecording();
    };

    private final Runnable previewProgressRunnable = new Runnable() {
        @Override
        public void run() {
            if (state != State.PREVIEWING || player == null || !previewPlaying) return;
            long positionMs = player.getCurrentPosition();
            if (positionMs < trimStartMs || positionMs >= trimEndMs) {
                player.seekTo(trimStartMs);
                positionMs = trimStartMs;
            }
            listener.onPreviewProgress(positionMs, recordedDurationMs);
            mainHandler.postDelayed(this, PREVIEW_PROGRESS_DELAY_MS);
        }
    };

    private RoundVideoSession(@NonNull Builder builder) {
        requireMainThread();
        Context context = builder.context;
        Context applicationContext = context.getApplicationContext();
        this.context = applicationContext == null ? context : applicationContext;
        previewView = builder.previewView;
        outputDirectory = builder.outputDirectory == null
                ? this.context.getCacheDir()
                : builder.outputDirectory;
        requestedFacing = builder.initialFacing;
        outputResolution = builder.outputResolution;
        videoBitrate = builder.videoBitrate;
        requestedCameraResolution = builder.cameraResolution;
        requestedFrameRate = builder.frameRate;
        maximumDurationMs = builder.maximumDurationMs;
        compositionEnabled = builder.compositionEnabled;
        appendOnlyOutput = builder.appendOnlyOutput;
        listener = builder.listener;
        outputListener = builder.outputListener;
        screenFlashController = builder.screenFlashController;
        diagnostics = new RoundVideoDiagnostics();
        diagnostics.log("session created: device=" + Build.MANUFACTURER + " " + Build.MODEL
                + ", sdk=" + Build.VERSION.SDK_INT
                + ", output=" + outputResolution.getSize() + "x" + outputResolution.getSize()
                + ", bitrate=" + videoBitrate
                + ", cameraMode=" + requestedCameraResolution
                + ", fps=" + requestedFrameRate.getValue()
                + ", composition=" + compositionEnabled
                + ", appendOnlyOutput=" + appendOnlyOutput
                + ", facing=" + requestedFacing
                + ", maxDurationMs=" + maximumDurationMs);
        cameraController = new RoundVideoCameraController(
                this.context,
                previewView,
                outputResolution,
                videoBitrate,
                requestedCameraResolution,
                requestedFrameRate,
                compositionEnabled,
                diagnostics,
                cameraCallback
        );
        displayLog = builder.displayMetadata ? new RoundVideoDisplayLog() : null;
        if (displayLog != null) {
            cameraController.setDisplay(displayState, displayLog);
        }
    }

    /** Opens the requested camera and starts recording after its first frame arrives. */
    @MainThread
    public boolean start() {
        requireMainThread();
        flushPendingPlayerRelease();
        if (state != State.IDLE) return false;
        try {
            diagnostics.log("start requested");
            createOutputGeneration(true);
            setState(State.STARTING);
            cameraController.startSegment(writer, 0, requestedFacing);
            return true;
        } catch (Exception e) {
            fail(asException(e));
            return false;
        }
    }

    /** Finalizes the current segment and starts recorded-video preview. */
    @MainThread
    public boolean pauseRecording() {
        requireMainThread();
        if (state != State.RECORDING) return false;
        recordedDurationMs = getRecordedDurationMs();
        pauseCount++;
        diagnostics.log("pause requested: durationMs=" + recordedDurationMs);
        disableCameraEffects();
        mainHandler.removeCallbacks(durationLimitRunnable);
        setState(State.PAUSING);
        cameraStopPending = cameraController.stopSegment();
        if (!cameraStopPending) fail(new IllegalStateException("Unable to stop the camera segment"));
        return true;
    }

    /** A stop while the camera is still starting: the segment is paused for preview as soon as it records. */
    @MainThread
    public boolean pauseWhenRecordingStarts() {
        requireMainThread();
        if (state != State.STARTING && state != State.RESUMING) return false;
        diagnostics.log("pause requested while starting: state=" + state);
        pauseAfterRecordingStarts = true;
        return true;
    }

    /** Applies the selected trim range and continues recording with the requested camera. */
    @MainThread
    public boolean resumeRecording() {
        requireMainThread();
        if (state != State.PREVIEWING || trimEndMs - trimStartMs >= maximumDurationMs) return false;
        resumeCount++;
        pauseAfterRecordingStarts = false;
        diagnostics.log("resume requested: trim=" + trimStartMs + ".." + trimEndMs
                + ", sourceDurationMs=" + recordedDurationMs);
        releasePlayer();
        setState(State.RESUMING);
        rebuildForResume();
        return true;
    }

    /** Updates the selected recorded-video range used by preview, resume and finish. */
    @MainThread
    public boolean setTrimRange(long startMs, long endMs) {
        requireMainThread();
        if (state != State.PREVIEWING) return false;
        long clampedStart = clamp(startMs, 0, recordedDurationMs);
        long clampedEnd = clamp(endMs, clampedStart, recordedDurationMs);
        if (clampedEnd - clampedStart < Math.min(MINIMUM_TRIM_DURATION_MS, recordedDurationMs)) {
            return false;
        }
        trimStartMs = clampedStart;
        trimEndMs = clampedEnd;
        if (player != null) player.seekTo(trimStartMs);
        listener.onPreviewProgress(trimStartMs, recordedDurationMs);
        notifyState();
        return true;
    }

    /** Starts or resumes playback of the currently selected recorded-video range. */
    @MainThread
    public boolean playPreview() {
        requireMainThread();
        if (state != State.PREVIEWING || player == null) return false;
        long position = player.getCurrentPosition();
        if (position < trimStartMs || position >= trimEndMs) player.seekTo(trimStartMs);
        player.play();
        updatePreviewPlaying(true);
        return true;
    }

    /** Pauses recorded-video playback without leaving PREVIEWING state. */
    @MainThread
    public boolean pausePreview() {
        requireMainThread();
        if (state != State.PREVIEWING || player == null) return false;
        player.pause();
        updatePreviewPlaying(false);
        listener.onPreviewProgress(player.getCurrentPosition(), recordedDurationMs);
        return true;
    }

    /** Mutes or restores audio only for local recorded-video preview playback. */
    @MainThread
    public boolean setPreviewMuted(boolean muted) {
        requireMainThread();
        if (state != State.PREVIEWING || player == null) return false;
        player.setVolume(muted ? 0f : 1f);
        return true;
    }

    /** Seeks recorded-video playback inside the currently selected trim range. */
    @MainThread
    public boolean seekPreview(long positionMs) {
        requireMainThread();
        if (state != State.PREVIEWING || player == null) return false;
        long position = clamp(positionMs, trimStartMs, Math.max(trimStartMs, trimEndMs - 1));
        player.seekTo(position);
        listener.onPreviewProgress(position, recordedDurationMs);
        return true;
    }

    /** Selects the camera used immediately or when the next segment starts. */
    @MainThread
    public boolean setCameraFacing(@NonNull CameraFacing facing) {
        requireMainThread();
        if (isTerminalState()) return false;
        if (requestedFacing == facing) return true;
        diagnostics.log("camera facing requested: " + requestedFacing + " -> " + facing
                + ", state=" + state);
        requestedFacing = facing;
        if (state == State.RECORDING || state == State.STARTING) {
            final boolean keepFlash = flashEnabled;
            disableCameraEffects();
            flashRestoreAfterSwitch = keepFlash && state == State.RECORDING;
            cameraSwitching = cameraController.setCameraFacing(facing);
        }
        notifyCapabilities();
        notifyState();
        return true;
    }

    /** Whether both cameras run at once, so a dual PiP can be shown and recorded. */
    @MainThread
    public boolean isDualPipAvailable() {
        return cameraController.isDualActive() && cameraController.isDualRecordable();
    }

    /** Both cameras at once cannot be had in this session, so there is nothing to offer. */
    @MainThread
    public boolean isDualRuledOut() {
        return cameraController.isDualRuledOut();
    }

    /** The same, known for the device before any session. */
    public static boolean isDualRuledOutByDevice(@NonNull Context context) {
        return RoundVideoCameraController.isDualRuledOutByDevice(context);
    }

    /** The dual PiP drawn over the preview; see RoundVideoGlProcessor#setDualPip. */
    @MainThread
    public void setDualPip(boolean on, float cx, float cy, float radius, float alpha, float swap) {
        cameraController.setDualPip(on, cx, cy, radius, alpha, swap);
    }

    /** The view has shown GL's first frame with the dual PiP and its own cut. */
    public boolean isPipCutShown() {
        return cameraController.isPipCutShown();
    }

    /** The swap's clock on screen: from {@code from} to {@code to} since {@code startUptimeMs}. */
    @MainThread
    public void setDualSwapTimeline(float from, float to, long startUptimeMs) {
        cameraController.setDualSwapTimeline(from, to, startUptimeMs);
    }

    /** The round's shape, one of {@link RoundVideoShapes}, recorded from the next frame. */
    @MainThread
    public void setDisplayShape(int shape) {
        displayState.shape = shape;
    }

    /** Both cameras are shown, the other one in the window; {@code swapped}: the other one is the main picture. */
    @MainThread
    public void setDisplayDual(boolean dual, boolean swapped) {
        displayState.layout = (dual ? RoundVideoDisplayState.DUAL : 0) | (swapped ? RoundVideoDisplayState.SWAPPED : 0);
    }

    /** The window's corner, one of the {@link RoundVideoDualLayout} corners, where it rests when not dragged. */
    @MainThread
    public void setDisplayPipCorner(int corner) {
        displayState.corner = corner;
    }

    /** The window follows the finger to {@code x, y} (parts of the round's side) while {@code dragging}. */
    @MainThread
    public void setDisplayPipDrag(boolean dragging, float x, float y) {
        displayState.pipX = x;
        displayState.pipY = y;
        displayState.dragging = dragging;
    }

    /** The next camera switch is the user's: it turns over (others are a plain cut). */
    @MainThread
    public void armFlip() {
        cameraController.armFlip();
    }

    /** The preview's shape (RoundVideoShapes radii, a new array per change; null: circle). */
    @MainThread
    public void setShapeRadii(@Nullable float[] radii) {
        cameraController.setShapeRadii(radii);
    }

    /** What the window spends drawing a frame with the preview in it, for the pace of the camera switch's turn. */
    @MainThread
    public void setWindowFrameCost(long costNs) {
        cameraController.setWindowFrameCost(costNs);
    }

    /** The camera switch's turn is on screen: it draws its own (turning) outline. */
    public boolean isShapeTurning() {
        return cameraController.isShapeTurning();
    }

    /** While set, the on-screen preview is left uncut: the view clips it at the display's rate. */
    public void setPreviewShapeByView(boolean byView) {
        cameraController.setPreviewShapeByView(byView);
    }

    /** Applies normalized camera zoom in the inclusive range from zero to one. */
    @MainThread
    public boolean setZoom(float progress) {
        requireMainThread();
        if (state != State.RECORDING || cameraSwitching) return false;
        zoomProgress = clamp(progress, 0f, 1f);
        return cameraController.setZoom(zoomProgress);
    }

    /** Enables the torch of the camera drawn large, or the screen flash when that one is the front camera. */
    @MainThread
    public boolean setFlashEnabled(boolean enabled) {
        requireMainThread();
        if (state != State.RECORDING || cameraSwitching || flashType == FlashType.NONE) return false;
        flashEnabled = enabled;
        applyFlash();
        notifyState();
        return true;
    }

    /** The camera drawn large (the dual PiP swapped: the standby one); the flash follows it. */
    @MainThread
    public void setMainFacing(@Nullable CameraFacing facing) {
        requireMainThread();
        if (mainFacing == facing) return;
        mainFacing = facing;
        if (activeFacing == null) return;
        updateFlashType();
        notifyCapabilities();
        if (flashEnabled && state == State.RECORDING && !cameraSwitching) {
            if (flashType == FlashType.NONE) flashEnabled = false;
            applyFlash();
            notifyState();
        }
    }

    private CameraFacing flashFacing() {
        return mainFacing != null && cameraController.isDualActive() ? mainFacing : activeFacing;
    }

    private void updateFlashType() {
        final CameraFacing target = flashFacing();
        if (target == CameraFacing.FRONT) {
            flashType = screenFlashController == null ? FlashType.NONE : FlashType.SCREEN;
        } else if (target == activeFacing) {
            flashType = activeTorchAvailable ? FlashType.TORCH : FlashType.NONE;
        } else {
            flashType = FlashType.TORCH;
        }
    }

    private boolean activeTorchAvailable;

    private void applyFlash() {
        final CameraFacing target = flashFacing();
        final boolean on = flashEnabled && flashType != FlashType.NONE;
        diagnostics.log("flash applied: enabled=" + on + ", target=" + target + ", active=" + activeFacing + ", type=" + flashType);
        setScreenFlashEnabled(on && target == CameraFacing.FRONT);
        cameraController.setTorchEnabled(on && target == CameraFacing.BACK && target == activeFacing);
        cameraController.setStandbyTorchEnabled(on && target == CameraFacing.BACK && target != activeFacing);
    }

    /** Finalizes the selected recording and optionally removes its audio track. */
    @MainThread
    public boolean finish(boolean includeAudio) {
        requireMainThread();
        if (state != State.RECORDING && state != State.PREVIEWING) return false;
        diagnostics.log("finish requested: state=" + state
                + ", includeAudio=" + includeAudio
                + ", durationMs=" + getRecordedDurationMs()
                + ", trim=" + trimStartMs + ".." + trimEndMs);
        finishWithAudio = includeAudio;
        if (state == State.RECORDING) {
            recordedDurationMs = getRecordedDurationMs();
            finishAfterCameraStops = true;
            disableCameraEffects();
            mainHandler.removeCallbacks(durationLimitRunnable);
            setState(State.FINISHING);
            cameraStopPending = cameraController.stopSegment();
            if (!cameraStopPending) fail(new IllegalStateException("Unable to stop the camera segment"));
        } else {
            releasePlayerLater();
            setState(State.FINISHING);
            finishFromPreview(includeAudio);
        }
        return true;
    }

    /** Cancels the session, invalidates upload data and deletes temporary media. */
    @MainThread
    public boolean cancel() {
        requireMainThread();
        if (state == State.RELEASED || state == State.COMPLETED) return false;
        diagnostics.log("cancel requested: state=" + state);
        // A generation completed on the output thread is still cancellable until its result is
        // delivered on the main thread, which happens together with the COMPLETED state.
        cancelOutput(OutputInvalidationReason.CANCELLED, true);
        disableCameraEffects();
        releasePlayerLater();
        setState(State.RELEASED);
        if (cameraStopPending || cameraController.stopSegment()) {
            cameraStopPending = true;
            cancelAfterCameraStops = true;
        } else {
            finishCancellation();
        }
        return true;
    }

    /**
     * Releases UI, camera and playback resources. Active recordings are cancelled. A release
     * while the final output is being produced keeps finishing detached from the host, so the
     * completed output is still delivered, and releases the session right after that.
     */
    @MainThread
    public void release() {
        requireMainThread();
        if (state == State.RELEASED) {
            if (!cleanupStarted) finishCancellation();
            return;
        }
        if (state == State.FINISHING) {
            if (releaseAfterCompletion) return;
            releaseAfterCompletion = true;
            diagnostics.log("release deferred: output is still finishing");
            disableCameraEffects();
            releasePlayer();
            return;
        }
        if (state != State.COMPLETED) {
            cancel();
            return;
        }
        disableCameraEffects();
        releasePlayer();
        cameraController.release();
        cleanupStarted = true;
        setState(State.RELEASED);
        logSummary("released");
        shutdownExecutors();
    }

    /** Returns the latest immutable session state. */
    @MainThread
    public @NonNull StateInfo getStateInfo() {
        requireMainThread();
        return createStateInfo();
    }

    /** Returns the current finalized preview snapshot, or null outside preview mode. */
    @MainThread
    public @Nullable File getPreviewFile() {
        requireMainThread();
        return previewFile;
    }

    /** Returns the immutable encoded output resolution. */
    public @NonNull OutputResolution getOutputResolution() {
        return outputResolution;
    }

    /** Returns the immutable AVC bitrate in bits per second. */
    public int getVideoBitrate() {
        return videoBitrate;
    }

    /** Returns the requested frame-rate policy. */
    public @NonNull FrameRate getRequestedFrameRate() {
        return requestedFrameRate;
    }

    /** Returns the negotiated frame rate, or null before Camera2 configuration completes. */
    public @Nullable FrameRate getActiveFrameRate() {
        return activeFrameRate;
    }

    /** Returns the current recording duration, including the active segment. */
    @MainThread
    public long getRecordedDurationMs() {
        requireMainThread();
        if (state != State.RECORDING) return recordedDurationMs;
        return Math.min(
                maximumDurationMs,
                recordedDurationMs + SystemClock.elapsedRealtime() - recordingStartedAtRealtimeMs
        );
    }

    private final RoundVideoCameraController.Callback cameraCallback =
            new RoundVideoCameraController.Callback() {
                @Override
                public void onConfigured(
                        @NonNull RoundVideoCameraController.CameraInfo info,
                        boolean cameraSwitch
                ) {
                    mainHandler.post(() -> handleCameraConfigured(info, cameraSwitch));
                }

                @Override
                public void onRecordingStarted() {
                    mainHandler.post(RoundVideoSession.this::handleRecordingStarted);
                }

                @Override
                public void onCameraSwitchStarted(@NonNull CameraFacing facing) {
                    mainHandler.post(() -> {
                        cameraSwitchCount++;
                        cameraSwitching = true;
                        diagnostics.log("camera switch started: target=" + facing);
                        listener.onCameraSwitchStarted(facing);
                        notifyState();
                    });
                }

                @Override
                public void onCameraSwitchFirstFrame() {
                    mainHandler.post(listener::onCameraSwitchFirstFrame);
                }

                @Override
                public void onLivePreviewFirstFrame() {
                    mainHandler.post(listener::onLivePreviewFirstFrame);
                }

                @Override
                public void onRecordingStopped() {
                    mainHandler.post(RoundVideoSession.this::handleRecordingStopped);
                }

                @Override
                public void onKeyframe(long timelineUs, @NonNull Bitmap bitmap) {
                    mainHandler.post(() -> addKeyframe(timelineUs, bitmap));
                }

                @Override
                public void onSegmentInterrupted(@NonNull Exception error) {
                    mainHandler.post(() -> handleSegmentInterrupted(error));
                }

                @Override
                public void onError(@NonNull Exception error) {
                    mainHandler.post(() -> handleSegmentError(error));
                }
            };

    private void handleCameraConfigured(
            @NonNull RoundVideoCameraController.CameraInfo info,
            boolean cameraSwitch
    ) {
        if (isTerminalState()) return;
        activeFacing = info.facing;
        activeCameraResolution = info.cameraResolution;
        activeFrameRate = info.frameRate;
        maximumZoomRatio = info.maximumZoomRatio;
        activeTorchAvailable = info.torchAvailable;
        updateFlashType();
        notifyCapabilities();
        diagnostics.log("camera configured: facing=" + info.facing
                + ", mode=" + info.cameraResolution
                + ", recording=" + info.recordingSize
                + ", fps=" + info.frameRate.getValue()
                + ", maxZoom=" + maximumZoomRatio
                + ", flash=" + flashType
                + ", switch=" + cameraSwitch);
        if (cameraSwitch || cameraSwitching) {
            cameraSwitching = false;
            if (flashRestoreAfterSwitch && state == State.RECORDING && flashType != FlashType.NONE) {
                flashEnabled = true;
                applyFlash();
            }
            flashRestoreAfterSwitch = false;
            listener.onCameraSwitchCompleted(info.facing);
            notifyState();
        }
    }

    private void handleRecordingStarted() {
        if (state != State.STARTING && state != State.RESUMING) return;
        recordingStartedAtRealtimeMs = SystemClock.elapsedRealtime();
        diagnostics.log("recording started: retainedDurationMs=" + recordedDurationMs);
        setState(State.RECORDING);
        long remaining = maximumDurationMs - recordedDurationMs;
        if (remaining <= 0 || pauseAfterRecordingStarts) {
            pauseAfterRecordingStarts = false;
            pauseRecording();
        } else {
            mainHandler.postDelayed(durationLimitRunnable, remaining);
        }
    }

    /** Ends the active segment early and previews what was recorded instead of failing. */
    private void handleSegmentInterrupted(@NonNull Exception error) {
        diagnostics.error("recording segment interrupted in state=" + state, error);
        if (state == State.RECORDING) {
            pauseRecording();
        } else if (state == State.STARTING) {
            pauseAfterRecordingStarts = true;
        }
    }

    /**
     * An error of the camera or the encoders ends only the segment it happened in: what is
     * already recorded is previewed. Nothing recorded, or a second error while the failed
     * segment stops, fails the session.
     */
    private void handleSegmentError(@NonNull Exception error) {
        if (state == State.RECORDING) {
            diagnostics.error("recording segment failed", error);
            segmentFailed = true;
            pauseRecording();
        } else if (state == State.STARTING && recordedDurationMs > 0) {
            diagnostics.error("resumed segment failed to start", error);
            segmentFailed = true;
            pauseAfterRecordingStarts = false;
            setState(State.PAUSING);
            cameraStopPending = cameraController.stopSegment();
            if (!cameraStopPending) createPreviewSnapshot();
        } else if (state == State.PAUSING && segmentFailed) {
            diagnostics.error("error while the failed segment stops", error);
        } else {
            fail(error);
        }
    }

    private boolean segmentFailed;

    private void handleRecordingStopped() {
        cameraStopPending = false;
        segmentFailed = false;
        diagnostics.log("recording segment stopped: state=" + state
                + ", retainedDurationMs=" + recordedDurationMs);
        if (cancelAfterCameraStops) {
            cancelAfterCameraStops = false;
            finishCancellation();
            return;
        }
        if (finishAfterCameraStops) {
            finishAfterCameraStops = false;
            finishActiveRecording(finishWithAudio);
            return;
        }
        if (state != State.PAUSING) return;
        createPreviewSnapshot();
    }

    private void createPreviewSnapshot() {
        File snapshot;
        try {
            snapshot = createTemporaryFile("round_video_preview_");
        } catch (IOException e) {
            fail(e);
            return;
        }
        previewFile = snapshot;
        previewSnapshotStartedNs = System.nanoTime();
        diagnostics.log("preview snapshot started: file=" + snapshot.getName());
        RoundVideoMp4Writer currentWriter = writer;
        fileExecutor.execute(() -> {
            try {
                currentWriter.createPreview(snapshot);
                ensureNotCancelled();
                long duration = currentWriter.getDurationMs();
                diagnostics.log("preview snapshot completed: durationMs=" + duration
                        + ", size=" + snapshot.length()
                        + ", elapsedMs=" + elapsedMs(previewSnapshotStartedNs));
                mainHandler.post(() -> enterPreview(duration));
            } catch (Exception e) {
                mainHandler.post(() -> fail(asException(e)));
            }
        });
    }

    private void enterPreview(long durationMs) {
        if (state != State.PAUSING) return;
        previewSourceDurationMs = durationMs;
        recordedDurationMs = Math.min(maximumDurationMs, durationMs);
        trimStartMs = 0;
        trimEndMs = recordedDurationMs;
        previewView.setSurfaceTextureListener(null);
        previewView.setTransform(identityPreviewTransform);
        player = VideoPlayer.withSteadyPositionUpdates(new ExoPlayer.Builder(context)).build();
        player.setVideoTextureView(previewView);
        final RoundVideoTimeline timeline = previewTimeline();
        previewComposed = timeline != null;
        if (previewComposed) {
            player.setVideoEffects(Collections.singletonList(new RoundVideoEffect(timeline, 0, false)));
        }
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(previewFile)));
        player.setRepeatMode(Player.REPEAT_MODE_OFF);
        player.setVolume(1f);
        player.addListener(playerListener);
        player.prepare();
        player.seekTo(trimStartMs);
        diagnostics.log("preview player prepared: durationMs=" + recordedDurationMs
                + ", trim=" + trimStartMs + ".." + trimEndMs);
        setState(State.PREVIEWING);
        listener.onPreviewReady(recordedDurationMs, trimStartMs, trimEndMs);
        playPreview();
    }

    private boolean previewComposed;

    /** The preview draws the recorded part as it will be shown, its shape included; otherwise it is a plain square. */
    @MainThread
    public boolean isPreviewComposed() {
        return previewComposed && state == State.PREVIEWING;
    }

    /** How the recorded part is shown, for its preview; null for a plain round. */
    @Nullable
    private RoundVideoTimeline previewTimeline() {
        if (displayLog == null) {
            return null;
        }
        final int frameWidth = writer.getFrameWidth();
        final int frameHeight = writer.getFrameHeight();
        return RoundVideoTimeline.compile(displayLog.build(VIDEO_TIMESCALE, frameWidth, frameHeight), frameWidth, frameHeight, VIDEO_TIMESCALE);
    }

    private final Player.Listener playerListener = new Player.Listener() {
        @Override
        public void onRenderedFirstFrame() {
            if (state == State.PREVIEWING) listener.onPreviewFirstFrame();
        }

        @Override
        public void onPlayerError(@NonNull PlaybackException error) {
            // The recorded file does not depend on its playback: it can still be sent or deleted.
            diagnostics.log("preview player error: code=" + error.errorCode);
            if (state != State.PREVIEWING) {
                fail(error);
                return;
            }
            releasePlayer();
            listener.onPreviewPlaybackChanged(false);
            notifyState();
        }

        @Override
        public void onIsPlayingChanged(boolean isPlaying) {
            if (state == State.PREVIEWING) updatePreviewPlaying(isPlaying);
        }

        @Override
        public void onPlaybackStateChanged(int playbackState) {
            diagnostics.log("preview playback state=" + playbackState);
            if (state == State.PREVIEWING
                    && playbackState == Player.STATE_ENDED
                    && player != null) {
                player.seekTo(trimStartMs);
                player.play();
            }
        }
    };

    private void updatePreviewPlaying(boolean playing) {
        if (previewPlaying == playing) return;
        previewPlaying = playing;
        mainHandler.removeCallbacks(previewProgressRunnable);
        if (playing) mainHandler.post(previewProgressRunnable);
        listener.onPreviewPlaybackChanged(playing);
        notifyState();
    }

    private void rebuildForResume() {
        final boolean trimChanged = isTrimChanged();
        final File sourcePreview = previewFile;
        final RoundVideoMp4Writer oldWriter = writer;
        final OutputGeneration oldGeneration = outputGeneration;
        fileExecutor.execute(() -> {
            long rebuildStartedNs = System.nanoTime();
            File replacedFile = null;
            try {
                ensureNotCancelled();
                long retainedDuration = recordedDurationMs;
                long keptStartMs = 0;
                if (trimChanged) {
                    oldWriter.closeForReplacement();
                    ensureNotCancelled();
                    invalidateOutput(oldGeneration, OutputInvalidationReason.TRIMMED);
                    File oldFile = oldWriter.getFile();
                    replacedFile = oldFile;
                    createOutputGenerationOnFileThread(true);
                    RoundVideoRemuxer.Result result = RoundVideoRemuxer.copyRange(
                            sourcePreview,
                            writer,
                            trimStartMs,
                            trimEndMs,
                            true,
                            encoderConfig(oldWriter)
                    );
                    retainedDuration = result.durationMs;
                    keptStartMs = result.startMs;
                    if (displayLog != null) {
                        displayLog.keepRange(result.startMs * 1000L, trimEndMs * 1000L);
                    }
                    diagnostics.log("resume trim remux completed: requested="
                            + trimStartMs + ".." + trimEndMs
                            + ", actualStartMs=" + result.startMs
                            + ", mode=" + result.mode
                            + ", retainedDurationMs=" + retainedDuration
                            + ", outputSize=" + writer.getFile().length()
                            + ", elapsedMs=" + elapsedMs(rebuildStartedNs));
                }
                ensureNotCancelled();
                previewFile = null;
                long finalRetainedDuration = retainedDuration;
                final long finalKeptStartMs = keptStartMs;
                if (!trimChanged) {
                    diagnostics.log("resume prepared without remux: retainedDurationMs="
                            + retainedDuration + ", elapsedMs=" + elapsedMs(rebuildStartedNs));
                }
                mainHandler.post(() -> {
                    if (state != State.RESUMING) return;
                    if (trimChanged) trimKeyframes(finalKeptStartMs, finalKeptStartMs + finalRetainedDuration, finalKeptStartMs);
                    recordedDurationMs = finalRetainedDuration;
                    previewSourceDurationMs = 0;
                    trimStartMs = 0;
                    trimEndMs = recordedDurationMs;
                    setState(State.STARTING);
                    cameraController.startSegment(
                            writer,
                            recordedDurationMs * 1000L,
                            requestedFacing
                    );
                });
            } catch (Exception e) {
                mainHandler.post(() -> fail(asException(e)));
            } finally {
                if (sourcePreview != null) RoundVideoRemuxer.erase(sourcePreview);
                if (replacedFile != null) RoundVideoRemuxer.erase(replacedFile);
            }
        });
    }

    private void finishActiveRecording(boolean includeAudio) {
        RoundVideoMp4Writer currentWriter = writer;
        OutputGeneration currentGeneration = outputGeneration;
        fileExecutor.execute(() -> {
            long finishStartedNs = System.nanoTime();
            try {
                currentWriter.finish();
                long actualDurationMs = currentWriter.getDurationMs();
                diagnostics.log("active output finalized: size=" + currentWriter.getFile().length()
                        + ", durationMs=" + actualDurationMs
                        + ", elapsedMs=" + elapsedMs(finishStartedNs));
                ensureNotCancelled();
                boolean exceedsLimit = actualDurationMs > maximumDurationMs;
                if (includeAudio && !exceedsLimit) {
                    completeOutput(currentGeneration, currentWriter.getFile(), actualDurationMs, true);
                } else {
                    File source = currentWriter.getFile();
                    try {
                        replaceWithFinalRange(
                                source,
                                currentWriter,
                                0,
                                Math.min(maximumDurationMs, actualDurationMs),
                                includeAudio,
                                exceedsLimit
                                        ? OutputInvalidationReason.TRIMMED
                                        : OutputInvalidationReason.AUDIO_REMOVED
                        );
                    } finally {
                        RoundVideoRemuxer.erase(source);
                    }
                }
            } catch (Exception e) {
                mainHandler.post(() -> fail(asException(e)));
            }
        });
    }

    private void finishFromPreview(boolean includeAudio) {
        final boolean replace = isTrimChanged() || !includeAudio;
        final OutputInvalidationReason reason = isTrimChanged()
                ? OutputInvalidationReason.TRIMMED
                : OutputInvalidationReason.AUDIO_REMOVED;
        final File source = previewFile;
        final RoundVideoMp4Writer currentWriter = writer;
        final OutputGeneration currentGeneration = outputGeneration;
        fileExecutor.execute(() -> {
            long finishStartedNs = System.nanoTime();
            try {
                currentWriter.finish();
                diagnostics.log("preview output finalized: size=" + currentWriter.getFile().length()
                        + ", replace=" + replace
                        + ", elapsedMs=" + elapsedMs(finishStartedNs));
                ensureNotCancelled();
                if (replace) {
                    replaceWithFinalRange(
                            source,
                            currentWriter,
                            trimStartMs,
                            trimEndMs,
                            includeAudio,
                            reason
                    );
                } else {
                    completeOutput(
                            currentGeneration,
                            currentWriter.getFile(),
                            previewSourceDurationMs > 0
                                    ? previewSourceDurationMs
                                    : recordedDurationMs,
                            true
                    );
                }
                previewFile = null;
            } catch (Exception e) {
                mainHandler.post(() -> fail(asException(e)));
            } finally {
                if (source != null) RoundVideoRemuxer.erase(source);
                if (replace) RoundVideoRemuxer.erase(currentWriter.getFile());
            }
        });
    }

    private void replaceWithFinalRange(
            @NonNull File source,
            @NonNull RoundVideoMp4Writer sourceWriter,
            long startMs,
            long endMs,
            boolean includeAudio,
            @NonNull OutputInvalidationReason reason
    ) throws IOException {
        long remuxStartedNs = System.nanoTime();
        diagnostics.log("final range remux started: range=" + startMs + ".." + endMs
                + ", includeAudio=" + includeAudio + ", reason=" + reason);
        ensureNotCancelled();
        OutputGeneration oldGeneration = outputGeneration;
        invalidateOutput(oldGeneration, reason);
        createOutputGenerationOnFileThread(includeAudio);
        ensureNotCancelled();
        RoundVideoRemuxer.Result result = RoundVideoRemuxer.copyRange(
                source,
                writer,
                startMs,
                endMs,
                includeAudio,
                encoderConfig(sourceWriter)
        );
        writer.finish();
        if (displayLog != null) {
            displayLog.keepRange(result.startMs * 1000L, endMs * 1000L);
        }
        long outputDurationMs = writer.getDurationMs();
        diagnostics.log("final range remux completed: durationMs=" + outputDurationMs
                + ", requestedDurationMs=" + (endMs - startMs)
                + ", actualStartMs=" + result.startMs
                + ", mode=" + result.mode
                + ", size=" + writer.getFile().length()
                + ", elapsedMs=" + elapsedMs(remuxStartedNs));
        ensureNotCancelled();
        completeOutput(outputGeneration, writer.getFile(), outputDurationMs, includeAudio);
    }

    @NonNull
    private RoundVideoRemuxer.EncoderConfig encoderConfig(@NonNull RoundVideoMp4Writer sourceWriter) {
        return encoderConfig(sourceWriter.getEncoderFrameRate(), sourceWriter.getFrameWidth(), sourceWriter.getFrameHeight());
    }

    /** Trimming re-encodes with the configuration the source was recorded with. */
    @NonNull
    private RoundVideoRemuxer.EncoderConfig encoderConfig(int sourceEncoderFrameRate, int frameWidth, int frameHeight) {
        return new RoundVideoRemuxer.EncoderConfig(
                frameWidth,
                frameHeight,
                frameHeight > outputResolution.getSize() ? videoBitrate * 3 / 2 : videoBitrate,
                sourceEncoderFrameRate > 0
                        ? sourceEncoderFrameRate
                        : requestedFrameRate.getValue()
        );
    }

    private void completeOutput(
            @NonNull OutputGeneration generation,
            @NonNull File file,
            long durationMs,
            boolean hasAudio
    ) {
        final int frameWidth = writer.getFrameWidth();
        final int frameHeight = writer.getFrameHeight();
        final TLGen_VideoMessageDisplayMetadata metadata = displayLog == null ? null : displayLog.build(VIDEO_TIMESCALE, frameWidth, frameHeight);
        outputExecutor.execute(() -> {
            synchronized (outputLock) {
                if (cancelRequested || generation.invalidated || generation.completed) return;
                generation.completed = true;
            }
            outputListener.onOutputCompleted(
                    generation.id,
                    file,
                    file.length(),
                    durationMs,
                    hasAudio
            );
            mainHandler.post(() -> {
                if (state == State.RELEASED || state == State.ERROR) return;
                setState(State.COMPLETED);
                diagnostics.log("output completed: generation=" + generation.id
                        + ", durationMs=" + durationMs
                        + ", size=" + file.length()
                        + ", hasAudio=" + hasAudio);
                logSummary("completed");
                listener.onCompleted(new Result(
                        generation.id,
                        file,
                        durationMs,
                        hasAudio,
                        activeFrameRate == null ? FrameRate.FPS_30 : activeFrameRate,
                        frameWidth,
                        frameHeight,
                        metadata
                ));
                if (releaseAfterCompletion) release();
            });
        });
    }

    private void createOutputGeneration(boolean includeAudio) throws IOException {
        createOutputGenerationOnFileThread(includeAudio);
    }

    private void createOutputGenerationOnFileThread(boolean includeAudio) throws IOException {
        synchronized (outputLock) {
            ensureNotCancelled();
            File file = createTemporaryFile("round_video_");
            OutputGeneration generation = new OutputGeneration(nextOutputId++, file);
            outputGeneration = generation;
            writer = new RoundVideoMp4Writer(
                    file,
                    outputResolution.getSize(),
                    includeAudio,
                    appendOnlyOutput,
                    diagnostics,
                    availableSize -> {
                        synchronized (outputLock) {
                            long offset = generation.availableSize;
                            long length = availableSize - offset;
                            if (length <= 0 || generation.invalidated) return;
                            generation.availableSize = availableSize;
                            outputExecutor.execute(() -> {
                                synchronized (outputLock) {
                                    if (generation.invalidated || generation.completed) return;
                                }
                                outputListener.onBytesAvailable(
                                        generation.id,
                                        generation.file,
                                        offset,
                                        length
                                );
                            });
                        }
                    }
            );
            if (displayLog != null) {
                displayLog.startFile();
                writer.setDisplayLog(displayLog);
            }
            diagnostics.log("output generation started: id=" + generation.id
                    + ", includeAudio=" + includeAudio
                    + ", file=" + file.getName());
            outputExecutor.execute(() -> outputListener.onOutputStarted(generation.id, file));
        }
    }

    private void invalidateOutput(@NonNull OutputInvalidationReason reason) {
        OutputGeneration generation = outputGeneration;
        if (generation != null) invalidateOutput(generation, reason);
    }

    private void invalidateOutput(
            @NonNull OutputGeneration generation,
            @NonNull OutputInvalidationReason reason
    ) {
        synchronized (outputLock) {
            if (generation.invalidated || generation.completed) return;
            generation.invalidated = true;
            diagnostics.log("output generation invalidated: id=" + generation.id
                    + ", reason=" + reason
                    + ", availableSize=" + generation.availableSize);
            outputExecutor.execute(() -> outputListener.onOutputInvalidated(generation.id, reason));
        }
    }

    private void setState(@NonNull State newState) {
        State oldState = state;
        state = newState;
        diagnostics.log("state: " + oldState + " -> " + newState
                + ", durationMs=" + getRecordedDurationMs());
        notifyState();
    }

    private void notifyState() {
        listener.onStateChanged(createStateInfo());
    }

    @NonNull
    private StateInfo createStateInfo() {
        return new StateInfo(
                state,
                recordedDurationMs,
                recordingStartedAtRealtimeMs,
                maximumDurationMs,
                trimStartMs,
                trimEndMs,
                previewPlaying,
                cameraSwitching,
                flashEnabled,
                zoomProgress
        );
    }

    private void notifyCapabilities() {
        listener.onCameraCapabilitiesChanged(new CameraCapabilities(
                requestedFacing,
                activeFacing,
                requestedCameraResolution,
                activeCameraResolution,
                requestedFrameRate,
                activeFrameRate,
                flashType,
                maximumZoomRatio
        ));
    }

    private void disableCameraEffects() {
        zoomProgress = 0f;
        flashEnabled = false;
        cameraController.setZoom(0f);
        flashRestoreAfterSwitch = false;
        cameraController.setTorchEnabled(false);
        cameraController.setStandbyTorchEnabled(false);
        setScreenFlashEnabled(false);
    }

    private void setScreenFlashEnabled(boolean enabled) {
        if (screenFlashEnabled == enabled) return;
        screenFlashEnabled = enabled;
        if (screenFlashController != null) screenFlashController.setScreenFlashEnabled(enabled);
    }

    /** Send / delete from the preview: the player is paused now and released once their animations are
     *  over (its release blocks the main thread for tens of ms, on their first frame). */
    private void releasePlayerLater() {
        mainHandler.removeCallbacks(previewProgressRunnable);
        previewPlaying = false;
        final ExoPlayer p = player;
        if (p == null) return;
        player = null;
        p.removeListener(playerListener);
        p.pause();
        final TextureView view = previewView;
        final Runnable release = new Runnable() {
            @Override
            public void run() {
                view.removeCallbacks(this);
                if (pendingPlayerRelease == this) pendingPlayerRelease = null;
                p.clearVideoTextureView(view);
                p.release();
            }
        };
        flushPendingPlayerRelease();
        pendingPlayerRelease = release;
        view.postDelayed(release, 1500);
    }

    private static Runnable pendingPlayerRelease;

    /** A new session takes the view: the last one's player lets go of it first. */
    static void flushPendingPlayerRelease() {
        final Runnable r = pendingPlayerRelease;
        if (r != null) r.run();
    }

    private void releasePlayer() {
        mainHandler.removeCallbacks(previewProgressRunnable);
        previewPlaying = false;
        if (player == null) return;
        player.removeListener(playerListener);
        player.clearVideoTextureView(previewView);
        player.release();
        player = null;
    }

    private boolean isTrimChanged() {
        long sourceDurationMs = previewSourceDurationMs > 0
                ? previewSourceDurationMs
                : recordedDurationMs;
        return sourceDurationMs > maximumDurationMs
                || trimStartMs > 0
                || trimEndMs + 10 < sourceDurationMs;
    }

    private void addKeyframe(long timeUs, @NonNull Bitmap bitmap) {
        final int last = keyframeTimesUs.size() - 1;
        if (cleanupStarted || isTerminalState()
                || last >= 0 && timeUs < keyframeTimesUs.get(last) + keyframeSpacingUs) {
            bitmap.recycle();
            return;
        }
        keyframes.add(bitmap);
        keyframeTimesUs.add(timeUs);
        if (keyframes.size() > MAX_KEYFRAMES) {
            for (int i = keyframes.size() - 1; i >= 0; i--) {
                if (i % 2 == 1) {
                    keyframes.remove(i).recycle();
                    keyframeTimesUs.remove(i);
                }
            }
            keyframeSpacingUs = keyframeSpacingUs == 0 ? 500_000L : keyframeSpacingUs * 2;
        }
    }

    private void trimKeyframes(long startMs, long endMs, long shiftMs) {
        for (int i = keyframes.size() - 1; i >= 0; i--) {
            final long t = keyframeTimesUs.get(i);
            if (t < startMs * 1000L || t > endMs * 1000L) {
                keyframes.remove(i).recycle();
                keyframeTimesUs.remove(i);
            } else {
                keyframeTimesUs.set(i, Math.max(0, t - shiftMs * 1000L));
            }
        }
    }

    private void clearKeyframes() {
        for (Bitmap bitmap : keyframes) bitmap.recycle();
        keyframes.clear();
        keyframeTimesUs.clear();
        keyframeSpacingUs = 0;
    }

    /** Copies of the frames captured while recording, evenly spread over the preview's timeline (the caller owns
     *  them); empty if none were captured. */
    @MainThread
    public @NonNull ArrayList<Bitmap> getPreviewKeyframes(long durationMs) {
        requireMainThread();
        final ArrayList<Bitmap> result = new ArrayList<>();
        final int count = keyframes.size();
        if (count == 0 || durationMs <= 0) return result;
        final Bitmap[] copies = new Bitmap[count];
        int k = 0;
        for (int i = 0; i < count; i++) {
            final long t = durationMs * 1000L * i / count;
            while (k + 1 < count && Math.abs(keyframeTimesUs.get(k + 1) - t) <= Math.abs(keyframeTimesUs.get(k) - t)) k++;
            if (copies[k] == null) {
                final Bitmap source = keyframes.get(k);
                copies[k] = source.isRecycled() ? null : source.copy(Bitmap.Config.ARGB_8888, false);
                if (copies[k] == null) {
                    for (Bitmap b : copies) if (b != null) b.recycle();
                    result.clear();
                    return result;
                }
                copies[k].setHasAlpha(false);
            }
            result.add(copies[k]);
        }
        return result;
    }

    private boolean isTerminalState() {
        return state == State.FINISHING
                || state == State.COMPLETED
                || state == State.ERROR
                || state == State.RELEASED;
    }

    private void fail(@NonNull Exception error) {
        if (state == State.ERROR || state == State.RELEASED) return;
        diagnostics.error("fatal error in state=" + state, error);
        if (!cancelOutput(OutputInvalidationReason.ERROR, false)) return;
        disableCameraEffects();
        releasePlayer();
        mainHandler.removeCallbacks(durationLimitRunnable);
        OutputGeneration generation = outputGeneration;
        if (generation != null) {
            outputExecutor.execute(() -> outputListener.onOutputError(generation.id, error));
        }
        setState(State.ERROR);
        logSummary("error");
        listener.onError(error);
        if (cameraStopPending || cameraController.stopSegment()) {
            cameraStopPending = true;
            cancelAfterCameraStops = true;
        } else {
            finishCancellation();
        }
    }

    private void deleteMediaFiles() {
        fileExecutor.execute(() -> {
            RoundVideoMp4Writer currentWriter = writer;
            File currentPreview = previewFile;
            if (currentWriter != null) {
                try {
                    currentWriter.closeForReplacement();
                } catch (IOException ignore) {
                }
                RoundVideoRemuxer.erase(currentWriter.getFile());
            }
            if (currentPreview != null) RoundVideoRemuxer.erase(currentPreview);
        });
    }

    private void finishCancellation() {
        if (cleanupStarted) return;
        cleanupStarted = true;
        logSummary("cancelled");
        deleteMediaFiles();
        cameraController.release();
        shutdownExecutors();
    }

    private void shutdownExecutors() {
        mainHandler.removeCallbacksAndMessages(null);
        clearKeyframes();
        fileExecutor.shutdown();
        outputExecutor.shutdown();
    }

    private void ensureNotCancelled() throws IOException {
        if (cancelRequested) throw new IOException("Round-video operation was cancelled");
    }

    private @NonNull File createTemporaryFile(@NonNull String prefix) throws IOException {
        if (outputDirectory.exists()) {
            if (!outputDirectory.isDirectory()) {
                throw new IOException("Round-video output path is not a directory: "
                        + outputDirectory);
            }
        } else if (!outputDirectory.mkdirs() && !outputDirectory.isDirectory()) {
            throw new IOException("Cannot create round-video output directory: "
                    + outputDirectory);
        }
        return File.createTempFile(prefix, ".mp4", outputDirectory);
    }

    private boolean cancelOutput(
            @NonNull OutputInvalidationReason reason,
            boolean includeCompleted
    ) {
        synchronized (outputLock) {
            OutputGeneration generation = outputGeneration;
            if (generation != null && generation.completed && !includeCompleted) return false;
            cancelRequested = true;
            if (generation != null && !generation.invalidated) {
                generation.invalidated = true;
                diagnostics.log("output generation invalidated: id=" + generation.id
                        + ", reason=" + reason
                        + ", availableSize=" + generation.availableSize);
                outputExecutor.execute(() -> outputListener.onOutputInvalidated(
                        generation.id,
                        reason
                ));
            }
            return true;
        }
    }

    private static long clamp(long value, long minimum, long maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private void logSummary(@NonNull String terminalReason) {
        if (summaryLogged) return;
        summaryLogged = true;
        OutputGeneration generation = outputGeneration;
        diagnostics.log("session summary: terminal=" + terminalReason
                + ", state=" + state
                + ", durationMs=" + getRecordedDurationMs()
                + ", pauses=" + pauseCount
                + ", resumes=" + resumeCount
                + ", cameraSwitches=" + cameraSwitchCount
                + ", facing=" + activeFacing
                + ", cameraMode=" + activeCameraResolution
                + ", generation=" + (generation == null ? 0 : generation.id)
                + ", availableSize=" + (generation == null ? 0 : generation.availableSize));
    }

    private static long elapsedMs(long startedNs) {
        return (System.nanoTime() - startedNs) / 1_000_000L;
    }

    @NonNull
    private static Exception asException(@NonNull Exception error) {
        return error;
    }

    private static final class OutputGeneration {
        final long id;
        final File file;
        volatile long availableSize;
        volatile boolean invalidated;
        volatile boolean completed;

        OutputGeneration(long id, File file) {
            this.id = id;
            this.file = file;
        }
    }

    private static void requireMainThread() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            throw new IllegalStateException("RoundVideoSession must be used from the main thread");
        }
    }
}
