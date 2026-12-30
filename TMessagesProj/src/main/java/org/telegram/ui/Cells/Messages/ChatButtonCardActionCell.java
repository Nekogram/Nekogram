package org.telegram.ui.Cells.Messages;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.ButtonBounce;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Stories.StoriesUtilities;

/**
 * A service message with a {@link ButtonCardActionLayout}: a picture, a title and a text over a button. The card draws
 * in the cell's own image receiver, which the photo viewer opens from, and the button's ripple is a child view.
 */
public abstract class ChatButtonCardActionCell extends ChatCardActionCell {

    final View rippleView;
    @Nullable
    private ButtonCardActionLayout buttonCard;
    private final ImageReceiver imageReceiver = new ImageReceiver(this);
    final AvatarDrawable avatarDrawable = new AvatarDrawable();
    final StoriesUtilities.AvatarStoryParams avatarStoryParams = new StoriesUtilities.AvatarStoryParams(false);

    ChatButtonCardActionCell(Context context, boolean canDrawInParent, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context, canDrawInParent, resourcesProvider);
        imageReceiver.setRoundRadius(AndroidUtilities.roundMessageSize / 2);
        avatarStoryParams.drawSegments = false;
        rippleView = new View(context);
        rippleView.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(Color.BLACK, .1f), Theme.RIPPLE_MASK_ROUNDRECT_6DP, dp(16)));
        rippleView.setVisibility(GONE);
        addView(rippleView);
    }

    /** The press scale the card's button shares with the cell. */
    @NonNull
    ButtonBounce getBounce() {
        return bounce;
    }

    /** The dim over the cell while the list scrolls it under a sheet; null when there is none. */
    @Nullable
    Paint getDimPaint() {
        return dimAmount > 0 ? dimPaint : null;
    }

    void startCardLongPress() {
        startCheckLongPress();
    }

    void cancelCardLongPress() {
        cancelCheckLongPress();
    }

    /** The cell's card, made on its first message. */
    @NonNull
    abstract ButtonCardActionLayout createButtonCard();

    @NonNull
    @Override
    final ActionCardLayout bindCardLayout(@NonNull MessageObject messageObject, boolean messageIdChanged) {
        if (buttonCard == null) {
            buttonCard = createButtonCard();
        }
        return buttonCard;
    }

    /** The card when it is shown: null while the cell shows a message of another kind. */
    @Nullable
    private ButtonCardActionLayout shownCard() {
        return card != null ? buttonCard : null;
    }

    @Override
    public ImageReceiver getPhotoImage() {
        return imageReceiver;
    }

    @Override
    protected void bindCard(@NonNull MessageObject messageObject, boolean ownKind, boolean messageIdChanged) {
        imageReceiver.setAutoRepeatCount(0);
        imageReceiver.clearDecorators();
        super.bindCard(messageObject, ownKind, messageIdChanged);
        final ButtonCardActionLayout card = shownCard();
        rippleView.setVisibility(card != null ? VISIBLE : GONE);
        if (card != null) {
            card.set(messageObject, messageIdChanged);
        } else {
            imageReceiver.setAllowStartLottieAnimation(true);
            imageReceiver.setDelegate(null);
            imageReceiver.setImageBitmap((Bitmap) null);
        }
    }

    @Override
    void placeCard() {
        super.placeCard();
        final ButtonCardActionLayout card = shownCard();
        if (card != null) {
            card.setOrigin(cardX, cardY);
        }
    }

    @Override
    protected void prepareCardMeasure() {
        final ButtonCardActionLayout card = shownCard();
        if (card != null) {
            card.prepareMeasure();
        }
    }

    @Override
    protected int measureCard() {
        final ButtonCardActionLayout card = shownCard();
        if (card != null) {
            card.measure(getTextY(), getTextHeight());
        }
        return super.measureCard();
    }

    @Override
    protected void buildCard(@Nullable CharSequence text) {
        final ButtonCardActionLayout card = shownCard();
        if (card != null) {
            card.build(text);
        }
    }

    @Override
    protected boolean onCardTouchEvent(@NonNull MotionEvent event, boolean afterReactions) {
        // after the reactions: a suggested post's card takes every touch on the cell
        final ButtonCardActionLayout card = shownCard();
        return afterReactions && card != null && card.onTouchEvent(cardX + sideMenuWidth / 2.0f, cardY + getPaddingTop(), event);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        imageReceiver.onAttachedToWindow();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        imageReceiver.onDetachedFromWindow();
        avatarStoryParams.onDetachFromWindow();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        final ButtonCardActionLayout card = shownCard();
        if (card != null) {
            placeCard();
            final RectF button = card.getButtonRect();
            final float dx = sideMenuWidth / 2f + cardX, dy = getPaddingTop() + cardY;
            rippleView.layout((int) (button.left + dx), (int) (button.top + dy), (int) (button.right + dx), (int) (button.bottom + dy));
        }
    }

    @Override
    protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
        if (child == rippleView) {
            final float S = bounce.getScale(0.02f);
            canvas.save();
            canvas.scale(S, S, child.getX() + child.getMeasuredWidth() / 2f, child.getY() + child.getMeasuredHeight() / 2f);
            final boolean r = super.drawChild(canvas, child, drawingTime);
            canvas.restore();
            return r;
        }
        return super.drawChild(canvas, child, drawingTime);
    }

    @Override
    public void drawOutboundsContent(Canvas canvas) {
        super.drawOutboundsContent(canvas);
        final ButtonCardActionLayout card = shownCard();
        if (card != null) {
            placeCard();
            canvas.save();
            canvas.translate(sideMenuWidth / 2f + cardX, getPaddingTop() + cardY);
            card.drawBotButtons(canvas);
            canvas.restore();
        }
    }

    @Override
    public boolean hasButton() {
        final ButtonCardActionLayout card = shownCard();
        return card != null && card.hasButton();
    }

    @Override
    public boolean showingCancelButton() {
        final ButtonCardActionLayout card = shownCard();
        return card != null && card.showingCancelButton();
    }

    @Override
    protected boolean verifyDrawable(@NonNull Drawable who) {
        return buttonCard != null && buttonCard.verifyDrawable(who) || super.verifyDrawable(who);
    }
}
