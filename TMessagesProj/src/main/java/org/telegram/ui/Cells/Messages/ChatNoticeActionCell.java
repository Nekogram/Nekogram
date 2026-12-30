package org.telegram.ui.Cells.Messages;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.Theme;

/**
 * A wallpaper, suggested photo, story mention, community or suggested post card: {@link ChatItemType#ACTION_NOTICE}.
 * A suggested photo is bound again on every update and attach, as its upload goes on.
 */
public class ChatNoticeActionCell extends ChatButtonCardActionCell {

    public ChatNoticeActionCell(Context context, boolean canDrawInParent, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context, canDrawInParent, resourcesProvider);
    }

    @NonNull
    @Override
    public ChatItemType getItemType() {
        return ChatItemType.ACTION_NOTICE;
    }

    @NonNull
    @Override
    ButtonCardActionLayout createButtonCard() {
        return new NoticeCardActionLayout(this, getCurrentAccount(), getResourcesProvider());
    }

    @Override
    public void setMessageObject(MessageObject messageObject, boolean force) {
        super.setMessageObject(messageObject, force || messageObject != null && messageObject.type == MessageObject.TYPE_SUGGEST_PHOTO);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        final MessageObject messageObject = getMessageObject();
        if (messageObject != null && messageObject.type == MessageObject.TYPE_SUGGEST_PHOTO) {
            setMessageObject(messageObject, true);
        }
    }
}
