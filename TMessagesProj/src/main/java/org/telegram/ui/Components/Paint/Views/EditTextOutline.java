package org.telegram.ui.Components.Paint.Views;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.CornerPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.text.InputType;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CornerPath;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.EditTextBoldCursor;

public class EditTextOutline extends EditTextBoldCursor {

    private Canvas mCanvas = new Canvas();
    private TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap mCache;
    private boolean mUpdateCachedBitmap;
    private int mStrokeColor;
    private float mStrokeWidth;
    private int mFrameColor;
    private CornerPath path = new CornerPath();

    private RectF[] lines;
    public RectF framePadding;
    private boolean isFrameDirty;

    public EditTextOutline(Context context) {
        super(context);

        mStrokeColor = Color.TRANSPARENT;
        setInputType(getInputType() | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);

        mUpdateCachedBitmap = true;
        isFrameDirty = true;
        setFrameRoundRadius(dp(16));
        textPaint.setStyle(Paint.Style.FILL_AND_STROKE);
    }

    private float lastFrameRoundRadius;
    private void setFrameRoundRadius(float roundRadius) {
        if (Math.abs(lastFrameRoundRadius - roundRadius) > 0.1f) {
            paint.setPathEffect(new CornerPathEffect(lastFrameRoundRadius = roundRadius));
        }
    }

    protected void onTextChanged(CharSequence text, int start, int before, int after) {
        super.onTextChanged(text, start, before, after);
        mUpdateCachedBitmap = true;
        isFrameDirty = true;
    }

    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            mUpdateCachedBitmap = true;
            isFrameDirty = true;
            if (mCache != null) {
                mCache.recycle();
            }
            mCache = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        } else {
            mCache = null;
        }
    }

    @Override
    protected void onScrollChanged(int horiz, int vert, int oldHoriz, int oldVert) {
        super.onScrollChanged(horiz, vert, oldHoriz, oldVert);
        if (horiz != oldHoriz) {
            isFrameDirty = true; // the frame is clamped to the visible part
            invalidate();
        }
    }

    @Override
    public void setGravity(int gravity) {
        super.setGravity(gravity);
        mUpdateCachedBitmap = true;
        isFrameDirty = true;
        invalidate();
    }

    public void setStrokeColor(int strokeColor) {
        mStrokeColor = strokeColor;
        mUpdateCachedBitmap = true;
        invalidate();
    }

    public void setFrameColor(int frameColor) {
        if (mFrameColor == 0 && frameColor != 0) {
            setPadding(dp(7 + 12), dp(7), dp(7 + 12), dp(7));
            setCursorColor(0xffffffff);
//            setCursorColor(0xff000000);
        } else if (mFrameColor != 0 && frameColor == 0) {
            setPadding(dp(7), dp(7), dp(7), dp(7));
            setCursorColor(0xffffffff);
        }
        mFrameColor = frameColor;

        if (mFrameColor != 0) {
            float lightness = AndroidUtilities.computePerceivedBrightness(mFrameColor);
            if (lightness == 0) {
                lightness = Color.red(mFrameColor) / 255.0f;
            }
            if (lightness > 0.87) {
                setTextColor(0xff000000);
            } else {
                setTextColor(0xffffffff);
            }
            isFrameDirty = true;
        }
        mUpdateCachedBitmap = true;
        invalidate();
    }

    public void setStrokeWidth(float strokeWidth) {
        mStrokeWidth = strokeWidth;
        mUpdateCachedBitmap = true;
        invalidate();
    }

    @SuppressLint("DrawAllocation")
    protected void onDraw(Canvas canvas) {
        if (mCache != null && mStrokeColor != Color.TRANSPARENT) {
            if (mUpdateCachedBitmap) {
                final int w = getMeasuredWidth() - getPaddingLeft() - getPaddingRight();
                final int h = getMeasuredHeight();
                final CharSequence text = getText();

                mCanvas.setBitmap(mCache);
                mCanvas.drawColor(0, PorterDuff.Mode.CLEAR);

                float strokeWidth = mStrokeWidth > 0 ? mStrokeWidth : (float) Math.ceil(getTextSize() / 11.5f);
                textPaint.setStrokeWidth(strokeWidth);
                textPaint.setColor(mStrokeColor);
                textPaint.setTextSize(getTextSize());
                textPaint.setTypeface(getTypeface());
                textPaint.setStyle(Paint.Style.FILL_AND_STROKE);

                Layout.Alignment alignment = Layout.Alignment.ALIGN_NORMAL;
                if (getLayout() != null) {
                    alignment = getLayout().getAlignment();
                }
                StaticLayout sl = new StaticLayout(text, textPaint, w, alignment, 1, 0, true);

                mCanvas.save();
                float ty = (h - getPaddingTop() - getPaddingBottom() - sl.getHeight()) / 2.0f;
                mCanvas.translate(getPaddingLeft(), ty + getPaddingTop());
                sl.draw(mCanvas);
                mCanvas.restore();

                mUpdateCachedBitmap = false;
            }
            canvas.drawBitmap(mCache, 0, 0, textPaint);
        }
        if (mFrameColor != 0) {
            canvas.save();
            canvas.translate(getPaddingLeft(), getPaddingTop());
            paint.setColor(mFrameColor);
            Layout layout = getLayout();
            if (layout == null) {
                super.onDraw(canvas);
                return;
            }
            if (lines == null || lines.length != layout.getLineCount()) {
                lines = new RectF[layout.getLineCount()];
                isFrameDirty = true;
            }
            if (isFrameDirty) {
                isFrameDirty = false;
                for (int i = 0; i < layout.getLineCount(); i++) {
                    if (lines[i] == null) {
                        lines[i] = new RectF();
                    }
                    lines[i].set(layout.getLineLeft(i), layout.getLineTop(i), layout.getLineRight(i), layout.getLineBottom(i));

                    if (lines[i].width() > dp(1)) {
                        // (with a highlight of the word being said: as far from it at the sides as above and below it)
                        lines[i].inset(tallFrame ? -getTextSize() * (SPOKEN_PADDING + SPOKEN_FRAME_GAP) : -getTextSize() / 3f, 0);
                        lines[i].top += AndroidUtilities.dpf2(1.2f);
                        lines[i].bottom += AndroidUtilities.dpf2(1);
                        // within the view; a single-line text (captions) lies on an endless line the view is scrolled along
                        lines[i].left = Math.max(getScrollX() - getPaddingLeft(), lines[i].left);
                        lines[i].right = Math.min(getScrollX() + getWidth() - getPaddingLeft(), lines[i].right);
                    } else {
                        lines[i].left = lines[i].right;
                    }

                    if (tallFrame && lines[i].width() > 0) {
                        // room above and below the highlight of the word being said (see spokenWordRect)
                        final Paint.FontMetrics fm = getPaint().getFontMetrics();
                        final float base = layout.getLineBaseline(i), gap = getTextSize() * (SPOKEN_PADDING + SPOKEN_FRAME_GAP);
                        lines[i].top = Math.max(-getPaddingTop(), base + fm.ascent * SPOKEN_ASCENT - gap);
                        lines[i].bottom = Math.min(getHeight() - getPaddingTop(), base + fm.descent * SPOKEN_DESCENT + gap);
                    }

                    if (i > 0 && lines[i - 1].width() > 0) {
                        lines[i - 1].bottom = lines[i].top;
                    }
                }
                if (framePadding == null) {
                    framePadding = new RectF();
                }
                framePadding.left = getMeasuredWidth();
                framePadding.top = getMeasuredHeight();
                framePadding.bottom = 0;
                framePadding.right = 0;
                for (int i = 0; i < lines.length; ++i) {
                    framePadding.left = Math.min(framePadding.left, getPaddingLeft() + lines[i].left);
                    framePadding.top = Math.min(framePadding.top, getPaddingTop() + lines[i].top);
                    framePadding.right = Math.max(framePadding.right, getPaddingLeft() + lines[i].right);
                    framePadding.bottom = Math.max(framePadding.bottom, getPaddingTop() + lines[i].bottom);
                }
                framePadding.right = getMeasuredWidth() - framePadding.right;
                framePadding.bottom = getMeasuredHeight() - framePadding.bottom;
            }
            path.rewind();
            float r = getTextSize() / 3f, mr = r * 1.5f;
            for (int i = 1; i < lines.length; ++i) {
                RectF above = lines[i - 1];
                RectF line = lines[i];
                if (above.width() < dp(1) || line.width() < dp(1)) {
                    continue;
                }
                boolean traceback = false;
                if (Math.abs(above.left - line.left) < mr) {
                    line.left = above.left = Math.min(line.left, above.left);
                    traceback = true;
                }
                if (Math.abs(above.right - line.right) < mr) {
                    line.right = above.right = Math.max(line.right, above.right);
                    traceback = true;
                }
                if (traceback) {
                    for (int j = i; j >= 1; --j) {
                        above = lines[j - 1];
                        line = lines[j];
                        if (above.width() < dp(1) || line.width() < dp(1)) {
                            continue;
                        }
                        if (Math.abs(above.left - line.left) < mr) {
                            line.left = above.left = Math.min(line.left, above.left);
                        }
                        if (Math.abs(above.right - line.right) < mr) {
                            line.right = above.right = Math.max(line.right, above.right);
                        }
                    }
                }
            }
            for (int i = 0; i < lines.length; ++i) {
                if (lines[i].width() == 0) {
                    continue;
                }
                path.addRect(lines[i], Path.Direction.CW);
            }
            path.closeRects();
            setFrameRoundRadius(r);
            canvas.drawPath(path, paint);
            canvas.restore();
        } else {
            framePadding = null;
        }
        drawSpokenWord(canvas);
        super.onDraw(canvas);
    }

    // ---------------------------------------------------------------- the word being said (video captions)
    // As in voice messages (ChatMessageCell.drawSpokenWord): a rounded highlight behind the word, scaling 0.75 → 1 as it
    // fades in, and sliding to the next word of the line with a 1 → 0.8 → 1 bounce. Here it's a function of the video's
    // time alone, so the preview (playing, paused, seeking) and the exported video's frames draw the same thing.

    private static final long SPOKEN_APPEAR_MS = 220, SPOKEN_MOVE_MS = 240;
    // the highlight goes around the word's letters (this much of the font's ascent and descent: its ascenders and
    // descenders, not the room above and below them) with the same padding on all four sides; a frame keeps a gap from it
    private static final float SPOKEN_ASCENT = .86f, SPOKEN_DESCENT = .9f, SPOKEN_PADDING = .14f, SPOKEN_FRAME_GAP = .12f;

    private boolean tallFrame;

    /** The frame (the framed styles) is as tall as the spoken word's highlight needs, for a text that has one. */
    public void setTallFrame(boolean tall) {
        if (tallFrame == tall) return;
        tallFrame = tall;
        isFrameDirty = true;
        invalidate();
    }
    private static final int SPOKEN_NONE = -1, SPOKEN_ANIMATING = -2;

    private int[] spokenWords; // 4 ints a word: char start, char end (in the text), start ms, end ms
    private long spokenTime;
    private int spokenDrawn = Integer.MIN_VALUE;
    private Paint spokenPaint;
    private final Path spokenPath = new Path();
    private final RectF spokenRect = new RectF(), spokenFrom = new RectF();

    /** The text's words with their times (null: no highlight). */
    public void setSpokenWords(int[] words) {
        if (spokenWords == words) return;
        spokenWords = words;
        spokenDrawn = Integer.MIN_VALUE;
        invalidate();
    }

    /** The video's time now; true when what is drawn changes with it (the view is invalidated then). */
    public boolean setSpokenTime(long ms) {
        spokenTime = ms;
        if (spokenWords == null) return false;
        final int index = spokenIndex(ms);
        final int state = index < 0 ? SPOKEN_NONE : ms - spokenWords[index * 4 + 2] < Math.max(SPOKEN_APPEAR_MS, SPOKEN_MOVE_MS) ? SPOKEN_ANIMATING : index;
        if (state == spokenDrawn && state != SPOKEN_ANIMATING) return false;
        spokenDrawn = state;
        invalidate();
        return true;
    }

    /** The last word begun: it stays lit through the pause after it. */
    private int spokenIndex(long ms) {
        int index = -1;
        for (int i = 0; i * 4 + 3 < spokenWords.length; ++i) {
            if (spokenWords[i * 4 + 2] > ms) break;
            index = i;
        }
        return index;
    }

    private boolean spokenWordRect(Layout layout, int index, RectF out) {
        final int start = spokenWords[index * 4], end = spokenWords[index * 4 + 1];
        if (start < 0 || start >= end || end > layout.getText().length()) return false;
        spokenPath.rewind();
        layout.getSelectionPath(start, end, spokenPath);
        spokenPath.computeBounds(out, false);
        if (out.isEmpty()) return false;
        final Paint.FontMetrics fm = getPaint().getFontMetrics();
        final float base = layout.getLineBaseline(layout.getLineForOffset(start)), padding = getTextSize() * SPOKEN_PADDING;
        out.set(out.left - padding, base + fm.ascent * SPOKEN_ASCENT - padding, out.right + padding, base + fm.descent * SPOKEN_DESCENT + padding);
        return true;
    }

    private void drawSpokenWord(Canvas canvas) {
        final Layout layout = getLayout();
        if (spokenWords == null || layout == null) return;
        final int index = spokenIndex(spokenTime);
        if (index < 0 || !spokenWordRect(layout, index, spokenRect)) return;
        final long dt = spokenTime - spokenWords[index * 4 + 2];
        float scale = 1f, alpha = 1f;
        if (index > 0 && spokenWordRect(layout, index - 1, spokenFrom) && Math.abs(spokenFrom.centerY() - spokenRect.centerY()) < 1f) {
            // the next word of the line: slides there, shrinking to 0.8 halfway and back to 1 as it lands
            if (dt < SPOKEN_MOVE_MS) {
                final float t = dt / (float) SPOKEN_MOVE_MS;
                final float e = CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(t);
                spokenRect.set(
                    AndroidUtilities.lerp(spokenFrom.left, spokenRect.left, e),
                    AndroidUtilities.lerp(spokenFrom.top, spokenRect.top, e),
                    AndroidUtilities.lerp(spokenFrom.right, spokenRect.right, e),
                    AndroidUtilities.lerp(spokenFrom.bottom, spokenRect.bottom, e)
                );
                scale = 1f - .2f * (float) Math.sin(Math.PI * e); // on the same curve as the slide
            }
        } else {
            // the first word (of the caption, of a line): appears, 0.75 → 1 as it fades in
            final float v = CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(Math.min(1f, dt / (float) SPOKEN_APPEAR_MS));
            scale = .75f + .25f * v;
            alpha = v;
        }
        if (spokenPaint == null) spokenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        spokenPaint.setColor(Theme.multAlpha(getCurrentTextColor(), .3f * alpha));
        final float r = getTextSize() * .25f;
        canvas.save();
        canvas.translate(getPaddingLeft(), getPaddingTop());
        canvas.scale(scale, scale, spokenRect.centerX(), spokenRect.centerY());
        canvas.drawRoundRect(spokenRect, r, r, spokenPaint);
        canvas.restore();
    }

    @Override
    public boolean onTextContextMenuItem(int id) {
        return super.onTextContextMenuItem(id);
    }
}