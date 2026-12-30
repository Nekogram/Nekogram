package org.telegram.ui.Cells.Messages;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatActionCell;

import java.util.Objects;

/**
 * A service message with a card under its text: places the card, fills its background, draws it and passes it
 * touches. One subclass per kind of card, as {@link ChatItemType#actionCard} tells them apart; a message of another
 * kind is shown as a plain service message until the list rebinds it into a cell of its kind.
 */
public abstract class ChatCardActionCell extends ChatActionCell {

    @Nullable
    ActionCardLayout card;
    /** The card's origin in the content, which onDraw shifts by sideMenuWidth / 2 and the top padding. */
    public float cardX, cardY;
    private float cardTouchDownX, cardTouchDownY;
    private final RectF cardRect = new RectF();

    ChatCardActionCell(Context context, boolean canDrawInParent, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context, canDrawInParent, resourcesProvider);
    }

    /** Sets the card up for a message of this cell's kind and returns it. */
    @NonNull
    abstract ActionCardLayout bindCardLayout(@NonNull MessageObject messageObject, boolean messageIdChanged);

    @Override
    protected void bindCard(@NonNull MessageObject messageObject, boolean ownKind, boolean messageIdChanged) {
        setCard(ownKind ? bindCardLayout(messageObject, messageIdChanged) : null);
    }

    final void setCard(@Nullable ActionCardLayout card) {
        if (this.card == card) {
            return;
        }
        if (this.card != null && isCellAttachedToWindow()) {
            this.card.detach();
        }
        this.card = card;
        if (card != null && isCellAttachedToWindow()) {
            card.attach();
        }
    }

    /** Places the card under the text; the content's coordinates, as onDraw and drawBackground draw in. */
    void placeCard() {
        if (card != null) {
            cardX = (getWidth() - card.getWidth()) / 2.0f;
            cardY = card.getTop(getTextBottom());
        }
    }

    @Override
    protected boolean hasCard() {
        return card != null;
    }

    @Override
    protected boolean cardReplacesText() {
        return card != null && card.replacesText();
    }

    @Override
    protected int measureCard() {
        if (card == null) {
            return -1;
        }
        return (int) (card.getTop(getTextBottom()) + card.getHeight()) + card.getBottomPadding();
    }

    @Override
    protected void drawCard(@NonNull Canvas canvas) {
        if (card == null) {
            return;
        }
        placeCard();
        canvas.save();
        canvas.translate(cardX, cardY);
        card.draw(canvas);
        if (getDelegate() == null || getDelegate().canDrawOutboundsContent()) {
            card.drawOutbounds(canvas);
        }
        canvas.restore();
    }

    @Override
    protected void drawCardBackground(@NonNull Canvas canvas, @NonNull Paint background, boolean fromParent) {
        if (card == null) {
            return;
        }
        placeCard();
        card.getBackgroundRect(cardRect);
        cardRect.offset(cardX, cardY);
        final int wasDimAlpha = dimPaint.getAlpha();
        if (dimAmount > 0 && fromParent) {
            dimPaint.setAlpha((int) (wasDimAlpha * getAlpha()));
        }
        card.drawBackground(canvas, cardRect, background, dimAmount > 0 ? dimPaint : null);
        dimPaint.setAlpha(wasDimAlpha);
    }

    @Override
    protected void drawCardOutbounds(@NonNull Canvas canvas) {
        if (card == null) {
            return;
        }
        placeCard();
        canvas.save();
        canvas.translate(cardX, cardY);
        card.drawOutbounds(canvas);
        canvas.restore();
    }

    @Override
    protected boolean onCardTouchEvent(@NonNull MotionEvent event, boolean afterReactions) {
        if (afterReactions || card == null || !card.onTouchEvent(cardX + sideMenuWidth / 2.0f, cardY + getPaddingTop(), event)) {
            return false;
        }
        // The card keeps the touch from the list, so the message menu's long press is started here.
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            cardTouchDownX = event.getX();
            cardTouchDownY = event.getY();
            startCheckLongPress();
        } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
            final int touchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
            if (Math.abs(event.getX() - cardTouchDownX) > touchSlop || Math.abs(event.getY() - cardTouchDownY) > touchSlop) {
                cancelCheckLongPress();
            }
        } else {
            cancelCheckLongPress();
        }
        return true;
    }

    @Override
    public int getBoundsLeft() {
        if (card == null) {
            return super.getBoundsLeft();
        }
        placeCard();
        card.getBackgroundRect(cardRect);
        final int cardLeft = (int) (cardX + cardRect.left);
        return sideMenuWidth / 2 + (hasNoPill() ? cardLeft : Math.min(getPillLeft(), cardLeft));
    }

    @Override
    public int getBoundsRight() {
        if (card == null) {
            return super.getBoundsRight();
        }
        placeCard();
        card.getBackgroundRect(cardRect);
        final int cardRight = (int) Math.ceil(cardX + cardRect.right);
        return sideMenuWidth / 2 + (hasNoPill() ? cardRight : Math.max(getPillRight(), cardRight));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        final int account = getCurrentAccount();
        NotificationCenter.getInstance(account).addWeakObserver(this, NotificationCenter.didUpdatePremiumGiftStickers);
        NotificationCenter.getInstance(account).addWeakObserver(this, NotificationCenter.didUpdateTonGiftStickers);
        NotificationCenter.getInstance(account).addWeakObserver(this, NotificationCenter.starGiftsLoaded);
        NotificationCenter.getInstance(account).addWeakObserver(this, NotificationCenter.diceStickersDidLoad);
        NotificationCenter.getGlobalInstance().addWeakObserver(this, NotificationCenter.onchainOfferBusyChanged);
        if (card != null) {
            card.attach();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        final int account = getCurrentAccount();
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.didUpdatePremiumGiftStickers);
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.didUpdateTonGiftStickers);
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.starGiftsLoaded);
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.diceStickersDidLoad);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.onchainOfferBusyChanged);
        if (card != null) {
            card.detach();
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.onchainOfferBusyChanged) {
            invalidate();
        } else if (id == NotificationCenter.didUpdatePremiumGiftStickers || id == NotificationCenter.starGiftsLoaded || id == NotificationCenter.didUpdateTonGiftStickers) {
            final MessageObject messageObject = getMessageObject();
            if (messageObject != null) {
                setMessageObject(messageObject, true);
            }
        } else if (id == NotificationCenter.diceStickersDidLoad) {
            if (Objects.equals(args[0], UserConfig.getInstance(getCurrentAccount()).premiumGiftsStickerPack)) {
                final MessageObject messageObject = getMessageObject();
                if (messageObject != null) {
                    setMessageObject(messageObject, true);
                }
            }
        } else {
            super.didReceivedNotification(id, account, args);
        }
    }
}
