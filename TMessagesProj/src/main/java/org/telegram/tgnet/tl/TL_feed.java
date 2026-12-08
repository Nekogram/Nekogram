package org.telegram.tgnet.tl;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;

import java.util.ArrayList;

public class TL_feed {
    public static class FeedPosition extends TLObject {
        public static final int constructor = 0x5059dc73;

        public int date;
        public TLRPC.Peer peer;
        public int id;

        public static FeedPosition TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final FeedPosition result = constructor != FeedPosition.constructor ? null : new FeedPosition();
            return TLdeserialize(FeedPosition.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            date = stream.readInt32(exception);
            peer = TLRPC.Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            stream.writeInt32(id);
        }
    }
    public static abstract class FeedMessages extends TLObject {
        public static FeedMessages TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            FeedMessages result = null;
            switch (constructor) {
                case TL_feedMessagesNotModified.constructor:
                    result = new TL_feedMessagesNotModified();
                    break;
                case TL_feedMessages.constructor:
                    result = new TL_feedMessages();
                    break;
            }
            return TLdeserialize(FeedMessages.class, result, stream, constructor, exception);
        }
    }
    public static class TL_feedMessagesNotModified extends FeedMessages {
        public static final int constructor = 0xc7a196e2;

        public FeedSettings settings;

        public void readParams(InputSerializedData stream, boolean exception) {
            settings = FeedSettings.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            settings.serializeToStream(stream);
        }
    }
    public static class TL_feedMessages extends FeedMessages {
        public static final int constructor = 0xb5704d14;

        public int flags;
        public FeedSettings settings;
        public FeedPosition max_position;
        public FeedPosition min_position;
        public FeedPosition read_max_position;
        public ArrayList<TLRPC.Message> messages = new ArrayList<>();
        public ArrayList<TLRPC.Chat> chats = new ArrayList<>();
        public ArrayList<TLRPC.User> users = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            settings = FeedSettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                max_position = FeedPosition.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                min_position = FeedPosition.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                read_max_position = FeedPosition.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            messages = Vector.deserialize(stream, TLRPC.Message::TLdeserialize, exception);
            chats = Vector.deserialize(stream, TLRPC.Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLRPC.User::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, max_position != null);
            flags = setFlag(flags, FLAG_1, min_position != null);
            flags = setFlag(flags, FLAG_2, read_max_position != null);
            stream.writeInt32(flags);
            settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                max_position.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                min_position.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                read_max_position.serializeToStream(stream);
            }
            Vector.serialize(stream, messages);
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
        }
    }
    public static abstract class FeedItem extends TLObject {
        public static FeedItem TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            FeedItem result = null;
            switch (constructor) {
                case TL_feedItemMessage.constructor:
                    result = new TL_feedItemMessage();
                    break;
                case TL_feedItemInterestCategories.constructor:
                    result = new TL_feedItemInterestCategories();
                    break;
                case TL_feedItemMessageGroup.constructor:
                    result = new TL_feedItemMessageGroup();
                    break;
            }
            return TLdeserialize(FeedItem.class, result, stream, constructor, exception);
        }
    }
    public static class TL_feedItemMessage extends FeedItem {
        public static final int constructor = 0x7e73b3a5;

        public TLRPC.Message message;

        public void readParams(InputSerializedData stream, boolean exception) {
            message = TLRPC.Message.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            message.serializeToStream(stream);
        }
    }
    public static class TL_feedItemMessageGroup extends FeedItem {
        public static final int constructor = 0x652f4c71;

        public ArrayList<TLRPC.Message> messages = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            messages = Vector.deserialize(stream, TLRPC.Message::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            Vector.serialize(stream, messages);
        }
    }
    public static class TL_feedItemInterestCategories extends FeedItem {
        public static final int constructor = 0x6be7187b;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }
    public static class ForYouFeed extends TLObject {
        public static final int constructor = 0xbea16ebd;

        public int flags;
        public ArrayList<FeedItem> items = new ArrayList<>();
        public ArrayList<TLRPC.Chat> chats = new ArrayList<>();
        public ArrayList<TLRPC.User> users = new ArrayList<>();
        public long recommendation_id;

        public static ForYouFeed TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final ForYouFeed result = constructor != ForYouFeed.constructor ? null : new ForYouFeed();
            return TLdeserialize(ForYouFeed.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            items = Vector.deserialize(stream, FeedItem::TLdeserialize, exception);
            chats = Vector.deserialize(stream, TLRPC.Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLRPC.User::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_0)) {
                recommendation_id = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            Vector.serialize(stream, items);
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(recommendation_id);
            }
        }
    }
    public static class InterestCategory extends TLObject {
        public static final int constructor = 0x6c4666e3;

        public int flags;
        public int id;
        public String title;
        public String emoji;
        public long emoji_document_id;

        public static InterestCategory TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final InterestCategory result = constructor != InterestCategory.constructor ? null : new InterestCategory();
            return TLdeserialize(InterestCategory.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt32(exception);
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                emoji = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                emoji_document_id = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, emoji != null);
            flags = setFlag(flags, FLAG_1, emoji_document_id != 0);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeString(title);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(emoji);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt64(emoji_document_id);
            }
        }
    }
    public static abstract class InterestCategories extends TLObject {
        public static InterestCategories TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            InterestCategories result = null;
            switch (constructor) {
                case TL_interestCategoriesNotModified.constructor:
                    result = new TL_interestCategoriesNotModified();
                    break;
                case TL_interestCategories.constructor:
                    result = new TL_interestCategories();
                    break;
            }
            return TLdeserialize(InterestCategories.class, result, stream, constructor, exception);
        }
    }
    public static class TL_interestCategoriesNotModified extends InterestCategories {
        public static final int constructor = 0x79cf2195;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }
    public static class TL_interestCategories extends InterestCategories {
        public static final int constructor = 0xecb62fa0;

        public ArrayList<InterestCategory> categories = new ArrayList<>();
        public ArrayList<Integer> selected = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            categories = Vector.deserialize(stream, InterestCategory::TLdeserialize, exception);
            selected = Vector.deserializeInt(stream, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            Vector.serialize(stream, categories);
            Vector.serializeInt(stream, selected);
        }
    }

    public static class FeedSourcesSettings extends TLObject {
        public static final int constructor = 0x13e71cbc;

        public int flags;
        public boolean exclude_archive;
        /** null keeps the saved folders; an empty list means every channel */
        public ArrayList<Integer> filter_ids;

        public static FeedSourcesSettings TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final FeedSourcesSettings result = constructor != FeedSourcesSettings.constructor ? null : new FeedSourcesSettings();
            return TLdeserialize(FeedSourcesSettings.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            exclude_archive = hasFlag(flags, FLAG_0);
            if (hasFlag(flags, FLAG_1)) {
                filter_ids = Vector.deserializeInt(stream, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, exclude_archive);
            flags = setFlag(flags, FLAG_1, filter_ids != null);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_1)) {
                Vector.serializeInt(stream, filter_ids);
            }
        }
    }
    public static class FeedSettings extends TLObject {
        public static final int constructor = 0x721251fe;

        public int flags;
        public boolean exclude_archive;
        public boolean open_added;
        public ArrayList<Integer> filter_ids = new ArrayList<>();
        public String for_you_translate_to_lang;
        public ArrayList<String> for_you_do_not_translate_langs;

        public static FeedSettings TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final FeedSettings result = constructor != FeedSettings.constructor ? null : new FeedSettings();
            return TLdeserialize(FeedSettings.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            exclude_archive = hasFlag(flags, FLAG_0);
            open_added = hasFlag(flags, FLAG_1);
            filter_ids = Vector.deserializeInt(stream, exception);
            if (hasFlag(flags, FLAG_2)) {
                for_you_translate_to_lang = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                for_you_do_not_translate_langs = Vector.deserializeString(stream, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, exclude_archive);
            flags = setFlag(flags, FLAG_1, open_added);
            flags = setFlag(flags, FLAG_2, for_you_translate_to_lang != null);
            flags = setFlag(flags, FLAG_3, for_you_do_not_translate_langs != null);
            stream.writeInt32(flags);
            Vector.serializeInt(stream, filter_ids);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(for_you_translate_to_lang);
            }
            if (hasFlag(flags, FLAG_3)) {
                Vector.serializeString(stream, for_you_do_not_translate_langs);
            }
        }
    }
    public static abstract class InputFeedPost extends TLObject {
    }
    public static class TL_inputFeedPost extends InputFeedPost {
        public static final int constructor = 0x86083459;

        public TLRPC.InputPeer peer;
        public int msg_id;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            peer.serializeToStream(stream);
            stream.writeInt32(msg_id);
        }
    }
    public static class TL_inputFeedPostText extends InputFeedPost {
        public static final int constructor = 0xebbccfce;

        public TLRPC.TL_textWithEntities text;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            text.serializeToStream(stream);
        }
    }
    public static class HiddenChannel extends TLObject {
        public static final int constructor = 0xb1e5b0c4;

        public TLRPC.Peer peer;
        public int hidden_at;

        public static HiddenChannel TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final HiddenChannel result = constructor != HiddenChannel.constructor ? null : new HiddenChannel();
            return TLdeserialize(HiddenChannel.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = TLRPC.Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            hidden_at = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            peer.serializeToStream(stream);
            stream.writeInt32(hidden_at);
        }
    }
    public static class HiddenChannels extends TLObject {
        public static final int constructor = 0x0a5c48fa;

        public int count;
        public ArrayList<HiddenChannel> items = new ArrayList<>();
        public ArrayList<TLRPC.Chat> chats = new ArrayList<>();
        public ArrayList<TLRPC.User> users = new ArrayList<>();
        public String next_offset;

        public static HiddenChannels TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final HiddenChannels result = constructor != HiddenChannels.constructor ? null : new HiddenChannels();
            return TLdeserialize(HiddenChannels.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            count = stream.readInt32(exception);
            items = Vector.deserialize(stream, HiddenChannel::TLdeserialize, exception);
            chats = Vector.deserialize(stream, TLRPC.Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLRPC.User::TLdeserialize, exception);
            next_offset = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(count);
            Vector.serialize(stream, items);
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
            stream.writeString(next_offset);
        }
    }

    public static class TL_feed_getFeed extends TLMethod<FeedMessages> {
        public static final int constructor = 0x9be28f71;

        public int flags;
        public boolean offset_to_max_read;
        public int filter_id;
        /** Added's sources to save with this request; null keeps the saved ones. */
        public FeedSourcesSettings settings;
        public FeedPosition offset_position;
        public int add_offset;
        public int limit;
        public FeedPosition max_position;
        public FeedPosition min_position;
        public long hash;

        public FeedMessages deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return FeedMessages.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, offset_to_max_read);
            flags = setFlag(flags, FLAG_0, offset_position != null);
            flags = setFlag(flags, FLAG_1, max_position != null);
            flags = setFlag(flags, FLAG_2, min_position != null);
            flags = setFlag(flags, FLAG_4, settings != null);
            stream.writeInt32(flags);
            stream.writeInt32(filter_id);
            if (hasFlag(flags, FLAG_4)) {
                settings.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_0)) {
                offset_position.serializeToStream(stream);
            }
            stream.writeInt32(add_offset);
            stream.writeInt32(limit);
            if (hasFlag(flags, FLAG_1)) {
                max_position.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                min_position.serializeToStream(stream);
            }
            stream.writeInt64(hash);
        }
    }
    public static class TL_feed_readFeed extends TLMethod<TLRPC.Updates> {
        public static final int constructor = 0xb436c1ff;

        public int filter_id;
        public FeedPosition max_position;

        public TLRPC.Updates deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLRPC.Updates.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(filter_id);
            max_position.serializeToStream(stream);
        }
    }
    public static class TL_feed_getForYou extends TLMethod<ForYouFeed> {
        public static final int constructor = 0x33b8e5eb;

        public boolean refresh;
        public String query;
        public int limit;

        public ForYouFeed deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return ForYouFeed.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            flags = setFlag(flags, FLAG_0, query != null);
            flags = setFlag(flags, FLAG_1, refresh);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(query);
            }
            stream.writeInt32(limit);
        }
    }
    public static class TL_feed_getInterestCategories extends TLMethod<InterestCategories> {
        public static final int constructor = 0xba7a1dba;

        public long hash;

        public InterestCategories deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return InterestCategories.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(hash);
        }
    }
    public static class TL_feed_setInterestCategories extends TLMethod<TLRPC.Bool> {
        public static final int constructor = 0x9f2958dc;

        public ArrayList<Integer> category_ids = new ArrayList<>();

        public TLRPC.Bool deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLRPC.Bool.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            Vector.serializeInt(stream, category_ids);
        }
    }
    public static class TL_feed_likePost extends TLMethod<TLRPC.Bool> {
        public static final int constructor = 0x1b4b627e;

        public TLRPC.InputPeer peer;
        public int msg_id;

        public TLRPC.Bool deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLRPC.Bool.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            peer.serializeToStream(stream);
            stream.writeInt32(msg_id);
        }
    }
    public static class TL_feed_dislikePost extends TLMethod<TLRPC.Bool> {
        public static final int constructor = 0x4d70175c;

        public TLRPC.InputPeer peer;
        public int msg_id;

        public TLRPC.Bool deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLRPC.Bool.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            peer.serializeToStream(stream);
            stream.writeInt32(msg_id);
        }
    }
    public static class TL_feed_getSponsoredMessages extends TLMethod<TLRPC.messages_SponsoredMessages> {
        public static final int constructor = 0x87af16d4;

        public int flags;
        public boolean for_you;

        public TLRPC.messages_SponsoredMessages deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLRPC.messages_SponsoredMessages.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, for_you);
            stream.writeInt32(flags);
        }
    }
    public static class TL_feed_getSettings extends TLMethod<FeedSettings> {
        public static final int constructor = 0xc840bdc7;

        public FeedSettings deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return FeedSettings.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }
    public static class TL_feed_setSelectedTab extends TLMethod<FeedSettings> {
        public static final int constructor = 0xfc22dbd8;

        public boolean open_added;

        public FeedSettings deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return FeedSettings.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeBool(open_added);
        }
    }
    public static class TL_feed_setForYouSettings extends TLMethod<FeedSettings> {
        public static final int constructor = 0xde270467;

        public int flags;
        /** null turns For you's translation off */
        public String translate_to_lang;
        /** null keeps the saved list; empty clears it */
        public ArrayList<String> do_not_translate_langs;

        public FeedSettings deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return FeedSettings.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, translate_to_lang != null);
            flags = setFlag(flags, FLAG_1, do_not_translate_langs != null);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(translate_to_lang);
            }
            if (hasFlag(flags, FLAG_1)) {
                Vector.serializeString(stream, do_not_translate_langs);
            }
        }
    }
    public static class TL_feed_translatePosts extends TLMethod<TLRPC.TL_messages_translateResult> {
        public static final int constructor = 0xe6d7795e;

        public ArrayList<InputFeedPost> posts = new ArrayList<>();
        public String to_lang;

        public TLRPC.TL_messages_translateResult deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLRPC.TL_messages_translateResult.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            Vector.serialize(stream, posts);
            stream.writeString(to_lang);
        }
    }
    public static class TL_feed_getHiddenChannels extends TLMethod<HiddenChannels> {
        public static final int constructor = 0xed7bf82b;

        public int flags;
        public String query;
        public String offset = "";
        public int limit;

        public HiddenChannels deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return HiddenChannels.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, query != null);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(query);
            }
            stream.writeString(offset);
            stream.writeInt32(limit);
        }
    }
    public static class TL_feed_setChannelHidden extends TLMethod<TLRPC.Bool> {
        public static final int constructor = 0x1e9646f1;

        public TLRPC.InputChannel channel;
        public boolean hidden;

        public TLRPC.Bool deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLRPC.Bool.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            channel.serializeToStream(stream);
            stream.writeBool(hidden);
        }
    }
}
