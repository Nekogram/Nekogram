package org.telegram.ui.Components.voip;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.LayoutTransition;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RenderNode;
import android.os.Build;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.TypefaceSpan;
import org.telegram.ui.Dictation.DictationTextAnimator;

import java.util.ArrayList;

/** Group call live captions: a bubble per sentence, in the call messages' style but left-aligned, so a growing
 *  sentence reads from a fixed start. The newest at the bottom; the words form like dictated ones. */
public class LiveCaptionsView extends LinearLayout {

    private static final int MAX_BUBBLES = 3;
    private static final long KEEP_ENDED = 5000; // ms an ended sentence stays

    private final ArrayList<CaptionCell> cells = new ArrayList<>();
    private RenderNode renderNode;
    private float renderNodeScale;
    private View blurRoot;
    private Runnable onContentHeightChanged;
    private int contentHeight;

    public LiveCaptionsView(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.BOTTOM);
        setPadding(dp(22), 0, dp(22), 0);
        setClipToPadding(false);

        final LayoutTransition t = new LayoutTransition();
        t.enableTransitionType(LayoutTransition.CHANGING);
        t.setDuration(320);
        t.setInterpolator(LayoutTransition.CHANGING, CubicBezierInterpolator.EASE_OUT_QUINT);
        t.setInterpolator(LayoutTransition.CHANGE_APPEARING, CubicBezierInterpolator.EASE_OUT_QUINT);
        t.setInterpolator(LayoutTransition.CHANGE_DISAPPEARING, CubicBezierInterpolator.EASE_OUT_QUINT);
        t.setAnimator(LayoutTransition.APPEARING, ObjectAnimator.ofPropertyValuesHolder((Object) null,
            PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, .6f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, .6f, 1f)));
        t.setInterpolator(LayoutTransition.APPEARING, CubicBezierInterpolator.EASE_OUT_QUINT);
        t.setAnimator(LayoutTransition.DISAPPEARING, ObjectAnimator.ofFloat((View) null, View.ALPHA, 1f, 0f));
        t.setStartDelay(LayoutTransition.APPEARING, 0);
        t.setStartDelay(LayoutTransition.CHANGE_APPEARING, 0);
        t.setStartDelay(LayoutTransition.DISAPPEARING, 0);
        t.setStartDelay(LayoutTransition.CHANGE_DISAPPEARING, 0);
        setLayoutTransition(t);
    }

    public void setRenderNode(View blurRoot, RenderNode renderNode, float scale) {
        this.blurRoot = blurRoot;
        this.renderNode = renderNode;
        this.renderNodeScale = scale;
    }

    /** {@code r} when the height the bubbles take from the bottom changes (the messages list moves up by it). */
    public void setOnContentHeightChanged(Runnable r) {
        onContentHeightChanged = r;
    }

    public int getContentHeight() {
        return contentHeight;
    }

    /** Sentence {@code id} of {@code peerId} reads {@code text}; {@code ended}: it is complete. */
    public void setCaption(int currentAccount, long peerId, long id, String text, boolean ended) {
        CaptionCell cell = null;
        for (CaptionCell c : cells) {
            if (c.id == id) {
                cell = c;
                break;
            }
        }
        if (cell == null) {
            if (text == null || text.trim().isEmpty()) return;
            cell = new CaptionCell(getContext(), id);
            cell.setPeer(currentAccount, peerId);
            cells.add(cell);
            addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
            while (cells.size() > MAX_BUBBLES) {
                removeCell(cells.get(0));
            }
        }
        cell.setText(text);
        cell.ended = ended;
        cell.updated = SystemClock.uptimeMillis();
        scheduleCleanup();
    }

    public void clear() {
        for (CaptionCell c : new ArrayList<>(cells)) removeCell(c);
    }

    private void removeCell(CaptionCell c) {
        cells.remove(c);
        removeView(c);
    }

    private final Runnable cleanup = () -> {
        final long now = SystemClock.uptimeMillis();
        for (CaptionCell c : new ArrayList<>(cells)) {
            if (c.ended && now - c.updated > KEEP_ENDED) removeCell(c);
        }
        scheduleCleanup();
    };

    private void scheduleCleanup() {
        removeCallbacks(cleanup);
        if (!cells.isEmpty()) postDelayed(cleanup, 500);
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        super.dispatchDraw(canvas);
        float top = getHeight();
        for (int i = 0; i < getChildCount(); i++) {
            final View v = getChildAt(i);
            if (v.getVisibility() == VISIBLE && v.getAlpha() > 0f) top = Math.min(top, v.getY() - dp(6));
        }
        final int h = Math.max(0, Math.round(getHeight() - top));
        if (h != contentHeight) {
            contentHeight = h;
            if (onContentHeightChanged != null) post(onContentHeightChanged);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        return false;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(cleanup);
    }

    private class CaptionCell extends ViewGroup {

        private static final int TEXT_MARGIN_START = 32, TEXT_MARGIN_END = 12, TEXT_MARGIN_VERTICAL = 4;
        private static final int TEXT_BASELINE = 19, MINIMAL_HEIGHT = 28, BUBBLE_RADIUS = 14;
        private static final int AVATAR_RADIUS = 11, AVATAR_X = 4, AVATAR_Y = 3;

        final long id;
        boolean ended;
        long updated;

        private final ImageReceiver avatar = new ImageReceiver(this);
        private final TextView textView;
        private final DictationTextAnimator animator;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final AnimatedFloat bubbleWidth = new AnimatedFloat(this, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final AnimatedFloat bubbleHeight = new AnimatedFloat(this, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final RectF bubble = new RectF();
        private final Path bubblePath = new Path();
        private int nameLength;
        private int targetWidth, targetHeight;
        private boolean measured;

        CaptionCell(Context context, long id) {
            super(context);
            this.id = id;
            textView = new TextView(context);
            textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            textView.setTextColor(Color.WHITE);
            textView.setIncludeFontPadding(false);
            addView(textView);
            animator = new DictationTextAnimator(textView);
            animator.setColors(0xFF6BB9FF, Color.WHITE, true);
            avatar.setRoundRadius(dp(AVATAR_RADIUS));
            bgPaint.setColor(0xFF2B333B);
            setWillNotDraw(false);
        }

        void setPeer(int currentAccount, long peerId) {
            final TLObject userOrChat = MessagesController.getInstance(currentAccount).getUserOrChat(peerId);
            String name;
            if (userOrChat instanceof TLRPC.User) {
                name = UserObject.getFirstName((TLRPC.User) userOrChat);
            } else if (userOrChat instanceof TLRPC.Chat) {
                name = ((TLRPC.Chat) userOrChat).title;
            } else {
                name = "";
            }
            final AvatarDrawable avatarDrawable = new AvatarDrawable();
            avatarDrawable.setInfo(currentAccount, userOrChat);
            avatar.setForUserOrChat(userOrChat, avatarDrawable);

            final SpannableStringBuilder ssb = new SpannableStringBuilder(name);
            ssb.setSpan(new TypefaceSpan(AndroidUtilities.bold()), 0, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ssb.append("  ");
            nameLength = ssb.length();
            textView.setText(ssb, TextView.BufferType.EDITABLE);
        }

        void setText(String text) {
            animator.setRegionText(nameLength, text == null ? "" : text.trim());
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int width = MeasureSpec.getSize(widthMeasureSpec);
            final int maxText = width - dp(TEXT_MARGIN_START + TEXT_MARGIN_END);
            textView.measure(MeasureSpec.makeMeasureSpec(Math.max(0, maxText), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            targetWidth = textView.getMeasuredWidth() + dp(TEXT_MARGIN_START + TEXT_MARGIN_END);
            targetHeight = Math.max(dp(MINIMAL_HEIGHT), textView.getMeasuredHeight() + dp(TEXT_MARGIN_VERTICAL * 2));
            setMeasuredDimension(width, targetHeight);
            if (!measured) {
                measured = true;
                bubbleWidth.set(targetWidth, true);
                bubbleHeight.set(targetHeight, true);
            }
            invalidate();
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            final android.text.Layout layout = textView.getLayout();
            final int y = dp(TEXT_BASELINE) - (layout != null && layout.getLineCount() > 0 ? layout.getLineBaseline(0) : 0);
            textView.layout(dp(TEXT_MARGIN_START), y, dp(TEXT_MARGIN_START) + textView.getMeasuredWidth(), y + textView.getMeasuredHeight());
            avatar.setImageCoords(dp(AVATAR_X), dp(AVATAR_Y), dp(AVATAR_RADIUS * 2), dp(AVATAR_RADIUS * 2));
            setPivotX(0); // appears from its avatar's corner
            setPivotY(b - t);
        }

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            final float w = bubbleWidth.set(targetWidth), h = bubbleHeight.set(targetHeight);
            bubble.set(0, 0, w, h);
            bubblePath.rewind();
            bubblePath.addRoundRect(bubble, dp(BUBBLE_RADIUS), dp(BUBBLE_RADIUS), Path.Direction.CW);

            canvas.drawPath(bubblePath, bgPaint);
            if (Build.VERSION.SDK_INT >= 29 && renderNode != null && canvas.isHardwareAccelerated()) {
                float x = 0, y = 0;
                View view = this;
                boolean found = true;
                while (view != blurRoot) {
                    x += view.getX();
                    y += view.getY();
                    final ViewParent parent = view.getParent();
                    if (!(parent instanceof View)) {
                        found = false;
                        break;
                    }
                    view = (View) parent;
                }
                if (found) {
                    canvas.save();
                    canvas.clipPath(bubblePath);
                    canvas.translate(-x, -y);
                    canvas.scale(renderNodeScale, renderNodeScale);
                    canvas.drawRenderNode(renderNode);
                    canvas.restore();
                }
            }

            canvas.save();
            canvas.clipPath(bubblePath);
            super.dispatchDraw(canvas);
            canvas.restore();
            avatar.draw(canvas);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            avatar.onAttachedToWindow();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            avatar.onDetachedFromWindow();
        }
    }
}
