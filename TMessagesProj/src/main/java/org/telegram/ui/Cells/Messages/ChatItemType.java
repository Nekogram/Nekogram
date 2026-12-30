package org.telegram.ui.Cells.Messages;

import androidx.annotation.NonNull;

import org.telegram.messenger.MessageObject;
import org.telegram.tlgen.*;
import org.telegram.ui.Cells.ChatActionCell;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Cells.ChatUnreadCell;
import org.telegram.ui.Components.SuggestBirthdayActionLayout;
import org.telegram.ui.Stars.StarGiftUniqueActionLayout;
import org.telegram.ui.Wallet.WalletActionLayout;

/**
 * Rows of chat-like lists (chat, admin log, theme preview, shared media calendar, story repost) and how a message is
 * shown in them; {@link #viewType()} is the RecyclerView view type.
 * <p>
 * A message's {@link MessageObject#contentType} is {@link #ACTION} for every service message; {@link #of(MessageObject)}
 * tells apart the service messages with more than plain text, each kind with its own view type and cell.
 */
public enum ChatItemType {
    /** A message bubble: {@link ChatMessageCell}. */
    MESSAGE,
    /** A service message or a date: {@link ChatActionCell}. */
    ACTION,
    /** The "unread messages" divider: {@link ChatUnreadCell}. */
    UNREAD,
    /** The bot description at the top of a bot chat. */
    BOT_INFO,
    LOADING,
    /** An empty gap in the theme preview. */
    SPACER,
    USER_INFO,
    /** The registration time and photo change rows under the user info. */
    USER_NAME_TIME,
    /** The "start a thread" prompt of a bot forum. */
    BOT_ASK,
    /** A message of a kind this version cannot show. */
    UNSUPPORTED,
    /** Theme preview: the wallpaper buttons row. */
    BACKGROUND_BUTTONS,
    /** Theme preview: the message colors buttons row. */
    MESSAGES_BUTTONS,
    /** Not shown in a list. */
    HIDDEN,
    /** A Premium, Stars or chat theme gift: {@link GiftCardActionLayout}. */
    ACTION_GIFT,
    /** An offer to buy a gift or to change the chat's sharing: {@link OfferCardActionLayout}. */
    ACTION_OFFER,
    /** A wallpaper, suggested photo, story mention, community or suggested post card: {@link NoticeCardActionLayout}. */
    ACTION_NOTICE,
    /** A unique gift: {@link StarGiftUniqueActionLayout}. */
    ACTION_UNIQUE_GIFT,
    /** A Gram transfer: {@link WalletActionLayout}. */
    ACTION_WALLET,
    /** A suggested date of birth: {@link SuggestBirthdayActionLayout}. */
    ACTION_BIRTHDAY,
    /** A new photo of the chat or the user: {@link ChatPhotoActionCell}. */
    ACTION_PHOTO,
    /** A suggested post's agreement: {@link ChatPostApprovalActionCell}. */
    ACTION_POST_APPROVAL;

    private static final ChatItemType[] values = values();

    public int viewType() {
        return ordinal();
    }

    public static ChatItemType of(int viewType) {
        return values[viewType];
    }

    /** A service message's row, with a card or without. */
    public boolean isAction() {
        return this == ACTION || this == ACTION_GIFT || this == ACTION_OFFER || this == ACTION_NOTICE
            || this == ACTION_UNIQUE_GIFT || this == ACTION_WALLET || this == ACTION_BIRTHDAY || this == ACTION_PHOTO
            || this == ACTION_POST_APPROVAL;
    }

    /** The row of a message in a list: its content type, and for a service message the kind of its card. */
    @NonNull
    public static ChatItemType of(@NonNull MessageObject messageObject) {
        return messageObject.contentType == ACTION ? actionCard(messageObject) : messageObject.contentType;
    }

    /**
     * The kind of a service message: the card it shows under its text, another layout of its own, or {@link #ACTION}
     * for the plain text. The one place that decides it: the adapters pick the view type by it and the cells bind
     * their content by it.
     */
    @NonNull
    public static ChatItemType actionCard(@NonNull MessageObject messageObject) {
        if (messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGramTransfer) {
            return ACTION_WALLET;
        } else if (messageObject.type == MessageObject.TYPE_SUGGEST_BIRTHDAY) {
            return ACTION_BIRTHDAY;
        } else if (StarGiftUniqueActionLayout.has(messageObject)) {
            return ACTION_UNIQUE_GIFT;
        } else if (GiftCardActionLayout.has(messageObject)) {
            return ACTION_GIFT;
        } else if (OfferCardActionLayout.has(messageObject)) {
            return ACTION_OFFER;
        } else if (NoticeCardActionLayout.has(messageObject)) {
            return ACTION_NOTICE;
        } else if (messageObject.type == MessageObject.TYPE_ACTION_PHOTO) {
            return ACTION_PHOTO;
        } else if (messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionSuggestedPostApproval) {
            // a rejected agreement or one short of balance is a notice card
            return ACTION_POST_APPROVAL;
        }
        return ACTION;
    }
}
