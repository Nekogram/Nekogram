package org.telegram.tgnet.tl;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.DialogObject;
import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLParseException;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;
import org.telegram.ui.Stories.recorder.StoryPrivacyBottomSheet;

import java.util.ArrayList;

public class TL_stories {

    public static class TL_peerStories_layer162 extends TLGen_PeerStories_peerStories {
        public static final int constructor = 0x8611a200;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            long user_id = stream.readInt64(exception);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = user_id;
            if (hasFlag(flags, 1)) {
                max_read_id = stream.readInt32(exception);
            }
            stories = Vector.deserialize(stream, StoryItem::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(peer.user_id);
            if (hasFlag(flags, 1)) {
                stream.writeInt32(max_read_id);
            }
            Vector.serialize(stream, stories);
        }
    }


    public static class TL_storyViewsList_layer167 extends TLGen_stories_StoryViewsList_storyViewsList {
        public static final int constructor = 0x46e9b9ec;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            count = stream.readInt32(exception);
            reactions_count = stream.readInt32(exception);
            views = Vector.deserialize(stream, TLGen_StoryView::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
            if (hasFlag(flags, 1)) {
                next_offset = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt32(count);
            stream.writeInt32(reactions_count);
            Vector.serialize(stream, views);
            Vector.serialize(stream, users);
            if (hasFlag(flags, 1)) {
                stream.writeString(next_offset);
            }
        }
    }

    public static class Boost extends TLObject {
        public static final long NO_USER_ID = -1L; //custom

        public int flags;
        public boolean gift;
        public boolean giveaway;
        public boolean unclaimed;
        public String id;
        public long user_id = NO_USER_ID;
        public int giveaway_msg_id;
        public int date;
        public int expires;
        public String used_gift_slug;
        public int multiplier;
        public long stars;

        public static Boost TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            Boost result = null;
            switch (constructor) {
                case TL_boost.constructor:
                    result = new TL_boost();
                    break;
                case TL_boost_layer186.constructor:
                    result = new TL_boost_layer186();
                    break;
            }
            return TLdeserialize(Boost.class, result, stream, constructor, exception);
        }
    }

    public static class TL_boost extends Boost {
        public static final int constructor = 0x4b3e14d6;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            gift = hasFlag(flags, 2);
            giveaway = hasFlag(flags, 4);
            unclaimed = hasFlag(flags, 8);
            id = stream.readString(exception);
            if (hasFlag(flags, 1)) {
                user_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, 4)) {
                giveaway_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            expires = stream.readInt32(exception);
            if (hasFlag(flags, 16)) {
                used_gift_slug = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                multiplier = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                stars = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 2, gift);
            flags = setFlag(flags, 4, giveaway);
            flags = setFlag(flags, 8, unclaimed);
            stream.writeInt32(flags);
            stream.writeString(id);
            if (hasFlag(flags, 1)) {
                stream.writeInt64(user_id);
            }
            if (hasFlag(flags, 4)) {
                stream.writeInt32(giveaway_msg_id);
            }
            stream.writeInt32(date);
            stream.writeInt32(expires);
            if (hasFlag(flags, 16)) {
                stream.writeString(used_gift_slug);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(multiplier);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt64(stars);
            }
        }
    }

    public static class TL_boost_layer186 extends TL_boost {
        public static final int constructor = 0x2a1c8c71;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            gift = hasFlag(flags, 2);
            giveaway = hasFlag(flags, 4);
            unclaimed = hasFlag(flags, 8);
            id = stream.readString(exception);
            if (hasFlag(flags, 1)) {
                user_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, 4)) {
                giveaway_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            expires = stream.readInt32(exception);
            if (hasFlag(flags, 16)) {
                used_gift_slug = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                multiplier = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 2, gift);
            flags = setFlag(flags, 4, giveaway);
            flags = setFlag(flags, 8, unclaimed);
            stream.writeInt32(flags);
            stream.writeString(id);
            if (hasFlag(flags, 1)) {
                stream.writeInt64(user_id);
            }
            if (hasFlag(flags, 4)) {
                stream.writeInt32(giveaway_msg_id);
            }
            stream.writeInt32(date);
            stream.writeInt32(expires);
            if (hasFlag(flags, 16)) {
                stream.writeString(used_gift_slug);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(multiplier);
            }
        }
    }

    public static abstract class StoryItem extends TLObject {

        public int flags;
        public boolean pinned;
        public boolean isPublic;
        public boolean close_friends;
        public boolean contacts;
        public boolean selected_contacts;
        public boolean noforwards;
        public boolean min;
        public boolean out;
        public int id;
        public int date;
        public TLGen_Peer from_id;
        public TLGen_StoryFwdHeader fwd_from;
        public int expire_date;
        public String caption;
        public boolean edited;
        public ArrayList<TLRPC.MessageEntity> entities = new ArrayList<>();
        public TLRPC.MessageMedia media;
        public ArrayList<TLGen_MediaArea> media_areas = new ArrayList();
        public ArrayList<TLGen_PrivacyRule> privacy = new ArrayList<>();
        public TLGen_StoryViews views;
        public TLRPC.Reaction sent_reaction;
        public @Nullable ArrayList<Integer> albums;
        public TLRPC.Document music;
        public long lastUpdateTime; //custom
        public String attachPath; //custom
        public String firstFramePath; //custom
        public long dialogId;// custom
        public boolean justUploaded;// custom
        public int messageId;//custom
        public int messageType;//custom
        public int fileReference;
        public String detectedLng; //custom
        public String translatedLng; //custom
        public boolean translated; //custom
        public TLRPC.TL_textWithEntities translatedText; //custom
        public StoryPrivacyBottomSheet.StoryPrivacy parsedPrivacy; //custom

        public static StoryItem TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            StoryItem result = null;
            switch (constructor) {
                case TL_storyItem.constructor:
                    result = new TL_storyItem();
                    break;
                case TL_storyItem_layer223.constructor:
                    result = new TL_storyItem_layer223();
                    break;
                case TL_storyItem_layer210.constructor:
                    result = new TL_storyItem_layer210();
                    break;
                case TL_storyItem_layer174.constructor:
                    result = new TL_storyItem_layer174();
                    break;
                case TL_storyItem_layer166.constructor:
                    result = new TL_storyItem_layer166();
                    break;
                case TL_storyItem_layer160.constructor:
                    result = new TL_storyItem_layer160();
                    break;
                case TL_storyItemDeleted.constructor:
                    result = new TL_storyItemDeleted();
                    break;
                case TL_storyItemSkipped.constructor:
                    result = new TL_storyItemSkipped();
                    break;
            }
            return TLdeserialize(StoryItem.class, result, stream, constructor, exception);
        }
    }

    public static class TL_storyItem extends StoryItem {
        public static final int constructor = 0x16a4b93c;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            pinned = hasFlag(flags, FLAG_5);
            isPublic = hasFlag(flags, FLAG_7);
            close_friends = hasFlag(flags, FLAG_8);
            min = hasFlag(flags, FLAG_9);
            noforwards = hasFlag(flags, FLAG_10);
            edited = hasFlag(flags, FLAG_11);
            contacts = hasFlag(flags, FLAG_12);
            selected_contacts = hasFlag(flags, FLAG_13);
            out = hasFlag(flags, FLAG_16);
            id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_18)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                fwd_from = TLGen_StoryFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            expire_date = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                caption = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                entities = Vector.deserialize(stream, TLRPC.MessageEntity::TLdeserialize, exception);
            }
            media = TLRPC.MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_14)) {
                media_areas = Vector.deserialize(stream, TLGen_MediaArea::TLdeserialize, exception);
            }
            if (hasFlag(flags, 4)) {
                privacy = Vector.deserialize(stream, TLGen_PrivacyRule::TLdeserialize, exception);
            }
            if (hasFlag(flags, 8)) {
                views = TLGen_StoryViews.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                sent_reaction = TLRPC.Reaction.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                albums = Vector.deserializeInt(stream, exception);
            }
            if (hasFlag(flags, FLAG_20)) {
                music = TLRPC.Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_5, pinned);
            flags = setFlag(flags, FLAG_7, isPublic);
            flags = setFlag(flags, FLAG_8, close_friends);
            flags = setFlag(flags, FLAG_9, min);
            flags = setFlag(flags, FLAG_10, noforwards);
            flags = setFlag(flags, FLAG_11, edited);
            flags = setFlag(flags, FLAG_12, contacts);
            flags = setFlag(flags, FLAG_13, selected_contacts);
            flags = setFlag(flags, FLAG_16, out);
            flags = setFlag(flags, FLAG_19, albums != null);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_18)) {
                from_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                fwd_from.serializeToStream(stream);
            }
            stream.writeInt32(expire_date);
            if (hasFlag(flags, 1)) {
                stream.writeString(caption);
            }
            if (hasFlag(flags, 2)) {
                Vector.serialize(stream, entities);
            }
            media.serializeToStream(stream);
            if (hasFlag(flags, FLAG_14)) {
                Vector.serialize(stream, media_areas);
            }
            if (hasFlag(flags, 4)) {
                Vector.serialize(stream, privacy);
            }
            if (hasFlag(flags, 8)) {
                views.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                sent_reaction.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_19)) {
                Vector.serializeInt(stream, albums);
            }
            if (hasFlag(flags, FLAG_20)) {
                music.serializeToStream(stream);
            }
        }
    }

    public static class TL_storyItem_layer223 extends TL_storyItem {
        public static final int constructor = 0xedf164f1;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            pinned = hasFlag(flags, FLAG_5);
            isPublic = hasFlag(flags, FLAG_7);
            close_friends = hasFlag(flags, FLAG_8);
            min = hasFlag(flags, FLAG_9);
            noforwards = hasFlag(flags, FLAG_10);
            edited = hasFlag(flags, FLAG_11);
            contacts = hasFlag(flags, FLAG_12);
            selected_contacts = hasFlag(flags, FLAG_13);
            out = hasFlag(flags, FLAG_16);
            id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_18)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                fwd_from = TLGen_StoryFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            expire_date = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                caption = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                entities = Vector.deserialize(stream, TLRPC.MessageEntity::TLdeserialize, exception);
            }
            media = TLRPC.MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_14)) {
                media_areas = Vector.deserialize(stream, TLGen_MediaArea::TLdeserialize, exception);
            }
            if (hasFlag(flags, 4)) {
                privacy = Vector.deserialize(stream, TLGen_PrivacyRule::TLdeserialize, exception);
            }
            if (hasFlag(flags, 8)) {
                views = TLGen_StoryViews.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                sent_reaction = TLRPC.Reaction.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                albums = Vector.deserializeInt(stream, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_5, pinned);
            flags = setFlag(flags, FLAG_7, isPublic);
            flags = setFlag(flags, FLAG_8, close_friends);
            flags = setFlag(flags, FLAG_9, min);
            flags = setFlag(flags, FLAG_10, noforwards);
            flags = setFlag(flags, FLAG_11, edited);
            flags = setFlag(flags, FLAG_12, contacts);
            flags = setFlag(flags, FLAG_13, selected_contacts);
            flags = setFlag(flags, FLAG_16, out);
            flags = setFlag(flags, FLAG_19, albums != null);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_18)) {
                from_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                fwd_from.serializeToStream(stream);
            }
            stream.writeInt32(expire_date);
            if (hasFlag(flags, 1)) {
                stream.writeString(caption);
            }
            if (hasFlag(flags, 2)) {
                Vector.serialize(stream, entities);
            }
            media.serializeToStream(stream);
            if (hasFlag(flags, FLAG_14)) {
                Vector.serialize(stream, media_areas);
            }
            if (hasFlag(flags, 4)) {
                Vector.serialize(stream, privacy);
            }
            if (hasFlag(flags, 8)) {
                views.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                sent_reaction.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_19)) {
                Vector.serializeInt(stream, albums);
            }
        }
    }

    public static class TL_storyItem_layer210 extends TL_storyItem {
        public static final int constructor = 0x79b26a24;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            pinned = hasFlag(flags, FLAG_5);
            isPublic = hasFlag(flags, FLAG_7);
            close_friends = hasFlag(flags, FLAG_8);
            min = hasFlag(flags, FLAG_9);
            noforwards = hasFlag(flags, FLAG_10);
            edited = hasFlag(flags, FLAG_11);
            contacts = hasFlag(flags, FLAG_12);
            selected_contacts = hasFlag(flags, FLAG_13);
            out = hasFlag(flags, FLAG_16);
            id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_18)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                fwd_from = TLGen_StoryFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            expire_date = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                caption = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                entities = Vector.deserialize(stream, TLRPC.MessageEntity::TLdeserialize, exception);
            }
            media = TLRPC.MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_14)) {
                media_areas = Vector.deserialize(stream, TLGen_MediaArea::TLdeserialize, exception);
            }
            if (hasFlag(flags, 4)) {
                privacy = Vector.deserialize(stream, TLGen_PrivacyRule::TLdeserialize, exception);
            }
            if (hasFlag(flags, 8)) {
                views = TLGen_StoryViews.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                sent_reaction = TLRPC.Reaction.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_5, pinned);
            flags = setFlag(flags, FLAG_7, isPublic);
            flags = setFlag(flags, FLAG_8, close_friends);
            flags = setFlag(flags, FLAG_9, min);
            flags = setFlag(flags, FLAG_10, noforwards);
            flags = setFlag(flags, FLAG_11, edited);
            flags = setFlag(flags, FLAG_12, contacts);
            flags = setFlag(flags, FLAG_13, selected_contacts);
            flags = setFlag(flags, FLAG_16, out);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_18)) {
                from_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                fwd_from.serializeToStream(stream);
            }
            stream.writeInt32(expire_date);
            if (hasFlag(flags, 1)) {
                stream.writeString(caption);
            }
            if (hasFlag(flags, 2)) {
                Vector.serialize(stream, entities);
            }
            media.serializeToStream(stream);
            if (hasFlag(flags, FLAG_14)) {
                Vector.serialize(stream, media_areas);
            }
            if (hasFlag(flags, 4)) {
                Vector.serialize(stream, privacy);
            }
            if (hasFlag(flags, 8)) {
                views.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                sent_reaction.serializeToStream(stream);
            }
        }
    }

    public static class TL_storyItem_layer174 extends TL_storyItem {
        public static final int constructor = 0xaf6365a1;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            pinned = hasFlag(flags, FLAG_5);
            isPublic = hasFlag(flags, FLAG_7);
            close_friends = hasFlag(flags, FLAG_8);
            min = hasFlag(flags, FLAG_9);
            noforwards = hasFlag(flags, FLAG_10);
            edited = hasFlag(flags, FLAG_11);
            contacts = hasFlag(flags, FLAG_12);
            selected_contacts = hasFlag(flags, FLAG_13);
            out = hasFlag(flags, FLAG_16);
            id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_17)) {
                fwd_from = TLGen_StoryFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            expire_date = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                caption = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                entities = Vector.deserialize(stream, TLRPC.MessageEntity::TLdeserialize, exception);
            }
            media = TLRPC.MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_14)) {
                media_areas = Vector.deserialize(stream, TLGen_MediaArea::TLdeserialize, exception);
            }
            if (hasFlag(flags, 4)) {
                privacy = Vector.deserialize(stream, TLGen_PrivacyRule::TLdeserialize, exception);
            }
            if (hasFlag(flags, 8)) {
                views = TLGen_StoryViews.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                sent_reaction = TLRPC.Reaction.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_5, pinned);
            flags = setFlag(flags, FLAG_7, isPublic);
            flags = setFlag(flags, FLAG_8, close_friends);
            flags = setFlag(flags, FLAG_9, min);
            flags = setFlag(flags, FLAG_10, noforwards);
            flags = setFlag(flags, FLAG_11, edited);
            flags = setFlag(flags, FLAG_12, contacts);
            flags = setFlag(flags, FLAG_13, selected_contacts);
            flags = setFlag(flags, FLAG_16, out);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_17)) {
                fwd_from.serializeToStream(stream);
            }
            stream.writeInt32(expire_date);
            if (hasFlag(flags, 1)) {
                stream.writeString(caption);
            }
            if (hasFlag(flags, 2)) {
                Vector.serialize(stream, entities);
            }
            media.serializeToStream(stream);
            if (hasFlag(flags, FLAG_14)) {
                Vector.serialize(stream, media_areas);
            }
            if (hasFlag(flags, 4)) {
                Vector.serialize(stream, privacy);
            }
            if (hasFlag(flags, 8)) {
                views.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                sent_reaction.serializeToStream(stream);
            }
        }
    }

    public static class TL_storyItem_layer166 extends TL_storyItem {
        public static final int constructor = 0x44c457ce;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            pinned = hasFlag(flags, FLAG_5);
            isPublic = hasFlag(flags, FLAG_7);
            close_friends = hasFlag(flags, FLAG_8);
            min = hasFlag(flags, FLAG_9);
            noforwards = hasFlag(flags, FLAG_10);
            edited = hasFlag(flags, FLAG_11);
            contacts = hasFlag(flags, FLAG_12);
            selected_contacts = hasFlag(flags, FLAG_13);
            out = hasFlag(flags, FLAG_16);
            id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            expire_date = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                caption = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                entities = Vector.deserialize(stream, TLRPC.MessageEntity::TLdeserialize, exception);
            }
            media = TLRPC.MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_14)) {
                media_areas = Vector.deserialize(stream, TLGen_MediaArea::TLdeserialize, exception);
            }
            if (hasFlag(flags, 4)) {
                privacy = Vector.deserialize(stream, TLGen_PrivacyRule::TLdeserialize, exception);
            }
            if (hasFlag(flags, 8)) {
                views = TLGen_StoryViews.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                sent_reaction = TLRPC.Reaction.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_5, pinned);
            flags = setFlag(flags, FLAG_7, isPublic);
            flags = setFlag(flags, FLAG_8, close_friends);
            flags = setFlag(flags, FLAG_9, min);
            flags = setFlag(flags, FLAG_10, noforwards);
            flags = setFlag(flags, FLAG_11, edited);
            flags = setFlag(flags, FLAG_12, contacts);
            flags = setFlag(flags, FLAG_13, selected_contacts);
            flags = setFlag(flags, FLAG_16, out);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(date);
            stream.writeInt32(expire_date);
            if (hasFlag(flags, 1)) {
                stream.writeString(caption);
            }
            if (hasFlag(flags, 2)) {
                Vector.serialize(stream, entities);
            }
            media.serializeToStream(stream);
            if (hasFlag(flags, FLAG_14)) {
                Vector.serialize(stream, media_areas);
            }
            if (hasFlag(flags, 4)) {
                Vector.serialize(stream, privacy);
            }
            if (hasFlag(flags, 8)) {
                views.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                sent_reaction.serializeToStream(stream);
            }
        }
    }

    public static class TL_storyItem_layer160 extends TL_storyItem {
        public static final int constructor = 0x562aa637;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            pinned = hasFlag(flags, FLAG_5);
            isPublic = hasFlag(flags, FLAG_7);
            close_friends = hasFlag(flags, FLAG_8);
            min = hasFlag(flags, FLAG_9);
            noforwards = hasFlag(flags, FLAG_10);
            edited = hasFlag(flags, FLAG_11);
            contacts = hasFlag(flags, FLAG_12);
            selected_contacts = hasFlag(flags, FLAG_13);
            id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            expire_date = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                caption = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                entities = Vector.deserialize(stream, TLRPC.MessageEntity::TLdeserialize, exception);
            }
            media = TLRPC.MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 4)) {
                privacy = Vector.deserialize(stream, TLGen_PrivacyRule::TLdeserialize, exception);
            }
            if (hasFlag(flags, 8)) {
                views = TLGen_StoryViews.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_5, pinned);
            flags = setFlag(flags, FLAG_7, isPublic);
            flags = setFlag(flags, FLAG_8, close_friends);
            flags = setFlag(flags, FLAG_9, min);
            flags = setFlag(flags, FLAG_10, noforwards);
            flags = setFlag(flags, FLAG_11, edited);
            flags = setFlag(flags, FLAG_12, contacts);
            flags = setFlag(flags, FLAG_13, selected_contacts);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(date);
            stream.writeInt32(expire_date);
            if (hasFlag(flags, 1)) {
                stream.writeString(caption);
            }
            if (hasFlag(flags, 2)) {
                Vector.serialize(stream, entities);
            }
            media.serializeToStream(stream);
            if (hasFlag(flags, 4)) {
                Vector.serialize(stream, privacy);
            }
            if (hasFlag(flags, 8)) {
                views.serializeToStream(stream);
            }
        }
    }

    public static class TL_storyItemDeleted extends StoryItem {
        public static final int constructor = 0x51e6ee4f;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
        }
    }

    public static class TL_storyItemSkipped extends StoryItem {
        public static final int constructor = 0xffadc913;

        public boolean live;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            close_friends = hasFlag(flags, FLAG_8);
            live = hasFlag(flags, FLAG_9);
            id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            expire_date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_8, close_friends);
            flags = setFlag(flags, FLAG_9, live);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(date);
            stream.writeInt32(expire_date);
        }
    }


    public static class TL_mediaAreaWeather2 extends TLGen_MediaArea {
        public static final int constructor = 0x855f223e;

        private int flags;

        public String emoji;
        public int temperature_c;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            dark = hasFlag(flags, 1);
            coordinates = TLGen_MediaAreaCoordinates.TLdeserialize(stream, stream.readInt32(exception), exception);
            emoji = stream.readString(exception);
            temperature_c = stream.readInt32(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, dark);
            stream.writeInt32(flags);
            coordinates.serializeToStream(stream);
            stream.writeString(emoji);
            stream.writeInt32(temperature_c);
        }
    }

    public static class TL_mediaAreaWeatherOld extends TLGen_MediaArea {
        public static final int constructor = 0x4386f849;

        private int flags;

        public String emoji;
        public double temperature_c;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            dark = hasFlag(flags, 1);
            coordinates = TLGen_MediaAreaCoordinates.TLdeserialize(stream, stream.readInt32(exception), exception);
            emoji = stream.readString(exception);
            temperature_c = stream.readDouble(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, dark);
            stream.writeInt32(flags);
            coordinates.serializeToStream(stream);
            stream.writeString(emoji);
            stream.writeDouble(temperature_c);
        }
    }

    public static class TL_geoPointAddress extends TLObject {
        public static final int constructor = 0xde4c5d93;

        public int flags;
        public String country_iso2;
        public String state;
        public String city;
        public String street;

        @NonNull
        @Override
        public String toString() {
            return "geo{country=" + country_iso2 + ", " + (state != null ? "state=" + state + ", " : "") + (city != null ? "city=" + city + ", " : "") + (street != null ? "street=" + street : "") + "}";
        }

        public static TL_geoPointAddress TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_geoPointAddress result = TL_geoPointAddress.constructor != constructor ? null : new TL_geoPointAddress();
            return TLdeserialize(TL_geoPointAddress.class, result, stream, constructor, exception);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            country_iso2 = stream.readString(exception);
            if (hasFlag(flags, 1)) {
                state = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                city = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                street = stream.readString(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeString(country_iso2);
            if (hasFlag(flags, 1)) {
                stream.writeString(state);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(city);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(street);
            }
        }
    }

    public static class StoryReaction extends TLObject {

        public TLGen_Peer peer_id;
        public StoryItem story;
        public TLRPC.Message message;

        public static StoryReaction TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            StoryReaction result = null;
            switch (constructor) {
                case TL_storyReaction.constructor:
                    result = new TL_storyReaction();
                    break;
                case TL_storyReactionPublicForward.constructor:
                    result = new TL_storyReactionPublicForward();
                    break;
                case TL_storyReactionPublicRepost.constructor:
                    result = new TL_storyReactionPublicRepost();
                    break;
            }
            return TLdeserialize(StoryReaction.class, result, stream, constructor, exception);
        }
    }

    public static class TL_storyReactionPublicForward extends StoryReaction {
        public final static int constructor = 0xbbab2643;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            message = TLRPC.Message.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            message.serializeToStream(stream);
        }
    }

    public static class TL_storyReactionPublicRepost extends StoryReaction {
        public final static int constructor = 0xcfcd0f13;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            story = StoryItem.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (story != null) {
                story.dialogId = DialogObject.getPeerDialogId(peer_id);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            peer_id.serializeToStream(stream);
            story.serializeToStream(stream);
        }
    }

    public static class TL_storyReaction extends StoryReaction {
        public final static int constructor = 0x6090d6d5;

        public int date;
        public TLRPC.Reaction reaction;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            reaction = TLRPC.Reaction.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            peer_id.serializeToStream(stream);
            stream.writeInt32(date);
            reaction.serializeToStream(stream);
        }
    }
}
