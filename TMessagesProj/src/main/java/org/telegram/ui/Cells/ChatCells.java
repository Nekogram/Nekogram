package org.telegram.ui.Cells;

import android.view.View;

import org.telegram.messenger.MessageObject;
import org.telegram.ui.Components.Reactions.ReactionsLayoutInBubble;

/**
 * Common access to the chat list rows that show a message: {@link ChatMessageCell} and {@link ChatActionCell}.
 * Any other view is not a message row: getters return null, checks return false.
 */
public final class ChatCells {

    private ChatCells() {
    }

    public static boolean isMessageCell(View view) {
        return view instanceof ChatMessageCell || view instanceof ChatActionCell;
    }

    /** A message row that is not a part of an album; only such rows anchor the scroll position. */
    public static boolean isUngroupedMessageCell(View view) {
        if (view instanceof ChatMessageCell) {
            return ((ChatMessageCell) view).getCurrentMessagesGroup() == null;
        }
        return view instanceof ChatActionCell;
    }

    public static MessageObject getMessageObject(View view) {
        if (view instanceof ChatMessageCell) {
            return ((ChatMessageCell) view).getMessageObject();
        }
        if (view instanceof ChatActionCell) {
            return ((ChatActionCell) view).getMessageObject();
        }
        return null;
    }

    /** For an album, the message that carries its caption and reactions; otherwise the row's own message. */
    public static MessageObject getPrimaryMessageObject(View view) {
        if (view instanceof ChatMessageCell) {
            return ((ChatMessageCell) view).getPrimaryMessageObject();
        }
        if (view instanceof ChatActionCell) {
            return ((ChatActionCell) view).getMessageObject();
        }
        return null;
    }

    public static ReactionsLayoutInBubble getReactionsLayout(View view) {
        if (view instanceof ChatMessageCell) {
            return ((ChatMessageCell) view).reactionsLayoutInBubble;
        }
        if (view instanceof ChatActionCell) {
            return ((ChatActionCell) view).reactionsLayoutInBubble;
        }
        return null;
    }

    public static void setShowTopic(View view, boolean show) {
        if (view instanceof ChatMessageCell) {
            ((ChatMessageCell) view).setShowTopic(show);
        } else if (view instanceof ChatActionCell) {
            ((ChatActionCell) view).setShowTopic(show);
        }
    }
}
