package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ImageSpan;
import android.util.StateSet;
import android.view.MotionEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.math.MathUtils;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatMessageCell;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Objects;

import tw.nekomimi.nekogram.helpers.WhisperHelper;

public class TranscribeButton {

    private final static int[] pressedState = new int[]{android.R.attr.state_enabled, android.R.attr.state_pressed};

    private int backgroundColor, color, iconColor, rippleColor;
    private float backgroundBack;
    private Paint backgroundPaint, strokePaint;
    private Path progressClipPath;

    private boolean drawLock;
    private final AnimatedFloat animatedDrawLock;

    private boolean loading;
    private final AnimatedFloat loadingFloat;

    private int inIconDrawableAlpha;
    private RLottieDrawable inIconDrawable;
    private int outIconDrawableAlpha;
    private RLottieDrawable outIconDrawable;

    private Drawable selectorDrawable;
    private ChatMessageCell parent;
    private SeekBarWaveform seekBar;

    private long start;
    private Rect bounds, pressBounds;
    private boolean clickedToOpen = false;

    private boolean premium;
    private boolean isOpen, shouldBeOpen;

    public TranscribeButton(ChatMessageCell parent, SeekBarWaveform seekBar) {
        start = SystemClock.elapsedRealtime();
        this.parent = parent;
        this.seekBar = seekBar;
        this.bounds = new Rect(0, 0, dp(30), dp(30));
        this.pressBounds = new Rect(this.bounds);
        this.pressBounds.inset(dp(8), dp(8));

        outIconDrawable = new RLottieDrawable(R.raw.transcribe_out, dp(26), dp(26));
        outIconDrawable.setCurrentFrame(0);
        outIconDrawable.setCallback(parent);
        outIconDrawable.setOnFinishCallback(() -> {
            outIconDrawable.stop();
            inIconDrawable.stop();
            isOpen = shouldBeOpen = true;
            inIconDrawable.setCurrentFrame(0);
        }, 19);
        outIconDrawable.setAllowDecodeSingleFrame(true);

        inIconDrawable = new RLottieDrawable(R.raw.transcribe_in, dp(26), dp(26));
        inIconDrawable.setCurrentFrame(0);
        inIconDrawable.setCallback(parent);
        inIconDrawable.setMasterParent(parent);
        inIconDrawable.setOnFinishCallback(() -> {
            inIconDrawable.stop();
            outIconDrawable.stop();
            isOpen = shouldBeOpen = false;
            outIconDrawable.setCurrentFrame(0);
        }, 19);
        inIconDrawable.setAllowDecodeSingleFrame(true);

        this.isOpen = false;
        this.shouldBeOpen = false;
        premium = parent.getMessageObject() != null && UserConfig.getInstance(parent.getMessageObject().currentAccount).isPremium();

        loadingFloat = new AnimatedFloat(parent, 250, CubicBezierInterpolator.EASE_OUT_QUINT);
        animatedDrawLock = new AnimatedFloat(parent, 250, CubicBezierInterpolator.EASE_OUT_QUINT);
    }

    public void setLock(boolean drawLock, boolean animated) {
        if (this.drawLock != drawLock && parent != null) {
            parent.invalidate();
        }
        this.drawLock = drawLock;
        if (!animated) {
            animatedDrawLock.set(drawLock, true);
        }
    }

    public void setLoading(boolean loading, boolean animated) {
        this.loading = loading;
        seekBar.setLoading(loading);
        if (!animated) {
            loadingFloat.set(this.loading, true);
        } else {
            if (loadingFloat.get() <= 0f) {
                start = SystemClock.elapsedRealtime();
            }
        }
        if (parent != null) {
            parent.invalidate();
        }
    }

    protected void onOpen() {}

    public void setOpen(boolean open, boolean animated) {
        if (!shouldBeOpen && open && clickedToOpen) {
            clickedToOpen = false;
            onOpen();
        }
        boolean wasShouldBeOpen = shouldBeOpen;
        shouldBeOpen = open;
        if (animated) {
            if (open && !wasShouldBeOpen) {
                isOpen = false;
                inIconDrawable.setCurrentFrame(0);
                outIconDrawable.setCurrentFrame(0);
                outIconDrawable.start();
            } else if (!open && wasShouldBeOpen) {
                isOpen = true;
                outIconDrawable.setCurrentFrame(0);
                inIconDrawable.setCurrentFrame(0);
                inIconDrawable.start();
            }
        } else {
            isOpen = open;
            inIconDrawable.stop();
            outIconDrawable.stop();
            inIconDrawable.setCurrentFrame(0);
            outIconDrawable.setCurrentFrame(0);
        }
        if (parent != null) {
            parent.invalidate();
        }
    }

    private boolean pressed = false;
    private long pressId = 0;
    public boolean onTouch(int action, float x, float y) {
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (pressed && action == MotionEvent.ACTION_UP) {
                onTap();
                return true;
            }
            pressed = false;
            return false;
        }
        if (!pressBounds.contains((int) x, (int) y)) {
            return false;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            pressed = true;
        }
        if (pressed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && selectorDrawable instanceof RippleDrawable) {
            selectorDrawable.setHotspot(x, y);
            selectorDrawable.setState(pressedState);
            parent.invalidate();
        }
        return true;
    }

    public void onTap() {
        if (parent == null) {
            return;
        }
        clickedToOpen = false;
        final MessageObject messageObject = parent.getMessageObject();
        if (shouldBeOpen && messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.voiceTranscriptionExpanded
            && messageObject.transcriptionPreviewable && messageObject.canTranscriptionPreview()) {
            // expanded → half: the first lines with "Show transcript", the button stays open
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && selectorDrawable instanceof RippleDrawable) {
                selectorDrawable.setState(StateSet.NOTHING);
                parent.invalidate();
            }
            pressed = false;
            collapseToPreview(messageObject);
            return;
        }
        boolean processClick, toOpen = !shouldBeOpen;
        if (!shouldBeOpen) {
            processClick = !loading;
            if ((premium || canTranscribeTrial(parent.getMessageObject()) || useLocal(parent.getMessageObject())) && parent.getMessageObject().isSent()) {
                setLoading(true, true);
            }
        } else {
            processClick = true;
            setOpen(false, true);
            setLoading(false, true);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && selectorDrawable instanceof RippleDrawable) {
            selectorDrawable.setState(StateSet.NOTHING);
            parent.invalidate();
        }
        pressed = false;
        if (processClick) {
            if (!premium && toOpen) {
                if (canTranscribeTrial(parent.getMessageObject()) || useLocal(parent.getMessageObject()) || parent.getMessageObject() != null && parent.getMessageObject().messageOwner != null && !TextUtils.isEmpty(parent.getMessageObject().messageOwner.voiceTranscription)) {
                    transcribePressed(parent.getMessageObject(), toOpen, parent.getDelegate());
                } else {
                    if (parent.getDelegate() != null) {
                        if (MessagesController.getInstance(parent.currentAccount).transcribeAudioTrialWeeklyNumber > 0) {
                            parent.getDelegate().needShowPremiumBulletin(3);
                        } else {
                            parent.getDelegate().needShowPremiumBulletin(0);
                        }
                    }
                }
            } else {
                if (toOpen) {
                    clickedToOpen = true;
                }
                transcribePressed(parent.getMessageObject(), toOpen, parent.getDelegate());
            }
        }
    }

    public void drawGradientBackground(Canvas canvas, Rect bounds, float alpha) {

    }

    private float backgroundStrength = 0.156f;

    /** How strong the pill's fill is against its icon colour. */
    public void setBackgroundStrength(float strength) {
        backgroundStrength = strength;
    }

    public void setColor(int color, int grayColor, boolean isOut, float bgBack) {
        boolean disabled = !premium;
//        if (disabled) {
//            color = ColorUtils.blendARGB(color, grayColor, isOut ? .6f : .8f);
//            color = ColorUtils.setAlphaComponent(color, (int) (Color.alpha(color) * .6f));
//        }
        boolean newColor = this.color != color;
        this.iconColor = this.color = color;
        this.backgroundColor = ColorUtils.setAlphaComponent(color, (int) (Color.alpha(color) * backgroundStrength));
        this.backgroundBack = bgBack;
        this.rippleColor = Theme.blendOver(this.backgroundColor, ColorUtils.setAlphaComponent(color, (int) (Color.alpha(color) * (Theme.isCurrentThemeDark() ? .3f : .2f))));
        if (backgroundPaint == null) {
            backgroundPaint = new Paint();
        }
        backgroundPaint.setColor(this.backgroundColor);
        backgroundPaint.setAlpha((int) (backgroundPaint.getAlpha() * (1f - bgBack)));
        if (newColor || selectorDrawable == null) {
            selectorDrawable = Theme.createSimpleSelectorRoundRectDrawable(dp(8), 0, this.rippleColor);
            selectorDrawable.setCallback(parent);
        }
        if (newColor) {
            inIconDrawable.beginApplyLayerColors();
            inIconDrawable.setLayerColor("Artboard Outlines", this.iconColor);
            inIconDrawable.commitApplyLayerColors();
            inIconDrawable.setAllowDecodeSingleFrame(true);
            inIconDrawable.updateCurrentFrame(0, false);
            inIconDrawable.setAlpha(inIconDrawableAlpha = (int) (Color.alpha(color)));
            outIconDrawable.beginApplyLayerColors();
            outIconDrawable.setLayerColor("Artboard Outlines", this.iconColor);
            outIconDrawable.commitApplyLayerColors();
            outIconDrawable.setAllowDecodeSingleFrame(true);
            outIconDrawable.updateCurrentFrame(0, false);
            outIconDrawable.setAlpha(outIconDrawableAlpha = (int) (Color.alpha(color)));
        }
        if (strokePaint == null) {
            strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
        }
        strokePaint.setColor(color);
    }

    private final FastOutSlowInInterpolator interpolator = new FastOutSlowInInterpolator();
    private Path boundsPath;
    private Path loadingPath;
    private int radius, diameter;

    private float a, b;
    public void setBounds(int x, int y, int w, int h, int r) {
        if (w != this.bounds.width() || h != this.bounds.height()) {
            a = (float) (Math.atan((w/2f-r) / (h/2f)) * 180f / Math.PI);
            b = (float) (Math.atan((w/2f) / (h/2f-r)) * 180f / Math.PI);
        }
        this.bounds.set(x, y, x + w, y + h);
        this.radius = Math.min(Math.min(w, h) / 2, r);
        this.diameter = this.radius * 2;
    }
    
    public int width() {
        return this.bounds.width();
    }

    public int height() {
        return this.bounds.height();
    }

    public void draw(Canvas canvas, float alpha) {
        this.pressBounds.set(this.bounds.left - dp(8), this.bounds.top - dp(8), this.bounds.right + dp(8), this.bounds.bottom + dp(8));
        if (boundsPath == null) {
            boundsPath = new Path();
        } else {
            boundsPath.rewind();
        }
        AndroidUtilities.rectTmp.set(this.bounds);
        boundsPath.addRoundRect(AndroidUtilities.rectTmp, this.radius, this.radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(boundsPath);
        if (backgroundBack * alpha > 0) {
            drawGradientBackground(canvas, this.bounds, backgroundBack * alpha);
        }
        if (backgroundPaint != null) {
            int wasAlpha = backgroundPaint.getAlpha();
            backgroundPaint.setAlpha((int) (wasAlpha * alpha));
            canvas.drawRect(this.bounds, backgroundPaint);
            backgroundPaint.setAlpha(wasAlpha);
        }
        if (selectorDrawable != null) {
            selectorDrawable.setBounds(bounds);
            selectorDrawable.draw(canvas);
        }
        canvas.restore();

        float loadingT = loadingFloat.set(loading ? 1f : 0f);
        if (loadingT > 0f) {
            float[] segments = getSegments((long) ((SystemClock.elapsedRealtime() - start) * .75f));

            if (progressClipPath == null) {
                progressClipPath = new Path();
            } else {
                progressClipPath.rewind();
            }
            float segmentLength = Math.max(40 * loadingT, segments[1] - segments[0]);
            float from = segments[0] + segmentLength * (1f - loadingT) * (loading ? 0f : 1f), to = from + segmentLength * loadingT;

            from = from % 360;
            to = to % 360;
            if (from < 0)
                from += 360;
            if (to < 0)
                to += 360;

            addLine(progressClipPath, bounds.centerX(), bounds.top, bounds.right - radius, bounds.top, from, to, 0, a);
            addCorner(progressClipPath, bounds.right, bounds.top, diameter, 1, from, to, a, b);
            addLine(progressClipPath, bounds.right, bounds.top + radius, bounds.right, bounds.bottom - radius, from, to, b, 180 - b);
            addCorner(progressClipPath, bounds.right, bounds.bottom, diameter, 2, from, to, 180 - b, 180 - a);
            addLine(progressClipPath, bounds.right - radius, bounds.bottom, bounds.left + radius, bounds.bottom, from, to, 180 - a, 180 + a);
            addCorner(progressClipPath, bounds.left, bounds.bottom, diameter, 3, from, to, 180 + a, 180 + b);
            addLine(progressClipPath, bounds.left, bounds.bottom - radius, bounds.left, bounds.top + radius, from, to, 180 + b, 360 - b);
            addCorner(progressClipPath, bounds.left, bounds.top, diameter, 4, from, to, 360 - b, 360 - a);
            addLine(progressClipPath, bounds.left + radius, bounds.top,  bounds.centerX(), bounds.top, from, to, 360 - a, 360);

            strokePaint.setStrokeWidth(dp(1.5f));
            int wasAlpha = strokePaint.getAlpha();
            strokePaint.setAlpha((int) (wasAlpha * alpha));
            canvas.drawPath(progressClipPath, strokePaint);
            strokePaint.setAlpha(wasAlpha);

            parent.invalidate();
        }

        canvas.save();
        canvas.translate(bounds.centerX() + dp(2 - 15), bounds.centerY() + dp(-1 - 12));
        canvas.saveLayerAlpha(0, 0, dp(26), dp(26), 0xFF, Canvas.ALL_SAVE_FLAG);
        if (isOpen) {
            inIconDrawable.setAlpha((int) (inIconDrawableAlpha * alpha));
            inIconDrawable.draw(canvas);
        } else {
            outIconDrawable.setAlpha((int) (outIconDrawableAlpha * alpha));
            outIconDrawable.draw(canvas);
        }
        drawLock(canvas);
        canvas.restore();
        canvas.restore();
    }

    private Paint clipLockPaint;
    private Paint lockPaint, lockStrokePaint;
    private float lockHandlePathDensity;
    private Path lockHandlePath;

    private void drawLock(Canvas canvas) {
        final float alpha = animatedDrawLock.set(drawLock && !isOpen && !loading);
        if (alpha <= 0) {
            return;
        }

        canvas.save();
        canvas.translate(dp(16 + 2), dp(10 + 2));
        if (clipLockPaint == null) {
            clipLockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            clipLockPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        }
        AndroidUtilities.rectTmp.set(0, -dp(.4f), dp(6.666f), dp(8.333f + .4f));
        canvas.scale(alpha, alpha, AndroidUtilities.rectTmp.centerX(), AndroidUtilities.rectTmp.centerY());
        canvas.drawRoundRect(AndroidUtilities.rectTmp, dp(2), dp(2), clipLockPaint);
        if (lockPaint == null) {
            lockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        }
        lockPaint.setColor(iconColor);
        lockPaint.setAlpha((int) (0xFF * alpha));
        AndroidUtilities.rectTmp.set(0, dp(3.33f), dp(6.666f), dp(3.33f + 5));
        canvas.drawRoundRect(AndroidUtilities.rectTmp, dp(1.33f), dp(1.33f), lockPaint);
        if (lockHandlePath == null || Math.abs(lockHandlePathDensity - AndroidUtilities.density) > 0.1f) {
            lockHandlePathDensity = AndroidUtilities.density;
            lockHandlePath = new Path();
            lockHandlePath.moveTo(dp(1.66f), dp(3.33f));
            lockHandlePath.lineTo(dp(1.66f), dp(2));
            AndroidUtilities.rectTmp.set(dp(1.66f), dp(0.33f), dp(1.66f + 3.33f), dp(0.33f + 3.33f));
            lockHandlePath.arcTo(AndroidUtilities.rectTmp, -180, 180, false);
            lockHandlePath.lineTo(dp(5), dp(3.33f));
        }
        if (lockStrokePaint == null) {
            lockStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            lockStrokePaint.setStyle(Paint.Style.STROKE);
        }
        lockStrokePaint.setStrokeWidth(dp(1));
        lockStrokePaint.setColor(iconColor);
        lockStrokePaint.setAlpha((int) (0xFF * alpha));
        canvas.drawPath(lockHandlePath, lockStrokePaint);
        canvas.restore();
    }

    private float[] segments;
    private float[] getSegments(long d) {
        if (segments == null) {
            segments = new float[2];
        }
        final long t = d % 5400L;
        segments[0] = 1520 * t / 5400f - 20;
        segments[1] = 1520 * t / 5400f;
        for (int i = 0; i < 4; ++i) {
            segments[1] += interpolator.getInterpolation((t - i * 1350) / 667f) * 250;
            segments[0] += interpolator.getInterpolation((t - (667 + i * 1350)) / 667f) * 250;
        }
        return segments;
    }

    private void addLine(
        Path path,
        int x1,
        int y1,
        int x2,
        int y2,
        float L, float R,
        float l, float r
    ) {
        if (x1 == x2 && y1 == y2) {
            return;
        }
        if (L > R) {
            addLine(path, x1, y1, x2, y2, (L - l) / (r - l), 1f);
            addLine(path, x1, y1, x2, y2, 0, (R - l) / (r - l));
        } else {
            addLine(path, x1, y1, x2, y2, Math.max(0, L - l) / (r - l), (Math.min(R, r) - l) / (r - l));
        }
    }

    private void addLine(
        Path path,
        int x1,
        int y1,
        int x2,
        int y2,
        float a,
        float b
    ) {
        if (x1 == x2 && y1 == y2) {
            return;
        }
        a = MathUtils.clamp(a, 0, 1);
        b = MathUtils.clamp(b, 0, 1);
        if (b - a <= 0) {
            return;
        }
        path.moveTo(
            AndroidUtilities.lerp(x1, x2, a),
            AndroidUtilities.lerp(y1, y2, a)
        );
        path.lineTo(
            AndroidUtilities.lerp(x1, x2, b),
            AndroidUtilities.lerp(y1, y2, b)
        );
    }

    private void addCorner(
        Path path,
        int x1,
        int y1,
        int d,
        int side,
        float L, float R,
        float l, float r
    ) {
        if (L > R) {
            addCorner(path, x1, y1, d, side, (L - l) / (r - l), 1f);
            addCorner(path, x1, y1, d, side, 0, (R - l) / (r - l));
        } else {
            addCorner(path, x1, y1, d, side, Math.max(0, L - l) / (r - l), (Math.min(R, r) - l) / (r - l));
        }
    }

    private void addCorner(
        Path path,
        int cx, // stands for x of corner, not center
        int cy,
        int d,
        int side,
        float a,
        float b
    ) {
        a = MathUtils.clamp(a, 0, 1);
        b = MathUtils.clamp(b, 0, 1);
        if (b - a <= 0) {
            return;
        }
        if (side == 1) { // top-right
            AndroidUtilities.rectTmp.set(cx-d,cy,cx,cy+d);
        } else if (side == 2) { // bottom-right
            AndroidUtilities.rectTmp.set(cx-d,cy-d,cx,cy);
        } else if (side == 3) { // bottom-left
            AndroidUtilities.rectTmp.set(cx,cy-d,cx+d,cy);
        } else if (side == 4) { // top-left
            AndroidUtilities.rectTmp.set(cx,cy,cx+d,cy+d);
        }
        path.addArc(AndroidUtilities.rectTmp, -180+side*90+(90*a), 90*(b-a));
    }


    public static class LoadingPointsSpan extends ImageSpan {
        private static LoadingPointsDrawable drawable;

        public LoadingPointsSpan() {
            super(drawable == null ? drawable = new LoadingPointsDrawable(Theme.chat_msgTextPaint) : drawable, ImageSpan.ALIGN_BOTTOM);
            float fontSize = Theme.chat_msgTextPaint.getTextSize() * 0.89f;
            int yoff = (int) (fontSize * 0.02f);
            getDrawable().setBounds(0, yoff, (int) fontSize, yoff + (int) (fontSize * 1.25f));
        }

        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, @Nullable Paint.FontMetricsInt fm) {
            return getDrawable().getBounds().width();
        }

        @Override
        public void updateDrawState(TextPaint textPaint) {
            float fontSize = textPaint.getTextSize() * 0.89f;
            int yoff = (int) (fontSize * 0.02f);
            getDrawable().setBounds(0, yoff, (int) fontSize, yoff + (int) (fontSize * 1.25f));
            super.updateDrawState(textPaint);
        }
    }

    private static class LoadingPointsDrawable extends Drawable {
        private RLottieDrawable lottie;
        private int lastColor;
        private Paint paint;
        private final Drawable.Callback callback = new Callback() {
            @Override
            public void invalidateDrawable(@NonNull Drawable who) {
                invalidateSelf();
            }

            @Override
            public void scheduleDrawable(@NonNull Drawable who, @NonNull Runnable what, long when) {

            }

            @Override
            public void unscheduleDrawable(@NonNull Drawable who, @NonNull Runnable what) {

            }
        };

        public LoadingPointsDrawable(TextPaint textPaint) {
            this.paint = textPaint;
            float fontSize = textPaint.getTextSize() * 0.89f;
            lottie = new RLottieDrawable(R.raw.dots_loading, (int) fontSize, (int) (fontSize * 1.25f));
            lottie.setCallback(callback);
            lottie.setAutoRepeat(1);
            lottie.setCurrentFrame((int) (SystemClock.elapsedRealtime() / 16f % 60f));
            lottie.setAllowDecodeSingleFrame(true);
            lottie.start();
        }

        public void setColor(int color) {
            lottie.beginApplyLayerColors();
            lottie.setLayerColor("Comp 1", color);
            lottie.commitApplyLayerColors();
            lottie.setAllowDecodeSingleFrame(true);
            lottie.updateCurrentFrame(0, false);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            int color = this.paint.getColor();
            if (color != lastColor) {
                setColor(color);
                lastColor = color;
            }
            lottie.draw(canvas);
        }

        @Override
        public void setAlpha(int i) {}
        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {}
        @Override
        public int getOpacity() {
            return PixelFormat.TRANSPARENT;
        }
    }


    // requests logic

    private static int reqInfoHash(MessageObject messageObject) {
        if (messageObject == null) {
            return 0;
        }
        return Objects.hash(messageObject.currentAccount, messageObject.getDialogId(), messageObject.getId());
    }

    private static HashMap<Long, MessageObject> transcribeOperationsById;
    private static HashMap<Integer, MessageObject> transcribeOperationsByDialogPosition;
    private static ArrayList<Integer> videoTranscriptionsOpen;

    public static void openVideoTranscription(MessageObject messageObject) {
        if (messageObject == null || isVideoTranscriptionOpen(messageObject)) {
            return;
        }
        if (videoTranscriptionsOpen == null) {
            videoTranscriptionsOpen = new ArrayList<>(1);
        }
        videoTranscriptionsOpen.add(reqInfoHash(messageObject));
    }

    public static boolean isVideoTranscriptionOpen(MessageObject messageObject) {
        // a voice needs no entry: its transcription is open by its own flag (with an empty list the button of a voice that
        // came with its text drew as closed while the text was shown)
        return !messageObject.isRoundVideo() || videoTranscriptionsOpen != null && videoTranscriptionsOpen.contains(reqInfoHash(messageObject));
    }

    public static void resetVideoTranscriptionsOpen() {
        if (videoTranscriptionsOpen != null) {
            videoTranscriptionsOpen.clear();
        }
    }

    public static boolean isTranscribing(MessageObject messageObject) {
        return (
            (transcribeOperationsByDialogPosition != null && (transcribeOperationsByDialogPosition.containsValue(messageObject) || transcribeOperationsByDialogPosition.containsKey((Integer) reqInfoHash(messageObject)))) ||
            (transcribeOperationsById != null && messageObject != null && messageObject.messageOwner != null && transcribeOperationsById.containsKey(messageObject.messageOwner.voiceTranscriptionId))
        );
    }

    private static void collapseToPreview(MessageObject messageObject) {
        final int account = messageObject.currentAccount;
        messageObject.messageOwner.voiceTranscriptionExpanded = false;
        MessagesStorage.getInstance(account).updateMessageVoiceTranscriptionOpen(messageObject.getDialogId(), messageObject.getId(), messageObject.messageOwner);
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, messageObject, null, null, (Boolean) true, (Boolean) true);
    }

    /** A saved transcription, closed or shown as a preview, is opened in full (e.g. to show a quote from it). Returns whether it changed. */
    public static boolean expandSavedTranscription(MessageObject messageObject) {
        if (messageObject == null || !messageObject.hasSavedTranscription() || messageObject.translated) {
            return false;
        }
        final TLRPC.Message owner = messageObject.messageOwner;
        if (!owner.voiceTranscriptionFinal || !TextUtils.equals(owner.message, owner.voiceTranscription)) {
            return false;
        }
        if (messageObject.isVoiceTranscriptionOpen() && owner.voiceTranscriptionExpanded) {
            return false;
        }
        TranscribeButton.openVideoTranscription(messageObject);
        owner.voiceTranscriptionOpen = true;
        owner.voiceTranscriptionExpanded = true;
        MessagesStorage.getInstance(messageObject.currentAccount).updateMessageVoiceTranscriptionOpen(messageObject.getDialogId(), messageObject.getId(), owner);
        return true;
    }

    private static void transcribePressed(MessageObject messageObject, boolean open, ChatMessageCell.ChatMessageCellDelegate delegate) {
        if (messageObject == null || messageObject.messageOwner == null || !messageObject.isSent()) {
            return;
        }
        int account = messageObject.currentAccount;
        final long start = SystemClock.elapsedRealtime(), minDuration = 350;
        TLGen_InputPeer peer = MessagesController.getInstance(account).getInputPeer(messageObject.messageOwner.peer_id);
        long dialogId = DialogObject.getPeerDialogId(peer);
        int messageId = messageObject.messageOwner.id;
        if (open) {
            messageObject.messageOwner.voiceTranscriptionExpanded = true; // opened by hand: the whole text, not the "Show transcript" preview
            if (messageObject.messageOwner.voiceTranscription != null && messageObject.messageOwner.voiceTranscriptionFinal && (!messageObject.messageOwner.voiceTranscriptionLocal || useLocal(messageObject))) {
                TranscribeButton.openVideoTranscription(messageObject);
                messageObject.messageOwner.voiceTranscriptionOpen = true;
                MessagesStorage.getInstance(account).updateMessageVoiceTranscriptionOpen(dialogId, messageId, messageObject.messageOwner);
                AndroidUtilities.runOnUIThread(() -> {
                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, messageObject, null, null, (Boolean) true, (Boolean) true);
                });
            } else if (useLocal(messageObject)) {
                // [DICTATION] the model isn't here and won't download by itself (auto-download off for this network):
                // nothing would transcribe — the speech settings instead, where it's downloaded by hand
                final org.telegram.ui.Dictation.DictationAsr.Route route = org.telegram.ui.Dictation.DictationAsr.route(
                    org.telegram.ui.Dictation.DictationLanguages.collectForFile(messageObject.getDialogId()));
                if (!WhisperHelper.useWorkersAi(messageObject.currentAccount) && (route == null || org.telegram.ui.Dictation.DictationAsr.needsManualDownload(route.model))) {
                    localNeedsModel(messageObject, route != null ? route.first() : null);
                } else {
                    transcribeLocally(messageObject, delegate);
                }
            } else if (isSecret(messageObject)) {
                localFailed(messageObject); // nothing to ask the server about: it has no such message
            } else {
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.d("sending Transcription request, msg_id=" + messageId + " dialog_id=" + dialogId);
                }
                // the server may save the text into the message: its edit takes the local params from the database
                MessagesStorage.getInstance(account).updateMessageVoiceTranscriptionOpen(dialogId, messageId, messageObject.messageOwner);
                TLMethod_messages_transcribeAudio req = new TLMethod_messages_transcribeAudio();
                req.peer = peer;
                req.msg_id = messageId;
                if (transcribeOperationsByDialogPosition == null) {
                    transcribeOperationsByDialogPosition = new HashMap<>();
                }
                final Integer cloudKey = reqInfoHash(messageObject);
                transcribeOperationsByDialogPosition.put(cloudKey, messageObject);
                cloudAbandoned.remove(cloudKey);
                int flags = 0;
                if (!UserConfig.getInstance(account).isPremium()) {
                    flags |= ConnectionsManager.RequestFlagDoNotWaitFloodWait;
                }
                ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> {
                    if (cloudAbandoned.remove(cloudKey)) { // [DICTATION] switched to on-device meanwhile: that one's in charge now
                        if (BuildVars.LOGS_ENABLED) {
                            FileLog.d("Transcription reply for msg_id=" + messageId + " dropped: on-device now");
                        }
                        return;
                    }
                    String text;
                    long id = 0;
                    boolean isFinal = false;
                    if (res instanceof TLGen_messages_TranscribedAudio) {
                        TLGen_messages_TranscribedAudio r = (TLGen_messages_TranscribedAudio) res;
                        text = r.text;
                        id = r.transcription_id;
                        isFinal = !r.pending;
                        if (TextUtils.isEmpty(text)) {
                            text = !isFinal ? null : "";
                        }
                        if ((r.flags & 2) != 0) {
                            MessagesController.getInstance(account).updateTranscribeAudioTrialCurrentNumber(r.trial_remains_num);
                            MessagesController.getInstance(account).updateTranscribeAudioTrialCooldownUntil(r.trial_remains_until_date);
                            AndroidUtilities.runOnUIThread(() -> {
                                if (delegate != null) {
                                    delegate.needShowPremiumBulletin(r.trial_remains_num > 0 ? 1 : 2);
                                }
                            });
                        }
                        if (transcribeOperationsById == null) {
                            transcribeOperationsById = new HashMap<>();
                        }
                        transcribeOperationsById.put(id, messageObject);
                        messageObject.messageOwner.voiceTranscriptionId = id;
                    } else {
                        if (err != null && err.text != null) {
                            if (err.text.startsWith("FLOOD_WAIT_")) {
                                MessagesController.getInstance(account).updateTranscribeAudioTrialCurrentNumber(0);
                                MessagesController.getInstance(account).updateTranscribeAudioTrialCooldownUntil(ConnectionsManager.getInstance(account).getCurrentTime() + Utilities.parseInt(err.text));
                                AndroidUtilities.runOnUIThread(() -> {
                                    if (transcribeOperationsByDialogPosition != null) {
                                        transcribeOperationsByDialogPosition.remove((Integer) reqInfoHash(messageObject));
                                    }
                                    if (delegate != null) {
                                        delegate.needShowPremiumBulletin(3);
                                    }
                                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, messageObject);
                                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.updateTranscriptionLock);
                                });
                                return;
                            }
                        }

                        text = "";
                        isFinal = true;
                    }
                    final String finalText = text;
                    final long finalId = id;
                    final long duration = SystemClock.elapsedRealtime() - start;
                    TranscribeButton.openVideoTranscription(messageObject);
                    messageObject.messageOwner.voiceTranscriptionOpen = true;
                    messageObject.messageOwner.voiceTranscriptionFinal = isFinal;
                    messageObject.messageOwner.voiceTranscriptionLocal = false;
                    messageObject.messageOwner.voiceTranscriptionWords = null;
                    if (BuildVars.LOGS_ENABLED) {
                        FileLog.d("Transcription request sent, received final=" + isFinal + " id=" + finalId + " text=" + finalText);
                    }

                    MessagesStorage.getInstance(account).updateMessageVoiceTranscription(dialogId, messageId, finalText, messageObject.messageOwner);
                    if (isFinal) {
                        AndroidUtilities.runOnUIThread(() -> finishTranscription(messageObject, finalId, finalText), Math.max(0, minDuration - duration));
                    }
                }, flags);
            }
        } else {
            stopLocal(messageObject); // [DICTATION] closing it stops an on-device transcription in progress
            if (transcribeOperationsByDialogPosition != null) {
                transcribeOperationsByDialogPosition.remove((Integer) reqInfoHash(messageObject));
            }
            messageObject.messageOwner.voiceTranscriptionOpen = false;
            messageObject.messageOwner.voiceTranscriptionExpanded = true; // closed by hand: stays closed, and opens in full
            MessagesStorage.getInstance(account).updateMessageVoiceTranscriptionOpen(dialogId, messageId, messageObject.messageOwner);
            AndroidUtilities.runOnUIThread(() -> {
                NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, messageObject, null, null, (Boolean) false, null);
            });
        }
    }

    public static boolean finishTranscription(MessageObject messageObject, long transcription_id, String text) {
        try {
            MessageObject messageObjectByTranscriptionId = null;
            if (transcribeOperationsById != null && transcribeOperationsById.containsKey(transcription_id)) {
                messageObjectByTranscriptionId = transcribeOperationsById.remove(transcription_id);
            }
            if (messageObject == null) {
                messageObject = messageObjectByTranscriptionId;
            }
            if (messageObject == null || messageObject.messageOwner == null) {
                return false;
            }
            final MessageObject finalMessageObject = messageObject;
            if (transcribeOperationsByDialogPosition != null) {
                transcribeOperationsByDialogPosition.remove((Integer) reqInfoHash(messageObject));
            }
            messageObject.messageOwner.voiceTranscriptionFinal = true;
            messageObject.messageOwner.voiceTranscriptionLocal = false;
            messageObject.messageOwner.voiceTranscriptionWords = null;
            MessagesStorage.getInstance(messageObject.currentAccount).updateMessageVoiceTranscription(messageObject.getDialogId(), messageObject.getId(), text, messageObject.messageOwner);
            AndroidUtilities.runOnUIThread(() -> {
                NotificationCenter.getInstance(finalMessageObject.currentAccount).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, finalMessageObject, (Long) transcription_id, (String) text, (Boolean) true, (Boolean) true);
            });
            return true;
        } catch (Exception ignore) {}
        return false;
    }

    public static void showOffTranscribe(MessageObject messageObject) {
        showOffTranscribe(messageObject, true);
    }

    public static void showOffTranscribe(MessageObject messageObject, boolean notify) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return;
        }
        final MessageObject finalMessageObject = messageObject;
        messageObject.messageOwner.voiceTranscriptionForce = true;
        MessagesStorage.getInstance(messageObject.currentAccount).updateMessageVoiceTranscriptionOpen(messageObject.getDialogId(), messageObject.getId(), messageObject.messageOwner);
        if (notify) {
            AndroidUtilities.runOnUIThread(() -> {
                NotificationCenter.getInstance(finalMessageObject.currentAccount).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, finalMessageObject);
            });
        }
    }

    // ---------------------------------------------------------------- [DICTATION] on-device transcription (tinyasr)

    /** Voice and round video messages are transcribed on this device ("Transcribe voice messages locally" in the speech
     *  settings). */
    public static boolean useLocal(MessageObject messageObject) {
        if (messageObject == null || !messageObject.isVoice() && !messageObject.isRoundVideo()) return false;
        if (WhisperHelper.useWorkersAi(messageObject.currentAccount)) return true;
        // a secret chat's messages aren't on the server: on the device whatever the setting says, or not at all
        final boolean local = isSecret(messageObject)
            || org.telegram.ui.Dictation.DictationAsr.isLocalTranscription(messageObject.currentAccount);
        return local && org.telegram.ui.Dictation.DictationAsr.isLocalTranscriptionAvailable(messageObject.currentAccount)
            && org.telegram.ui.Dictation.DictationAsr.fitsLocalTranscription(messageObject.getDuration());
    }

    /** A secret chat's message: the server doesn't have it, so only the device can transcribe it. */
    public static boolean isSecret(MessageObject messageObject) {
        return messageObject != null && DialogObject.isEncryptedDialog(messageObject.getDialogId());
    }

    /**
     * An open on-device transcription while the setting now says the server transcribes (Premium / a trial left): it
     * closes, and opening it again asks the server. A server transcription is never stale — it's kept whatever the
     * setting says (every transcription made before on-device transcription existed is one: it has no local flag).
     */
    public static boolean isStale(MessageObject messageObject) {
        return isLocalStale(messageObject) || isCloudPending(messageObject);
    }

    private static boolean isLocalStale(MessageObject messageObject) {
        return messageObject != null && messageObject.messageOwner != null && (messageObject.isVoice() || messageObject.isRoundVideo()) && messageObject.isSent()
            && messageObject.messageOwner.voiceTranscriptionOpen && messageObject.messageOwner.voiceTranscriptionFinal
            && messageObject.messageOwner.voiceTranscription != null
            && messageObject.messageOwner.voiceTranscriptionLocal && !useLocal(messageObject)
            && (UserConfig.getInstance(messageObject.currentAccount).isPremium() || canTranscribeTrial(messageObject))
            && !isTranscribing(messageObject);
    }

    /**
     * A transcription the server is still making while the setting now says on the device (switched while waiting, which
     * may take long — or the wait was cut off by a restart): it would show as loading until the server answers, if ever.
     */
    private static boolean isCloudPending(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null || !useLocal(messageObject) || isSecret(messageObject)) return false;
        final TLRPC.Message owner = messageObject.messageOwner;
        if (owner.voiceTranscriptionLocal || owner.voiceTranscriptionFinal || localTranscriptions.containsKey(reqInfoHash(messageObject))) return false;
        return owner.voiceTranscriptionOpen || isTranscribing(messageObject); // a reply with "pending", or the request still on its way
    }

    /** A stale transcription (see isStale) closes: opening it again makes it the current way. A pending server one goes
     *  on on the device instead (the server's late answer dropped). */
    public static void closeStale(MessageObject messageObject) {
        if (isCloudPending(messageObject)) {
            switchToLocal(messageObject);
            return;
        }
        if (!isStale(messageObject)) return;
        transcribePressed(messageObject, false, null);
    }

    // [DICTATION] server transcriptions given up on while their request was on its way: its reply is dropped
    private static final java.util.Set<Integer> cloudAbandoned = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    /** [DICTATION] {@link #isCloudPending}: the server's transcription is forgotten, the device makes it now (or, when its
     *  model can't be had without the speech settings, it closes: opening it again goes there). */
    private static void switchToLocal(MessageObject messageObject) {
        final int account = messageObject.currentAccount;
        final Integer key = reqInfoHash(messageObject);
        final TLRPC.Message owner = messageObject.messageOwner;
        if (transcribeOperationsByDialogPosition != null && transcribeOperationsByDialogPosition.remove(key) != null) {
            cloudAbandoned.add(key); // its reply, if it's still on its way (else this stays until the next request)
        }
        if (transcribeOperationsById != null && owner.voiceTranscriptionId != 0) {
            transcribeOperationsById.remove(owner.voiceTranscriptionId);
        }
        // its update (by this id) no longer finds the message
        owner.voiceTranscription = null;
        owner.voiceTranscriptionWords = null;
        owner.voiceTranscriptionId = 0;
        owner.voiceTranscriptionFinal = false;
        owner.voiceTranscriptionOpen = false;
        MessagesStorage.getInstance(account).updateMessageVoiceTranscription(messageObject.getDialogId(), messageObject.getId(), null, owner);
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("server transcription of msg_id=" + messageObject.getId() + " pending while on-device now: transcribing on the device");
        }
        final org.telegram.ui.Dictation.DictationAsr.Route route = org.telegram.ui.Dictation.DictationAsr.route(
            org.telegram.ui.Dictation.DictationLanguages.collectForFile(messageObject.getDialogId()));
        if (route == null || org.telegram.ui.Dictation.DictationAsr.needsManualDownload(route.model)) {
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, messageObject, null, null, (Boolean) false, null);
            return;
        }
        transcribeLocally(messageObject, null);
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, messageObject);
    }

    /** The voice file (downloaded first when it isn't yet) → tinyasr, the text growing piece by piece. */
    private static void transcribeLocally(MessageObject messageObject, ChatMessageCell.ChatMessageCellDelegate delegate) {
        final int account = messageObject.currentAccount;
        if (transcribeOperationsByDialogPosition == null) {
            transcribeOperationsByDialogPosition = new HashMap<>();
        }
        final Integer key = reqInfoHash(messageObject);
        transcribeOperationsByDialogPosition.put(key, messageObject);
        localTranscriptions.put(key, messageObject);
        final java.io.File file = org.telegram.messenger.FileLoader.getInstance(account).getPathToMessage(messageObject.messageOwner);
        if (file != null && file.exists()) {
            transcribeLocally(messageObject, file.getAbsolutePath(), delegate);
            return;
        }
        final String name = org.telegram.messenger.FileLoader.getAttachFileName(messageObject.getDocument());
        final NotificationCenter nc = NotificationCenter.getInstance(account);
        final NotificationCenter.NotificationCenterDelegate observer = new NotificationCenter.NotificationCenterDelegate() {
            @Override
            public void didReceivedNotification(int id, int acc, Object... args) {
                if (!name.equals(args[0])) return;
                nc.removeObserver(this, NotificationCenter.fileLoaded);
                nc.removeObserver(this, NotificationCenter.fileLoadFailed);
                if (id == NotificationCenter.fileLoaded && args.length > 1 && args[1] instanceof java.io.File) {
                    transcribeLocally(messageObject, ((java.io.File) args[1]).getAbsolutePath(), delegate);
                } else {
                    localFailed(messageObject);
                }
            }
        };
        nc.addObserver(observer, NotificationCenter.fileLoaded);
        nc.addObserver(observer, NotificationCenter.fileLoadFailed);
        localCancels.put(key, () -> {
            nc.removeObserver(observer, NotificationCenter.fileLoaded);
            nc.removeObserver(observer, NotificationCenter.fileLoadFailed);
        });
        org.telegram.messenger.FileLoader.getInstance(account).loadFile(messageObject.getDocument(), messageObject, org.telegram.messenger.FileLoader.PRIORITY_HIGH, 0);
    }

    private static void transcribeLocally(MessageObject messageObject, String path, ChatMessageCell.ChatMessageCellDelegate delegate) {
        final int account = messageObject.currentAccount;
        final long dialogId = messageObject.getDialogId();
        final long start = SystemClock.elapsedRealtime();
        final org.telegram.ui.Dictation.DictationAsr.Route route = org.telegram.ui.Dictation.DictationAsr.route(
            org.telegram.ui.Dictation.DictationLanguages.collectForFile(dialogId));
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("local transcription of msg_id=" + messageObject.getId() + " with " + route);
        }
        final Integer key = reqInfoHash(messageObject);
        if (WhisperHelper.useWorkersAi(account)) {
            WhisperHelper.requestWorkersAi(path, messageObject.isRoundVideo(), new WhisperHelper.WhisperCallback() {
                @Override
                public void onSuccess(@NonNull String text, @NonNull int[] words) {
                    final TLRPC.Message owner = messageObject.messageOwner;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (transcribeOperationsByDialogPosition != null) {
                            transcribeOperationsByDialogPosition.remove(reqInfoHash(messageObject));
                        }
                        owner.voiceTranscription = text;
                        owner.voiceTranscriptionWords = words;
                        owner.voiceTranscriptionLocal = true;
                        owner.voiceTranscriptionFinal = true;
                        owner.voiceTranscriptionOpen = true;
                        owner.voiceTranscriptionId = 0;
                        openVideoTranscription(messageObject);
                        MessagesStorage.getInstance(account).updateMessageVoiceTranscription(dialogId, messageObject.getId(), text, owner);
                        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, messageObject, null, null, true, true);
                    }, Math.max(0, 350 - (SystemClock.elapsedRealtime() - start)));
                }

                @Override
                public void onError(@NonNull Throwable t) {
                    localTranscriptions.remove(key);
                    localFailed(messageObject);
                    WhisperHelper.showErrorDialog(t);
                }
            });
            return;
        }
        final org.telegram.ui.Dictation.DictationAsr.Context ctx = org.telegram.ui.Dictation.DictationAsr.contextFor(account, dialogId, messageObject);
        localCancels.put(key, org.telegram.ui.Dictation.DictationAsr.transcribeFile(path, route, ctx, new org.telegram.ui.Dictation.DictationAsr.FileListener() {
            @Override
            public void onModelMissing(String language) {
                localCancels.remove(key);
                localTranscriptions.remove(key);
                localNeedsModel(messageObject, language);
            }

            @Override
            public void onUnknownLanguage() {
                localUnknownLanguage(messageObject);
            }

            @Override
            public void onDownload(String language, boolean downloading, long read, long total) {
                localDownload(messageObject, language, downloading, read, total);
            }

            @Override
            public void onText(String text, int[] words, boolean done) {
                if (done) {
                    localCancels.remove(key);
                    localTranscriptions.remove(key);
                }
                if (text == null) {
                    localFailed(messageObject);
                    return;
                }
                final TLRPC.Message owner = messageObject.messageOwner;
                if (!done) {
                    if (TextUtils.isEmpty(text)) return;
                    // the pieces so far: shown with the loading dots (not final), stored only at the end
                    owner.voiceTranscription = text;
                    owner.voiceTranscriptionWords = words;
                    owner.voiceTranscriptionLocal = true;
                    owner.voiceTranscriptionFinal = false;
                    owner.voiceTranscriptionOpen = true;
                    openVideoTranscription(messageObject);
                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, messageObject, null, null, (Boolean) true, (Boolean) false);
                    return;
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (transcribeOperationsByDialogPosition != null) {
                        transcribeOperationsByDialogPosition.remove((Integer) reqInfoHash(messageObject));
                    }
                    owner.voiceTranscription = text;
                    owner.voiceTranscriptionWords = words.length > 0 ? words : null;
                    owner.voiceTranscriptionLocal = true;
                    owner.voiceTranscriptionFinal = true;
                    owner.voiceTranscriptionOpen = true;
                    owner.voiceTranscriptionId = 0;
                    openVideoTranscription(messageObject);
                    MessagesStorage.getInstance(account).updateMessageVoiceTranscription(dialogId, messageObject.getId(), text, owner);
                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, messageObject, null, null, (Boolean) true, (Boolean) true);
                    saveLocalTranscription(messageObject, text, owner.voiceTranscriptionWords);
                }, Math.max(0, 350 - (SystemClock.elapsedRealtime() - start)));
            }
        }));
    }

    /**
     * An on-device transcription of a message we can edit (with no caption) is saved on the server as its transcription
     * (messages.editMessage with transcribed), so everyone sees it and it can be quoted. Quietly: a failure shows nothing.
     */
    private static void saveLocalTranscription(MessageObject messageObject, String text, int[] words) {
        final TLRPC.Message owner = messageObject.messageOwner;
        if (TextUtils.isEmpty(text) || owner == null || owner.transcribed || !TextUtils.isEmpty(owner.message) || messageObject.scheduled || !messageObject.isVoice()) {
            return;
        }
        final int account = messageObject.currentAccount;
        final MessagesController controller = MessagesController.getInstance(account);
        final TLGen_Chat chat = owner.peer_id != null && owner.peer_id.channel_id != 0 ? controller.getChat(owner.peer_id.channel_id) : null;
        if (!messageObject.canEditMessage(chat)) {
            return;
        }
        final TLMethod_messages_editMessage req = new TLMethod_messages_editMessage();
        req.peer = controller.getInputPeer(messageObject.getDialogId());
        req.id = messageObject.getId();
        req.message = text;
        req.transcribed = true;
        if (words != null && words.length >= 4) {
            req.transcription_timestamps = new ArrayList<>();
            for (int i = 0; i + 3 < words.length; i += 4) {
                final TLGen_TranscriptionTimestamp ts = new TLGen_TranscriptionTimestamp();
                ts.offset = words[i];
                ts.time_ms = words[i + 2];
                req.transcription_timestamps.add(ts);
            }
        }
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("saving local transcription of msg_id=" + req.id + " on the server");
        }
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> {
            if (res instanceof TLGen_Updates) {
                controller.processUpdates((TLGen_Updates) res, false);
            } else if (err != null && BuildVars.LOGS_ENABLED) {
                FileLog.d("saving local transcription of msg_id=" + req.id + " failed: " + err.text);
            }
        });
    }

    // on-device transcriptions in progress (downloading the voice, or recognizing it) and how to stop each
    private static final HashMap<Integer, MessageObject> localTranscriptions = new HashMap<>();
    private static final HashMap<Integer, Runnable> localCancels = new HashMap<>();

    // [DICTATION] the transcriptions waiting for their model to download, and the toast showing it (one for all of them)
    private static final HashMap<Integer, MessageObject> localDownloads = new HashMap<>();
    private static org.telegram.ui.Stories.recorder.CaptionsDownloadToast localDownloadToast;

    /**
     * [DICTATION] The model tinylid picked for {@code messageObject} isn't here and downloads (minutes, a large file): a
     * toast over the chat shows it, as for a video's captions; Undo stops the transcriptions waiting for it (the model
     * goes on downloading: it's kept for the next time).
     */
    private static void localDownload(MessageObject messageObject, String language, boolean downloading, long read, long total) {
        final Integer key = reqInfoHash(messageObject);
        if (!downloading) {
            localDownloadEnd(key);
            return;
        }
        if (!localTranscriptions.containsKey(key)) return; // stopped meanwhile
        localDownloads.put(key, messageObject);
        if (localDownloadToast == null) {
            final org.telegram.ui.ActionBar.BaseFragment fragment = org.telegram.ui.LaunchActivity.getSafeLastFragment();
            if (fragment == null || fragment.getContext() == null) return;
            localDownloadToast = new org.telegram.ui.Stories.recorder.CaptionsDownloadToast(fragment, language, () -> {
                localDownloadToast = null;
                for (MessageObject m : new ArrayList<>(localDownloads.values())) stopLocal(m);
                localDownloads.clear();
            });
        }
        localDownloadToast.update(true, read, total);
    }

    /** [DICTATION] {@code key}'s transcription no longer waits for a model download: the toast goes with the last one. */
    private static void localDownloadEnd(Integer key) {
        localDownloads.remove(key);
        if (localDownloads.isEmpty() && localDownloadToast != null) {
            localDownloadToast.hide();
            localDownloadToast = null;
        }
    }

    /** The chat closes: its on-device transcriptions stop (a long voice message takes minutes). */
    public static void stopLocal(long dialogId) {
        for (MessageObject m : new ArrayList<>(localTranscriptions.values())) {
            if (m.getDialogId() == dialogId) stopLocal(m);
        }
    }

    /** Stops the message's on-device transcription, if one runs; the text found so far is dropped (it was never final). */
    private static void stopLocal(MessageObject messageObject) {
        final Integer key = reqInfoHash(messageObject);
        final MessageObject running = localTranscriptions.remove(key);
        final Runnable cancel = localCancels.remove(key);
        localDownloadEnd(key);
        if (running == null) return;
        if (cancel != null) cancel.run();
        if (transcribeOperationsByDialogPosition != null) {
            transcribeOperationsByDialogPosition.remove(key);
        }
        for (MessageObject m : new MessageObject[] {running, messageObject}) {
            final TLRPC.Message owner = m.messageOwner;
            if (owner != null && owner.voiceTranscriptionLocal && !owner.voiceTranscriptionFinal) {
                owner.voiceTranscription = null;
                owner.voiceTranscriptionWords = null;
                owner.voiceTranscriptionLocal = false;
                owner.voiceTranscriptionOpen = false;
            }
        }
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("local transcription of msg_id=" + messageObject.getId() + " stopped");
        }
        NotificationCenter.getInstance(running.currentAccount).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, running);
    }

    /** [DICTATION] The on-device model can't be had now (not here, auto-download off): the tap ends and the speech
     *  settings open — the language pack is downloaded there, or transcription on the device turned off. */
    private static void localNeedsModel(MessageObject messageObject, String language) {
        localFailed(messageObject);
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("local transcription of msg_id=" + messageObject.getId() + ": no model and no auto-download, opening speech settings (lang=" + language + ")");
        }
        final org.telegram.ui.ActionBar.BaseFragment fragment = org.telegram.ui.LaunchActivity.getSafeLastFragment();
        if (fragment != null) fragment.presentFragment(new org.telegram.ui.Dictation.SpeechSettingsActivity(language));
    }

    /**
     * [DICTATION] tinylid heard a language it doesn't know, or one no tinyasr model has: the message stays on the device
     * (on-device transcription was chosen: the voice doesn't go to the server instead) and reads "No words recognized".
     * Not stored: opened again later (a newer tinylid, another language pack), it's tried again.
     */
    private static void localUnknownLanguage(MessageObject messageObject) {
        final Integer key = reqInfoHash(messageObject);
        final int account = messageObject.currentAccount;
        localDownloadEnd(key);
        localTranscriptions.remove(key);
        localCancels.remove(key);
        if (transcribeOperationsByDialogPosition != null) {
            transcribeOperationsByDialogPosition.remove(key);
        }
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("local transcription of msg_id=" + messageObject.getId() + ": unknown language, no words");
        }
        final TLRPC.Message owner = messageObject.messageOwner;
        owner.voiceTranscription = "";
        owner.voiceTranscriptionWords = null;
        owner.voiceTranscriptionLocal = true;
        owner.voiceTranscriptionFinal = true;
        owner.voiceTranscriptionOpen = true;
        owner.voiceTranscriptionId = 0;
        openVideoTranscription(messageObject);
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, messageObject, null, null, (Boolean) true, (Boolean) true);
    }

    private static void localFailed(MessageObject messageObject) {
        localDownloadEnd(reqInfoHash(messageObject));
        localTranscriptions.remove(reqInfoHash(messageObject));
        localCancels.remove(reqInfoHash(messageObject));
        if (transcribeOperationsByDialogPosition != null) {
            transcribeOperationsByDialogPosition.remove((Integer) reqInfoHash(messageObject));
        }
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("local transcription of msg_id=" + messageObject.getId() + " failed");
        }
        NotificationCenter.getInstance(messageObject.currentAccount).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, messageObject);
    }

    public static boolean canTranscribeTrial(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return false;
        }
        ConnectionsManager cc = ConnectionsManager.getInstance(messageObject.currentAccount);
        MessagesController mc = MessagesController.getInstance(messageObject.currentAccount);
        if (isFreeTranscribeInChat(messageObject)) {
            return true;
        }
        if (mc.transcribeAudioTrialWeeklyNumber <= 0 || messageObject.getDuration() > mc.config.transcribeAudioTrialDurationMax.get()) {
            return false;
        }
        return mc.transcribeAudioTrialCooldownUntil == 0 || cc.getCurrentTime() > mc.transcribeAudioTrialCooldownUntil || mc.transcribeAudioTrialCurrentNumber > 0;
    }

    public static boolean isFreeTranscribeInChat(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return false;
        }
        MessagesController mc = MessagesController.getInstance(messageObject.currentAccount);
        TLGen_Chat chat = mc.getChat(messageObject.getChatId());
        return ChatObject.isMegagroup(chat) && chat.level >= mc.config.groupTranscribeLevelMin.get();
    }

    public static int getTranscribeTrialCount(int currentAccount) {
        ConnectionsManager cc = ConnectionsManager.getInstance(currentAccount);
        MessagesController mc = MessagesController.getInstance(currentAccount);
        if (mc.transcribeAudioTrialWeeklyNumber <= 0) {
            return 0;
        }
        if (mc.transcribeAudioTrialCooldownUntil == 0 || cc.getCurrentTime() > mc.transcribeAudioTrialCooldownUntil)
            return mc.transcribeAudioTrialWeeklyNumber;
        return mc.transcribeAudioTrialCurrentNumber;
    }

    public static boolean showTranscribeLock(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return false;
        }
        if (isFreeTranscribeInChat(messageObject) || useLocal(messageObject)) {
            return false;
        }
        if (!TextUtils.isEmpty(messageObject.messageOwner.voiceTranscription)) {
            return false;
        }
        ConnectionsManager cc = ConnectionsManager.getInstance(messageObject.currentAccount);
        MessagesController mc = MessagesController.getInstance(messageObject.currentAccount);
        if (UserConfig.getInstance(messageObject.currentAccount).isPremium()) {
            return false;
        }
        return mc.transcribeAudioTrialCooldownUntil != 0 && cc.getCurrentTime() <= mc.transcribeAudioTrialCooldownUntil && mc.transcribeAudioTrialCurrentNumber <= 0;
    }
}
