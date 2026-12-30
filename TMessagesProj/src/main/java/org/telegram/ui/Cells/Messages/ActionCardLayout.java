package org.telegram.ui.Cells.Messages;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.ui.Cells.ChatActionCell;

/**
 * A card a {@link ChatActionCell} draws under its text: the cell places it, fills its service background and
 * passes it touches; the card lays out and draws its own content with its origin at (0, 0).
 */
public interface ActionCardLayout {

    float getWidth();

    float getHeight();

    void attach();

    void detach();

    void draw(@NonNull Canvas canvas);

    /** Content that may spill over the neighbouring rows, drawn by the list when the cell can't. */
    default void drawOutbounds(@NonNull Canvas canvas) {}

    /** (x, y): the card's origin in the cell's view coordinates. */
    boolean onTouchEvent(float x, float y, @NonNull MotionEvent event);

    /** The card's top in the cell's content, under a text that ends at textBottom. */
    default float getTop(int textBottom) {
        return textBottom + dp(16);
    }

    /** The cell's height under the card. */
    default int getBottomPadding() {
        return dp(8);
    }

    /** The card takes the place of the service text, which the cell then doesn't lay out. */
    default boolean replacesText() {
        return false;
    }

    /** The card's service background in its own coordinates. */
    default void getBackgroundRect(@NonNull RectF rect) {
        rect.set(0, 0, getWidth(), getHeight());
    }

    /** Fills the background at rect, in the cell's coordinates; dim, when set, darkens it on top. */
    default void drawBackground(@NonNull Canvas canvas, @NonNull RectF rect, @NonNull Paint background, @Nullable Paint dim) {
        canvas.drawRoundRect(rect, dp(16), dp(16), background);
    }
}
