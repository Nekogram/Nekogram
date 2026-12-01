package org.telegram.ui.Stories.recorder;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.voip.VideoCapturerDevice;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RLottieDrawable;
import org.telegram.ui.Stories.LivePlayer;
import org.telegram.ui.Stories.PeerStoriesView.VideoPlayerSharedScope;
import org.telegram.ui.Stories.RtcLivePlayer;
import org.telegram.ui.Stories.RtmpLivePlayer;
import org.webrtc.RendererCommon;
import org.webrtc.SurfaceViewRenderer;
import org.telegram.messenger.voip.render.TextureViewRenderer;
import org.webrtc.VideoSink;

import java.io.File;
import java.io.FileOutputStream;

/**
 * The picture of a live story. Two ways to show it, made when first needed:
 * <ul>
 *   <li>a WebRTC renderer (and its blurred background) for players that hand over frames
 *   ({@link RtcLivePlayer});</li>
 *   <li>a plain {@link LiveStreamTextureView} an {@link RtmpLivePlayer} renders into, with a
 *   blurred copy of the picture behind it; nothing of WebRTC is made for it.</li>
 * </ul>
 * Only one of them is shown; {@link #attachPlayer} picks it by the player.
 */
public class LivePlayerView extends FrameLayout implements RendererCommon.RendererEvents, NotificationCenter.NotificationCenterDelegate {

    /** How often the blurred background of a stream takes the picture. */
    private static final long STREAM_BLUR_INTERVAL_MS = 100;
    /** The longer side of the stream's blurred background bitmap. */
    private static final int STREAM_BLUR_SIZE = 48;

    private int currentAccount;
    private final boolean isSurfaceView;
    public final EmptyView emptyView;

    /* WebRTC renderer, made for players that hand over frames */
    public SurfaceViewRenderer surfaceView;
    public TextureViewRenderer textureView;
    private TextureView blurRenderer;

    /* Plain texture an RTMP stream renders into */
    private LiveStreamTextureView streamView;
    private StreamBlurView streamBlurView;
    private Bitmap streamBlurBitmap;
    private long streamBlurTakenAt;

    private boolean streamMode;

    public final BackupImageView thumb;

    public LivePlayerView(Context context, int account, boolean isSurfaceView) {
        super(context);
        this.currentAccount = account;
        this.isSurfaceView = isSurfaceView;

        thumb = new BackupImageView(context);
        thumb.setAlpha(0.75f);
        addView(thumb, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));

        emptyView = new EmptyView(context);
        emptyView.setAlpha(0);
        emptyView.setVisibility(View.GONE);
        addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
    }

    /* Modes */

    /** The player's picture goes to this view from now on. */
    public void attachPlayer(LivePlayer player) {
        if (player instanceof RtmpLivePlayer) {
            setStreamMode(true);
            ((RtmpLivePlayer) player).setVideoOutput(streamView);
        } else if (player instanceof RtcLivePlayer) {
            setStreamMode(false);
            ((RtcLivePlayer) player).setDisplaySink(getSink());
        }
    }

    /** The player's picture goes to this view now. */
    public boolean isAttachedTo(LivePlayer player) {
        if (player instanceof RtmpLivePlayer) {
            return streamView != null && ((RtmpLivePlayer) player).getVideoOutput() == streamView;
        } else if (player instanceof RtcLivePlayer) {
            final VideoSink sink = textureView != null ? textureView : surfaceView;
            return sink != null && ((RtcLivePlayer) player).getDisplaySink() == sink;
        }
        return false;
    }

    private void setStreamMode(boolean stream) {
        if (stream) {
            ensureStreamViews();
        } else {
            ensureRendererViews();
        }
        if (streamView != null) {
            streamView.setVisibility(stream ? View.VISIBLE : View.GONE);
            streamBlurView.setVisibility(stream ? View.VISIBLE : View.GONE);
        }
        final View renderer = textureView != null ? textureView : surfaceView;
        if (renderer != null) {
            renderer.setVisibility(stream ? View.GONE : View.VISIBLE);
            blurRenderer.setVisibility(stream ? View.GONE : View.VISIBLE);
        }
        if (streamMode != stream) {
            streamMode = stream;
            firstFrameRendered = false;
            setTextureVisible(false, false);
            requestLayout();
        }
    }

    private void ensureRendererViews() {
        if (blurRenderer != null) return;
        final int index = indexOfChild(emptyView);
        blurRenderer = new TextureView(getContext());
        addView(blurRenderer, index, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));

        if (isSurfaceView) {
            surfaceView = new SurfaceViewRenderer(getContext());
            addView(surfaceView, index + 1, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
            surfaceView.setAlpha(1);
        } else {
            textureView = new TextureViewRenderer(getContext());
            textureView.setOpaque(false);
            textureView.setEnableHardwareScaler(true);
            textureView.setIsCamera(true);
            textureView.setRotateTextureWithScreen(true);
            textureView.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT);
            addView(textureView, index + 1, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
            textureView.setAlpha(1);
        }
        if (isAttachedToWindow()) {
            initRenderer();
        }
    }

    private void initRenderer() {
        if (surfaceView != null) {
            surfaceView.init(VideoCapturerDevice.getEglBase().getEglBaseContext(), this);
            // TODO: support blur on surfaceView
        }
        if (textureView != null) {
            textureView.init(VideoCapturerDevice.getEglBase().getEglBaseContext(), this);
            textureView.setBackgroundRenderer(blurRenderer);
        }
    }

    private void ensureStreamViews() {
        if (streamView != null) return;
        final int index = indexOfChild(emptyView);
        streamBlurView = new StreamBlurView(getContext());
        addView(streamBlurView, index, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
        streamView = new LiveStreamTextureView(getContext(), new LiveStreamTextureView.Listener() {
            @Override
            public void onFrame() {
                if (!firstFrameRendered) {
                    onFirstFrameRendered();
                }
                updateStreamBlur();
            }

            @Override
            public void onVideoSizeChanged() {
                streamBlurTakenAt = 0;
            }
        });
        addView(streamView, index + 1, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
        // shown with its first picture
        streamView.setAlpha(0);
    }

    /**
     * The stream's picture, blurred, fills the frame behind it, as the renderer's blurred
     * background does; only where the picture leaves bars and with call animations on.
     */
    private void updateStreamBlur() {
        if (streamView == null || !streamView.isAvailable() || !LiteMode.isEnabled(LiteMode.FLAG_CALLS_ANIMATIONS)) {
            return;
        }
        final int vw = streamView.getVideoWidth(), vh = streamView.getVideoHeight();
        if (vw <= 0 || vh <= 0 || streamView.getMeasuredWidth() >= getMeasuredWidth() && streamView.getMeasuredHeight() >= getMeasuredHeight()) {
            return;
        }
        final long now = SystemClock.elapsedRealtime();
        if (now - streamBlurTakenAt < STREAM_BLUR_INTERVAL_MS) {
            return;
        }
        streamBlurTakenAt = now;
        final int bw, bh;
        if (vw >= vh) {
            bw = STREAM_BLUR_SIZE;
            bh = Math.max(1, Math.round(STREAM_BLUR_SIZE * vh / (float) vw));
        } else {
            bh = STREAM_BLUR_SIZE;
            bw = Math.max(1, Math.round(STREAM_BLUR_SIZE * vw / (float) vh));
        }
        if (streamBlurBitmap == null || streamBlurBitmap.getWidth() != bw || streamBlurBitmap.getHeight() != bh) {
            streamBlurBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        }
        try {
            streamView.getBitmap(streamBlurBitmap);
            Utilities.stackBlurBitmap(streamBlurBitmap, 3);
        } catch (Exception e) {
            FileLog.e(e);
            return;
        }
        streamBlurView.setBitmap(streamBlurBitmap);
    }

    private View placeholderView;
    public View getPlaceholderView() {
        if (placeholderView == null) {
            placeholderView = new View(getContext());
            addView(placeholderView, LayoutHelper.createFrameMatchParent());
        }

        return placeholderView;
    }

    public void setAccount(int account) {
        if (currentAccount == account) return;
        if (isAttachedToWindow()) {
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.liveStoryUpdated);
            NotificationCenter.getInstance(currentAccount = account).addWeakObserver(this, NotificationCenter.liveStoryUpdated);
        } else {
            currentAccount = account;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        initRenderer();

        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.liveStoryUpdated);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        firstFrameRendered = false;
        setTextureVisible(false, false);
        if (surfaceView != null) {
            surfaceView.release();
        }
        if (textureView != null) {
            textureView.release();
        }
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.liveStoryUpdated);
    }

    private Runnable firstFrameCallback;
    public void setOnFirstFrameCallback(Runnable firstFrameCallback) {
        this.firstFrameCallback = firstFrameCallback;
    }

    private boolean firstFrameRendered;
    @Override
    public void onFirstFrameRendered() {
        if (!firstFrameRendered) {
            if (scope != null && !scope.firstFrameRendered) {
                scope.firstFrameRendered = true;
                scope.invalidate();
            }
            firstFrameRendered = true;
        }
        setTextureVisible(true, true);
        if (firstFrameCallback != null) {
            firstFrameCallback.run();
            firstFrameCallback = null;
        }
    }

    public void release() {
        if (textureView != null) {
            textureView.release();
        }
        if (surfaceView != null) {
            surfaceView.release();
        }
        firstFrameRendered = false;
        setTextureVisible(false, false);
    }

    private long dialogId;
    private VideoPlayerSharedScope scope;
    public void setScope(long dialogId, VideoPlayerSharedScope scope) {
        final TextureView videoTextureView = getVideoTextureView();
        if (scope == null && this.dialogId != 0 && firstFrameRendered && videoTextureView != null) {
            final long thisDialogId = this.dialogId;
            final File thumbFile = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), "live" + thisDialogId + ".jpg");
            final Bitmap bitmap = videoTextureView.getBitmap();
            if (bitmap != null) {
                final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                final int w, h;
                if (bitmap.getWidth() > bitmap.getHeight()) {
                    w = dp(100); h = (int) ((float) bitmap.getHeight() / bitmap.getWidth() * dp(100));
                } else {
                    h = dp(100); w = (int) ((float) bitmap.getWidth() / bitmap.getHeight() * dp(100));
                }
                Bitmap bitmap2 = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmap2);
                final float s = (float) w / bitmap.getWidth();
                canvas.scale(s, s);
                canvas.drawBitmap(bitmap, 0, 0, paint);
                Utilities.stackBlurBitmap(bitmap2, dp(4));
                try {
                    bitmap2.compress(Bitmap.CompressFormat.JPEG, 87, new FileOutputStream(thumbFile));
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
        }
        if (this.dialogId != dialogId) {
            if (dialogId == 0) {
                thumb.clearImage();
            } else {
                final String thumbPath = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), "live" + dialogId + ".jpg").getAbsolutePath();
                if (dialogId > 0) {
                    final TLRPC.User user = MessagesController.getInstance(currentAccount).getUser(dialogId);
                    final ImageLocation imageLocation = ImageLocation.getForUser(currentAccount, user, ImageLocation.TYPE_SMALL);
                    final int color = user != null ? AvatarDrawable.getColorForId(user.id) : ColorUtils.blendARGB(Color.BLACK, Color.WHITE, 0.2f);
                    final GradientDrawable gradientDrawable = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{ColorUtils.blendARGB(color, Color.BLACK, 0.2f), ColorUtils.blendARGB(color, Color.BLACK, 0.4f)});
                    thumb.getImageReceiver().setImage(ImageLocation.getForPath(thumbPath), "500_500_nocache", imageLocation, "50_50_b2", null, null, gradientDrawable, 0, null, user, 0);
                } else {
                    final TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
                    final ImageLocation imageLocation = ImageLocation.getForChat(currentAccount, chat, ImageLocation.TYPE_SMALL);
                    final int color = chat != null ? AvatarDrawable.getColorForId(chat.id) : ColorUtils.blendARGB(Color.BLACK, Color.WHITE, 0.2f);
                    final GradientDrawable gradientDrawable = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{ColorUtils.blendARGB(color, Color.BLACK, 0.2f), ColorUtils.blendARGB(color, Color.BLACK, 0.4f)});
                    thumb.getImageReceiver().setImage(ImageLocation.getForPath(thumbPath), "500_500_nocache", imageLocation, "50_50_b2", null, null, gradientDrawable, 0, null, chat, 0);
                }
            }
        }
        this.dialogId = dialogId;
        this.scope = scope;
        if (firstFrameRendered && scope != null && !scope.firstFrameRendered) {
            scope.firstFrameRendered = true;
            scope.invalidate();
        }
        setIsEmpty(
            scope != null && scope.livePlayer != null && scope.livePlayer.isEmptyStream(),
            scope != null && scope.livePlayer != null && scope.livePlayer.canContinueEmptyStream() ?
                scope.livePlayer::continueStreaming :
                null
        );
    }

    /** The WebRTC renderer (made now if needed); the view shows it from now on. */
    public VideoSink getSink() {
        setStreamMode(false);
        if (textureView != null) {
            return textureView;
        }
        if (surfaceView != null) {
            return surfaceView;
        }
        return null;
    }

    /** The view the picture is shown in now, null before the first player. */
    public View getTextureView() {
        if (streamMode) {
            return streamView;
        }
        if (textureView != null) {
            return textureView;
        }
        if (surfaceView != null) {
            return surfaceView;
        }
        return null;
    }

    /** The TextureView the picture is shown in now (none for a SurfaceView renderer). */
    public TextureView getVideoTextureView() {
        return streamMode ? streamView : textureView;
    }

    public boolean isAvailable() {
        if (streamMode) {
            return streamView != null && streamView.isAvailable();
        }
        if (textureView != null) {
            return textureView.isAvailable();
        }
        if (surfaceView != null) {
            return true;
        }
        return false;
    }

    public Bitmap getBitmap() {
        final TextureView view = getVideoTextureView();
        if (view != null) {
            return view.getBitmap();
        }
        return null;
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.liveStoryUpdated) {
            final long callId = (long) args[0];
            if (scope != null && scope.livePlayer != null && scope.livePlayer.getCallId() == callId) {
                setIsEmpty(scope.livePlayer.isEmptyStream(), scope.livePlayer.canContinueEmptyStream() ? scope.livePlayer::continueStreaming : null);
            }
        }
    }

    public void reset() {
        if (surfaceView != null) {
            surfaceView.clearImage();
        }
        if (textureView != null) {
            textureView.clearImage();
        }
        if (streamView != null) {
            streamView.resetVideoSize();
            streamBlurView.setBitmap(null);
        }
        firstFrameRendered = false;
        setTextureVisible(false, false);
    }

    public void setSecure(boolean secure) {
        if (surfaceView != null) {
            surfaceView.setSecure(secure);
        }
    }

    @Override
    public void onFrameResolutionChanged(int videoWidth, int videoHeight, int rotation) {

    }

    private boolean ignoreLayout;
    @Override
    public void requestLayout() {
        if (ignoreLayout) {
            return;
        }
        super.requestLayout();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (streamMode || blurRenderer == null) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }
        ignoreLayout = true;
        final Display display = ((WindowManager) getContext().getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay();
        if (textureView != null) {
            textureView.setScreenRotation(display.getRotation());
        }
        if (surfaceView != null) {
            // TODO: surfaceView.setScreenRotation(display.getRotation());
        }
        ignoreLayout = false;

        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        final View view = textureView != null ? textureView : surfaceView;
        blurRenderer.getLayoutParams().width = view.getMeasuredWidth();
        blurRenderer.getLayoutParams().height = view.getMeasuredHeight();
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        if (surfaceView != null) {
            // TODO: surfaceView.updateRotation();
        }
        if (textureView != null) {
            textureView.updateRotation();
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        final int W = right - left;
        final int H = bottom - top;

        thumb.layout(0, 0, W, H);
        emptyView.layout(0, 0, W, H);
        if (placeholderView != null) {
            placeholderView.layout(0, 0, W, H);
        }
        if (blurRenderer != null) {
            blurRenderer.layout(0, 0, blurRenderer.getMeasuredWidth(), blurRenderer.getMeasuredHeight());
            final View view = textureView != null ? textureView : surfaceView;
            view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
        }
        if (streamView != null) {
            streamBlurView.layout(0, 0, W, H);
            streamView.layout(0, 0, streamView.getMeasuredWidth(), streamView.getMeasuredHeight());
        }

        updateTranslations();
    }

    private void updateTranslations() {
        final int W = getMeasuredWidth();
        final int H = getMeasuredHeight();

        if (!isAttachedToWindow() || W <= 0 || H <= 0) return;

        if (streamMode) {
            if (streamView == null) return;
            // the blurred copy covers the frame by itself; the picture is centered as the renderer's
            streamBlurView.setTranslationY(-keyboardOffset / 2f);
            center(streamView, W, H);
            return;
        }
        if (blurRenderer == null) return;
        final View view = textureView != null ? textureView : surfaceView;

        int w, h;
        float scale;
        w = blurRenderer.getMeasuredWidth();
        h = blurRenderer.getMeasuredHeight();
        blurRenderer.setPivotX(0);
        blurRenderer.setPivotY(0);
        scale = Math.max(W / (float) w, H / (float) h);
        blurRenderer.setScaleX(scale);
        blurRenderer.setScaleY(scale);
        blurRenderer.setTranslationX((W - w * scale) / 2f);
        blurRenderer.setTranslationY((H - h * scale) / 2f - keyboardOffset / 2f);

        center(view, W, H);
    }

    private void center(View view, int W, int H) {
        final int w = view.getMeasuredWidth();
        final int h = view.getMeasuredHeight();
        final float scale = Math.max((float) w / W, (float) h / H);
        view.setScaleX(scale);
        view.setScaleY(scale);
        view.setTranslationX((W - w * scale) / 2f);
        view.setTranslationY((H - h * scale) / 2f - keyboardOffset / 2f);
    }

    private float keyboardOffset;
    public void setKeyboardOffset(float offset) {
        this.keyboardOffset = offset;
        updateTranslations();
    }

    @Override
    protected boolean drawChild(@NonNull Canvas canvas, View child, long drawingTime) {
        if (AndroidUtilities.makingGlobalBlurBitmap) {
            // a TextureView draws nothing into a software canvas: its picture is drawn instead
            if (child instanceof TextureView && child.getVisibility() == View.VISIBLE) {
                final TextureView view = (TextureView) child;
                final Bitmap bitmap = view.getBitmap();
                if (bitmap != null) {
                    canvas.save();
                    canvas.translate(view.getX(), view.getY());
                    canvas.scale(view.getWidth() * view.getScaleX() / bitmap.getWidth(), view.getHeight() * view.getScaleY() / bitmap.getHeight());
                    canvas.drawBitmap(bitmap, 0, 0, null);
                    canvas.restore();
                }
                return true;
            }
        }
        return super.drawChild(canvas, child, drawingTime);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        if (AndroidUtilities.makingGlobalBlurBitmap) {
            if (streamMode) {
                if (streamBlurView != null) {
                    canvas.save();
                    canvas.translate(streamBlurView.getX(), streamBlurView.getY());
                    streamBlurView.draw(canvas);
                    canvas.restore();
                }
            } else if (blurRenderer != null) {
                final Bitmap bitmap = blurRenderer.getBitmap();
                if (bitmap != null) {
                    canvas.save();
                    canvas.translate(blurRenderer.getX(), blurRenderer.getY());
                    canvas.scale(blurRenderer.getWidth() * blurRenderer.getScaleX() / bitmap.getWidth(), blurRenderer.getHeight() * blurRenderer.getScaleY() / bitmap.getHeight());
                    canvas.drawBitmap(bitmap, 0, 0, null);
                    canvas.restore();
                }
            }
        } else {
            super.draw(canvas);
        }
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        super.dispatchDraw(canvas);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
    }

    private boolean isEmptyViewVisible;
    public void setIsEmpty(boolean empty, Runnable continueRunnable) {
        if (isEmptyViewVisible == empty) return;
        isEmptyViewVisible = empty;
        emptyView.setVisibility(View.VISIBLE);
        emptyView.animate()
            .alpha(isEmptyViewVisible ? 1 : 0)
            .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
            .setDuration(320)
            .withEndAction(() -> {
                emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
            })
            .start();
        emptyView.buttonView.setVisibility(empty && continueRunnable != null ? View.VISIBLE : View.GONE);
        emptyView.buttonView.setOnClickListener(continueRunnable == null ? null : v -> continueRunnable.run());
    }

    private boolean textureVisible;
    public void setTextureVisible(boolean visible, boolean animated) {
        if (textureVisible == visible && animated) return;
        final View view = getTextureView();
        if (view == null) return;
        if (animated) {
            view.animate()
                .alpha(visible ? 1 : 0)
                .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                .setDuration(320)
                .start();
        } else {
            view.animate().cancel();
            view.setAlpha(visible ? 1 : 0);
        }
    }

    /** The stream's picture, blurred, scaled to cover the view. */
    private static class StreamBlurView extends View {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private Bitmap bitmap;

        StreamBlurView(Context context) {
            super(context);
        }

        void setBitmap(Bitmap bitmap) {
            this.bitmap = bitmap;
            invalidate();
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            if (bitmap == null || bitmap.isRecycled()) return;
            final int W = getWidth(), H = getHeight();
            final float scale = Math.max(W / (float) bitmap.getWidth(), H / (float) bitmap.getHeight());
            canvas.save();
            canvas.translate((W - bitmap.getWidth() * scale) / 2f, (H - bitmap.getHeight() * scale) / 2f);
            canvas.scale(scale, scale);
            canvas.drawBitmap(bitmap, 0, 0, paint);
            canvas.restore();
        }
    }

    private static class EmptyView extends FrameLayout {

        public final LinearLayout layout;
        public final BackupImageView imageView;
        public final TextView textView;
        public final ButtonWithCounterView buttonView;
        private boolean hasSetImage;

        public EmptyView(Context context) {
            super(context);

            layout = new LinearLayout(context);
            layout.setOrientation(LinearLayout.VERTICAL);
            addView(layout, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

            imageView = new BackupImageView(context);
            layout.addView(imageView, LayoutHelper.createLinear(130, 130, Gravity.CENTER_HORIZONTAL));

            textView = new TextView(context);
            textView.setTextColor(0xFFFFFFFF);
            textView.setText(LocaleController.getString(R.string.LiveStoryDisconnected));
            textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            textView.setTypeface(AndroidUtilities.bold());
            layout.addView(textView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 8, 0, 0));

            buttonView = new ButtonWithCounterView(context, null);
            buttonView.setText(LocaleController.getString(R.string.LiveStoryDisconnectedContinue), false);
            layout.addView(buttonView, LayoutHelper.createLinear((int) ((buttonView.text.getWidth() + dp(24)) / AndroidUtilities.density), 38, Gravity.CENTER_HORIZONTAL, 0, 18, 0, 0));
            buttonView.setOnClickListener(v -> {

            });

            setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { 0xFF000000, 0xFF555555 }));
        }

        @Override
        public void setVisibility(int visibility) {
            super.setVisibility(visibility);
            if (visibility == View.VISIBLE) {
                if (!hasSetImage) {
                    final RLottieDrawable drawable = new RLottieDrawable(R.raw.utyan_empty2, dp(130), dp(130));
                    imageView.setImageDrawable(drawable);
                    hasSetImage = true;
                }
            }
        }
    }
}
