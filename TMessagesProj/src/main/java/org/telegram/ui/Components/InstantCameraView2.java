package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.FrameMetrics;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AnimationUtils;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.VideoEditedInfo;
import org.telegram.messenger.utils.Choreographer60FpsContent;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.ui.Stories.recorder.FlashViews;
import org.telegram.utils.recorder.round.RoundVideoSession;
import org.telegram.utils.roundvideo.RoundVideoDualLayout;
import org.telegram.utils.roundvideo.RoundVideoShapes;
import org.telegram.utils.settings.SharedSettings;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;

import tw.nekomimi.nekogram.NekoConfig;

/** Telegram UI adapter for the standalone Camera2 round-video session. */
public final class InstantCameraView2 extends InstantCameraViewBase {

    private static final long MINIMUM_DURATION_MS = 800L;
    private static final float ZOOM_GESTURE_EFFORT = 1.5f;
    private static final int SWITCH_PREVIEW_BITMAP_SIZE = 180;
    private static final long UI_FRAME_FALLBACK_DELAY_NS = 70_000_000L;
    private static final long CAMERA_FLIP_MINIMUM_DURATION_MS = 580L;

    private final Delegate delegate;
    private final Theme.ResourcesProvider resourcesProvider;
    private final int currentAccount = UserConfig.selectedAccount;
    private final int recordingGuid;
    private final boolean secretChat;
    /** Only the circle and one camera, no display metadata: a secret chat, or the server hasn't enabled them. Read once per recording. */
    private boolean plainRound;
    private final View parentView;
    private final CameraContainer cameraContainer;
    private final RoundVideoProgressView progressView;
    private final FrameLayout previewContainer;
    private final TextureView textureView;
    private final BackupImageView textureOverlayView;
    private final LinearLayout buttonsLayout;
    private final FlashViews.ImageViewInvertable switchCameraButton;
    private final FlashViews.ImageViewInvertable flashButton;
    private final ImageView muteImageView;
    private final int[] screenPosition = new int[2];
    private final Matrix previewBitmapMatrix = new Matrix();
    private final float[] previewBitmapMatrixValues = new float[9];
    private final Paint previewBitmapPaint = new Paint(
            Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG
    );

    private final int[] anchorLoc = new int[2];
    private final VideoMessageGlyph flipGlyph, flashGlyph;

    private RoundVideoSession session;
    private RoundVideoSession.OutputResolution activeOutputResolution;
    private RoundVideoSession.StateInfo stateInfo;
    private RoundVideoSession.CameraCapabilities capabilities;
    private TelegramRoundVideoUpload upload;
    private VideoEditedInfo videoEditedInfo;
    private SendOptions pendingSend;
    private boolean finishRequested;
    /** The host destroyed the view while a send was finishing; the session completes detached. */
    private boolean sendDetached;
    private AnimatorSet visibilityAnimator;
    private ValueAnimator zoomResetAnimator;
    private ValueAnimator cameraFlipAnimator;
    private RoundVideoSession.CameraFacing initialFacing = RoundVideoSession.CameraFacing.FRONT;
    private boolean startedNotificationSent;
    private boolean stopNotificationSent;
    private boolean muted;
    private boolean sent;
    private boolean opened;
    private int decidedSize, decidedTop;
    private boolean setVisibilityFromPause;
    private boolean drawInitialPlaceholder;
    private boolean cameraFlipInProgress;
    private boolean cameraFlipSessionReady;
    private boolean cameraFlipFirstFrameReady;
    private boolean cameraFlipAnimationCompleted;
    private long cameraFlipStartedRealtimeMs;
    private int cameraFlipGeneration;
    private Bitmap lastBitmap;
    private long lastVisibleDurationMs;
    private float panTranslationY;
    private float animationTranslationY;
    private float pinchStartDistance;
    private float zoomProgress;
    private int zoomPointerId1 = -1;
    private int zoomPointerId2 = -1;

    private boolean pinchZoomActive;
    private boolean heavyOperationsStopped;
    private float previousWindowBrightness = Float.NaN;
    private int textureViewSize;
    private long lastPreviewUiFrameRealtimeNs;
    private boolean recordingUiFallbackRegistered;
    private boolean handlingPreviewTextureInvalidate;

    private final Runnable recordingUiFallback = () -> {
        if (!isRecordingState()) return;
        long nowNs = SystemClock.elapsedRealtimeNanos();
        if (lastPreviewUiFrameRealtimeNs == 0L
                || nowNs - lastPreviewUiFrameRealtimeNs >= UI_FRAME_FALLBACK_DELAY_NS) {
            updateRecordingUiFrame();
        }
    };

    public InstantCameraView2(
            Context context,
            Delegate delegate,
            Theme.ResourcesProvider resourcesProvider,
            boolean isNewDesign
    ) {
        super(context);
        this.delegate = delegate;
        this.resourcesProvider = resourcesProvider;
        recordingGuid = delegate.getClassGuid();
        secretChat = delegate.isSecretChat();
        updatePlainRound();
        parentView = delegate.getFragmentView();
        setWillNotDraw(false);

        // the front light: a flat warm white behind the circle and the controls
        frontLight = new View(context);
        frontLight.setBackgroundColor(0xFFFFF9ED);
        frontLight.setAlpha(0f);
        ChatActivityEnterView.vmIslandFlashK = 0f;
        addView(frontLight, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
        cameraContainer = new CameraContainer(context);
        progressView = new RoundVideoProgressView(context);
        previewContainer = new FrameLayout(context) {
            @Override
            protected void dispatchDraw(Canvas canvas) {
                super.dispatchDraw(canvas);
                drawPipExit(canvas);
            }

            @Override
            protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
                final float[] radii = shownShapeRadii;
                if (child == textureView && child.getWidth() > 0) {
                    // the live frame: cut to the shape at the display's rate (or the circle), with the dual PiP and its
                    // shadow free to reach past it; the switch's turn and the dual swap draw their whole picture
                    // (nothing around it) and are left alone
                    final boolean live = !textureShowsFile();
                    if (!live && session != null && session.isPreviewComposed()) return super.drawChild(canvas, child, drawingTime);
                    if (live && session != null && session.isShapeTurning()) return super.drawChild(canvas, child, drawingTime);
                    // with the dual PiP out GL cuts the whole picture (the shape, the PiP and its shadow, nothing around
                    // them): the view leaves it alone, so the PiP is never cut by a clip a frame behind it
                    if (live && glCutsAll()) return super.drawChild(canvas, child, drawingTime);
                    final float w = child.getWidth(), h = child.getHeight(), l = child.getLeft(), t = child.getTop();
                    final float[] clipRadii = live ? radii : null;
                    shapeClip.rewind();
                    if (clipRadii != null) RoundVideoShapes.outline(shapeClip, clipRadii, l + w / 2f, t + h / 2f, w / 2f);
                    else shapeClip.addCircle(l + w / 2f, t + h / 2f, w / 2f, Path.Direction.CW);
                    if (live && (pipK > 0.001f || swapK > 0.001f) && pipShownR > 0f) {
                        // the PiP coming out while the view still cuts: it is never cut by the main shape
                        pipClip.rewind();
                        pipClip.addCircle(l + pipShownX * w, t + (pipShownY + pipShownR * 0.06f) * h, pipShownR * 1.10f * w, Path.Direction.CW);
                        pipClip.addCircle(l + pipShownX * w, t + pipShownY * h, pipShownR * w + 1f, Path.Direction.CW);
                        shapeClip.op(pipClip, Path.Op.UNION);
                    }
                    canvas.save();
                    canvas.clipPath(shapeClip);
                    final boolean r = super.drawChild(canvas, child, drawingTime);
                    canvas.restore();
                    return r;
                }
                if (radii == null || child.getWidth() == 0 || child != textureOverlayView) {
                    return super.drawChild(canvas, child, drawingTime);
                }
                // only the shape on screen: the chat shows through around it
                RoundVideoShapes.outline(shapeClip, radii,
                        child.getLeft() + child.getWidth() / 2f, child.getTop() + child.getHeight() / 2f, child.getWidth() / 2f);
                canvas.save();
                canvas.clipPath(shapeClip);
                final boolean r = super.drawChild(canvas, child, drawingTime);
                canvas.restore();
                return r;
            }
        };
        textureView = createTextureView(context);
        previewContainer.addView(textureView, LayoutHelper.createFrame(
                LayoutHelper.MATCH_PARENT,
                LayoutHelper.MATCH_PARENT,
                Gravity.FILL
        ));
        Paint placeholderDimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        placeholderDimPaint.setColor(Color.argb(40, 0, 0, 0));
        textureOverlayView = new BackupImageView(context) {
            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                if (!drawInitialPlaceholder) return;
                final float radius = shownShapeRadii != null ? 0f : Math.min(getWidth(), getHeight()) * 0.5f; // the shape clips it
                AndroidUtilities.rectTmp.set(0, 0, getWidth(), getHeight());
                canvas.drawRoundRect(AndroidUtilities.rectTmp, radius, radius, placeholderDimPaint);
            }
        };
        textureOverlayView.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View target, Outline outline) {
                if (shownShapeRadii != null) { // the shape clip alone, as on the live frames
                    outline.setRect(0, 0, target.getWidth(), target.getHeight());
                    return;
                }
                outline.setOval(0, 0, target.getWidth(), target.getHeight());
            }
        });
        textureOverlayView.setClipToOutline(true);
        previewContainer.addView(textureOverlayView, LayoutHelper.createFrame(
                LayoutHelper.MATCH_PARENT,
                LayoutHelper.MATCH_PARENT,
                Gravity.FILL
        ));
        zoomDial = new VideoMessageZoomDial(context);
        zoomDial.setListener(this::zoomTo);
        previewContainer.addView(zoomDial, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
        // room for the arc under the circle
        progressView.addView(previewContainer, LayoutHelper.createFrame(
                LayoutHelper.MATCH_PARENT,
                LayoutHelper.MATCH_PARENT,
                Gravity.FILL,
                CONTAINER_INSET,
                CONTAINER_INSET,
                CONTAINER_INSET,
                CONTAINER_INSET
        ));
        progressView.setArcInset(dp(CONTAINER_INSET));
        progressView.setDayTheme(resourcesProvider == null || !resourcesProvider.isDark());
        cameraContainer.addView(progressView, LayoutHelper.createFrame(
                LayoutHelper.MATCH_PARENT,
                LayoutHelper.MATCH_PARENT,
                Gravity.FILL
        ));
        addView(cameraContainer, new LayoutParams(
                AndroidUtilities.roundPlayingMessageSize,
                AndroidUtilities.roundPlayingMessageSize,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
        ));
        // the circle pours out of the video button (and back into it on cancel)
        genieView = new VideoMessageGenieView(context);
        // cancelled by the slide: the mouth stays where the button was let go, while the composer springs back
        genieView.mouthShift = () -> !Float.isNaN(closeMouthShift) ? closeMouthShift : delegate != null ? delegate.getRecordButtonSlide() : 0f;
        addView(genieView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));

        buttonsLayout = new LinearLayout(context) {
            @Override
            public void setAlpha(float alpha) {
                super.setAlpha(alpha);
                if (shapeIsland != null) shapeIsland.setAlpha(alpha * lockGateK); // the shapes island is in the row
            }
        };
        buttonsLayout.setOrientation(LinearLayout.HORIZONTAL);
        // no shared pill: each button is its own glass island (+3 dp for the glass's shadow), in a row on the stop's
        // centre line: flash, then flip
        buttonsLayout.setClipChildren(false);
        buttonsLayout.setClipToPadding(false);
        addView(buttonsLayout, LayoutHelper.createFrame(
                LayoutHelper.WRAP_CONTENT,
                ISLAND + 6,
                Gravity.LEFT | Gravity.TOP
        ));

        switchCameraButton = new FlashViews.ImageViewInvertable(context);
        switchCameraButton.setScaleType(ImageView.ScaleType.CENTER);
        switchCameraButton.setContentDescription(
                LocaleController.getString(R.string.AccDescrSwitchCamera)
        );
        switchCameraButton.setOnClickListener(view -> switchCamera());

        flashButton = new FlashViews.ImageViewInvertable(context);
        flashButton.setScaleType(ImageView.ScaleType.CENTER);
        flashButton.setOnClickListener(view -> toggleFlash());
        // the flash's level: a long press stretches the island into a slider
        flashButton.setOnLongClickListener(v -> startFlashLevel());
        flashButton.setOnTouchListener((v, e) -> handleFlashLevelTouch(e));
        final int island = ISLAND + 6;
        buttonsLayout.addView(flashButton, LayoutHelper.createLinear(island, island));
        buttonsLayout.addView(switchCameraButton, LayoutHelper.createLinear(island, island, ROW_GAP - 6, 0, 0, 0));
        ScaleStateListAnimator.apply(flashButton, .08f, 1.4f);
        ScaleStateListAnimator.apply(switchCameraButton, .08f, 1.4f);
        // dual: the other camera as a circle in the corner; dimmed and inert until both cameras run
        dualIcon = new VideoMessageDualIcon();
        dualIcon.setIslandRadius(dp(ISLAND / 2f));
        if (resourcesProvider != null && resourcesProvider.isDark()) dualIcon.setColors(0xFFD0D0D0, 0xFF2C9BF0);
        dualButton = new ImageView(context) {
            @Override
            public boolean hasOverlappingRendering() {
                // dimmed while disabled for the whole recording: alpha on each draw instead of an offscreen pass a frame
                return isEnabled();
            }
        };
        dualButton.setScaleType(ImageView.ScaleType.CENTER);
        dualButton.setImageDrawable(dualIcon);
        dualButton.setContentDescription("Dual camera");
        setDualEnabled(false, false);
        dualButton.setOnClickListener(v -> toggleDual());
        buttonsLayout.addView(dualButton, LayoutHelper.createLinear(island, island, ROW_GAP - 6, 0, 0, 0));
        ScaleStateListAnimator.apply(dualButton, .08f, 1.4f);
        // shapes: an island before the stop, opening to the left into the shapes
        shapeIsland = new VideoMessageShapeIsland(context);
        if (resourcesProvider != null && resourcesProvider.isDark()) shapeIsland.setColors(0xFFD0D0D0, 0xFFF2F2F2);
        currentShape = MessagesController.getGlobalMainSettings().getInt("vm_last_shape", 0);
        shapeIsland.setSelected(currentShape);
        shapeIsland.setListener(new VideoMessageShapeIsland.Listener() {
            @Override
            public void onShapeSelected(int shape) {
                currentShape = shape;
                if (session != null) session.setDisplayShape(shape);
                MessagesController.getGlobalMainSettings().edit().putInt("vm_last_shape", shape).apply();
                startShapeMorph();
            }

            @Override
            public void onOpenChanged(float openWidthPx, boolean open) {
                // the islands on its left make room (the flash partly off the edge), on the island's own spring
                final float shift = open ? -(openWidthPx - dp(VideoMessageShapeIsland.CLOSED_DP)) : 0f;
                buttonsLayout.animate().translationXBy(0).cancel();
                buttonsLayout.animate().translationX(rowBaseX + shift).setDuration(380)
                        .setInterpolator(CubicBezierInterpolator.EASE_OUT_BACK).start();
            }
        });
        addView(shapeIsland, LayoutHelper.createFrame(VideoMessageShapeIsland.OPEN_DP + 6, ISLAND + 6, Gravity.LEFT | Gravity.TOP));

        flipGlyph = new VideoMessageGlyph(VideoMessageGlyph.FLIP);
        flipGlyph.setFrameDriven(true);
        switchCameraButton.setImageDrawable(flipGlyph);
        flashGlyph = new VideoMessageGlyph(VideoMessageGlyph.FLASH);
        flashGlyph.setOff(true, false);
        flashButton.setImageDrawable(flashGlyph);
        updateFlashIcon();

        if (isNewDesign && resourcesProvider != null && !resourcesProvider.isDark()) {
            switchCameraButton.setInvert(0.75f);
            flashButton.setInvert(0.75f);
        }

        muteImageView = new ImageView(context);
        muteImageView.setScaleType(ImageView.ScaleType.CENTER);
        muteImageView.setImageResource(R.drawable.video_mute);
        muteImageView.setAlpha(0f);
        addView(muteImageView, LayoutHelper.createFrame(48, 48, Gravity.CENTER));

        textureView.setOnTouchListener(this::handleZoomTouch);
        super.setVisibility(INVISIBLE);
    }

    @Override
    public void setButtonsBackground(
            BlurredBackgroundDrawableViewFactory factory,
            BlurredBackgroundColorProvider colorProvider
    ) {
        // one glass island per button: a mostly opaque fixed surface, a light rim and a hairline
        final boolean dark = resourcesProvider != null && resourcesProvider.isDark();
        final BlurredBackgroundColorProvider base = colorProvider;
        colorProvider = new BlurredBackgroundColorProvider() {
            @Override public int getShadowColor() { return base.getShadowColor(); }
            @Override public int getBackgroundColor() { // on the front light: Night lighter, Day one light grey for all
                return ColorUtils.blendARGB(ChatActivityEnterView.vmIslandSurface(base.getBackgroundColor(), dark), dark ? ChatActivityEnterView.VM_FLASH_NIGHT : ChatActivityEnterView.VM_FLASH_DAY, frontLight.getAlpha());
            }
            @Override public int getStrokeColorTop() { final int c = base.getStrokeColorTop(); return Color.alpha(c) != 0 ? c : dark ? 0x1FFFFFFF : 0x4DFFFFFF; }
            @Override public int getStrokeColorBottom() { final int c = base.getStrokeColorBottom(); return Color.alpha(c) != 0 ? c : dark ? 0x12FFFFFF : 0x2EFFFFFF; }
            @Override public int getOutlineColor() { return dark ? 0x24FFFFFF : 0x17000000; }
            @Override public float getOutlineWidth() { return Math.max(1f, AndroidUtilities.dpf2(.5f)); }
        };
        shapeGlass = factory.create(shapeIsland, colorProvider);
        shapeGlass.setPadding(0);
        shapeIsland.setGlass(shapeGlass);
        for (View button : new View[]{flashButton, switchCameraButton, dualButton}) {
            BlurredBackgroundDrawable island = factory.create(button, colorProvider);
            island.setPadding(dp(3));
            island.setRadius(dp(ISLAND / 2f));
            button.setBackground(island);
        }
    }

    @Override
    public void setInternalPadding(int padding) {
        setPadding(0, 0, 0, padding);
    }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        buttonsLayout.setAlpha(0f);
        ChatActivityEnterView.vmCameraRow = new WeakReference<>(buttonsLayout);
        cameraContainer.setAlpha(0f);
        cameraContainer.setScaleX(setVisibilityFromPause ? 1f : 0.1f);
        cameraContainer.setScaleY(setVisibilityFromPause ? 1f : 0.1f);
        cameraContainer.setTranslationX(0f);
        muteImageView.setAlpha(0f);
        muteImageView.setScaleX(1f);
        muteImageView.setScaleY(1f);
        progressView.getPaint().setAlpha(0);
        try {
            Activity activity = (Activity) getContext();
            if (visibility == VISIBLE) {
                activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            } else {
                activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** What the camera asked of the window goes with the camera, whichever way it is closed. */
    private void restoreWindow() {
        setDisplayRate(false);
        watchWindowFrames(false);
        final Activity activity = AndroidUtilities.findActivity(getContext());
        if (activity != null) {
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    @Override
    public void destroy(boolean async) {
        restoreWindow();
        setRecordingUiFrameClockActive(false);
        cancelCameraFlipAnimation();
        if (zoomResetAnimator != null) zoomResetAnimator.cancel();
        if (zoomDialAnimator != null) zoomDialAnimator.cancel();
        if (session != null && isSendFinishing()) {
            // The output is still being produced: the session keeps finishing on its own and
            // the message is sent from onCompleted, so neither the session nor the upload goes.
            sendDetached = true;
            session.release();
        } else if (session != null) {
            session.release();
            session = null;
        }
        if (upload != null && !sendDetached) {
            upload.release(!sent);
            upload = null;
        }
        setScreenFlashEnabled(false);
        MediaController.getInstance().requestRecordAudioFocus(false);
        startHeavyOperations();
    }

    @Override
    public void togglePause() {
        if (session == null || stateInfo == null) return;
        final RoundVideoSession.State state = stateInfo.getState();
        if (state == RoundVideoSession.State.RECORDING) {
            pauseForPreview();
        } else if (resumingFromPreview && (state == RoundVideoSession.State.STARTING || state == RoundVideoSession.State.RESUMING)) {
            // the host already shows the recording UI: the stop is kept for the moment the camera records
            if (session.pauseWhenRecordingStarts()) postRecordStopped(2);
        } else if (state == RoundVideoSession.State.PREVIEWING) {
            Bitmap frozen = null;
            if (textureView.isAvailable()) {
                try {
                    final int side = Math.min(textureView.getWidth(), dp(240));
                    if (side > 0) frozen = textureView.getBitmap(side, side);
                } catch (Throwable ignore) {
                }
            }
            // Refused at the duration limit: the host keeps showing the paused preview.
            if (!session.resumeRecording()) return;
            if (frozen != null) {
                // the preview's frame holds until the camera's first one, then gives way to it
                textureOverlayView.animate().cancel();
                textureOverlayView.setImageBitmap(frozen);
                textureOverlayView.setAlpha(1f);
                resumeBridgeVisible = true;
            }
            videoEditedInfo = null;
            stopNotificationSent = false;
            resumingFromPreview = true;
            // the composer goes back to recording at the tap; its timer holds still until the camera records
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.recordResumed);
            // after the composer's own restart of its timer: it holds the retained length the camera goes on from
            dispatchRecordingUiFrameClockActive(true);
            dispatchRecordingUiFrame(stateInfo.getRecordedDurationMs());
        }
    }

    private boolean resumingFromPreview;
    private boolean resumeBridgeVisible;

    private void hideResumeBridge(boolean animated) {
        if (!resumeBridgeVisible) return;
        resumeBridgeVisible = false;
        textureOverlayView.animate().cancel();
        if (animated) {
            textureOverlayView.animate().alpha(0f).setStartDelay(0).setDuration(100L).setInterpolator(CubicBezierInterpolator.EASE_BOTH).start();
        } else {
            textureOverlayView.setAlpha(0f);
        }
    }

    /** The texture shows the recorded file's preview, not the live camera. */
    private boolean textureShowsFile() {
        if (stateInfo == null) return false;
        final RoundVideoSession.State state = stateInfo.getState();
        return state == RoundVideoSession.State.PREVIEWING && previewFrameShown || resumingFromPreview
                && (state == RoundVideoSession.State.RESUMING || state == RoundVideoSession.State.STARTING);
    }

    /** Until the preview's first frame is on the texture it still holds the camera's last one, cut as a live frame. */
    private boolean previewFrameShown;
    private boolean previewFrameReported, previewTextureUpdated;

    /** The player reports its first frame and the texture takes a frame in either order: the later one hands over. */
    private void onPreviewFrame(boolean reported) {
        if (previewFrameShown || stateInfo == null || stateInfo.getState() != RoundVideoSession.State.PREVIEWING) return;
        if (reported) previewFrameReported = true;
        else previewTextureUpdated = true;
        if (previewFrameReported && previewTextureUpdated) {
            previewFrameShown = true;
            previewContainer.invalidate();
        }
    }

    @Override
    public boolean isPaused() {
        return stateInfo != null && (
                stateInfo.getState() == RoundVideoSession.State.PAUSING
                        || stateInfo.getState() == RoundVideoSession.State.PREVIEWING
                        || stateInfo.getState() == RoundVideoSession.State.RESUMING
        );
    }

    @Override
    public void setFrontface(boolean frontface) {
        initialFacing = frontface ? RoundVideoSession.CameraFacing.FRONT : RoundVideoSession.CameraFacing.BACK;
    }

    @Override
    public void showCamera(boolean fromPaused) {
        setDisplayRate(true);
        watchWindowFrames(true);
        if (session != null) {
            if (!closing) return;
            // a new recording while the cancelled one is still on its way out (its genie / dust): that one ends now,
            // and its close can no longer hide the new one
            closeGen++;
            if (genieView != null) genieView.stop();
            dust = null;
            if (visibilityAnimator != null) {
                visibilityAnimator.removeAllListeners();
                visibilityAnimator.cancel();
            }
            hideCamera(true);
            if (session != null) return;
        }
        closing = false;
        decidedSize = 0;
        genieLayoutWaited = false;
        closeMouthShift = Float.NaN;
        setVisibilityFromPause = fromPaused;
        setVisibility(VISIBLE);
        progressView.getPaint().setAlpha(255);
        sent = false;
        muted = false;
        pendingSend = null;
        finishRequested = false;
        startedNotificationSent = false;
        stopNotificationSent = false;
        lastVisibleDurationMs = 0L;
        progressView.setProgress(0f);
        showInitialPlaceholder();
        updatePlainRound();
        upload = new TelegramRoundVideoUpload(currentAccount, secretChat);
        activeOutputResolution = SharedSettings.roundVideoOutputResolution.get();
        session = new RoundVideoSession.Builder(getContext(), textureView)
                // the media cache: a sent file is moved from it to the document's place, and clearing the cache reaches what a crash left
                .setOutputDirectory(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE))
                .setInitialFacing(NekoConfig.cameraInVideoMessages == NekoConfig.CAMERA_LAST || fromPaused ? SharedSettings.roundVideoLastCamera.get() : initialFacing)
                .setOutputResolution(activeOutputResolution)
                .setVideoBitrate(SharedSettings.roundVideoVideoBitrate.get())
                .setCameraResolution(SharedSettings.roundVideoCameraResolution.get())
                .setFrameRate(SharedSettings.roundVideoFrameRate.get())
                .setCompositionEnabled(SharedSettings.roundVideoComposition.get())
                .setAppendOnlyOutput(secretChat)
                .setDisplayMetadataEnabled(!plainRound)
                .setListener(sessionListener)
                .setOutputListener(upload)
                .setScreenFlashController(this::setScreenFlashEnabled)
                .build();
        MediaController.getInstance().requestRecordAudioFocus(true);
        session.start();
        // the composer may have moved since the last layout; a new recording starts with the row
        // the last send's flight leaves the circle turned, lifted and moved
        cameraContainer.setRotation(0f);
        cameraContainer.setTranslationZ(0f);
        cameraContainer.setTranslationX(0f);
        cameraContainer.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        resetDual();
        zoomRatioShown = 1f;
        zoomDial.setShown(false);
        zoomDial.setRatio(1f);
        if (plainRound) {
            currentShape = RoundVideoShapes.CIRCLE;
        }
        session.setDisplayShape(currentShape);
        shapeIsland.setVisibility(plainRound ? GONE : VISIBLE);
        shapeIsland.setOpen(false);
        shapeIsland.setSelected(currentShape);
        shapeIsland.animate().cancel();
        shapeIsland.setAlpha(1f);
        shapeIsland.setScaleX(1f);
        shapeIsland.setScaleY(1f);
        shapeMorphByView = false;
        shapeClipUntil = 0;
        if (currentShape != 0) {
            final float[] p = RoundVideoShapes.profile(currentShape);
            System.arraycopy(p, 0, shapeR, 0, shapeR.length);
            Arrays.fill(shapeV, 0f);
            shapeInit = true;
            session.setShapeRadii(p.clone());
            setShownShape(p.clone());
            setShapeMorphByView(shapeMorphByViewAllowed());
        } else {
            setShownShape(null);
            Arrays.fill(shapeR, 1f);
            Arrays.fill(shapeV, 0f);
            shapeInit = true;
        }
        placeRow();
        rowShown = true;
        sentHidden = false;
        for (int i = 0; i < buttonsLayout.getChildCount(); i++) {
            View child = buttonsLayout.getChildAt(i);
            child.animate().cancel();
            child.setAlpha(1f);
            child.setScaleX(1f);
            child.setScaleY(1f);
            child.setTranslationX(0f);
            child.setTranslationY(0f);
            if (child instanceof ImageView) ((ImageView) child).setImageAlpha(255);
        }
        if (!fromPaused) { // a press starts the recording: never locked yet, whatever the composer still remembers
            lockGateK = 1f;
            setLockGate(false, false);
        }
        startAnimation(true, fromPaused);
    }

    @Override
    public void startAnimation(boolean open, boolean fromPaused) {
        if (!open && !fromPaused && cancelledFromPreview) {
            // the trash: the chat's blurred backdrop fades with the dust, not at once
            final int gen = closeGen;
            postDelayed(() -> {
                if (gen == closeGen) dispatchAnimationState(false, false);
            }, 260);
        } else {
            dispatchAnimationState(open, fromPaused);
        }
        if (visibilityAnimator != null) {
            visibilityAnimator.removeAllListeners();
            visibilityAnimator.cancel();
        }
        MediaController.getInstance().setRoundPipHidden(open);
        if (!fromPaused && startGenie(open)) return; // in / out of the video button
        if (open && !opened) {
            cameraContainer.setTranslationX(0f);
            animationTranslationY = fromPaused ? 0f : getMeasuredHeight() * 0.5f;
            updateTranslationY();
        }
        opened = open;
        if (parentView != null) parentView.invalidate();
        float targetTranslationX = !open
                && Math.max(getCurrentDurationMs(), lastVisibleDurationMs) > 300L
                ? dp(24) - getMeasuredWidth() * 0.5f
                : 0f;
        ValueAnimator translationYAnimator = ValueAnimator.ofFloat(
                open ? 1f : 0f,
                open ? 0f : 1f
        );
        translationYAnimator.addUpdateListener(animation -> {
            animationTranslationY = fromPaused
                    ? 0f
                    : getMeasuredHeight() * 0.5f * (float) animation.getAnimatedValue();
            updateTranslationY();
        });
        visibilityAnimator = new AnimatorSet();
        visibilityAnimator.playTogether(
                ObjectAnimator.ofFloat(buttonsLayout, View.ALPHA, open ? 1f : 0f),
                ObjectAnimator.ofFloat(cameraContainer, View.ALPHA, open ? 1f : 0f),
                ObjectAnimator.ofFloat(cameraContainer, View.SCALE_X, open ? 1f : 0.1f),
                ObjectAnimator.ofFloat(cameraContainer, View.SCALE_Y, open ? 1f : 0.1f),
                ObjectAnimator.ofFloat(cameraContainer, View.TRANSLATION_X, targetTranslationX),
                ObjectAnimator.ofFloat(muteImageView, View.ALPHA, muted && open ? 1f : 0f),
                translationYAnimator
        );
        visibilityAnimator.setDuration(180L);
        visibilityAnimator.setInterpolator(new DecelerateInterpolator());
        animateArcReveal(open);
        if (!open) {
            visibilityAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (animation == visibilityAnimator) {
                        hideCamera(true);
                        setVisibilityFromPause = false;
                        setVisibility(INVISIBLE);
                    }
                }
            });
        } else {
            setTranslationX(0f);
        }
        visibilityAnimator.start();
    }

    @Override
    public RectF getCameraRect() {
        textureView.getLocationOnScreen(screenPosition);
        return new RectF(
                screenPosition[0],
                screenPosition[1],
                screenPosition[0] + textureView.getWidth(),
                screenPosition[1] + textureView.getHeight()
        );
    }

    @Override
    public void changeVideoPreviewState(int state, float progress) {
        if (session == null || stateInfo == null
                || stateInfo.getState() != RoundVideoSession.State.PREVIEWING) {
            return;
        }
        applyExternalTrim();
        if (state == 0) {
            session.playPreview();
        } else if (state == 1) {
            session.pausePreview();
        } else if (state == 2) {
            session.seekPreview((long) (progress * stateInfo.getRecordedDurationMs()));
        }
    }

    @Override
    public void send(
            int state,
            boolean notify,
            int scheduleDate,
            int scheduleRepeatPeriod,
            int ttl,
            long effectId,
            long stars
    ) {
        if (session == null || stateInfo == null) return;
        if (state == 3) {
            pauseForPreview();
            return;
        }
        if (state != 1 && state != 4 || pendingSend != null) return;
        long duration = getCurrentDurationMs();
        if (duration < MINIMUM_DURATION_MS) {
            NotificationCenter.getInstance(currentAccount).postNotificationName(
                    NotificationCenter.audioRecordTooShort,
                    recordingGuid,
                    true,
                    (int) duration
            );
            cancel(false);
            return;
        }
        if (stateInfo.getState() == RoundVideoSession.State.RECORDING) {
            postRecordStopped(5);
        }
        pendingSend = new SendOptions(
                notify,
                scheduleDate,
                scheduleRepeatPeriod,
                ttl,
                effectId,
                stars
        );
        // the controls go the moment the message is sent, not with the flight; nothing may bring them back after
        // (the finishing state would re-show the row, the shape island with it)
        sentHidden = true;
        rowShown = false;
        zoomDial.setShown(false);
        buttonsLayout.animate().cancel();
        for (int i = 0; i < buttonsLayout.getChildCount(); i++) {
            final View child = buttonsLayout.getChildAt(i);
            child.animate().cancel();
            child.animate().alpha(0f).setStartDelay(0).setDuration(120L).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
        }
        shapeIsland.setOpen(false);
        shapeIsland.animate().cancel();
        shapeIsland.animate().alpha(0f).setStartDelay(0).setDuration(120L).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
        ObjectAnimator fade = ObjectAnimator.ofFloat(buttonsLayout, View.ALPHA, 0f);
        fade.setDuration(120L);
        fade.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        fade.start();
        finishPendingSend();
    }

    private boolean isSendFinishing() {
        return pendingSend != null
                && finishRequested
                && session != null
                && session.getStateInfo().getState() == RoundVideoSession.State.FINISHING;
    }

    /** Finishes a requested send once the session can finish: PAUSING and RESUMING defer it. */
    private void finishPendingSend() {
        if (pendingSend == null || finishRequested || session == null || stateInfo == null) return;
        RoundVideoSession.State state = stateInfo.getState();
        if (state == RoundVideoSession.State.PREVIEWING) {
            applyExternalTrim();
        } else if (state != RoundVideoSession.State.RECORDING) {
            return;
        }
        finishRequested = session.finish(!muted);
    }

    @Override
    public void cancel(boolean byGesture) {
        // A send that is already finishing is not cancelled by a late back press or gesture.
        if (isSendFinishing()) return;
        // Refused once the result was delivered: the recording is being sent.
        final boolean fromPreview = isPaused(); // deleted from the preview (the trash), not cancelled
        if (session == null || !session.cancel()) return;
        closing = true;
        cancelledFromPreview = fromPreview;
        cancelledBySlide = byGesture && !fromPreview;
        closeMouthShift = cancelledBySlide ? Math.min(0f, delegate.getRecordButtonSlide()) : Float.NaN;
        pendingSend = null;
        postRecordStopped(byGesture ? 0 : 6);
        if (upload != null) upload.release(true);
        upload = null;
        MediaController.getInstance().requestRecordAudioFocus(false);
        startAnimation(false, false);
    }

    @Override
    public View getButtonsLayout() {
        return buttonsLayout;
    }

    @Override
    public View getMuteImageView() {
        return muteImageView;
    }

    @Override
    public Paint getPaint() {
        return progressView.getPaint();
    }

    @Override
    public void hideCamera(boolean async) {
        destroy(async);
        cameraContainer.setTranslationX(0f);
        animationTranslationY = 0f;
        updateTranslationY();
        cameraContainer.setImageReceiver(null);
        MediaController.getInstance().resumeByRewind();
    }

    @Override
    public TextureView getTextureView() {
        return textureView;
    }

    @Override
    public InstantCameraViewBase.InstantViewCameraContainer getCameraContainer() {
        return cameraContainer;
    }

    @Override
    public void setIsMessageTransition(boolean messageTransition) {
        cameraContainer.messageTransition = messageTransition;
    }

    @Override
    public void resetCameraFile() {
    }

    @Override
    public void onPanTranslationUpdate(float translationY) {
        panTranslationY = translationY * 0.5f;
        updateTranslationY();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN
                && event.getY() > getMeasuredHeight() - getPaddingBottom()) {
            return false;
        }
        vmAnywhereZoom(event);
        return true;
    }

    private boolean anywhereZoom, shapeCloseGesture;

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        // the open shapes island closes on a touch anywhere else; off the controls that touch does nothing more
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && shapeIsland.isOpen()) {
            shapeIsland.getHitRect(shapeHit);
            final float x = event.getX() - (shapeIsland.getParent() == this ? 0 : ((View) shapeIsland.getParent()).getLeft());
            final float y = event.getY() - (shapeIsland.getParent() == this ? 0 : ((View) shapeIsland.getParent()).getTop());
            if (!shapeHit.contains((int) x, (int) y)) {
                shapeIsland.setOpen(false);
                if (!hitsChild(buttonsLayout, event.getX(), event.getY())) {
                    shapeCloseGesture = true;
                    return true;
                }
            }
        }
        if (shapeCloseGesture) {
            final int am = event.getActionMasked();
            if (am == MotionEvent.ACTION_UP || am == MotionEvent.ACTION_CANCEL) shapeCloseGesture = false;
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private final Rect shapeHit = new Rect();

    private static boolean hitsChild(ViewGroup g, float x, float y) {
        if (g == null || g.getVisibility() != VISIBLE || g.getAlpha() <= 0.01f) return false;
        final float gx = x - g.getLeft() - g.getTranslationX(), gy = y - g.getTop() - g.getTranslationY();
        for (int i = 0; i < g.getChildCount(); i++) {
            final View c = g.getChildAt(i);
            if (c.getVisibility() != VISIBLE || c.getAlpha() <= 0.01f) continue;
            if (gx >= c.getLeft() + c.getTranslationX() && gx < c.getRight() + c.getTranslationX()
                    && gy >= c.getTop() + c.getTranslationY() && gy < c.getBottom() + c.getTranslationY()) return true;
        }
        return false;
    }

    /** A drag anywhere off the circle and the controls turns the dial (the hand off the frame); a tap there still does
     *  nothing. */
    private void vmAnywhereZoom(MotionEvent event) {
        final int am = event.getActionMasked();
        if (am == MotionEvent.ACTION_DOWN) {
            anywhereZoom = session != null && stateInfo != null && stateInfo.canControlCamera() && !dualOn && event.getPointerCount() == 1;
        }
        if (!anywhereZoom) return;
        if (event.getPointerCount() > 1) {
            final MotionEvent c = MotionEvent.obtain(event);
            c.setAction(MotionEvent.ACTION_CANCEL);
            zoomDial.handleTouch(c);
            c.recycle();
            anywhereZoom = false;
            return;
        }
        if (am == MotionEvent.ACTION_UP && !zoomDial.isDragging()) { // a tap: nothing
            final MotionEvent c = MotionEvent.obtain(event);
            c.setAction(MotionEvent.ACTION_CANCEL);
            zoomDial.handleTouch(c);
            c.recycle();
        } else {
            zoomDial.handleTouch(event);
        }
        if (am == MotionEvent.ACTION_UP || am == MotionEvent.ACTION_CANCEL) anywhereZoom = false;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        return super.onInterceptTouchEvent(event);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        setScreenFlashEnabled(false);
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) pauseForHiddenWindow();
    }

    /**
     * The camera is evicted and the microphone silenced in the background, so an active recording
     * is kept as a paused preview, and preview playback stops.
     */
    private void pauseForHiddenWindow() {
        if (session == null || stateInfo == null) return;
        final RoundVideoSession.State state = stateInfo.getState();
        if (state == RoundVideoSession.State.RECORDING) {
            pauseForPreview();
        } else if (resumingFromPreview && (state == RoundVideoSession.State.STARTING || state == RoundVideoSession.State.RESUMING)) {
            if (session.pauseWhenRecordingStarts()) postRecordStopped(2);
        } else if (stateInfo.isPreviewPlaying()) {
            session.pausePreview();
        }
    }

    private int circleTop;

    /** The circle's size for a width × height view (its top in {@link #circleTop}). */
    private int measureCircle(int width, int height) {
        final int roomTop = AndroidUtilities.statusBarHeight + dp(24);
        int controlsTop = height - dp(CONTROLS_ROOM);
        int rowTop = 0, columnLeft = 0;
        final boolean anchored = delegate.getRecordControlsAnchor(anchorLoc);
        if (anchored) {
            final int lockCx = anchorLoc[0], lockCy = anchorLoc[1];
            getLocationInWindow(anchorLoc);
            controlsTop = lockCy - anchorLoc[1] - (int) (dp(ISLAND) * 1.5f) - dp(ROW_GAP);
            rowTop = lockCy - anchorLoc[1] - dp(ISLAND) / 2;
            columnLeft = lockCx - anchorLoc[0] - dp(ISLAND) / 2;
        }
        int roomBottom = controlsTop - dp(16);
        int newSize = Math.max(dp(160), Math.min(dp(370), Math.min(width - dp(32), roomBottom - roomTop)));
        int top = Math.min(Math.max(roomTop, (int) (height * 0.4f) - newSize / 2), Math.max(roomTop, roomBottom - newSize));
        if (anchored) {
            // short of room (the keyboard is up): a circle narrow enough to clear the stop's column may reach down to
            // the islands' row, centred between the top and the row
            final int rowRoomBottom = rowTop - dp(16);
            final int narrowSize = Math.min(Math.min(dp(370), width - dp(32)), Math.min(2 * (columnLeft - dp(16)) - width, rowRoomBottom - roomTop));
            if (narrowSize > newSize) {
                newSize = narrowSize;
                top = roomTop + (rowRoomBottom - roomTop - newSize) / 2;
            }
        }
        circleTop = top;
        return newSize;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // the circle: at most 370 dp, 16 dp in from the sides, its middle 40 % down the screen, within the room between
        // the status bar + 24 dp and the controls (over the play-once island)
        final boolean anchored = delegate.getRecordControlsAnchor(anchorLoc);
        int newSize = measureCircle(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec));
        int top = circleTop;
        if (session == null) {
            decidedSize = 0;
        } else if (decidedSize > 0) {
            // decided at the start: the keyboard going or coming mid-recording doesn't resize the circle
            newSize = decidedSize;
            top = decidedTop;
        } else if (anchored) {
            decidedSize = newSize;
            decidedTop = top;
        }
        final int inset = dp(CONTAINER_INSET);
        ((LayoutParams) cameraContainer.getLayoutParams()).topMargin = top - inset;
        ((LayoutParams) muteImageView.getLayoutParams()).gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        ((LayoutParams) muteImageView.getLayoutParams()).topMargin = top + newSize / 2 - dp(24);
        if (textureViewSize != newSize) {
            textureViewSize = newSize;
            cameraContainer.getLayoutParams().width = newSize + inset * 2;
            cameraContainer.getLayoutParams().height = newSize + inset * 2;
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        // the light reaches the screen's bottom (under the composer and the navigation bar), not just the padded area
        // above the composer
        frontLight.layout(0, 0, right - left, bottom - top);
        placeRow();
        if (pendingGenieOpen) {
            pendingGenieOpen = false;
            post(() -> {
                if (!opened || getVisibility() != VISIBLE) return;
                if (!startGenie(true)) { // no geometry after all: just show it
                    cameraContainer.setAlpha(1f);
                    cameraContainer.setScaleX(1f);
                    cameraContainer.setScaleY(1f);
                    buttonsLayout.setAlpha(1f);
                }
            });
        }
    }

    // Dual camera: the other camera as a circle on the diagonal of a corner, inside the inscribed circle, which is all
    // receivers show. Hidden, it waits small behind the main circle's edge, so it rolls out from behind it and back.
    // It can be dragged to any corner and lands there with the throw's inertia; a tap swaps the cameras. The file packs
    // both cameras into slots of its frame and carries the window's moves as display metadata.
    private ImageView dualButton;
    private VideoMessageDualIcon dualIcon;
    private boolean dualOn, dualSwapped;
    private int pipCorner; // 0 top right, 1 bottom right, 2 bottom left, 3 top left
    private float pipK, pipKVel;           // 0 hidden … 1 out
    private float pipX = 0.71f, pipY = 0.29f, pipVX, pipVY; // the corner's place it is going to / at
    private float swapK, swapVel;
    private boolean pipDragging, pipDown;
    private float pipDownX, pipDownY, pipGrabDX, pipGrabDY;
    private long pipDownTime, pipLastTickMs;
    private VelocityTracker pipVelocity;
    private boolean pipLoopPosted;
    // the PiP reaches past the main shape's edge, inside the frame's square; it comes out from under it
    private static final float PIP_R = RoundVideoDualLayout.PIP_RADIUS, PIP_HIDDEN_R = RoundVideoDualLayout.PIP_HIDDEN_RADIUS,
            PIP_DIST = RoundVideoDualLayout.PIP_DISTANCE, PIP_HIDDEN_DIST = RoundVideoDualLayout.PIP_HIDDEN_DISTANCE;

    private void updateMainFacing() {
        if (session == null) return;
        final RoundVideoSession.CameraFacing active = capabilities != null ? capabilities.getActiveFacing() : null;
        session.setMainFacing(dualSwapped && active != null
                ? (active == RoundVideoSession.CameraFacing.FRONT ? RoundVideoSession.CameraFacing.BACK : RoundVideoSession.CameraFacing.FRONT)
                : null);
    }

    private void resetDual() {
        dualOn = false;
        dualSwapped = false;
        pipK = pipKVel = swapK = swapVel = 0f;
        swapStartMs = 0;
        if (pipExitSnap != null) { pipExitSnap.recycle(); pipExitSnap = null; pipExitPaint.setShader(null); }
        pipShownOn = false;
        clipMode = -1;
        pipCorner = 0;
        pipX = cornerX(0, PIP_DIST);
        pipY = cornerY(0, PIP_DIST);
        pipVX = pipVY = 0f;
        pipDragging = pipDown = false;
        if (dualIcon != null) {
            dualIcon.setActive(false);
            dualIcon.setCorner(0);
        }
        if (dualButton != null) setDualEnabled(false, false);
    }

    private static final float DUAL_DISABLED_ALPHA = 0.45f;

    private float islandAlpha(View child) {
        return child == dualButton && !dualButton.isEnabled() ? DUAL_DISABLED_ALPHA : 1f;
    }

    private void setDualEnabled(boolean enabled, boolean animated) {
        dualButton.setVisibility(plainRound || isDualRuledOut() ? GONE : VISIBLE);
        dualButton.setEnabled(enabled);
        dualButton.setClickable(enabled);
        dualButton.animate().cancel();
        final boolean shown = rowShown && lockGateK > 0f;
        final float to = (enabled ? 1f : DUAL_DISABLED_ALPHA) * (shown ? 1f : 0f), sc = shown ? 1f : 0.6f;
        if (animated) {
            dualButton.animate().alpha(to).scaleX(sc).scaleY(sc).setStartDelay(0).setDuration(220).setInterpolator(CubicBezierInterpolator.EASE_OUT).start();
        } else {
            dualButton.setAlpha(to);
            dualButton.setScaleX(sc);
            dualButton.setScaleY(sc);
        }
    }

    private void updatePlainRound() {
        plainRound = secretChat || !MessagesController.getInstance(currentAccount).config.roundVideoEffectsEnabled.get();
    }

    /** A dimmed island says "not now"; where both cameras cannot be had at all there is no island. */
    private boolean isDualRuledOut() {
        return RoundVideoSession.isDualRuledOutByDevice(getContext()) || session != null && session.isDualRuledOut();
    }

    private void updateDualAvailability() {
        if (dualButton == null || session == null) return;
        final boolean available = !plainRound && session.isDualPipAvailable();
        if (available == dualButton.isEnabled()) {
            if (!available && dualButton.getVisibility() == VISIBLE && isDualRuledOut()) setDualEnabled(false, false);
            return;
        }
        if (!available) {
            // zooming ends dual-active in this recorder: the island goes inert with it
            dualOn = false;
            if (dualIcon != null) dualIcon.setActive(false);
            syncShapeCut();
            startPipLoop();
        }
        setDualEnabled(available, true);
    }

    private static float cornerX(int corner, float dist) {
        return RoundVideoDualLayout.cornerX(corner, dist);
    }

    private static float cornerY(int corner, float dist) {
        return RoundVideoDualLayout.cornerY(corner, dist);
    }

    private void toggleDual() {
        if (session == null || stateInfo == null || !stateInfo.canControlCamera()) return;
        dualOn = !dualOn;
        if (!dualOn && !dualSwapped && pipK > 0.95f && swapK < 0.001f) startPipExit();
        if (!dualOn && dualSwapped) startSwap(); // tucked away: the main camera is the main picture again
        syncShapeCut();
        if (dualIcon != null) dualIcon.setActive(dualOn);
        try {
            dualButton.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        } catch (Exception ignore) {}
        startPipLoop();
    }

    private void startPipLoop() {
        pipLastTickMs = 0;
        if (pipLoopPosted) return;
        pipLoopPosted = true;
        postOnAnimation(pipTick);
    }

    /** One step of a critically-damped-ish spring (response r s, damping z) on value x with velocity v towards t. */
    private static float[] springStep(float x, float v, float t, float response, float damping, float dt) {
        final float w = (float) (2 * Math.PI / response);
        final float a = w * w * (t - x) - 2f * damping * w * v;
        v += a * dt;
        x += v * dt;
        return new float[]{x, v};
    }

    private final Runnable pipTick = new Runnable() {
        @Override
        public void run() {
            pipLoopPosted = false;
            final long now = SystemClock.uptimeMillis();
            final float dt = pipLastTickMs == 0 ? 1f / 60f : Math.min(0.033f, (now - pipLastTickMs) / 1000f);
            pipLastTickMs = now;
            boolean moving = false;
            // out with a light overshoot (~0.24 s), back without one (~0.18 s)
            float[] r = springStep(pipK, pipKVel, dualOn ? 1f : 0f, dualOn ? 0.24f : 0.18f, dualOn ? 0.8f : 1f, dt);
            pipK = r[0]; pipKVel = r[1];
            if (Math.abs(pipK - (dualOn ? 1f : 0f)) > 0.002f || Math.abs(pipKVel) > 0.01f) moving = true;
            else pipK = dualOn ? 1f : 0f;
            // the corner; dragging, the finger leads
            if (!pipDragging) {
                final float tx = cornerX(pipCorner, PIP_DIST), ty = cornerY(pipCorner, PIP_DIST);
                r = springStep(pipX, pipVX, tx, 0.42f, 0.86f, dt);
                pipX = r[0]; pipVX = r[1];
                r = springStep(pipY, pipVY, ty, 0.42f, 0.86f, dt);
                pipY = r[0]; pipVY = r[1];
                // the landing's inertia never carries it out of the square
                pipX = Math.max(PIP_MIN_X, Math.min(1f - PIP_MIN_X, pipX));
                pipY = Math.max(PIP_MIN_TOP, Math.min(1f - PIP_MIN_BOTTOM, pipY));
                if (Math.abs(pipX - tx) + Math.abs(pipY - ty) > 0.001f || Math.abs(pipVX) + Math.abs(pipVY) > 0.01f) moving = true;
                else { pipX = tx; pipY = ty; }
            }
            final float swapTarget = dualSwapped ? 1f : 0f;
            if (swapStartMs != 0) {
                final float s = Math.min(1f, (AnimationUtils.currentAnimationTimeMillis() - swapStartMs) / (float) RoundVideoDualLayout.SWAP_DURATION_MS);
                swapK = swapFrom + (swapTarget - swapFrom) * RoundVideoDualLayout.swapEase(s);
                if (s >= 1f) {
                    swapK = swapTarget;
                    swapStartMs = 0;
                } else {
                    moving = true;
                }
            } else if (swapK != swapTarget) {
                swapK = swapTarget;
            }
            pushPip();
            syncShapeCut();
            syncClipMode();
            if (moving || pipDragging) {
                pipLoopPosted = true;
                postOnAnimation(this);
            }
        }
    };

    // the PiP with its whole shadow (RoundVideoPipRenderer: 1.1 of it, 0.06 lower) inside the frame: no straight cut
    private static final float PIP_MIN_X = PIP_R * 1.10f, PIP_MIN_TOP = PIP_R * 1.04f, PIP_MIN_BOTTOM = PIP_R * 1.16f;

    /** The finger's position kept inside [lo, hi] (the frame: past it the PiP would be cut), easing into the walls. */
    private static float rubber(float v, float lo, float hi) {
        final float m = 0.02f;
        if (v > hi - m) return hi - m + m * (float) Math.tanh((v - (hi - m)) / m);
        if (v < lo + m) return lo + m - m * (float) Math.tanh(((lo + m) - v) / m);
        return v;
    }

    private long swapStartMs;
    private float swapFrom;

    /** The cameras trade places: the swap's ease starts (or turns round) from where it is. */
    private void startSwap() {
        dualSwapped = !dualSwapped;
        updateMainFacing();
        swapFrom = swapK;
        swapStartMs = AnimationUtils.currentAnimationTimeMillis();
        if (session != null) session.setDualSwapTimeline(swapFrom, dualSwapped ? 1f : 0f, swapStartMs);
        startPipLoop();
    }

    // dual off: the PiP as it is on screen, taken once, goes out on the view at the display's rate (quick and crisp)
    // while GL stops drawing it at once
    private Bitmap pipExitSnap;
    private long pipExitStartMs;
    private float pipExitCx, pipExitCy, pipExitHalf, pipExitPx, pipExitPy, pipExitR;
    private final RectF pipExitSrc = new RectF();
    private final RectF pipExitDst = new RectF();
    private final Matrix pipExitMatrix = new Matrix();
    private final Paint pipExitPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private static final float PIP_EXIT_MS = 170f;

    private void startPipExit() {
        final int w = textureView.getWidth(), h = textureView.getHeight();
        if (w <= 0 || h <= 0 || !textureView.isAvailable()) return;
        try {
            final int bw = w / 2, bh = h / 2;
            final Bitmap frame = textureView.getBitmap(bw, bh);
            if (frame == null) return;
            final float half = PIP_R * 1.24f; // with its shadow
            final int l = Math.max(0, Math.round((pipX - half) * bw)), t = Math.max(0, Math.round((pipY - half) * bh));
            final int r = Math.min(bw, Math.round((pipX + half) * bw)), b = Math.min(bh, Math.round((pipY + half) * bh));
            if (r - l < 4 || b - t < 4) { frame.recycle(); return; }
            if (pipExitSnap != null) pipExitSnap.recycle();
            pipExitSnap = Bitmap.createBitmap(frame, l, t, r - l, b - t);
            frame.recycle();
            pipExitSrc.set(0, 0, pipExitSnap.getWidth(), pipExitSnap.getHeight());
            pipExitCx = (l + r) / 2f / bw;
            pipExitCy = (t + b) / 2f / bh;
            pipExitHalf = (r - l) / 2f / bw;
            pipExitPx = pipShownX;
            pipExitPy = pipShownY;
            pipExitR = pipShownR;
            // the snapshot is a square around the PiP: only its circle is drawn, never the main picture around it
            pipExitPaint.setShader(new BitmapShader(pipExitSnap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        } catch (Throwable e) {
            pipExitSnap = null;
            return;
        }
        pipExitStartMs = AnimationUtils.currentAnimationTimeMillis();
        pipK = pipKVel = 0f; // GL stops drawing it now
        pushPip();
        if (previewContainer != null) previewContainer.invalidate();
    }

    private void drawPipExit(Canvas canvas) {
        final Bitmap snap = pipExitSnap;
        if (snap == null || textureView == null) return;
        final float t = Math.min(1f, (AnimationUtils.currentAnimationTimeMillis() - pipExitStartMs) / PIP_EXIT_MS);
        if (t >= 1f) {
            pipExitSnap = null;
            pipExitPaint.setShader(null);
            snap.recycle();
            return;
        }
        final float e = t * t, s = 1f - 0.4f * e;
        final float w = textureView.getWidth(), h = textureView.getHeight();
        final float cx = textureView.getLeft() + pipExitCx * w, cy = textureView.getTop() + pipExitCy * h, half = pipExitHalf * w * s;
        pipExitDst.set(cx - half, cy - half, cx + half, cy + half);
        pipExitPaint.setAlpha((int) (255 * (1f - e)));
        pipExitMatrix.setRectToRect(pipExitSrc, pipExitDst, Matrix.ScaleToFit.FILL);
        pipExitPaint.getShader().setLocalMatrix(pipExitMatrix);
        final float px = cx + (pipExitPx - pipExitCx) * w * s, py = cy + (pipExitPy - pipExitCy) * h * s;
        canvas.drawCircle(px, py, pipExitR * w * s + 0.5f, pipExitPaint);
        previewContainer.postInvalidateOnAnimation();
    }

    private void pushPip() {
        if (session == null) return;
        final float k = Math.max(0f, pipK);
        final int c = pipCorner;
        // hidden: small, beyond the main circle's edge on the same diagonal (the circle's crop hides it)
        final float hx = cornerX(c, PIP_HIDDEN_DIST), hy = cornerY(c, PIP_HIDDEN_DIST);
        final float cx = hx + (pipX - hx) * k, cy = hy + (pipY - hy) * k;
        final float rad = PIP_HIDDEN_R + (PIP_R - PIP_HIDDEN_R) * k;
        final boolean out = k > 0.001f || swapK > 0.001f;
        if (out && !pipWasOut) {
            // the view keeps cutting the shape until GL's first frame with the PiP (and its cut) is on screen: handing
            // over at once shows the uncut square for a frame
            pipHandoffUntil = SystemClock.uptimeMillis() + SHAPE_GL_HANDOFF_MS;
            if (previewContainer != null) previewContainer.postInvalidateDelayed(SHAPE_GL_HANDOFF_MS + 16);
        }
        pipWasOut = out;
        session.setDualPip(out, cx, cy, rad, 1f, swapK);
        pipShownOn = k > 0.001f && (swapK < 0.001f || swapK > 0.999f);
        session.setDisplayDual(dualOn, dualSwapped);
        session.setDisplayPipCorner(pipCorner);
        session.setDisplayPipDrag(pipDragging, pipX, pipY);
        pipShownX = cx;
        pipShownY = cy;
        pipShownR = rad;
        // the container's clip is recorded with its drawing (the texture's frames don't redraw it): re-record it as the
        // PiP moves, so a clip never lags behind it and is dropped the moment GL's own cut is on screen
        if (previewContainer != null) previewContainer.invalidate();
    }

    private boolean pipShownOn;
    private boolean pipWasOut;
    private boolean closing; // the cancelled session is on its way out (genie / dust), still set
    private int closeGen;

    /** The dual PiP is drawn (GL cuts the shape, the circle included) and the hand-over to GL's cut is over. */
    private boolean glCutsAll() {
        return (pipK > 0.001f || swapK > 0.001f) && !shapeClipByView();
    }
    private final Path pipClip = new Path();
    private float pipShownX, pipShownY, pipShownR;
    private boolean shapeMorphByView;
    private long shapeClipUntil;

    /** Without the dual PiP the view cuts the live frame (still or springing: one edge, no handoff); with it GL cuts,
     *  and the view keeps cutting a moment after a switch (until GL's own cut is on screen). */
    private boolean shapeClipByView() {
        final long now = SystemClock.uptimeMillis();
        // the PiP coming out: until GL's first frame with its cut is on screen, 150 ms at most
        if (now < pipHandoffUntil && (session == null || !session.isPipCutShown())) return true;
        return shapeMorphByView || now < shapeClipUntil;
    }

    private long pipHandoffUntil;

    /** With the dual PiP out, GL keeps cutting (it draws the PiP over its cut, whole). */
    private boolean shapeMorphByViewAllowed() {
        return !dualOn && pipK <= 0.001f;
    }

    private void setShapeMorphByView(boolean on) {
        if (shapeMorphByView == on) return;
        shapeMorphByView = on;
        if (on) {
            if (session != null) session.setPreviewShapeByView(true);
        } else {
            shapeClipUntil = SystemClock.uptimeMillis() + SHAPE_GL_HANDOFF_MS;
            if (session != null) session.setPreviewShapeByView(false);
            if (previewContainer != null) previewContainer.postInvalidateDelayed(SHAPE_GL_HANDOFF_MS + 16);
        }
        if (previewContainer != null) previewContainer.invalidate();
    }

    private static final long SHAPE_GL_HANDOFF_MS = 150;

    private void syncShapeCut() {
        if (shapeLoopPosted) return; // springing: shapeTick decides
        setShapeMorphByView(shownShapeRadii != null && shapeMorphByViewAllowed());
    }

    private boolean handlePipTouch(View view, MotionEvent event) {
        if (!dualOn || pipK < 0.95f || view.getWidth() == 0) {
            pipDown = false;
            return false;
        }
        final float w = view.getWidth(), h = view.getHeight();
        final float nx = event.getX() / w, ny = event.getY() / h;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                final float d = (float) Math.hypot(nx - pipX, ny - pipY);
                if (d > PIP_R * 1.25f) return false; // not on it: the zoom's
                pipDown = true;
                pipDragging = false;
                pipDownX = nx;
                pipDownY = ny;
                pipGrabDX = pipX - nx;
                pipGrabDY = pipY - ny;
                pipDownTime = event.getEventTime();
                if (pipVelocity != null) pipVelocity.recycle();
                pipVelocity = VelocityTracker.obtain();
                pipVelocity.addMovement(event);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (!pipDown) return false;
                if (pipVelocity != null) pipVelocity.addMovement(event);
                if (!pipDragging && Math.hypot((nx - pipDownX) * w, (ny - pipDownY) * h) > dp(8)) {
                    pipDragging = true;
                    startPipLoop();
                }
                if (pipDragging) {
                    float x = nx + pipGrabDX, y = ny + pipGrabDY;
                    // it follows the finger; past the square's edge it gives like rubber
                    x = rubber(x, PIP_MIN_X, 1f - PIP_MIN_X);
                    y = rubber(y, PIP_MIN_TOP, 1f - PIP_MIN_BOTTOM);
                    pipX = x;
                    pipY = y;
                    pushPip();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (!pipDown) return false;
                pipDown = false;
                if (pipVelocity != null) {
                    pipVelocity.addMovement(event);
                    pipVelocity.computeCurrentVelocity(1000);
                }
                if (pipDragging) {
                    // where it is thrown: the corner it would reach with its speed
                    final float vx = pipVelocity != null ? pipVelocity.getXVelocity() / w : 0f;
                    final float vy = pipVelocity != null ? pipVelocity.getYVelocity() / h : 0f;
                    final float px = pipX + vx * 0.12f, py = pipY + vy * 0.12f;
                    final boolean right = px >= 0.5f, bottom = py >= 0.5f;
                    final int corner = right ? (bottom ? 1 : 0) : (bottom ? 2 : 3);
                    // a throw's speed carries into the landing, a little
                    final float sp = (float) Math.hypot(vx, vy), cap = 1.2f;
                    pipVX = sp > cap ? vx * cap / sp : vx;
                    pipVY = sp > cap ? vy * cap / sp : vy;
                    pipDragging = false;
                    if (corner != pipCorner) {
                        pipCorner = corner;
                        if (dualIcon != null) dualIcon.setCorner(corner);
                    }
                    try {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    } catch (Exception ignore) {}
                } else if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    // a tap: the cameras trade places
                    startSwap();
                    try {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    } catch (Exception ignore) {}
                }
                if (pipVelocity != null) {
                    pipVelocity.recycle();
                    pipVelocity = null;
                }
                startPipLoop();
                return true;
            }
        }
        return pipDown;
    }

    // shapes: each radius is its own spring from where it is, with its speed: a new shape mid-morph carries on with
    // the inertia, each shape slightly overshoots itself and settles
    private VideoMessageShapeIsland shapeIsland;
    private float rowBaseX;
    private int currentShape;
    private final float[] shapeR = new float[RoundVideoShapes.SAMPLES];
    private final float[] shapeV = new float[RoundVideoShapes.SAMPLES];
    private boolean shapeLoopPosted, shapeInit;
    private volatile float[] shownShapeRadii;
    private final Path shapeClip = new Path();

    private void setShownShape(float[] radii) {
        final boolean outlineChanged = (shownShapeRadii == null) != (radii == null);
        shownShapeRadii = radii;
        if (outlineChanged && textureOverlayView != null) textureOverlayView.invalidateOutline();
        if (previewContainer != null) previewContainer.invalidate();
        if (genieView != null) genieView.setShape(radii);
        if (progressView != null) progressView.setShapeRadii(radii);
        if (zoomDial != null) zoomDial.setShape(radii);
    }
    private long shapeLastMs;

    private void startShapeMorph() {
        if (!shapeInit) {
            Arrays.fill(shapeR, 1f);
            shapeInit = true;
        }
        shapeLastMs = 0;
        if (!shapeLoopPosted) {
            shapeLoopPosted = true;
            postOnAnimation(shapeTick);
        }
    }

    private final Runnable shapeTick = new Runnable() {
        @Override
        public void run() {
            shapeLoopPosted = false;
            if (session == null) return;
            final long now = SystemClock.uptimeMillis();
            final float dt = shapeLastMs == 0 ? 1f / 60f : Math.min(0.033f, (now - shapeLastMs) / 1000f);
            shapeLastMs = now;
            final float[] target = RoundVideoShapes.profile(currentShape);
            final float w0 = (float) (2 * Math.PI / 0.46f), z = 1f;
            boolean moving = false;
            final float[] out = new float[shapeR.length];
            for (int i = 0; i < shapeR.length; i++) {
                shapeV[i] += (w0 * w0 * (target[i] - shapeR[i]) - 2f * z * w0 * shapeV[i]) * dt;
                shapeR[i] += shapeV[i] * dt;
                if (Math.abs(target[i] - shapeR[i]) > 0.0015f || Math.abs(shapeV[i]) > 0.01f) moving = true;
                out[i] = Math.min(1f, shapeR[i]); // receivers crop to the circle
            }
            if (!moving) {
                System.arraycopy(target, 0, shapeR, 0, shapeR.length);
                Arrays.fill(shapeV, 0f);
                final float[] still = currentShape == RoundVideoShapes.CIRCLE ? null : target.clone();
                session.setShapeRadii(still);
                setShownShape(still);
                setShapeMorphByView(still != null && shapeMorphByViewAllowed());
                return;
            }
            setShapeMorphByView(shapeMorphByViewAllowed());
            session.setShapeRadii(out);
            setShownShape(out);
            shapeLoopPosted = true;
            postOnAnimation(this);
        }
    };

    private VideoMessageZoomDial zoomDial;
    private float zoomRatioShown = 1f;
    private ValueAnimator zoomDialAnimator;

    /** The dial's lens / drag: to that ratio on a short spring in log scale. */
    private void zoomTo(float ratio) {
        if (session == null || capabilities == null) return;
        final float max = Math.max(1.01f, Math.min(10f, capabilities.getMaximumZoomRatio()));
        if (zoomDialAnimator != null) zoomDialAnimator.cancel();
        if (zoomDial != null && zoomDial.isDragging()) {
            // under the finger: at once (a fresh animator per move event, each cancelled before its first frame,
            // would hold the zoom where it was until the lift)
            zoomRatioShown = Math.max(1f, Math.min(max, ratio));
            zoomProgress = (zoomRatioShown - 1f) / (max - 1f);
            session.setZoom(zoomProgress);
            return;
        }
        final float from = (float) Math.log(zoomRatioShown), to = (float) Math.log(Math.max(1f, Math.min(max, ratio)));
        zoomDialAnimator = ValueAnimator.ofFloat(from, to);
        zoomDialAnimator.addUpdateListener(a -> {
            zoomRatioShown = (float) Math.exp((float) a.getAnimatedValue());
            zoomProgress = (zoomRatioShown - 1f) / (max - 1f);
            session.setZoom(zoomProgress);
        });
        zoomDialAnimator.setDuration(260);
        zoomDialAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                postDelayed(InstantCameraView2.this::updateDualAvailability, 1500); // zoom may end dual-active
            }
        });
        zoomDialAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        zoomDialAnimator.start();
    }

    /** The record button held and slid up beside the lock: k 0..1 → 1×..max in log scale, the dial on. */
    public void vmHoldZoom(float k) {
        if (session == null || capabilities == null || stateInfo == null || !stateInfo.canControlCamera()) return;
        final float max = Math.max(1.01f, Math.min(10f, capabilities.getMaximumZoomRatio()));
        if (zoomDialAnimator != null) zoomDialAnimator.cancel();
        zoomRatioShown = (float) Math.exp(k * Math.log(max));
        zoomProgress = (zoomRatioShown - 1f) / (max - 1f);
        session.setZoom(zoomProgress);
        if (!dualOn) zoomDial.holdDial(zoomRatioShown);
    }

    /** The video's bottom edge in window coordinates (NaN when not laid out). */
    public float vmVideoBottomInWindow() {
        if (cameraContainer == null || cameraContainer.getHeight() == 0) return Float.NaN;
        cameraContainer.getLocationInWindow(vmTmpLoc);
        return vmTmpLoc[1] + (cameraContainer.getHeight() - dp(CONTAINER_INSET)) * cameraContainer.getScaleY();
    }

    private final int[] vmTmpLoc = new int[2];

    public void vmHoldZoomEnd() {
        zoomDial.endHoldDial();
    }

    private final VideoMessageGenieView genieView;
    private final RectF genieCircle = new RectF(), genieMouth = new RectF();
    private boolean pendingGenieOpen, genieLayoutWaited;

    /** The circle's room changed since the last layout (the keyboard came up while it was hidden). */
    private boolean laidOutForOtherRoom() {
        if (getMeasuredWidth() == 0) return false;
        final int size = measureCircle(getMeasuredWidth(), getMeasuredHeight());
        return size != textureViewSize || circleTop - dp(CONTAINER_INSET) != ((LayoutParams) cameraContainer.getLayoutParams()).topMargin;
    }
    private boolean cancelledFromPreview, cancelledBySlide;
    private float closeMouthShift = Float.NaN;
    private VideoMessageDust dust;

    /** The live picture as the screen shows it: transparent outside the shape. */
    private Bitmap cutToShape(Bitmap source) {
        final float[] radii = shownShapeRadii;
        if (radii == null) return source;
        final Bitmap out = Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(out);
        final Path path = new Path();
        RoundVideoShapes.outline(path, radii, out.getWidth() / 2f, out.getHeight() / 2f, out.getWidth() / 2f);
        c.clipPath(path);
        c.drawBitmap(source, 0, 0, null);
        return out;
    }

    private Bitmap recentReadback;
    private long recentReadbackMs;

    /** The view's frame read back a moment ago (when the recording ended), once. */
    private Bitmap takeRecentReadback() {
        final Bitmap b = recentReadback;
        recentReadback = null;
        if (b == null || b.isRecycled()) return null;
        if (SystemClock.uptimeMillis() - recentReadbackMs > 150) {
            b.recycle();
            return null;
        }
        return b;
    }

    private float savedRefreshRate = Float.NaN;

    /** The window at 60 Hz while the camera is up: the GL preview (the camera, the swap, the flip) and the views compose
     *  on the same beat (at 120 Hz the two drift and the swap shows every other frame). */
    // The window's own frames, timed while the camera records: the camera switch's turn is paced by what one costs.
    private Object windowFrameListener;
    private float windowFrameCostMs;
    private static final int WINDOW_FRAMES_TO_SKIP = 8;
    private int windowFramesSeen;

    private void watchWindowFrames(boolean watch) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || watch == (windowFrameListener != null)) return;
        Activity activity = delegate.getParentActivity();
        if (activity == null) activity = AndroidUtilities.findActivity(getContext());
        if (activity == null) return;
        if (watch) {
            windowFrameCostMs = 0f;
            windowFramesSeen = 0;
            windowFrameListener = WindowFrames.watch(activity.getWindow(), this::onWindowFrame);
        } else {
            WindowFrames.unwatch(activity.getWindow(), windowFrameListener);
            windowFrameListener = null;
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.N)
    private static final class WindowFrames {
        static Object watch(Window window, Utilities.Callback<Long> onFrame) {
            final Window.OnFrameMetricsAvailableListener listener = (w, metrics, dropped) ->
                    onFrame.run(metrics.getMetric(FrameMetrics.TOTAL_DURATION));
            window.addOnFrameMetricsAvailableListener(listener, new Handler(Looper.getMainLooper()));
            return listener;
        }

        static void unwatch(Window window, Object listener) {
            window.removeOnFrameMetricsAvailableListener((Window.OnFrameMetricsAvailableListener) listener);
        }
    }

    private void onWindowFrame(Long costNs) {
        // a turn's own frames are held up by each other, and the first ones by the opening
        if (session == null || stateInfo == null || stateInfo.getState() != RoundVideoSession.State.RECORDING
                || cameraFlipInProgress || session.isShapeTurning() || ++windowFramesSeen <= WINDOW_FRAMES_TO_SKIP) return;
        final float costMs = costNs / 1_000_000f;
        windowFrameCostMs = windowFrameCostMs == 0f ? costMs : windowFrameCostMs + (costMs - windowFrameCostMs) * 0.1f;
        session.setWindowFrameCost((long) (windowFrameCostMs * 1_000_000f));
    }

    private void setDisplayRate(boolean camera) {
        Activity activity = delegate.getParentActivity();
        if (activity == null) activity = AndroidUtilities.findActivity(getContext());
        if (activity == null) return;
        final WindowManager.LayoutParams at = activity.getWindow().getAttributes();
        if (camera) {
            if (Float.isNaN(savedRefreshRate)) savedRefreshRate = at.preferredRefreshRate;
            if (at.preferredRefreshRate == 60f) return;
            at.preferredRefreshRate = 60f;
        } else {
            if (Float.isNaN(savedRefreshRate)) return;
            at.preferredRefreshRate = savedRefreshRate;
            savedRefreshRate = Float.NaN;
        }
        activity.getWindow().setAttributes(at);
    }

    private static Bitmap mutableCopy(Bitmap b) {
        if (b == null || b.isMutable()) return b;
        try {
            return b.copy(Bitmap.Config.ARGB_8888, true);
        } catch (Throwable e) {
            return b;
        }
    }

    /** The dual PiP taken out of the picture (it fades in place, only the main video goes to the bin): its own bitmap,
     *  and its place in the genie's coordinates into {@code outRect}. */
    private Bitmap cutOutPip(Bitmap source, Bitmap picture, RectF outRect, float px, float py, float pr) {
        if (picture == null || !picture.isMutable() || genieCircle.width() <= 0) return null;
        try {
            final float w = picture.getWidth(), h = picture.getHeight();
            final float r = pr * w * 1.03f, cx = px * w, cy = py * h;
            final int side = Math.max(2, Math.round(2 * r));
            final Bitmap snap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
            final Canvas sc = new Canvas(snap);
            final Path clip = new Path();
            clip.addCircle(side / 2f, side / 2f, side / 2f, Path.Direction.CW);
            sc.clipPath(clip);
            sc.drawBitmap(source, side / 2f - cx, side / 2f - cy, null);
            final Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
            clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            new Canvas(picture).drawCircle(cx, cy, r, clear);
            final float k = genieCircle.width() / w;
            outRect.set(genieCircle.left + (cx - r) * k, genieCircle.top + (cy - r) * k, genieCircle.left + (cx + r) * k, genieCircle.top + (cy + r) * k);
            return snap;
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * Opens / closes through the genie: the circle's picture (the camera's last frame while it starts; the live frame
     * on the way back) is warped out of / into the chat's video button. The real circle is hidden meanwhile and shown
     * on the very frame the genie ends. The islands come in on the same beat and leave all at once. Returns false when
     * the geometry is not known yet (the plain scale animation runs).
     */
    private boolean startGenie(boolean open) {
        if (open && (getMeasuredWidth() == 0 || textureViewSize == 0 || !genieLayoutWaited && laidOutForOtherRoom())) {
            // created on the first press: not laid out yet — the genie starts on the first layout (nothing shows before);
            // so too when the composer moved since the last layout (the keyboard came up): the circle's room changed
            genieLayoutWaited = true;
            pendingGenieOpen = true;
            cameraContainer.setAlpha(0f);
            buttonsLayout.setAlpha(0f);
            opened = true;
            requestLayout();
            return true;
        }
        pendingGenieOpen = false;
        if (getMeasuredWidth() == 0 || textureViewSize == 0) return false;
        final float inset = dp(CONTAINER_INSET);
        final float left = (getMeasuredWidth() - textureViewSize) / 2f;
        final float top = ((LayoutParams) cameraContainer.getLayoutParams()).topMargin + inset + panTranslationY;
        genieCircle.set(left, top, left + textureViewSize, top + textureViewSize);

        Bitmap picture = lastBitmap;
        Bitmap rawLive = null;
        if (!open) {
            try {
                Bitmap live = takeRecentReadback();
                if (live == null) live = textureView.getBitmap(Math.min(textureViewSize, dp(240)), Math.min(textureViewSize, dp(240)));
                if (live != null) picture = cutToShape(rawLive = live);
            } catch (Throwable ignore) {
            }
            final boolean bySlide = cancelledBySlide;
            cancelledBySlide = false;
            if ((cancelledFromPreview || bySlide) && picture != null && delegate.getRecordTrashAnchor(pourLoc)) {
                // the trash: dust into the composer's trash, not back into the button; slid away, into the bin the red
                // dot turns into on the left
                cancelledFromPreview = false;
                final int trashX = pourLoc[0], trashY = pourLoc[1];
                getLocationInWindow(anchorLoc);
                final RectF windowCircle = new RectF(genieCircle);
                windowCircle.offset(anchorLoc[0], anchorLoc[1]);
                if (delegate.dustRecordCircle(picture, windowCircle, null)) {
                    final RectF pipRect = new RectF();
                    final boolean file = textureShowsFile();
                    final boolean pipShown = !file && dualOn && pipK > 0.95f;
                    final Bitmap pipSnap = pipShown && rawLive != null ? cutOutPip(rawLive, picture = mutableCopy(picture), pipRect,
                            pipShownX, pipShownY, pipShownR) : null;
                    dust = new VideoMessageDust(picture, new RectF(genieCircle), trashX - anchorLoc[0], trashY - anchorLoc[1], null, bySlide ? 1.6f : 1f);
                    final int gen = closeGen;
                    genieView.startDust(dust, () -> {
                        if (gen != closeGen) return; // a new recording took over
                        dust = null;
                        hideCamera(true);
                        setVisibilityFromPause = false;
                        setVisibility(INVISIBLE);
                    });
                    if (pipSnap != null) genieView.setDustFadeSnap(pipSnap, pipRect);
                    opened = false;
                    if (parentView != null) parentView.invalidate();
                    cameraContainer.animate().cancel();
                    cameraContainer.setAlpha(0f);
                    buttonsLayout.animate().alpha(0f).setDuration(160L).start();
                    shapeIsland.animate().alpha(0f).setStartDelay(0).setDuration(160L).start();
                    muteImageView.setAlpha(0f);
                    return true;
                }
            }
            cancelledFromPreview = false;
        }
        if (!delegate.getRecordControlsAnchor(anchorLoc)) return false;
        final int lockCx = anchorLoc[0], lockCy = anchorLoc[1];
        getLocationInWindow(anchorLoc);
        final float buttonCx = lockCx - anchorLoc[0] + dp(ChatActivityEnterView.VM_COLUMN_SHIFT);
        final float buttonCy = lockCy - anchorLoc[1] + dp(97);
        final float mouthR = dp(20);
        genieMouth.set(buttonCx - mouthR, buttonCy - mouthR, buttonCx + mouthR, buttonCy + mouthR);
        opened = open;
        if (parentView != null) parentView.invalidate();
        cameraContainer.animate().cancel();
        cameraContainer.setScaleX(1f);
        cameraContainer.setScaleY(1f);
        cameraContainer.setTranslationX(0f);
        animationTranslationY = 0f;
        updateTranslationY();
        cameraContainer.setAlpha(0f);
        final int gen = closeGen;
        genieView.start(open, picture, genieCircle, genieMouth, open && drawInitialPlaceholder ? 40 / 255f : 0f, wasOpen -> {
            if (gen != closeGen) return; // a new recording took over
            if (wasOpen) {
                cameraContainer.setAlpha(1f);
            } else {
                hideCamera(true);
                setVisibilityFromPause = false;
                setVisibility(INVISIBLE);
            }
        });

        visibilityAnimator = new AnimatorSet();
        visibilityAnimator.playTogether(
                ObjectAnimator.ofFloat(buttonsLayout, View.ALPHA, open ? 1f : 0f),
                ObjectAnimator.ofFloat(muteImageView, View.ALPHA, muted && open ? 1f : 0f)
        );
        visibilityAnimator.setStartDelay(open ? 120L : 0L);
        visibilityAnimator.setDuration(open ? 260L : 180L);
        visibilityAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        visibilityAnimator.start();
        if (open) {
            setTranslationX(0f);
            // the islands: a short cascade from the stop's side, each growing out of its own centre
            for (int i = 0; i < buttonsLayout.getChildCount(); i++) {
                View child = buttonsLayout.getChildAt(i);
                child.setScaleX(0.7f);
                child.setScaleY(0.7f);
                child.animate().scaleX(1f).scaleY(1f)
                        .setStartDelay(120L + 50L * (buttonsLayout.getChildCount() - 1 - i))
                        .setDuration(360L).setInterpolator(CubicBezierInterpolator.EASE_OUT_BACK).start();
            }
            resetArcFade();
            progressView.setArcReveal(0f);
            if (arcRevealAnimator != null) arcRevealAnimator.cancel();
            arcRevealAnimator = ValueAnimator.ofFloat(0f, 1f);
            arcRevealAnimator.addUpdateListener(a -> progressView.setArcReveal((float) a.getAnimatedValue()));
            arcRevealAnimator.setStartDelay(420L); // once the circle has all but landed
            arcRevealAnimator.setDuration(380L);
            arcRevealAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            arcRevealAnimator.start();
        }
        return true;
    }

    private ValueAnimator arcRevealAnimator, arcFadeAnimator;
    private boolean rowShown = true, sentHidden;
    private float arcFadeK = 1f;

    /** The duration arc goes with the stop (fading as it draws in a little towards its middle, with the islands) and
     *  comes back on resume. */
    private void animateArcFade(boolean show) {
        if (arcFadeAnimator != null) arcFadeAnimator.cancel();
        if (arcRevealAnimator != null) arcRevealAnimator.cancel();
        arcFadeAnimator = ValueAnimator.ofFloat(arcFadeK, show ? 1f : 0f);
        arcFadeAnimator.addUpdateListener(a -> {
            arcFadeK = (float) a.getAnimatedValue();
            progressView.setArcFade(arcFadeK);
            progressView.setArcReveal(0.7f + 0.3f * arcFadeK);
        });
        arcFadeAnimator.setDuration(show ? 320L : 240L);
        arcFadeAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        arcFadeAnimator.start();
    }

    private void resetArcFade() {
        if (arcFadeAnimator != null) arcFadeAnimator.cancel();
        arcFadeK = 1f;
        progressView.setArcFade(1f);
    }

    /** The arc under the circle draws out from its middle once the circle has all but landed; it goes with the circle
     *  on close. */
    private void animateArcReveal(boolean open) {
        if (arcRevealAnimator != null) arcRevealAnimator.cancel();
        if (!open) return;
        resetArcFade();
        progressView.setArcReveal(0f);
        arcRevealAnimator = ValueAnimator.ofFloat(0f, 1f);
        arcRevealAnimator.addUpdateListener(a -> progressView.setArcReveal((float) a.getAnimatedValue()));
        arcRevealAnimator.setStartDelay(140L);
        arcRevealAnimator.setDuration(380L);
        arcRevealAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        arcRevealAnimator.start();
    }

    private final int[] pourLoc = new int[2];

    private void updateRow(RoundVideoSession.State state) {
        // back with the recording UI, not before; a preview that ends (trash, send) keeps them gone
        final boolean show = state == RoundVideoSession.State.IDLE
                || state == RoundVideoSession.State.STARTING
                || state == RoundVideoSession.State.RECORDING;
        if (sentHidden) return; // sent: they stay gone through the flight
        if (show == rowShown) return;
        rowShown = show;
        if (!show) zoomDial.setShown(false);
        animateArcFade(show);
        if (!show && lastBitmap != null && !lastBitmap.isRecycled()) {
            // the preview strip shows this frame, blurred, until the file's own thumbnails are ready: never an empty strip
            try {
                delegate.setRecordPlaceholderFrame(Bitmap.createScaledBitmap(lastBitmap, dp(64), dp(64), true));
            } catch (Throwable ignore) {
            }
        }
        if (!show && session != null) {
            // the frames captured while recording: the strip is there in its final form from the stop on
            final ArrayList<Bitmap> keyframes = session.getPreviewKeyframes(Math.max(1L, getCurrentDurationMs()));
            if (!keyframes.isEmpty()) delegate.setRecordPlaceholderKeyframes(keyframes);
        }
        // nothing is deleted on stop: the islands fade where they are
        final float to = show ? lockGateK : 0f;
        for (int i = 0; i < buttonsLayout.getChildCount(); i++) {
            View child = buttonsLayout.getChildAt(i);
            child.animate().cancel();
            child.setTranslationX(0f);
            child.setTranslationY(0f);
            if (child instanceof ImageView) ((ImageView) child).setImageAlpha(255);
            child.animate().alpha(to * islandAlpha(child)).scaleX(show ? 1f : 0.6f).scaleY(show ? 1f : 0.6f).setStartDelay(0)
                    .setDuration(show ? 320L : 200L).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
        }
        if (shapeIsland.getVisibility() == VISIBLE) {
            shapeIsland.setOpen(false);
            shapeIsland.animate().cancel();
            shapeIsland.animate().alpha(show ? buttonsLayout.getAlpha() * lockGateK : 0f).scaleX(show ? 1f : 0.6f).scaleY(show ? 1f : 0.6f).setStartDelay(0)
                    .setDuration(show ? 320L : 200L).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
        }
    }

    /** The row stays hidden while the button is held (nothing in it can be pressed then) and comes in once the
     *  recording is locked. */
    private float lockGateK = 1f;
    private static final Interpolator LOCK_CASCADE_CURVE = new OvershootInterpolator(1.1f);

    private void setLockGate(boolean on, boolean animated) {
        final float to = on ? 1f : 0f;
        if (lockGateK == to) return;
        lockGateK = to;
        if (!rowShown) return;
        final int n = buttonsLayout.getChildCount();
        for (int i = 0; i < n; i++) {
            View child = buttonsLayout.getChildAt(i);
            child.animate().cancel();
            if (!animated) {
                child.setAlpha(to * islandAlpha(child));
                child.setScaleX(on ? 1f : 0.6f);
                child.setScaleY(on ? 1f : 0.6f);
                continue;
            }
            if (on) {
                child.setScaleX(0.8f);
                child.setScaleY(0.8f);
            }
            child.animate().alpha(to * islandAlpha(child)).scaleX(on ? 1f : 0.6f).scaleY(on ? 1f : 0.6f)
                    .setStartDelay(on ? 72L + 22L * (n - 1 - i) : 0)
                    .setDuration(on ? 240L : 160L).setInterpolator(on ? LOCK_CASCADE_CURVE : CubicBezierInterpolator.EASE_OUT_QUINT).start();
        }
        if (shapeIsland.getVisibility() == VISIBLE) {
            shapeIsland.animate().cancel();
            if (animated) {
                shapeIsland.animate().alpha(buttonsLayout.getAlpha() * to).setStartDelay(on ? 50L : 0).setDuration(on ? 240L : 160L)
                        .setInterpolator(on ? CubicBezierInterpolator.EASE_OUT : CubicBezierInterpolator.EASE_OUT_QUINT).start();
            } else {
                shapeIsland.setAlpha(buttonsLayout.getAlpha() * to);
            }
        }
    }

    /** The row of islands sits on the stop's (lock's) centre line, from the composer's left edge. */
    private void placeRow() {
        if (!delegate.getRecordControlsAnchor(anchorLoc)) {
            buttonsLayout.setTranslationX(dp(16) - dp(3));
            buttonsLayout.setTranslationY(getMeasuredHeight() - getPaddingBottom() - dp(ISLAND + 3 + 40));
            shapeIsland.setVisibility(GONE);
            return;
        }
        final int lockCx = anchorLoc[0], lockCy = anchorLoc[1];
        getLocationInWindow(anchorLoc);
        final int y = lockCy - anchorLoc[1] - dp(ISLAND / 2f + 3);
        final int rowLeft = dp(16);
        rowBaseX = rowLeft - dp(3);
        buttonsLayout.setTranslationX(rowBaseX + (shapeIsland.isOpen() ? -(dp(VideoMessageShapeIsland.OPEN_DP) - dp(VideoMessageShapeIsland.CLOSED_DP)) : 0));
        buttonsLayout.setTranslationY(y);
        // equal gaps along the row up to the stop: the islands spread out when there are fewer of them
        final int lockLeft = lockCx - anchorLoc[0] - dp(ISLAND / 2f);
        int n = 0;
        for (int i = 0; i < buttonsLayout.getChildCount(); i++) {
            if (buttonsLayout.getChildAt(i).getVisibility() != GONE) n++;
        }
        final int gap = Math.max(dp(12), (lockLeft - rowLeft - (n + 1) * dp(ISLAND)) / Math.max(1, n + 1));
        // the shapes island's closed circle right before the stop, the view reaching left for the open one
        shapeIsland.setTranslationX(lockLeft - gap - shapeIsland.getLayoutParams().width + dp(3));
        shapeIsland.setTranslationY(buttonsLayout.getTranslationY());
        for (int i = 1; i < buttonsLayout.getChildCount(); i++) {
            final View child = buttonsLayout.getChildAt(i);
            final LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
            if (lp.leftMargin != gap - dp(6)) {
                lp.leftMargin = gap - dp(6);
                child.setLayoutParams(lp);
            }
        }
    }

    private boolean isRecordingState() {
        return stateInfo != null
                && stateInfo.getState() == RoundVideoSession.State.RECORDING;
    }

    private void setRecordingUiFrameClockActive(boolean active) {
        if (active == recordingUiFallbackRegistered) return;
        recordingUiFallbackRegistered = active;
        lastPreviewUiFrameRealtimeNs = 0L;
        if (active) {
            Choreographer60FpsContent.getInstance().addFrameCallback(
                    recordingUiFallback,
                    30
            );
        } else {
            Choreographer60FpsContent.getInstance().removeFrameCallback(recordingUiFallback);
        }
        dispatchRecordingUiFrameClockActive(active);
    }

    private void updateRecordingUiFrame() {
        RoundVideoSession.StateInfo info = stateInfo;
        if (info == null || info.getState() != RoundVideoSession.State.RECORDING) return;
        long duration = Math.min(
                info.getMaximumDurationMs(),
                info.getRecordedDurationMs()
                        + SystemClock.elapsedRealtime()
                        - info.getRecordingStartedAtRealtimeMs()
        );
        lastVisibleDurationMs = duration;
        progressView.setProgress(duration / (float) info.getMaximumDurationMs());
        if (lockGateK < 1f && delegate.isRecordLocked()) setLockGate(true, true);
        dispatchRecordingUiFrame(duration);
    }

    private final RoundVideoSession.Listener sessionListener = new RoundVideoSession.Listener() {
        @Override
        public void onStateChanged(@NonNull RoundVideoSession.StateInfo info) {
            RoundVideoSession.State previous = stateInfo == null ? null : stateInfo.getState();
            stateInfo = info;
            if (previous == RoundVideoSession.State.RECORDING
                    && info.getState() != RoundVideoSession.State.RECORDING) {
                saveLastCameraBitmap();
                // A switch cut short by the stop never reports its first frame.
                cancelCameraFlipAnimation();
            }
            lastVisibleDurationMs = Math.max(lastVisibleDurationMs, info.getRecordedDurationMs());
            if (info.getState() != RoundVideoSession.State.RESUMING && info.getState() != RoundVideoSession.State.STARTING) {
                resumingFromPreview = false;
                hideResumeBridge(info.getState() == RoundVideoSession.State.RECORDING);
            }
            if (info.getState() == RoundVideoSession.State.RECORDING) {
                stopHeavyOperations();
                hideInitialPlaceholder();
                setRecordingUiFrameClockActive(true);
                updateRecordingUiFrame();
                if (!startedNotificationSent) {
                    startedNotificationSent = true;
                    NotificationCenter.getInstance(currentAccount).postNotificationName(
                            NotificationCenter.recordStarted,
                            recordingGuid,
                            false
                    );
                }
            } else {
                setRecordingUiFrameClockActive(false);
                if (!resumingFromPreview) dispatchRecordingUiFrameClockActive(false);
                progressView.setProgress(
                        info.getRecordedDurationMs() / (float) info.getMaximumDurationMs()
                );
            }
            if (info.getState() == RoundVideoSession.State.COMPLETED
                    || info.getState() == RoundVideoSession.State.ERROR
                    || info.getState() == RoundVideoSession.State.RELEASED) {
                cancelCameraFlipAnimation();
                startHeavyOperations();
            }
            if ((previous == RoundVideoSession.State.RECORDING || previous == RoundVideoSession.State.STARTING)
                    && info.getState() == RoundVideoSession.State.PAUSING) {
                postRecordStopped(2);
            }
            updateButtons();
            updateRow(info.getState());
            if (info.getState() == RoundVideoSession.State.RECORDING) {
                updateDualAvailability();
                // the GL processor exists by now: the remembered shape, the PiP
                if (currentShape != 0 && !shapeLoopPosted) {
                    session.setShapeRadii(RoundVideoShapes.profile(currentShape).clone());
                    setShownShape(currentShape == 0 ? null : RoundVideoShapes.profile(currentShape).clone());
                }
                pipWasOut = false;
                pushPip();
            }
            if (pendingSend != null && !finishRequested) {
                AndroidUtilities.runOnUIThread(InstantCameraView2.this::finishPendingSend);
            }
            if (info.isPreviewPlaying() && getWindowVisibility() != VISIBLE) {
                AndroidUtilities.runOnUIThread(InstantCameraView2.this::pauseForHiddenWindow);
            }
        }

        @Override
        public void onCameraCapabilitiesChanged(
                @NonNull RoundVideoSession.CameraCapabilities cameraCapabilities
        ) {
            capabilities = cameraCapabilities;
            zoomDial.setMaxRatio(Math.min(10f, cameraCapabilities.getMaximumZoomRatio()));
            if (cameraCapabilities.getActiveFacing() != null) {
                SharedSettings.roundVideoLastCamera.set(cameraCapabilities.getActiveFacing());
            }
            if (isDualRuledOut()) updateDualAvailability();
            updateButtons();
        }

        @Override
        public void onCameraSwitchStarted(@NonNull RoundVideoSession.CameraFacing facing) {
            startCameraFlipAnimation(facing);
        }

        @Override
        public void onCameraSwitchCompleted(@NonNull RoundVideoSession.CameraFacing facing) {
            cameraFlipSessionReady = true;
            FileLog.d("RoundVideo camera flip session ready: facing=" + facing
                    + ", elapsedMs=" + getCameraFlipElapsedMs());
            maybeFinishCameraFlip();
        }

        @Override
        public void onLivePreviewFirstFrame() {
            hideInitialPlaceholder(); // over the GL's own blur-to-sharp reveal of these frames
            hideResumeBridge(true);
        }

        @Override
        public void onCameraSwitchFirstFrame() {
            cameraFlipFirstFrameReady = true;
            FileLog.d("RoundVideo camera flip first frame: elapsedMs="
                    + getCameraFlipElapsedMs());
            maybeFinishCameraFlip();
        }

        @Override
        public void onPreviewReady(long durationMs, long trimStartMs, long trimEndMs) {
            previewFrameShown = previewFrameReported = previewTextureUpdated = false;
            progressView.setProgress(durationMs / 60_000f);
            muted = false;
            muteImageView.setAlpha(0f);
            // A send deferred while pausing finishes right away; the host already left the
            // recording UI and must not switch to the preview.
            if (pendingSend != null) return;
            File previewFile = session == null ? null : session.getPreviewFile();
            if (previewFile == null) return;
            videoEditedInfo = createVideoEditedInfo(previewFile, durationMs, null);
            videoEditedInfo.startTime = trimStartMs > 0 ? trimStartMs : -1;
            videoEditedInfo.endTime = trimEndMs < durationMs ? trimEndMs : -1;
            NotificationCenter.getInstance(currentAccount).postNotificationName(
                    NotificationCenter.audioDidSent,
                    recordingGuid,
                    videoEditedInfo,
                    previewFile.getAbsolutePath(),
                    session.getPreviewKeyframes(durationMs)
            );
            float duration = Math.max(1L, durationMs);
            dispatchTrimRange(trimStartMs / duration, trimEndMs / duration);
        }

        @Override
        public void onPreviewFirstFrame() {
            onPreviewFrame(true);
            hideInitialPlaceholder();
        }

        @Override
        public void onCompleted(@NonNull RoundVideoSession.Result result) {
            completeSend(result);
        }

        @Override
        public void onError(@NonNull Exception error) {
            startHeavyOperations();
            FileLog.e(error);
            if (upload != null) upload.release(true);
            upload = null;
            if (sendDetached) {
                // The session releases itself on failure; nothing is left for the host.
                sendDetached = false;
                session = null;
                return;
            }
            MediaController.getInstance().requestRecordAudioFocus(false);
            if (startedNotificationSent) {
                postRecordStopped(6);
            } else {
                NotificationCenter.getInstance(currentAccount).postNotificationName(
                    NotificationCenter.recordStartError,
                    recordingGuid
                );
            }
            startAnimation(false, false);
        }
    };

    private void stopHeavyOperations() {
        if (heavyOperationsStopped) return;
        heavyOperationsStopped = true;
        NotificationCenter.getGlobalInstance().postNotificationName(
                NotificationCenter.stopAllHeavyOperations,
                512
        );
    }

    private void startHeavyOperations() {
        if (!heavyOperationsStopped) return;
        heavyOperationsStopped = false;
        NotificationCenter.getGlobalInstance().postNotificationName(
                NotificationCenter.startAllHeavyOperations,
                512
        );
    }

    private void pauseForPreview() {
        if (session == null || stateInfo == null
                || stateInfo.getState() != RoundVideoSession.State.RECORDING) {
            return;
        }
        postRecordStopped(2);
        session.pauseRecording();
    }

    private void postRecordStopped(int reason) {
        if (stopNotificationSent && reason == 2) return;
        stopNotificationSent = true;
        NotificationCenter.getInstance(currentAccount).postNotificationName(
                NotificationCenter.recordStopped,
                recordingGuid,
                reason
        );
    }

    private long getCurrentDurationMs() {
        if (session == null || stateInfo == null) return 0L;
        if (stateInfo.getState() == RoundVideoSession.State.RECORDING) {
            return session.getRecordedDurationMs();
        }
        return stateInfo.getRecordedDurationMs();
    }

    private void applyExternalTrim() {
        if (session == null || stateInfo == null || videoEditedInfo == null) return;
        long duration = stateInfo.getRecordedDurationMs();
        long start = Math.max(0L, videoEditedInfo.startTime);
        long end = videoEditedInfo.endTime < 0
                ? duration
                : Math.min(duration, videoEditedInfo.endTime);
        session.setTrimRange(start, end);
    }

    private void completeSend(@NonNull RoundVideoSession.Result result) {
        SendOptions options = pendingSend;
        if (options == null) return;
        pendingSend = null;
        sent = true;
        TelegramRoundVideoUpload.UploadInfo uploadInfo = upload == null
                ? null
                : upload.getUploadInfo(result.getOutputId(), result.getFile());
        VideoEditedInfo info = createVideoEditedInfo(
                result.getFile(),
                result.getDurationMs(),
                uploadInfo
        );
        info.muted = !result.hasAudio();
        info.resultWidth = info.originalWidth = result.getFrameWidth();
        info.resultHeight = info.originalHeight = result.getFrameHeight();
        info.displayMetadata = result.getDisplayMetadata();
        MediaController.PhotoEntry entry = new MediaController.PhotoEntry(
                0,
                0,
                0,
                result.getFile().getAbsolutePath(),
                0,
                true,
                0,
                0,
                0
        );
        entry.ttl = options.ttl;
        entry.effectId = options.effectId;
        delegate.sendMedia(
                entry,
                info,
                options.notify,
                options.scheduleDate,
                options.scheduleRepeatPeriod,
                false,
                options.stars
        );
        if (upload != null) upload.release(false);
        upload = null;
        MediaController.getInstance().requestRecordAudioFocus(false);
        if (sendDetached) {
            // Released by the session itself right after this completion callback.
            sendDetached = false;
            session = null;
        }
    }

    private VideoEditedInfo createVideoEditedInfo(
            @NonNull File file,
            long durationMs,
            TelegramRoundVideoUpload.UploadInfo uploadInfo
    ) {
        VideoEditedInfo info = new VideoEditedInfo();
        info.startTime = -1;
        info.endTime = -1;
        info.estimatedDuration = durationMs;
        info.estimatedSize = Math.max(1L, uploadInfo == null ? file.length() : uploadInfo.size);
        info.roundVideo = true;
        info.framerate = session == null || session.getActiveFrameRate() == null
                ? RoundVideoSession.FrameRate.FPS_30.getValue()
                : session.getActiveFrameRate().getValue();
        int outputSize = activeOutputResolution == null
                ? RoundVideoSession.OutputResolution.P480.getSize()
                : activeOutputResolution.getSize();
        info.resultWidth = info.originalWidth = outputSize;
        info.resultHeight = info.originalHeight = outputSize;
        info.originalPath = file.getAbsolutePath();
        if (uploadInfo != null) {
            info.file = uploadInfo.inputFile;
            info.encryptedFile = uploadInfo.encryptedFile;
            info.key = uploadInfo.key;
            info.iv = uploadInfo.iv;
        }
        return info;
    }

    private void switchCamera() {
        if (session == null || stateInfo == null || capabilities == null
                || !stateInfo.canControlCamera() || cameraFlipInProgress) {
            return;
        }
        RoundVideoSession.CameraFacing facing =
                capabilities.getRequestedFacing() == RoundVideoSession.CameraFacing.FRONT
                        ? RoundVideoSession.CameraFacing.BACK
                        : RoundVideoSession.CameraFacing.FRONT;
        if (dualOn && pipK > 0.95f) { // both cameras on screen: the flip is the PiP's swap
            startSwap();
            flipGlyph.spin();
            return;
        }
        session.armFlip();
        if (session.setCameraFacing(facing)) {
            flipGlyph.spin();
        }
    }

    private void toggleFlash() {
        if (session == null || stateInfo == null || capabilities == null) return;
        if (session.setFlashEnabled(!stateInfo.isFlashEnabled())) {
            updateFlashIcon();
        }
    }

    // Flash: on, the island's glass turns yellow in step with its press bounce and the bolt turns dark; a long press
    // stretches the island up into a 160 dp capsule whose glass fills with light up to the level: the finger moves the
    // level from where it took it (no jump), with a tick every tenth; the screen light follows at once. Let go: the
    // light drains back and the island settles. The level is remembered.
    private float flashTintK;
    private ValueAnimator flashTintAnimator;
    private GradientDrawable flashTint;
    private View flashLevelView;
    private boolean flashLevelActive;
    private float flashLevel = MessagesController.getGlobalMainSettings().getFloat("vm_flash_level", 1f);
    private float flashLevelStretchK, flashLevelDownY, flashLevelDownLevel;
    private int flashLevelLastTick = -1;

    private final Paint flashTintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private void animateFlashTint(boolean on) {
        if (flashTint == null) {
            flashTint = new GradientDrawable();
            flashTint.setShape(GradientDrawable.OVAL);
            flashTint.setColor(0xE6FFD60A);
            // the yellow glass, then the bolt over it in dark (the foreground covers the image)
            if (Build.VERSION.SDK_INT >= 23) flashButton.setForeground(new Drawable() {
                private final PorterDuffColorFilter boltFilter = new PorterDuffColorFilter(0xFF2A2A2A, PorterDuff.Mode.SRC_IN);
                private final Rect oldBounds = new Rect();

                @Override
                public void draw(@NonNull Canvas canvas) {
                    if (flashTintK <= 0.001f) return;
                    flashTintPaint.setColor(0xE6FFD60A);
                    final float dayLight = resourcesProvider != null && resourcesProvider.isDark() ? 0f : frontLight.getAlpha(); // Day on the front light: the islands' one light glass
                    flashTintPaint.setAlpha((int) (0xE6 * flashTintK * (1f - dayLight)));
                    canvas.drawCircle(flashButton.getWidth() / 2f, flashButton.getHeight() / 2f,
                            Math.min(flashButton.getWidth(), flashButton.getHeight()) / 2f - AndroidUtilities.dpf2(3) + AndroidUtilities.dpf2(.5f), flashTintPaint);
                    final Drawable icon = flashButton.getDrawable();
                    if (icon == null) return;
                    final int iw = icon.getIntrinsicWidth(), ih = icon.getIntrinsicHeight();
                    oldBounds.set(icon.getBounds());
                    icon.setBounds((flashButton.getWidth() - iw) / 2, (flashButton.getHeight() - ih) / 2, (flashButton.getWidth() + iw) / 2, (flashButton.getHeight() + ih) / 2);
                    icon.setColorFilter(boltFilter);
                    icon.setAlpha((int) (255 * flashTintK));
                    icon.draw(canvas);
                    icon.setAlpha(255);
                    icon.setColorFilter(flashButton.getColorFilter());
                    icon.setBounds(oldBounds);
                }

                @Override public void setAlpha(int alpha) {}
                @Override public void setColorFilter(ColorFilter cf) {}
                @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
            });
        }
        if (flashTintAnimator != null) flashTintAnimator.cancel();
        flashTintAnimator = ValueAnimator.ofFloat(flashTintK, on ? 1f : 0f);
        flashTintAnimator.addUpdateListener(a -> {
            flashTintK = (float) a.getAnimatedValue();
            final int inset = dp(3);
            flashTint.setBounds(inset, inset, flashButton.getWidth() - inset, flashButton.getHeight() - inset);
            flashTint.setAlpha((int) (255 * flashTintK));
            flashButton.invalidate();
        });
        flashTintAnimator.setDuration(220);
        flashTintAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        flashTintAnimator.start();
    }

    private boolean startFlashLevel() {
        if (session == null || stateInfo == null || !stateInfo.canControlCamera() || capabilities == null
                || capabilities.getFlashType() == RoundVideoSession.FlashType.NONE) return false;
        if (!stateInfo.isFlashEnabled()) toggleFlash(); // off: the long press turns it on
        shapeIsland.setOpen(false);
        flashLevelActive = true;
        flashLevelLastTick = Math.round(flashLevel * 10);
        try {
            flashButton.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        } catch (Exception ignore) {}
        if (flashLevelView == null) {
            flashLevelView = new View(getContext()) {
                private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
                private final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG);
                private final RectF r = new RectF();
                private final Path clip = new Path(), level = new Path();

                @Override
                protected void onDraw(@NonNull Canvas canvas) {
                    if (flashLevelStretchK <= 0.001f) return;
                    flashButton.getLocationInWindow(pourLoc);
                    final int bx = pourLoc[0], by = pourLoc[1];
                    getLocationInWindow(pourLoc);
                    final float cx = bx - pourLoc[0] + flashButton.getWidth() / 2f;
                    final float bottom = by - pourLoc[1] + flashButton.getHeight() - dp(3);
                    final float w = dp(ISLAND);
                    final float h = w + (dp(160) - w) * flashLevelStretchK;
                    r.set(cx - w / 2f, bottom - h, cx + w / 2f, bottom);
                    glass.setColor(0xF2F2F2F0);
                    glass.setShadowLayer(dp(8), 0, dp(2), 0x29000000);
                    canvas.drawRoundRect(r, w / 2f, w / 2f, glass);
                    clip.rewind();
                    clip.addRoundRect(r, w / 2f, w / 2f, Path.Direction.CW);
                    level.rewind();
                    level.addRect(r.left - 1, r.bottom - r.height() * flashLevel, r.right + 1, r.bottom + 1, Path.Direction.CW);
                    clip.op(level, Path.Op.INTERSECT);
                    // white up top, a touch warmer low down
                    fill.setShader(new LinearGradient(0, r.top, 0, r.bottom, 0xF5FFFFF7, 0xF5FFF2C7, Shader.TileMode.CLAMP));
                    canvas.drawPath(clip, fill);
                    final Drawable icon = flashButton.getDrawable();
                    if (icon != null) {
                        final int iw = icon.getIntrinsicWidth(), ih = icon.getIntrinsicHeight();
                        canvas.save();
                        canvas.translate(cx - iw / 2f, bottom - w / 2f - ih / 2f);
                        icon.draw(canvas);
                        canvas.restore();
                    }
                }
            };
            addView(flashLevelView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
        }
        animateFlashStretch(1f);
        return true;
    }

    private ValueAnimator flashStretchAnimator;

    private void animateFlashStretch(float to) {
        if (flashStretchAnimator != null) flashStretchAnimator.cancel();
        flashStretchAnimator = ValueAnimator.ofFloat(flashLevelStretchK, to);
        flashStretchAnimator.addUpdateListener(a -> {
            flashLevelStretchK = (float) a.getAnimatedValue();
            flashButton.setAlpha(flashLevelStretchK > 0.01f ? 0f : 1f);
            if (flashLevelView != null) flashLevelView.invalidate();
        });
        flashStretchAnimator.setDuration(to > 0 ? 380 : 300);
        flashStretchAnimator.setInterpolator(to > 0 ? CubicBezierInterpolator.EASE_OUT_BACK : CubicBezierInterpolator.EASE_OUT_QUINT);
        flashStretchAnimator.start();
    }

    private boolean handleFlashLevelTouch(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            flashLevelDownY = e.getRawY();
            flashLevelDownLevel = flashLevel;
            return false; // the click / long click run as usual
        }
        if (!flashLevelActive) return false;
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            // the finger moves the level from where it took it (no jump to the finger)
            final float lv = Utilities.clamp(flashLevelDownLevel + (flashLevelDownY - e.getRawY()) / dp(160 - ISLAND / 2f), 1f, 0.1f);
            flashLevel = lv;
            final int tickNow = Math.round(lv * 10);
            if (tickNow != flashLevelLastTick) {
                flashLevelLastTick = tickNow;
                try {
                    flashButton.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                } catch (Exception ignore) {}
            }
            applyScreenBrightness(lv);
            if (flashLevelView != null) flashLevelView.invalidate();
            return true;
        }
        if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            flashLevelActive = false;
            MessagesController.getGlobalMainSettings().edit().putFloat("vm_flash_level", flashLevel).apply();
            animateFlashStretch(0f);
            return true;
        }
        return false;
    }

    private final View frontLight;
    private BlurredBackgroundDrawable shapeGlass;
    private ValueAnimator frontLightAnimator;

    /** The warm light behind the circle and the window's brightness, together over 0.25 s. */
    private void frontLightTo(float alpha, float fromBrightness, float toBrightness) {
        if (frontLightAnimator != null) frontLightAnimator.cancel();
        final float a0 = frontLight.getAlpha();
        frontLightAnimator = ValueAnimator.ofFloat(0f, 1f);
        frontLightAnimator.addUpdateListener(an -> {
            final float t = (float) an.getAnimatedValue();
            frontLight.setAlpha(a0 + (alpha - a0) * t);
            progressView.setFlashK(frontLight.getAlpha());
            ChatActivityEnterView.vmIslandFlashK = frontLight.getAlpha();
            ChatActivityEnterView.vmOnFlashChanged();
            for (int i = 0; i < buttonsLayout.getChildCount(); i++) {
                final View b = buttonsLayout.getChildAt(i);
                if (b.getBackground() instanceof BlurredBackgroundDrawable) ((BlurredBackgroundDrawable) b.getBackground()).updateColors();
                b.invalidate();
            }
            if (shapeGlass != null) shapeGlass.updateColors();
            shapeIsland.invalidate();
            Activity activity = delegate.getParentActivity();
            if (activity == null) return;
            WindowManager.LayoutParams at = activity.getWindow().getAttributes();
            at.screenBrightness = toBrightness < 0 && t >= 1f ? -1f : Math.max(0.01f, fromBrightness + ((toBrightness < 0 ? fromBrightness : toBrightness) - fromBrightness) * t);
            activity.getWindow().setAttributes(at);
        });
        frontLightAnimator.setDuration(250);
        frontLightAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        frontLightAnimator.start();
    }

    private void applyScreenBrightness(float level) {
        Activity activity = delegate.getParentActivity();
        if (activity == null || Float.isNaN(previousWindowBrightness)) return;
        WindowManager.LayoutParams attributes = activity.getWindow().getAttributes();
        attributes.screenBrightness = Math.max(0.1f, level);
        activity.getWindow().setAttributes(attributes);
    }

    private void updateFlashIcon() {
        boolean enabled = stateInfo != null && stateInfo.isFlashEnabled();
        if ((flashTintK > 0.5f) != enabled) animateFlashTint(enabled);
        flashGlyph.setOff(!enabled, true);
        if (flashButton.getDrawable() != flashGlyph) flashButton.setImageDrawable(flashGlyph);
    }

    private void updateButtons() {
        boolean cameraControls = stateInfo != null
                && stateInfo.canControlCamera()
                && !cameraFlipInProgress;
        switchCameraButton.setEnabled(cameraControls);
        flashButton.setEnabled(cameraControls
                && capabilities != null
                && capabilities.getFlashType() != RoundVideoSession.FlashType.NONE);
        updateFlashIcon();
    }

    private void togglePreviewMuted() {
        if (session == null || stateInfo == null
                || stateInfo.getState() != RoundVideoSession.State.PREVIEWING) {
            return;
        }
        muted = !muted;
        session.setPreviewMuted(muted);
        if (videoEditedInfo != null) videoEditedInfo.muted = muted;
        muteImageView.animate().cancel();
        muteImageView.animate().alpha(muted ? 1f : 0f).setDuration(180L).start();
    }

    private boolean handleZoomTouch(View view, MotionEvent event) {
        if (session == null || stateInfo == null) {
            return false;
        }
        if (handlePipTouch(view, event)) {
            return true; // the PiP takes its own touches
        }
        if (event.getPointerCount() == 1 && !pinchZoomActive && !dualOn
                && stateInfo.canControlCamera() && zoomDial.handleTouch(event)) {
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (zoomResetAnimator != null) zoomResetAnimator.cancel();
            pinchZoomActive = false;
            zoomPointerId1 = event.getPointerId(0);
            zoomPointerId2 = -1;
            if (stateInfo.getState() == RoundVideoSession.State.PREVIEWING) {
                togglePreviewMuted();
            }
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN
                && event.getPointerCount() == 2
                && stateInfo.canControlCamera()) {
            zoomPointerId1 = event.getPointerId(0);
            zoomPointerId2 = event.getPointerId(1);
            pinchStartDistance = pointerDistance(event, 0, 1);
            pinchZoomActive = pinchStartDistance > 0f;
            zoomProgress = 0f;
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE && pinchZoomActive) {
            int index1 = event.findPointerIndex(zoomPointerId1);
            int index2 = event.findPointerIndex(zoomPointerId2);
            if (index1 < 0 || index2 < 0) {
                finishZoomGesture();
                return true;
            }
            float scale = pointerDistance(event, index1, index2) / pinchStartDistance;
            float maximumZoomRatio = capabilities == null
                    ? 1f
                    : capabilities.getMaximumZoomRatio();
            float requestedZoomRatio = 1f
                    + Math.max(0f, scale - 1f) / ZOOM_GESTURE_EFFORT;
            zoomProgress = maximumZoomRatio <= 1f
                    ? 0f
                    : clamp(
                            (requestedZoomRatio - 1f) / (maximumZoomRatio - 1f),
                            0f,
                            1f
                    );
            session.setZoom(zoomProgress);
            if (!dualOn) zoomDial.holdDial(1f + zoomProgress * (Math.max(1.01f, maximumZoomRatio) - 1f));
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_POINTER_UP && pinchZoomActive) {
            int pointerId = event.getPointerId(event.getActionIndex());
            if (pointerId == zoomPointerId1 || pointerId == zoomPointerId2) {
                finishZoomGesture();
            }
            return true;
        }
        if ((event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) && pinchZoomActive) {
            finishZoomGesture();
            return true;
        }
        return true;
    }

    private static float pointerDistance(MotionEvent event, int index1, int index2) {
        return (float) Math.hypot(
                event.getX(index2) - event.getX(index1),
                event.getY(index2) - event.getY(index1)
        );
    }

    private void finishZoomGesture() {
        if (!pinchZoomActive) return;
        zoomDial.endHoldDial();
        pinchZoomActive = false;
        zoomPointerId1 = -1;
        zoomPointerId2 = -1;
        animateZoomReset();
    }

    private void animateZoomReset() {
        if (session == null) return;
        if (zoomResetAnimator != null) zoomResetAnimator.cancel();
        zoomResetAnimator = ValueAnimator.ofFloat(zoomProgress, 0f);
        zoomResetAnimator.setDuration(350L);
        zoomResetAnimator.addUpdateListener(animation -> {
            zoomProgress = (float) animation.getAnimatedValue();
            if (session != null) session.setZoom(zoomProgress);
        });
        zoomResetAnimator.start();
    }

    private void setScreenFlashEnabled(boolean enabled) {
        Activity activity = delegate.getParentActivity();
        if (activity == null) activity = AndroidUtilities.findActivity(getContext());
        if (activity == null) return;
        WindowManager.LayoutParams attributes = activity.getWindow().getAttributes();
        if (enabled) {
            if (Float.isNaN(previousWindowBrightness)) {
                previousWindowBrightness = attributes.screenBrightness;
            }
            // the light blooms in behind the circle; brightness up over 0.25 s
            frontLightTo(1f, attributes.screenBrightness < 0 ? 0.5f : attributes.screenBrightness, Math.max(0.1f, flashLevel));
        } else if (!Float.isNaN(previousWindowBrightness)) {
            final float back = previousWindowBrightness;
            previousWindowBrightness = Float.NaN;
            frontLightTo(0f, attributes.screenBrightness, back);
        }
    }

    private void updateTranslationY() {
        cameraContainer.setTranslationY(animationTranslationY + panTranslationY);
    }

    private void showInitialPlaceholder() {
        if (drawInitialPlaceholder) return;
        if (lastBitmap == null) {
            try {
                File file = new File(ApplicationLoader.getFilesDirFixed(), "icthumb.jpg");
                lastBitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
            } catch (Throwable ignore) {
            }
        }
        if (lastBitmap != null) {
            textureOverlayView.setImageBitmap(lastBitmap);
        } else {
            textureOverlayView.setImageResource(R.drawable.icplaceholder);
        }
        drawInitialPlaceholder = true;
        textureOverlayView.animate().cancel();
        textureOverlayView.setAlpha(1f);
        textureOverlayView.invalidate();
    }

    private void hideInitialPlaceholder() {
        if (!drawInitialPlaceholder) return;
        drawInitialPlaceholder = false;
        textureOverlayView.invalidate();
        textureOverlayView.animate().cancel();
        textureOverlayView.animate()
                .alpha(0f)
                .setDuration(110L) // into the live frames' blur, which then sharpens
                .setInterpolator(CubicBezierInterpolator.EASE_BOTH)
                .start();
    }

    private void startCameraFlipAnimation(
            @NonNull RoundVideoSession.CameraFacing facing
    ) {
        cameraFlipGeneration++;
        if (cameraFlipAnimator != null) {
            cameraFlipAnimator.removeAllListeners();
            cameraFlipAnimator.cancel();
            cameraFlipAnimator = null;
        }
        cameraFlipInProgress = true;
        cameraFlipSessionReady = false;
        cameraFlipFirstFrameReady = false;
        cameraFlipAnimationCompleted = false;
        cameraFlipStartedRealtimeMs = SystemClock.elapsedRealtime();
        // the GL flip shows the switch itself; this only holds the controls for the flip's minimum duration
        int generation = cameraFlipGeneration;
        cameraFlipAnimator = ValueAnimator.ofFloat(0f, 1f);
        cameraFlipAnimator.setDuration(CAMERA_FLIP_MINIMUM_DURATION_MS);
        cameraFlipAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (generation != cameraFlipGeneration) return;
                cameraFlipAnimationCompleted = true;
                cameraFlipAnimator = null;
                FileLog.d("RoundVideo camera flip visual animation completed: elapsedMs="
                        + getCameraFlipElapsedMs());
                maybeFinishCameraFlip();
            }
        });
        cameraFlipAnimator.start();
        FileLog.d("RoundVideo camera flip started: facing=" + facing
                + ", minimumDurationMs=" + CAMERA_FLIP_MINIMUM_DURATION_MS);
        updateButtons();
    }

    private void maybeFinishCameraFlip() {
        if (!cameraFlipInProgress
                || !cameraFlipAnimationCompleted
                || !cameraFlipSessionReady
                || !cameraFlipFirstFrameReady) {
            return;
        }
        cameraFlipInProgress = false;
        FileLog.d("RoundVideo camera flip completed: elapsedMs="
                + getCameraFlipElapsedMs());
        updateButtons();
    }

    private void cancelCameraFlipAnimation() {
        if (!cameraFlipInProgress && cameraFlipAnimator == null) return;
        cameraFlipGeneration++;
        if (cameraFlipAnimator != null) {
            cameraFlipAnimator.removeAllListeners();
            cameraFlipAnimator.cancel();
            cameraFlipAnimator = null;
        }
        cameraFlipInProgress = false;
        cameraFlipSessionReady = false;
        cameraFlipFirstFrameReady = false;
        cameraFlipAnimationCompleted = false;
    }

    private long getCameraFlipElapsedMs() {
        return cameraFlipStartedRealtimeMs == 0L
                ? 0L
                : Math.max(0L, SystemClock.elapsedRealtime() - cameraFlipStartedRealtimeMs);
    }

    private void saveLastCameraBitmap() {
        if (!textureView.isAvailable()) return;
        Bitmap bitmap;
        if (textureViewSize > 0) {
            // one readback for this and the close that follows (the dust / genie picture): a second synchronous copy
            // of the view costs a frame
            final int side = Math.min(textureViewSize, dp(240));
            final Bitmap raw = textureView.getBitmap(side, side);
            if (raw == null) return;
            if (recentReadback != null && !recentReadback.isRecycled()) recentReadback.recycle();
            recentReadback = raw;
            recentReadbackMs = SystemClock.uptimeMillis();
            bitmap = Bitmap.createScaledBitmap(raw, SWITCH_PREVIEW_BITMAP_SIZE, SWITCH_PREVIEW_BITMAP_SIZE, true);
        } else {
            bitmap = textureView.getBitmap(
                    SWITCH_PREVIEW_BITMAP_SIZE,
                    SWITCH_PREVIEW_BITMAP_SIZE
            );
        }
        if (bitmap == null) return;
        try {
            if (bitmap.getWidth() == 0
                    || bitmap.getHeight() == 0
                    || bitmap.getPixel(bitmap.getWidth() / 2, bitmap.getHeight() / 2) == 0) {
                return;
            }
            bitmap = applyPreviewBitmapTransform(bitmap);
            final Bitmap filled = fillAroundShape(bitmap);
            if (filled != bitmap) {
                bitmap.recycle();
                bitmap = filled;
            }
            Utilities.stackBlurBitmap(bitmap, 15);
            Bitmap previous = lastBitmap;
            lastBitmap = bitmap;
            if (previous != null && previous != bitmap && !previous.isRecycled()) {
                previous.recycle();
            }
            final Bitmap copy = bitmap.copy(Bitmap.Config.ARGB_8888, false);
            if (copy != null) Utilities.globalQueue.postRunnable(() -> {
                try (FileOutputStream stream = new FileOutputStream(
                        new File(ApplicationLoader.getFilesDirFixed(), "icthumb.jpg")
                )) {
                    copy.compress(Bitmap.CompressFormat.JPEG, 87, stream);
                } catch (Throwable ignore) {
                } finally {
                    copy.recycle();
                }
            });
        } finally {
            if (bitmap != lastBitmap) bitmap.recycle();
        }
    }

    /** Opaque to the edges: the room around the shape gets a scaled-up copy, so the blur keeps no transparent rim. */
    private Bitmap fillAroundShape(@NonNull Bitmap source) {
        final int w = source.getWidth(), h = source.getHeight();
        final Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(out);
        final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        c.drawColor(Color.BLACK);
        c.save();
        c.scale(1.4f, 1.4f, w / 2f, h / 2f);
        c.drawBitmap(source, 0, 0, p);
        c.restore();
        c.drawBitmap(source, 0, 0, p);
        return out;
    }

    private Bitmap applyPreviewBitmapTransform(@NonNull Bitmap source) {
        if (textureView.getWidth() <= 0 || textureView.getHeight() <= 0) return source;
        textureView.getTransform(previewBitmapMatrix);
        if (previewBitmapMatrix.isIdentity()) return source;

        previewBitmapMatrix.getValues(previewBitmapMatrixValues);
        float scaleX = source.getWidth() / (float) textureView.getWidth();
        float scaleY = source.getHeight() / (float) textureView.getHeight();
        previewBitmapMatrixValues[Matrix.MSKEW_X] *= scaleX / scaleY;
        previewBitmapMatrixValues[Matrix.MTRANS_X] *= scaleX;
        previewBitmapMatrixValues[Matrix.MSKEW_Y] *= scaleY / scaleX;
        previewBitmapMatrixValues[Matrix.MTRANS_Y] *= scaleY;
        previewBitmapMatrixValues[Matrix.MPERSP_0] /= scaleX;
        previewBitmapMatrixValues[Matrix.MPERSP_1] /= scaleY;
        previewBitmapMatrix.setValues(previewBitmapMatrixValues);

        Bitmap transformed = Bitmap.createBitmap(
                source.getWidth(),
                source.getHeight(),
                Bitmap.Config.ARGB_8888
        );
        Canvas canvas = new Canvas(transformed);
        canvas.drawBitmap(source, previewBitmapMatrix, previewBitmapPaint);
        source.recycle();
        return transformed;
    }

    private TextureView createTextureView(Context context) {
        TextureView view = new TextureView(context) {
            @Override
            public void invalidate() {
                onPreviewTextureInvalidated();
                super.invalidate();
            }
        };
        view.setOpaque(false); // the shape is cut out of the frames: the chat shows around it
        view.setClickable(true);
        view.setCameraDistance(dp(8000));
        // not clipped to an outline: drawChild clips it (the PiP may reach past the circle)
        return view;
    }

    private int clipMode = -1;

    /** The container's drawn clip changes with the turn / the swap: the texture's own frames don't redraw the container,
     *  so it is redrawn when the mode changes. */
    private void syncClipMode() {
        if (previewContainer == null) return;
        final int mode = (session != null && session.isShapeTurning() ? 1 : 0) | (glCutsAll() ? 2 : 0);
        if (mode != clipMode) {
            clipMode = mode;
            previewContainer.invalidate();
        }
    }

    private void onPreviewTextureInvalidated() {
        flipGlyph.onFrame();
        syncClipMode();
        onPreviewFrame(false);
        if (handlingPreviewTextureInvalidate || !isRecordingState()) return;
        handlingPreviewTextureInvalidate = true;
        try {
            lastPreviewUiFrameRealtimeNs = SystemClock.elapsedRealtimeNanos();
            updateRecordingUiFrame();
        } finally {
            handlingPreviewTextureInvalidate = false;
        }
    }

    private static final int ISLAND = 44;
    private static final int ROW_GAP = 20;
    private static final int CONTAINER_INSET = 32;
    private static final int CONTROLS_ROOM = 250;

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private final class CameraContainer extends InstantCameraViewBase.InstantViewCameraContainer {
        private ImageReceiver imageReceiver;
        private float imageProgress;
        private boolean messageTransition;

        CameraContainer(Context context) {
            super(context);
            setWillNotDraw(false);
        }

        @Override
        public void setImageReceiver(ImageReceiver imageReceiver) {
            if (this.imageReceiver == null) imageProgress = 0f;
            this.imageReceiver = imageReceiver;
            invalidate();
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            if (imageReceiver == null) return;
            if (imageProgress < 1f) {
                imageProgress = Math.min(1f, imageProgress + 16f / 250f);
                invalidate();
            }
            canvas.save();
            canvas.translate(
                    progressView.getLeft() + previewContainer.getLeft() + textureView.getLeft(),
                    progressView.getTop() + previewContainer.getTop() + textureView.getTop()
            );
            if (imageReceiver.getImageWidth() != textureView.getWidth()) {
                float scale = textureView.getWidth() / imageReceiver.getImageWidth();
                canvas.scale(scale, scale);
            }
            canvas.translate(-imageReceiver.getImageX(), -imageReceiver.getImageY());
            float oldAlpha = imageReceiver.getAlpha();
            imageReceiver.setAlpha(imageProgress);
            imageReceiver.draw(canvas);
            imageReceiver.setAlpha(oldAlpha);
            canvas.restore();
        }
    }

    private static final class SendOptions {
        final boolean notify;
        final int scheduleDate;
        final int scheduleRepeatPeriod;
        final int ttl;
        final long effectId;
        final long stars;

        SendOptions(
                boolean notify,
                int scheduleDate,
                int scheduleRepeatPeriod,
                int ttl,
                long effectId,
                long stars
        ) {
            this.notify = notify;
            this.scheduleDate = scheduleDate;
            this.scheduleRepeatPeriod = scheduleRepeatPeriod;
            this.ttl = ttl;
            this.effectId = effectId;
            this.stars = stars;
        }
    }
}
