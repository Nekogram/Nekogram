package org.telegram.ui.Cells.Messages;

import android.content.Context;
import android.text.TextPaint;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.Theme;

/** An offer to buy a gift or to change the chat's sharing: {@link ChatItemType#ACTION_OFFER}. */
public class ChatOfferActionCell extends ChatButtonCardActionCell {

    public ChatOfferActionCell(Context context, boolean canDrawInParent, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context, canDrawInParent, resourcesProvider);
    }

    @NonNull
    @Override
    public ChatItemType getItemType() {
        return ChatItemType.ACTION_OFFER;
    }

    @NonNull
    @Override
    ButtonCardActionLayout createButtonCard() {
        return new OfferCardActionLayout(this, getCurrentAccount(), getResourcesProvider());
    }

    @NonNull
    @Override
    protected TextPaint getTextLayoutPaint() {
        final MessageObject messageObject = getMessageObject();
        if (showsOwnKind() && messageObject != null && (messageObject.type == MessageObject.TYPE_GIFT_OFFER_REJECTED || messageObject.type == MessageObject.TYPE_SHARING_OFFER)) {
            return (TextPaint) getThemedPaint(Theme.key_paint_chatActionText3);
        }
        return super.getTextLayoutPaint();
    }
}
