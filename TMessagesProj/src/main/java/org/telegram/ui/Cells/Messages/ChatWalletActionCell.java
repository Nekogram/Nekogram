package org.telegram.ui.Cells.Messages;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedEmojiSpan;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Wallet.GramWallet;
import org.telegram.ui.Wallet.WalletActionLayout;
import org.telegram.ui.Wallet.WalletActivity;

/**
 * A Gram transfer: {@link ChatItemType#ACTION_WALLET}. The card's diamond renders in a child surface; the card follows
 * the message's send state, plays the receive animation once and slides with the swipe to reply.
 */
public class ChatWalletActionCell extends ChatCardActionCell {

    /** Made on the cell's first message; the send flight lands on its diamond. */
    public WalletActionLayout walletActionLayout;
    private int walletSendState = -1;
    private float walletSlidingOffset;

    public ChatWalletActionCell(Context context, boolean canDrawInParent, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context, canDrawInParent, resourcesProvider);
    }

    @NonNull
    @Override
    public ChatItemType getItemType() {
        return ChatItemType.ACTION_WALLET;
    }

    /** The cell shows a Gram transfer: its message is one, so the card is set. */
    private boolean hasWalletActionLayout() {
        return card != null && card == walletActionLayout;
    }

    @Override
    public void setMessageObject(MessageObject messageObject, boolean force) {
        if (messageObject == null) return;
        final MessageObject current = getMessageObject();
        if (current != messageObject && walletSlidingOffset != 0) setWalletSlidingOffset(0);
        final boolean walletStateChanged = messageObject.messageOwner != null
                && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGramTransfer
                && walletSendState != messageObject.messageOwner.send_state;
        if (current != null && current != messageObject && current.stableId == messageObject.stableId && hasWalletActionLayout()) {
            messageObject.messageOwner.premiumEffectWasPlayed |= current.messageOwner.premiumEffectWasPlayed;
        }
        super.setMessageObject(messageObject, force || walletStateChanged);
    }

    @NonNull
    @Override
    ActionCardLayout bindCardLayout(@NonNull MessageObject messageObject, boolean messageIdChanged) {
        if (walletActionLayout == null) {
            walletActionLayout = new WalletActionLayout(this, getResourcesProvider());
            walletActionLayout.setOnClickListener(this::openGramTransaction);
            walletActionLayout.setSpoilersSuppressed(areSpoilersSuppressed());
        }
        final MessagesController messagesController = MessagesController.getInstance(getCurrentAccount());
        final long peerDialogId = DialogObject.getPeerDialogId(messageObject.messageOwner.peer_id);
        final String peerUsername = UserObject.isService(peerDialogId)
            ? LocaleController.getString(R.string.WalletUnknownUser)
            : messageObject.messageOwner.peer_id == null ? null : DialogObject.getName(messagesController.getUserOrChat(peerDialogId));
        walletActionLayout.set(
            messageObject.isOutOwner(),
            (TLGen_MessageAction_messageActionGramTransfer) messageObject.messageOwner.action,
            peerUsername,
            messageObject.messageOwner.send_state,
            messageIdChanged,
            !messageObject.messageOwner.premiumEffectWasPlayed
        );
        walletSendState = messageObject.messageOwner.send_state;
        return walletActionLayout;
    }

    @Override
    protected void bindCard(@NonNull MessageObject messageObject, boolean ownKind, boolean messageIdChanged) {
        super.bindCard(messageObject, ownKind, messageIdChanged);
        if (walletActionLayout != null) {
            walletActionLayout.setSurfaceEnabled(ownKind);
        }
    }

    @Nullable
    @Override
    protected CharSequence getCardText(@NonNull MessageObject messageObject) {
        if (!hasWalletActionLayout()) {
            return null;
        }
        final TLGen_MessageAction_messageActionGramTransfer action = (TLGen_MessageAction_messageActionGramTransfer) messageObject.messageOwner.action;
        final CharSequence worth = GramWallet.getInstance(getCurrentAccount()).formatCurrency(action.amount);
        if (TextUtils.isEmpty(worth)) {
            return null;
        }
        return LocaleController.formatSpannable(R.string.WalletTransferWorth, AnimatedEmojiSpan.cloneSpans(messageObject.messageText), worth);
    }

    /** The card sits under the text like an action photo: the cell keeps its text height and adds the card's. */
    @Override
    protected int measureCard() {
        return -1;
    }

    @Override
    protected int getCardExtraHeight() {
        return hasWalletActionLayout() ? dp(8) + (int) walletActionLayout.getHeight() : 0;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final View diamond = walletActionLayout == null ? null : walletActionLayout.getDiamondSurface();
        if (diamond != null) {
            final int spec = MeasureSpec.makeMeasureSpec(dp(42), MeasureSpec.EXACTLY);
            diamond.measure(spec, spec);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        final View diamond = walletActionLayout == null ? null : walletActionLayout.getDiamondSurface();
        if (diamond != null) diamond.layout(0, 0, dp(42), dp(42));
    }

    @Override
    protected void drawCard(@NonNull Canvas canvas) {
        if (hasWalletActionLayout()) {
            placeCard();
            walletActionLayout.setSurfaceOrigin(cardX + sideMenuWidth / 2f, cardY + getPaddingTop());
        }
        super.drawCard(canvas);
    }

    @Override
    protected boolean onCardTouchEvent(@NonNull MotionEvent event, boolean afterReactions) {
        if (!super.onCardTouchEvent(event, afterReactions)) {
            return false;
        }
        if (walletActionLayout.isDiamondDragging()) {
            cancelCheckLongPress();
        }
        return true;
    }

    @Override
    public void setSpoilersSuppressed(boolean s) {
        super.setSpoilersSuppressed(s);
        if (walletActionLayout != null) {
            walletActionLayout.setSpoilersSuppressed(s);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        NotificationCenter.getInstance(getCurrentAccount()).addWeakObserver(this, NotificationCenter.walletUpdate);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        NotificationCenter.getInstance(getCurrentAccount()).removeObserver(this, NotificationCenter.walletUpdate);
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.walletUpdate) {
            if (hasWalletActionLayout()) {
                invalidateTextLayout();
                requestLayout();
                invalidate();
            }
        } else {
            super.didReceivedNotification(id, account, args);
        }
    }

    public boolean canSwipeGramTransferReply(float x, float y) {
        return hasWalletActionLayout() && !walletActionLayout.isDiamondTouch(
                x - cardX - sideMenuWidth / 2f,
                y - cardY - getPaddingTop());
    }

    public float getWalletSlidingOffset() {
        return walletSlidingOffset;
    }

    public void setWalletSlidingOffset(float offset) {
        setTranslationX(getTranslationX() - walletSlidingOffset + offset);
        walletSlidingOffset = offset;
    }

    public boolean playWalletReceiveAnimation(float visibleTop, float visibleBottom, Runnable onEnd) {
        final MessageObject messageObject = getMessageObject();
        if (!hasWalletActionLayout() || messageObject.isOutOwner()
                || messageObject.messageOwner.premiumEffectWasPlayed) return false;
        final float cardTop = getY() + getPaddingTop() + walletActionLayout.getTop(getTextBottom());
        // Wait until the ribbon and diamond are both inside the visible chat area.
        if (cardTop < visibleTop || cardTop + dp(140) > visibleBottom) return false;
        if (!walletActionLayout.playReceiveAnimation(onEnd)) return false;
        messageObject.messageOwner.premiumEffectWasPlayed = true;
        MessagesStorage.getInstance(getCurrentAccount()).updateMessageCustomParams(
            messageObject.getDialogId(), messageObject.messageOwner);
        return true;
    }

    public void animateWalletActionHighlight() {
        if (hasWalletActionLayout()) {
            walletActionLayout.animateHighlight();
        }
    }

    private void openGramTransaction() {
        if (!hasWalletActionLayout()) return;
        final MessageObject msg = getMessageObject();
        if (msg == null || msg.messageOwner == null) return;
        final GramWallet wallet = GramWallet.getInstance(getCurrentAccount());
        final TLGen_MessageAction_messageActionGramTransfer action = (TLGen_MessageAction_messageActionGramTransfer) msg.messageOwner.action;
        final boolean failed = msg.isOutOwner() && msg.messageOwner.send_state == MessageObject.MESSAGE_SEND_STATE_SEND_ERROR;
        final boolean sending = msg.isOutOwner() && msg.messageOwner.send_state == MessageObject.MESSAGE_SEND_STATE_SENDING;
        playSoundEffect(SoundEffectConstants.CLICK);
        TL_wallet.walletTransaction t = wallet.findTransaction(msg);
        if (t == null) {
            if ((sending || TextUtils.isEmpty(action.transaction_id)) && !action.comment_encrypted_preparing) return;
            t = new TL_wallet.walletTransaction();
            t.id = action.transaction_id;
            t.failed = failed;
            t.pending = sending;
            t.incoming = !msg.isOutOwner();
            t.comment = action.comment;
            t.comment_encrypted = action.comment_encrypted;
            t.comment_encrypted_preparing = action.comment_encrypted_preparing;
            t.amount = action.amount;
            if (!TextUtils.isEmpty(action.onramp_provider_name) && UserObject.isService(msg.getDialogId())) {
                // an external top-up, shown as the history shows it (not as a transfer from the service account)
                final TL_wallet.walletTransactionPeerOnramp onramp = new TL_wallet.walletTransactionPeerOnramp();
                onramp.provider_name = action.onramp_provider_name;
                onramp.address = action.peer_address;
                t.peer = onramp;
            } else {
                t.peer = new TL_wallet.walletTransactionPeerUser();
                t.peer.address = action.peer_address;
                t.peer.user_id = msg.getDialogId();
            }
            t.preview = true;
            t.date = msg.messageOwner.date;
        }
        final Runnable openWallet = () -> {
            BaseFragment fragment = getDelegate() != null ? getDelegate().getBaseFragment() : null;
            if (fragment == null) fragment = LaunchActivity.getSafeLastFragment();
            if (fragment == null) return;
            fragment.presentFragment(new WalletActivity());
        };
        final TL_wallet.walletTransaction transaction = t;
        if (!msg.isOutOwner() && MessagesController.getInstance(getCurrentAccount()).pendingSuggestions.contains("WALLET_FIRST_INCOMING_TRANSFER")) {
            MessagesController.getInstance(getCurrentAccount()).removeSuggestion(0, "WALLET_FIRST_INCOMING_TRANSFER");
            WalletActivity.openWalletFirstGramsAlert(getContext(), getCurrentAccount(), getResourcesProvider()).setOnDismissListener(() -> {
                WalletActivity.openTransactionSheet(getContext(), getCurrentAccount(), transaction, null, null, null, openWallet, getResourcesProvider());
            });
        } else {
            WalletActivity.openTransactionSheet(getContext(), getCurrentAccount(), transaction, null, null, null, openWallet, getResourcesProvider());
        }
    }
}
