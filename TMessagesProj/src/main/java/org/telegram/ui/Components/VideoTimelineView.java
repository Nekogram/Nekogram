/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadataRetriever;
import android.os.AsyncTask;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.spoilers.SpoilerEffect;

import java.util.ArrayList;

public class VideoTimelineView extends View {

    private long videoLength;
    private float progressLeft;
    private float progressRight = 1;
    private final Paint paint2 = new Paint();
    private final Paint backgroundGrayPaint = new Paint();
    private boolean pressedLeft;
    private boolean pressedRight;
    private float pressDx;
    private MediaMetadataRetriever mediaMetadataRetriever;
    private VideoTimelineViewDelegate delegate;
    private ArrayList<Bitmap> frames = new ArrayList<>();
    private AsyncTask<Integer, Integer, Bitmap> currentTask;
    private static final Object sync = new Object();
    private long frameTimeOffset;
    private int frameWidth;
    private int frameHeight;
    private int framesToLoad;
    private float maxProgressDiff = 1.0f;
    private float minProgressDiff = 0.0f;
    private boolean isRoundFrames;
    private Rect rect1;
    private Rect rect2;

    private int roundCornersSize;
    private Bitmap roundCornerBitmap;

    private ArrayList<Bitmap> keyframes = new ArrayList<>();
    private boolean framesLoaded;
    private TimeHintView timeHintView;
    Path path;

    Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    boolean useClip;

    public void setKeyframes(ArrayList<Bitmap> keyframes) {
        this.keyframes.clear();
        this.keyframes.addAll(keyframes);
    }

    public interface VideoTimelineViewDelegate {
        void onLeftProgressChanged(float progress);
        void onRightProgressChanged(float progress);
        void didStartDragging();
        void didStopDragging();
    }

    public VideoTimelineView(Context context) {
        super(context);

        paint2.setColor(0x7f000000);

        thumbPaint.setColor(Color.WHITE);
        thumbPaint.setStrokeWidth(AndroidUtilities.dpf2(2f));
        thumbPaint.setStyle(Paint.Style.STROKE);
        thumbPaint.setStrokeCap(Paint.Cap.ROUND);

        updateColors();
    }

    public void updateColors() {
        backgroundGrayPaint.setColor(Theme.getColor(Theme.key_windowBackgroundGray));
        roundCornersSize = 0;
        if (timeHintView != null) {
            timeHintView.updateColors();
        }
    }

    /** The video-message strip: only the kept block (fully rounded), white handle bars, the cut ends turning to dust
     *  (drawn by {@link #vmDustHost}, which isn't clipped round the strip), a tick at the 1 s minimum and at the ends. */
    public boolean vmStyle;
    public View vmDustHost;
    public final VideoMessageTrimDust vmDust = new VideoMessageTrimDust();
    private final Paint vmHandlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path vmClip = new Path();
    private int vmPictureFrames = -1;
    private boolean vmAtLimit;

    private float vmKeptL() {
        final int width = getMeasuredWidth() - AndroidUtilities.dp(24);
        return width * progressLeft;
    }

    private float vmKeptR() {
        final int width = getMeasuredWidth() - AndroidUtilities.dp(24);
        return width * progressRight + AndroidUtilities.dp(24);
    }

    /** The kept part of the strip as drawn (x in this view). */
    public void vmKeptRange(RectF out) {
        vmStripRect(out);
        out.left = vmKeptL();
        out.right = Math.max(out.left, vmKeptR());
    }

    private void vmStripRect(RectF out) {
        final int topOffset = (getMeasuredHeight() - AndroidUtilities.dp(32)) >> 1;
        out.set(0, topOffset, getMeasuredWidth(), getMeasuredHeight() - topOffset);
    }

    private void vmEnsurePicture() {
        if (!framesLoaded || frames.isEmpty() || getMeasuredWidth() == 0 || vmPictureFrames == frames.size()) return;
        final RectF strip = new RectF();
        vmStripRect(strip);
        final int cols = Math.max(1, Math.round(strip.width() / VideoMessageTrimDust.fineGrain()));
        final int rows = Math.max(1, Math.round(strip.height() / VideoMessageTrimDust.fineGrain()));
        vmDust.setCornerRadius(AndroidUtilities.dp(9));
        try {
            final Bitmap b = Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(b);
            c.scale(cols / strip.width(), rows / strip.height());
            c.translate(-strip.left, -strip.top);
            final Path round = new Path();
            round.addRoundRect(strip, AndroidUtilities.dp(9), AndroidUtilities.dp(9), Path.Direction.CW);
            c.clipPath(round); // the strip's ends are round: the grains there are clear
            final Paint fp = new Paint(Paint.FILTER_BITMAP_FLAG);
            drawVmFrames(c, (int) strip.top, fp);
            vmDust.setPicture(b, strip, vmKeptL(), vmKeptR());
            b.recycle();
            vmPictureFrames = frames.size();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void drawVmFrames(Canvas canvas, int topOffset, Paint paint) {
        int offset = 0;
        for (int a = 0; a < frames.size(); a++) {
            final Bitmap bitmap = frames.get(a);
            if (bitmap != null && !bitmap.isRecycled()) {
                final int x = offset * (isRoundFrames ? frameWidth / 2 : frameWidth);
                if (isRoundFrames) {
                    rect2.set(x, topOffset, x + AndroidUtilities.dp(28), topOffset + AndroidUtilities.dp(32));
                    canvas.drawBitmap(bitmap, rect1, rect2, paint);
                } else {
                    canvas.drawBitmap(bitmap, x, topOffset, paint);
                }
            }
            offset++;
        }
    }

    private Bitmap vmBlur;
    private int vmBlurFrames = -1;
    private final RectF vmBlurStrip = new RectF();

    /** The strip's frames, small and blurred, for the duration pill's glass; null until the frames load. */
    public Bitmap vmBlurredStrip(RectF outStrip) {
        if (!framesLoaded || frames.isEmpty() || getMeasuredWidth() == 0) return null;
        vmStripRect(vmBlurStrip);
        if (vmBlur == null || vmBlurFrames != frames.size()) {
            final int w = Math.max(8, (int) (vmBlurStrip.width() / 8f)), h = Math.max(4, (int) (vmBlurStrip.height() / 8f));
            try {
                if (vmBlur == null || vmBlur.getWidth() != w || vmBlur.getHeight() != h) {
                    if (vmBlur != null) vmBlur.recycle();
                    vmBlur = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                }
                vmBlur.eraseColor(0);
                final Canvas c = new Canvas(vmBlur);
                c.scale(w / vmBlurStrip.width(), h / vmBlurStrip.height());
                c.translate(-vmBlurStrip.left, -vmBlurStrip.top);
                drawVmFrames(c, (int) vmBlurStrip.top, new Paint(Paint.FILTER_BITMAP_FLAG));
                Utilities.stackBlurBitmap(vmBlur, 3);
                vmBlurFrames = frames.size();
            } catch (Throwable e) {
                FileLog.e(e);
                return null;
            }
        }
        outStrip.set(vmBlurStrip);
        return vmBlur;
    }

    private void vmTrimmed(boolean atLimit) {
        vmEnsurePicture();
        if (vmDust.setKept(vmKeptL(), vmKeptR()) && vmDustHost != null) vmDustHost.invalidate();
        if (atLimit && !vmAtLimit) {
            try {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            } catch (Exception ignore) {}
        }
        vmAtLimit = atLimit;
    }

    /** The clip's full length, ms (0 until a path is set). */
    public long getVideoLength() {
        return videoLength;
    }

    public float getLeftProgress() {
        return progressLeft;
    }

    public float getRightProgress() {
        return progressRight;
    }

    /** Updates both trim handles without notifying the delegate. */
    public void setTrimProgress(float left, float right) {
        progressLeft = Math.max(0f, Math.min(1f, left));
        progressRight = Math.max(progressLeft, Math.min(1f, right));
        invalidate();
    }

    public void setMinProgressDiff(float value) {
        minProgressDiff = value;
    }

    public void setMaxProgressDiff(float value) {
        maxProgressDiff = value;
        if (progressRight - progressLeft > maxProgressDiff) {
            progressRight = progressLeft + maxProgressDiff;
            invalidate();
        }
    }

    public void setRoundFrames(boolean value) {
        isRoundFrames = value;
        if (isRoundFrames) {
            rect1 = new Rect(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14 + 28), AndroidUtilities.dp(14 + 28));
            rect2 = new Rect();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event == null) {
            return false;
        }
        float x = event.getX();
        float y = event.getY();

        int width = getMeasuredWidth() - AndroidUtilities.dp(24);
        int startX = (int) (width * progressLeft) + AndroidUtilities.dp(12);
        int endX = (int) (width * progressRight) + AndroidUtilities.dp(12);

        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
            if (mediaMetadataRetriever == null) {
                return false;
            }
            int additionWidth = AndroidUtilities.dp(24);
            if (startX - additionWidth <= x && x <= startX + additionWidth && y >= 0 && y <= getMeasuredHeight()) {
                if (delegate != null) {
                    delegate.didStartDragging();
                }
                pressedLeft = true;
                pressDx = (int) (x - startX);
                timeHintView.setTime((int) (videoLength / 1000f * progressLeft));
                timeHintView.setCx(startX + getLeft() + AndroidUtilities.dp(4));
                timeHintView.show(!vmStyle);
                if (vmStyle) vmEnsurePicture();
                invalidate();
                return true;
            } else if (endX - additionWidth <= x && x <= endX + additionWidth && y >= 0 && y <= getMeasuredHeight()) {
                if (delegate != null) {
                    delegate.didStartDragging();
                }
                pressedRight = true;
                pressDx = (int) (x - endX);
                timeHintView.setTime((int) (videoLength / 1000f * progressRight));
                timeHintView.setCx(endX + getLeft() - AndroidUtilities.dp(4));
                timeHintView.show(!vmStyle);
                if (vmStyle) vmEnsurePicture();
                invalidate();
                return true;
            } else {
                timeHintView.show(false);
            }
        } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
            if (pressedLeft) {
                if (delegate != null) {
                    delegate.didStopDragging();
                }
                pressedLeft = false;
                invalidate();
                timeHintView.show(false);
                return true;
            } else if (pressedRight) {
                if (delegate != null) {
                    delegate.didStopDragging();
                }
                pressedRight = false;
                invalidate();
                timeHintView.show(false);
                return true;
            }
        } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
            if (pressedLeft) {
                startX = (int) (x - pressDx);
                if (startX < AndroidUtilities.dp(16)) {
                    startX = AndroidUtilities.dp(16);
                } else if (startX > endX) {
                    startX = endX;
                }
                progressLeft = (float) (startX - AndroidUtilities.dp(16)) / (float) width;
                if (progressRight - progressLeft > maxProgressDiff) {
                    progressRight = progressLeft + maxProgressDiff;
                } else if (minProgressDiff != 0 && progressRight - progressLeft < minProgressDiff) {
                    progressLeft = progressRight - minProgressDiff;
                    if (progressLeft < 0) {
                        progressLeft = 0;
                    }
                }
                timeHintView.setCx((width * progressLeft) + AndroidUtilities.dpf2(12) + getLeft() - AndroidUtilities.dp(4));
                timeHintView.setTime((int) (videoLength / 1000f * progressLeft));
                timeHintView.show(!vmStyle);
                if (vmStyle) vmTrimmed(progressLeft <= 0f || (minProgressDiff != 0 && progressRight - progressLeft <= minProgressDiff + 0.0001f));
                if (delegate != null) {
                    delegate.onLeftProgressChanged(progressLeft);
                }
                invalidate();
                return true;
            } else if (pressedRight) {
                endX = (int) (x - pressDx);
                if (endX < startX) {
                    endX = startX;
                } else if (endX > width + AndroidUtilities.dp(16)) {
                    endX = width + AndroidUtilities.dp(16);
                }
                progressRight = (float) (endX - AndroidUtilities.dp(16)) / (float) width;
                if (progressRight - progressLeft > maxProgressDiff) {
                    progressLeft = progressRight - maxProgressDiff;
                } else if (minProgressDiff != 0 && progressRight - progressLeft < minProgressDiff) {
                    progressRight = progressLeft + minProgressDiff;
                    if (progressRight > 1.0f) {
                        progressRight = 1.0f;
                    }
                }

                timeHintView.setCx((width * progressRight) + AndroidUtilities.dpf2(12) + getLeft() + AndroidUtilities.dp(4));
                timeHintView.show(!vmStyle);
                timeHintView.setTime((int) (videoLength / 1000f * progressRight));
                if (vmStyle) vmTrimmed(progressRight >= 1f || (minProgressDiff != 0 && progressRight - progressLeft <= minProgressDiff + 0.0001f));
                if (delegate != null) {
                    delegate.onRightProgressChanged(progressRight);
                }
                invalidate();
                return true;
            }
        }
        return false;
    }

    public void setVideoPath(String path) {
        destroy(false);
        mediaMetadataRetriever = new MediaMetadataRetriever();
        progressLeft = 0.0f;
        progressRight = 1.0f;
        try {
            mediaMetadataRetriever.setDataSource(path);
            String duration = mediaMetadataRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            videoLength = Long.parseLong(duration);
        } catch (Exception e) {
            FileLog.e(e);
        }
        invalidate();
    }

    private int pathGeneration;

    /** As setVideoPath, with the file opened off the main thread (the preview animates in meanwhile): the estimated
     *  length until the real one is read. */
    public void setVideoPathAsync(String path, long estimatedLengthMs) {
        destroy(false);
        progressLeft = 0.0f;
        progressRight = 1.0f;
        videoLength = estimatedLengthMs;
        final int gen = pathGeneration;
        Utilities.globalQueue.postRunnable(() -> {
            final MediaMetadataRetriever r = new MediaMetadataRetriever();
            long length = 0;
            try {
                r.setDataSource(path);
                length = Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            } catch (Exception e) {
                FileLog.e(e);
            }
            final long l = length;
            AndroidUtilities.runOnUIThread(() -> {
                if (gen != pathGeneration) {
                    try {
                        r.release();
                    } catch (Exception ignore) {
                    }
                    return;
                }
                synchronized (sync) {
                    mediaMetadataRetriever = r;
                }
                if (l > 0) videoLength = l;
                invalidate();
            });
        });
        invalidate();
    }

    public void setDelegate(VideoTimelineViewDelegate videoTimelineViewDelegate) {
        delegate = videoTimelineViewDelegate;
    }

    private void reloadFrames(int frameNum) {
        if (mediaMetadataRetriever == null && (frameNum != 0 || keyframes.isEmpty())) {
            return;
        }
        if (frameNum == 0) {
            if (isRoundFrames) {
                frameHeight = frameWidth = AndroidUtilities.dp(56);
                framesToLoad = Math.max(1, (int) Math.ceil((getMeasuredWidth() - AndroidUtilities.dp(16)) / (frameHeight / 2.0f)));
            } else {
                frameHeight = AndroidUtilities.dp(40);
                framesToLoad = Math.max(1, (getMeasuredWidth() - AndroidUtilities.dp(16)) / frameHeight);
                frameWidth = (int) Math.ceil((float) (getMeasuredWidth() - AndroidUtilities.dp(16)) / (float) framesToLoad);
            }
            frameTimeOffset = videoLength / framesToLoad;

            if (!keyframes.isEmpty()) {
                int keyFramesCount = keyframes.size();
                float step = keyFramesCount / (float) framesToLoad;
                float currentP = 0f;
                for (int i = 0; i < framesToLoad; i++) {
                    frames.add(keyframes.get((int) currentP));
                    currentP += step;
                }
                framesLoaded = true;
                return;
            }
        }
        framesLoaded = false;
        currentTask = new AsyncTask<Integer, Integer, Bitmap>() {
            private int frameNum = 0;

            @Override
            protected Bitmap doInBackground(Integer... objects) {
                frameNum = objects[0];
                Bitmap bitmap = null;
                if (isCancelled()) {
                    return null;
                }
                try {
                    bitmap = mediaMetadataRetriever.getFrameAtTime(frameTimeOffset * frameNum * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if (isCancelled()) {
                        return null;
                    }
                    if (bitmap != null) {
                        Bitmap result = Bitmap.createBitmap(frameWidth, frameHeight, bitmap.getConfig());
                        Canvas canvas = new Canvas(result);
                        float scaleX = (float) frameWidth / (float) bitmap.getWidth();
                        float scaleY = (float) frameHeight / (float) bitmap.getHeight();
                        float scale = Math.max(scaleX, scaleY);
                        int w = (int) (bitmap.getWidth() * scale);
                        int h = (int) (bitmap.getHeight() * scale);
                        Rect srcRect = new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight());
                        Rect destRect = new Rect((frameWidth - w) / 2, (frameHeight - h) / 2, w, h);
                        canvas.drawBitmap(bitmap, srcRect, destRect, null);
                        bitmap.recycle();
                        bitmap = result;
                    }
                } catch (Exception e) {
                    FileLog.e(e);
                }
                return bitmap;
            }

            @Override
            protected void onPostExecute(Bitmap bitmap) {
                if (!isCancelled()) {
                    frames.add(bitmap);
                    invalidate();
                    if (frameNum < framesToLoad) {
                        reloadFrames(frameNum + 1);
                    } else {
                        framesLoaded = true;
                    }
                }
            }
        };
        currentTask.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR, frameNum, null, null);
    }

    public void destroy() {
        destroy(true);
    }

    public void destroy(boolean recycle) {
        pathGeneration++;
        synchronized (sync) {
            try {
                if (mediaMetadataRetriever != null) {
                    mediaMetadataRetriever.release();
                    mediaMetadataRetriever = null;
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        if (recycle) {
            if (!keyframes.isEmpty()) {
                for (int a = 0; a < keyframes.size(); a++) {
                    Bitmap bitmap = keyframes.get(a);
                    if (bitmap != null) {
                        bitmap.recycle();
                    }
                }
            } else {
                for (int a = 0; a < frames.size(); a++) {
                    Bitmap bitmap = frames.get(a);
                    if (bitmap != null) {
                        bitmap.recycle();
                    }
                }
            }
        }
        keyframes.clear();
        frames.clear();
        vmBlurFrames = -1;

        if (currentTask != null) {
            currentTask.cancel(true);
            currentTask = null;
        }
    }

    public void clearFrames() {
        if (keyframes.isEmpty()) {
            for (int a = 0; a < frames.size(); a++) {
                Bitmap bitmap = frames.get(a);
                if (bitmap != null) {
                    bitmap.recycle();
                }
            }
        }
        vmBlurFrames = -1;
        frames.clear();
        if (currentTask != null) {
            currentTask.cancel(true);
            currentTask = null;
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        if (useClip) {
            if (path == null) {
                path = new Path();
            }
            path.rewind();
            int topOffset = (getMeasuredHeight() - AndroidUtilities.dp(32)) >> 1;
            AndroidUtilities.rectTmp.set(0, topOffset, getMeasuredWidth(), getMeasuredHeight() - topOffset);
            path.addRoundRect(AndroidUtilities.rectTmp, AndroidUtilities.dp(7), AndroidUtilities.dp(7), Path.Direction.CCW);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (vmStyle) {
            drawVm(canvas);
            return;
        }
        if (useClip) {
            canvas.save();
            if (path != null) {
                canvas.clipPath(path);
            }
        }
        int width = getMeasuredWidth() - AndroidUtilities.dp(24);
        int startX = (int) (width * progressLeft) + AndroidUtilities.dp(12);
        int endX = (int) (width * progressRight) + AndroidUtilities.dp(12);
        int topOffset = (getMeasuredHeight() - AndroidUtilities.dp(32)) >> 1;


        if (frames.isEmpty() && currentTask == null) {
            reloadFrames(0);
        }
        if (!frames.isEmpty()) {
            if (!framesLoaded) {
                canvas.drawRect(0, topOffset, getMeasuredWidth(), getMeasuredHeight() - topOffset, backgroundGrayPaint);
            }
            int offset = 0;
            for (int a = 0; a < frames.size(); a++) {
                Bitmap bitmap = frames.get(a);
                if (bitmap != null && !bitmap.isRecycled()) {
                    int x = offset * (isRoundFrames ? frameWidth / 2 : frameWidth);
                    if (isRoundFrames) {
                        rect2.set(x, topOffset, x + AndroidUtilities.dp(28), topOffset + AndroidUtilities.dp(32));
                        canvas.drawBitmap(bitmap, rect1, rect2, null);
                    } else {
                        canvas.drawBitmap(bitmap, x, topOffset, null);
                    }
                }
                offset++;
            }
        } else {
            if (useClip) {
                canvas.restore();
            }
            return;
        }

        canvas.drawRect(0, topOffset, startX, getMeasuredHeight() - topOffset, paint2);
        canvas.drawRect(endX, topOffset, getMeasuredWidth(), getMeasuredHeight() - topOffset, paint2);

        canvas.drawLine(startX - AndroidUtilities.dp(4), topOffset + AndroidUtilities.dp(10), startX - AndroidUtilities.dp(4), getMeasuredHeight() - AndroidUtilities.dp(10) - topOffset, thumbPaint);
        canvas.drawLine(endX + AndroidUtilities.dp(4), topOffset + AndroidUtilities.dp(10), endX + AndroidUtilities.dp(4), getMeasuredHeight() - AndroidUtilities.dp(10) - topOffset, thumbPaint);

        if (useClip) {
            canvas.restore();
        } else {
            drawCorners(canvas, getMeasuredHeight() - topOffset * 2, getMeasuredWidth(), 0, topOffset);
        }
    }

    private SpoilerEffect vmFieldL, vmFieldR;
    private final Path vmFieldClip = new Path();
    private final RectF vmFieldRect = new RectF();

    /** The trimmed-off length stays as a faint shimmering particle field in the strip's tone (the spoiler's look),
     *  so the whole original length still reads. */
    private static final boolean VM_TRIMMED_FIELD = false;

    private void vmDrawTrimmedField(Canvas canvas, float l, float r, int top, float h) {
        if (!VM_TRIMMED_FIELD) return;
        vmStripRect(vmFieldRect);
        final boolean left = l - vmFieldRect.left >= 1f, right = vmFieldRect.right - r >= 1f;
        if (!left && !right) return;
        if (vmFieldL == null) {
            vmFieldL = new SpoilerEffect();
            vmFieldR = new SpoilerEffect();
            vmFieldL.setParentView(this);
            vmFieldR.setParentView(this);
        }
        final int tone = vmDust.averageColor(0xFF8E8E93);
        final int color = ColorUtils.setAlphaComponent(tone, 0x8C);
        canvas.save();
        vmFieldClip.rewind();
        vmFieldClip.addRoundRect(vmFieldRect, AndroidUtilities.dp(9), AndroidUtilities.dp(9), Path.Direction.CW);
        canvas.clipPath(vmFieldClip);
        if (left) {
            vmFieldL.setColor(color);
            vmFieldL.setBounds((int) vmFieldRect.left, top, (int) Math.ceil(l), (int) (top + h));
            vmFieldL.draw(canvas);
        }
        if (right) {
            vmFieldR.setColor(color);
            vmFieldR.setBounds((int) r, top, (int) Math.ceil(vmFieldRect.right), (int) (top + h));
            vmFieldR.draw(canvas);
        }
        canvas.restore();
    }

    private void drawVm(Canvas canvas) {
        final int topOffset = (getMeasuredHeight() - AndroidUtilities.dp(32)) >> 1;
        if (frames.isEmpty() && currentTask == null) {
            reloadFrames(0);
        }
        if (frames.isEmpty()) return;
        final float l = vmKeptL(), r = vmKeptR(), h = AndroidUtilities.dp(32);
        AndroidUtilities.rectTmp.set(l, topOffset, Math.max(l + h, r), topOffset + h);
        vmDrawTrimmedField(canvas, l, r, topOffset, h);
        canvas.save();
        vmClip.rewind();
        vmClip.addRoundRect(AndroidUtilities.rectTmp, Math.min(h / 2f, AndroidUtilities.dp(9)), Math.min(h / 2f, AndroidUtilities.dp(9)), Path.Direction.CW); // the voice track's corners
        canvas.clipPath(vmClip);
        if (!framesLoaded) {
            canvas.drawRect(AndroidUtilities.rectTmp, backgroundGrayPaint);
        }
        drawVmFrames(canvas, topOffset, null);
        canvas.restore();
        // white bars 10 dp in from the block's ends
        vmHandlePaint.setColor(0xFFFFFFFF);
        final float bw = AndroidUtilities.dpf2(3), bh = AndroidUtilities.dpf2(12), cy = topOffset + h / 2f;
        final float in = AndroidUtilities.dpf2(10);
        AndroidUtilities.rectTmp.set(l + in, cy - bh / 2f, l + in + bw, cy + bh / 2f);
        canvas.drawRoundRect(AndroidUtilities.rectTmp, bw / 2f, bw / 2f, vmHandlePaint);
        AndroidUtilities.rectTmp.set(r - in - bw, cy - bh / 2f, r - in, cy + bh / 2f);
        canvas.drawRoundRect(AndroidUtilities.rectTmp, bw / 2f, bw / 2f, vmHandlePaint);
        if (vmDust.isFlying() && vmDustHost != null) vmDustHost.invalidate();
    }

    private void drawCorners(Canvas canvas, int height, int width, int left, int top) {
        if (AndroidUtilities.dp(6) != roundCornersSize) {
            roundCornersSize = AndroidUtilities.dp(6);
            roundCornerBitmap = Bitmap.createBitmap(AndroidUtilities.dp(6), AndroidUtilities.dp(6), Bitmap.Config.ARGB_8888);
            Canvas bitmapCanvas = new Canvas(roundCornerBitmap);

            Paint xRefP = new Paint(Paint.ANTI_ALIAS_FLAG);
            xRefP.setColor(0);
            xRefP.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));

            bitmapCanvas.drawColor(Theme.getColor(Theme.key_chat_messagePanelBackground));
            bitmapCanvas.drawCircle(roundCornersSize, roundCornersSize, roundCornersSize, xRefP);
        }

        int sizeHalf = roundCornersSize >> 1;
        canvas.save();
        canvas.drawBitmap(roundCornerBitmap, left, top, null);
        canvas.rotate(-90,left + sizeHalf,top + height - sizeHalf);
        canvas.drawBitmap(roundCornerBitmap, left, top + height - roundCornersSize, null);
        canvas.restore();
        canvas.save();
        canvas.rotate(180,left + width - sizeHalf,top + height - sizeHalf);
        canvas.drawBitmap(roundCornerBitmap, left + width - roundCornersSize, top + height - roundCornersSize, null);
        canvas.restore();
        canvas.save();
        canvas.rotate(90, left + width - sizeHalf, top + sizeHalf);
        canvas.drawBitmap(roundCornerBitmap, left + width - roundCornersSize, top, null);
        canvas.restore();
    }

    public void setTimeHintView(TimeHintView timeHintView) {
        this.timeHintView = timeHintView;
    }

    public static class TimeHintView extends View {

        private Drawable tooltipBackground;
        private Drawable tooltipBackgroundArrow;
        private StaticLayout tooltipLayout;
        private TextPaint tooltipPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private long lastTime = -1;

        private float tooltipAlpha;
        private boolean showTooltip;
        private long showTooltipStartTime;
        private float cx;
        private float scale;
        private boolean show;

        public TimeHintView(Context context) {
            super(context);
            tooltipPaint.setTextSize(AndroidUtilities.dp(14));
            tooltipBackgroundArrow = ContextCompat.getDrawable(context, R.drawable.tooltip_arrow);
            tooltipBackground = Theme.createRoundRectDrawable(AndroidUtilities.dp(5), Theme.getColor(Theme.key_chat_gifSaveHintBackground));
            updateColors();
            setTime(0);
        }

        public void setTime(int timeInSeconds) {
            if (timeInSeconds != lastTime) {
                lastTime = timeInSeconds;
                String s = AndroidUtilities.formatShortDuration(timeInSeconds);
                tooltipLayout = new StaticLayout(s, tooltipPaint, (int) tooltipPaint.measureText(s), Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, true);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                    tooltipLayout.getHeight() + AndroidUtilities.dp(4) + tooltipBackgroundArrow.getIntrinsicHeight(),
                    MeasureSpec.EXACTLY
            ));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (tooltipLayout == null) {
                return;
            }
            if (show) {
                if (scale != 1f) {
                    scale += 0.12f;
                    if (scale > 1f) scale = 1f;
                    invalidate();
                }
            } else {
                if (scale != 0f) {
                    scale -= 0.12f;
                    if (scale < 0f) scale = 0f;
                    invalidate();
                }
                if (scale == 0f) {
                    return;
                }
            }
            int alpha = (int) (255 * (scale > 0.5f ? 1f : scale / 0.5f));

            canvas.save();
            canvas.scale(scale, scale, cx, getMeasuredHeight());
            canvas.translate(cx - tooltipLayout.getWidth() / 2f, 0);

            tooltipBackground.setBounds(
                    -AndroidUtilities.dp(8), 0,
                    tooltipLayout.getWidth() + AndroidUtilities.dp(8), (int) (tooltipLayout.getHeight() + AndroidUtilities.dpf2(4))
            );
            tooltipBackgroundArrow.setBounds(
                    tooltipLayout.getWidth() / 2 - tooltipBackgroundArrow.getIntrinsicWidth() / 2, (int) (tooltipLayout.getHeight() + AndroidUtilities.dpf2(4)),
                    tooltipLayout.getWidth() / 2 + tooltipBackgroundArrow.getIntrinsicWidth() / 2, (int) (tooltipLayout.getHeight() + AndroidUtilities.dpf2(4)) + tooltipBackgroundArrow.getIntrinsicHeight()
            );
            tooltipBackgroundArrow.setAlpha(alpha);
            tooltipBackground.setAlpha(alpha);
            tooltipPaint.setAlpha(alpha);

            tooltipBackgroundArrow.draw(canvas);
            tooltipBackground.draw(canvas);
            canvas.translate(0, AndroidUtilities.dpf2(1));
            tooltipLayout.draw(canvas);
            canvas.restore();
        }

        public void updateColors() {
            tooltipPaint.setColor(Theme.getColor(Theme.key_chat_gifSaveHintText));
            if (tooltipBackground != null) {
                Theme.setDrawableColor(tooltipBackground, Theme.getColor(Theme.key_chat_gifSaveHintBackground));
            } else {
                tooltipBackground = Theme.createRoundRectDrawable(AndroidUtilities.dp(5), Theme.getColor(Theme.key_chat_gifSaveHintBackground));
            }
            final int arrowColor = Theme.getColor(Theme.key_chat_gifSaveHintBackground);
            if (arrowColor != tooltipArrowColor || tooltipBackgroundArrow.getColorFilter() == null) {
                tooltipArrowColor = arrowColor;
                tooltipBackgroundArrow.setColorFilter(new PorterDuffColorFilter(arrowColor, PorterDuff.Mode.MULTIPLY));
            }
        }

        private int tooltipArrowColor;

        public void setCx(float v) {
            cx = v;
            invalidate();
        }

        public void show(boolean s) {
            show = s;
            invalidate();
        }
    }
}
