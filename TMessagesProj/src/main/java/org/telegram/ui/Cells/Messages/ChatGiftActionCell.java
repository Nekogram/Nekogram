package org.telegram.ui.Cells.Messages;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.ui.ActionBar.Theme;

/** A Premium, Stars or chat theme gift: {@link ChatItemType#ACTION_GIFT}. */
public class ChatGiftActionCell extends ChatButtonCardActionCell {

    public ChatGiftActionCell(Context context, boolean canDrawInParent, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context, canDrawInParent, resourcesProvider);
    }

    @NonNull
    @Override
    public ChatItemType getItemType() {
        return ChatItemType.ACTION_GIFT;
    }

    @NonNull
    @Override
    ButtonCardActionLayout createButtonCard() {
        return new GiftCardActionLayout(this, getCurrentAccount(), getResourcesProvider());
    }
}
