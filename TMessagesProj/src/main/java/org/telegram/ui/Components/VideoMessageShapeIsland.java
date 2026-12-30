package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.utils.roundvideo.RoundVideoShapes;

/**
 * The shapes island: closed, a 52 dp glass circle with the
 * chosen shape's outline (lines 1.66); a tap opens it to the left into a 184 dp capsule with the four shapes (40 dp
 * each, inset 6), the chosen one filled blue, the others outlines coming out from behind it (spring 0.38 s, bounce
 * 0.2). A tap on a shape chooses it; the island closes 3 s after a choice, 4 s without one, or on a tap elsewhere.
 * The view itself is as wide as the open island; it draws its glass at the current width from its right edge.
 */
public class VideoMessageShapeIsland extends View {

    public interface Listener {
        void onShapeSelected(int shape);

        void onOpenChanged(float openWidthPx, boolean open);
    }

    public static final int CLOSED_DP = 44, OPEN_DP = 160;

    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private BlurredBackgroundDrawable glass;
    private Listener listener;
    private int selected;
    private boolean open;
    private float openK, openV;
    private long lastMs;
    private int idle = 0xFF404040, accent = 0xFF2C9BF0;
    private final Runnable closeRunnable = () -> setOpen(false);

    public VideoMessageShapeIsland(Context context) {
        super(context);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(AndroidUtilities.dpf2(1.6f));
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setGlass(BlurredBackgroundDrawable glass) {
        this.glass = glass;
        invalidate();
    }

    public void setColors(int idle, int accent) {
        this.idle = idle;
        this.accent = accent;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setSelected(int shape) {
        selected = shape;
        invalidate();
    }

    public int getSelectedShape() {
        return selected;
    }

    public boolean isOpen() {
        return open;
    }

    public void setOpen(boolean open) {
        if (this.open == open) return;
        this.open = open;
        removeCallbacks(closeRunnable);
        if (open) postDelayed(closeRunnable, 4000);
        lastMs = 0;
        invalidate();
        if (listener != null) listener.onOpenChanged(AndroidUtilities.dp(OPEN_DP), open);
    }

    /** The island's current width (the row makes room for it). */
    public float currentWidth() {
        return AndroidUtilities.dp(CLOSED_DP) + (AndroidUtilities.dp(OPEN_DP) - AndroidUtilities.dp(CLOSED_DP)) * openK;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final long now = SystemClock.uptimeMillis();
        final float dt = lastMs == 0 ? 1f / 60f : Math.min(0.033f, (now - lastMs) / 1000f);
        lastMs = now;
        // spring 0.38 s, bounce 0.2 (damping 0.8)
        final float w0 = (float) (2 * Math.PI / 0.38f), target = open ? 1f : 0f;
        openV += (w0 * w0 * (target - openK) - 2f * 0.8f * w0 * openV) * dt;
        openK += openV * dt;
        final boolean moving = Math.abs(openK - target) > 0.001f || Math.abs(openV) > 0.01f;
        if (!moving) {
            openK = target;
            openV = 0;
        }
        final float h = AndroidUtilities.dp(CLOSED_DP), inset = AndroidUtilities.dp(3);
        final float width = currentWidth();
        final float right = getWidth() - inset, left = right - width + inset * 0f;
        final float top = (getHeight() - h) / 2f;
        if (glass != null) {
            glass.setRadius(h / 2f);
            glass.setBounds((int) (right - width), (int) top, (int) right, (int) (top + h));
            glass.draw(canvas);
        }
        final float cy = top + h / 2f;
        final float slot = AndroidUtilities.dp(34), pad = AndroidUtilities.dp(5);
        // the shapes: the chosen one at the right end when closed; open, all four from the left, each 40 dp + room
        final float glyphR = AndroidUtilities.dpf2(8.7f);
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < RoundVideoShapes.COUNT; i++) {
                final boolean isSel = i == selected;
                if ((pass == 1) != isSel) continue; // the chosen one on top
                final float openX = right - width + pad + slot / 2f + (width - pad * 2 - slot) * (RoundVideoShapes.COUNT == 1 ? 0 : (float) i / (RoundVideoShapes.COUNT - 1));
                final float closedX = right - h / 2f;
                final float x = closedX + (openX - closedX) * openK;
                final float alpha = isSel ? 1f : Math.max(0f, Math.min(1f, openK * 1.4f - 0.2f));
                if (alpha <= 0) continue;
                RoundVideoShapes.outline(path, RoundVideoShapes.profile(i), x, cy, i == RoundVideoShapes.HEXAGON ? glyphR * 0.9f : glyphR);
                if (isSel && openK > 0.02f) {
                    fill.setColor(accent);
                    fill.setAlpha((int) (255 * openK));
                    canvas.drawPath(path, fill);
                }
                stroke.setColor(isSel ? ColorUtils.blendARGB(idle, accent, openK) : idle);
                stroke.setAlpha((int) (255 * alpha));
                canvas.drawPath(path, stroke);
            }
        }
        if (moving) invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        final float h = AndroidUtilities.dp(CLOSED_DP);
        final float right = getWidth() - AndroidUtilities.dp(3), width = currentWidth();
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            return event.getX() >= right - width - AndroidUtilities.dp(4);
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            if (!open) {
                setOpen(true);
            } else {
                final float pad = AndroidUtilities.dp(5), slot = AndroidUtilities.dp(34);
                final float rel = (event.getX() - (right - width + pad)) / Math.max(1f, width - pad * 2);
                final int i = Math.max(0, Math.min(RoundVideoShapes.COUNT - 1, Math.round(rel * (RoundVideoShapes.COUNT - 1))));
                if (i != selected) {
                    selected = i;
                    if (listener != null) listener.onShapeSelected(i);
                    try {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    } catch (Exception ignore) {
                    }
                    removeCallbacks(closeRunnable);
                    postDelayed(closeRunnable, 2800);
                } else {
                    setOpen(false);
                }
            }
            invalidate();
            return true;
        }
        return true;
    }
}
