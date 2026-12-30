package org.telegram.ui.Cells.Messages;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.text.Layout;
import android.text.Spannable;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.DynamicDrawableSpan;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatActionCell;

/**
 * A suggested post's agreement: {@link ChatItemType#ACTION_POST_APPROVAL}. Its terms are a left-aligned list under an
 * "agreement reached" title, in a rounded box instead of the pill.
 */
public class ChatPostApprovalActionCell extends ChatActionCell {

    @Nullable
    private StaticLayout titleLayout;
    private int titleHeight;
    private final RectF boxRect = new RectF();

    public ChatPostApprovalActionCell(Context context, boolean canDrawInParent, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context, canDrawInParent, resourcesProvider);
    }

    @NonNull
    @Override
    public ChatItemType getItemType() {
        return ChatItemType.ACTION_POST_APPROVAL;
    }

    @NonNull
    @Override
    protected TextPaint getTextLayoutPaint() {
        return showsOwnKind() ? (TextPaint) getThemedPaint(Theme.key_paint_chatActionText3) : super.getTextLayoutPaint();
    }

    @Override
    protected int getTextMaxWidth(int maxWidth) {
        return showsOwnKind() ? Math.min(maxWidth - dp(isSideMenued ? 28 : 82), dp(272)) : maxWidth;
    }

    @NonNull
    @Override
    protected StaticLayout createTextLayout(@NonNull CharSequence text, @NonNull TextPaint paint, int maxWidth) {
        titleLayout = null;
        titleHeight = 0;
        if (!showsOwnKind()) {
            return super.createTextLayout(text, paint, maxWidth);
        }
        text = replaceTermsEmoji(text, paint);
        final CharSequence title = Emoji.replaceEmoji(AndroidUtilities.replaceTags(LocaleController.getString(R.string.SuggestionAgreementReached)), paint.getFontMetricsInt(), false, null, DynamicDrawableSpan.ALIGN_BOTTOM, 1, 0);
        titleLayout = new StaticLayout(title, paint, maxWidth, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
        titleHeight = titleLayout.getHeight() + dp(12);
        return new StaticLayout(text, paint, maxWidth, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
    }

    /**
     * A suggested post's terms, here or in its notice card, draw their emoji smaller than the text: the message's own
     * emoji spans are replaced in place.
     */
    @NonNull
    static CharSequence replaceTermsEmoji(@NonNull CharSequence text, @NonNull TextPaint paint) {
        if (text instanceof Spannable) {
            final Spannable spannable = (Spannable) text;
            for (Emoji.EmojiSpan span : spannable.getSpans(0, spannable.length(), Emoji.EmojiSpan.class)) {
                spannable.removeSpan(span);
            }
        }
        return Emoji.replaceEmoji(text, paint.getFontMetricsInt(), false, null, DynamicDrawableSpan.ALIGN_BOTTOM, 0.85f, 0);
    }

    @Override
    protected int getTextTopOffset() {
        return titleLayout != null ? titleHeight + dp(11) : 0;
    }

    @Override
    protected int getCardExtraHeight() {
        return titleLayout != null ? titleHeight + dp(24) : 0;
    }

    @Nullable
    @Override
    protected RectF getBackgroundBox(int top) {
        if (titleLayout == null) {
            return null;
        }
        final int x = getMeasuredWidth() / 2;
        boxRect.set(x - getTextWidth() / 2f - dp(17), top, x + getTextWidth() / 2f + dp(17), top + getTextHeight() + titleHeight + dp(28));
        return boxRect;
    }

    @Override
    protected void drawCard(@NonNull Canvas canvas) {
        if (titleLayout == null) {
            return;
        }
        canvas.save();
        canvas.translate((getLayoutWidth() - titleLayout.getWidth()) / 2, getTextY() - titleHeight);
        titleLayout.draw(canvas);
        canvas.restore();
    }
}
