package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.ilerp;
import static org.telegram.messenger.AndroidUtilities.lerp;
import static org.telegram.messenger.Utilities.clamp;
import static org.telegram.messenger.Utilities.clamp01;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;

public class RecordedAudioPlayerView extends View {

    private final Theme.ResourcesProvider resourcesProvider;
    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint darkerBackgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint waveformPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final PlayPauseDrawable playPauseDrawable;
    private final AnimatedTextView.AnimatedTextDrawable text;

    private VideoPlayer player;

    public RecordedAudioPlayerView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;

        playPauseDrawable = new PlayPauseDrawable(12);
        playPauseDrawable.setParent(this);
        playPauseDrawable.setCallback(this);
        text = new AnimatedTextView.AnimatedTextDrawable();
        text.setAnimationProperties(0.5f, 0, 200, CubicBezierInterpolator.EASE_OUT_QUINT);
        text.setCallback(this);
        text.setTextSize(dp(12));
        text.setTypeface(AndroidUtilities.bold());
        text.setOverrideFullWidth(AndroidUtilities.displaySize.x);
    }

    @Override
    protected boolean verifyDrawable(@NonNull Drawable who) {
        return text == who || playPauseDrawable == who || super.verifyDrawable(who);
    }

    public float duration;
    public float left = 0.0f;
    public float right = 1.0f;
    public boolean wasPlaying = false;

    public void init(String audioPath, double duration, byte[] waveform, float left, float right) {
        if (destroyed) return;

        this.duration = (float) duration;
        this.left = left;
        this.right = right;
        this.wasPlaying = false;

        setContentDescription(LocaleController.formatDuration((int) Math.round(Math.max(1, duration))));
        text.setText(AndroidUtilities.formatDuration((int) Math.round(Math.max(1, duration)), false), false);
        playPauseDrawable.setPause(false, false);
        if (player == null) {
            player = new VideoPlayer();
            player.setDelegate(new VideoPlayer.VideoPlayerDelegate() {
                @Override
                public void onStateChanged(boolean playWhenReady, int playbackState) {
                    if (playWhenReady && player.getCurrentPosition() >= 0) {
                        wasPlaying = true;
                    }
                    playPauseDrawable.setPause(playWhenReady);
                    AndroidUtilities.cancelRunOnUIThread(progressUpdate);
                    if (playWhenReady) {
                        AndroidUtilities.runOnUIThread(progressUpdate, 16);
                    }
                }
                @Override
                public void onError(VideoPlayer player, Exception e) {}
                @Override
                public void onVideoSizeChanged(int width, int height, int unappliedRotationDegrees, float pixelWidthHeightRatio) {}
                @Override
                public void onRenderedFirstFrame() {}
            });
        }
        player.preparePlayer(Uri.fromFile(new File(audioPath)), "other");
        updateNewText(false);

        lastWaveformWidth = 0;
        waveformData = waveform;
        if (vacuumBitmap != null) {
            vacuumBitmap.recycle();
            vacuumBitmap = null;
        }
        vacuumCallback = null;
        vacuumDone = false;
        barsBuiltCount = -1;
        vacDust.clear();
        trimDust.clear();
        invalidate();
    }

    public boolean isPlaying() {
        return player != null && player.isPlaying();
    }

    public void setPlaying(boolean play) {
        if (destroyed) play = false;
        if (player != null) {
            final float progress = (float) player.getCurrentPosition() / player.getDuration();
            if (progress < left || progress > right || newStyle && play && player.getCurrentPosition() >= (long) (right * player.getDuration()) - 60) {
                player.seekTo((long) (left * player.getDuration()));
            }
            player.setPlayWhenReady(play);
        }
        playPauseDrawable.setPause(play);
        if (newStyle) {
            if (play) wasPlaying = true;
            updateNewText(true);
        }
        AndroidUtilities.cancelRunOnUIThread(this.progressUpdate);
        if (play) {
            AndroidUtilities.runOnUIThread(this.progressUpdate, 16);
        }
    }

    private final Runnable progressUpdate = () -> {
        if (player != null) {
            boolean playing = player.isPlaying();
            final float progress = (float) player.getCurrentPosition() / player.getDuration();
            if (progress < left) {
                player.seekTo((long) (left * player.getDuration()));
            } else if (progress > right || this.newStyle && !playing && wasPlaying && player.getCurrentPosition() >= player.getDuration() - 50) {
                setPlaying(false);
                playing = false;
            }
            if (playing) {
                AndroidUtilities.runOnUIThread(this.progressUpdate, 16);
            }
            if (this.newStyle) this.updateNewText(true);
        }
        invalidate();
    };

    private final RectF backgroundRect = new RectF();
    private final RectF badgeRect = new RectF();
    private final RectF handleRect = new RectF();
    private final Path clipPath = new Path();

    private final RectF badgeClickRect = new RectF();
    private final RectF leftHandleClickRect = new RectF();
    private final RectF rightHandleClickRect = new RectF();

    private int lastWaveformWidth;
    private byte[] waveformData;
    private final Path waveformPath = new Path();

    public void checkWaveform() {
        final int width = getMeasuredWidth() - dp(14 + 13);
        if (lastWaveformWidth == width) return;
        final int count = width / dp(3);
        final int minHeight = dp(2);
        final int maxHeight = dp(12);

        byte minBar = Byte.MAX_VALUE, maxBar = Byte.MIN_VALUE;
        for (int i = 0; i < count; ++i) {
            final byte bar = waveformData == null ? 0 : waveformData[(int) ((float) i / count * waveformData.length)];
            minBar = (byte) Math.min(minBar, bar);
            maxBar = (byte) Math.max(maxBar, bar);
        }

        waveformPath.rewind();
        for (int i = 0; i < count; ++i) {
            final byte bar = waveformData == null ? 0 : waveformData[(int) ((float) i / count * waveformData.length)];
            final float h = lerp(minHeight, maxHeight, clamp01(ilerp(bar, minBar, maxBar)));
            final float x = i * dp(3);
            AndroidUtilities.rectTmp.set(x, -h / 2f, x + dp(2), h / 2f);
            waveformPath.addRoundRect(
                AndroidUtilities.rectTmp,
                dp(1), dp(1),
                Path.Direction.CW
            );
        }
        lastWaveformWidth = width;
    }

    public boolean needsCut() {
        return left > 0 || right < 1;
    }
    public float getAudioLeft() {
        return left;
    }
    public float getAudioRight() {
        return right;
    }

    public long getDuration() {
        if (player == null) return 0L;
        return player.getDuration();
    }
    public long getAudioLeftMs() {
        return (long) (left * getDuration());
    }
    public long getAudioRightMs() {
        return (long) (right * getDuration());
    }
    public double getNewDuration() {
        return (right - left) * getDuration() / 1000.0;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        final float h = dp(32);
        backgroundRect.set(0, (getMeasuredHeight() - h) / 2f, getMeasuredWidth(), (getMeasuredHeight() + h) / 2f);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        final float h = dp(32);
        backgroundRect.set(0, (getHeight() - h) / 2f, getWidth(), (getHeight() + h) / 2f);
    }

    private final AnimatedFloat showDuration = new AnimatedFloat(this, 0, 340, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat showBadge = new AnimatedFloat(this, 0, 340, CubicBezierInterpolator.EASE_OUT_QUINT);

    public void drawIn(Canvas canvas, RectF rect, float transitionProgress) {
        if (newStyle) {
            drawInNew(canvas, rect, transitionProgress);
            return;
        }
        backgroundPaint.setColor(Theme.getColor(Theme.key_chat_recordedVoiceBackground, resourcesProvider));
        darkerBackgroundPaint.setColor(Theme.getColor(Theme.key_chat_recordedVoiceDarkerBackground, resourcesProvider));
        text.setTextColor(Theme.getColor(Theme.key_chat_recordedVoiceProgressInner, resourcesProvider));
        playPauseDrawable.setColor(Theme.getColor(Theme.key_chat_recordedVoicePlayPause, resourcesProvider));
        waveformPaint.setColor(Theme.getColor(Theme.key_chat_recordedVoiceProgress, resourcesProvider));
        handlePaint.setColor(Theme.getColor(Theme.key_chat_recordedVoiceProgressInner, resourcesProvider));

        final int left  = (int) lerp(rect.left + dp(11.33f), rect.right - dp(11.33f), clamp01(this.left));
        final int right = (int) lerp(rect.left + dp(11.33f), rect.right - dp(11.33f), clamp01(this.right));
        checkWaveform();

        canvas.save();
        clipPath.rewind();
        clipPath.addRoundRect(rect, dp(8), dp(8), Path.Direction.CW);
        canvas.clipPath(clipPath);

        canvas.drawRect(rect.left, rect.top, left - dp(1.33f), rect.bottom, darkerBackgroundPaint);
        canvas.drawRect(right + dp(1.33f), rect.top, rect.right, rect.bottom, darkerBackgroundPaint);

        canvas.save();
        canvas.translate(rect.left + dp(14), rect.centerY());
        waveformPaint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_chat_recordedVoiceProgress, resourcesProvider), 0.3f));
        canvas.drawPath(waveformPath, waveformPaint);
        canvas.restore();

        canvas.drawRect(left, rect.top, right, rect.bottom, backgroundPaint);

        final float progress = progressPressed ? holdProgress : clamp(player != null ? (float) player.getCurrentPosition() / player.getDuration() : 1.0f, this.right, this.left);
        final float progressX = clamp(lerp(rect.left + dp(13), rect.right - dp(14), progress), right, left);
        if (progressX < right) {
            canvas.save();
            canvas.clipRect(progressX, rect.top, right, rect.bottom);
            canvas.translate(rect.left + dp(14), rect.centerY());
            if (!wasPlaying || progress >= this.left || progressPressed) {
                waveformPaint.setColor(Theme.getColor(Theme.key_chat_recordedVoiceProgress, resourcesProvider));
            } else {
                waveformPaint.setColor(Theme.getColor(Theme.key_chat_recordedVoiceProgressInner, resourcesProvider));
            }
            canvas.drawPath(waveformPath, waveformPaint);
            canvas.restore();
        }
        if (progressX > left) {
            canvas.save();
            canvas.clipRect(left, rect.top, progressX, rect.bottom);
            canvas.translate(rect.left + dp(14), rect.centerY());
            if (isPlaying() || wasPlaying || progressPressed) {
                waveformPaint.setColor(Theme.getColor(Theme.key_chat_recordedVoiceProgressInner, resourcesProvider));
            } else {
                waveformPaint.setColor(Theme.getColor(Theme.key_chat_recordedVoiceProgress, resourcesProvider));
            }
            canvas.drawPath(waveformPath, waveformPaint);
            canvas.restore();
        }

        handleRect.set(left - dp(7), rect.centerY() - dp(5.33f), left - dp(5.33f), rect.centerY() + dp(5.33f));
        canvas.drawRoundRect(handleRect, handleRect.width() / 2f, handleRect.width() / 2f, handlePaint);

        handleRect.set(right + dp(5.33f), rect.centerY() - dp(5.33f), right + dp(7), rect.centerY() + dp(5.33f));
        canvas.drawRoundRect(handleRect, handleRect.width() / 2f, handleRect.width() / 2f, handlePaint);

        leftHandleClickRect.set(left - dp(24), 0, left + dp(6), getHeight());
        rightHandleClickRect.set(right - dp(6), 0, right + dp(24), getHeight());

        final float badgeAlpha = showBadge.set(!progressPressed);
        if (badgeAlpha > 0.0f) {
            float badgeWidth = (int) (dp(30) + text.getCurrentWidth());
            final float durationAlpha = showDuration.set(badgeWidth <= (right - left - dp(8)));
            badgeWidth = lerp(dp(24), badgeWidth, durationAlpha);
            final int badgeHeight = dp(20);
            badgeRect.set(
                (left + right - badgeWidth) / 2f,
                rect.centerY() - badgeHeight / 2f,
                (left + right + badgeWidth) / 2f,
                rect.centerY() + badgeHeight / 2f
            );
            final int wasAlpha = darkerBackgroundPaint.getAlpha();
            darkerBackgroundPaint.setAlpha((int) (wasAlpha * badgeAlpha));
            canvas.drawRoundRect(badgeRect, badgeRect.height() / 2f, badgeRect.height() / 2f, darkerBackgroundPaint);
            darkerBackgroundPaint.setAlpha(wasAlpha);

            badgeClickRect.set(badgeRect);
            badgeClickRect.inset(-dp(6), -dp(6));

            canvas.save();
            final int sz = dp(12);
            canvas.translate(lerp(badgeRect.centerX() - sz / 2f, badgeRect.left + dp(6), durationAlpha), badgeRect.centerY());
            playPauseDrawable.setBounds(0, -sz / 2, sz, sz / 2);
            playPauseDrawable.setAlpha((int) (0xFF * badgeAlpha));
            playPauseDrawable.draw(canvas);
            canvas.restore();

            if (durationAlpha > 0) {
                canvas.save();
                canvas.translate(badgeRect.left + dp(21.66f), badgeRect.centerY() - dp(1));
                text.setBounds(-1, -1, 1, 1);
                text.setAlpha((int) (0xFF * durationAlpha * badgeAlpha));
                text.draw(canvas);
                canvas.restore();
            }
        }

        canvas.restore();
    }

    private final RectF morphRect = new RectF();
    private float morphProgress = -1;

    /** New style: the record circle → timeline morph, in this view's coordinates. */
    public void setMorph(RectF rect, float progress) {
        morphRect.set(rect);
        morphProgress = progress;
        invalidate();
    }

    public boolean allowDraw = true;
    public void setAllowDraw(boolean allow) {
        morphProgress = -1;
        if (this.allowDraw != allow) {
            this.allowDraw = allow;
            invalidate();
        }
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        super.dispatchDraw(canvas);
        if (newStyle && !allowDraw && morphProgress >= 0) {
            drawIn(canvas, morphRect, morphProgress);
        } else if (allowDraw) {
            if (newStyle) {
                fullRect.set(0, 0, getWidth(), getHeight());
                drawIn(canvas, fullRect, 1.0f);
            } else {
                drawIn(canvas, backgroundRect, 1.0f);
            }
        }
    }

    private boolean destroyed;
    public void destroy() {
        destroyed = true;
        if (player != null) {
            player.setPlayWhenReady(false);
            player.releasePlayer(true);
            player = null;
        }
    }


    private boolean leftPressed;
    private boolean rightPressed;
    private boolean playPressed;
    private boolean progressPressed;
    private boolean progressPressedWasPlaying;
    private float holdProgress;

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (newStyle) {
            return dispatchTouchEventNew(e);
        }
        final boolean playHit = badgeClickRect.contains(e.getX(), e.getY());
        final boolean leftHit = !playHit && leftHandleClickRect.contains(e.getX(), e.getY());
        final boolean rightHit = !playHit && rightHandleClickRect.contains(e.getX(), e.getY());
        final boolean progressHit = !playHit && !leftHit && !rightHit && e.getX() > leftHandleClickRect.right && e.getX() < rightHandleClickRect.left;
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            playPressed = playHit;
            leftPressed = leftHit;
            rightPressed = rightHit;
            if (leftPressed || rightPressed) {
                progressPressedWasPlaying = isPlaying();
                setPlaying(false);
            }
            if (progressPressed = progressHit) {
                progressPressedWasPlaying = isPlaying();
                holdProgress = player == null ? 1.0f : (float) player.getCurrentPosition() / player.getDuration();
                setPlaying(false);
            }
            if (getParent() != null && (playPressed || leftPressed || rightPressed || progressPressed)) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
        } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
            if (leftPressed) {
                final float minLeft = 0;
                final float maxLeft = clamp01(right - Math.max(1.0f / duration, (float) dp(30) / (backgroundRect.width() - dp(22.66f))));
                left = clamp(ilerp(e.getX(), backgroundRect.left + dp(11.33f), backgroundRect.right - dp(11.33f)), maxLeft, minLeft);
                invalidate();
            } else if (rightPressed) {
                final float minRight = clamp01(left + Math.max(1.0f / duration, (float) dp(30) / (backgroundRect.width() - dp(22.66f))));
                final float maxRight = 1.0f;
                right = clamp(ilerp(e.getX(), backgroundRect.left + dp(11.33f), backgroundRect.right - dp(11.33f)), maxRight, minRight);
                invalidate();
            } else if (progressPressed) {
                if (player != null) {
                    player.seekTo((long) ((holdProgress = clamp(ilerp(e.getX(), backgroundRect.left + dp(11.33f), backgroundRect.right - dp(11.33f)), right, left)) * player.getDuration()));
                }
                invalidate();
            }
            // [VOICE-TRIM-COUNTER] user 11-14: while a trim handle is dragged the duration just switches (one frame) — the
            // rolling digits under a moving finger read busier than a plain swap
            text.setText(AndroidUtilities.formatDuration((int) Math.round(Math.max(1, duration * (right - left))), false), false);
        } else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
            if (e.getAction() == MotionEvent.ACTION_UP && playPressed) {
                setPlaying(!isPlaying());
            } else if (leftPressed && wasPlaying) {
                if (player != null) {
                    player.seekTo((long) (left * player.getDuration()));
                }
                setPlaying(true);
            } else if (rightPressed && wasPlaying) {
                if (player != null) {
                    player.seekTo(Math.max((long) (left * player.getDuration()), (long) (right * player.getDuration()) - 1500L));
                }
                setPlaying(true);
            } else if (progressPressed && !isPlaying()) {
                setPlaying(true);
            }
            playPressed = false;
            leftPressed = false;
            rightPressed = false;
            progressPressed = false;
        }
        return playPressed || leftPressed || rightPressed || progressPressed || super.dispatchTouchEvent(e);
    }

    // ---------------------------------------------------------------------------------------
    // "New Voice" style (Settings › Design › New Voice): soft accent capsule, play circle,
    // two-tone waveform, duration; long-press on the track reveals the trimming window.
    // ---------------------------------------------------------------------------------------

    public interface NewStyleDelegate {
        void onTrimStateInvalidated();
        void onTrimmingChanged(boolean trimming);
    }

    private boolean newStyle;
    private NewStyleDelegate newStyleDelegate;
    private final RectF fullRect = new RectF();
    private final RectF capRect = new RectF();
    private final RectF tmpRect = new RectF();
    private final Paint capPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint windowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final AnimatedFloat trimT = new AnimatedFloat(this, 0, 340, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat playPressT = new AnimatedFloat(this, 0, 220, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat playedT = new AnimatedFloat(this, 0, 260, CubicBezierInterpolator.EASE_OUT_QUINT);
    private boolean trimming;
    private int barsCount;
    private float trimWindowCenterX, trimWindowTop;
    private float newContentAlpha = 1f;

    public void setNewStyle(boolean newStyle) {
        if (this.newStyle == newStyle) return;
        this.newStyle = newStyle;
        if (newStyle) {
            text.setTextSize(dp(14));
            text.setTypeface(AndroidUtilities.bold());
            text.setAnimationProperties(0.35f, 0, 260, CubicBezierInterpolator.EASE_OUT_QUINT);
            playPauseDrawable.setDuration(260);
        }
        windowPaint.setStyle(Paint.Style.STROKE);
        windowPaint.setStrokeWidth(dp(2));
        handleStrokePaint.setStyle(Paint.Style.STROKE);
        handleStrokePaint.setStrokeWidth(dp(1.5f));
        handleStrokePaint.setColor(0xFFFFFFFF);
        invalidate();
    }

    public boolean isNewStyle() {
        return newStyle;
    }

    public void setNewStyleDelegate(NewStyleDelegate delegate) {
        this.newStyleDelegate = delegate;
    }

    /** 0..1 visibility of the trimming window (for the time bubble / tabs drawn outside). */
    public float getTrimProgress() {
        return trimT.get();
    }

    public boolean isTrimming() {
        return trimming;
    }

    public float getTrimWindowCenterX() {
        return trimWindowCenterX;
    }

    public float getTrimWindowTop() {
        return trimWindowTop;
    }

    public String getTrimBubbleText() {
        final float d = duration;
        return AndroidUtilities.formatDuration((int) Math.floor(d * left), false) + " - " + AndroidUtilities.formatDuration((int) Math.round(d * right), false);
    }

    public void setNewContentAlpha(float a) {
        if (newContentAlpha != a) {
            newContentAlpha = a;
            invalidate();
        }
    }

    private void updateNewText(boolean animated) {
        if (!newStyle) return;
        int seconds;
        if (player != null && (isPlaying() || wasPlaying && playPauseDrawable != null && player.getCurrentPosition() > left * player.getDuration() + 30 && player.getCurrentPosition() < right * player.getDuration() - 60)) {
            seconds = (int) Math.floor(Math.max(0, player.getCurrentPosition() - left * player.getDuration()) / 1000f);
        } else {
            seconds = (int) Math.round(Math.max(1, duration * (right - left)));
        }
        text.setText(AndroidUtilities.formatDuration(seconds, false), animated && !LocaleController.isRTL);
    }

    private int accentColor() {
        return Theme.getColor(Theme.key_chat_messagePanelSend, resourcesProvider); // [VOICE-ONE-ACCENT] = the send button
    }

    private float currentProgressFraction() {
        if (progressPressed) return holdProgress;
        if (player == null || player.getDuration() <= 0) return left;
        if (!isPlaying() && !wasPlaying) return left;
        return clamp((float) player.getCurrentPosition() / player.getDuration(), right, left);
    }

    private final Path handlePath = new Path();
    private final Path chipClipPath = new Path();
    private Path playShape; // [PLAY-ONE-SHAPE]
    private final Paint playShapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] handleRadii = new float[8];
    private final AnimatedFloat chipFitT = new AnimatedFloat(this, 0, 160, CubicBezierInterpolator.EASE_OUT);
    private final AnimatedFloat pillDurationT = new AnimatedFloat(this, 0, 260, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat handlePressT = new AnimatedFloat(this, 0, 200, CubicBezierInterpolator.EASE_OUT_QUINT);
    private float selLeftX, selRightX, waveA, waveB;
    private final RectF pillRect = new RectF();

    private final Paint chipStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private android.graphics.LinearGradient chipRim;
    private final android.graphics.Matrix chipRimMatrix = new android.graphics.Matrix();

    // Figma "Voice trim · T1": 252×32 track, 10dp handles, 2dp bars on a 4dp pitch
    private static final int HANDLE_W = 10;
    private static final int WAVE_PAD = 4;
    private static final int BAR_PITCH = 4;
    private static final float DISSOLVE_MS = 250f;

    private static final float REFORM_MS = 300f;
    private static final int DUST_PER_BAR = 18;
    private static final int DUST_STRIDE = 10; // x, y, vx, vy, age, life, homeX, homeY, alpha, anchorY
    private static final int DUST_BUCKETS = 6;
    private float[] dust = new float[0];
    private final Stardust trimDust = new Stardust(2400), vacDust = new Stardust(2200);

    private boolean isDarkTheme() {
        return AndroidUtilities.computePerceivedBrightness(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)) < .5f;
    }
    private final int[] dustBucketN = new int[DUST_BUCKETS];
    private float[][] dustBucketPts = new float[DUST_BUCKETS][0];
    private final Paint dustPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int rngState = 0x2545F491;

    private float nextRand() {
        int x = rngState;
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        rngState = x;
        return (x >>> 8) / 16777216f;
    }

    private void initBarDust(int bar) {
        for (int j = 0; j < DUST_PER_BAR; j++) {
            final int o = (bar * DUST_PER_BAR + j) * DUST_STRIDE;
            dust[o + 9] = nextRand() - 0.5f;
            dust[o + 5] = 0; // force a respawn on the next step
            dust[o + 4] = 1;
            dust[o + 6] = Float.NaN;
        }
    }

    private void respawnDust(int o, float d, float h, float barW) {
        final float[] p = dust;
        final boolean first = Float.isNaN(p[o + 6]);
        p[o + 6] = (nextRand() - 0.5f) * (barW + dp(1) + d * dp(10));
        p[o + 7] = (nextRand() - 0.5f) * h * (1f + 0.6f * d);
        if (first) {
            // first life starts where the bar was, so the bar visibly breaks apart
            p[o] = (nextRand() - 0.5f) * barW;
            p[o + 1] = p[o + 9] * h;
        } else {
            p[o] = p[o + 6] + (nextRand() - 0.5f) * dp(2);
            p[o + 1] = p[o + 7] + (nextRand() - 0.5f) * dp(2);
        }
        p[o + 2] = (nextRand() - 0.5f) * dp(6);
        p[o + 3] = (nextRand() - 0.5f) * dp(6);
        p[o + 5] = 0.7f + nextRand() * 1.3f;
        p[o + 4] = first ? nextRand() * p[o + 5] * 0.5f : 0f;
        p[o + 8] = (0.2f + nextRand() * 0.45f) * (1f - 0.35f * d);
    }

    // per-bar state, reallocated only when the bar count / waveform changes
    private float[] barNorm = new float[0];
    private float[] barCutT = new float[0];
    private int barsBuiltCount = -1;
    private byte[] barsBuiltFor;
    private long lastFrameMs;

    private static float hash01(int seed) {
        int x = seed * 0x9E3779B1;
        x ^= x >>> 15;
        x *= 0x85EBCA77;
        x ^= x >>> 13;
        x *= 0xC2B2AE3D;
        x ^= x >>> 16;
        return (x >>> 8) / 16777216f;
    }

    private void ensureBars(int count) {
        if (count == barsBuiltCount && barsBuiltFor == waveformData) return;
        if (barNorm.length < count) {
            final float[] cut = new float[count];
            System.arraycopy(barCutT, 0, cut, 0, Math.min(barCutT.length, count));
            barCutT = cut;
            barNorm = new float[count];
            dust = new float[count * DUST_PER_BAR * DUST_STRIDE];
            for (int b = 0; b < DUST_BUCKETS; b++) dustBucketPts[b] = new float[count * DUST_PER_BAR * 2];
            for (int i = 0; i < count; i++) initBarDust(i);
        }
        byte minBar = Byte.MAX_VALUE, maxBar = Byte.MIN_VALUE;
        if (waveformData != null && waveformData.length > 0) {
            for (byte b : waveformData) {
                minBar = (byte) Math.min(minBar, b);
                maxBar = (byte) Math.max(maxBar, b);
            }
        } else {
            minBar = 0;
            maxBar = 1;
        }
        for (int i = 0; i < count; i++) {
            final float fc = (i + 0.5f) / count;
            final byte bar = waveformData == null || waveformData.length == 0 ? 0 : waveformData[Math.min(waveformData.length - 1, (int) (fc * waveformData.length))];
            barNorm[i] = clamp01(ilerp(bar, minBar, maxBar));
            if (barsBuiltCount != count) {
                barCutT[i] = fc < left || fc > right ? 1f : 0f;
            }
        }
        barsBuiltCount = count;
        barsBuiltFor = waveformData;
    }

    private static int handleColorFor(int accent) {
        // #229AF0 → #1188DE: the same accent, one step deeper
        return android.graphics.Color.argb(0xFF,
            Math.max(0, android.graphics.Color.red(accent) - 17),
            Math.max(0, android.graphics.Color.green(accent) - 18),
            Math.max(0, android.graphics.Color.blue(accent) - 18));
    }

    private void drawInNew(Canvas canvas, RectF rect, float progress) {
        if (vacuumDone) {
            return;
        }
        if (vacuumBitmap != null) {
            drawVacuum(canvas);
            return;
        }
        final int accent = accentColor();
        final int handleColor = handleColorFor(accent);
        final int barColor = androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFFFFFFFF, 0.46f);
        trimT.set(trimming);
        final float press = playPressT.set(playPressed);
        final float handlePress = handlePressT.set(trimming);
        progress = clamp01(progress);

        final float capH = Math.min(rect.height(), dp(32));
        capRect.set(rect.left, rect.centerY() - capH / 2f, rect.right, rect.centerY() + capH / 2f);
        final float cy = capRect.centerY();
        // the recording circle stretches into the track: round at first, radius 9 once settled
        final float r = lerp(capH / 2f, Math.min(dp(9), capH / 2f), clamp01((progress - 0.4f) / 0.6f));
        final float contentAlpha = clamp01((progress - 0.35f) / 0.65f) * newContentAlpha;

        final float hw = dp(HANDLE_W);
        waveA = capRect.left + hw + dp(WAVE_PAD);
        waveB = capRect.right - hw - dp(WAVE_PAD);
        final float span = Math.max(1, waveB - waveA);
        final float lx = waveA + span * left - dp(WAVE_PAD);
        final float rx = waveA + span * right + dp(WAVE_PAD);
        selLeftX = lx;
        selRightX = rx;
        trimWindowCenterX = (lx + rx) / 2f;
        trimWindowTop = capRect.top;
        final float selL = lx - hw, selR = rx + hw;

        // only the kept range has a background; the cut range shows the island through
        capPaint.setColor(Theme.multAlpha(accent, newContentAlpha));
        tmpRect.set(selL, capRect.top, selR, capRect.bottom);
        canvas.drawRoundRect(tmpRect, r, r, capPaint);
        if (contentAlpha <= 0) {
            lastFrameMs = 0;
            return;
        }

        final long now = android.os.SystemClock.uptimeMillis();
        final float dt = lastFrameMs == 0 ? 16 : Math.min(64, now - lastFrameMs);
        lastFrameMs = now;
        final float time = (now % 3_600_000L) / 1000f;
        final float step = dt / DISSOLVE_MS;

        final int count = Math.max(12, (int) (span / dp(BAR_PITCH)));
        ensureBars(count);
        final float pitch = span / count;
        final float barW = Math.min(dp(2), pitch * 0.5f);
        final float minH = dp(2), maxH = dp(13);
        final float played = currentProgressFraction();
        final float playedVisible = playedT.set(isPlaying() || wasPlaying || progressPressed ? 1f : 0f);

        // duration chip geometry first ([VOICE-PILL-OVER] the chip is drawn over the bars, nothing is cut out)
        final float textW = text.getCurrentWidth();
        final float fullPillW = dp(8 + 12 + 4 + 9) + textW;
        final float durationShown = pillDurationT.set(fullPillW <= (rx - lx) - dp(8));
        final float pillW = lerp(dp(24), fullPillW, durationShown);
        final float pillH = dp(22);
        pillRect.set(trimWindowCenterX - pillW / 2f, cy - pillH / 2f, trimWindowCenterX + pillW / 2f, cy + pillH / 2f);

        boolean animating = false, anyCut = false;

        // 1. bars: steady ones inside the kept range; leaving bars shrink + fade, returning bars
        //    grow from the centre with a small overshoot while their colour warms from dark to bar colour
        canvas.save();
        // [VOICE-PILL-OVER] no cut-out under the chip any more (was a clip-out of the pill + 3 dp: a ring of bare track
        // around it): the bars run across the whole track and the opaque chip is simply drawn on top of them
        final float stepOut = dt / DISSOLVE_MS, stepIn = dt / REFORM_MS;
        for (int i = 0; i < count; i++) {
            final float fc = (i + 0.5f) / count;
            final float target = fc < left || fc > right ? 1f : 0f;
            final float was = barCutT[i];
            float t = was;
            if (t != target) {
                t = target > t ? Math.min(target, t + stepOut) : Math.max(target, t - stepIn);
                barCutT[i] = t;
                animating = true;
            }
            if (target > 0) anyCut = true;
            if (was <= 0f && t > 0f) {
                initBarDust(i);
                if (target > 0) {
                    // [DICTATION] the cut bar turns into stardust: grains fill the bar's own column (its height), so for
                    // a moment the cut waveform reads as dust, then it floats up / outward and fades
                    final float bh = lerp(minH, maxH, barNorm[i]);
                    final float bxc = waveA + i * pitch + pitch / 2f;
                    final float outDir = fc < (left + right) / 2f ? -1f : 1f;
                    final int n = Math.round(16 + 44 * barNorm[i]);
                    trimDust.setDark(isDarkTheme());
                    trimDust.tones = Stardust.tonesOf(accent, isDarkTheme()); // [DUST-THEME] the recorded area's own colour, not the stock blue
                    for (int q = 0; q < n; q++) {
                        final float ry = trimDust.rand() - .5f;
                        final float px = bxc + (trimDust.rand() - .5f) * pitch * 1.1f;
                        final float py = cy + ry * bh * 1.05f;
                        final float sp = (.3f + trimDust.rand()) * dp(13);
                        trimDust.spawn(px, py, outDir * sp * (.4f + trimDust.rand() * .8f), -dp(5) - trimDust.rand() * dp(17) + ry * dp(8),
                            .55f + trimDust.rand() * .45f, trimDust.rand() * .05f);
                    }
                }
            }
            if (t >= 1f) continue;
            final float h = lerp(minH, maxH, barNorm[i]);
            final float x = waveA + i * pitch + (pitch - barW) / 2f;
            final int baseColor = fc <= played && !(fc < left) ? androidx.core.graphics.ColorUtils.blendARGB(barColor, 0xFFFFFFFF, playedVisible) : barColor;
            float hs, a;
            int color;
            if (target > 0) {
                final float te = CubicBezierInterpolator.EASE_OUT.getInterpolation(t);
                hs = lerp(1f, 0.55f, te);
                a = (1f - te) * (1f - te); // the stardust takes over at once
                color = baseColor;
            } else {
                final float f = 1f - t;
                final float g = f - 1f;
                hs = Math.max(0f, 1f + 2.4f * g * g * g + 1.4f * g * g); // back-out, ~8% overshoot
                a = clamp01(f * 2.5f);
                color = baseColor; // [DICTATION] no dark warm-up: inside the kept range only the bar colour ever appears
            }
            if (a <= 0f || hs <= 0f) continue;
            final float hh = Math.max(barW, h * hs);
            barPaint.setColor(Theme.multAlpha(color, a * contentAlpha));
            tmpRect.set(x, cy - hh / 2f, x + barW, cy + hh / 2f);
            canvas.drawRoundRect(tmpRect, barW / 2f, barW / 2f, barPaint);
        }
        canvas.restore();

        // 2. the cut range: spoiler-like dust. Each particle wanders with a smooth random walk around
        //    a home point that follows the original bar, lives 0.7–2s, fades in/out and respawns.
        final float dtSec = dt / 1000f;
        final float damp = (float) Math.pow(0.2, dtSec);
        final float acc = dp(70), spring = 3.2f, vmax = dp(9);
        final float yLimit = capH / 2f - dp(1.2f);
        final float dot = dp(1.7f);
        for (int b = 0; b < DUST_BUCKETS; b++) dustBucketN[b] = 0;
        dustPaint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < count; i++) {
            final float t = barCutT[i];
            if (t <= 0f) continue;
            final float fc = (i + 0.5f) / count;
            final boolean forming = !(fc < left || fc > right);
            final float h = lerp(minH, maxH, barNorm[i]);
            final float bx = waveA + i * pitch + pitch / 2f;
            final float dist = fc < (left + right) / 2f ? selL - bx : bx - selR;
            final float d = clamp01(dist / dp(52));
            final int active = Math.max(3, Math.min(DUST_PER_BAR, Math.round(5 + barNorm[i] * 13 * (1f - 0.35f * d)))); // [DICTATION] ~1.8× denser: the cut waveform's columns read clearly
            final float k = forming ? CubicBezierInterpolator.EASE_BOTH.getInterpolation(t) : CubicBezierInterpolator.EASE_OUT.getInterpolation(t);
            final boolean steady = t >= 1f;
            for (int j = 0; j < active; j++) {
                final int o = (i * DUST_PER_BAR + j) * DUST_STRIDE;
                final float[] p = dust;
                p[o + 4] += dtSec;
                if (p[o + 4] >= p[o + 5]) {
                    respawnDust(o, d, h, barW);
                }
                p[o + 2] += ((nextRand() - 0.5f) * acc + (p[o + 6] - p[o]) * spring) * dtSec;
                p[o + 3] += ((nextRand() - 0.5f) * acc + (p[o + 7] - p[o + 1]) * spring) * dtSec;
                p[o + 2] = clamp(p[o + 2] * damp, vmax, -vmax);
                p[o + 3] = clamp(p[o + 3] * damp, vmax, -vmax);
                p[o] += p[o + 2] * dtSec;
                p[o + 1] = clamp(p[o + 1] + p[o + 3] * dtSec, yLimit, -yLimit);
                final float env = (float) Math.sin(Math.PI * clamp01(p[o + 4] / p[o + 5]));
                final float dustA = p[o + 8] * env;
                final float px = lerp(bx, bx + p[o], k);
                final float py = lerp(cy + p[o + 9] * h, cy + p[o + 1], k);
                if (steady) {
                    final float aa = dustA * contentAlpha;
                    if (aa < 0.02f) continue;
                    final int bucket = Math.min(DUST_BUCKETS - 1, (int) (aa * DUST_BUCKETS / 0.6f));
                    final int n = dustBucketN[bucket];
                    dustBucketPts[bucket][n] = px;
                    dustBucketPts[bucket][n + 1] = py;
                    dustBucketN[bucket] = n + 2;
                } else {
                    // [DICTATION] leaving: the stardust replaces the breaking-apart dots; returning: the bar regrows by itself
                    // (its dark re-forming dots flashed inside the kept range on fast drags)
                    continue;
                }
            }
        }
        // steady dust lives only in the cut region
        canvas.save();
        canvas.clipRect(capRect);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            canvas.clipOutRect(selL + dp(2), capRect.top, selR - dp(2), capRect.bottom);
        } else {
            canvas.clipRect(selL + dp(2), capRect.top, selR - dp(2), capRect.bottom, android.graphics.Region.Op.DIFFERENCE);
        }
        final boolean darkPollen = isDarkTheme(); // [DICTATION] Dark: luminous blue / violet pollen (dark dots vanished)
        for (int b = 0; b < DUST_BUCKETS; b++) {
            if (dustBucketN[b] == 0) continue;
            final float ba = (b + 0.5f) / DUST_BUCKETS * 0.6f;
            if (darkPollen) {
                // [DUST-PLAIN-BLUE] Night (as in Anim): the steady cut-range pollen = plain solid grains in the area's tones
                // (no glow, no near-white core); the same buckets / alphas / grain size as the old core
                final int[] tn = Stardust.tonesOf(accent, true); // [DUST-THEME]
                dustPaint.setColor(Theme.multAlpha(tn[b % tn.length], Math.min(1f, ba * 1.6f)));
                dustPaint.setStrokeWidth(dot * 0.8f);
            } else {
                                // one look with the stardust: fine (≈1 dp) accent-blue grains, the brightest bucket a lighter-blue glint
                final int[] tn = Stardust.tonesOf(accent, false); // [DUST-THEME] the area's colour (was the stock blues)
                final int c = b >= DUST_BUCKETS - 2 ? tn[6] : (b & 1) == 0 ? tn[1] : tn[3];
                dustPaint.setColor(Theme.multAlpha(c, Math.min(1f, ba * 1.6f)));
                dustPaint.setStrokeWidth(Math.max(1f, dp(1)));
            }
            canvas.drawPoints(dustBucketPts[b], 0, dustBucketN[b], dustPaint);
        }
        canvas.restore();

        // [DICTATION] trim stardust (over the strip; floats a little above it)
        // only outside the kept range: the handle edge clips the dust every frame, however fast it moves
        canvas.save();
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            canvas.clipOutRect(selL, capRect.top - dp(40), selR, capRect.bottom + dp(40));
        } else {
            canvas.clipRect(selL, capRect.top - dp(40), selR, capRect.bottom + dp(40), android.graphics.Region.Op.DIFFERENCE);
        }
        if (trimDust.draw(canvas, contentAlpha)) animating = true;
        canvas.restore();

        // 3. handles: deeper accent, outer corners follow the 9dp rounding, white grip
        for (int k = 0; k < 2; k++) {
            final float hl = k == 0 ? selL : rx;
            final float hr = hl + hw;
            for (int c = 0; c < 8; c++) handleRadii[c] = 0;
            if (k == 0) {
                handleRadii[0] = handleRadii[1] = handleRadii[6] = handleRadii[7] = r;
            } else {
                handleRadii[2] = handleRadii[3] = handleRadii[4] = handleRadii[5] = r;
            }
            handlePath.rewind();
            tmpRect.set(hl, capRect.top, hr, capRect.bottom);
            handlePath.addRoundRect(tmpRect, handleRadii, Path.Direction.CW);
            capPaint.setColor(Theme.multAlpha(handleColor, contentAlpha));
            canvas.drawPath(handlePath, capPaint);
            final boolean active = trimming && activeHandle == k;
            final float gh = dp(10) * (active ? lerp(1f, 1.2f, handlePress) : 1f);
            capPaint.setColor(Theme.multAlpha(0xFFFFFFFF, 0.8f * contentAlpha));
            tmpRect.set((hl + hr) / 2f - dp(0.8f), cy - gh / 2f, (hl + hr) / 2f + dp(0.8f), cy + gh / 2f);
            canvas.drawRoundRect(tmpRect, dp(1), dp(1), capPaint);
        }

        // 4. glass duration chip: ▶ + duration (elapsed while playing)
        // [DICTATION] the chip stays centred inside the kept segment; when the segment gets too narrow even for the
        // icon-only chip, it quickly shrinks + fades in place (and grows back) — never repositioned outside
        final float fit = chipFitT.set((rx - lx) >= dp(24) + dp(6));
        if (fit <= 0.01f) {
            if (newStyleDelegate != null && (trimT.get() > 0 || trimming)) newStyleDelegate.onTrimStateInvalidated();
            if (animating || anyCut) postInvalidateOnAnimation(); else lastFrameMs = 0;
            return;
        }
        final float chipA = contentAlpha * fit;
        final float ps = (1f - 0.06f * press) * lerp(.5f, 1f, fit);
        canvas.save();
        canvas.scale(ps, ps, pillRect.centerX(), pillRect.centerY());
        // [DICTATION] liquid-glass drop: a light translucent tint (a touch lighter than the capsule — the bars are cut out
        // under it). No rim, no shadow, no inner gradient.
        // [VOICE-PILL-DARK] the trim handles' own deeper accent (solid, like the handles; no rim) instead of a white 0.22
        // tint that lightened the track: the white ▶ / duration rise from ≈ 2.4:1 to ≈ 3.7:1 on the default accent
        capPaint.setColor(Theme.multAlpha(handleColor, chipA));
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, capPaint);
        final int sz = dp(12);
        canvas.save();
        canvas.translate(lerp(pillRect.centerX() - sz / 2f, pillRect.left + dp(7), durationShown), cy);
        playPauseDrawable.setColor(0xFFFFFFFF);
        playPauseDrawable.setBounds(0, -sz / 2, sz, sz / 2);
        playPauseDrawable.setAlpha((int) (0xFF * chipA));
        if (playPauseDrawable.getProgress() <= 0f && !isPlaying()) {
            // [PLAY-ONE-SHAPE] user 11-24: the drawable's ▶ is two mirrored halves — their seam left a one-pixel step on the
            // edge; at rest it's one rounded triangle (same box and optical offset), the play ↔ pause morph unchanged
            if (playShape == null) {
                playShape = new Path();
                final float w = dpf(9.6f), h = dpf(11f), x0 = sz / 2f - w / 2f + dpf(1);
                playShape.moveTo(x0, -h / 2f);
                playShape.lineTo(x0 + w, 0);
                playShape.lineTo(x0, h / 2f);
                playShape.close();
                playShapePaint.setPathEffect(new android.graphics.CornerPathEffect(dpf(1.6f)));
            }
            playShapePaint.setColor(0xFFFFFFFF);
            playShapePaint.setAlpha((int) (0xFF * chipA));
            canvas.drawPath(playShape, playShapePaint);
        } else {
            playPauseDrawable.draw(canvas);
        }
        canvas.restore();
        if (durationShown > 0) {
            text.setTextColor(0xFFFFFFFF);
            text.setAlpha((int) (0xFF * chipA * durationShown));
            canvas.save();
            canvas.translate(pillRect.left + dp(8 + 12 + 4), cy - dp(1));
            text.setBounds(-1, -1, 1, 1);
            text.draw(canvas);
            canvas.restore();
        }
        canvas.restore();

        if (newStyleDelegate != null && (trimT.get() > 0 || trimming)) {
            newStyleDelegate.onTrimStateInvalidated();
        }
        if (animating || anyCut) {
            postInvalidateOnAnimation();
        } else {
            lastFrameMs = 0;
        }
    }

    /** Centre x of the handle being dragged (or last dragged), in this view's coordinates. */
    public float getTrimHandleX() {
        final float hw = dp(HANDLE_W);
        return activeHandle == 1 ? selRightX + hw / 2f : selLeftX - hw / 2f;
    }

    // ---------------------------------------------------------------------------------------
    // Delete: everything breaks into pieces and is sucked into the trash can
    // ---------------------------------------------------------------------------------------

    public interface VacuumCallback {
        /** 0..1 share of the pieces that already reached the trash. */
        void onProgress(float arrived);
        void onDone();
    }

    private Bitmap vacuumBitmap;
    private int vacuumCount;
    private long vacuumStart;
    private VacuumCallback vacuumCallback;
    private boolean vacuumDone;
    private final Paint vacuumPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    /** [VOICE-TRASH] the bin's opening moves with its tilt: shift where the dust lands (px, this view's coordinates) */
    public void setVacuumTargetOffset(float dx, float dy) {
        vacDust.suckDx = dx;
        vacDust.suckDy = dy;
        invalidate();
    }

    public boolean isVacuuming() {
        return vacuumBitmap != null;
    }

    /** Break the whole preview into pieces flying into (tx, ty), given in this view's coordinates. */
    public void startVacuum(float tx, float ty, VacuumCallback callback) {
        if (vacuumBitmap != null || vacuumDone) return;
        final int w = getWidth(), h = getHeight();
        if (!newStyle || w <= 0 || h <= 0) {
            if (callback != null) callback.onDone();
            return;
        }
        setPlaying(false);
        trimming = false;
        playPressed = false;
        final Bitmap bitmap;
        try {
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        } catch (Throwable e) {
            if (callback != null) callback.onDone();
            return;
        }
        fullRect.set(0, 0, w, h);
        drawInNew(new Canvas(bitmap), fullRect, 1.0f);
        final int[] px = new int[w * h];
        bitmap.getPixels(px, 0, w, 0, 0, w, h);
        dustDark = isDarkTheme();
        dustFromLeft = tx < w / 2f; // the front starts at the trash
        // [DICTATION] stardust from the strip's own pixels, weighted to the WAVEFORM: the bright bars get the dense dust,
        // the blue capsule only a sparse veil — so the waveform's shape is what visibly crumbles
        final int step = Math.max(1, Math.round(AndroidUtilities.density * 0.75f));
        int candBar = 0, candBg = 0;
        for (int yy = 0; yy < h; yy += step) for (int xx = 0; xx < w; xx += step) {
            final int c = px[yy * w + xx];
            if ((c >>> 24) <= 60) continue;
            if (isBarPixel(c)) candBar++; else candBg++;
        }
        final float keepBar = candBar > 1100 ? 1100f / candBar : 1f;
        final float keepBg = candBg > 0 ? Math.min(1f, 360f / candBg) : 0f;
        vacDust.clear();
        vacDust.suckDx = vacDust.suckDy = 0;
        vacDust.setDark(dustDark);
        vacDust.tones = Stardust.tonesOf(accentColor(), dustDark); // [DUST-THEME]
        final float out = dustFromLeft ? 1f : -1f;
        final float dpx = AndroidUtilities.density;
        int n = 0, k = 0;
        for (int yy = 0; yy < h; yy += step) {
            for (int xx = 0; xx < w; xx += step) {
                final int c = px[yy * w + xx];
                if ((c >>> 24) <= 60) continue;
                k++;
                if (hash01(k * 7 + 3) > (isBarPixel(c) ? keepBar : keepBg)) continue;
                final float fx = dustFromLeft ? xx / (float) w : 1f - xx / (float) w;
                final float delay = (fx * 0.42f + hash01(k * 7 + 13) * 0.04f) * DUST_MS / 1000f; // born as the front passes
                final float r1 = hash01(k * 7 + 11), r2 = hash01(k * 7 + 12);
                // [DICTATION] deletion: every grain is pulled INTO the trash along a curve (it floats up first)
                final float sx0 = xx + (r1 - .5f) * step, sy0 = yy + (r2 - .5f) * step;
                final float cx0 = sx0 + (tx - sx0) * (.25f + .25f * r1), cy0 = Math.min(sy0, ty) - (3f + 9f * hash01(k * 7 + 14)) * dpx; // a low arc: stays inside the island
                vacDust.spawnSuck(sx0, sy0, cx0, cy0, tx + (r2 - .5f) * 4f * dpx, ty + (r1 - .5f) * 4f * dpx,
                    (0.45f + 0.2f * hash01(k * 7 + 15)) * (0.8f + 0.3f * fx), delay); // all in by ~1.07 s
                n++;
            }
        }
        vacuumBitmap = bitmap;
        vacuumCount = n;
        vacuumCallback = callback;
        vacuumStart = android.os.SystemClock.uptimeMillis();
        invalidate();
    }

    // ---------------------------------------------------------------- [DICTATION] blue dust (replaces the vacuum)
    // The discarded preview crumbles into fine, iridescent, sparkling stardust (see Stardust): a dissolve front sweeps
    // from the trash side across the strip; behind it the waveform's pixels (dense) and the capsule's (sparse) become
    // sub-dp…1.5 dp grains that float up / outward and fade. ~760 ms front, ≤ ~2000 grains.
    private static final float DUST_MS = 760f;
    private boolean dustFromLeft;

    private void drawVacuum(Canvas canvas) {
        final float t = (android.os.SystemClock.uptimeMillis() - vacuumStart) / DUST_MS;
        final int w = vacuumBitmap.getWidth();
        // the dissolve front: crosses the strip in the first 45 %
        final float frontK = clamp01(t / 0.45f);
        final float fe = 1f - (1f - frontK) * (1f - frontK);
        final float front = dustFromLeft ? fe * w : (1f - fe) * w;
        // the still-intact part of the strip, with a soft 6 dp crumbling edge
        canvas.save();
        if (dustFromLeft) canvas.clipRect(front, 0, w, getHeight()); else canvas.clipRect(0, 0, front, getHeight());
        vacuumPaint.setAlpha(0xFF);
        canvas.drawBitmap(vacuumBitmap, 0, 0, vacuumPaint);
        canvas.restore();

        vacDust.draw(canvas, 1f);
        final int dead = vacuumCount - Math.min(vacuumCount, vacDust.aliveCount());
        final float arrivedShare = vacuumCount == 0 ? 1f : (float) dead / vacuumCount;
        final VacuumCallback cb = vacuumCallback;
        if (cb != null) cb.onProgress(arrivedShare);
        if (t > 1.0f && !vacDust.isAlive() || t > 1.6f) {
            vacDust.clear();
            vacuumBitmap.recycle();
            vacuumBitmap = null;
                vacuumCallback = null;
            vacuumDone = true;
            if (cb != null) {
                AndroidUtilities.runOnUIThread(cb::onDone);
            }
        } else {
            postInvalidateOnAnimation();
        }
    }

    private boolean dustDark;

    /** A waveform bar pixel (bars are the accent blended 46 % to white: clearly brighter than the capsule). */
    private boolean isBarPixel(int c) {
        final int acc = accentColor();
        final int lc = (android.graphics.Color.red(c) * 3 + android.graphics.Color.green(c) * 6 + android.graphics.Color.blue(c)) / 10;
        final int la = (android.graphics.Color.red(acc) * 3 + android.graphics.Color.green(acc) * 6 + android.graphics.Color.blue(acc)) / 10;
        return lc > la + 40;
    }

    private static float dpf(float v) {
        return AndroidUtilities.dpf2(v);
    }

    private float downX, downY;
    private boolean trackPressed, scrubbing;
    private int activeHandle = -1; // 0 = left, 1 = right
    private float handleGrabOffset;
    private boolean trimWasPlaying;

    private boolean dispatchTouchEventNew(MotionEvent e) {
        final int action = e.getActionMasked();
        final float x = e.getX(), y = e.getY();
        if (vacuumBitmap != null || vacuumDone) {
            return action == MotionEvent.ACTION_DOWN ? false : trackPressed;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            if (y < capRect.top - dp(10) || y > capRect.bottom + dp(10) || x < capRect.left - dp(8) || x > capRect.right + dp(8)) {
                return false;
            }
            downX = x;
            downY = y;
            scrubbing = false;
            activeHandle = -1;
            final float hw = dp(HANDLE_W);
            final float leftHandleCx = selLeftX - hw / 2f, rightHandleCx = selRightX + hw / 2f;
            final float dl = Math.abs(x - leftHandleCx), dr = Math.abs(x - rightHandleCx);
            final float grab = dp(22);
            if (Math.min(dl, dr) < grab && !pillRect.contains(x, y)) {
                activeHandle = dl <= dr ? 0 : 1;
                handleGrabOffset = x - (activeHandle == 0 ? selLeftX : selRightX);
                trimming = true;
                trimWasPlaying = isPlaying();
                setPlaying(false);
                if (newStyleDelegate != null) newStyleDelegate.onTrimmingChanged(true);
                try {
                    performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP, android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                } catch (Exception ignore) {}
            } else {
                playPressed = true;
            }
            trackPressed = true;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            invalidate();
            return true;
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (!trackPressed) return false;
            final float span = Math.max(1, waveB - waveA);
            if (trimming) {
                final float minGap = Math.max(1.0f / Math.max(1, duration), (float) dp(40) / span);
                final float edge = x - handleGrabOffset;
                if (activeHandle == 0) {
                    left = clamp((edge + dp(WAVE_PAD) - waveA) / span, right - minGap, 0);
                } else {
                    right = clamp((edge - dp(WAVE_PAD) - waveA) / span, 1, left + minGap);
                }
                updateNewText(true);
                invalidate();
            } else {
                final float slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (!scrubbing && Math.abs(x - downX) > slop) {
                    playPressed = false;
                    scrubbing = true;
                    progressPressed = true;
                    progressPressedWasPlaying = isPlaying();
                    if (player != null) player.setPlayWhenReady(false);
                }
                if (scrubbing) {
                    holdProgress = clamp((x - waveA) / span, right, left);
                    if (player != null && player.getDuration() > 0) {
                        player.seekTo((long) (holdProgress * player.getDuration()));
                    }
                    wasPlaying = true;
                    invalidate();
                }
            }
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (!trackPressed) return false;
            if (trimming) {
                trimming = false;
                if (player != null && player.getDuration() > 0) {
                    player.seekTo((long) (left * player.getDuration()));
                }
                if (trimWasPlaying) setPlaying(true);
                if (newStyleDelegate != null) newStyleDelegate.onTrimmingChanged(false);
            } else if (scrubbing) {
                progressPressed = false;
                if (progressPressedWasPlaying && player != null) {
                    player.setPlayWhenReady(true);
                    AndroidUtilities.cancelRunOnUIThread(progressUpdate);
                    AndroidUtilities.runOnUIThread(progressUpdate, 16);
                }
            } else if (action == MotionEvent.ACTION_UP) {
                setPlaying(!isPlaying());
            }
            updateNewText(true);
            trackPressed = false;
            scrubbing = false;
            playPressed = false;
            invalidate();
            return true;
        }
        return trackPressed;
    }
}
