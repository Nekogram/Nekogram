package org.telegram.ui.Cells.Messages;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Layout;
import android.text.Spannable;
import android.text.StaticLayout;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.FileLog;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.AnimatedEmojiSpan;
import org.telegram.ui.Components.spoilers.SpoilerEffect;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;

/**
 * A service message's text in its stepped pill: the text's lines, spoilers and animated emoji, the pill's path and
 * bounds, and drawing both. Coordinates are the host's content ones; the host picks the text, its paint and width, and
 * the paint the pill is filled with.
 */
public final class ServiceMessageLayout {

    private static final int PILL_TOP = 4;

    private final View host;
    @Nullable
    private StaticLayout layout;
    private int width, height;
    private int x, y, layoutLeft;

    private final List<SpoilerEffect> spoilers = new ArrayList<>();
    private final Stack<SpoilerEffect> spoilersPool = new Stack<>();
    private boolean spoilersSuppressed;
    @Nullable
    private AnimatedEmojiSpan.EmojiGroupedSpans animatedEmoji;

    private final Path path = new Path();
    private boolean pathDirty = true;
    private int pillLeft, pillRight;
    private final ArrayList<Integer> lineWidths = new ArrayList<>();
    private final ArrayList<Integer> lineHeights = new ArrayList<>();
    private final RectF arcRect = new RectF();

    public ServiceMessageLayout(@NonNull View host) {
        this.host = host;
    }

    /**
     * Sets the text laid out for a host of the width, its lines starting at top. Lines wider than maxWidth are counted
     * as maxWidth; with measure false the text takes no room (a story repost shows the card alone). A left-aligned
     * layout is centred as a block by its widest line.
     */
    public void set(@NonNull StaticLayout layout, @Nullable CharSequence text, int hostWidth, int top, int maxWidth, boolean measure, boolean emojiInParent) {
        this.layout = layout;
        pathDirty = true;
        animatedEmoji = AnimatedEmojiSpan.update(AnimatedEmojiDrawable.CACHE_TYPE_MESSAGES, host, emojiInParent, animatedEmoji, layout);
        width = 0;
        height = 0;
        if (measure) {
            try {
                for (int a = 0, count = layout.getLineCount(); a < count; a++) {
                    final float lineWidth;
                    try {
                        lineWidth = Math.min(layout.getLineWidth(a), maxWidth);
                        height = (int) Math.max(height, Math.ceil(layout.getLineBottom(a)));
                    } catch (Exception e) {
                        FileLog.e(e);
                        return;
                    }
                    width = (int) Math.max(width, Math.ceil(lineWidth));
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        x = (hostWidth - width) / 2;
        y = top;
        layoutLeft = layout.getAlignment() == Layout.Alignment.ALIGN_CENTER ? (hostWidth - layout.getWidth()) / 2 : x;

        spoilersPool.addAll(spoilers);
        spoilers.clear();
        if (text instanceof Spannable) {
            SpoilerEffect.addSpoilers(host, layout, x, x + width, (Spannable) text, spoilersPool, spoilers, null);
        }
        for (SpoilerEffect spoiler : spoilers) {
            spoiler.setSuppressUpdates(spoilersSuppressed);
        }
    }

    /** No text: a card that writes its own takes its place. */
    public void clear() {
        layout = null;
        width = 0;
        height = 0;
        y = 0;
        pathDirty = true;
        spoilersPool.addAll(spoilers);
        spoilers.clear();
        AnimatedEmojiSpan.release(host, animatedEmoji);
        animatedEmoji = null;
    }

    @Nullable
    public StaticLayout getLayout() {
        return layout;
    }

    /** The widest line. */
    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getY() {
        return y;
    }

    public int getBottom() {
        return y + height;
    }

    /** The pill's left, as of its last build. */
    public int getPillLeft() {
        return pillLeft;
    }

    public int getPillRight() {
        return pillRight;
    }

    public boolean areSpoilersSuppressed() {
        return spoilersSuppressed;
    }

    public void setSpoilersSuppressed(boolean suppressed) {
        spoilersSuppressed = suppressed;
        for (SpoilerEffect spoiler : spoilers) {
            spoiler.setSuppressUpdates(suppressed);
        }
    }

    /** The text's character offset under the point, or -1 off the text's lines. */
    public int getOffsetAt(float px, float py) {
        if (layout == null || px < x || py < y || px > x + width || py > y + height) {
            return -1;
        }
        final float lx = px - layoutLeft;
        final int line = layout.getLineForVertical((int) (py - y));
        final float left = layout.getLineLeft(line);
        if (lx < left || lx > left + layout.getLineWidth(line)) {
            return -1;
        }
        return layout.getOffsetForHorizontal(line, lx);
    }

    public void attach(boolean emojiInParent) {
        animatedEmoji = AnimatedEmojiSpan.update(AnimatedEmojiDrawable.CACHE_TYPE_MESSAGES, host, emojiInParent, animatedEmoji, layout);
    }

    public void detach() {
        AnimatedEmojiSpan.release(host, animatedEmoji);
    }

    /** Builds the pill around the text, centred at centerX, if the text changed; returns whether it was built. */
    public boolean buildPathIfDirty(int hostWidth, int centerX) {
        if (!pathDirty) {
            return false;
        }
        pathDirty = false;
        pillLeft = hostWidth;
        pillRight = 0;
        buildPath(centerX, dp(PILL_TOP));
        return true;
    }

    /** Replaces the pill with a rounded box, bounds included, until the text changes. */
    public void setBox(@NonNull RectF box, float radius) {
        path.rewind();
        path.addRoundRect(box, radius, radius, Path.Direction.CW);
        pillLeft = (int) box.left;
        pillRight = (int) Math.ceil(box.right);
    }

    public int getPathTop() {
        return dp(PILL_TOP);
    }

    public void drawBackground(@NonNull Canvas canvas, @NonNull Paint background, @Nullable Paint dim) {
        canvas.drawPath(path, background);
        if (dim != null) {
            canvas.drawPath(path, dim);
        }
    }

    /** Draws the text; its animated emoji unless the host draws them outside the cell. */
    public void drawText(@NonNull Canvas canvas, boolean drawEmoji, @Nullable ColorFilter emojiColorFilter) {
        if (layout == null) {
            return;
        }
        canvas.save();
        canvas.translate(layoutLeft, y);
        canvas.save();
        SpoilerEffect.clipOutCanvas(canvas, spoilers);
        layout.draw(canvas);
        if (drawEmoji) {
            AnimatedEmojiSpan.drawAnimatedEmojis(canvas, layout, animatedEmoji, 0, spoilers, 0, 0, 0, 1f, emojiColorFilter);
        }
        canvas.restore();
        for (SpoilerEffect spoiler : spoilers) {
            spoiler.setColor(layout.getPaint().getColor());
            spoiler.draw(canvas);
        }
        canvas.restore();
    }

    public void drawEmoji(@NonNull Canvas canvas, @Nullable ColorFilter emojiColorFilter) {
        canvas.save();
        canvas.translate(layoutLeft, y);
        AnimatedEmojiSpan.drawAnimatedEmojis(canvas, layout, animatedEmoji, 0, spoilers, 0, 0, 0, 1f, emojiColorFilter);
        canvas.restore();
    }

    private void trackBounds() {
        pillLeft = (int) Math.min(pillLeft, arcRect.left);
        pillRight = (int) Math.max(pillRight, arcRect.right);
    }

    /** Walks down the right side of the lines and back up the left one: steps where a line is wider than its neighbour. */
    private void buildPath(int x, int y) {
        final StaticLayout layout = this.layout;
        lineWidths.clear();
        final int count = layout == null ? 0 : layout.getLineCount();
        final int corner = dp(11);
        final int cornerIn = dp(8);

        int prevLineWidth = 0;
        for (int a = 0; a < count; a++) {
            int lineWidth = (int) Math.ceil(layout.getLineWidth(a));
            if (a != 0) {
                int diff = prevLineWidth - lineWidth;
                if (diff > 0 && diff <= 1.5f * corner + cornerIn) {
                    lineWidth = prevLineWidth;
                }
            }
            lineWidths.add(lineWidth);
            prevLineWidth = lineWidth;
        }
        for (int a = count - 2; a >= 0; a--) {
            int lineWidth = lineWidths.get(a);
            int diff = prevLineWidth - lineWidth;
            if (diff > 0 && diff <= 1.5f * corner + cornerIn) {
                lineWidth = prevLineWidth;
            }
            lineWidths.set(a, lineWidth);
            prevLineWidth = lineWidth;
        }

        int previousLineBottom = 0;

        final int cornerOffset = dp(3);
        final int cornerInSmall = dp(6);
        final int cornerRest = corner - cornerOffset;

        lineHeights.clear();
        path.reset();
        path.moveTo(x, y);

        for (int a = 0; a < count; a++) {
            int lineWidth = lineWidths.get(a);
            int lineBottom = layout.getLineBottom(a);
            int nextLineWidth = a < count - 1 ? lineWidths.get(a + 1) : 0;

            int height = lineBottom - previousLineBottom;
            if (a == 0 || lineWidth > prevLineWidth) {
                height += dp(3);
            }
            if (a == count - 1 || lineWidth > nextLineWidth) {
                height += dp(3);
            }

            previousLineBottom = lineBottom;

            float startX = x + lineWidth / 2.0f;

            int innerCornerRad;
            if (a != count - 1 && lineWidth < nextLineWidth && a != 0 && lineWidth < prevLineWidth) {
                innerCornerRad = cornerInSmall;
            } else {
                innerCornerRad = cornerIn;
            }

            if (a == 0 || lineWidth > prevLineWidth) {
                arcRect.set(startX - cornerOffset - corner, y, startX + cornerRest, y + corner * 2);
                trackBounds();
                path.arcTo(arcRect, -90, 90);
            } else if (lineWidth < prevLineWidth) {
                arcRect.set(startX + cornerRest, y, startX + cornerRest + innerCornerRad * 2, y + innerCornerRad * 2);
                trackBounds();
                path.arcTo(arcRect, -90, -90);
            }
            y += height;
            if (a != count - 1 && lineWidth < nextLineWidth) {
                y -= dp(3);
                height -= dp(3);
            }
            if (a != 0 && lineWidth < prevLineWidth) {
                y -= dp(3);
                height -= dp(3);
            }
            lineHeights.add(height);

            if (a == count - 1 || lineWidth > nextLineWidth) {
                arcRect.set(startX - cornerOffset - corner, y - corner * 2, startX + cornerRest, y);
                trackBounds();
                path.arcTo(arcRect, 0, 90);
            } else if (lineWidth < nextLineWidth) {
                arcRect.set(startX + cornerRest, y - innerCornerRad * 2, startX + cornerRest + innerCornerRad * 2, y);
                trackBounds();
                path.arcTo(arcRect, 180, -90);
            }

            prevLineWidth = lineWidth;
        }
        for (int a = count - 1; a >= 0; a--) {
            prevLineWidth = a != 0 ? lineWidths.get(a - 1) : 0;
            int lineWidth = lineWidths.get(a);
            int nextLineWidth = a != count - 1 ? lineWidths.get(a + 1) : 0;
            float startX = x - lineWidth / 2;

            int innerCornerRad;
            if (a != count - 1 && lineWidth < nextLineWidth && a != 0 && lineWidth < prevLineWidth) {
                innerCornerRad = cornerInSmall;
            } else {
                innerCornerRad = cornerIn;
            }

            if (a == count - 1 || lineWidth > nextLineWidth) {
                arcRect.set(startX - cornerRest, y - corner * 2, startX + cornerOffset + corner, y);
                trackBounds();
                path.arcTo(arcRect, 90, 90);
            } else if (lineWidth < nextLineWidth) {
                arcRect.set(startX - cornerRest - innerCornerRad * 2, y - innerCornerRad * 2, startX - cornerRest, y);
                trackBounds();
                path.arcTo(arcRect, 90, -90);
            }

            y -= lineHeights.get(a);

            if (a == 0 || lineWidth > prevLineWidth) {
                arcRect.set(startX - cornerRest, y, startX + cornerOffset + corner, y + corner * 2);
                trackBounds();
                path.arcTo(arcRect, 180, 90);
            } else if (lineWidth < prevLineWidth) {
                arcRect.set(startX - cornerRest - innerCornerRad * 2, y, startX - cornerRest, y + innerCornerRad * 2);
                trackBounds();
                path.arcTo(arcRect, 0, -90);
            }
        }
        path.close();
    }
}
