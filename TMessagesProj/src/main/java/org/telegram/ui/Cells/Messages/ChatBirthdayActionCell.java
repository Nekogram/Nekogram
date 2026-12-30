package org.telegram.ui.Cells.Messages;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.SuggestBirthdayActionLayout;

/** A suggested date of birth: {@link ChatItemType#ACTION_BIRTHDAY}. */
public class ChatBirthdayActionCell extends ChatCardActionCell {

    @Nullable
    private SuggestBirthdayActionLayout birthdayLayout;

    public ChatBirthdayActionCell(Context context, boolean canDrawInParent, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context, canDrawInParent, resourcesProvider);
    }

    @NonNull
    @Override
    public ChatItemType getItemType() {
        return ChatItemType.ACTION_BIRTHDAY;
    }

    @NonNull
    @Override
    ActionCardLayout bindCardLayout(@NonNull MessageObject messageObject, boolean messageIdChanged) {
        if (birthdayLayout == null) {
            birthdayLayout = new SuggestBirthdayActionLayout(getCurrentAccount(), this, getResourcesProvider());
        }
        birthdayLayout.set(messageObject);
        return birthdayLayout;
    }
}
