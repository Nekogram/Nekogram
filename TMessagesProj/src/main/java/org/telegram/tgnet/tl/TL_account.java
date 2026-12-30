package org.telegram.tgnet.tl;


import androidx.annotation.Nullable;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;

import java.util.ArrayList;

public class TL_account {

    public static class TL_inputBusinessAwayMessage extends TLObject {
        public static final int constructor = 0x832175e0;

        public int flags;
        public boolean offline_only;
        public int shortcut_id;
        public TLGen_BusinessAwayMessageSchedule schedule;
        public TLGen_InputBusinessRecipients recipients;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            offline_only = hasFlag(flags, 1);
            shortcut_id = stream.readInt32(exception);
            schedule = TLGen_BusinessAwayMessageSchedule.TLdeserialize(stream, stream.readInt32(exception), exception);
            recipients = TLGen_InputBusinessRecipients.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = offline_only ? (flags | 1) : (flags & 1);
            stream.writeInt32(flags);
            stream.writeInt32(shortcut_id);
            schedule.serializeToStream(stream);
            recipients.serializeToStream(stream);
        }
    }

    public static class TL_businessBotRights extends TLObject {
        public static final int constructor = 0xa0624cf7;

        public int flags;
        public boolean reply;
        public boolean read_messages;
        public boolean delete_sent_messages;
        public boolean delete_received_messages;
        public boolean edit_name;
        public boolean edit_bio;
        public boolean edit_profile_photo;
        public boolean edit_username;
        public boolean view_gifts;
        public boolean sell_gifts;
        public boolean change_gift_settings;
        public boolean transfer_and_upgrade_gifts;
        public boolean transfer_stars;
        public boolean manage_stories;

        public static TL_businessBotRights TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_businessBotRights result = constructor != TL_businessBotRights.constructor ? null : new TL_businessBotRights();
            return TLdeserialize(TL_businessBotRights.class, result, stream, constructor, exception);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            reply = hasFlag(flags, 1);
            read_messages = hasFlag(flags, 2);
            delete_sent_messages = hasFlag(flags, 4);
            delete_received_messages = hasFlag(flags, 8);
            edit_name = hasFlag(flags, 16);
            edit_bio = hasFlag(flags, FLAG_5);
            edit_profile_photo = hasFlag(flags, FLAG_6);
            edit_username = hasFlag(flags, FLAG_7);
            view_gifts = hasFlag(flags, FLAG_8);
            sell_gifts = hasFlag(flags, FLAG_9);
            change_gift_settings = hasFlag(flags, FLAG_10);
            transfer_and_upgrade_gifts = hasFlag(flags, FLAG_11);
            transfer_stars = hasFlag(flags, FLAG_12);
            manage_stories = hasFlag(flags, FLAG_13);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, reply);
            flags = setFlag(flags, 2, read_messages);
            flags = setFlag(flags, 4, delete_sent_messages);
            flags = setFlag(flags, 8, delete_received_messages);
            flags = setFlag(flags, 16, edit_name);
            flags = setFlag(flags, FLAG_5, edit_bio);
            flags = setFlag(flags, FLAG_6, edit_profile_photo);
            flags = setFlag(flags, FLAG_7, edit_username);
            flags = setFlag(flags, FLAG_8, view_gifts);
            flags = setFlag(flags, FLAG_9, sell_gifts);
            flags = setFlag(flags, FLAG_10, change_gift_settings);
            flags = setFlag(flags, FLAG_11, transfer_and_upgrade_gifts);
            flags = setFlag(flags, FLAG_12, transfer_stars);
            flags = setFlag(flags, FLAG_13, manage_stories);
            stream.writeInt32(flags);
        }

        public static TL_businessBotRights all() {
            final TL_businessBotRights rights = new TL_businessBotRights();
            rights.reply = true;
            rights.read_messages = true;
            rights.delete_sent_messages = true;
            rights.delete_received_messages = true;
            rights.edit_name = true;
            rights.edit_bio = true;
            rights.edit_profile_photo = true;
            rights.edit_username = true;
            rights.view_gifts = true;
            rights.sell_gifts = true;
            rights.change_gift_settings = true;
            rights.transfer_and_upgrade_gifts = true;
            rights.transfer_stars = true;
            rights.manage_stories = true;
            return rights;
        }

        public static TL_businessBotRights makeDefault() {
            final TL_businessBotRights rights = new TL_businessBotRights();
            rights.reply = true;
            rights.read_messages = true;
            rights.delete_sent_messages = true;
            rights.delete_received_messages = true;
            rights.edit_name = false;
            rights.edit_bio = false;
            rights.edit_profile_photo = false;
            rights.edit_username = false;
            rights.view_gifts = false;
            rights.sell_gifts = false;
            rights.change_gift_settings = false;
            rights.transfer_and_upgrade_gifts = false;
            rights.transfer_stars = false;
            rights.manage_stories = false;
            return rights;
        }

        public static TL_businessBotRights clone(TL_businessBotRights a) {
            final TL_businessBotRights rights = new TL_businessBotRights();
            rights.reply = a.reply;
            rights.read_messages = a.read_messages;
            rights.delete_sent_messages = a.delete_sent_messages;
            rights.delete_received_messages = a.delete_received_messages;
            rights.edit_name = a.edit_name;
            rights.edit_bio = a.edit_bio;
            rights.edit_profile_photo = a.edit_profile_photo;
            rights.edit_username = a.edit_username;
            rights.view_gifts = a.view_gifts;
            rights.sell_gifts = a.sell_gifts;
            rights.change_gift_settings = a.change_gift_settings;
            rights.transfer_and_upgrade_gifts = a.transfer_and_upgrade_gifts;
            rights.transfer_stars = a.transfer_stars;
            rights.manage_stories = a.manage_stories;
            return rights;
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (!(obj instanceof TL_businessBotRights))
                return false;
            final TL_businessBotRights b = (TL_businessBotRights) obj;
            return (
                reply == b.reply &&
                read_messages == b.read_messages &&
                delete_sent_messages == b.delete_sent_messages &&
                delete_received_messages == b.delete_received_messages &&
                edit_name == b.edit_name &&
                edit_bio == b.edit_bio &&
                edit_profile_photo == b.edit_profile_photo &&
                edit_username == b.edit_username &&
                view_gifts == b.view_gifts &&
                sell_gifts == b.sell_gifts &&
                change_gift_settings == b.change_gift_settings &&
                transfer_and_upgrade_gifts == b.transfer_and_upgrade_gifts &&
                transfer_stars == b.transfer_stars &&
                manage_stories == b.manage_stories
            );
        }
    }
}
