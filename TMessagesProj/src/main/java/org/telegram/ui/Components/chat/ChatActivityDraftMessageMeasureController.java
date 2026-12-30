package org.telegram.ui.Components.chat;

import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Cells.ChatActionCell;
import org.telegram.ui.Cells.ChatMessageCell;

public class ChatActivityDraftMessageMeasureController {
    private RecyclerView recyclerView;
    private int messageIdToOverride;
    private long groupIdToOverride;
    // the message just sent: its id turns into the server's one before onMessageIdChanged, and a layout
    // in between (the input getting lower after a multiline text) must not lose its room
    private TLRPC.Message sentMessageToOverride;
    private int previousMessageHeight;
    private boolean hasAdditionalHeight;

    /** @param topSpacing the room the list keeps above the cell (its item decoration), not a part of measuredHeight */
    public int getOverrideMeasureHeight(MessageObject messageObject, int measuredHeight, int topSpacing) {
        if (!filter(messageObject)) {
            return measuredHeight;
        }
        
        final int availHeight = recyclerView.getHeight()
                - recyclerView.getPaddingTop()
                - recyclerView.getPaddingBottom()
                - previousMessageHeight
                // under the user's message the spacing takes room too; above the topmost message it is off the screen
                - (previousMessageHeight > 0 ? topSpacing : 0);

        final int additionalHeight = Math.max(0, availHeight - measuredHeight);
        hasAdditionalHeight = additionalHeight > 0;
        if (messageIdToOverride > 0 && !hasAdditionalHeight) {
            setMessageIdToOverride(0, 0);
        }

        return measuredHeight + additionalHeight;
    }

    public void setRecyclerView(RecyclerView recyclerView) {
        this.recyclerView = recyclerView;
    }

    public void setPreviousMessageHeight(int previousMessageHeight) {
        this.previousMessageHeight = previousMessageHeight;
    }

    public boolean hasAdditionalHeight() {
        return hasAdditionalHeight;
    }

    public boolean onMessageIdChanged(int oldMessageId, int newMessageId, long groupId) {
        if (messageIdToOverride == oldMessageId) {
            final TLRPC.Message sentMessage = sentMessageToOverride;
            final boolean changed = setMessageIdToOverride(newMessageId, groupId);
            sentMessageToOverride = sentMessage;
            return changed;
        }
        return false;
    }

    public void setSentMessageToOverride(MessageObject messageObject) {
        setMessageIdToOverride(messageObject.getId(), messageObject.getGroupId());
        sentMessageToOverride = messageObject.messageOwner;
    }

    public boolean setMessageIdToOverride(int messageIdToOverride, long groupIdToOverride) {
        sentMessageToOverride = null;
        if (this.messageIdToOverride != messageIdToOverride || this.groupIdToOverride != groupIdToOverride) {
            this.messageIdToOverride = messageIdToOverride;
            this.groupIdToOverride = groupIdToOverride;
            if (messageIdToOverride == 0) {
                hasAdditionalHeight = false;
            }
            return true;
        }
        return false;
    }

    public void onScroll() {
        if (messageIdToOverride <= 0) {
            return;
        }

        boolean found = false;
        for (int a = 0, N = recyclerView.getChildCount(); a < N; a++) {
            if (filter(recyclerView.getChildAt(a))) {
                found = true;
                break;
            }
        }
        if (!found) {
            setMessageIdToOverride(0, 0);
        }
    }

    public void onRequestLayout() {
        if (messageIdToOverride == 0) {
            return;
        }

        for (int a = 0, N = recyclerView.getChildCount(); a < N; a++) {
            recyclerView.getChildAt(a).forceLayout();
        }
    }


    public boolean filter(View view) {
        if (view instanceof ChatMessageCell) {
            return filter(((ChatMessageCell) view).getMessageObject());
        } else if (view instanceof ChatActionCell) {
            return filter(((ChatActionCell) view).getMessageObject());
        }
        return false;
    }

    public boolean filter(MessageObject messageObject) {
        return messageObject != null && (messageObject.getId() == messageIdToOverride
            || sentMessageToOverride != null && messageObject.messageOwner == sentMessageToOverride
            || groupIdToOverride != 0 && messageObject.getGroupId() == groupIdToOverride);
    }
}
