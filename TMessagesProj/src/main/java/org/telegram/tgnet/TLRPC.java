/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.tgnet;

import android.graphics.Path;
import android.graphics.drawable.BitmapDrawable;
import android.text.TextUtils;
import android.util.SparseArray;

import androidx.annotation.Nullable;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.RichQuote;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.TranslateController;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.utils.tlutils.TLChatThemeHelper;
import org.telegram.messenger.utils.tlutils.TlUtils;
import org.telegram.tgnet.json.TLJsonBuilder;
import org.telegram.tgnet.json.TLJsonParser;
import org.telegram.tgnet.tl.TL_keyboard;
import org.telegram.tgnet.tl.TL_iv;
import org.telegram.tgnet.tl.legacy.TL_legacy_message;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.ui.Components.poll.PollAttachedMediaPack;
import org.telegram.ui.Stories.MessageMediaStoryFull;
import org.telegram.ui.Stories.MessageMediaStoryFull_old;
import org.telegram.tlgen.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Objects;

import tw.nekomimi.nekogram.tlv.TlViewer;

public class TLRPC {

    //public static final int MESSAGE_FLAG_UNREAD             = 0x00000001;
    //public static final int MESSAGE_FLAG_OUT                = 0x00000002;
    public static final int MESSAGE_FLAG_FWD                = 0x00000004;
    public static final int MESSAGE_FLAG_REPLY              = 0x00000008;
    //public static final int MESSAGE_FLAG_MENTION            = 0x00000010;
    //public static final int MESSAGE_FLAG_CONTENT_UNREAD     = 0x00000020;
    public static final int MESSAGE_FLAG_HAS_MARKUP         = 0x00000040;
    public static final int MESSAGE_FLAG_HAS_ENTITIES       = 0x00000080;
    public static final int MESSAGE_FLAG_HAS_FROM_ID        = 0x00000100;
    public static final int MESSAGE_FLAG_HAS_MEDIA          = 0x00000200;
    public static final int MESSAGE_FLAG_HAS_VIEWS          = 0x00000400;
    public static final int MESSAGE_FLAG_HAS_BOT_ID         = 0x00000800;
    public static final int MESSAGE_FLAG_EDITED             = 0x00008000;

    public static final int LAYER = 239;

    public static class TL_chatBannedRights extends TLObject {
        public static final int constructor = 0x9f120418;

        public int flags;
        public boolean view_messages;
        public boolean send_messages;
        public boolean send_media;
        public boolean send_stickers;
        public boolean send_gifs;
        public boolean send_games;
        public boolean send_inline;
        public boolean embed_links;
        public boolean send_polls;
        public boolean change_info;
        public boolean invite_users;
        public boolean pin_messages;
        public boolean manage_topics;
        public boolean send_photos;
        public boolean send_videos;
        public boolean send_roundvideos;
        public boolean send_audios;
        public boolean send_voices;
        public boolean send_docs;
        public boolean send_plain;
        public boolean edit_rank;
        public boolean send_reactions;
        public boolean manage_linked_peers;
        public int until_date;

        public static TL_chatBannedRights TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_chatBannedRights result = TL_chatBannedRights.constructor != constructor ? null : new TL_chatBannedRights();
            return TLdeserialize(TL_chatBannedRights.class, result, stream, constructor, exception);
        }

        public static TL_chatBannedRights clone(TL_chatBannedRights rights) {
            if (rights == null) return null;
            SerializedData data = new SerializedData(rights.getObjectSize());
            rights.serializeToStream(data);
            data = new SerializedData(data.toByteArray());
            return TLdeserialize(data, data.readInt32(false), false);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (!(obj instanceof TL_chatBannedRights)) return false;
            return this.flags == ((TL_chatBannedRights) obj).flags;
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            view_messages = hasFlag(flags, FLAG_0);
            send_messages = hasFlag(flags, FLAG_1);
            send_media = hasFlag(flags, FLAG_2);
            send_stickers = hasFlag(flags, FLAG_3);
            send_gifs = hasFlag(flags, FLAG_4);
            send_games = hasFlag(flags, FLAG_5);
            send_inline = hasFlag(flags, FLAG_6);
            embed_links = hasFlag(flags, FLAG_7);
            send_polls = hasFlag(flags, FLAG_8);
            change_info = hasFlag(flags, FLAG_10);
            invite_users = hasFlag(flags, FLAG_15);
            pin_messages = hasFlag(flags, FLAG_17);
            manage_topics = hasFlag(flags, FLAG_18);
            send_photos = hasFlag(flags, FLAG_19);
            send_videos = hasFlag(flags, FLAG_20);
            send_roundvideos = hasFlag(flags, FLAG_21);
            send_audios = hasFlag(flags, FLAG_22);
            send_voices = hasFlag(flags, FLAG_23);
            send_docs = hasFlag(flags, FLAG_24);
            send_plain = hasFlag(flags, FLAG_25);
            edit_rank = hasFlag(flags, FLAG_26);
            send_reactions = hasFlag(flags, FLAG_27);
            manage_linked_peers = hasFlag(flags, FLAG_28);
            if (send_media) {
                send_photos = true;
                send_videos = true;
                send_roundvideos = true;
                send_audios = true;
                send_voices = true;
                send_docs = true;
            }
            until_date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            if (ApplicationLoader.isAndroidTestEnvironment()) {
                stream.writeInt32(flags);
                stream.writeInt32(until_date);
                return;
            }

            if (send_photos && send_videos && send_roundvideos && send_audios && send_voices && send_docs) {
                send_media = true;
            } else {
                send_media = false;
            }
            if (send_plain && send_media && send_stickers) {
                send_messages = true;
            } else {
                send_messages = false;
            }
            flags = setFlag(flags, FLAG_0, view_messages);
            flags = setFlag(flags, FLAG_1, send_messages);
            flags = setFlag(flags, FLAG_2, send_media);
            flags = setFlag(flags, FLAG_3, send_stickers);
            flags = setFlag(flags, FLAG_4, send_gifs);
            flags = setFlag(flags, FLAG_5, send_games);
            flags = setFlag(flags, FLAG_6, send_inline);
            flags = setFlag(flags, FLAG_7, embed_links);
            flags = setFlag(flags, FLAG_8, send_polls);
            flags = setFlag(flags, FLAG_10, change_info);
            flags = setFlag(flags, FLAG_15, invite_users);
            flags = setFlag(flags, FLAG_17, pin_messages);
            flags = setFlag(flags, FLAG_18, manage_topics);
            flags = setFlag(flags, FLAG_19, send_photos);
            flags = setFlag(flags, FLAG_20, send_videos);
            flags = setFlag(flags, FLAG_21, send_roundvideos);
            flags = setFlag(flags, FLAG_22, send_audios);
            flags = setFlag(flags, FLAG_23, send_voices);
            flags = setFlag(flags, FLAG_24, send_docs);
            flags = setFlag(flags, FLAG_25, send_plain);
            flags = setFlag(flags, FLAG_26, edit_rank);
            flags = setFlag(flags, FLAG_27, send_reactions);
            flags = setFlag(flags, FLAG_28, manage_linked_peers);
            stream.writeInt32(flags);
            stream.writeInt32(until_date);
        }
    }

    public static class TL_draftMessage_layer165 extends TLGen_DraftMessage_draftMessage {
        public static final int constructor = 0xfd8e711f;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            no_webpage = hasFlag(flags, FLAG_1);
            if (hasFlag(flags, FLAG_0)) {
                TLGen_InputReplyTo_inputReplyToMessage reply_to = new TLGen_InputReplyTo_inputReplyToMessage();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
                this.reply_to = reply_to;
            }
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_3)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, no_webpage);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(reply_to instanceof TLGen_InputReplyTo_inputReplyToMessage ? ((TLGen_InputReplyTo_inputReplyToMessage) reply_to).reply_to_msg_id : 0);
            }
            stream.writeString(message);
            if (hasFlag(flags, FLAG_3)) {
                Vector.serialize(stream, entities);
            }
            stream.writeInt32(date);
        }
    }

    public static abstract class ChatPhoto extends TLObject {

        public int flags;
        public boolean has_video;
        public FileLocation photo_small;
        public FileLocation photo_big;
        public byte[] stripped_thumb;
        public int dc_id;
        public long photo_id;
        public BitmapDrawable strippedBitmap;

        public static ChatPhoto TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(stream, constructor, exception, true);
        }

        public static ChatPhoto TLdeserialize(InputSerializedData stream, int constructor, boolean exception,  boolean allowStripedThumb) {
            ChatPhoto result = null;
            switch (constructor) {
                case 0x1c6e1c11:
                    result = new TL_chatPhoto();
                    break;
                case 0x475cdbd5:
                    result = new TL_chatPhoto_layer115();
                    break;
                case 0x37c1011c:
                    result = new TL_chatPhotoEmpty();
                    break;
                case 0x6153276a:
                    result = new TL_chatPhoto_layer97();
                    break;
                case 0xd20b9f3c:
                    result = new TL_chatPhoto_layer126();
                    break;
                case 0x4790ee05:
                    result = new TL_chatPhoto_layer127();
                    break;
            }
            return TLdeserialize(ChatPhoto.class, result, stream, constructor, exception);
        }
    }

    public static class TL_chatPhoto extends ChatPhoto {
        public static final int constructor = 0x1c6e1c11;

        public void readParams(InputSerializedData stream, boolean exception) {
            readParams(stream, exception, true);
        }

        public void readParams(InputSerializedData stream, boolean exception, boolean allowStripedThumbs) {
            flags = stream.readInt32(exception);
            has_video = hasFlag(flags, FLAG_0);
            photo_id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_1)) {
                stripped_thumb = stream.readByteArray(exception);
            }
            dc_id = stream.readInt32(exception);
            photo_small = new TL_fileLocationToBeDeprecated();
            photo_small.volume_id = -photo_id;
            photo_small.local_id = 'a';
            photo_big = new TL_fileLocationToBeDeprecated();
            photo_big.volume_id = -photo_id;
            photo_big.local_id = 'c';

            if (allowStripedThumbs && stripped_thumb != null) {
                try {
                    strippedBitmap = new BitmapDrawable(ImageLoader.getStrippedPhotoBitmap(stripped_thumb, "b"));
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, has_video);
            stream.writeInt32(flags);
            stream.writeInt64(photo_id);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeByteArray(stripped_thumb);
            }
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_chatPhoto_layer115 extends TL_chatPhoto {
        public static final int constructor = 0x475cdbd5;

        public void readParams(InputSerializedData stream, boolean exception) {
            photo_small = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            photo_big = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            photo_small.serializeToStream(stream);
            photo_big.serializeToStream(stream);
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_chatPhotoEmpty extends ChatPhoto {
        public static final int constructor = 0x37c1011c;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_chatPhoto_layer97 extends TL_chatPhoto {
        public static final int constructor = 0x6153276a;

        public void readParams(InputSerializedData stream, boolean exception) {
            photo_small = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            photo_big = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            photo_small.serializeToStream(stream);
            photo_big.serializeToStream(stream);
        }
    }

    public static class TL_chatPhoto_layer126 extends TL_chatPhoto {
        public static final int constructor = 0xd20b9f3c;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            has_video = hasFlag(flags, FLAG_0);
            photo_small = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            photo_big = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, has_video);
            stream.writeInt32(flags);
            photo_small.serializeToStream(stream);
            photo_big.serializeToStream(stream);
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_chatPhoto_layer127 extends TL_chatPhoto {
        public static final int constructor = 0x4790ee05;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            has_video = hasFlag(flags, FLAG_0);
            photo_small = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            photo_big = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_1)) {
                stripped_thumb = stream.readByteArray(exception);
                try {
                    strippedBitmap = new BitmapDrawable(ImageLoader.getStrippedPhotoBitmap(stripped_thumb, "b"));
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, has_video);
            stream.writeInt32(flags);
            photo_small.serializeToStream(stream);
            photo_big.serializeToStream(stream);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeByteArray(stripped_thumb);
            }
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_premiumGiftOption extends TLObject {
        public static final int constructor = 0x79c059f7;

        public int flags;
        public int months;
        public String currency;
        public long amount;
        public String bot_url;
        public String store_product;

        public static TL_premiumGiftOption TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            TL_premiumGiftOption result = null;
            switch (constructor) {
                case TL_premiumGiftOption.constructor:
                    result = new TL_premiumGiftOption();
                    break;
                case TL_premiumGiftOption_layer199.constructor:
                    result = new TL_premiumGiftOption_layer199();
                    break;
            }
            return TLdeserialize(TL_premiumGiftOption.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            months = stream.readInt32(exception);
            currency = stream.readString(exception);
            amount = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_1)) {
                bot_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_0)) {
                store_product = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt32(months);
            stream.writeString(currency);
            stream.writeInt64(amount);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(bot_url);
            }
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(store_product);
            }
        }
    }

    public static class TL_premiumGiftOption_layer199 extends TL_premiumGiftOption {
        public static final int constructor = 0x74c34319;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            months = stream.readInt32(exception);
            currency = stream.readString(exception);
            amount = stream.readInt64(exception);
            bot_url = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                store_product = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt32(months);
            stream.writeString(currency);
            stream.writeInt64(amount);
            stream.writeString(bot_url);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(store_product);
            }
        }
    }

    public static class TL_error extends TLObject {
        public static final int constructor = 0xc4b9f9bb;

        public int code;
        public String text;

        public TL_error() {}
        public TL_error(String text) {
            this.text = text;
        }
        public TL_error(int code, String text) {
            this.code = code;
            this.text = text;
        }

        public static TL_error TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_error result = TL_error.constructor != constructor ? null : new TL_error();
            return TLdeserialize(TL_error.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            code = stream.readInt32(exception);
            text = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(code);
            stream.writeString(text);
        }
    }

    public static abstract class DocumentAttribute extends TLObject {
        public String alt;
        public TLGen_InputStickerSet stickerset;
        public double duration;
        public int flags;
        public TLGen_MaskCoords mask_coords;
        public boolean round_message;
        public boolean supports_streaming;
        public String file_name;
        public int w;
        public int h;
        public boolean mask;
        public String title;
        public String performer;
        public boolean voice;
        public byte[] waveform;
        public int preload_prefix_size;
        public double video_start_ts;
        public boolean nosound;
        public String video_codec;

        public static DocumentAttribute TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            DocumentAttribute result = null;
            switch (constructor) {
                case 0x3a556302:
                    result = new TL_documentAttributeSticker_layer55();
                    break;
                case 0xef02ce6:
                    result = new TL_documentAttributeVideo_layer159();
                    break;
                case 0x51448e5:
                    result = new TL_documentAttributeAudio_old();
                    break;
                case 0x6319d612:
                    result = new TL_documentAttributeSticker();
                    break;
                case 0x11b58939:
                    result = new TL_documentAttributeAnimated();
                    break;
                case 0x15590068:
                    result = new TL_documentAttributeFilename();
                    break;
                case TL_documentAttributeVideo.constructor:
                    result = new TL_documentAttributeVideo();
                    break;
                case TL_documentAttributeVideo_layer238.constructor:
                    result = new TL_documentAttributeVideo_layer238();
                    break;
                case TL_documentAttributeVideo_layer187.constructor:
                    result = new TL_documentAttributeVideo_layer187();
                    break;
                case TL_documentAttributeVideo_layer184.constructor:
                    result = new TL_documentAttributeVideo_layer184();
                    break;
                case 0x5910cccb:
                    result = new TL_documentAttributeVideo_layer65();
                    break;
                case 0xded218e0:
                    result = new TL_documentAttributeAudio_layer45();
                    break;
                case 0xfb0a5727:
                    result = new TL_documentAttributeSticker_old();
                    break;
                case 0x9801d2f7:
                    result = new TL_documentAttributeHasStickers();
                    break;
                case 0x994c9882:
                    result = new TL_documentAttributeSticker_old2();
                    break;
                case 0x6c37c15c:
                    result = new TL_documentAttributeImageSize();
                    break;
                case 0x9852f9c6:
                    result = new TL_documentAttributeAudio();
                    break;
                case 0xfd149899:
                    result = new TL_documentAttributeCustomEmoji();
                    break;
            }
            return TLdeserialize(DocumentAttribute.class, result, stream, constructor, exception);
        }
    }

    public static class TL_documentAttributeSticker_layer55 extends TL_documentAttributeSticker {
        public static final int constructor = 0x3a556302;

        public void readParams(InputSerializedData stream, boolean exception) {
            alt = stream.readString(exception);
            stickerset = TLGen_InputStickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(alt);
            stickerset.serializeToStream(stream);
        }
    }

    public static class TL_documentAttributeAudio_old extends TL_documentAttributeAudio {
        public static final int constructor = 0x51448e5;

        public void readParams(InputSerializedData stream, boolean exception) {
            duration = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) duration);
        }
    }

    public static class TL_documentAttributeSticker extends DocumentAttribute {
        public static final int constructor = 0x6319d612;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            mask = hasFlag(flags, FLAG_1);
            alt = stream.readString(exception);
            stickerset = TLGen_InputStickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                mask_coords = TLGen_MaskCoords.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, mask);
            stream.writeInt32(flags);
            stream.writeString(alt);
            stickerset.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                mask_coords.serializeToStream(stream);
            }
        }
    }

    public static class TL_documentAttributeAnimated extends DocumentAttribute {
        public static final int constructor = 0x11b58939;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_documentAttributeFilename extends DocumentAttribute {
        public static final int constructor = 0x15590068;

        public void readParams(InputSerializedData stream, boolean exception) {
            file_name = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(file_name);
        }
    }

    public static class TL_documentAttributeVideo extends DocumentAttribute {
        public static final int constructor = 0x34b22519;

        public TLGen_VideoMessageDisplayMetadata display_metadata;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            round_message = hasFlag(flags, FLAG_0);
            supports_streaming = hasFlag(flags, FLAG_1);
            nosound = hasFlag(flags, FLAG_3);
            duration = stream.readDouble(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_2)) {
                preload_prefix_size = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                video_start_ts = stream.readDouble(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                video_codec = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                display_metadata = TLGen_VideoMessageDisplayMetadata.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, round_message);
            flags = setFlag(flags, FLAG_1, supports_streaming);
            flags = setFlag(flags, FLAG_3, nosound);
            flags = setFlag(flags, FLAG_6, display_metadata != null);
            stream.writeInt32(flags);
            stream.writeDouble(duration);
            stream.writeInt32(w);
            stream.writeInt32(h);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(preload_prefix_size);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeDouble(video_start_ts);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(video_codec);
            }
            if (hasFlag(flags, FLAG_6)) {
                display_metadata.serializeToStream(stream);
            }
        }
    }

    public static class TL_documentAttributeVideo_layer238 extends TL_documentAttributeVideo {
        public static final int constructor = 0x43c57c48;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            round_message = hasFlag(flags, FLAG_0);
            supports_streaming = hasFlag(flags, FLAG_1);
            nosound = hasFlag(flags, FLAG_3);
            duration = stream.readDouble(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_2)) {
                preload_prefix_size = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                video_start_ts = stream.readDouble(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                video_codec = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, round_message);
            flags = setFlag(flags, FLAG_1, supports_streaming);
            flags = setFlag(flags, FLAG_3, nosound);
            stream.writeInt32(flags);
            stream.writeDouble(duration);
            stream.writeInt32(w);
            stream.writeInt32(h);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(preload_prefix_size);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeDouble(video_start_ts);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(video_codec);
            }
        }
    }

    public static class TL_documentAttributeVideo_layer187 extends TL_documentAttributeVideo {
        public static final int constructor = 0x17399fad;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            round_message = hasFlag(flags, FLAG_0);
            supports_streaming = hasFlag(flags, FLAG_1);
            nosound = hasFlag(flags, FLAG_3);
            duration = stream.readDouble(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_2)) {
                preload_prefix_size = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                video_start_ts = stream.readDouble(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, round_message);
            flags = setFlag(flags, FLAG_1, supports_streaming);
            flags = setFlag(flags, FLAG_3, nosound);
            stream.writeInt32(flags);
            stream.writeDouble(duration);
            stream.writeInt32(w);
            stream.writeInt32(h);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(preload_prefix_size);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeDouble(video_start_ts);
            }
        }
    }

    public static class TL_documentAttributeVideo_layer184 extends TL_documentAttributeVideo {
        public static final int constructor = 0xd38ff1c2;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            round_message = hasFlag(flags, FLAG_0);
            supports_streaming = hasFlag(flags, FLAG_1);
            nosound = hasFlag(flags, FLAG_3);
            duration = stream.readDouble(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_2)) {
                preload_prefix_size = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, round_message);
            flags = setFlag(flags, FLAG_1, supports_streaming);
            flags = setFlag(flags, FLAG_3, nosound);
            stream.writeInt32(flags);
            stream.writeDouble(duration);
            stream.writeInt32(w);
            stream.writeInt32(h);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(preload_prefix_size);
            }
        }
    }

    public static class TL_documentAttributeVideo_layer159 extends TL_documentAttributeVideo {
        public static final int constructor = 0xef02ce6;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            round_message = hasFlag(flags, FLAG_0);
            supports_streaming = hasFlag(flags, FLAG_1);
            duration = stream.readInt32(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, round_message);
            flags = setFlag(flags, FLAG_1, supports_streaming);
            stream.writeInt32(flags);
            stream.writeInt32((int) duration);
            stream.writeInt32(w);
            stream.writeInt32(h);
        }
    }

    public static class TL_documentAttributeVideo_layer65 extends TL_documentAttributeVideo {
        public static final int constructor = 0x5910cccb;

        public void readParams(InputSerializedData stream, boolean exception) {
            duration = stream.readInt32(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) duration);
            stream.writeInt32(w);
            stream.writeInt32(h);
        }
    }

    public static class TL_documentAttributeAudio_layer45 extends TL_documentAttributeAudio {
        public static final int constructor = 0xded218e0;

        public void readParams(InputSerializedData stream, boolean exception) {
            duration = stream.readInt32(exception);
            title = stream.readString(exception);
            performer = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) duration);
            stream.writeString(title);
            stream.writeString(performer);
        }
    }

    public static class TL_documentAttributeSticker_old extends TL_documentAttributeSticker {
        public static final int constructor = 0xfb0a5727;

        public void readParams(InputSerializedData stream, boolean exception) {
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_documentAttributeHasStickers extends DocumentAttribute {
        public static final int constructor = 0x9801d2f7;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_documentAttributeSticker_old2 extends TL_documentAttributeSticker {
        public static final int constructor = 0x994c9882;

        public void readParams(InputSerializedData stream, boolean exception) {
            alt = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(alt);
        }
    }

    public static class TL_documentAttributeImageSize extends DocumentAttribute {
        public static final int constructor = 0x6c37c15c;

        public void readParams(InputSerializedData stream, boolean exception) {
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(w);
            stream.writeInt32(h);
        }
    }

    public static class TL_documentAttributeAudio extends DocumentAttribute {
        public static final int constructor = 0x9852f9c6;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            voice = hasFlag(flags, FLAG_10);
            duration = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                performer = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                waveform = stream.readByteArray(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_10, voice);
            stream.writeInt32(flags);
            stream.writeInt32((int) duration);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(performer);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeByteArray(waveform);
            }
        }
    }

    public static class TL_documentAttributeCustomEmoji extends DocumentAttribute {
        public static final int constructor = 0xfd149899;

        public boolean free;
        public boolean text_color;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            free = hasFlag(flags, FLAG_0);
            text_color = hasFlag(flags, FLAG_1);
            alt = stream.readString(exception);
            stickerset = TLGen_InputStickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, free);
            flags = setFlag(flags, FLAG_1, text_color);
            stream.writeInt32(flags);
            stream.writeString(alt);
            stickerset.serializeToStream(stream);
        }
    }

    public static class TL_groupCall_layer201_2 extends TLGen_GroupCall_groupCall {
        public static final int constructor = 0xd597650c;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            join_muted = hasFlag(flags, FLAG_1);
            can_change_join_muted = hasFlag(flags, FLAG_2);
            join_date_asc = hasFlag(flags, FLAG_6);
            schedule_start_subscribed = hasFlag(flags, FLAG_8);
            can_start_video = hasFlag(flags, FLAG_9);
            record_video_active = hasFlag(flags, FLAG_11);
            rtmp_stream = hasFlag(flags, FLAG_12);
            listeners_hidden = hasFlag(flags, FLAG_13);
            conference = hasFlag(flags, FLAG_14);
            creator = hasFlag(flags, FLAG_15);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            participants_count = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_3)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream_dc_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                record_start_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                schedule_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                unmuted_video_count = stream.readInt32(exception);
            }
            unmuted_video_limit = stream.readInt32(exception);
            version = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_16)) {
                invite_link = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, join_muted);
            flags = setFlag(flags, FLAG_2, can_change_join_muted);
            flags = setFlag(flags, FLAG_6, join_date_asc);
            flags = setFlag(flags, FLAG_8, schedule_start_subscribed);
            flags = setFlag(flags, FLAG_9, can_start_video);
            flags = setFlag(flags, FLAG_11, record_video_active);
            flags = setFlag(flags, FLAG_12, rtmp_stream);
            flags = setFlag(flags, FLAG_13, listeners_hidden);
            flags = setFlag(flags, FLAG_14, conference);
            flags = setFlag(flags, FLAG_15, creator);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(participants_count);
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(stream_dc_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(record_start_date);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeInt32(schedule_date);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(unmuted_video_count);
            }
            stream.writeInt32(unmuted_video_limit);
            stream.writeInt32(version);
            if (hasFlag(flags, FLAG_16)) {
                stream.writeString(invite_link);
            }
        }
    }

    public static class TL_groupCall_layer201 extends TLGen_GroupCall_groupCall {
        public static final int constructor = 0xcdf8d3e3;

        private long conference_from_call;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            join_muted = hasFlag(flags, FLAG_1);
            can_change_join_muted = hasFlag(flags, FLAG_2);
            join_date_asc = hasFlag(flags, FLAG_6);
            schedule_start_subscribed = hasFlag(flags, FLAG_8);
            can_start_video = hasFlag(flags, FLAG_9);
            record_video_active = hasFlag(flags, FLAG_11);
            rtmp_stream = hasFlag(flags, FLAG_12);
            listeners_hidden = hasFlag(flags, FLAG_13);
            conference = hasFlag(flags, FLAG_14);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            participants_count = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_3)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream_dc_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                record_start_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                schedule_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                unmuted_video_count = stream.readInt32(exception);
            }
            unmuted_video_limit = stream.readInt32(exception);
            version = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_14)) {
                conference_from_call = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, join_muted);
            flags = setFlag(flags, FLAG_2, can_change_join_muted);
            flags = setFlag(flags, FLAG_6, join_date_asc);
            flags = setFlag(flags, FLAG_8, schedule_start_subscribed);
            flags = setFlag(flags, FLAG_9, can_start_video);
            flags = setFlag(flags, FLAG_11, record_video_active);
            flags = setFlag(flags, FLAG_12, rtmp_stream);
            flags = setFlag(flags, FLAG_13, listeners_hidden);
            flags = setFlag(flags, FLAG_14, conference);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(participants_count);
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(stream_dc_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(record_start_date);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeInt32(schedule_date);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(unmuted_video_count);
            }
            stream.writeInt32(unmuted_video_limit);
            stream.writeInt32(version);
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt64(conference_from_call);
            }
        }
    }

    public static class TL_channelBannedRights_layer92 extends TLObject {
        public static final int constructor = 0x58cf4249;

        public int flags;
        public boolean view_messages;
        public boolean send_messages;
        public boolean send_media;
        public boolean send_stickers;
        public boolean send_gifs;
        public boolean send_games;
        public boolean send_inline;
        public boolean embed_links;
        public int until_date;

        public static TL_channelBannedRights_layer92 TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_channelBannedRights_layer92 result = TL_channelBannedRights_layer92.constructor != constructor ? null : new TL_channelBannedRights_layer92();
            return TLdeserialize(TL_channelBannedRights_layer92.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            view_messages = hasFlag(flags, FLAG_0);
            send_messages = hasFlag(flags, FLAG_1);
            send_media = hasFlag(flags, FLAG_2);
            send_stickers = hasFlag(flags, FLAG_3);
            send_gifs = hasFlag(flags, FLAG_4);
            send_games = hasFlag(flags, FLAG_5);
            send_inline = hasFlag(flags, FLAG_6);
            embed_links = hasFlag(flags, FLAG_7);
            until_date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, view_messages);
            flags = setFlag(flags, FLAG_1, send_messages);
            flags = setFlag(flags, FLAG_2, send_media);
            flags = setFlag(flags, FLAG_3, send_stickers);
            flags = setFlag(flags, FLAG_4, send_gifs);
            flags = setFlag(flags, FLAG_5, send_games);
            flags = setFlag(flags, FLAG_6, send_inline);
            flags = setFlag(flags, FLAG_7, embed_links);
            stream.writeInt32(flags);
            stream.writeInt32(until_date);
        }
    }

    public static class TL_messagePeerReaction_layer154 extends TLGen_MessagePeerReaction_messagePeerReaction {
        public static final int constructor = 0xb156fe9c;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            big = hasFlag(flags, FLAG_0);
            unread = hasFlag(flags, FLAG_1);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            reaction = Reaction.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, big);
            flags = setFlag(flags, FLAG_1, unread);
            stream.writeInt32(flags);
            peer_id.serializeToStream(stream);
            reaction.serializeToStream(stream);
        }
    }

    public static class TL_messagePeerReaction_layer144 extends TLGen_MessagePeerReaction_messagePeerReaction {
        public static final int constructor = 0x51b67eff;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            big = hasFlag(flags, FLAG_0);
            unread = hasFlag(flags, FLAG_1);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            reaction = new TL_reactionEmoji();
            ((TL_reactionEmoji) reaction).emoticon = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, big);
            flags = setFlag(flags, FLAG_1, unread);
            stream.writeInt32(flags);
            peer_id.serializeToStream(stream);
            if (reaction instanceof TL_reactionEmoji)
                stream.writeString(((TL_reactionEmoji) reaction).emoticon);
            else
                stream.writeString("");
        }
    }

    public static class TL_messagePeerReaction_layer137 extends TLGen_MessagePeerReaction {
        public static final int constructor = 0x932844fa;

        public long user_id;

        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt64(exception);
            reaction = new TL_reactionEmoji();
            ((TL_reactionEmoji) reaction).emoticon = stream.readString(exception);
            peer_id = new TLGen_Peer_peerUser();
            peer_id.user_id = user_id;
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(user_id);
            if (reaction instanceof TL_reactionEmoji)
                stream.writeString(((TL_reactionEmoji) reaction).emoticon);
            else
                stream.writeString("");
        }
    }

    public static class PollAnswer extends TLObject {
        public int flags;
        public TL_textWithEntities text = new TL_textWithEntities();
        public byte[] option;
        public MessageMedia media;
        public InputMedia input_media;
        public TLGen_Peer added_by;
        public int date;
        
        public int unshuffled_index; // custom
        public long shuffle_hash; // custom

        private static PollAnswer fromConstructor(int constructor) {
            switch (constructor) {
                case TL_pollAnswer.constructor:
                    return new TL_pollAnswer();
                case TL_pollAnswer_layer223.constructor:
                    return new TL_pollAnswer_layer223();
                case TL_pollAnswer_layer178.constructor:
                    return new TL_pollAnswer_layer178();
                case TL_inputPollAnswer.constructor:
                    return new TL_inputPollAnswer();
            }
            return null;
        }

        public static PollAnswer TLdeserialize(InputSerializedData stream, boolean exception) {
            return TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public static PollAnswer TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(PollAnswer.class, fromConstructor(constructor), stream, constructor, exception);
        }
    }

    public static class TL_inputPollAnswer extends PollAnswer {
        public static final int constructor = 0x199FED96;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            text = TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                input_media = InputMedia.TLdeserialize(stream, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, input_media != null);
            stream.writeInt32(flags);
            text.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                input_media.serializeToStream(stream);
            }
        }
    }

    public static class TL_pollAnswer extends PollAnswer {
        public static final int constructor = 0x4B7D786A;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            text = TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
            option = stream.readByteArray(exception);
            if (hasFlag(flags, FLAG_0)) {
                media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                added_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
                date = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, media != null);
            flags = setFlag(flags, FLAG_1, added_by != null);
            stream.writeInt32(flags);
            text.serializeToStream(stream);
            stream.writeByteArray(option);
            if (hasFlag(flags, FLAG_0)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                added_by.serializeToStream(stream);
                stream.writeInt32(date);
            }
        }
    }

    public static class TL_pollAnswer_layer223 extends TL_pollAnswer {
        public static final int constructor = 0xff16e2ca;

        public void readParams(InputSerializedData stream, boolean exception) {
            text = TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
            option = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            text.serializeToStream(stream);
            stream.writeByteArray(option);
        }
    }

    public static class TL_pollAnswer_layer178 extends TL_pollAnswer {
        public static final int constructor = 0x6ca9c2e9;

        public void readParams(InputSerializedData stream, boolean exception) {
            text = new TL_textWithEntities();
            text.text = stream.readString(exception);
            option = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(text == null ? "" : text.text);
            stream.writeByteArray(option);
        }
    }

    public static class TL_messages_messagesSlice_layer215 extends TLGen_messages_Messages_messagesSlice {
        public static final int constructor = 0x762b263d;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            inexact = hasFlag(flags, FLAG_1);
            count = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                next_rate = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                offset_id_offset = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                search_flood = TLGen_SearchPostsFlood.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            messages = Vector.deserialize(stream, Message::TLdeserialize, exception);
            chats = Vector.deserialize(stream, TLGen_Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, inexact);
            stream.writeInt32(flags);
            stream.writeInt32(count);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(next_rate);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(offset_id_offset);
            }
            if (hasFlag(flags, FLAG_3)) {
                search_flood.serializeToStream(stream);
            }
            Vector.serialize(stream, messages);
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
        }
    }

    public static class TL_messages_messagesSlice_layer210 extends TLGen_messages_Messages_messagesSlice {
        public static final int constructor = 0x3a54685e;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            inexact = hasFlag(flags, FLAG_1);
            count = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                next_rate = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                offset_id_offset = stream.readInt32(exception);
            }
            messages = Vector.deserialize(stream, Message::TLdeserialize, exception);
            chats = Vector.deserialize(stream, TLGen_Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, inexact);
            stream.writeInt32(flags);
            stream.writeInt32(count);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(next_rate);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(offset_id_offset);
            }
            Vector.serialize(stream, messages);
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
        }
    }

    public static class TL_messages_messages_layer215 extends TLGen_messages_Messages_messages {
        public static final int constructor = 0x8c718e87;

        public void readParams(InputSerializedData stream, boolean exception) {
            messages = Vector.deserialize(stream, Message::TLdeserialize, exception);
            chats = Vector.deserialize(stream, TLGen_Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            Vector.serialize(stream, messages);
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
        }
    }

    public static abstract class ContactLink_layer101 extends TLObject {

        public static ContactLink_layer101 TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            ContactLink_layer101 result = null;
            switch (constructor) {
                case 0xfeedd3ad:
                    result = new TL_contactLinkNone();
                    break;
                case 0xd502c2d0:
                    result = new TL_contactLinkContact();
                    break;
                case 0x5f4f9247:
                    result = new TL_contactLinkUnknown();
                    break;
            }
            return TLdeserialize(ContactLink_layer101.class, result, stream, constructor, exception);
        }
    }

    public static class TL_contactLinkNone extends ContactLink_layer101 {
        public static final int constructor = 0xfeedd3ad;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_contactLinkContact extends ContactLink_layer101 {
        public static final int constructor = 0xd502c2d0;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_contactLinkUnknown extends ContactLink_layer101 {
        public static final int constructor = 0x5f4f9247;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_contacts_link_layer101 extends TLObject {
        public static final int constructor = 0x3ace484c;

        public ContactLink_layer101 my_link;
        public ContactLink_layer101 foreign_link;
        public TLGen_User user;

        public static TL_contacts_link_layer101 TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_contacts_link_layer101 result = TL_contacts_link_layer101.constructor != constructor ? null : new TL_contacts_link_layer101();
            return TLdeserialize(TL_contacts_link_layer101.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            my_link = ContactLink_layer101.TLdeserialize(stream, stream.readInt32(exception), exception);
            foreign_link = ContactLink_layer101.TLdeserialize(stream, stream.readInt32(exception), exception);
            user = TLGen_User.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            my_link.serializeToStream(stream);
            foreign_link.serializeToStream(stream);
            user.serializeToStream(stream);
        }
    }

    public static class TL_inputStickerSetItem extends TLObject {
        public static final int constructor = 0xffa0a496;

        public int flags;
        public TLGen_InputDocument document;
        public String emoji;
        public TLGen_MaskCoords mask_coords;

        public static TL_inputStickerSetItem TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_inputStickerSetItem result = TL_inputStickerSetItem.constructor != constructor ? null : new TL_inputStickerSetItem();
            return TLdeserialize(TL_inputStickerSetItem.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            document = TLGen_InputDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            emoji = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                mask_coords = TLGen_MaskCoords.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            document.serializeToStream(stream);
            stream.writeString(emoji);
            if (hasFlag(flags, FLAG_0)) {
                mask_coords.serializeToStream(stream);
            }
        }
    }

    public static class TL_chatAdminRights extends TLObject {
        public static final int constructor = 0x5fb224d5;

        public int flags;
        public boolean change_info;
        public boolean post_messages;
        public boolean edit_messages;
        public boolean delete_messages;
        public boolean ban_users;
        public boolean invite_users;
        public boolean pin_messages;
        public boolean add_admins;
        public boolean anonymous;
        public boolean manage_call;
        public boolean other;
        public boolean manage_topics;
        public boolean post_stories;
        public boolean edit_stories;
        public boolean delete_stories;
        public boolean manage_direct_messages;
        public boolean manage_ranks;
        public boolean manage_linked_peers;
        public boolean manage_welcome_messages;

        public static TL_chatAdminRights TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_chatAdminRights result = TL_chatAdminRights.constructor != constructor ? null : new TL_chatAdminRights();
            return TLdeserialize(TL_chatAdminRights.class, result, stream, constructor, exception);
        }

        public static TL_chatAdminRights clone(TL_chatAdminRights rights) {
            if (rights == null) return null;
            SerializedData data = new SerializedData(rights.getObjectSize());
            rights.serializeToStream(data);
            data = new SerializedData(data.toByteArray());
            return TLdeserialize(data, data.readInt32(false), false);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (!(obj instanceof TL_chatAdminRights)) return false;
            return this.flags == ((TL_chatAdminRights) obj).flags;
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            change_info = hasFlag(flags, FLAG_0);
            post_messages = hasFlag(flags, FLAG_1);
            edit_messages = hasFlag(flags, FLAG_2);
            delete_messages = hasFlag(flags, FLAG_3);
            ban_users = hasFlag(flags, FLAG_4);
            invite_users = hasFlag(flags, FLAG_5);
            pin_messages = hasFlag(flags, FLAG_7);
            add_admins = hasFlag(flags, FLAG_9);
            anonymous = hasFlag(flags, FLAG_10);
            manage_call = hasFlag(flags, FLAG_11);
            other = hasFlag(flags, FLAG_12);
            manage_topics = hasFlag(flags, FLAG_13);
            post_stories = hasFlag(flags, FLAG_14);
            edit_stories = hasFlag(flags, FLAG_15);
            delete_stories = hasFlag(flags, FLAG_16);
            manage_direct_messages = hasFlag(flags, FLAG_17);
            manage_ranks = hasFlag(flags, FLAG_18);
            manage_linked_peers = hasFlag(flags, FLAG_19);
            manage_welcome_messages = hasFlag(flags, FLAG_20);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, change_info);
            flags = setFlag(flags, FLAG_1, post_messages);
            flags = setFlag(flags, FLAG_2, edit_messages);
            flags = setFlag(flags, FLAG_3, delete_messages);
            flags = setFlag(flags, FLAG_4, ban_users);
            flags = setFlag(flags, FLAG_5, invite_users);
            flags = setFlag(flags, FLAG_7, pin_messages);
            flags = setFlag(flags, FLAG_9, add_admins);
            flags = setFlag(flags, FLAG_10, anonymous);
            flags = setFlag(flags, FLAG_11, manage_call);
            flags = setFlag(flags, FLAG_12, other);
            flags = setFlag(flags, FLAG_13, manage_topics);
            flags = setFlag(flags, FLAG_14, post_stories);
            flags = setFlag(flags, FLAG_15, edit_stories);
            flags = setFlag(flags, FLAG_16, delete_stories);
            flags = setFlag(flags, FLAG_17, manage_direct_messages);
            flags = setFlag(flags, FLAG_18, manage_ranks);
            flags = setFlag(flags, FLAG_19, manage_linked_peers);
            flags = setFlag(flags, FLAG_20, manage_welcome_messages);
            stream.writeInt32(flags);
        }
    }

    public static class TL_pollResults_layer111 extends TLGen_PollResults_pollResults {
        public static final int constructor = 0xc87024a2;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            min = hasFlag(flags, FLAG_0);
            if (hasFlag(flags, FLAG_1)) {
                results = Vector.deserialize(stream, TLGen_PollAnswerVoters::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                total_voters = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                recent_voters = VectorLegacy.deserialize_IntUserIdAsPeer(stream, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, min);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_1)) {
                Vector.serialize(stream, results);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(total_voters);
            }
            if (hasFlag(flags, FLAG_3)) {
                VectorLegacy.serialize_PeerAsIntUserId(stream, recent_voters);
            }
        }
    }

    public static class TL_pollResults_layer131 extends TLGen_PollResults_pollResults {
        public static final int constructor = 0xbadcc1a3;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            min = hasFlag(flags, FLAG_0);
            if (hasFlag(flags, FLAG_1)) {
                results = Vector.deserialize(stream, TLGen_PollAnswerVoters::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                total_voters = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                recent_voters = VectorLegacy.deserialize_IntUserIdAsPeer(stream, exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                solution = stream.readString(exception);
                solution_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, min);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_1)) {
                Vector.serialize(stream, results);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(total_voters);
            }
            if (hasFlag(flags, FLAG_3)) {
                VectorLegacy.serialize_PeerAsIntUserId(stream, recent_voters);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(solution);
                Vector.serialize(stream, solution_entities);
            }
        }
    }

    public static class TL_pollResults_layer158 extends TLGen_PollResults_pollResults {
        public static final int constructor = 0xdcb82ea3;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            min = hasFlag(flags, FLAG_0);
            if (hasFlag(flags, FLAG_1)) {
                results = Vector.deserialize(stream, TLGen_PollAnswerVoters::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                total_voters = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                recent_voters = VectorLegacy.deserialize_LongUserIdAsPeer(stream, exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                solution = stream.readString(exception);
                solution_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, min);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_1)) {
                Vector.serialize(stream, results);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(total_voters);
            }
            if (hasFlag(flags, FLAG_3)) {
                VectorLegacy.serialize_PeerAsLongUserId(stream, recent_voters);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(solution);
                Vector.serialize(stream, solution_entities);
            }
        }
    }

    public static class TL_pollAnswerVoters_layer223 extends TLGen_PollAnswerVoters_pollAnswerVoters {
        public static final int constructor = 0x3b6ddad2;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            chosen = hasFlag(flags, FLAG_0);
            correct = hasFlag(flags, FLAG_1);
            option = stream.readByteArray(exception);
            voters = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, chosen);
            flags = setFlag(flags, FLAG_1, correct);
            stream.writeInt32(flags);
            stream.writeByteArray(option);
            stream.writeInt32(voters);
        }
    }

    public static class TL_geoPoint_layer81 extends TLGen_GeoPoint_geoPoint {
        public static final int constructor = 0x2049d70c;

        public void readParams(InputSerializedData stream, boolean exception) {
            _long = stream.readDouble(exception);
            lat = stream.readDouble(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeDouble(_long);
            stream.writeDouble(lat);
        }
    }

    public static class TL_chatInvite_layer165 extends TLGen_ChatInvite_chatInvite {
        public static final int constructor = 0x300c44c1;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            channel = hasFlag(flags, FLAG_0);
            broadcast = hasFlag(flags, FLAG_1);
            isPublic = hasFlag(flags, FLAG_2);
            megagroup = hasFlag(flags, FLAG_3);
            request_needed = hasFlag(flags, FLAG_6);
            verified = hasFlag(flags, FLAG_7);
            scam = hasFlag(flags, FLAG_8);
            fake = hasFlag(flags, FLAG_9);
            title = stream.readString(exception);
            boolean hasAbout = hasFlag(flags, FLAG_5);
            if (hasAbout) {
                about = stream.readString(exception);
            }
            photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            participants_count = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_4)) {
                participants = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                color = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, channel);
            flags = setFlag(flags, FLAG_1, broadcast);
            flags = setFlag(flags, FLAG_2, isPublic);
            flags = setFlag(flags, FLAG_3, megagroup);
            flags = setFlag(flags, FLAG_5, about != null);
            flags = setFlag(flags, FLAG_6, request_needed);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, scam);
            flags = setFlag(flags, FLAG_9, fake);
            stream.writeInt32(flags);
            stream.writeString(title);
            if (about != null) {
                stream.writeString(about);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(participants_count);
            if (hasFlag(flags, FLAG_4)) {
                Vector.serialize(stream, participants);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(color);
            }
        }
    }

    public static class TL_sendMessageUploadVideoAction_old extends TLGen_SendMessageAction_sendMessageUploadVideoAction {
        public static final int constructor = 0x92042ff7;

        public void readParams(InputSerializedData stream, boolean exception) {
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_sendMessageUploadAudioAction_old extends TLGen_SendMessageAction_sendMessageUploadAudioAction {
        public static final int constructor = 0xe6ac8a6f;

        public void readParams(InputSerializedData stream, boolean exception) {
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_sendMessageUploadDocumentAction_old extends TLGen_SendMessageAction_sendMessageUploadDocumentAction {
        public static final int constructor = 0x8faee98e;

        public void readParams(InputSerializedData stream, boolean exception) {
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_sendMessageUploadRoundAction_layer66 extends TLGen_SendMessageAction_sendMessageUploadRoundAction {
        public static final int constructor = 0xbb718624;

        public void readParams(InputSerializedData stream, boolean exception) {
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_sendMessageUploadPhotoAction_old extends TLGen_SendMessageAction_sendMessageUploadPhotoAction {
        public static final int constructor = 0x990a3c1a;

        public void readParams(InputSerializedData stream, boolean exception) {
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_themeSettings_layer131 extends TLGen_ThemeSettings_themeSettings {
        public static final int constructor = 0x9c14984a;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            base_theme = TLGen_BaseTheme.TLdeserialize(stream, stream.readInt32(exception), exception);
            accent_color = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                int color = stream.readInt32(exception);
                if (color != 0) {
                    message_colors.add(color);
                }
            }
            if (hasFlag(flags, FLAG_0)) {
                int color = stream.readInt32(exception);
                if (color != 0) {
                    message_colors.add(0, color);
                }
            }
            if (hasFlag(flags, FLAG_1)) {
                wallpaper = TLGen_WallPaper.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            base_theme.serializeToStream(stream);
            stream.writeInt32(accent_color);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(message_colors.size() > 1 ? message_colors.get(1) : 0);
            }
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(message_colors.size() > 0 ? message_colors.get(0) : 0);
            }
            if (hasFlag(flags, FLAG_1)) {
                wallpaper.serializeToStream(stream);
            }
        }
    }

    public static class TL_messageMediaUnsupported_old extends TL_messageMediaUnsupported {
        public static final int constructor = 0x29632a36;

        public void readParams(InputSerializedData stream, boolean exception) {
            bytes = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (stream instanceof TlViewer.CleanSerializedData) {
                stream.writeInt32(TL_messageMediaUnsupported.constructor);
                return;
            }
            stream.writeInt32(constructor);
            stream.writeByteArray(bytes);
        }
    }

    public static class TL_messageMediaAudio_layer45 extends MessageMedia {
        public static final int constructor = 0xc6b68300;

        public void readParams(InputSerializedData stream, boolean exception) {
            audio_unused = Audio.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            audio_unused.serializeToStream(stream);
        }
    }

    public static class TL_messageMediaPhoto_old extends TL_messageMediaPhoto {
        public static final int constructor = 0xc8c45a2a;

        public void readParams(InputSerializedData stream, boolean exception) {
            photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            photo.serializeToStream(stream);
        }
    }

    public static class TL_messageMediaInvoice extends MessageMedia {
        public static final int constructor = 0xf6a548d3;

        public TLGen_WebDocument webPhoto;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            shipping_address_requested = hasFlag(flags, FLAG_1);
            test = hasFlag(flags, FLAG_3);
            title = stream.readString(exception);
            description = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                webPhoto = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                receipt_msg_id = stream.readInt32(exception);
            }
            currency = stream.readString(exception);
            total_amount = stream.readInt64(exception);
            start_param = stream.readString(exception);
            if (hasFlag(flags, FLAG_4)) {
                extended_media.clear();
                extended_media.add(TLGen_MessageExtendedMedia.TLdeserialize(stream, stream.readInt32(exception), exception));
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, shipping_address_requested);
            flags = setFlag(flags, FLAG_3, test);
            stream.writeInt32(flags);
            stream.writeString(title);
            stream.writeString(description);
            if (hasFlag(flags, FLAG_0)) {
                webPhoto.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(receipt_msg_id);
            }
            stream.writeString(currency);
            stream.writeInt64(total_amount);
            stream.writeString(start_param);
            if (hasFlag(flags, FLAG_4)) {
                extended_media.get(0).serializeToStream(stream);
            }
        }
    }

    public static class TL_messageMediaInvoice_layer145 extends TL_messageMediaInvoice {
        public static final int constructor = 0x84551347;

        public TLGen_WebDocument photo;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            shipping_address_requested = hasFlag(flags, FLAG_1);
            test = hasFlag(flags, FLAG_3);
            title = stream.readString(exception);
            description = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                receipt_msg_id = stream.readInt32(exception);
            }
            currency = stream.readString(exception);
            total_amount = stream.readInt64(exception);
            start_param = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, shipping_address_requested);
            flags = setFlag(flags, FLAG_3, test);
            stream.writeInt32(flags);
            stream.writeString(title);
            stream.writeString(description);
            if (hasFlag(flags, FLAG_0)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(receipt_msg_id);
            }
            stream.writeString(currency);
            stream.writeInt64(total_amount);
            stream.writeString(start_param);
        }
    }

    public static class TL_messageMediaUnsupported extends MessageMedia {
        public static final int constructor = 0x9f84f49e;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_messageMediaEmpty extends MessageMedia {
        public static final int constructor = 0x3ded6320;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_messageMediaVenue extends MessageMedia {
        public static final int constructor = 0x2ec0533f;

        public String icon; //custom
        public String emoji; //custom
        public long query_id; //custom
        public String result_id; //custom
        public TL_stories.TL_geoPointAddress geoAddress; //custom

        public void readParams(InputSerializedData stream, boolean exception) {
            geo = TLGen_GeoPoint.TLdeserialize(stream, stream.readInt32(exception), exception);
            title = stream.readString(exception);
            address = stream.readString(exception);
            provider = stream.readString(exception);
            venue_id = stream.readString(exception);
            venue_type = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            geo.serializeToStream(stream);
            stream.writeString(title);
            stream.writeString(address);
            stream.writeString(provider);
            stream.writeString(venue_id);
            stream.writeString(venue_type);
        }
    }

    public static class TL_messageMediaVenue_layer71 extends MessageMedia {
        public static final int constructor = 0x7912b71f;

        public void readParams(InputSerializedData stream, boolean exception) {
            geo = TLGen_GeoPoint.TLdeserialize(stream, stream.readInt32(exception), exception);
            title = stream.readString(exception);
            address = stream.readString(exception);
            provider = stream.readString(exception);
            venue_id = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            geo.serializeToStream(stream);
            stream.writeString(title);
            stream.writeString(address);
            stream.writeString(provider);
            stream.writeString(venue_id);
        }
    }

    public static class TL_messageMediaVideo_old extends TL_messageMediaVideo_layer45 {
        public static final int constructor = 0xa2d24290;

        public void readParams(InputSerializedData stream, boolean exception) {
            video_unused = Video.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            video_unused.serializeToStream(stream);
        }
    }

    public static class TL_messageMediaDocument extends MessageMedia {
        public static final int constructor = 0x52d8ccd9;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            nopremium = hasFlag(flags, FLAG_3);
            spoiler = hasFlag(flags, FLAG_4);
            video = hasFlag(flags, FLAG_6);
            round = hasFlag(flags, FLAG_7);
            voice = hasFlag(flags, FLAG_8);
            live_photo = hasFlag(flags, FLAG_11);
            if (hasFlag(flags, FLAG_0)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                alt_documents = Vector.deserialize(stream, Document::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                video_cover = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                video_timestamp = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                ttl_seconds = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, nopremium);
            flags = setFlag(flags, FLAG_4, spoiler);
            flags = setFlag(flags, FLAG_6, video);
            flags = setFlag(flags, FLAG_7, round);
            flags = setFlag(flags, FLAG_8, voice);
            flags = setFlag(flags, FLAG_11, live_photo);
            flags = setFlag(flags, FLAG_12, webpage != null);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                document.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                Vector.serialize(stream, alt_documents);
            }
            if (hasFlag(flags, FLAG_9)) {
                video_cover.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(video_timestamp);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(ttl_seconds);
            }
        }
    }

    public static class TL_messageMediaDocument_layer197_2 extends TL_messageMediaDocument {
        public static final int constructor = 0xdbbdf614;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            nopremium = hasFlag(flags, FLAG_3);
            spoiler = hasFlag(flags, FLAG_4);
            video = hasFlag(flags, FLAG_6);
            round = hasFlag(flags, FLAG_7);
            voice = hasFlag(flags, FLAG_8);
            if (hasFlag(flags, FLAG_0)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                alt_documents = Vector.deserialize(stream, Document::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                video_cover = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                ttl_seconds = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, nopremium);
            flags = setFlag(flags, FLAG_4, spoiler);
            flags = setFlag(flags, FLAG_6, video);
            flags = setFlag(flags, FLAG_7, round);
            flags = setFlag(flags, FLAG_8, voice);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                document.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                Vector.serialize(stream, alt_documents);
            }
            if (hasFlag(flags, FLAG_9)) {
                video_cover.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(ttl_seconds);
            }
        }
    }

    public static class TL_messageMediaDocument_layer197 extends TL_messageMediaDocument {
        public static final int constructor = 0xdd570bd5;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            nopremium = hasFlag(flags, FLAG_3);
            spoiler = hasFlag(flags, FLAG_4);
            video = hasFlag(flags, FLAG_6);
            round = hasFlag(flags, FLAG_7);
            voice = hasFlag(flags, FLAG_8);
            if (hasFlag(flags, FLAG_0)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                alt_documents = Vector.deserialize(stream, Document::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                ttl_seconds = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, nopremium);
            flags = setFlag(flags, FLAG_4, spoiler);
            flags = setFlag(flags, FLAG_6, video);
            flags = setFlag(flags, FLAG_7, round);
            flags = setFlag(flags, FLAG_8, voice);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                document.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                Vector.serialize(stream, alt_documents);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(ttl_seconds);
            }
        }
    }

    public static class TL_messageMediaDocument_layer187 extends TL_messageMediaDocument {
        public static final int constructor = 0x4cf4d72d;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            nopremium = hasFlag(flags, FLAG_3);
            spoiler = hasFlag(flags, FLAG_4);
            video = hasFlag(flags, FLAG_6);
            round = hasFlag(flags, FLAG_7);
            voice = hasFlag(flags, FLAG_8);
            if (hasFlag(flags, FLAG_0)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                alt_documents.add(Document.TLdeserialize(stream, stream.readInt32(exception), exception));
            }
            if (hasFlag(flags, FLAG_2)) {
                ttl_seconds = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, nopremium);
            flags = setFlag(flags, FLAG_4, spoiler);
            flags = setFlag(flags, FLAG_6, video);
            flags = setFlag(flags, FLAG_7, round);
            flags = setFlag(flags, FLAG_8, voice);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                document.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                alt_documents.get(0).serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(ttl_seconds);
            }
        }
    }

    public static class TL_messageMediaDocument_layer159 extends TL_messageMediaDocument {
        public static final int constructor = 0x9cb070d7;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            nopremium = hasFlag(flags, FLAG_3);
            spoiler = hasFlag(flags, FLAG_4);
            if (hasFlag(flags, FLAG_0)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            } else {
                document = new TL_documentEmpty();
            }
            if (hasFlag(flags, FLAG_2)) {
                ttl_seconds = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, nopremium);
            flags = setFlag(flags, FLAG_4, spoiler);
            flags = setFlag(flags, FLAG_0, document != null);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                document.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(ttl_seconds);
            }
        }
    }

    public static class TL_messageMediaDocument_layer74 extends TL_messageMediaDocument {
        public static final int constructor = 0x7c4414d3;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            } else {
                document = new TL_documentEmpty();
            }
            if (hasFlag(flags, FLAG_1)) {
                captionLegacy = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                ttl_seconds = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                document.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(captionLegacy);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(ttl_seconds);
            }
        }
    }

    public static class TL_messageMediaDocument_old extends TL_messageMediaDocument {
        public static final int constructor = 0x2fda2204;

        public void readParams(InputSerializedData stream, boolean exception) {
            document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            document.serializeToStream(stream);
        }
    }

    public static class TL_messageMediaDocument_layer68 extends TL_messageMediaDocument {
        public static final int constructor = 0xf3e02ea8;

        public void readParams(InputSerializedData stream, boolean exception) {
            document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            captionLegacy = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            document.serializeToStream(stream);
            stream.writeString(captionLegacy);
        }
    }

    public static class TL_messageMediaPhoto extends MessageMedia {
        public static final int constructor = 0xe216eb63;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            spoiler = hasFlag(flags, FLAG_3);
            live_photo = hasFlag(flags, FLAG_4);
            if (hasFlag(flags, FLAG_0)) {
                photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            } else {
                photo = new TL_photoEmpty();
            }
            if (hasFlag(flags, FLAG_2)) {
                ttl_seconds = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, spoiler);
            flags = setFlag(flags, FLAG_4, live_photo);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(ttl_seconds);
            }
            if (hasFlag(flags, FLAG_4)) {
                document.serializeToStream(stream);
            }
        }
    }

    public static class TL_messageMediaPhoto_layer223 extends TL_messageMediaPhoto {
        public static final int constructor = 0x695150d7;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            spoiler = hasFlag(flags, FLAG_3);
            if (hasFlag(flags, FLAG_0)) {
                photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            } else {
                photo = new TL_photoEmpty();
            }
            if (hasFlag(flags, FLAG_2)) {
                ttl_seconds = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, spoiler);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(ttl_seconds);
            }
        }
    }

    public static class TL_messageMediaPoll extends MessageMedia {
        public static final int constructor = 0x773f4e66;

        public TLGen_Poll poll;
        public TLGen_PollResults results;
        public MessageMedia attached_media;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            poll = TLGen_Poll.TLdeserialize(stream, stream.readInt32(exception), exception);
            results = TLGen_PollResults.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                attached_media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, attached_media != null);
            stream.writeInt32(flags);
            poll.serializeToStream(stream);
            results.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                attached_media.serializeToStream(stream);
            }
        }
    }

    public static class TL_messageMediaPoll_layer223 extends TL_messageMediaPoll {
        public static final int constructor = 0x4bd6e798;

        public void readParams(InputSerializedData stream, boolean exception) {
            poll = TLGen_Poll.TLdeserialize(stream, stream.readInt32(exception), exception);
            results = TLGen_PollResults.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            poll.serializeToStream(stream);
            results.serializeToStream(stream);
        }
    }

    public static class TL_messageMediaPhoto_layer74 extends TL_messageMediaPhoto {
        public static final int constructor = 0xb5223b0f;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            } else {
                photo = new TL_photoEmpty();
            }
            if (hasFlag(flags, FLAG_1)) {
                captionLegacy = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                ttl_seconds = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(captionLegacy);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(ttl_seconds);
            }
        }
    }

    public static class TL_inputMediaInvoice extends InputMedia {
        public static final int constructor = 0x405fef0d;

        public int flags;
        public String title;
        public String description;
        public TLGen_InputWebDocument photo;
        public TLGen_Invoice invoice;
        public byte[] payload;
        public String provider;
        public TLGen_DataJSON provider_data;
        public String start_param;
        public InputMedia extend_media;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            title = stream.readString(exception);
            description = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                photo = TLGen_InputWebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            invoice = TLGen_Invoice.TLdeserialize(stream, stream.readInt32(exception), exception);
            payload = stream.readByteArray(exception);
            if (hasFlag(flags, FLAG_3)) {
                provider = stream.readString(exception);
            }
            provider_data = TLGen_DataJSON.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_1)) {
                start_param = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                extend_media = InputMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeString(title);
            stream.writeString(description);
            if (hasFlag(flags, FLAG_0)) {
                photo.serializeToStream(stream);
            }
            invoice.serializeToStream(stream);
            stream.writeByteArray(payload);
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(provider);
            }
            provider_data.serializeToStream(stream);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(start_param);
            }
            if (hasFlag(flags, FLAG_2)) {
                extend_media.serializeToStream(stream);
            }
        }
    }

    public static class TL_messageMediaGeoLive extends MessageMedia {
        public static final int constructor = 0xb940c666;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            geo = TLGen_GeoPoint.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                heading = stream.readInt32(exception);
            }
            period = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_1)) {
                proximity_notification_radius = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            geo.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(heading);
            }
            stream.writeInt32(period);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(proximity_notification_radius);
            }
        }
    }

    public static class TL_messageMediaGeoLive_layer119 extends TL_messageMediaGeoLive {
        public static final int constructor = 0x7c3c2609;

        public void readParams(InputSerializedData stream, boolean exception) {
            geo = TLGen_GeoPoint.TLdeserialize(stream, stream.readInt32(exception), exception);
            period = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            geo.serializeToStream(stream);
            stream.writeInt32(period);
        }
    }

    public static class TL_messageMediaGame extends MessageMedia {
        public static final int constructor = 0xfdb19008;

        public void readParams(InputSerializedData stream, boolean exception) {
            game = TLGen_Game.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            game.serializeToStream(stream);
        }
    }

    public static class TL_messageMediaContact_layer81 extends TL_messageMediaContact {
        public static final int constructor = 0x5e7d2f39;

        public void readParams(InputSerializedData stream, boolean exception) {
            phone_number = stream.readString(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            user_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(phone_number);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeInt32((int) user_id);
        }
    }

    public static class TL_messageMediaPhoto_layer68 extends TL_messageMediaPhoto {
        public static final int constructor = 0x3d8ce53d;

        public void readParams(InputSerializedData stream, boolean exception) {
            photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            captionLegacy = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            photo.serializeToStream(stream);
            stream.writeString(captionLegacy);
        }
    }

    public static class TL_messageMediaVideo_layer45 extends MessageMedia {
        public static final int constructor = 0x5bcf1675;

        public void readParams(InputSerializedData stream, boolean exception) {
            video_unused = Video.TLdeserialize(stream, stream.readInt32(exception), exception);
            captionLegacy = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            video_unused.serializeToStream(stream);
            stream.writeString(captionLegacy);
        }
    }

    public static class TL_messageMediaContact_layer131 extends TL_messageMediaContact {
        public static final int constructor = 0xcbf24940;

        public void readParams(InputSerializedData stream, boolean exception) {
            phone_number = stream.readString(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            vcard = stream.readString(exception);
            user_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(phone_number);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeString(vcard);
            stream.writeInt32((int) user_id);
        }
    }

    public static class TL_messageMediaContact extends MessageMedia {
        public static final int constructor = 0x70322949;

        public void readParams(InputSerializedData stream, boolean exception) {
            phone_number = stream.readString(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            vcard = stream.readString(exception);
            user_id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(phone_number);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeString(vcard);
            stream.writeInt64(user_id);
        }
    }

    public static class TL_messageMediaVideoStream extends MessageMedia {
        public static final int constructor = 0xca5cab89;

        public int flags;
        public TLGen_InputGroupCall call;
        public boolean rtmp_stream;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            rtmp_stream = hasFlag(flags, FLAG_0);
            call = TLGen_InputGroupCall.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, rtmp_stream);
            stream.writeInt32(flags);
            call.serializeToStream(stream);
        }
    }

    public static class TL_messageMediaDice extends MessageMedia {
        public static final int constructor = 0x8cbec07;

        public int value;
        public String emoticon;
        public TLGen_messages_EmojiGameOutcome game_outcome;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            value = stream.readInt32(exception);
            emoticon = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                game_outcome = TLGen_messages_EmojiGameOutcome.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt32(value);
            stream.writeString(emoticon);
            if (hasFlag(flags, FLAG_0)) {
                game_outcome.serializeToStream(stream);
            }
        }
    }

    public static class TL_messageMediaDice_layer220 extends TL_messageMediaDice {
        public static final int constructor = 0x3f7ee58b;

        public void readParams(InputSerializedData stream, boolean exception) {
            value = stream.readInt32(exception);
            emoticon = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(value);
            stream.writeString(emoticon);
        }
    }

    public static class TL_messageMediaDice_layer111 extends TL_messageMediaDice {
        public static final int constructor = 0x638fe46b;

        public void readParams(InputSerializedData stream, boolean exception) {
            value = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(value);
        }
    }

    public static class TL_messageMediaGeo extends MessageMedia {
        public static final int constructor = 0x56e0d474;

        public void readParams(InputSerializedData stream, boolean exception) {
            geo = TLGen_GeoPoint.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            geo.serializeToStream(stream);
        }
    }

    public static class TL_messageMediaWebPage extends MessageMedia {
        public static final int constructor = 0xddf10c3b;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            force_large_media = hasFlag(flags, FLAG_0);
            force_small_media = hasFlag(flags, FLAG_1);
            manual = hasFlag(flags, FLAG_3);
            safe = hasFlag(flags, FLAG_4);
            webpage = TLGen_WebPage.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, force_large_media);
            flags = setFlag(flags, FLAG_1, force_small_media);
            flags = setFlag(flags, FLAG_3, manual);
            flags = setFlag(flags, FLAG_4, safe);
            stream.writeInt32(flags);
            webpage.serializeToStream(stream);
        }
    }

    public static class TL_messageMediaWebPage_layer165 extends TL_messageMediaWebPage {
        public static final int constructor = 0xa32dd600;

        public void readParams(InputSerializedData stream, boolean exception) {
            webpage = TLGen_WebPage.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            webpage.serializeToStream(stream);
        }
    }

    public static class TL_peerNotifySettings_layer77 extends TLGen_PeerNotifySettings_peerNotifySettings {
        public static final int constructor = 0x9acda4c0;

        private String sound;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            show_previews = hasFlag(flags, FLAG_0);
            silent = hasFlag(flags, FLAG_1);
            mute_until = stream.readInt32(exception);
            sound = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, show_previews);
            flags = setFlag(flags, FLAG_1, silent);
            stream.writeInt32(flags);
            stream.writeInt32(mute_until);
            stream.writeString(sound);
        }
    }

    public static class TL_peerNotifySettings_layer139 extends TLGen_PeerNotifySettings_peerNotifySettings {
        public static final int constructor = 0xaf509d20;

        private String sound;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                show_previews = stream.readBool(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                silent = stream.readBool(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                mute_until = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                sound = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeBool(show_previews);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeBool(silent);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(mute_until);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(sound);
            }
        }
    }

    public static class TL_peerNotifySettings_layer47 extends TLGen_PeerNotifySettings_peerNotifySettings {
        public static final int constructor = 0x8d5e11ee;

        private String sound;
        private int events_mask;

        public void readParams(InputSerializedData stream, boolean exception) {
            mute_until = stream.readInt32(exception);
            sound = stream.readString(exception);
            show_previews = stream.readBool(exception);
            events_mask = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(mute_until);
            stream.writeString(sound);
            stream.writeBool(show_previews);
            stream.writeInt32(events_mask);
        }
    }

    public static class TL_peerNotifySettingsEmpty_layer77 extends TLGen_PeerNotifySettings {
        public static final int constructor = 0x70a68512;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }
    
    public static class TL_help_premiumPromo_layer144 extends TL_help_premiumPromo {
        public static final int constructor = 0x8a4f3c29;

        public void readParams(InputSerializedData stream, boolean exception) {
            status_text = stream.readString(exception);
            status_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            video_sections = Vector.deserializeString(stream, exception);
            videos = Vector.deserialize(stream, Document::TLdeserialize, exception);
            currency = stream.readString(exception);
            monthly_amount = stream.readInt64(exception);
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(status_text);
            Vector.serialize(stream, status_entities);
            Vector.serializeString(stream, video_sections);
            Vector.serialize(stream, videos);
            stream.writeString(currency);
            stream.writeInt64(monthly_amount);
            Vector.serialize(stream, users);
        }
    }

    public static class TL_help_premiumPromo_layer140 extends TL_help_premiumPromo {
        public static final int constructor = 0xe0360f1b;

        public void readParams(InputSerializedData stream, boolean exception) {
            status_text = stream.readString(exception);
            status_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            video_sections = Vector.deserializeString(stream, exception);
            videos = Vector.deserialize(stream, Document::TLdeserialize, exception);
            currency = stream.readString(exception);
            monthly_amount = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(status_text);
            Vector.serialize(stream, status_entities);
            Vector.serializeString(stream, video_sections);
            Vector.serialize(stream, videos);
            stream.writeString(currency);
            stream.writeInt64(monthly_amount);
        }
    }

    public static class TL_help_premiumPromo extends TLObject {
        public static final int constructor = 0x5334759c;

        public String status_text;
        public ArrayList<MessageEntity> status_entities = new ArrayList<>();
        public ArrayList<String> video_sections = new ArrayList<>();
        public ArrayList<Document> videos = new ArrayList<>();
        public ArrayList<TLGen_PremiumSubscriptionOption> period_options = new ArrayList<>();
        public ArrayList<TLGen_User> users = new ArrayList<>();
        public String currency;
        public long monthly_amount;

        public static TL_help_premiumPromo TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            TL_help_premiumPromo result = null;
            switch (constructor) {
                case 0x5334759c:
                    result = new TL_help_premiumPromo();
                    break;
                case 0x8a4f3c29:
                    result = new TL_help_premiumPromo_layer144();
                    break;
                case 0xe0360f1b:
                    result = new TL_help_premiumPromo_layer140();
                    break;
            }
            result = TLdeserialize(TL_help_premiumPromo.class, result, stream, constructor, exception);
            if (result != null && result.currency != null) {
                TLGen_PremiumSubscriptionOption option = new TLGen_PremiumSubscriptionOption_premiumSubscriptionOption();
                option.months = 1;
                option.currency = result.currency;
                option.amount = result.monthly_amount;
                option.store_product = "telegram_premium";
                result.period_options.add(option);
            }
            return result;
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            status_text = stream.readString(exception);
            status_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            video_sections = Vector.deserializeString(stream, exception);
            videos = Vector.deserialize(stream, Document::TLdeserialize, exception);
            period_options = Vector.deserialize(stream, TLGen_PremiumSubscriptionOption::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(status_text);
            Vector.serialize(stream, status_entities);
            Vector.serializeString(stream, video_sections);
            Vector.serialize(stream, videos);
            Vector.serialize(stream, period_options);
            Vector.serialize(stream, users);
        }
    }

    public static abstract class messages_StickerSet extends TLObject {

        public StickerSet set;
        public ArrayList<TLGen_StickerPack> packs = new ArrayList<>();
        public ArrayList<TLGen_StickerKeyword> keywords = new ArrayList<>();
        public ArrayList<Document> documents = new ArrayList<>();

        public static TL_messages_stickerSet TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            TL_messages_stickerSet result = null;
            switch (constructor) {
                case 0x6e153f16:
                    result = new TL_messages_stickerSet();
                    break;
                case 0xb60a24a6:
                    result = new TL_messages_stickerSet_layer146();
                    break;
                case 0xd3f924eb:
                    result = new TL_messages_stickerSetNotModified();
                    break;
            }
            return TLdeserialize(TL_messages_stickerSet.class, result, stream, constructor, exception);
        }
    }

    public static class TL_messages_stickerSet_layer146 extends TL_messages_stickerSet {
        public static final int constructor = 0xb60a24a6;

        public void readParams(InputSerializedData stream, boolean exception) {
            set = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            packs = Vector.deserialize(stream, TLGen_StickerPack::TLdeserialize, exception);
            documents = Vector.deserialize(stream, Document::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            set.serializeToStream(stream);
            Vector.serialize(stream, packs);
            Vector.serialize(stream, documents);
        }
    }

    public static class TL_messages_stickerSet extends messages_StickerSet {
        public static final int constructor = 0x6e153f16;

        public void readParams(InputSerializedData stream, boolean exception) {
            set = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            packs = Vector.deserialize(stream, TLGen_StickerPack::TLdeserialize, exception);
            keywords = Vector.deserialize(stream, TLGen_StickerKeyword::TLdeserialize, exception);
            documents = Vector.deserialize(stream, Document::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            set.serializeToStream(stream);
            Vector.serialize(stream, packs);
            Vector.serialize(stream, keywords);
            Vector.serialize(stream, documents);
        }
    }

    public static class TL_messages_stickerSetNotModified extends TL_messages_stickerSet {
        public static final int constructor = 0xd3f924eb;

        public void readParams(InputSerializedData stream, boolean exception) {

        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static abstract class Audio extends TLObject {
        public long id;
        public long access_hash;
        public int date;
        public int duration;
        public String mime_type;
        public int size;
        public int dc_id;
        public long user_id;
        public byte[] key;
        public byte[] iv;

        public static Audio TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            Audio result = null;
            switch (constructor) {
                case 0x586988d8:
                    result = new TL_audioEmpty_layer45();
                    break;
                case 0xf9e35055:
                    result = new TL_audio_layer45();
                    break;
                case 0x427425e7:
                    result = new TL_audio_old();
                    break;
                case 0x555555F6:
                    result = new TL_audioEncrypted();
                    break;
                case 0xc7ac6496:
                    result = new TL_audio_old2();
                    break;
            }
            return TLdeserialize(Audio.class, result, stream, constructor, exception);
        }
    }

    public static class TL_audioEmpty_layer45 extends Audio {
        public static final int constructor = 0x586988d8;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
        }
    }

    public static class TL_audio_layer45 extends Audio {
        public static final int constructor = 0xf9e35055;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            duration = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeInt32(duration);
            stream.writeString(mime_type);
            stream.writeInt32(size);
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_audio_old extends TL_audio_layer45 {
        public static final int constructor = 0x427425e7;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            duration = stream.readInt32(exception);
            size = stream.readInt32(exception);
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32((int) user_id);
            stream.writeInt32(date);
            stream.writeInt32(duration);
            stream.writeInt32(size);
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_audioEncrypted extends TL_audio_layer45 {
        public static final int constructor = 0x555555F6;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            duration = stream.readInt32(exception);
            size = stream.readInt32(exception);
            dc_id = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32((int) user_id);
            stream.writeInt32(date);
            stream.writeInt32(duration);
            stream.writeInt32(size);
            stream.writeInt32(dc_id);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
        }
    }

    public static class TL_audio_old2 extends TL_audio_layer45 {
        public static final int constructor = 0xc7ac6496;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            duration = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32((int) user_id);
            stream.writeInt32(date);
            stream.writeInt32(duration);
            stream.writeString(mime_type);
            stream.writeInt32(size);
            stream.writeInt32(dc_id);
        }
    }

    public static abstract class ReplyMarkup extends TLObject {
        public int flags;
        public boolean resize;
        public boolean single_use;
        public boolean is_persistent;
        public boolean selective;
        public boolean force_reply;
        public String placeholder;

        public static ReplyMarkup TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(ReplyMarkup.class, fromConstructor(constructor), stream, constructor, exception);
        }

        private static ReplyMarkup fromConstructor(int constructor) {
            switch (constructor) {
                case TL_replyKeyboardMarkup.constructor:
                    return new TL_replyKeyboardMarkup();
                case TL_replyKeyboardHide.constructor:
                    return new TL_replyKeyboardHide();
                case TL_replyKeyboardForceReply.constructor:
                    return new TL_replyKeyboardForceReply();
                case TL_replyKeyboardMarkup_layer129.constructor:
                    return new TL_replyKeyboardMarkup_layer129();
                case TL_replyKeyboardForceReply_layer129.constructor:
                    return new TL_replyKeyboardForceReply_layer129();
                case TL_replyInlineMarkup.constructor:
                    return new TL_replyInlineMarkup();
                case TL_replyInlineMarkup_layer228_old.constructor:
                    return new TL_replyInlineMarkup_layer228_old();
                case TL_replyInlineMarkup_layer228.constructor:
                    return new TL_replyInlineMarkup_layer228();
                default:
                    return null;
            }
        }
    }

    public static class TL_replyKeyboardMarkup extends ReplyMarkup {
        public static final int constructor = 0x85dd99d1;

        public ArrayList<TLGen_KeyboardButtonRow> rows = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            resize = hasFlag(flags, FLAG_0);
            single_use = hasFlag(flags, FLAG_1);
            selective = hasFlag(flags, FLAG_2);
            is_persistent = hasFlag(flags, FLAG_4);
            force_reply = hasFlag(flags, FLAG_5);
            rows = Vector.deserialize(stream, TLGen_KeyboardButtonRow::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_3)) {
                placeholder = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, resize);
            flags = setFlag(flags, FLAG_1, single_use);
            flags = setFlag(flags, FLAG_2, selective);
            flags = setFlag(flags, FLAG_4, is_persistent);
            flags = setFlag(flags, FLAG_5, force_reply);
            stream.writeInt32(flags);
            Vector.serialize(stream, rows);
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(placeholder);
            }
        }
    }

    public static class TL_replyKeyboardHide extends ReplyMarkup {
        public static final int constructor = 0xa03e5b85;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            selective = hasFlag(flags, FLAG_2);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, selective);
            stream.writeInt32(flags);
        }
    }

    public static class TL_replyKeyboardForceReply extends ReplyMarkup {
        public static final int constructor = 0x86b40b08;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            single_use = hasFlag(flags, FLAG_1);
            selective = hasFlag(flags, FLAG_2);
            if (hasFlag(flags, FLAG_3)) {
                placeholder = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, single_use);
            flags = setFlag(flags, FLAG_2, selective);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(placeholder);
            }
        }
    }

    public static class TL_replyKeyboardMarkup_layer129 extends TL_replyKeyboardMarkup {
        public static final int constructor = 0x3502758c;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            resize = hasFlag(flags, FLAG_0);
            single_use = hasFlag(flags, FLAG_1);
            selective = hasFlag(flags, FLAG_2);
            rows = Vector.deserialize(stream, TLGen_KeyboardButtonRow::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, resize);
            flags = setFlag(flags, FLAG_1, single_use);
            flags = setFlag(flags, FLAG_2, selective);
            stream.writeInt32(flags);
            Vector.serialize(stream, rows);
        }
    }

    public static class TL_replyKeyboardForceReply_layer129 extends TL_replyKeyboardForceReply {
        public static final int constructor = 0xf4108aa0;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            single_use = hasFlag(flags, FLAG_1);
            selective = hasFlag(flags, FLAG_2);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, single_use);
            flags = setFlag(flags, FLAG_2, selective);
            stream.writeInt32(flags);
        }
    }

    public static class TL_replyInlineMarkup extends ReplyMarkup {
        public static final int constructor = 0xB2B15770;

        public ArrayList<TL_keyboard.KeyboardInlineButtonRow> rows = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            force_reply = hasFlag(flags, FLAG_5);
            rows = Vector.deserialize(stream, TL_keyboard.KeyboardInlineButtonRow::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_5, force_reply);
            stream.writeInt32(flags);
            Vector.serialize(stream, rows);
        }
    }

    public static class TL_replyInlineMarkup_layer228_old extends TL_replyInlineMarkup {
        public static final int constructor = 0x58F7FCB6;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            force_reply = hasFlag(flags, FLAG_5);
            rows = Vector.deserialize(stream, TL_keyboard.KeyboardInlineButtonRow::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_5, force_reply);
            stream.writeInt32(flags);
            Vector.serialize(stream, rows);
        }
    }

    public static class TL_replyInlineMarkup_layer228 extends TL_replyInlineMarkup {
        public static final int constructor = 0x48a30254;

        public void readParams(InputSerializedData stream, boolean exception) {
            rows = Vector.deserialize(stream, TL_keyboard.KeyboardInlineButtonRow::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            Vector.serialize(stream, rows);
        }
    }

    public static class WebPageAttribute extends TLObject {
        public int flags;

        private static WebPageAttribute fromConstructor(int constructor) {
            switch (constructor) {
                case TL_webPageAttributeTheme.constructor:              return new TL_webPageAttributeTheme();
                case TL_webPageAttributeStory_layer162.constructor:     return new TL_webPageAttributeStory_layer162();
                case TL_webPageAttributeStory.constructor:              return new TL_webPageAttributeStory();
                case TL_webPageAttributeStickerSet.constructor:         return new TL_webPageAttributeStickerSet();
                case TL_webPageAttributeUniqueStarGift.constructor:     return new TL_webPageAttributeUniqueStarGift();
                case TL_webPageAttributeStarGiftCollection.constructor: return new TL_webPageAttributeStarGiftCollection();
                case TL_webPageAttributeStarGiftAuction.constructor:    return new TL_webPageAttributeStarGiftAuction();
                case TL_webPageAttributeStarGiftAuction_layer219.constructor: return new TL_webPageAttributeStarGiftAuction_layer219();
                case TL_webPageAttributeAiComposeTone.constructor:      return new TL_webPageAttributeAiComposeTone();
            }
            return null;
        }

        public static WebPageAttribute TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(WebPageAttribute.class, fromConstructor(constructor), stream, constructor, exception);
        }
    }

    public static class TL_webPageAttributeStarGiftAuction extends WebPageAttribute {
        public final static int constructor = 0x01C641C2;

        public TL_stars.StarGift gift;
        public int end_date;

        @Deprecated
        public int center_color;

        @Deprecated
        public int edge_color;

        @Deprecated
        public int text_color;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            gift = TL_stars.StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            end_date = stream.readInt32(exception);

            if (gift != null && gift.background != null) {
                center_color = gift.background.center_color;
                edge_color = gift.background.edge_color;
                text_color = gift.background.text_color;
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            gift.serializeToStream(stream);
            stream.writeInt32(end_date);
        }
    }

    public static class TL_webPageAttributeAiComposeTone extends WebPageAttribute {
        public final static int constructor = 0x7781fe18;

        public long emoji_id;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            emoji_id = stream.readInt64(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(emoji_id);
        }
    }

    public static class TL_webPageAttributeStarGiftAuction_layer219 extends TL_webPageAttributeStarGiftAuction {
        public final static int constructor = 0x34986ab;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            gift = TL_stars.StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            end_date = stream.readInt32(exception);
            center_color = stream.readInt32(exception);
            edge_color = stream.readInt32(exception);
            text_color = stream.readInt32(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            gift.serializeToStream(stream);
            stream.writeInt32(end_date);
            stream.writeInt32(center_color);
            stream.writeInt32(edge_color);
            stream.writeInt32(text_color);
        }
    }

    public static class TL_webPageAttributeStory extends WebPageAttribute {
        public final static int constructor = 0x2e94c3e7;

        public TLGen_Peer peer;
        public int id;
        public TL_stories.StoryItem storyItem;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                storyItem = TL_stories.StoryItem.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            peer.serializeToStream(stream);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_0)) {
                storyItem.serializeToStream(stream);
            }
        }
    }

    public static class TL_webPageAttributeStickerSet extends WebPageAttribute {
        public final static int constructor = 0x50cc03d3;

        public TLGen_Peer peer;
        public boolean emojis;
        public boolean text_color;
        public ArrayList<TLRPC.Document> stickers = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            emojis = hasFlag(flags, FLAG_0);
            text_color = hasFlag(flags, FLAG_1);
            stickers = Vector.deserialize(stream, Document::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, emojis);
            flags = setFlag(flags, FLAG_1, text_color);
            stream.writeInt32(flags);
            Vector.serialize(stream, stickers);
        }
    }

    public static class TL_webPageAttributeStarGiftCollection extends WebPageAttribute {
        public final static int constructor = 0x31cad303;

        public ArrayList<TLRPC.Document> icons = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            icons = Vector.deserialize(stream, TLRPC.Document::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            Vector.serialize(stream, icons);
        }
    }

    public static class TL_webPageAttributeUniqueStarGift extends WebPageAttribute {
        public final static int constructor = 0xcf6f6db8;

        public TL_stars.StarGift gift;

        public void readParams(InputSerializedData stream, boolean exception) {
            gift = TL_stars.StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            gift.serializeToStream(stream);
        }
    }

    public static class TL_webPageAttributeStory_layer162 extends TL_webPageAttributeStory {
        public static final int constructor = 0x939a4671;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            long user_id = stream.readInt64(exception);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = user_id;
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                storyItem = TL_stories.StoryItem.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (storyItem != null) {
                flags |= 1;
            } else {
                flags &= ~1;
            }
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(peer.user_id);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_0)) {
                storyItem.serializeToStream(stream);
            }
        }
    }

    public static class TL_webPageAttributeTheme extends WebPageAttribute {
        public static final int constructor = 0x54b56617;

        public ArrayList<Document> documents = new ArrayList<>();
        public TLGen_ThemeSettings settings;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                documents = Vector.deserialize(stream, Document::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                settings = TLGen_ThemeSettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                Vector.serialize(stream, documents);
            }
            if (hasFlag(flags, FLAG_1)) {
                settings.serializeToStream(stream);
            }
        }
    }

    /** Layers 136-144 had a list of emoji instead of {@code ChatReactions}. */
    private static TLGen_ChatReactions chatReactionsFromEmoji(ArrayList<String> emoji) {
        if (emoji.isEmpty()) {
            return new TLGen_ChatReactions_chatReactionsNone();
        }
        final TLGen_ChatReactions_chatReactionsSome result = new TLGen_ChatReactions_chatReactionsSome();
        for (String emoticon : emoji) {
            final TL_reactionEmoji reaction = new TL_reactionEmoji();
            reaction.emoticon = emoticon;
            result.reactions.add(reaction);
        }
        return result;
    }

    public static class TL_channelFull_layer110 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0x2d895c74;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            can_set_stickers = hasFlag(flags, FLAG_7);
            hidden_prehistory = hasFlag(flags, FLAG_10);
            can_view_stats = hasFlag(flags, FLAG_12);
            can_set_location = hasFlag(flags, FLAG_16);
            has_scheduled = hasFlag(flags, FLAG_19);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                online_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                available_min_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                linked_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                location = TLGen_ChannelLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                slowmode_seconds = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                slowmode_next_send_date = stream.readInt32(exception);
            }
            pts = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            flags = setFlag(flags, FLAG_7, can_set_stickers);
            flags = setFlag(flags, FLAG_10, hidden_prehistory);
            flags = setFlag(flags, FLAG_12, can_view_stats);
            flags = setFlag(flags, FLAG_16, can_set_location);
            flags = setFlag(flags, FLAG_19, has_scheduled);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(online_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(available_min_id);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32((int) linked_chat_id);
            }
            if (hasFlag(flags, FLAG_15)) {
                location.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(slowmode_seconds);
            }
            if (hasFlag(flags, FLAG_18)) {
                stream.writeInt32(slowmode_next_send_date);
            }
            stream.writeInt32(pts);
        }
    }

    public static class TL_chatFull_layer144 extends TLGen_ChatFull_chatFull {
        public static final int constructor = 0xd18ee226;

        private ArrayList<String> available_reactions_legacy = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_set_username = hasFlag(flags, FLAG_7);
            has_scheduled = hasFlag(flags, FLAG_8);
            id = stream.readInt64(exception);
            about = stream.readString(exception);
            participants = TLGen_ChatParticipants.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_13)) {
                exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                call = TLGen_InputGroupCall.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                ttl_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                groupcall_default_join_as = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                theme_emoticon = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                requests_pending = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                recent_requesters = Vector.deserializeLong(stream, exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                available_reactions_legacy = Vector.deserializeString(stream, exception);
                available_reactions = chatReactionsFromEmoji(available_reactions_legacy);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_7, can_set_username);
            flags = setFlag(flags, FLAG_8, has_scheduled);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeString(about);
            participants.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                chat_photo.serializeToStream(stream);
            }
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_13)) {
                exported_invite.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_3)) {
                Vector.serialize(stream, bot_info);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_12)) {
                call.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(ttl_period);
            }
            if (hasFlag(flags, FLAG_15)) {
                groupcall_default_join_as.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeString(theme_emoticon);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(requests_pending);
            }
            if (hasFlag(flags, FLAG_17)) {
                Vector.serializeLong(stream, recent_requesters);
            }
            if (hasFlag(flags, FLAG_18)) {
                Vector.serializeString(stream, available_reactions_legacy);
            }
        }
    }

    public static class TL_channelFull_layer176 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0x680b773c;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            can_set_stickers = hasFlag(flags, FLAG_7);
            hidden_prehistory = hasFlag(flags, FLAG_10);
            can_set_location = hasFlag(flags, FLAG_16);
            has_scheduled = hasFlag(flags, FLAG_19);
            can_view_stats = hasFlag(flags, FLAG_20);
            blocked = hasFlag(flags, FLAG_22);
            flags2 = stream.readInt32(exception);
            can_delete_channel = hasFlag(flags2, FLAG_0);
            antispam = hasFlag(flags2, FLAG_1);
            participants_hidden = hasFlag(flags2, FLAG_2);
            translations_disabled = hasFlag(flags2, FLAG_3);
            stories_pinned_available = hasFlag(flags2, FLAG_5);
            view_forum_as_messages = hasFlag(flags2, FLAG_6);
            id = stream.readInt64(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                online_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_23)) {
                exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                available_min_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                linked_chat_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                location = TLGen_ChannelLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                slowmode_seconds = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                slowmode_next_send_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                stats_dc = stream.readInt32(exception);
            }
            pts = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_21)) {
                call = TLGen_InputGroupCall.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_24)) {
                ttl_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_25)) {
                pending_suggestions = Vector.deserializeString(stream, exception);
            }
            if (hasFlag(flags, FLAG_26)) {
                groupcall_default_join_as = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_27)) {
                theme_emoticon = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_28)) {
                requests_pending = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_28)) {
                recent_requesters = Vector.deserializeLong(stream, exception);
            }
            if (hasFlag(flags, FLAG_29)) {
                default_send_as = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_30)) {
                available_reactions = TLGen_ChatReactions.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stories = TLGen_PeerStories.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_7)) {
                wallpaper = TLGen_WallPaper.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_8)) {
                boosts_applied = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_9)) {
                boosts_unrestrict = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_10)) {
                emojiset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            flags = setFlag(flags, FLAG_7, can_set_stickers);
            flags = setFlag(flags, FLAG_10, hidden_prehistory);
            flags = setFlag(flags, FLAG_16, can_set_location);
            flags = setFlag(flags, FLAG_19, has_scheduled);
            flags = setFlag(flags, FLAG_20, can_view_stats);
            flags = setFlag(flags, FLAG_22, blocked);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_0, can_delete_channel);
            flags2 = setFlag(flags2, FLAG_1, antispam);
            flags2 = setFlag(flags2, FLAG_2, participants_hidden);
            flags2 = setFlag(flags2, FLAG_3, translations_disabled);
            flags2 = setFlag(flags2, FLAG_5, stories_pinned_available);
            flags2 = setFlag(flags2, FLAG_6, view_forum_as_messages);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(online_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_23)) {
                exported_invite.serializeToStream(stream);
            }
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt64(migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(available_min_id);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt64(linked_chat_id);
            }
            if (hasFlag(flags, FLAG_15)) {
                location.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(slowmode_seconds);
            }
            if (hasFlag(flags, FLAG_18)) {
                stream.writeInt32(slowmode_next_send_date);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(stats_dc);
            }
            stream.writeInt32(pts);
            if (hasFlag(flags, FLAG_21)) {
                call.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_24)) {
                stream.writeInt32(ttl_period);
            }
            if (hasFlag(flags, FLAG_25)) {
                Vector.serializeString(stream, pending_suggestions);
            }
            if (hasFlag(flags, FLAG_26)) {
                groupcall_default_join_as.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_27)) {
                stream.writeString(theme_emoticon);
            }
            if (hasFlag(flags, FLAG_28)) {
                stream.writeInt32(requests_pending);
            }
            if (hasFlag(flags, FLAG_28)) {
                Vector.serializeLong(stream, recent_requesters);
            }
            if (hasFlag(flags, FLAG_29)) {
                default_send_as.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_30)) {
                available_reactions.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stories.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_7)) {
                wallpaper.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_8)) {
                stream.writeInt32(boosts_applied);
            }
            if (hasFlag(flags2, FLAG_9)) {
                stream.writeInt32(boosts_unrestrict);
            }
            if (hasFlag(flags2, FLAG_10)) {
                emojiset.serializeToStream(stream);
            }
        }
    }

    public static class TL_channelFull_layer144 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0xea68a619;

        private ArrayList<String> available_reactions_legacy = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            can_set_stickers = hasFlag(flags, FLAG_7);
            hidden_prehistory = hasFlag(flags, FLAG_10);
            can_set_location = hasFlag(flags, FLAG_16);
            has_scheduled = hasFlag(flags, FLAG_19);
            can_view_stats = hasFlag(flags, FLAG_20);
            blocked = hasFlag(flags, FLAG_22);
            flags2 = stream.readInt32(exception);
            can_delete_channel = hasFlag(flags2, FLAG_0);
            id = stream.readInt64(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                online_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_23)) {
                exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                available_min_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                linked_chat_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                location = TLGen_ChannelLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                slowmode_seconds = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                slowmode_next_send_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                stats_dc = stream.readInt32(exception);
            }
            pts = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_21)) {
                call = TLGen_InputGroupCall.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_24)) {
                ttl_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_25)) {
                pending_suggestions = Vector.deserializeString(stream, exception);
            }
            if (hasFlag(flags, FLAG_26)) {
                groupcall_default_join_as = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_27)) {
                theme_emoticon = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_28)) {
                requests_pending = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_28)) {
                recent_requesters = Vector.deserializeLong(stream, exception);
            }
            if (hasFlag(flags, FLAG_29)) {
                default_send_as = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_30)) {
                available_reactions_legacy = Vector.deserializeString(stream, exception);
                available_reactions = chatReactionsFromEmoji(available_reactions_legacy);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            flags = setFlag(flags, FLAG_7, can_set_stickers);
            flags = setFlag(flags, FLAG_10, hidden_prehistory);
            flags = setFlag(flags, FLAG_16, can_set_location);
            flags = setFlag(flags, FLAG_19, has_scheduled);
            flags = setFlag(flags, FLAG_20, can_view_stats);
            flags = setFlag(flags, FLAG_22, blocked);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_0, can_delete_channel);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(online_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_23)) {
                exported_invite.serializeToStream(stream);
            }
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt64(migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(available_min_id);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt64(linked_chat_id);
            }
            if (hasFlag(flags, FLAG_15)) {
                location.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(slowmode_seconds);
            }
            if (hasFlag(flags, FLAG_18)) {
                stream.writeInt32(slowmode_next_send_date);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(stats_dc);
            }
            stream.writeInt32(pts);
            if (hasFlag(flags, FLAG_21)) {
                call.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_24)) {
                stream.writeInt32(ttl_period);
            }
            if (hasFlag(flags, FLAG_25)) {
                Vector.serializeString(stream, pending_suggestions);
            }
            if (hasFlag(flags, FLAG_26)) {
                groupcall_default_join_as.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_27)) {
                stream.writeString(theme_emoticon);
            }
            if (hasFlag(flags, FLAG_28)) {
                stream.writeInt32(requests_pending);
            }
            if (hasFlag(flags, FLAG_28)) {
                Vector.serializeLong(stream, recent_requesters);
            }
            if (hasFlag(flags, FLAG_29)) {
                default_send_as.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_30)) {
                Vector.serializeString(stream, available_reactions_legacy);
            }
        }
    }

    public static class TL_channelFull_layer139 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0xe13c3d20;

        private ArrayList<String> available_reactions_legacy = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            can_set_stickers = hasFlag(flags, FLAG_7);
            hidden_prehistory = hasFlag(flags, FLAG_10);
            can_set_location = hasFlag(flags, FLAG_16);
            has_scheduled = hasFlag(flags, FLAG_19);
            can_view_stats = hasFlag(flags, FLAG_20);
            blocked = hasFlag(flags, FLAG_22);
            id = stream.readInt64(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                online_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_23)) {
                exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                available_min_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                linked_chat_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                location = TLGen_ChannelLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                slowmode_seconds = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                slowmode_next_send_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                stats_dc = stream.readInt32(exception);
            }
            pts = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_21)) {
                call = TLGen_InputGroupCall.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_24)) {
                ttl_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_25)) {
                pending_suggestions = Vector.deserializeString(stream, exception);
            }
            if (hasFlag(flags, FLAG_26)) {
                groupcall_default_join_as = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_27)) {
                theme_emoticon = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_28)) {
                requests_pending = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_28)) {
                recent_requesters = Vector.deserializeLong(stream, exception);
            }
            if (hasFlag(flags, FLAG_29)) {
                default_send_as = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_30)) {
                available_reactions_legacy = Vector.deserializeString(stream, exception);
                available_reactions = chatReactionsFromEmoji(available_reactions_legacy);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            flags = setFlag(flags, FLAG_7, can_set_stickers);
            flags = setFlag(flags, FLAG_10, hidden_prehistory);
            flags = setFlag(flags, FLAG_16, can_set_location);
            flags = setFlag(flags, FLAG_19, has_scheduled);
            flags = setFlag(flags, FLAG_20, can_view_stats);
            flags = setFlag(flags, FLAG_22, blocked);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(online_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_23)) {
                exported_invite.serializeToStream(stream);
            }
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt64(migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(available_min_id);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt64(linked_chat_id);
            }
            if (hasFlag(flags, FLAG_15)) {
                location.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(slowmode_seconds);
            }
            if (hasFlag(flags, FLAG_18)) {
                stream.writeInt32(slowmode_next_send_date);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(stats_dc);
            }
            stream.writeInt32(pts);
            if (hasFlag(flags, FLAG_21)) {
                call.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_24)) {
                stream.writeInt32(ttl_period);
            }
            if (hasFlag(flags, FLAG_25)) {
                Vector.serializeString(stream, pending_suggestions);
            }
            if (hasFlag(flags, FLAG_26)) {
                groupcall_default_join_as.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_27)) {
                stream.writeString(theme_emoticon);
            }
            if (hasFlag(flags, FLAG_28)) {
                stream.writeInt32(requests_pending);
            }
            if (hasFlag(flags, FLAG_28)) {
                Vector.serializeLong(stream, recent_requesters);
            }
            if (hasFlag(flags, FLAG_29)) {
                default_send_as.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_30)) {
                Vector.serializeString(stream, available_reactions_legacy);
            }
        }
    }

    public static class TL_channelFull_layer103 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0x10916653;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            can_set_stickers = hasFlag(flags, FLAG_7);
            hidden_prehistory = hasFlag(flags, FLAG_10);
            can_view_stats = hasFlag(flags, FLAG_12);
            can_set_location = hasFlag(flags, FLAG_16);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                online_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                available_min_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                linked_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                location = TLGen_ChannelLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            pts = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            flags = setFlag(flags, FLAG_7, can_set_stickers);
            flags = setFlag(flags, FLAG_10, hidden_prehistory);
            flags = setFlag(flags, FLAG_12, can_view_stats);
            flags = setFlag(flags, FLAG_16, can_set_location);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(online_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(available_min_id);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32((int) linked_chat_id);
            }
            if (hasFlag(flags, FLAG_15)) {
                location.serializeToStream(stream);
            }
            stream.writeInt32(pts);
        }
    }

    public static class TL_channelFull_layer101 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0x9882e516;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            can_set_stickers = hasFlag(flags, FLAG_7);
            hidden_prehistory = hasFlag(flags, FLAG_10);
            can_view_stats = hasFlag(flags, FLAG_12);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                online_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                available_min_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                linked_chat_id = stream.readInt32(exception);
            }
            pts = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            flags = setFlag(flags, FLAG_7, can_set_stickers);
            flags = setFlag(flags, FLAG_10, hidden_prehistory);
            flags = setFlag(flags, FLAG_12, can_view_stats);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(online_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(available_min_id);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32((int) linked_chat_id);
            }
            stream.writeInt32(pts);
        }
    }

    public static class TL_channelFull_layer99 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0x3648977;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            can_set_stickers = hasFlag(flags, FLAG_7);
            hidden_prehistory = hasFlag(flags, FLAG_10);
            can_view_stats = hasFlag(flags, FLAG_12);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                online_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                available_min_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
            pts = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            flags = setFlag(flags, FLAG_7, can_set_stickers);
            flags = setFlag(flags, FLAG_10, hidden_prehistory);
            flags = setFlag(flags, FLAG_12, can_view_stats);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(online_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(available_min_id);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
            stream.writeInt32(pts);
        }
    }

    public static class TL_channelFull_layer98 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0x1c87a71a;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            can_set_stickers = hasFlag(flags, FLAG_7);
            hidden_prehistory = hasFlag(flags, FLAG_10);
            can_view_stats = hasFlag(flags, FLAG_12);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                online_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                available_min_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            flags = setFlag(flags, FLAG_7, can_set_stickers);
            flags = setFlag(flags, FLAG_10, hidden_prehistory);
            flags = setFlag(flags, FLAG_12, can_view_stats);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(online_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(available_min_id);
            }
        }
    }

    public static class TL_chatFull_layer87 extends TLGen_ChatFull_chatFull {
        public static final int constructor = 0x2e02a614;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            participants = TLGen_ChatParticipants.TLdeserialize(stream, stream.readInt32(exception), exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            participants.serializeToStream(stream);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
        }
    }

    public static class TL_channelFull_layer89 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0xcbb62890;

        private int call_msg_id;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            can_set_stickers = hasFlag(flags, FLAG_7);
            hidden_prehistory = hasFlag(flags, FLAG_10);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                available_min_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                call_msg_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            flags = setFlag(flags, FLAG_7, can_set_stickers);
            flags = setFlag(flags, FLAG_10, hidden_prehistory);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(available_min_id);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(call_msg_id);
            }
        }
    }

    public static class TL_channelFull_layer72 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0x76af5481;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            can_set_stickers = hasFlag(flags, FLAG_7);
            hidden_prehistory = hasFlag(flags, FLAG_10);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                available_min_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            flags = setFlag(flags, FLAG_7, can_set_stickers);
            flags = setFlag(flags, FLAG_10, hidden_prehistory);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(available_min_id);
            }
        }
    }

    public static class TL_channelFull_layer71 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0x17f45fcf;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            can_set_stickers = hasFlag(flags, FLAG_7);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            flags = setFlag(flags, FLAG_7, can_set_stickers);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stickerset.serializeToStream(stream);
            }
        }
    }

    public static class TL_chatFull_layer92 extends TLGen_ChatFull_chatFull {
        public static final int constructor = 0xedd2a791;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt32(exception);
            participants = TLGen_ChatParticipants.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                pinned_msg_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            participants.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                chat_photo.serializeToStream(stream);
            }
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                Vector.serialize(stream, bot_info);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(pinned_msg_id);
            }
        }
    }

    public static class TL_channelFull_layer70 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0x95cb5f57;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                banned_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(banned_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
        }
    }

    public static class TL_channelFull_layer52 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0x97bee562;

        private int unread_important_count;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            unread_important_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(unread_count);
            stream.writeInt32(unread_important_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
        }
    }

    public static class TL_channelFull_layer67 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0xc3d5512f;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            can_set_username = hasFlag(flags, FLAG_6);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                pinned_msg_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            flags = setFlag(flags, FLAG_6, can_set_username);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(pinned_msg_id);
            }
        }
    }

    public static class TL_channelFull_layer48 extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0x9e341ddf;

        private int unread_important_count;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            unread_important_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
            bot_info = Vector.deserialize(stream, TLGen_BotInfo::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_chat_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                migrated_from_max_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(unread_count);
            stream.writeInt32(unread_important_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
            Vector.serialize(stream, bot_info);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32((int) migrated_from_chat_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(migrated_from_max_id);
            }
        }
    }

    public static class TL_channelFull_old extends TLGen_ChatFull_channelFull {
        public static final int constructor = 0xfab31aa3;

        private int unread_important_count;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_view_participants = hasFlag(flags, FLAG_3);
            id = stream.readInt32(exception);
            about = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                admins_count = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                kicked_count = stream.readInt32(exception);
            }
            read_inbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            unread_important_count = stream.readInt32(exception);
            chat_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            exported_invite = TLGen_ExportedChatInvite.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, can_view_participants);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(about);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(admins_count);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(kicked_count);
            }
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(unread_count);
            stream.writeInt32(unread_important_count);
            chat_photo.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            exported_invite.serializeToStream(stream);
        }
    }


    public static class TL_videoSizeEmojiMarkup extends VideoSize {
        public static final int constructor = 0xf85c413c;

        public long emoji_id;

        public void readParams(InputSerializedData stream, boolean exception) {
            emoji_id = stream.readInt64(exception);
            background_colors = Vector.deserializeInt(stream, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(emoji_id);
            Vector.serializeInt(stream, background_colors);
        }
    }

    public static class TL_videoSizeStickerMarkup extends VideoSize {
        public static final int constructor = 0xda082fe;

        public TLGen_InputStickerSet stickerset;
        public long sticker_id;

        public void readParams(InputSerializedData stream, boolean exception) {
            stickerset = TLGen_InputStickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            sticker_id = stream.readInt64(exception);
            background_colors = Vector.deserializeInt(stream, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stickerset.serializeToStream(stream);
            stream.writeInt64(sticker_id);
            Vector.serializeInt(stream, background_colors);
        }
    }

    public static abstract class VideoSize extends TLObject {

        public int flags;
        public String type;
        public FileLocation location;
        public int w;
        public int h;
        public int size;
        public double video_start_ts;
        public ArrayList<Integer> background_colors = new ArrayList<>();

        public static VideoSize TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(0, 0, stream, constructor, exception);
        }

        public static VideoSize TLdeserialize(long photo_id, long document_id, InputSerializedData stream, int constructor, boolean exception) {
            VideoSize result = null;
            switch (constructor) {
                case 0x435bb987:
                    result = new TL_videoSize_layer115();
                    break;
                case 0xe831c556:
                    result = new TL_videoSize_layer127();
                    break;
                case 0xde33b094:
                    result = new TL_videoSize();
                    break;
                case 0xda082fe:
                    result = new TL_videoSizeStickerMarkup();
                    break;
                case 0xf85c413c:
                    result = new TL_videoSizeEmojiMarkup();
                    break;
            }
            result = TLdeserialize(VideoSize.class, result, stream, constructor, exception);
            if (result != null && result.location == null) {
                if (!TextUtils.isEmpty(result.type) && (photo_id != 0 || document_id != 0)) {
                    result.location = new TL_fileLocationToBeDeprecated();
                    if (photo_id != 0) {
                        result.location.volume_id = -photo_id;
                        result.location.local_id = result.type.charAt(0);
                    } else {
                        result.location.volume_id = -document_id;
                        result.location.local_id = 1000 + result.type.charAt(0);
                    }
                } else {
                    result.location = new TL_fileLocationUnavailable();
                }
            }
            return result;
        }
    }

    public static class TL_videoSize_layer115 extends TL_videoSize {
        public static final int constructor = 0x435bb987;

        public void readParams(InputSerializedData stream, boolean exception) {
            type = stream.readString(exception);
            location = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            size = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(type);
            location.serializeToStream(stream);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeInt32(size);
        }
    }

    public static class TL_videoSize_layer127 extends TL_videoSize {
        public static final int constructor = 0xe831c556;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            type = stream.readString(exception);
            location = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            size = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                video_start_ts = stream.readDouble(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeString(type);
            location.serializeToStream(stream);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeInt32(size);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeDouble(video_start_ts);
            }
        }
    }

    public static class TL_videoSize extends VideoSize {
        public static final int constructor = 0xde33b094;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            type = stream.readString(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            size = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                video_start_ts = stream.readDouble(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeString(type);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeInt32(size);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeDouble(video_start_ts);
            }
        }
    }

    public static class TL_botInlineMessageMediaVenue_layer77 extends TLGen_BotInlineMessage_botInlineMessageMediaVenue {
        public static final int constructor = 0x4366232e;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            geo = TLGen_GeoPoint.TLdeserialize(stream, stream.readInt32(exception), exception);
            title = stream.readString(exception);
            address = stream.readString(exception);
            provider = stream.readString(exception);
            venue_id = stream.readString(exception);
            if (hasFlag(flags, FLAG_2)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            geo.serializeToStream(stream);
            stream.writeString(title);
            stream.writeString(address);
            stream.writeString(provider);
            stream.writeString(venue_id);
            if (hasFlag(flags, FLAG_2)) {
                reply_markup.serializeToStream(stream);
            }
        }
    }

    public static class TL_botInlineMessageMediaAuto_layer74 extends TLGen_BotInlineMessage_botInlineMessageMediaAuto {
        public static final int constructor = 0xa74b15b;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_2)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_2)) {
                reply_markup.serializeToStream(stream);
            }
        }
    }

    public static class TL_botInlineMessageMediaContact_layer81 extends TLGen_BotInlineMessage_botInlineMessageMediaContact {
        public static final int constructor = 0x35edb4d4;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            phone_number = stream.readString(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            if (hasFlag(flags, FLAG_2)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeString(phone_number);
            stream.writeString(first_name);
            stream.writeString(last_name);
            if (hasFlag(flags, FLAG_2)) {
                reply_markup.serializeToStream(stream);
            }
        }
    }

    public static class TL_webPage_layer107 extends TLGen_WebPage_webPage {
        public static final int constructor = 0xfa64e172;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt64(exception);
            url = stream.readString(exception);
            display_url = stream.readString(exception);
            hash = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                type = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                site_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                embed_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                embed_type = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                embed_width = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                embed_height = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                duration = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                author = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                final ArrayList<Document> documents = Vector.deserialize(stream, Document::TLdeserialize, exception);
                TL_webPageAttributeTheme attribute = new TL_webPageAttributeTheme();
                attribute.documents.addAll(documents);
                attributes.add(attribute);
            }
            if (hasFlag(flags, FLAG_10)) {
                cached_page = TLGen_Page.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeString(url);
            stream.writeString(display_url);
            stream.writeInt32(hash);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(type);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(site_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, FLAG_4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(embed_url);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(embed_type);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(embed_width);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(embed_height);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeInt32(duration);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeString(author);
            }
            if (hasFlag(flags, FLAG_9)) {
                document.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                Vector.serialize(stream, new ArrayList<>());
            }
            if (hasFlag(flags, FLAG_10)) {
                cached_page.serializeToStream(stream);
            }
        }
    }

    public static class TL_webPage_old extends TLGen_WebPage_webPage {
        public static final int constructor = 0xa31ea0b5;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt64(exception);
            url = stream.readString(exception);
            display_url = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                type = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                site_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                embed_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                embed_type = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                embed_width = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                embed_height = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                duration = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                author = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeString(url);
            stream.writeString(display_url);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(type);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(site_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, FLAG_4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(embed_url);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(embed_type);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(embed_width);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(embed_height);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeInt32(duration);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeString(author);
            }
        }
    }

    public static class TL_webPageUrlPending extends TLGen_WebPage {
        public static final int constructor = 0xd41a5167;

        public void readParams(InputSerializedData stream, boolean exception) {
            url = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(url);
        }
    }

    public static class TL_webPage_layer58 extends TLGen_WebPage_webPage {
        public static final int constructor = 0xca820ed7;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt64(exception);
            url = stream.readString(exception);
            display_url = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                type = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                site_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                embed_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                embed_type = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                embed_width = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                embed_height = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                duration = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                author = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeString(url);
            stream.writeString(display_url);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(type);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(site_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, FLAG_4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(embed_url);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(embed_type);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(embed_width);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(embed_height);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeInt32(duration);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeString(author);
            }
            if (hasFlag(flags, FLAG_9)) {
                document.serializeToStream(stream);
            }
        }
    }

    public static class TL_dialogFilterChatlist_layer195 extends TLGen_DialogFilter_dialogFilterChatlist {
        public static final int constructor = 0x9fe28ea4;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            has_my_invites = hasFlag(flags, FLAG_26);
            id = stream.readInt32(exception);
            title = new TL_textWithEntities();
            title.text = stream.readString(exception);
            if (hasFlag(flags, FLAG_25)) {
                emoticon = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_27)) {
                color = stream.readInt32(exception);
            }
            pinned_peers = Vector.deserialize(stream, TLGen_InputPeer::TLdeserialize, exception);
            include_peers = Vector.deserialize(stream, TLGen_InputPeer::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_26, has_my_invites);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeString(title == null ? "" : title.text);
            if (hasFlag(flags, FLAG_25)) {
                stream.writeString(emoticon);
            }
            if (hasFlag(flags, FLAG_27)) {
                stream.writeInt32(color);
            }
            Vector.serialize(stream, pinned_peers);
            Vector.serialize(stream, include_peers);
        }
    }

    public static class TL_dialogFilterChatlist_layer175 extends TLGen_DialogFilter_dialogFilterChatlist {
        public static final int constructor = 0xd64a04a8;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            has_my_invites = hasFlag(flags, FLAG_26);
            id = stream.readInt32(exception);
            title = new TL_textWithEntities();
            title.text = stream.readString(exception);
            if (hasFlag(flags, FLAG_25)) {
                emoticon = stream.readString(exception);
            }
            pinned_peers = Vector.deserialize(stream, TLGen_InputPeer::TLdeserialize, exception);
            include_peers = Vector.deserialize(stream, TLGen_InputPeer::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_26, has_my_invites);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeString(title == null ? "" : title.text);
            if (hasFlag(flags, FLAG_25)) {
                stream.writeString(emoticon);
            }
            Vector.serialize(stream, pinned_peers);
            Vector.serialize(stream, include_peers);
        }
    }

    public static class TL_dialogFilter_layer195 extends TLGen_DialogFilter_dialogFilter {
        public static final int constructor = 0x5fb5523b;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            contacts = hasFlag(flags, FLAG_0);
            non_contacts = hasFlag(flags, FLAG_1);
            groups = hasFlag(flags, FLAG_2);
            broadcasts = hasFlag(flags, FLAG_3);
            bots = hasFlag(flags, FLAG_4);
            exclude_muted = hasFlag(flags, FLAG_11);
            exclude_read = hasFlag(flags, FLAG_12);
            exclude_archived = hasFlag(flags, FLAG_13);
            id = stream.readInt32(exception);
            title = new TL_textWithEntities();
            title.text = stream.readString(exception);
            if (hasFlag(flags, FLAG_25)) {
                emoticon = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_27)) {
                color = stream.readInt32(exception);
            }
            pinned_peers = Vector.deserialize(stream, TLGen_InputPeer::TLdeserialize, exception);
            include_peers = Vector.deserialize(stream, TLGen_InputPeer::TLdeserialize, exception);
            exclude_peers = Vector.deserialize(stream, TLGen_InputPeer::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, contacts);
            flags = setFlag(flags, FLAG_1, non_contacts);
            flags = setFlag(flags, FLAG_2, groups);
            flags = setFlag(flags, FLAG_3, broadcasts);
            flags = setFlag(flags, FLAG_4, bots);
            flags = setFlag(flags, FLAG_11, exclude_muted);
            flags = setFlag(flags, FLAG_12, exclude_read);
            flags = setFlag(flags, FLAG_13, exclude_archived);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeString(title == null ? "" : title.text);
            if (hasFlag(flags, FLAG_25)) {
                stream.writeString(emoticon);
            }
            if (hasFlag(flags, FLAG_27)) {
                stream.writeInt32(color);
            }
            Vector.serialize(stream, pinned_peers);
            Vector.serialize(stream, include_peers);
            Vector.serialize(stream, exclude_peers);
        }
    }

    public static class TL_dialogFilter_layer175 extends TLGen_DialogFilter_dialogFilter {
        public static final int constructor = 0x7438f7e8;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            contacts = hasFlag(flags, FLAG_0);
            non_contacts = hasFlag(flags, FLAG_1);
            groups = hasFlag(flags, FLAG_2);
            broadcasts = hasFlag(flags, FLAG_3);
            bots = hasFlag(flags, FLAG_4);
            exclude_muted = hasFlag(flags, FLAG_11);
            exclude_read = hasFlag(flags, FLAG_12);
            exclude_archived = hasFlag(flags, FLAG_13);
            id = stream.readInt32(exception);
            title = new TL_textWithEntities();
            title.text = stream.readString(exception);
            if (hasFlag(flags, FLAG_25)) {
                emoticon = stream.readString(exception);
            }
            pinned_peers = Vector.deserialize(stream, TLGen_InputPeer::TLdeserialize, exception);
            include_peers = Vector.deserialize(stream, TLGen_InputPeer::TLdeserialize, exception);
            exclude_peers = Vector.deserialize(stream, TLGen_InputPeer::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, contacts);
            flags = setFlag(flags, FLAG_1, non_contacts);
            flags = setFlag(flags, FLAG_2, groups);
            flags = setFlag(flags, FLAG_3, broadcasts);
            flags = setFlag(flags, FLAG_4, bots);
            flags = setFlag(flags, FLAG_11, exclude_muted);
            flags = setFlag(flags, FLAG_12, exclude_read);
            flags = setFlag(flags, FLAG_13, exclude_archived);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeString(title == null ? "" : title.text);
            if (hasFlag(flags, FLAG_25)) {
                stream.writeString(emoticon);
            }
            Vector.serialize(stream, pinned_peers);
            Vector.serialize(stream, include_peers);
            Vector.serialize(stream, exclude_peers);
        }
    }

    public static class TL_userContact_old2 extends TLGen_User {
        public static final int constructor = 0xcab35e18;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            username = stream.readString(exception);
            access_hash = stream.readInt64(exception);
            phone = stream.readString(exception);
            photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeString(username);
            stream.writeInt64(access_hash);
            stream.writeString(phone);
            photo.serializeToStream(stream);
            status.serializeToStream(stream);
        }
    }

    public static class TL_userContact_old extends TL_userContact_old2 {
        public static final int constructor = 0xf2fb8319;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            access_hash = stream.readInt64(exception);
            phone = stream.readString(exception);
            photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeInt64(access_hash);
            stream.writeString(phone);
            photo.serializeToStream(stream);
            status.serializeToStream(stream);
        }
    }

    public static class TL_user_layer216 extends TLGen_User_user {
        public static final int constructor = 0x20b1422;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            self = hasFlag(flags, FLAG_10);
            contact = hasFlag(flags, FLAG_11);
            mutual_contact = hasFlag(flags, FLAG_12);
            deleted = hasFlag(flags, FLAG_13);
            bot = hasFlag(flags, FLAG_14);
            bot_chat_history = hasFlag(flags, FLAG_15);
            bot_nochats = hasFlag(flags, FLAG_16);
            verified = hasFlag(flags, FLAG_17);
            restricted = hasFlag(flags, FLAG_18);
            min = hasFlag(flags, FLAG_20);
            bot_inline_geo = hasFlag(flags, FLAG_21);
            support = hasFlag(flags, FLAG_23);
            scam = hasFlag(flags, FLAG_24);
            apply_min_photo = hasFlag(flags, FLAG_25);
            fake = hasFlag(flags, FLAG_26);
            bot_attach_menu = hasFlag(flags, FLAG_27);
            premium = hasFlag(flags, FLAG_28);
            attach_menu_enabled = hasFlag(flags, FLAG_29);
            flags2 = stream.readInt32(exception);
            bot_can_edit = hasFlag(flags2, FLAG_1);
            close_friend = hasFlag(flags2, FLAG_2);
            stories_hidden = hasFlag(flags2, FLAG_3);
            stories_unavailable = hasFlag(flags2, FLAG_4);
            contact_require_premium = hasFlag(flags2, FLAG_10);
            bot_business = hasFlag(flags2, FLAG_11);
            bot_has_main_app = hasFlag(flags2, FLAG_13);
            bot_forum_view = hasFlag(flags2, FLAG_16);

            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                access_hash = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                first_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                last_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                username = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                phone = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                bot_info_version = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                bot_inline_placeholder = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                lang_code = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            try {
                if (hasFlag(flags2, FLAG_5)) {
                    stories_max_id = new TLGen_RecentStory();
                    stories_max_id.flags |= FLAG_1;
                    stories_max_id.max_id = stream.readInt32(exception);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (hasFlag(flags2, FLAG_8)) {
                color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_9)) {
                profile_color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_12)) {
                bot_active_users = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_14)) {
                bot_verification_icon = stream.readInt64(exception);
            }
            if (hasFlag(flags2, FLAG_15)) {
                send_paid_messages_stars = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (username == null) {
                flags = flags & ~8;
            }
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_10, self);
            flags = setFlag(flags, FLAG_11, contact);
            flags = setFlag(flags, FLAG_12, mutual_contact);
            flags = setFlag(flags, FLAG_13, deleted);
            flags = setFlag(flags, FLAG_14, bot);
            flags = setFlag(flags, FLAG_15, bot_chat_history);
            flags = setFlag(flags, FLAG_16, bot_nochats);
            flags = setFlag(flags, FLAG_17, verified);
            flags = setFlag(flags, FLAG_18, restricted);
            flags = setFlag(flags, FLAG_20, min);
            flags = setFlag(flags, FLAG_21, bot_inline_geo);
            flags = setFlag(flags, FLAG_23, support);
            flags = setFlag(flags, FLAG_24, scam);
            flags = setFlag(flags, FLAG_25, apply_min_photo);
            flags = setFlag(flags, FLAG_26, fake);
            flags = setFlag(flags, FLAG_27, bot_attach_menu);
            flags = setFlag(flags, FLAG_28, premium);
            flags = setFlag(flags, FLAG_29, attach_menu_enabled);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, bot_can_edit);
            flags2 = setFlag(flags2, FLAG_2, close_friend);
            flags2 = setFlag(flags2, FLAG_3, stories_hidden);
            flags2 = setFlag(flags2, FLAG_4, stories_unavailable);
            flags2 = setFlag(flags2, FLAG_10, contact_require_premium);
            flags2 = setFlag(flags2, FLAG_11, bot_business);
            flags2 = setFlag(flags2, FLAG_13, bot_has_main_app);
            flags2 = setFlag(flags2, FLAG_16, bot_forum_view);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(access_hash);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(first_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(last_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(username);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(phone);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                status.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(bot_info_version);
            }
            if (hasFlag(flags, FLAG_18)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeString(bot_inline_placeholder);
            }
            if (hasFlag(flags, FLAG_22)) {
                stream.writeString(lang_code);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_5)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_8)) {
                if (color == null) {
                    color = new PeerColor();
                }
                color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_9)) {
                if (profile_color == null) {
                    profile_color = new PeerColor();
                }
                profile_color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_12)) {
                stream.writeInt32(bot_active_users);
            }
            if (hasFlag(flags2, FLAG_14)) {
                stream.writeInt64(bot_verification_icon);
            }
            if (hasFlag(flags2, FLAG_15)) {
                stream.writeInt64(send_paid_messages_stars);
            }
        }
    }

    public static class TL_user_layer199 extends TLGen_User_user {
        public static final int constructor = 0x4b46c37e;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            self = hasFlag(flags, FLAG_10);
            contact = hasFlag(flags, FLAG_11);
            mutual_contact = hasFlag(flags, FLAG_12);
            deleted = hasFlag(flags, FLAG_13);
            bot = hasFlag(flags, FLAG_14);
            bot_chat_history = hasFlag(flags, FLAG_15);
            bot_nochats = hasFlag(flags, FLAG_16);
            verified = hasFlag(flags, FLAG_17);
            restricted = hasFlag(flags, FLAG_18);
            min = hasFlag(flags, FLAG_20);
            bot_inline_geo = hasFlag(flags, FLAG_21);
            support = hasFlag(flags, FLAG_23);
            scam = hasFlag(flags, FLAG_24);
            apply_min_photo = hasFlag(flags, FLAG_25);
            fake = hasFlag(flags, FLAG_26);
            bot_attach_menu = hasFlag(flags, FLAG_27);
            premium = hasFlag(flags, FLAG_28);
            attach_menu_enabled = hasFlag(flags, FLAG_29);
            flags2 = stream.readInt32(exception);
            bot_can_edit = hasFlag(flags2, FLAG_1);
            close_friend = hasFlag(flags2, FLAG_2);
            stories_hidden = hasFlag(flags2, FLAG_3);
            stories_unavailable = hasFlag(flags2, FLAG_4);
            contact_require_premium = hasFlag(flags2, FLAG_10);
            bot_business = hasFlag(flags2, FLAG_11);
            bot_has_main_app = hasFlag(flags2, FLAG_13);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                access_hash = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                first_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                last_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                username = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                phone = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                bot_info_version = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                bot_inline_placeholder = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                lang_code = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            try {
                if (hasFlag(flags2, FLAG_5)) {
                    stories_max_id = new TLGen_RecentStory();
                    stories_max_id.flags |= FLAG_1;
                    stories_max_id.max_id = stream.readInt32(exception);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (hasFlag(flags2, FLAG_8)) {
                color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_9)) {
                profile_color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_12)) {
                bot_active_users = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_14)) {
                bot_verification_icon = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (username == null) {
                flags = flags & ~8;
            }
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_10, self);
            flags = setFlag(flags, FLAG_11, contact);
            flags = setFlag(flags, FLAG_12, mutual_contact);
            flags = setFlag(flags, FLAG_13, deleted);
            flags = setFlag(flags, FLAG_14, bot);
            flags = setFlag(flags, FLAG_15, bot_chat_history);
            flags = setFlag(flags, FLAG_16, bot_nochats);
            flags = setFlag(flags, FLAG_17, verified);
            flags = setFlag(flags, FLAG_18, restricted);
            flags = setFlag(flags, FLAG_20, min);
            flags = setFlag(flags, FLAG_21, bot_inline_geo);
            flags = setFlag(flags, FLAG_23, support);
            flags = setFlag(flags, FLAG_24, scam);
            flags = setFlag(flags, FLAG_25, apply_min_photo);
            flags = setFlag(flags, FLAG_26, fake);
            flags = setFlag(flags, FLAG_27, bot_attach_menu);
            flags = setFlag(flags, FLAG_28, premium);
            flags = setFlag(flags, FLAG_29, attach_menu_enabled);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, bot_can_edit);
            flags2 = setFlag(flags2, FLAG_2, close_friend);
            flags2 = setFlag(flags2, FLAG_3, stories_hidden);
            flags2 = setFlag(flags2, FLAG_4, stories_unavailable);
            flags2 = setFlag(flags2, FLAG_10, contact_require_premium);
            flags2 = setFlag(flags2, FLAG_11, bot_business);
            flags2 = setFlag(flags2, FLAG_13, bot_has_main_app);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(access_hash);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(first_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(last_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(username);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(phone);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                status.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(bot_info_version);
            }
            if (hasFlag(flags, FLAG_18)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeString(bot_inline_placeholder);
            }
            if (hasFlag(flags, FLAG_22)) {
                stream.writeString(lang_code);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_5)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_8)) {
                if (color == null) {
                    color = new PeerColor();
                }
                color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_9)) {
                if (profile_color == null) {
                    profile_color = new PeerColor();
                }
                profile_color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_12)) {
                stream.writeInt32(bot_active_users);
            }
            if (hasFlag(flags2, FLAG_14)) {
                stream.writeInt64(bot_verification_icon);
            }
        }
    }

    public static class TL_user_layer195 extends TLGen_User_user {
        public static final int constructor = 0x83314fca;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            self = hasFlag(flags, FLAG_10);
            contact = hasFlag(flags, FLAG_11);
            mutual_contact = hasFlag(flags, FLAG_12);
            deleted = hasFlag(flags, FLAG_13);
            bot = hasFlag(flags, FLAG_14);
            bot_chat_history = hasFlag(flags, FLAG_15);
            bot_nochats = hasFlag(flags, FLAG_16);
            verified = hasFlag(flags, FLAG_17);
            restricted = hasFlag(flags, FLAG_18);
            min = hasFlag(flags, FLAG_20);
            bot_inline_geo = hasFlag(flags, FLAG_21);
            support = hasFlag(flags, FLAG_23);
            scam = hasFlag(flags, FLAG_24);
            apply_min_photo = hasFlag(flags, FLAG_25);
            fake = hasFlag(flags, FLAG_26);
            bot_attach_menu = hasFlag(flags, FLAG_27);
            premium = hasFlag(flags, FLAG_28);
            attach_menu_enabled = hasFlag(flags, FLAG_29);
            flags2 = stream.readInt32(exception);
            bot_can_edit = hasFlag(flags2, FLAG_1);
            close_friend = hasFlag(flags2, FLAG_2);
            stories_hidden = hasFlag(flags2, FLAG_3);
            stories_unavailable = hasFlag(flags2, FLAG_4);
            contact_require_premium = hasFlag(flags2, FLAG_10);
            bot_business = hasFlag(flags2, FLAG_11);
            bot_has_main_app = hasFlag(flags2, FLAG_13);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                access_hash = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                first_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                last_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                username = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                phone = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                bot_info_version = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                bot_inline_placeholder = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                lang_code = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            try {
                if (hasFlag(flags2, FLAG_5)) {
                    stories_max_id = new TLGen_RecentStory();
                    stories_max_id.flags |= FLAG_1;
                    stories_max_id.max_id = stream.readInt32(exception);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (hasFlag(flags2, FLAG_8)) {
                color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_9)) {
                profile_color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_12)) {
                bot_active_users = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (username == null) {
                flags = flags & ~8;
            }
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_10, self);
            flags = setFlag(flags, FLAG_11, contact);
            flags = setFlag(flags, FLAG_12, mutual_contact);
            flags = setFlag(flags, FLAG_13, deleted);
            flags = setFlag(flags, FLAG_14, bot);
            flags = setFlag(flags, FLAG_15, bot_chat_history);
            flags = setFlag(flags, FLAG_16, bot_nochats);
            flags = setFlag(flags, FLAG_17, verified);
            flags = setFlag(flags, FLAG_18, restricted);
            flags = setFlag(flags, FLAG_20, min);
            flags = setFlag(flags, FLAG_21, bot_inline_geo);
            flags = setFlag(flags, FLAG_23, support);
            flags = setFlag(flags, FLAG_24, scam);
            flags = setFlag(flags, FLAG_25, apply_min_photo);
            flags = setFlag(flags, FLAG_26, fake);
            flags = setFlag(flags, FLAG_27, bot_attach_menu);
            flags = setFlag(flags, FLAG_28, premium);
            flags = setFlag(flags, FLAG_29, attach_menu_enabled);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, bot_can_edit);
            flags2 = setFlag(flags2, FLAG_2, close_friend);
            flags2 = setFlag(flags2, FLAG_3, stories_hidden);
            flags2 = setFlag(flags2, FLAG_4, stories_unavailable);
            flags2 = setFlag(flags2, FLAG_10, contact_require_premium);
            flags2 = setFlag(flags2, FLAG_11, bot_business);
            flags2 = setFlag(flags2, FLAG_13, bot_has_main_app);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(access_hash);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(first_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(last_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(username);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(phone);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                status.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(bot_info_version);
            }
            if (hasFlag(flags, FLAG_18)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeString(bot_inline_placeholder);
            }
            if (hasFlag(flags, FLAG_22)) {
                stream.writeString(lang_code);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_5)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_8)) {
                if (color == null) {
                    color = new PeerColor();
                }
                color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_9)) {
                if (profile_color == null) {
                    profile_color = new PeerColor();
                }
                profile_color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_12)) {
                stream.writeInt32(bot_active_users);
            }
        }
    }

    public static class TL_user_layer185 extends TLGen_User_user {
        public static final int constructor = 0x4fe9cce0;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            self = hasFlag(flags, FLAG_10);
            contact = hasFlag(flags, FLAG_11);
            mutual_contact = hasFlag(flags, FLAG_12);
            deleted = hasFlag(flags, FLAG_13);
            bot = hasFlag(flags, FLAG_14);
            bot_chat_history = hasFlag(flags, FLAG_15);
            bot_nochats = hasFlag(flags, FLAG_16);
            verified = hasFlag(flags, FLAG_17);
            restricted = hasFlag(flags, FLAG_18);
            min = hasFlag(flags, FLAG_20);
            bot_inline_geo = hasFlag(flags, FLAG_21);
            support = hasFlag(flags, FLAG_23);
            scam = hasFlag(flags, FLAG_24);
            apply_min_photo = hasFlag(flags, FLAG_25);
            fake = hasFlag(flags, FLAG_26);
            bot_attach_menu = hasFlag(flags, FLAG_27);
            premium = hasFlag(flags, FLAG_28);
            attach_menu_enabled = hasFlag(flags, FLAG_29);
            flags2 = stream.readInt32(exception);
            bot_can_edit = hasFlag(flags2, FLAG_1);
            close_friend = hasFlag(flags2, FLAG_2);
            stories_hidden = hasFlag(flags2, FLAG_3);
            stories_unavailable = hasFlag(flags2, FLAG_4);
            contact_require_premium = hasFlag(flags2, FLAG_10);
            bot_business = hasFlag(flags2, FLAG_11);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                access_hash = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                first_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                last_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                username = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                phone = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                bot_info_version = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                bot_inline_placeholder = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                lang_code = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            try {
                if (hasFlag(flags2, FLAG_5)) {
                    stories_max_id = new TLGen_RecentStory();
                    stories_max_id.flags |= FLAG_1;
                    stories_max_id.max_id = stream.readInt32(exception);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (hasFlag(flags2, FLAG_8)) {
                color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_9)) {
                profile_color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_12)) {
                bot_active_users = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (username == null) {
                flags = flags & ~8;
            }
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_10, self);
            flags = setFlag(flags, FLAG_11, contact);
            flags = setFlag(flags, FLAG_12, mutual_contact);
            flags = setFlag(flags, FLAG_13, deleted);
            flags = setFlag(flags, FLAG_14, bot);
            flags = setFlag(flags, FLAG_15, bot_chat_history);
            flags = setFlag(flags, FLAG_16, bot_nochats);
            flags = setFlag(flags, FLAG_17, verified);
            flags = setFlag(flags, FLAG_18, restricted);
            flags = setFlag(flags, FLAG_20, min);
            flags = setFlag(flags, FLAG_21, bot_inline_geo);
            flags = setFlag(flags, FLAG_23, support);
            flags = setFlag(flags, FLAG_24, scam);
            flags = setFlag(flags, FLAG_25, apply_min_photo);
            flags = setFlag(flags, FLAG_26, fake);
            flags = setFlag(flags, FLAG_27, bot_attach_menu);
            flags = setFlag(flags, FLAG_28, premium);
            flags = setFlag(flags, FLAG_29, attach_menu_enabled);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, bot_can_edit);
            flags2 = setFlag(flags2, FLAG_2, close_friend);
            flags2 = setFlag(flags2, FLAG_3, stories_hidden);
            flags2 = setFlag(flags2, FLAG_4, stories_unavailable);
            flags2 = setFlag(flags2, FLAG_10, contact_require_premium);
            flags2 = setFlag(flags2, FLAG_11, bot_business);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(access_hash);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(first_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(last_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(username);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(phone);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                status.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(bot_info_version);
            }
            if (hasFlag(flags, FLAG_18)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeString(bot_inline_placeholder);
            }
            if (hasFlag(flags, FLAG_22)) {
                stream.writeString(lang_code);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_5)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_8)) {
                if (color == null) {
                    color = new PeerColor();
                }
                color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_9)) {
                if (profile_color == null) {
                    profile_color = new PeerColor();
                }
                profile_color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_12)) {
                stream.writeInt32(bot_active_users);
            }
        }
    }

    public static class TL_user_layer184 extends TLGen_User_user {
        public static final int constructor = 0x215c4438;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            self = hasFlag(flags, FLAG_10);
            contact = hasFlag(flags, FLAG_11);
            mutual_contact = hasFlag(flags, FLAG_12);
            deleted = hasFlag(flags, FLAG_13);
            bot = hasFlag(flags, FLAG_14);
            bot_chat_history = hasFlag(flags, FLAG_15);
            bot_nochats = hasFlag(flags, FLAG_16);
            verified = hasFlag(flags, FLAG_17);
            restricted = hasFlag(flags, FLAG_18);
            min = hasFlag(flags, FLAG_20);
            bot_inline_geo = hasFlag(flags, FLAG_21);
            support = hasFlag(flags, FLAG_23);
            scam = hasFlag(flags, FLAG_24);
            apply_min_photo = hasFlag(flags, FLAG_25);
            fake = hasFlag(flags, FLAG_26);
            bot_attach_menu = hasFlag(flags, FLAG_27);
            premium = hasFlag(flags, FLAG_28);
            attach_menu_enabled = hasFlag(flags, FLAG_29);
            flags2 = stream.readInt32(exception);
            bot_can_edit = hasFlag(flags2, FLAG_1);
            close_friend = hasFlag(flags2, FLAG_2);
            stories_hidden = hasFlag(flags2, FLAG_3);
            stories_unavailable = hasFlag(flags2, FLAG_4);
            contact_require_premium = hasFlag(flags2, FLAG_10);
            bot_business = hasFlag(flags2, FLAG_11);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                access_hash = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                first_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                last_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                username = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                phone = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                bot_info_version = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                bot_inline_placeholder = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                lang_code = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            try {
                if (hasFlag(flags2, FLAG_5)) {
                    stories_max_id = new TLGen_RecentStory();
                    stories_max_id.flags |= FLAG_1;
                    stories_max_id.max_id = stream.readInt32(exception);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (hasFlag(flags2, FLAG_8)) {
                color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_9)) {
                profile_color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (username == null) {
                flags = flags & ~8;
            }
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_10, self);
            flags = setFlag(flags, FLAG_11, contact);
            flags = setFlag(flags, FLAG_12, mutual_contact);
            flags = setFlag(flags, FLAG_13, deleted);
            flags = setFlag(flags, FLAG_14, bot);
            flags = setFlag(flags, FLAG_15, bot_chat_history);
            flags = setFlag(flags, FLAG_16, bot_nochats);
            flags = setFlag(flags, FLAG_17, verified);
            flags = setFlag(flags, FLAG_18, restricted);
            flags = setFlag(flags, FLAG_20, min);
            flags = setFlag(flags, FLAG_21, bot_inline_geo);
            flags = setFlag(flags, FLAG_23, support);
            flags = setFlag(flags, FLAG_24, scam);
            flags = setFlag(flags, FLAG_25, apply_min_photo);
            flags = setFlag(flags, FLAG_26, fake);
            flags = setFlag(flags, FLAG_27, bot_attach_menu);
            flags = setFlag(flags, FLAG_28, premium);
            flags = setFlag(flags, FLAG_29, attach_menu_enabled);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, bot_can_edit);
            flags2 = setFlag(flags2, FLAG_2, close_friend);
            flags2 = setFlag(flags2, FLAG_3, stories_hidden);
            flags2 = setFlag(flags2, FLAG_4, stories_unavailable);
            flags2 = setFlag(flags2, FLAG_10, contact_require_premium);
            flags2 = setFlag(flags2, FLAG_11, bot_business);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(access_hash);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(first_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(last_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(username);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(phone);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                status.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(bot_info_version);
            }
            if (hasFlag(flags, FLAG_18)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeString(bot_inline_placeholder);
            }
            if (hasFlag(flags, FLAG_22)) {
                stream.writeString(lang_code);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_5)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_8)) {
                if (color == null) {
                    color = new PeerColor();
                }
                color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_9)) {
                if (profile_color == null) {
                    profile_color = new PeerColor();
                }
                profile_color.serializeToStream(stream);
            }
        }
    }

    public static class TL_user_layer166 extends TLGen_User_user {
        public static final int constructor = 0xeb602f25;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            self = hasFlag(flags, FLAG_10);
            contact = hasFlag(flags, FLAG_11);
            mutual_contact = hasFlag(flags, FLAG_12);
            deleted = hasFlag(flags, FLAG_13);
            bot = hasFlag(flags, FLAG_14);
            bot_chat_history = hasFlag(flags, FLAG_15);
            bot_nochats = hasFlag(flags, FLAG_16);
            verified = hasFlag(flags, FLAG_17);
            restricted = hasFlag(flags, FLAG_18);
            min = hasFlag(flags, FLAG_20);
            bot_inline_geo = hasFlag(flags, FLAG_21);
            support = hasFlag(flags, FLAG_23);
            scam = hasFlag(flags, FLAG_24);
            apply_min_photo = hasFlag(flags, FLAG_25);
            fake = hasFlag(flags, FLAG_26);
            bot_attach_menu = hasFlag(flags, FLAG_27);
            premium = hasFlag(flags, FLAG_28);
            attach_menu_enabled = hasFlag(flags, FLAG_29);
            flags2 = stream.readInt32(exception);
            bot_can_edit = hasFlag(flags2, FLAG_1);
            close_friend = hasFlag(flags2, FLAG_2);
            stories_hidden = hasFlag(flags2, FLAG_3);
            stories_unavailable = hasFlag(flags2, FLAG_4);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                access_hash = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                first_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                last_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                username = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                phone = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                bot_info_version = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                bot_inline_placeholder = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                lang_code = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            try {
                if (hasFlag(flags2, FLAG_5)) {
                    stories_max_id = new TLGen_RecentStory();
                    stories_max_id.flags |= FLAG_1;
                    stories_max_id.max_id = stream.readInt32(exception);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color = new TL_peerColor();
                color.flags |= 1;
                color.color = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_6)) {
                if (color == null) {
                    color = new PeerColor();
                }
                color.background_emoji_id = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (username == null) {
                flags = flags & ~8;
            }
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_10, self);
            flags = setFlag(flags, FLAG_11, contact);
            flags = setFlag(flags, FLAG_12, mutual_contact);
            flags = setFlag(flags, FLAG_13, deleted);
            flags = setFlag(flags, FLAG_14, bot);
            flags = setFlag(flags, FLAG_15, bot_chat_history);
            flags = setFlag(flags, FLAG_16, bot_nochats);
            flags = setFlag(flags, FLAG_17, verified);
            flags = setFlag(flags, FLAG_18, restricted);
            flags = setFlag(flags, FLAG_20, min);
            flags = setFlag(flags, FLAG_21, bot_inline_geo);
            flags = setFlag(flags, FLAG_23, support);
            flags = setFlag(flags, FLAG_24, scam);
            flags = setFlag(flags, FLAG_25, apply_min_photo);
            flags = setFlag(flags, FLAG_26, fake);
            flags = setFlag(flags, FLAG_27, bot_attach_menu);
            flags = setFlag(flags, FLAG_28, premium);
            flags = setFlag(flags, FLAG_29, attach_menu_enabled);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, bot_can_edit);
            flags2 = setFlag(flags2, FLAG_2, close_friend);
            flags2 = setFlag(flags2, FLAG_3, stories_hidden);
            flags2 = setFlag(flags2, FLAG_4, stories_unavailable);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(access_hash);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(first_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(last_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(username);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(phone);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                status.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(bot_info_version);
            }
            if (hasFlag(flags, FLAG_18)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeString(bot_inline_placeholder);
            }
            if (hasFlag(flags, FLAG_22)) {
                stream.writeString(lang_code);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_5)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_7)) {
                stream.writeInt32(color.color);
            }
            if (hasFlag(flags2, FLAG_6)) {
                stream.writeInt64(color.background_emoji_id);
            }
        }
    }

    public static class TL_user_layer165 extends TLGen_User_user {
        public static final int constructor = 0xabb5f120;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            self = hasFlag(flags, FLAG_10);
            contact = hasFlag(flags, FLAG_11);
            mutual_contact = hasFlag(flags, FLAG_12);
            deleted = hasFlag(flags, FLAG_13);
            bot = hasFlag(flags, FLAG_14);
            bot_chat_history = hasFlag(flags, FLAG_15);
            bot_nochats = hasFlag(flags, FLAG_16);
            verified = hasFlag(flags, FLAG_17);
            restricted = hasFlag(flags, FLAG_18);
            min = hasFlag(flags, FLAG_20);
            bot_inline_geo = hasFlag(flags, FLAG_21);
            support = hasFlag(flags, FLAG_23);
            scam = hasFlag(flags, FLAG_24);
            apply_min_photo = hasFlag(flags, FLAG_25);
            fake = hasFlag(flags, FLAG_26);
            bot_attach_menu = hasFlag(flags, FLAG_27);
            premium = hasFlag(flags, FLAG_28);
            attach_menu_enabled = hasFlag(flags, FLAG_29);
            flags2 = stream.readInt32(exception);
            bot_can_edit = hasFlag(flags2, FLAG_1);
            close_friend = hasFlag(flags2, FLAG_2);
            stories_hidden = hasFlag(flags2, FLAG_3);
            stories_unavailable = hasFlag(flags2, FLAG_4);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                access_hash = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                first_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                last_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                username = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                phone = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                bot_info_version = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                bot_inline_placeholder = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                lang_code = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            try {
                if (hasFlag(flags2, FLAG_5)) {
                    stories_max_id = new TLGen_RecentStory();
                    stories_max_id.flags |= FLAG_1;
                    stories_max_id.max_id = stream.readInt32(exception);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (username == null) {
                flags = flags & ~8;
            }
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_10, self);
            flags = setFlag(flags, FLAG_11, contact);
            flags = setFlag(flags, FLAG_12, mutual_contact);
            flags = setFlag(flags, FLAG_13, deleted);
            flags = setFlag(flags, FLAG_14, bot);
            flags = setFlag(flags, FLAG_15, bot_chat_history);
            flags = setFlag(flags, FLAG_16, bot_nochats);
            flags = setFlag(flags, FLAG_17, verified);
            flags = setFlag(flags, FLAG_18, restricted);
            flags = setFlag(flags, FLAG_20, min);
            flags = setFlag(flags, FLAG_21, bot_inline_geo);
            flags = setFlag(flags, FLAG_23, support);
            flags = setFlag(flags, FLAG_24, scam);
            flags = setFlag(flags, FLAG_25, apply_min_photo);
            flags = setFlag(flags, FLAG_26, fake);
            flags = setFlag(flags, FLAG_27, bot_attach_menu);
            flags = setFlag(flags, FLAG_28, premium);
            flags = setFlag(flags, FLAG_29, attach_menu_enabled);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, bot_can_edit);
            flags2 = setFlag(flags2, FLAG_2, close_friend);
            flags2 = setFlag(flags2, FLAG_3, stories_hidden);
            flags2 = setFlag(flags2, FLAG_4, stories_unavailable);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(access_hash);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(first_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(last_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(username);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(phone);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                status.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(bot_info_version);
            }
            if (hasFlag(flags, FLAG_18)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeString(bot_inline_placeholder);
            }
            if (hasFlag(flags, FLAG_22)) {
                stream.writeString(lang_code);
            }
            if (hasFlag(flags, FLAG_30)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_5)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
        }
    }

    public static class TL_user_layer104 extends TLGen_User_user {
        public static final int constructor = 0x2e13f4c3;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            self = hasFlag(flags, FLAG_10);
            contact = hasFlag(flags, FLAG_11);
            mutual_contact = hasFlag(flags, FLAG_12);
            deleted = hasFlag(flags, FLAG_13);
            bot = hasFlag(flags, FLAG_14);
            bot_chat_history = hasFlag(flags, FLAG_15);
            bot_nochats = hasFlag(flags, FLAG_16);
            verified = hasFlag(flags, FLAG_17);
            restricted = hasFlag(flags, FLAG_18);
            min = hasFlag(flags, FLAG_20);
            bot_inline_geo = hasFlag(flags, FLAG_21);
            support = hasFlag(flags, FLAG_23);
            scam = hasFlag(flags, FLAG_24);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                access_hash = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                first_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                last_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                username = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                phone = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                bot_info_version = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                bot_inline_placeholder = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                lang_code = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_10, self);
            flags = setFlag(flags, FLAG_11, contact);
            flags = setFlag(flags, FLAG_12, mutual_contact);
            flags = setFlag(flags, FLAG_13, deleted);
            flags = setFlag(flags, FLAG_14, bot);
            flags = setFlag(flags, FLAG_15, bot_chat_history);
            flags = setFlag(flags, FLAG_16, bot_nochats);
            flags = setFlag(flags, FLAG_17, verified);
            flags = setFlag(flags, FLAG_18, restricted);
            flags = setFlag(flags, FLAG_20, min);
            flags = setFlag(flags, FLAG_21, bot_inline_geo);
            flags = setFlag(flags, FLAG_23, support);
            flags = setFlag(flags, FLAG_24, scam);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(access_hash);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(first_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(last_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(username);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(phone);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                status.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(bot_info_version);
            }
            if (hasFlag(flags, FLAG_18)) {
                stream.writeString("");
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeString(bot_inline_placeholder);
            }
            if (hasFlag(flags, FLAG_22)) {
                stream.writeString(lang_code);
            }
        }
    }

    public static class TL_userSelf_old extends TL_userSelf_old3 {
        public static final int constructor = 0x720535ec;

        private boolean inactive;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            phone = stream.readString(exception);
            photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            inactive = stream.readBool(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeString(phone);
            photo.serializeToStream(stream);
            status.serializeToStream(stream);
            stream.writeBool(inactive);
        }
    }

    public static class TL_userSelf_old3 extends TLGen_User {
        public static final int constructor = 0x1c60e608;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            username = stream.readString(exception);
            phone = stream.readString(exception);
            photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeString(username);
            stream.writeString(phone);
            photo.serializeToStream(stream);
            status.serializeToStream(stream);
        }
    }

    public static class TL_userDeleted_old2 extends TLGen_User {
        public static final int constructor = 0xd6016d7a;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            username = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeString(username);
        }
    }

    public static class TL_userRequest_old extends TL_userRequest_old2 {
        public static final int constructor = 0x22e8ceb0;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            access_hash = stream.readInt64(exception);
            phone = stream.readString(exception);
            photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeInt64(access_hash);
            stream.writeString(phone);
            photo.serializeToStream(stream);
            status.serializeToStream(stream);
        }
    }

    public static class TL_userForeign_old extends TL_userForeign_old2 {
        public static final int constructor = 0x5214c89d;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            access_hash = stream.readInt64(exception);
            photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeInt64(access_hash);
            photo.serializeToStream(stream);
            status.serializeToStream(stream);
        }
    }

    public static class TL_userForeign_old2 extends TLGen_User {
        public static final int constructor = 0x75cf7a8;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            username = stream.readString(exception);
            access_hash = stream.readInt64(exception);
            photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeString(username);
            stream.writeInt64(access_hash);
            photo.serializeToStream(stream);
            status.serializeToStream(stream);
        }
    }

    public static class TL_userRequest_old2 extends TLGen_User {
        public static final int constructor = 0xd9ccc4ef;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            username = stream.readString(exception);
            access_hash = stream.readInt64(exception);
            phone = stream.readString(exception);
            photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeString(username);
            stream.writeInt64(access_hash);
            stream.writeString(phone);
            photo.serializeToStream(stream);
            status.serializeToStream(stream);
        }
    }

    public static class TL_userDeleted_old extends TL_userDeleted_old2 {
        public static final int constructor = 0xb29ad7cc;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(first_name);
            stream.writeString(last_name);
        }
    }

    public static class TL_user_layer65 extends TLGen_User_user {
        public static final int constructor = 0xd10d979a;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            self = hasFlag(flags, FLAG_10);
            contact = hasFlag(flags, FLAG_11);
            mutual_contact = hasFlag(flags, FLAG_12);
            deleted = hasFlag(flags, FLAG_13);
            bot = hasFlag(flags, FLAG_14);
            bot_chat_history = hasFlag(flags, FLAG_15);
            bot_nochats = hasFlag(flags, FLAG_16);
            verified = hasFlag(flags, FLAG_17);
            restricted = hasFlag(flags, FLAG_18);
            min = hasFlag(flags, FLAG_20);
            bot_inline_geo = hasFlag(flags, FLAG_21);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                access_hash = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                first_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                last_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                username = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                phone = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                bot_info_version = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                bot_inline_placeholder = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_10, self);
            flags = setFlag(flags, FLAG_11, contact);
            flags = setFlag(flags, FLAG_12, mutual_contact);
            flags = setFlag(flags, FLAG_13, deleted);
            flags = setFlag(flags, FLAG_14, bot);
            flags = setFlag(flags, FLAG_15, bot_chat_history);
            flags = setFlag(flags, FLAG_16, bot_nochats);
            flags = setFlag(flags, FLAG_17, verified);
            flags = setFlag(flags, FLAG_18, restricted);
            flags = setFlag(flags, FLAG_20, min);
            flags = setFlag(flags, FLAG_21, bot_inline_geo);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(access_hash);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(first_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(last_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(username);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(phone);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                status.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(bot_info_version);
            }
            if (hasFlag(flags, FLAG_18)) {
                stream.writeString("");
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeString(bot_inline_placeholder);
            }
        }
    }

    public static class TL_user_old extends TLGen_User_user {
        public static final int constructor = 0x22e49072;

        private boolean explicit_content;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            self = hasFlag(flags, FLAG_10);
            contact = hasFlag(flags, FLAG_11);
            mutual_contact = hasFlag(flags, FLAG_12);
            deleted = hasFlag(flags, FLAG_13);
            bot = hasFlag(flags, FLAG_14);
            bot_chat_history = hasFlag(flags, FLAG_15);
            bot_nochats = hasFlag(flags, FLAG_16);
            verified = hasFlag(flags, FLAG_17);
            explicit_content = hasFlag(flags, FLAG_18);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                access_hash = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                first_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                last_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                username = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                phone = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                bot_info_version = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_10, self);
            flags = setFlag(flags, FLAG_11, contact);
            flags = setFlag(flags, FLAG_12, mutual_contact);
            flags = setFlag(flags, FLAG_13, deleted);
            flags = setFlag(flags, FLAG_14, bot);
            flags = setFlag(flags, FLAG_15, bot_chat_history);
            flags = setFlag(flags, FLAG_16, bot_nochats);
            flags = setFlag(flags, FLAG_17, verified);
            flags = setFlag(flags, FLAG_18, explicit_content);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(access_hash);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(first_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(last_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(username);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(phone);
            }
            if (hasFlag(flags, FLAG_5)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                status.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(bot_info_version);
            }
        }
    }

    public static class TL_userSelf_old2 extends TL_userSelf_old3 {
        public static final int constructor = 0x7007b451;

        private boolean inactive;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            username = stream.readString(exception);
            phone = stream.readString(exception);
            photo = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            status = TLGen_UserStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            inactive = stream.readBool(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeString(username);
            stream.writeString(phone);
            photo.serializeToStream(stream);
            status.serializeToStream(stream);
            stream.writeBool(inactive);
        }
    }

    public static class TL_messageActionLoginUnknownLocation extends TLGen_MessageAction {
        public static final int constructor = 0x555555F5;

        public void readParams(InputSerializedData stream, boolean exception) {
            title = stream.readString(exception);
            address = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(title);
            stream.writeString(address);
        }
    }

    public static class TL_messageEncryptedAction extends TLGen_MessageAction {
        public static final int constructor = 0x555555F7;

        public void readParams(InputSerializedData stream, boolean exception) {
            encryptedAction = DecryptedMessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            encryptedAction.serializeToStream(stream);
        }
    }

    
    public static class TL_messageActionPhoneNumberRequest extends TLGen_MessageAction {
        public static final int constructor = 0x1baa035;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_messageActionSetSameChatWallPaper extends TLGen_MessageAction {
        public static final int constructor = 0xc0787d6d;

        public void readParams(InputSerializedData stream, boolean exception) {
            wallpaper = TLGen_WallPaper.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            wallpaper.serializeToStream(stream);
        }
    }

    public static class TL_messageActionCreatedBroadcastList extends TLGen_MessageAction {
        public static final int constructor = 0x55555557;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_messageActionUserJoined extends TLGen_MessageAction {
        public static final int constructor = 0x55555550;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_messageActionUserUpdatedPhoto extends TLGen_MessageAction {
        public static final int constructor = 0x55555551;

        public void readParams(InputSerializedData stream, boolean exception) {
            newUserPhoto = UserProfilePhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            newUserPhoto.serializeToStream(stream);
        }
    }

    public static class TL_messageActionChatAddUser_old extends TLGen_MessageAction_messageActionChatAddUser {
        public static final int constructor = 0x5e3cfc4b;

        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) user_id);
        }
    }

    public static class TL_messageActionTTLChange extends TLGen_MessageAction {
        public static final int constructor = 0x55555552;

        public void readParams(InputSerializedData stream, boolean exception) {
            ttl = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(ttl);
        }
    }

    public static class TL_messageActionBotAllowed_layer153 extends TLGen_MessageAction_messageActionBotAllowed {
        public static final int constructor = 0xabe9affe;

        public void readParams(InputSerializedData stream, boolean exception) {
            domain = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(domain);
        }
    }

    public static class TL_messageActionGiftPremium_layer216 extends TLGen_MessageAction_messageActionGiftPremium {
        public static final int constructor = 0x6c6274fa;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            currency = stream.readString(exception);
            amount = stream.readInt64(exception);
            days = stream.readInt32(exception) * 30;
            if (hasFlag(flags, FLAG_0)) {
                cryptoCurrency = stream.readString(exception);
                cryptoAmount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                message = TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeString(currency);
            stream.writeInt64(amount);
            stream.writeInt32((int) Math.round(days / 30.0f));
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(cryptoCurrency);
                stream.writeInt64(cryptoAmount);
            }
            if (hasFlag(flags, FLAG_1)) {
                message.serializeToStream(stream);
            }
        }
    }

    public static class TL_messageActionGiftPremium_layer189 extends TLGen_MessageAction_messageActionGiftPremium {
        public static final int constructor = 0xc83d6aec;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            currency = stream.readString(exception);
            amount = stream.readInt64(exception);
            days = stream.readInt32(exception) * 30;
            if (hasFlag(flags, FLAG_0)) {
                cryptoCurrency = stream.readString(exception);
                cryptoAmount = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeString(currency);
            stream.writeInt64(amount);
            stream.writeInt32((int) Math.round(days / 30.0f));
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(cryptoCurrency);
                stream.writeInt64(cryptoAmount);
            }
        }
    }

    public static abstract class DecryptedMessage extends TLObject {
        public long random_id;
        public int ttl;
        public String message;
        public DecryptedMessageMedia media;
        public DecryptedMessageAction action;
        public byte[] random_bytes;
        public int flags;
        public ArrayList<MessageEntity> entities = new ArrayList<>();
        public String via_bot_name;
        public long reply_to_random_id;
        public long grouped_id;
        public boolean silent;

        public static DecryptedMessage TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            DecryptedMessage result = null;
            switch (constructor) {
                case 0x204d3878:
                    result = new TL_decryptedMessage_layer17();
                    break;
                case 0x73164160:
                    result = new TL_decryptedMessageService();
                    break;
                case 0xaa48327d:
                    result = new TL_decryptedMessageService_layer8();
                    break;
                case 0x1f814f1f:
                    result = new TL_decryptedMessage_layer8();
                    break;
                case 0x91cc4674:
                    result = new TL_decryptedMessage();
                    break;
                case 0x36b091de:
                    result = new TL_decryptedMessage_layer45();
                    break;
            }
            return TLdeserialize(DecryptedMessage.class, result, stream, constructor, exception);
        }
    }

    public static class TL_decryptedMessage_layer17 extends TL_decryptedMessage {
        public static final int constructor = 0x204d3878;

        public void readParams(InputSerializedData stream, boolean exception) {
            random_id = stream.readInt64(exception);
            ttl = stream.readInt32(exception);
            message = stream.readString(exception);
            media = DecryptedMessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(random_id);
            stream.writeInt32(ttl);
            stream.writeString(message);
            media.serializeToStream(stream);
        }
    }

    public static class TL_decryptedMessageService extends DecryptedMessage {
        public static final int constructor = 0x73164160;

        public void readParams(InputSerializedData stream, boolean exception) {
            random_id = stream.readInt64(exception);
            action = DecryptedMessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(random_id);
            action.serializeToStream(stream);
        }
    }

    public static class TL_decryptedMessageService_layer8 extends TL_decryptedMessageService {
        public static final int constructor = 0xaa48327d;

        public void readParams(InputSerializedData stream, boolean exception) {
            random_id = stream.readInt64(exception);
            random_bytes = stream.readByteArray(exception);
            action = DecryptedMessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(random_id);
            stream.writeByteArray(random_bytes);
            action.serializeToStream(stream);
        }
    }

    public static class TL_decryptedMessage_layer8 extends TL_decryptedMessage {
        public static final int constructor = 0x1f814f1f;

        public void readParams(InputSerializedData stream, boolean exception) {
            random_id = stream.readInt64(exception);
            random_bytes = stream.readByteArray(exception);
            message = stream.readString(exception);
            media = DecryptedMessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(random_id);
            stream.writeByteArray(random_bytes);
            stream.writeString(message);
            media.serializeToStream(stream);
        }
    }

    public static class TL_decryptedMessage extends DecryptedMessage {
        public static final int constructor = 0x91cc4674;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            silent = hasFlag(flags, FLAG_5);
            random_id = stream.readInt64(exception);
            ttl = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_9)) {
                media = DecryptedMessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception || BuildVars.DEBUG_PRIVATE_VERSION);
            }
            if (hasFlag(flags, FLAG_7)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                via_bot_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to_random_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                grouped_id = stream.readInt64(exception);
            }
            TlUtils.validateEntities(entities, message);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_5, silent);
            stream.writeInt32(flags);
            stream.writeInt64(random_id);
            stream.writeInt32(ttl);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_9)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeString(via_bot_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt64(reply_to_random_id);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt64(grouped_id);
            }
        }
    }

    public static class TL_decryptedMessage_layer45 extends TL_decryptedMessage {
        public static final int constructor = 0x36b091de;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            random_id = stream.readInt64(exception);
            ttl = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_9)) {
                media = DecryptedMessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                via_bot_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to_random_id = stream.readInt64(exception);
            }
            TlUtils.validateEntities(entities, message);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(random_id);
            stream.writeInt32(ttl);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_9)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeString(via_bot_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt64(reply_to_random_id);
            }
        }
    }

    public static class TL_invoice_layer163 extends TLGen_Invoice_invoice {
        public static final int constructor = 0x3e85a91b;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            test = hasFlag(flags, FLAG_0);
            name_requested = hasFlag(flags, FLAG_1);
            phone_requested = hasFlag(flags, FLAG_2);
            email_requested = hasFlag(flags, FLAG_3);
            shipping_address_requested = hasFlag(flags, FLAG_4);
            flexible = hasFlag(flags, FLAG_5);
            phone_to_provider = hasFlag(flags, FLAG_6);
            email_to_provider = hasFlag(flags, FLAG_7);
            recurring = hasFlag(flags, FLAG_9);
            currency = stream.readString(exception);
            prices = Vector.deserialize(stream, TLGen_LabeledPrice::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_8)) {
                max_tip_amount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                suggested_tip_amounts = Vector.deserializeLong(stream, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                terms_url = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, test);
            flags = setFlag(flags, FLAG_1, name_requested);
            flags = setFlag(flags, FLAG_2, phone_requested);
            flags = setFlag(flags, FLAG_3, email_requested);
            flags = setFlag(flags, FLAG_4, shipping_address_requested);
            flags = setFlag(flags, FLAG_5, flexible);
            flags = setFlag(flags, FLAG_6, phone_to_provider);
            flags = setFlag(flags, FLAG_7, email_to_provider);
            flags = setFlag(flags, FLAG_9, recurring);
            stream.writeInt32(flags);
            stream.writeString(currency);
            Vector.serialize(stream, prices);
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(max_tip_amount);
            }
            if (hasFlag(flags, FLAG_8)) {
                Vector.serializeLong(stream, suggested_tip_amounts);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeString(terms_url);
            }
        }
    }

    public static class TL_messageReactor_old extends TLGen_MessageReactor_messageReactor {
        public static final int constructor = 0xef00d448;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            top = hasFlag(flags, FLAG_0);
            my = hasFlag(flags, FLAG_1);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            count = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, top);
            flags = setFlag(flags, FLAG_1, my);
            stream.writeInt32(flags);
            peer_id.serializeToStream(stream);
            stream.writeInt32(count);
        }
    }

    public static class TL_messageReactionsOld extends TLGen_MessageReactions_messageReactions {
        public static final int constructor = 0x87b6e36;

        /*public static TL_messageReactions TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            if (TL_messageReactions.constructor != constructor) {
                TLParseException.doThrowIfAllowed("TL_messageReactions", constructor, exception);
                return null;
            }
            TL_messageReactions result = new TL_messageReactions();
            result.readParams(stream, exception);
            return result;
        }*/

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            min = hasFlag(flags, FLAG_0);
            can_see_list = hasFlag(flags, FLAG_2);
            results = Vector.deserialize(stream, ReactionCount::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_1)) {
                recent_reactions = Vector.deserialize(stream, TLGen_MessagePeerReaction::TLdeserialize, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, min);
            flags = setFlag(flags, FLAG_2, can_see_list);
            stream.writeInt32(flags);
            Vector.serialize(stream, results);
            if (hasFlag(flags, FLAG_1)) {
                Vector.serialize(stream, recent_reactions);
            }
        }
    }

    public static class TL_messageReactions_layer137 extends TLGen_MessageReactions_messageReactions {
        public static final int constructor = 0xb87a24d1;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            min = hasFlag(flags, FLAG_0);
            results = Vector.deserialize(stream, ReactionCount::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, min);
            stream.writeInt32(flags);
            Vector.serialize(stream, results);
        }
    }

    public static abstract class Video extends TLObject {
        public long id;
        public long access_hash;
        public long user_id;
        public int date;
        public int duration;
        public int size;
        public PhotoSize thumb;
        public int dc_id;
        public int w;
        public int h;
        public String mime_type;
        public String caption;
        public byte[] key;
        public byte[] iv;

        public static Video TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            Video result = null;
            switch (constructor) {
                case 0xee9f4a4d:
                    result = new TL_video_old3();
                    break;
                case 0xf72887d3:
                    result = new TL_video_layer45();
                    break;
                case 0x55555553:
                    result = new TL_videoEncrypted();
                    break;
                case 0x5a04a49f:
                    result = new TL_video_old();
                    break;
                case 0x388fa391:
                    result = new TL_video_old2();
                    break;
                case 0xc10658a8:
                    result = new TL_videoEmpty_layer45();
                    break;
            }
            return TLdeserialize(Video.class, result, stream, constructor, exception);
        }
    }

    public static class TL_video_old3 extends TL_video_layer45 {
        public static final int constructor = 0xee9f4a4d;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            duration = stream.readInt32(exception);
            size = stream.readInt32(exception);
            thumb = PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception);
            dc_id = stream.readInt32(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32((int) user_id);
            stream.writeInt32(date);
            stream.writeInt32(duration);
            stream.writeInt32(size);
            thumb.serializeToStream(stream);
            stream.writeInt32(dc_id);
            stream.writeInt32(w);
            stream.writeInt32(h);
        }
    }

    public static class TL_video_layer45 extends Video {
        public static final int constructor = 0xf72887d3;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            duration = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            thumb = PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception);
            dc_id = stream.readInt32(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeInt32(duration);
            stream.writeString(mime_type);
            stream.writeInt32(size);
            thumb.serializeToStream(stream);
            stream.writeInt32(dc_id);
            stream.writeInt32(w);
            stream.writeInt32(h);
        }
    }

    public static class TL_videoEncrypted extends TL_video_layer45 {
        public static final int constructor = 0x55555553;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            caption = stream.readString(exception);
            duration = stream.readInt32(exception);
            size = stream.readInt32(exception);
            thumb = PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception);
            dc_id = stream.readInt32(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32((int) user_id);
            stream.writeInt32(date);
            stream.writeString(caption);
            stream.writeInt32(duration);
            stream.writeInt32(size);
            thumb.serializeToStream(stream);
            stream.writeInt32(dc_id);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
        }
    }

    public static class TL_video_old extends TL_video_layer45 {
        public static final int constructor = 0x5a04a49f;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            caption = stream.readString(exception);
            duration = stream.readInt32(exception);
            size = stream.readInt32(exception);
            thumb = PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception);
            dc_id = stream.readInt32(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32((int) user_id);
            stream.writeInt32(date);
            stream.writeString(caption);
            stream.writeInt32(duration);
            stream.writeInt32(size);
            thumb.serializeToStream(stream);
            stream.writeInt32(dc_id);
            stream.writeInt32(w);
            stream.writeInt32(h);
        }
    }

    public static class TL_video_old2 extends TL_video_layer45 {
        public static final int constructor = 0x388fa391;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            caption = stream.readString(exception);
            duration = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            thumb = PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception);
            dc_id = stream.readInt32(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32((int) user_id);
            stream.writeInt32(date);
            stream.writeString(caption);
            stream.writeInt32(duration);
            stream.writeString(mime_type);
            stream.writeInt32(size);
            thumb.serializeToStream(stream);
            stream.writeInt32(dc_id);
            stream.writeInt32(w);
            stream.writeInt32(h);
        }
    }

    public static class TL_videoEmpty_layer45 extends Video {
        public static final int constructor = 0xc10658a8;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
        }
    }

    public static abstract class MessageReplyHeader extends TLObject {

        public int flags;
        public boolean reply_to_scheduled;
        public boolean forum_topic;
        public boolean quote;
        public int reply_to_msg_id;
        public TLGen_Peer reply_to_peer_id;
        public int reply_to_top_id;
        public boolean reply_to_ephemeral;
        public long reply_to_random_id; //custom
        public TLGen_MessageFwdHeader reply_from;
        public MessageMedia reply_media;
        public String quote_text;
        public ArrayList<MessageEntity> quote_entities = new ArrayList<>();
        public int quote_offset;
        public int todo_item_id;
        public byte[] poll_option;
        public ArrayList<TL_iv.RichText> quote_rich;

        public TLGen_Peer peer;
        public int story_id;

        public static MessageReplyHeader TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            MessageReplyHeader result = null;
            switch (constructor) {
                case TL_messageReplyStoryHeader.constructor:
                    result = new TL_messageReplyStoryHeader();
                    break;
                case TL_messageReplyStoryHeader_layer174.constructor:
                    result = new TL_messageReplyStoryHeader_layer174();
                    break;
                case TL_messageReplyHeader.constructor:
                    result = new TL_messageReplyHeader();
                    break;
                case TL_messageReplyHeader_layer231.constructor:
                    result = new TL_messageReplyHeader_layer231();
                    break;
                case TL_messageReplyHeader_layer223.constructor:
                    result = new TL_messageReplyHeader_layer223();
                    break;
                case TL_messageReplyHeader_layer207.constructor:
                    result = new TL_messageReplyHeader_layer207();
                    break;
                case TL_messageReplyHeader_layer166.constructor:
                    result = new TL_messageReplyHeader_layer166();
                    break;
                case TL_messageReplyHeader_layer165_2.constructor:
                    result = new TL_messageReplyHeader_layer165_2();
                    break;
                case TL_messageReplyHeader_layer165.constructor:
                    result = new TL_messageReplyHeader_layer165();
                    break;
            }
            return TLdeserialize(MessageReplyHeader.class, result, stream, constructor, exception);
        }
    }

    public static class TL_messageReplyStoryHeader_layer174 extends TL_messageReplyStoryHeader {
        public static final int constructor = 0x9c98bfc1;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt64(exception);
            story_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(peer == null ? 0 : peer.user_id);
            stream.writeInt32(story_id);
        }
    }

    public static class TL_messageReplyStoryHeader extends MessageReplyHeader {
        public static final int constructor = 0xe5af939;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            story_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            peer.serializeToStream(stream);
            stream.writeInt32(story_id);
        }
    }

    public static class TL_messageReplyHeader extends MessageReplyHeader {
        public static final int constructor = 0xddb5ab75;
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            reply_to_scheduled = hasFlag(flags, FLAG_2);
            forum_topic = hasFlag(flags, FLAG_3);
            quote = hasFlag(flags, FLAG_9);
            reply_to_ephemeral = hasFlag(flags, FLAG_13);
            if (hasFlag(flags, FLAG_4)) {
                reply_to_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from = TLGen_MessageFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                reply_media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                reply_to_top_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                quote_text = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                quote_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                quote_offset = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                todo_item_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                poll_option = stream.readByteArray(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                quote_rich = Vector.deserialize(stream, TL_iv.RichText::TLdeserialize, exception);
                RichQuote.fillFlat(this);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, reply_to_scheduled);
            flags = setFlag(flags, FLAG_3, forum_topic);
            flags = setFlag(flags, FLAG_9, quote);
            flags = setFlag(flags, FLAG_12, poll_option != null);
            flags = setFlag(flags, FLAG_13, reply_to_ephemeral);
            flags = setFlag(flags, FLAG_14, quote_rich != null);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(reply_to_msg_id);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                reply_media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(reply_to_top_id);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(quote_text);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, quote_entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(quote_offset);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(todo_item_id);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeByteArray(poll_option);
            }
            if (hasFlag(flags, FLAG_14)) {
                Vector.serialize(stream, quote_rich);
            }
        }
    }

    public static class TL_messageReplyHeader_layer231 extends TL_messageReplyHeader {
        public static final int constructor = 0x1B97DD66;
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            reply_to_scheduled = hasFlag(flags, FLAG_2);
            forum_topic = hasFlag(flags, FLAG_3);
            quote = hasFlag(flags, FLAG_9);
            reply_to_ephemeral = hasFlag(flags, FLAG_13);
            if (hasFlag(flags, FLAG_4)) {
                reply_to_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from = TLGen_MessageFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                reply_media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                reply_to_top_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                quote_text = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                quote_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                quote_offset = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                todo_item_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                poll_option = stream.readByteArray(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, reply_to_scheduled);
            flags = setFlag(flags, FLAG_3, forum_topic);
            flags = setFlag(flags, FLAG_9, quote);
            flags = setFlag(flags, FLAG_12, poll_option != null);
            flags = setFlag(flags, FLAG_13, reply_to_ephemeral);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(reply_to_msg_id);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                reply_media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(reply_to_top_id);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(quote_text);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, quote_entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(quote_offset);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(todo_item_id);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeByteArray(poll_option);
            }
        }
    }

    public static class TL_messageReplyHeader_layer223 extends TL_messageReplyHeader {
        public static final int constructor = 0x6917560b;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            reply_to_scheduled = hasFlag(flags, FLAG_2);
            forum_topic = hasFlag(flags, FLAG_3);
            quote = hasFlag(flags, FLAG_9);
            if (hasFlag(flags, FLAG_4)) {
                reply_to_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from = TLGen_MessageFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                reply_media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                reply_to_top_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                quote_text = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                quote_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                quote_offset = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                todo_item_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, reply_to_scheduled);
            flags = setFlag(flags, FLAG_3, forum_topic);
            flags = setFlag(flags, FLAG_9, quote);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(reply_to_msg_id);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                reply_media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(reply_to_top_id);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(quote_text);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, quote_entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(quote_offset);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(todo_item_id);
            }
        }
    }

    public static class TL_messageReplyHeader_layer207 extends TL_messageReplyHeader {
        public static final int constructor = 0xafbc09db;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            reply_to_scheduled = hasFlag(flags, FLAG_2);
            forum_topic = hasFlag(flags, FLAG_3);
            quote = hasFlag(flags, FLAG_9);
            if (hasFlag(flags, FLAG_4)) {
                reply_to_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from = TLGen_MessageFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                reply_media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                reply_to_top_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                quote_text = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                quote_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                quote_offset = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, reply_to_scheduled);
            flags = setFlag(flags, FLAG_3, forum_topic);
            flags = setFlag(flags, FLAG_9, quote);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(reply_to_msg_id);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                reply_media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(reply_to_top_id);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(quote_text);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, quote_entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(quote_offset);
            }
        }
    }

    public static class TL_messageReplyHeader_layer166 extends TL_messageReplyHeader {
        public static final int constructor = 0x6eebcabd;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            reply_to_scheduled = hasFlag(flags, FLAG_2);
            forum_topic = hasFlag(flags, FLAG_3);
            quote = hasFlag(flags, FLAG_9);
            if (hasFlag(flags, FLAG_4)) {
                reply_to_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from = TLGen_MessageFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                reply_media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                reply_to_top_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                quote_text = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                quote_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, reply_to_scheduled);
            flags = setFlag(flags, FLAG_3, forum_topic);
            flags = setFlag(flags, FLAG_9, quote);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(reply_to_msg_id);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                reply_media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(reply_to_top_id);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(quote_text);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, quote_entities);
            }
        }
    }

    public static class TL_messageReplyHeader_layer165_2 extends TL_messageReplyHeader {
        public static final int constructor = 0x3d5c1693;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            reply_to_scheduled = hasFlag(flags, FLAG_2);
            forum_topic = hasFlag(flags, FLAG_3);
            if (hasFlag(flags, FLAG_4)) {
                reply_to_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from = TLGen_MessageFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                reply_to_top_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                quote_text = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                quote_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, reply_to_scheduled);
            flags = setFlag(flags, FLAG_3, forum_topic);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(reply_to_msg_id);
            }
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                reply_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(reply_to_top_id);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(quote_text);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, quote_entities);
            }
        }
    }

    public static class TL_messageReplyHeader_layer165 extends TL_messageReplyHeader {
        public static final int constructor = 0xa6d57763;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            reply_to_scheduled = hasFlag(flags, FLAG_2);
            forum_topic = hasFlag(flags, FLAG_3);
            reply_to_msg_id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                reply_to_top_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, reply_to_scheduled);
            flags = setFlag(flags, FLAG_3, forum_topic);
            stream.writeInt32(flags);
            stream.writeInt32(reply_to_msg_id);
            if (hasFlag(flags, FLAG_0)) {
                reply_to_peer_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(reply_to_top_id);
            }
        }
    }

    public static abstract class Document extends TLObject {
        public int flags;
        public long id;
        public long access_hash;
        public byte[] file_reference;
        public long user_id;
        public int date;
        public String file_name;
        public String mime_type;
        public long size;
        public ArrayList<PhotoSize> thumbs = new ArrayList<>();
        public ArrayList<VideoSize> video_thumbs = new ArrayList<>();
        public int version;
        public int dc_id;
        public byte[] key;
        public byte[] iv;
        public ArrayList<DocumentAttribute> attributes = new ArrayList<>();
        public String file_name_fixed; //custom
        public String localPath; //custom
        public String localThumbPath;

        public static Document TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            Document result = null;
            switch (constructor) {
                case 0x9ba29cc1:
                    result = new TL_document_layer113();
                    break;
                case 0x59534e4c:
                    result = new TL_document_layer92();
                    break;
                case 0x87232bc7:
                    result = new TL_document_layer82();
                    break;
                case 0x55555556:
                    result = new TL_documentEncrypted_old();
                    break;
                case 0x8fd4c4d8:
                    result = new TL_document();
                    break;
                case 0x1e87342b:
                    result = new TL_document_layer142();
                    break;
                case 0x9efc6326:
                    result = new TL_document_old();
                    break;
                case 0x36f8c871:
                    result = new TL_documentEmpty();
                    break;
                case 0x55555558:
                    result = new TL_documentEncrypted();
                    break;
                case 0xf9a39f4f:
                    result = new TL_document_layer53();
                    break;
            }
            result = TLdeserialize(Document.class, result, stream, constructor, exception);
            if (result != null) {
                result.file_name_fixed = FileLoader.getDocumentFileName(result);
            }
            return result;
        }
    }

    public static class TL_document_layer92 extends TL_document {
        public static final int constructor = 0x59534e4c;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            file_reference = stream.readByteArray(exception);
            date = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            thumbs.add(PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception));
            dc_id = stream.readInt32(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeByteArray(file_reference);
            stream.writeInt32(date);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            thumbs.get(0).serializeToStream(stream);
            stream.writeInt32(dc_id);
            Vector.serialize(stream, attributes);
        }
    }

    public static class TL_document_layer82 extends TL_document {
        public static final int constructor = 0x87232bc7;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            thumbs.add(PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception));
            dc_id = stream.readInt32(exception);
            stream.readInt32(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            thumbs.get(0).serializeToStream(stream);
            stream.writeInt32(dc_id);
            stream.writeInt32(0);
            Vector.serialize(stream, attributes);
        }
    }

    public static class TL_documentEncrypted_old extends TL_document {
        public static final int constructor = 0x55555556;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            file_name = stream.readString(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            thumbs.add(PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception));
            dc_id = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32((int) user_id);
            stream.writeInt32(date);
            stream.writeString(file_name);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            thumbs.get(0).serializeToStream(stream);
            stream.writeInt32(dc_id);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
        }
    }

    public static class TL_document extends Document {
        public static final int constructor = 0x8fd4c4d8;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            file_reference = stream.readByteArray(exception);
            date = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                thumbs = Vector.deserialize(stream, (s, c, e) -> PhotoSize.TLdeserialize(0, id, 0, s, c, e), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                video_thumbs = Vector.deserialize(stream, (s, c, e) -> VideoSize.TLdeserialize(0, id, s, c, e), exception);
            }
            dc_id = stream.readInt32(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeByteArray(file_reference);
            stream.writeInt32(date);
            stream.writeString(mime_type);
            stream.writeInt64(size);
            if (hasFlag(flags, FLAG_0)) {
                Vector.serialize(stream, thumbs);
            }
            if (hasFlag(flags, FLAG_1)) {
                Vector.serialize(stream, video_thumbs);
            }
            stream.writeInt32(dc_id);
            Vector.serialize(stream, attributes);
        }
    }

    public static class TL_document_layer142 extends TL_document {
        public static final int constructor = 0x1e87342b;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            file_reference = stream.readByteArray(exception);
            date = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                thumbs = Vector.deserialize(stream, (s, c, e) -> PhotoSize.TLdeserialize(0, id, 0, s, c, e), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                video_thumbs = Vector.deserialize(stream, (s, c, e) -> VideoSize.TLdeserialize(0, id, s, c, e), exception);
            }
            dc_id = stream.readInt32(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeByteArray(file_reference);
            stream.writeInt32(date);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            if (hasFlag(flags, FLAG_0)) {
                Vector.serialize(stream, thumbs);
            }
            if (hasFlag(flags, FLAG_1)) {
                Vector.serialize(stream, video_thumbs);
            }
            stream.writeInt32(dc_id);
            Vector.serialize(stream, attributes);
        }
    }

    public static class TL_document_layer113 extends TL_document {
        public static final int constructor = 0x9ba29cc1;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            file_reference = stream.readByteArray(exception);
            date = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                thumbs = Vector.deserialize(stream, PhotoSize::TLdeserialize, exception);
            }
            dc_id = stream.readInt32(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeByteArray(file_reference);
            stream.writeInt32(date);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            if (hasFlag(flags, FLAG_0)) {
                Vector.serialize(stream, thumbs);
            }
            stream.writeInt32(dc_id);
            Vector.serialize(stream, attributes);
        }
    }

    public static class TL_document_old extends TL_document {
        public static final int constructor = 0x9efc6326;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            file_name = stream.readString(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            thumbs.add(PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception));
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32((int) user_id);
            stream.writeInt32(date);
            stream.writeString(file_name);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            thumbs.get(0).serializeToStream(stream);
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_documentEmpty extends Document {
        public static final int constructor = 0x36f8c871;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
        }
    }

    public static class TL_documentEncrypted extends Document {
        public static final int constructor = 0x55555558;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            thumbs.add(PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception));
            dc_id = stream.readInt32(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            thumbs.get(0).serializeToStream(stream);
            stream.writeInt32(dc_id);
            Vector.serialize(stream, attributes);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
        }
    }

    public static class TL_document_layer53 extends TL_document {
        public static final int constructor = 0xf9a39f4f;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            thumbs.add(PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception));
            dc_id = stream.readInt32(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            thumbs.get(0).serializeToStream(stream);
            stream.writeInt32(dc_id);
            Vector.serialize(stream, attributes);
        }
    }

    public static abstract class InputMedia extends TLObject {
        public String phone_number;
        public String first_name;
        public String last_name;
        public String vcard;
        public int flags;
        public int ttl_seconds;
        public TLGen_InputGeoPoint geo_point;
        public TLGen_InputFile file;
        public ArrayList<TLGen_InputDocument> stickers = new ArrayList<>();
        public String title;
        public String address;
        public String provider;
        public String venue_id;
        public String venue_type;
        public int heading;
        public int period;
        public boolean nosound_video;
        public boolean force_file;
        public boolean stopped;
        public TLGen_InputFile thumb;
        public String mime_type;
        public ArrayList<DocumentAttribute> attributes = new ArrayList<>();
        public int proximity_notification_radius;
        public boolean spoiler;
        public boolean live_photo;
        public TLGen_InputPhoto video_cover;
        public int video_timestamp;
        public TLGen_InputDocument video;

        private static InputMedia fromConstructor(int constructor) {
            switch (constructor) {
                case TL_inputMediaContact.constructor:
                    return new TL_inputMediaContact();
                case TL_inputMediaDocument.constructor:
                    return new TL_inputMediaDocument();
                case TL_inputMediaGame.constructor:
                    return new TL_inputMediaGame();
                case TL_inputMediaDice.constructor:
                    return new TL_inputMediaDice();
                case TL_inputMediaStakeDice.constructor:
                    return new TL_inputMediaStakeDice();
                case TL_inputMediaGeoPoint.constructor:
                    return new TL_inputMediaGeoPoint();
                case TL_inputMediaDocumentExternal.constructor:
                    return new TL_inputMediaDocumentExternal();
                case TL_inputMediaEmpty.constructor:
                    return new TL_inputMediaEmpty();
                case TL_inputMediaPoll.constructor:
                    return new TL_inputMediaPoll();
                case TL_inputMediaPoll_layer223.constructor:
                    return new TL_inputMediaPoll_layer223();
                case TL_inputMediaUploadedPhoto.constructor:
                    return new TL_inputMediaUploadedPhoto();
                case TL_inputMediaInvoice.constructor:
                    return new TL_inputMediaInvoice();
                case TL_inputMediaStory.constructor:
                    return new TL_inputMediaStory();
                case TL_inputMediaVenue.constructor:
                    return new TL_inputMediaVenue();
                case TL_inputMediaGeoLive.constructor:
                    return new TL_inputMediaGeoLive();
                case TL_inputMediaUploadedDocument.constructor:
                    return new TL_inputMediaUploadedDocument();
                case TL_inputMediaPhotoExternal.constructor:
                    return new TL_inputMediaPhotoExternal();
                case TL_inputMediaPhoto.constructor:
                    return new TL_inputMediaPhoto();
                case TL_inputMediaPhoto_layer223.constructor:
                    return new TL_inputMediaPhoto_layer223();
                case TL_inputMediaWebPage.constructor:
                    return new TL_inputMediaWebPage();
                case TL_inputMediaPaidMedia_layer186.constructor:
                    return new TL_inputMediaPaidMedia_layer186();
                case TL_inputMediaPaidMedia.constructor:
                    return new TL_inputMediaPaidMedia();
                case TL_inputMediaTodo.constructor:
                    return new TL_inputMediaTodo();
                case TL_inputMediaWidget.constructor:
                    return new TL_inputMediaWidget();
                case TL_inputMediaWidgetId.constructor:
                    return new TL_inputMediaWidgetId();
            }
            return null;
        }

        public static InputMedia TLdeserialize(InputSerializedData stream, boolean exception) {
            return TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public static InputMedia TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(InputMedia.class, fromConstructor(constructor), stream, constructor, exception);
        }
    }

    public static class TL_inputMediaContact extends InputMedia {
        public static final int constructor = 0xf8ab7dfb;

        public void readParams(InputSerializedData stream, boolean exception) {
            phone_number = stream.readString(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            vcard = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(phone_number);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeString(vcard);
        }
    }

    public static class TL_inputMediaDocument extends InputMedia {
        public static final int constructor = 0xa8763ab5;

        public TLGen_InputDocument id;
        public String query;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            spoiler = hasFlag(flags, FLAG_2);
            id = TLGen_InputDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                video_cover = TLGen_InputPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                video_timestamp = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_0)) {
                ttl_seconds = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                query = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, spoiler);
            stream.writeInt32(flags);
            id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                video_cover.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(video_timestamp);
            }
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(ttl_seconds);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(query);
            }
        }
    }

    public static class TL_inputMediaGame extends InputMedia {
        public static final int constructor = 0xd33f43f3;

        public TLGen_InputGame id;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = TLGen_InputGame.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            id.serializeToStream(stream);
        }
    }

    public static class TL_inputMediaDice extends InputMedia {
        public static final int constructor = 0xe66fbf7b;

        public String emoticon;

        public void readParams(InputSerializedData stream, boolean exception) {
            emoticon = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(emoticon);
        }
    }

    public static class TL_inputMediaStakeDice extends InputMedia {
        public static final int constructor = 0xf3a9244a;

        public String game_hash;
        public long ton_amount;
        public byte[] client_seed;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            game_hash = stream.readString(exception);
            ton_amount = stream.readInt64(exception);
            client_seed = stream.readByteArray(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(game_hash);
            stream.writeInt64(ton_amount);
            stream.writeByteArray(client_seed);
        }
    }

    public static class TL_inputMediaGeoPoint extends InputMedia {
        public static final int constructor = 0xf9c44144;

        public void readParams(InputSerializedData stream, boolean exception) {
            geo_point = TLGen_InputGeoPoint.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            geo_point.serializeToStream(stream);
        }
    }

    public static class TL_inputMediaDocumentExternal extends InputMedia {
        public static final int constructor = 0x779600f9;

        public String url;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            spoiler = hasFlag(flags, FLAG_1);
            url = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                ttl_seconds = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                video_cover = TLGen_InputPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                video_timestamp = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, spoiler);
            stream.writeInt32(flags);
            stream.writeString(url);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(ttl_seconds);
            }
            if (hasFlag(flags, FLAG_2)) {
                video_cover.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(video_timestamp);
            }
        }
    }

    public static class TL_inputMediaEmpty extends InputMedia {
        public static final int constructor = 0x9664f57f;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_inputMediaPoll extends InputMedia {
        public static final int constructor = 0x883A4108;

        public TLGen_Poll poll;
        public ArrayList<Integer> correct_answers = new ArrayList<>();
        public String solution;
        public InputMedia attached_media;
        public InputMedia solution_media;
        public ArrayList<MessageEntity> solution_entities = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            poll = TLGen_Poll.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                correct_answers = Vector.deserializeInt(stream, exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                attached_media = InputMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                solution = stream.readString(exception);
                solution_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                solution_media = InputMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, solution_media != null);
            flags = setFlag(flags, FLAG_3, attached_media != null);
            stream.writeInt32(flags);
            poll.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                Vector.serializeInt(stream, correct_answers);
            }
            if (hasFlag(flags, FLAG_3)) {
                attached_media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(solution);
                Vector.serialize(stream, solution_entities);
            }
            if (hasFlag(flags, FLAG_2)) {
                solution_media.serializeToStream(stream);
            }
        }

        protected static ArrayList<Integer> deserializeLegacyCorrectAnswers(InputSerializedData stream, boolean exception) {
            final ArrayList<byte[]> correntAnswers = Vector.deserializeByteArray(stream, exception);
            final ArrayList<Integer> result = new ArrayList<>(correntAnswers.size());
            for (byte[] answer : correntAnswers) {
                result.add(answer[0] - 48);
            }
            return result;
        }

        protected static void serializeLegacyCorrectAnswers(OutputSerializedData stream, ArrayList<Integer> answers) {
            final ArrayList<byte[]> correntAnswers = new ArrayList<>(answers.size());
            for (int answer : answers) {
                byte[] a = new byte[1];
                a[0] = (byte)(48 + answer);
                correntAnswers.add(a);
            }
            Vector.serializeByteArray(stream, correntAnswers);
        }
    }

    public static class TL_inputMediaPoll_layer223 extends TL_inputMediaPoll {
        public static final int constructor = 0xf94e5f1;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            poll = TLGen_Poll.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                correct_answers = deserializeLegacyCorrectAnswers(stream, exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                solution = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                solution_entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            poll.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                serializeLegacyCorrectAnswers(stream, correct_answers);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(solution);
            }
            if (hasFlag(flags, FLAG_1)) {
                Vector.serialize(stream, solution_entities);
            }
        }
    }

    public static class TL_inputMediaUploadedPhoto extends InputMedia {
        public static final int constructor = 0x7d8375da;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            spoiler = hasFlag(flags, FLAG_2);
            live_photo = hasFlag(flags, FLAG_3);
            file = TLGen_InputFile.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                stickers = Vector.deserialize(stream, TLGen_InputDocument::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                ttl_seconds = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                video = TLGen_InputDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, spoiler);
            flags = setFlag(flags, FLAG_3, live_photo);
            stream.writeInt32(flags);
            file.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                Vector.serialize(stream, stickers);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(ttl_seconds);
            }
            if (hasFlag(flags, FLAG_3)) {
                video.serializeToStream(stream);
            }
        }
    }

    public static class TL_inputMediaVenue extends InputMedia {
        public static final int constructor = 0xc13d1c11;

        public void readParams(InputSerializedData stream, boolean exception) {
            geo_point = TLGen_InputGeoPoint.TLdeserialize(stream, stream.readInt32(exception), exception);
            title = stream.readString(exception);
            address = stream.readString(exception);
            provider = stream.readString(exception);
            venue_id = stream.readString(exception);
            venue_type = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            geo_point.serializeToStream(stream);
            stream.writeString(title);
            stream.writeString(address);
            stream.writeString(provider);
            stream.writeString(venue_id);
            stream.writeString(venue_type);
        }
    }

    public static class TL_inputMediaGeoLive extends InputMedia {
        public static final int constructor = 0x971fa843;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            stopped = hasFlag(flags, FLAG_0);
            geo_point = TLGen_InputGeoPoint.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                heading = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                proximity_notification_radius = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, stopped);
            stream.writeInt32(flags);
            geo_point.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(heading);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(period);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(proximity_notification_radius);
            }
        }
    }

    public static class TL_inputMediaUploadedDocument extends InputMedia {
        public static final int constructor = 0x37c9330;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            nosound_video = hasFlag(flags, FLAG_3);
            force_file = hasFlag(flags, FLAG_4);
            spoiler = hasFlag(flags, FLAG_5);
            live_photo = hasFlag(flags, FLAG_8);
            file = TLGen_InputFile.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                thumb = TLGen_InputFile.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            mime_type = stream.readString(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_0)) {
                stickers = Vector.deserialize(stream, TLGen_InputDocument::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                video_cover = TLGen_InputPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                video_timestamp = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                ttl_seconds = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_3, nosound_video);
            flags = setFlag(flags, FLAG_4, force_file);
            flags = setFlag(flags, FLAG_5, spoiler);
            flags = setFlag(flags, FLAG_8, live_photo);
            stream.writeInt32(flags);
            file.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                thumb.serializeToStream(stream);
            }
            stream.writeString(mime_type);
            Vector.serialize(stream, attributes);
            if (hasFlag(flags, FLAG_0)) {
                Vector.serialize(stream, stickers);
            }
            if (hasFlag(flags, FLAG_6)) {
                video_cover.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeInt32(video_timestamp);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(ttl_seconds);
            }
        }
    }

    public static class TL_inputMediaPhotoExternal extends InputMedia {
        public static final int constructor = 0xe5bbfe1a;

        public String url;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            spoiler = hasFlag(flags, FLAG_1);
            url = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                ttl_seconds = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, spoiler);
            stream.writeInt32(flags);
            stream.writeString(url);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(ttl_seconds);
            }
        }
    }

    public static class TL_inputMediaWebPage extends InputMedia {
        public static final int constructor = 0xc21b8849;

        public String url;
        public boolean force_large_media;
        public boolean force_small_media;
        public boolean optional;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            force_large_media = hasFlag(flags, FLAG_0);
            force_small_media = hasFlag(flags, FLAG_1);
            optional = hasFlag(flags, FLAG_2);
            url = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, force_large_media);
            flags = setFlag(flags, FLAG_1, force_small_media);
            flags = setFlag(flags, FLAG_2, optional);
            stream.writeInt32(flags);
            stream.writeString(url);
        }
    }

    public static class TL_inputMediaPaidMedia extends InputMedia {
        public static final int constructor = 0xc4103386;

        public int flags;
        public long stars_amount;
        public ArrayList<InputMedia> extended_media = new ArrayList<>();
        public String payload;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            stars_amount = stream.readInt64(exception);
            extended_media = Vector.deserialize(stream, InputMedia::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_0)) {
                payload = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(stars_amount);
            Vector.serialize(stream, extended_media);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(payload);
            }
        }
    }
    
    public static class TL_inputMediaTodo extends InputMedia {
        public static final int constructor = 0x9fc55fde;

        public TLGen_TodoList todo;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            todo = TLGen_TodoList.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            todo.serializeToStream(stream);
        }
    }

    public static class TL_inputMediaWidget extends InputMedia {
        public static final int constructor = 0x44f6c04e;

        public boolean allow_queries;
        public boolean shared_widget;
        public int width;
        public int height;
        public String html;
        public String public_data;
        public String chat_data;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            allow_queries = hasFlag(flags, FLAG_0);
            shared_widget = hasFlag(flags, FLAG_1);
            width = stream.readInt32(exception);
            height = stream.readInt32(exception);
            html = stream.readString(exception);
            if (hasFlag(flags, FLAG_2)) {
                public_data = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                chat_data = stream.readString(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, allow_queries);
            flags = setFlag(flags, FLAG_1, shared_widget);
            flags = setFlag(flags, FLAG_2, public_data != null);
            flags = setFlag(flags, FLAG_3, chat_data != null);
            stream.writeInt32(flags);
            stream.writeInt32(width);
            stream.writeInt32(height);
            stream.writeString(html);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(public_data);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(chat_data);
            }
        }
    }

    public static class TL_inputMediaWidgetId extends InputMedia {
        public static final int constructor = 0x7c855cb5;

        public long widget_id;
        public String chat_data;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            widget_id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                chat_data = stream.readString(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, chat_data != null);
            stream.writeInt32(flags);
            stream.writeInt64(widget_id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(chat_data);
            }
        }
    }

    public static class TL_inputMediaPaidMedia_layer186 extends TL_inputMediaPaidMedia {
        public static final int constructor = 0xaa661fc3;

        public long stars_amount;
        public ArrayList<InputMedia> extended_media = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            stars_amount = stream.readInt64(exception);
            extended_media = Vector.deserialize(stream, InputMedia::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(stars_amount);
            Vector.serialize(stream, extended_media);
        }
    }

    public static class TL_inputMediaPhoto extends InputMedia {
        public static final int constructor = 0xE3AF4434;

        public TLGen_InputPhoto id;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            spoiler = hasFlag(flags, FLAG_1);
            live_photo = hasFlag(flags, FLAG_2);
            id = TLGen_InputPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                ttl_seconds = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                video = TLGen_InputDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, spoiler);
            flags = setFlag(flags, FLAG_2, video != null);
            stream.writeInt32(flags);
            id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(ttl_seconds);
            }
            if (hasFlag(flags, FLAG_2)) {
                video.serializeToStream(stream);
            }
        }
    }

    public static class TL_inputMediaPhoto_layer223 extends TL_inputMediaPhoto {
        public static final int constructor = 0xb3ba0635;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            spoiler = hasFlag(flags, FLAG_1);
            id = TLGen_InputPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                ttl_seconds = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, spoiler);
            stream.writeInt32(flags);
            id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(ttl_seconds);
            }
        }
    }

    public static class TL_stickerSetFullCovered_layer146 extends TLGen_StickerSetCovered_stickerSetFullCovered {
        public static final int constructor = 0x1aed5ee5;

        public void readParams(InputSerializedData stream, boolean exception) {
            set = StickerSet.TLdeserialize(stream, stream.readInt32(exception), exception);
            packs = Vector.deserialize(stream, TLGen_StickerPack::TLdeserialize, exception);
            documents = Vector.deserialize(stream, Document::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            set.serializeToStream(stream);
            Vector.serialize(stream, packs);
            Vector.serialize(stream, documents);
        }
    }

    public static class TL_inputStickerSetDice_layer111 extends TLGen_InputStickerSet_inputStickerSetDice {
        public static final int constructor = 0x79e21a53;

        public void readParams(InputSerializedData stream, boolean exception) {
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_userStatusHidden extends TLGen_UserStatus {
        public static final int constructor = 0xcf7d64b1;

        public void readParams(InputSerializedData stream, boolean exception) {

        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static abstract class DecryptedMessageAction extends TLObject {
        public int ttl_seconds;
        public int layer;
        public ArrayList<Long> random_ids = new ArrayList<>();
        public long exchange_id;
        public long key_fingerprint;
        public TLGen_SendMessageAction action;
        public byte[] g_b;
        public int start_seq_no;
        public int end_seq_no;
        public byte[] g_a;

        public static DecryptedMessageAction TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            DecryptedMessageAction result = null;
            switch (constructor) {
                case 0xa1733aec:
                    result = new TL_decryptedMessageActionSetMessageTTL();
                    break;
                case 0xf3048883:
                    result = new TL_decryptedMessageActionNotifyLayer();
                    break;
                case 0x65614304:
                    result = new TL_decryptedMessageActionDeleteMessages();
                    break;
                case 0xec2e0b9b:
                    result = new TL_decryptedMessageActionCommitKey();
                    break;
                case 0xdd05ec6b:
                    result = new TL_decryptedMessageActionAbortKey();
                    break;
                case 0x6719e45c:
                    result = new TL_decryptedMessageActionFlushHistory();
                    break;
                case 0xccb27641:
                    result = new TL_decryptedMessageActionTyping();
                    break;
                case 0x6fe1735b:
                    result = new TL_decryptedMessageActionAcceptKey();
                    break;
                case 0xc4f40be:
                    result = new TL_decryptedMessageActionReadMessages();
                    break;
                case 0x511110b0:
                    result = new TL_decryptedMessageActionResend();
                    break;
                case 0xf3c9611b:
                    result = new TL_decryptedMessageActionRequestKey();
                    break;
                case 0x8ac1f475:
                    result = new TL_decryptedMessageActionScreenshotMessages();
                    break;
                case 0xa82fdd63:
                    result = new TL_decryptedMessageActionNoop();
                    break;
            }
            return TLdeserialize(DecryptedMessageAction.class, result, stream, constructor, exception);
        }
    }

    public static class TL_decryptedMessageActionSetMessageTTL extends DecryptedMessageAction {
        public static final int constructor = 0xa1733aec;

        public void readParams(InputSerializedData stream, boolean exception) {
            ttl_seconds = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(ttl_seconds);
        }
    }

    public static class TL_decryptedMessageActionNotifyLayer extends DecryptedMessageAction {
        public static final int constructor = 0xf3048883;

        public void readParams(InputSerializedData stream, boolean exception) {
            layer = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(layer);
        }
    }

    public static class TL_decryptedMessageActionDeleteMessages extends DecryptedMessageAction {
        public static final int constructor = 0x65614304;

        public void readParams(InputSerializedData stream, boolean exception) {
            random_ids = Vector.deserializeLong(stream, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            Vector.serializeLong(stream, random_ids);
        }
    }

    public static class TL_decryptedMessageActionCommitKey extends DecryptedMessageAction {
        public static final int constructor = 0xec2e0b9b;

        public void readParams(InputSerializedData stream, boolean exception) {
            exchange_id = stream.readInt64(exception);
            key_fingerprint = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(exchange_id);
            stream.writeInt64(key_fingerprint);
        }
    }

    public static class TL_decryptedMessageActionAbortKey extends DecryptedMessageAction {
        public static final int constructor = 0xdd05ec6b;

        public void readParams(InputSerializedData stream, boolean exception) {
            exchange_id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(exchange_id);
        }
    }

    public static class TL_decryptedMessageActionFlushHistory extends DecryptedMessageAction {
        public static final int constructor = 0x6719e45c;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_decryptedMessageActionTyping extends DecryptedMessageAction {
        public static final int constructor = 0xccb27641;

        public void readParams(InputSerializedData stream, boolean exception) {
            action = TLGen_SendMessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            action.serializeToStream(stream);
        }
    }

    public static class TL_decryptedMessageActionAcceptKey extends DecryptedMessageAction {
        public static final int constructor = 0x6fe1735b;

        public void readParams(InputSerializedData stream, boolean exception) {
            exchange_id = stream.readInt64(exception);
            g_b = stream.readByteArray(exception);
            key_fingerprint = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(exchange_id);
            stream.writeByteArray(g_b);
            stream.writeInt64(key_fingerprint);
        }
    }

    public static class TL_decryptedMessageActionReadMessages extends DecryptedMessageAction {
        public static final int constructor = 0xc4f40be;

        public void readParams(InputSerializedData stream, boolean exception) {
            random_ids = Vector.deserializeLong(stream, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            Vector.serializeLong(stream, random_ids);
        }
    }

    public static class TL_decryptedMessageActionResend extends DecryptedMessageAction {
        public static final int constructor = 0x511110b0;

        public void readParams(InputSerializedData stream, boolean exception) {
            start_seq_no = stream.readInt32(exception);
            end_seq_no = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(start_seq_no);
            stream.writeInt32(end_seq_no);
        }
    }

    public static class TL_decryptedMessageActionRequestKey extends DecryptedMessageAction {
        public static final int constructor = 0xf3c9611b;

        public void readParams(InputSerializedData stream, boolean exception) {
            exchange_id = stream.readInt64(exception);
            g_a = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(exchange_id);
            stream.writeByteArray(g_a);
        }
    }

    public static class TL_decryptedMessageActionScreenshotMessages extends DecryptedMessageAction {
        public static final int constructor = 0x8ac1f475;

        public void readParams(InputSerializedData stream, boolean exception) {
            random_ids = Vector.deserializeLong(stream, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            Vector.serializeLong(stream, random_ids);
        }
    }

    public static class TL_decryptedMessageActionNoop extends DecryptedMessageAction {
        public static final int constructor = 0xa82fdd63;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static abstract class UserProfilePhoto extends TLObject {

        public int flags;
        public boolean has_video;
        public long photo_id;
        public FileLocation photo_small;
        public FileLocation photo_big;
        public byte[] stripped_thumb;
        public int dc_id;
        public boolean personal;
        public BitmapDrawable strippedBitmap;

        public static UserProfilePhoto TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            UserProfilePhoto result = null;
            switch (constructor) {
                case 0x69d3ab26:
                    result = new TL_userProfilePhoto_layer126();
                    break;
                case 0xecd75d8c:
                    result = new TL_userProfilePhoto_layer115();
                    break;
                case 0x4f11bae1:
                    result = new TL_userProfilePhotoEmpty();
                    break;
                case 0xd559d8c8:
                    result = new TL_userProfilePhoto_layer97();
                    break;
                case 0x990d1493:
                    result = new TL_userProfilePhoto_old();
                    break;
                case 0xcc656077:
                    result = new TL_userProfilePhoto_layer127();
                    break;
                case 0x82d1f706:
                    result = new TL_userProfilePhoto();
                    break;
            }
            return TLdeserialize(UserProfilePhoto.class, result, stream, constructor, exception);
        }
    }

    public static class TL_userProfilePhoto_layer126 extends TL_userProfilePhoto {
        public static final int constructor = 0x69d3ab26;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            has_video = hasFlag(flags, FLAG_0);
            photo_id = stream.readInt64(exception);
            photo_small = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            photo_big = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, has_video);
            stream.writeInt32(flags);
            stream.writeInt64(photo_id);
            photo_small.serializeToStream(stream);
            photo_big.serializeToStream(stream);
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_userProfilePhoto_layer127 extends TL_userProfilePhoto {
        public static final int constructor = 0xcc656077;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            has_video = hasFlag(flags, FLAG_0);
            photo_id = stream.readInt64(exception);
            photo_small = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            photo_big = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_1)) {
                stripped_thumb = stream.readByteArray(exception);
                try {
                    strippedBitmap = new BitmapDrawable(ImageLoader.getStrippedPhotoBitmap(stripped_thumb, "b"));
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, has_video);
            stream.writeInt32(flags);
            stream.writeInt64(photo_id);
            photo_small.serializeToStream(stream);
            photo_big.serializeToStream(stream);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeByteArray(stripped_thumb);
            }
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_userProfilePhoto_layer115 extends TL_userProfilePhoto {
        public static final int constructor = 0xecd75d8c;

        public void readParams(InputSerializedData stream, boolean exception) {
            photo_id = stream.readInt64(exception);
            photo_small = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            photo_big = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(photo_id);
            photo_small.serializeToStream(stream);
            photo_big.serializeToStream(stream);
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_userProfilePhotoEmpty extends UserProfilePhoto {
        public static final int constructor = 0x4f11bae1;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_userProfilePhoto_layer97 extends TL_userProfilePhoto {
        public static final int constructor = 0xd559d8c8;

        public void readParams(InputSerializedData stream, boolean exception) {
            photo_id = stream.readInt64(exception);
            photo_small = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            photo_big = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(photo_id);
            photo_small.serializeToStream(stream);
            photo_big.serializeToStream(stream);
        }
    }

    public static class TL_userProfilePhoto_old extends TL_userProfilePhoto {
        public static final int constructor = 0x990d1493;

        public void readParams(InputSerializedData stream, boolean exception) {
            photo_small = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            photo_big = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            photo_small.serializeToStream(stream);
            photo_big.serializeToStream(stream);
        }
    }

    public static class TL_userProfilePhoto extends UserProfilePhoto {
        public static final int constructor = 0x82d1f706;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            has_video = hasFlag(flags, FLAG_0);
            personal = hasFlag(flags, FLAG_2);
            photo_id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_1)) {
                stripped_thumb = stream.readByteArray(exception);
            }
            dc_id = stream.readInt32(exception);
            photo_small = new TL_fileLocationToBeDeprecated();
            photo_small.volume_id = -photo_id;
            photo_small.local_id = 'a';
            photo_big = new TL_fileLocationToBeDeprecated();
            photo_big.volume_id = -photo_id;
            photo_big.local_id = 'c';

            if (stripped_thumb != null) {
                try {
                    strippedBitmap = new BitmapDrawable(ImageLoader.getStrippedPhotoBitmap(stripped_thumb, "b"));
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, has_video);
            flags = setFlag(flags, FLAG_2, personal);
            stream.writeInt32(flags);
            stream.writeInt64(photo_id);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeByteArray(stripped_thumb);
            }
            stream.writeInt32(dc_id);
        }
    }

    public static abstract class MessageEntity extends TLObject implements TLJsonBuilder.Serializable, TLJsonParser.Deserializable {
        public int flags;
        public boolean collapsed;
        public int offset;
        public int length;
        public String url;
        public String language;

        public static MessageEntity TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(MessageEntity.class, fromConstructor(constructor), stream, constructor, exception);
        }

        private static MessageEntity fromConstructor(int constructor) {
            switch (constructor) {
                case 0x76a6d327:
                    return new TL_messageEntityTextUrl();
                case 0x6cef8ac7:
                    return new TL_messageEntityBotCommand();
                case 0x64e475c2:
                    return new TL_messageEntityEmail();
                case 0x73924be0:
                    return new TL_messageEntityPre();
                case 0xbb92ba95:
                    return new TL_messageEntityUnknown();
                case 0x6ed02538:
                    return new TL_messageEntityUrl();
                case 0x826f8b60:
                    return new TL_messageEntityItalic();
                case 0xfa04579d:
                    return new TL_messageEntityMention();
                case 0x32ca960f:
                    return new TL_messageEntitySpoiler();
                case 0x352dca58:
                    return new TL_messageEntityMentionName_layer131();
                case 0x208e68c9:
                    return new TL_inputMessageEntityMentionName();
                case 0x4c4e743f:
                    return new TL_messageEntityCashtag();
                case 0xbd610bc9:
                    return new TL_messageEntityBold();
                case 0x6f635b0d:
                    return new TL_messageEntityHashtag();
                case 0x28a20571:
                    return new TL_messageEntityCode();
                case 0xbf0693d4:
                    return new TL_messageEntityStrike();
                case TL_messageEntityBlockquote.constructor:
                    return new TL_messageEntityBlockquote();
                case TL_messageEntityBlockquote_layer180.constructor:
                    return new TL_messageEntityBlockquote_layer180();
                case TL_messageEntityUnderline.constructor:
                    return new TL_messageEntityUnderline();
                case TL_messageEntityBankCard.constructor:
                    return new TL_messageEntityBankCard();
                case TL_messageEntityPhone.constructor:
                    return new TL_messageEntityPhone();
                case TL_messageEntityMentionName.constructor:
                    return new TL_messageEntityMentionName();
                case TL_messageEntityCustomEmoji.constructor:
                    return new TL_messageEntityCustomEmoji();
                case TL_messageEntityFormattedDate.constructor:
                    return new TL_messageEntityFormattedDate();
                case TL_messageEntityDiffInsert.constructor:
                    return new TL_messageEntityDiffInsert();
                case TL_messageEntityDiffReplace.constructor:
                    return new TL_messageEntityDiffReplace();
                case TL_messageEntityDiffDelete.constructor:
                    return new TL_messageEntityDiffDelete();
                case TL_messageEntityTonAddress.constructor:
                    return new TL_messageEntityTonAddress();
            }
            return null;
        }

        private static MessageEntity fromJsonConstructor(TLJsonParser parser) {
            final String constructor = parser.readString("_");
            switch (constructor) {
                case TL_messageEntityBold.constructorName:             return new TL_messageEntityBold();
                case TL_messageEntityItalic.constructorName:           return new TL_messageEntityItalic();
                case TL_messageEntityStrike.constructorName:           return new TL_messageEntityStrike();
                case TL_messageEntityUnderline.constructorName:        return new TL_messageEntityUnderline();
                case TL_messageEntityUrl.constructorName:              return new TL_messageEntityUrl();
                case TL_messageEntityTextUrl.constructorName:          return new TL_messageEntityTextUrl();
                case TL_messageEntityCustomEmoji.constructorName:      return new TL_messageEntityCustomEmoji();
                case TL_messageEntityPre.constructorName:              return new TL_messageEntityPre();
                case TL_messageEntityEmail.constructorName:            return new TL_messageEntityEmail();
                case TL_messageEntitySpoiler.constructorName:          return new TL_messageEntitySpoiler();
                case TL_messageEntityPhone.constructorName:            return new TL_messageEntityPhone();
                case TL_messageEntityHashtag.constructorName:          return new TL_messageEntityHashtag();
                case TL_messageEntityMention.constructorName:          return new TL_messageEntityMention();
                case TL_messageEntityMentionName.constructorName:      return new TL_messageEntityMentionName();
                case TL_messageEntityBotCommand.constructorName:       return new TL_messageEntityBotCommand();
                case TL_messageEntityUnknown.constructorName:          return new TL_messageEntityUnknown();
                case TL_messageEntityCashtag.constructorName:          return new TL_messageEntityCashtag();
                case TL_messageEntityCode.constructorName:             return new TL_messageEntityCode();
                case TL_messageEntityBlockquote.constructorName:       return new TL_messageEntityBlockquote();
                case TL_messageEntityBankCard.constructorName:         return new TL_messageEntityBankCard();
                case TL_messageEntityTonAddress.constructorName:       return new TL_messageEntityTonAddress();
                case TL_inputMessageEntityMentionName.constructorName: return new TL_inputMessageEntityMentionName();
                case TL_messageEntityFormattedDate.constructorName:    return new TL_messageEntityFormattedDate();
                case TL_messageEntityDiffInsert.constructorName:       return new TL_messageEntityDiffInsert();
                case TL_messageEntityDiffReplace.constructorName:      return new TL_messageEntityDiffReplace();
                case TL_messageEntityDiffDelete.constructorName:       return new TL_messageEntityDiffDelete();
            }
            return null;
        }

        public static MessageEntity TLJsonDeserialize(TLJsonParser parser) {
            final MessageEntity result = fromJsonConstructor(parser);
            if (result != null) {
                try {
                    result.deserializeFromJson(parser);
                    return result;
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }

            return null;
        }

        @Override
        public int hashCode() {
            return Objects.hash(flags, collapsed, offset, length, url, language);
        }
    }

    public static class TL_messageEntityTextUrl extends MessageEntity {
        public static final int constructor = 0x76a6d327;
        public static final String constructorName = "messageEntityTextUrl";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
            url = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
            stream.writeString(url);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
            builder.writeString("url", url);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
            url = parser.readString("url", "");
        }
    }

    public static class TL_messageEntityBotCommand extends MessageEntity {
        public static final int constructor = 0x6cef8ac7;
        public static final String constructorName = "messageEntityBotCommand";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityEmail extends MessageEntity {
        public static final int constructor = 0x64e475c2;
        public static final String constructorName = "messageEntityEmail";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityPre extends MessageEntity {
        public static final int constructor = 0x73924be0;
        public static final String constructorName = "messageEntityPre";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
            language = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
            stream.writeString(language);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
            builder.writeString("language", language);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
            language = parser.readString("language", null);
        }
    }

    public static class TL_messageEntityUnknown extends MessageEntity {
        public static final int constructor = 0xbb92ba95;
        public static final String constructorName = "messageEntityUnknown";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityUrl extends MessageEntity {
        public static final int constructor = 0x6ed02538;
        public static final String constructorName = "messageEntityUrl";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }


        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityItalic extends MessageEntity {
        public static final int constructor = 0x826f8b60;
        public static final String constructorName = "messageEntityItalic";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityMention extends MessageEntity {
        public static final int constructor = 0xfa04579d;
        public static final String constructorName = "messageEntityMention";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntitySpoiler extends MessageEntity {
        public static final int constructor = 0x32ca960f;
        public static final String constructorName = "messageEntitySpoiler";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityMentionName_layer131 extends TL_messageEntityMentionName {
        public static final int constructor = 0x352dca58;

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
            user_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
            stream.writeInt32((int) user_id);
        }
    }

    public static class TL_inputMessageEntityMentionName extends MessageEntity {
        public static final int constructor = 0x208e68c9;
        public static final String constructorName = "inputMessageEntityMentionName";

        public TLGen_InputUser user_id;

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
            user_id = TLGen_InputUser.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
            user_id.serializeToStream(stream);
        }

        /// It's okay to throw an exception because the json builder expects it.
        @Override public void serializeToJson(TLJsonBuilder builder) {
            throw new RuntimeException("NotImplementedError");
        }

        /// It's okay to throw an exception because the json parser expects it.
        @Override public void deserializeFromJson(TLJsonParser parser) {
            throw new RuntimeException("NotImplementedError");
        }
    }

    public static class TL_messageEntityCashtag extends MessageEntity {
        public static final int constructor = 0x4c4e743f;
        public static final String constructorName = "messageEntityCashtag";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityBold extends MessageEntity implements TLJsonBuilder.Serializable, TLJsonParser.Deserializable {
        public static final int constructor = 0xbd610bc9;
        public static final String constructorName = "messageEntityBold";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityHashtag extends MessageEntity {
        public static final int constructor = 0x6f635b0d;
        public static final String constructorName = "messageEntityHashtag";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityCode extends MessageEntity {
        public static final int constructor = 0x28a20571;
        public static final String constructorName = "messageEntityCode";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityStrike extends MessageEntity implements TLJsonBuilder.Serializable, TLJsonParser.Deserializable {
        public static final String constructorName = "messageEntityStrike";
        public static final int constructor = 0xbf0693d4;

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityBlockquote extends MessageEntity {
        public static final int constructor = 0xf1ccaaac;
        public static final String constructorName = "messageEntityBlockquote";

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            collapsed = hasFlag(flags, FLAG_0);
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, collapsed);
            stream.writeInt32(flags);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
            builder.writeBoolean("collapsed", collapsed);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
            collapsed = parser.readBoolean("collapsed", false);
            flags = setFlag(flags, FLAG_0, collapsed);
        }
    }

    public static class TL_messageEntityBlockquote_layer180 extends TL_messageEntityBlockquote {
        public static final int constructor = 0x20df5d0;

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }
    }

    public static class TL_messageEntityUnderline extends MessageEntity implements TLJsonBuilder.Serializable, TLJsonParser.Deserializable {
        public static final int constructor = 0x9c4e7e8b;
        public static final String constructorName = "messageEntityUnderline";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityBankCard extends MessageEntity {
        public static final int constructor = 0x761e6af4;
        public static final String constructorName = "messageEntityBankCard";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityTonAddress extends MessageEntity {
        public static final int constructor = 0xfdabbfcd;
        public static final String constructorName = "messageEntityTonAddress";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityPhone extends MessageEntity {
        public static final int constructor = 0x9b69e34b;
        public static final String constructorName = "messageEntityPhone";

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityMentionName extends MessageEntity {
        public static final int constructor = 0xdc7b1140;
        public static final String constructorName = "messageEntityMentionName";

        public long user_id;

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
            user_id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
            stream.writeInt64(user_id);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
            builder.writeInt64("user_id", user_id);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
            user_id = parser.readInt64("user_id", 0);
        }

        @Override
        public int hashCode() {
            return Objects.hash(super.hashCode(), user_id);
        }
    }

    public static abstract class Photo extends TLObject {

        public int flags;
        public boolean has_stickers;
        public long id;
        public long access_hash;
        public byte[] file_reference;
        public int date;
        public ArrayList<PhotoSize> sizes = new ArrayList<>();
        public ArrayList<VideoSize> video_sizes = new ArrayList<>();
        public int dc_id;
        public long user_id;
        public TLGen_GeoPoint geo;
        public String caption;

        public static Photo TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            Photo result = null;
            switch (constructor) {
                case 0x9c477dd8:
                    result = new TL_photo_layer97();
                    break;
                case 0xcded42fe:
                    result = new TL_photo_layer55();
                    break;
                case 0xc3838076:
                    result = new TL_photo_old2();
                    break;
                case 0x2331b22d:
                    result = new TL_photoEmpty();
                    break;
                case 0x22b56751:
                    result = new TL_photo_old();
                    break;
                case 0xd07504a5:
                    result = new TL_photo_layer115();
                    break;
                case 0xfb197a65:
                    result = new TL_photo();
                    break;
                case 0x9288dd29:
                    result = new TL_photo_layer82();
                    break;
            }
            return TLdeserialize(Photo.class, result, stream, constructor, exception);
        }
    }

    public static class TL_photo_layer97 extends TL_photo {
        public static final int constructor = 0x9c477dd8;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            has_stickers = hasFlag(flags, FLAG_0);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            file_reference = stream.readByteArray(exception);
            date = stream.readInt32(exception);
            sizes = Vector.deserialize(stream, PhotoSize::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, has_stickers);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeByteArray(file_reference);
            stream.writeInt32(date);
            Vector.serialize(stream, sizes);
        }
    }

    public static class TL_photo_layer55 extends TL_photo {
        public static final int constructor = 0xcded42fe;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            sizes = Vector.deserialize(stream, PhotoSize::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            Vector.serialize(stream, sizes);
        }
    }

    public static class TL_photo_old2 extends TL_photo {
        public static final int constructor = 0xc3838076;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            geo = TLGen_GeoPoint.TLdeserialize(stream, stream.readInt32(exception), exception);
            sizes = Vector.deserialize(stream, PhotoSize::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32((int) user_id);
            stream.writeInt32(date);
            geo.serializeToStream(stream);
            Vector.serialize(stream, sizes);
        }
    }

    public static class TL_photoEmpty extends Photo {
        public static final int constructor = 0x2331b22d;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
        }
    }

    public static class TL_photo_old extends TL_photo {
        public static final int constructor = 0x22b56751;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            caption = stream.readString(exception);
            geo = TLGen_GeoPoint.TLdeserialize(stream, stream.readInt32(exception), exception);
            sizes = Vector.deserialize(stream, PhotoSize::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32((int) user_id);
            stream.writeInt32(date);
            stream.writeString(caption);
            geo.serializeToStream(stream);
            Vector.serialize(stream, sizes);
        }
    }

    public static class TL_photo_layer115 extends TL_photo {
        public static final int constructor = 0xd07504a5;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            has_stickers = hasFlag(flags, FLAG_0);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            file_reference = stream.readByteArray(exception);
            date = stream.readInt32(exception);
            sizes = Vector.deserialize(stream, PhotoSize::TLdeserialize, exception);
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, has_stickers);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeByteArray(file_reference);
            stream.writeInt32(date);
            Vector.serialize(stream, sizes);
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_photo extends Photo {
        public static final int constructor = 0xfb197a65;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            has_stickers = hasFlag(flags, FLAG_0);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            file_reference = stream.readByteArray(exception);
            date = stream.readInt32(exception);
            sizes = Vector.deserialize(stream, (s, c, e) -> PhotoSize.TLdeserialize(id, 0, 0, s, c, e), exception);
            if (hasFlag(flags, FLAG_1)) {
                video_sizes = Vector.deserialize(stream, (s, c, e) -> VideoSize.TLdeserialize(id, 0, s, c, e), exception);
            }
            dc_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, has_stickers);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeByteArray(file_reference);
            stream.writeInt32(date);
            Vector.serialize(stream, sizes);
            if (hasFlag(flags, FLAG_1)) {
                Vector.serialize(stream, video_sizes);
            }
            stream.writeInt32(dc_id);
        }
    }

    public static class TL_photo_layer82 extends TL_photo {
        public static final int constructor = 0x9288dd29;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            has_stickers = hasFlag(flags, FLAG_0);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            sizes = Vector.deserialize(stream, PhotoSize::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, has_stickers);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            Vector.serialize(stream, sizes);
        }
    }

    public static class TL_encryptedChatRequested_layer131 extends TL_encryptedChatRequested {
        public static final int constructor = 0x62718a82;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                folder_id = stream.readInt32(exception);
            }
            id = stream.readInt32(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            admin_id = stream.readInt32(exception);
            participant_id = stream.readInt32(exception);
            g_a = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(folder_id);
            }
            stream.writeInt32(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeInt32((int) admin_id);
            stream.writeInt32((int) participant_id);
            stream.writeByteArray(g_a);
        }
    }

    public static class TL_encryptedChatRequested_old extends TL_encryptedChatRequested {
        public static final int constructor = 0xfda9a7b7;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            admin_id = stream.readInt32(exception);
            participant_id = stream.readInt32(exception);
            g_a = stream.readByteArray(exception);
            nonce = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeInt32((int) admin_id);
            stream.writeInt32((int) participant_id);
            stream.writeByteArray(g_a);
            stream.writeByteArray(nonce);
        }
    }

    public static class TL_encryptedChatRequested_layer115 extends EncryptedChat {
        public static final int constructor = 0xc878527e;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            admin_id = stream.readInt32(exception);
            participant_id = stream.readInt32(exception);
            g_a = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeInt32((int) admin_id);
            stream.writeInt32((int) participant_id);
            stream.writeByteArray(g_a);
        }
    }

    public static class TL_encryptedChat_layer131 extends TL_encryptedChat {
        public static final int constructor = 0xfa56ce36;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            admin_id = stream.readInt32(exception);
            participant_id = stream.readInt32(exception);
            g_a_or_b = stream.readByteArray(exception);
            key_fingerprint = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeInt32((int) admin_id);
            stream.writeInt32((int) participant_id);
            stream.writeByteArray(g_a_or_b);
            stream.writeInt64(key_fingerprint);
        }
    }

    public static class TL_encryptedChat_old extends TL_encryptedChat {
        public static final int constructor = 0x6601d14f;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            admin_id = stream.readInt32(exception);
            participant_id = stream.readInt32(exception);
            g_a_or_b = stream.readByteArray(exception);
            nonce = stream.readByteArray(exception);
            key_fingerprint = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeInt32((int) admin_id);
            stream.writeInt32((int) participant_id);
            stream.writeByteArray(g_a_or_b);
            stream.writeByteArray(nonce);
            stream.writeInt64(key_fingerprint);
        }
    }

    public static class TL_encryptedChatEmpty extends EncryptedChat {
        public static final int constructor = 0xab7ec0a0;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
        }
    }

    public static class TL_encryptedChatWaiting_layer131 extends TL_encryptedChatWaiting {
        public static final int constructor = 0x3bf703dc;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            admin_id = stream.readInt32(exception);
            participant_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeInt32((int) admin_id);
            stream.writeInt32((int) participant_id);
        }
    }

    public static class TL_encryptedChatDiscarded_layer122 extends TL_encryptedChatDiscarded {
        public static final int constructor = 0x13d6dd27;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
        }
    }

    public static class TL_encryptedChatDiscarded extends EncryptedChat {
        public static final int constructor = 0x1e1c7c45;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            history_deleted = hasFlag(flags, FLAG_0);
            id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, history_deleted);
            stream.writeInt32(flags);
            stream.writeInt32(id);
        }
    }

    public static class TL_encryptedChat extends EncryptedChat {
        public static final int constructor = 0x61f0d4c7;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            admin_id = stream.readInt64(exception);
            participant_id = stream.readInt64(exception);
            g_a_or_b = stream.readByteArray(exception);
            key_fingerprint = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeInt64(admin_id);
            stream.writeInt64(participant_id);
            stream.writeByteArray(g_a_or_b);
            stream.writeInt64(key_fingerprint);
        }
    }

    public static class TL_encryptedChatRequested extends EncryptedChat {
        public static final int constructor = 0x48f1d94c;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                folder_id = stream.readInt32(exception);
            }
            id = stream.readInt32(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            admin_id = stream.readInt64(exception);
            participant_id = stream.readInt64(exception);
            g_a = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(folder_id);
            }
            stream.writeInt32(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeInt64(admin_id);
            stream.writeInt64(participant_id);
            stream.writeByteArray(g_a);
        }
    }

    public static class TL_encryptedChatWaiting extends EncryptedChat {
        public static final int constructor = 0x66b25953;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            admin_id = stream.readInt64(exception);
            participant_id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeInt64(admin_id);
            stream.writeInt64(participant_id);
        }
    }

    public static class TL_poll_layer223 extends TLGen_Poll_poll {
        public static final int constructor = 0x58747131;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            flags = stream.readInt32(exception);
            closed = hasFlag(flags, FLAG_0);
            public_voters = hasFlag(flags, FLAG_1);
            multiple_choice = hasFlag(flags, FLAG_2);
            open_answers = hasFlag(flags, FLAG_6);
            revoting_disabled = hasFlag(flags, FLAG_7);
            shuffle_answers = hasFlag(flags, FLAG_8);
            hide_results_until_close = hasFlag(flags, FLAG_9);
            quiz = hasFlag(flags, FLAG_3);
            question = TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
            answers = Vector.deserialize(stream, PollAnswer::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                close_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                close_date = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            flags = setFlag(flags, FLAG_0, closed);
            flags = setFlag(flags, FLAG_1, public_voters);
            flags = setFlag(flags, FLAG_2, multiple_choice);
            flags = setFlag(flags, FLAG_3, quiz);
            flags = setFlag(flags, FLAG_6, open_answers);
            flags = setFlag(flags, FLAG_7, revoting_disabled);
            flags = setFlag(flags, FLAG_8, shuffle_answers);
            flags = setFlag(flags, FLAG_9, hide_results_until_close);
            stream.writeInt32(flags);
            question.serializeToStream(stream);
            Vector.serialize(stream, answers);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(close_period);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(close_date);
            }
        }
    }

    public static class TL_poll_layer178 extends TLGen_Poll_poll {
        public static final int constructor = 0x86e18161;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            flags = stream.readInt32(exception);
            closed = hasFlag(flags, FLAG_0);
            public_voters = hasFlag(flags, FLAG_1);
            multiple_choice = hasFlag(flags, FLAG_2);
            quiz = hasFlag(flags, FLAG_3);
            question = new TL_textWithEntities();
            question.text = stream.readString(exception);
            answers = Vector.deserialize(stream, PollAnswer::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                close_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                close_date = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            flags = setFlag(flags, FLAG_0, closed);
            flags = setFlag(flags, FLAG_1, public_voters);
            flags = setFlag(flags, FLAG_2, multiple_choice);
            flags = setFlag(flags, FLAG_3, quiz);
            stream.writeInt32(flags);
            stream.writeString(question == null ? "" : question.text);
            Vector.serialize(stream, answers);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(close_period);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(close_date);
            }
        }
    }

    public static class TL_poll_toDelete extends TLGen_Poll_poll {
        public static final int constructor = 0xaf746786;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            flags = stream.readInt32(exception);
            closed = hasFlag(flags, FLAG_0);
            public_voters = hasFlag(flags, FLAG_1);
            multiple_choice = hasFlag(flags, FLAG_2);
            quiz = hasFlag(flags, FLAG_3);
            question = new TL_textWithEntities();
            question.text = stream.readString(exception);
            answers = Vector.deserialize(stream, PollAnswer::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_4)) {
                close_date = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            flags = setFlag(flags, FLAG_0, closed);
            flags = setFlag(flags, FLAG_1, public_voters);
            flags = setFlag(flags, FLAG_2, multiple_choice);
            flags = setFlag(flags, FLAG_3, quiz);
            stream.writeInt32(flags);
            stream.writeString(question == null ? "" : question.text);
            Vector.serialize(stream, answers);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(close_date);
            }
        }
    }

    public static class TL_poll_layer111 extends TLGen_Poll_poll {
        public static final int constructor = 0xd5529d06;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            flags = stream.readInt32(exception);
            closed = hasFlag(flags, FLAG_0);
            public_voters = hasFlag(flags, FLAG_1);
            multiple_choice = hasFlag(flags, FLAG_2);
            quiz = hasFlag(flags, FLAG_3);
            question = new TL_textWithEntities();
            question.text = stream.readString(exception);
            answers = Vector.deserialize(stream, PollAnswer::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            flags = setFlag(flags, FLAG_0, closed);
            flags = setFlag(flags, FLAG_1, public_voters);
            flags = setFlag(flags, FLAG_2, multiple_choice);
            flags = setFlag(flags, FLAG_3, quiz);
            stream.writeInt32(flags);
            stream.writeString(question == null ? "" : question.text);
            Vector.serialize(stream, answers);
        }
    }

    public static class TL_messages_botResults_layer71 extends TLGen_messages_BotResults_botResults {
        public static final int constructor = 0xccd3563d;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            gallery = hasFlag(flags, FLAG_0);
            query_id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_1)) {
                next_offset = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                switch_pm = TLGen_InlineBotSwitchPM.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            results = Vector.deserialize(stream, TLGen_BotInlineResult::TLdeserialize, exception);
            cache_time = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, gallery);
            stream.writeInt32(flags);
            stream.writeInt64(query_id);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(next_offset);
            }
            if (hasFlag(flags, FLAG_2)) {
                switch_pm.serializeToStream(stream);
            }
            Vector.serialize(stream, results);
            stream.writeInt32(cache_time);
        }
    }

    public static abstract class Theme extends TLObject {

        public static TL_theme TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            TL_theme result = null;
            switch (constructor) {
                case 0x28f1114:
                    result = new TL_theme_layer131();
                    break;
                case 0xf7d90ce0:
                    result = new TL_theme_layer106();
                    break;
                case 0x483d270c:
                    result = new TL_themeDocumentNotModified_layer106();
                    break;
                case 0xa00e67d6:
                    result = new TL_theme();
                    break;
                case 0xe802b8dc:
                    result = new TL_theme_layer133();
                    break;
            }
            return TLdeserialize(TL_theme.class, result, stream, constructor, exception);
        }
    }

    public static class TL_theme_layer133 extends TL_theme {
        public static final int constructor = 0xe802b8dc;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            isDefault = hasFlag(flags, FLAG_1);
            for_chat = hasFlag(flags, FLAG_5);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            slug = stream.readString(exception);
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_2)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                TLGen_ThemeSettings settings = TLGen_ThemeSettings.TLdeserialize(stream, stream.readInt32(exception), exception);
                this.settings.add(settings);
            }
            if (hasFlag(flags, FLAG_4)) {
                installs_count = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, isDefault);
            flags = setFlag(flags, FLAG_5, for_chat);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(slug);
            stream.writeString(title);
            if (hasFlag(flags, FLAG_2)) {
                document.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_3)) {
                settings.get(0).serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(installs_count);
            }
        }
    }

    public static class TL_theme extends Theme {
        public static final int constructor = 0xa00e67d6;

        public int flags;
        public boolean creator;
        public boolean isDefault;
        public boolean for_chat;
        public long id;
        public long access_hash;
        public String slug;
        public String title;
        public Document document;
        public ArrayList<TLGen_ThemeSettings> settings = new ArrayList<>();
        public String emoticon;
        public int installs_count;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            isDefault = hasFlag(flags, FLAG_1);
            for_chat = hasFlag(flags, FLAG_5);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            slug = stream.readString(exception);
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_2)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                settings = Vector.deserialize(stream, TLGen_ThemeSettings::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                emoticon = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                installs_count = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, isDefault);
            flags = setFlag(flags, FLAG_5, for_chat);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(slug);
            stream.writeString(title);
            if (hasFlag(flags, FLAG_2)) {
                document.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_3)) {
                Vector.serialize(stream, settings);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(emoticon);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(installs_count);
            }
        }
    }

    public static class TL_theme_layer131 extends TL_theme {
        public static final int constructor = 0x28f1114;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            isDefault = hasFlag(flags, FLAG_1);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            slug = stream.readString(exception);
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_2)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                settings.add(TLGen_ThemeSettings.TLdeserialize(stream, stream.readInt32(exception), exception));
            }
            installs_count = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, isDefault);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(slug);
            stream.writeString(title);
            if (hasFlag(flags, FLAG_2)) {
                document.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_3)) {
                settings.get(0).serializeToStream(stream);
            }
            stream.writeInt32(installs_count);
        }
    }

    public static class TL_theme_layer106 extends TL_theme {
        public static final int constructor = 0xf7d90ce0;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            isDefault = hasFlag(flags, FLAG_1);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            slug = stream.readString(exception);
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_2)) {
                document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            installs_count = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, isDefault);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(slug);
            stream.writeString(title);
            if (hasFlag(flags, FLAG_2)) {
                document.serializeToStream(stream);
            }
            stream.writeInt32(installs_count);
        }
    }

    public static class TL_themeDocumentNotModified_layer106 extends TL_theme {
        public static final int constructor = 0x483d270c;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_webDocument_layer81 extends TLGen_WebDocument_webDocument {
        public static final int constructor = 0xc61acbd8;

        public void readParams(InputSerializedData stream, boolean exception) {
            url = stream.readString(exception);
            access_hash = stream.readInt64(exception);
            size = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
            stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(url);
            stream.writeInt64(access_hash);
            stream.writeInt32(size);
            stream.writeString(mime_type);
            Vector.serialize(stream, attributes);
            stream.writeInt32(0);
        }
    }

    public static class TL_help_promoData_layer202 extends TLGen_help_PromoData_promoData {
        public static final int constructor = 0x8c39793f;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            proxy = hasFlag(flags, FLAG_0);
            expires = stream.readInt32(exception);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            chats = Vector.deserialize(stream, TLGen_Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_1)) {
                psa_type = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                psa_message = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, proxy);
            stream.writeInt32(flags);
            stream.writeInt32(expires);
            peer.serializeToStream(stream);
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(psa_type);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(psa_message);
            }
        }
    }

    public static abstract class ChannelParticipant extends TLObject {
        public TLGen_Peer peer;
        public long kicked_by;
        public int date;
        public TL_channelBannedRights_layer92 banned_rights_layer92;
        public long inviter_id;
        public int flags;
        public boolean can_edit;
        public boolean self;
        public boolean left;
        public long promoted_by;
        public TL_channelAdminRights_layer92 admin_rights_layer92;
        public TL_chatAdminRights admin_rights;
        public TL_chatBannedRights banned_rights;
        public String rank;
        public boolean via_invite;
        public long user_id;
        public int subscription_until_date;

        public static ChannelParticipant TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            ChannelParticipant result = null;
            switch (constructor) {
                case 0x222c1886:
                    result = new TL_channelParticipantBanned_layer92();
                    break;
                case 0x15ebac1d:
                    result = new TL_channelParticipant_layer131();
                    break;
                case 0x808d15a4:
                    result = new TL_channelParticipantCreator_layer118();
                    break;
                case 0x447dca4b:
                    result = new TL_channelParticipantCreator_layer131();
                    break;
                case 0xe3e2e1f9:
                    result = new TL_channelParticipantCreator_layer103();
                    break;
                case 0xa3289a6d:
                    result = new TL_channelParticipantSelf_layer131();
                    break;
                case TL_channelParticipantBanned.constructor:
                    result = new TL_channelParticipantBanned();
                    break;
                case TL_channelParticipantBanned_layer222.constructor:
                    result = new TL_channelParticipantBanned_layer222();
                    break;
                case 0x34c3bb53:
                    result = new TL_channelParticipantAdmin();
                    break;
                case TL_channelParticipant.constructor:
                    result = new TL_channelParticipant();
                    break;
                case TL_channelParticipant_layer222.constructor:
                    result = new TL_channelParticipant_layer222();
                    break;
                case TL_channelParticipant_layer185.constructor:
                    result = new TL_channelParticipant_layer185();
                    break;
                case 0x2fe601d3:
                    result = new TL_channelParticipantCreator();
                    break;
                case 0xccbebbaf:
                    result = new TL_channelParticipantAdmin_layer131();
                    break;
                case 0xa82fa898:
                    result = new TL_channelParticipantAdmin_layer92();
                    break;
                case TL_channelParticipantSelf.constructor:
                    result = new TL_channelParticipantSelf();
                    break;
                case TL_channelParticipantSelf_layer222.constructor:
                    result = new TL_channelParticipantSelf_layer222();
                    break;
                case TL_channelParticipantSelf_layer185.constructor:
                    result = new TL_channelParticipantSelf_layer185();
                    break;
                case 0x28a8bc67:
                    result = new TL_channelParticipantSelf_layer133();
                    break;
                case 0x50a1dfd6:
                    result = new TL_channelParticipantBanned_layer131();
                    break;
                case 0x98192d61:
                    result = new TL_channelParticipantEditor_layer67();
                    break;
                case 0x1b03f006:
                    result = new TL_channelParticipantLeft();
                    break;
                case 0x1c0facaf:
                    result = new TL_channelParticipantBanned_layer125();
                    break;
                case 0x5daa6e23:
                    result = new TL_channelParticipantAdmin_layer103();
                    break;
                case 0xc3c6796b:
                    result = new TL_channelParticipantLeft_layer125();
                    break;
                case 0x91057fef:
                    result = new TL_channelParticipantModerator_layer67();
                    break;
                case 0x8cc5e69a:
                    result = new TL_channelParticipantKicked_layer67();
                    break;
            }
            return TLdeserialize(ChannelParticipant.class, result, stream, constructor, exception);
        }
    }

    public static class TL_channelParticipant extends ChannelParticipant {
        public static final int constructor = 0x1BD54456;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                subscription_until_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                rank = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, rank != null);
            stream.writeInt32(flags);
            stream.writeInt64(peer.user_id);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(subscription_until_date);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(rank);
            }
        }
    }

    public static class TL_channelParticipant_layer222 extends TL_channelParticipant {
        public static final int constructor = 0xcb397619;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                subscription_until_date = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(peer.user_id);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(subscription_until_date);
            }
        }
    }

    public static class TL_channelParticipant_layer185 extends TL_channelParticipant {
        public static final int constructor = 0xc00c07c0;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(peer.user_id);
            stream.writeInt32(date);
        }
    }

    public static class TL_channelParticipantSelf extends ChannelParticipant {
        public static final int constructor = 0xA9478A1A;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            via_invite = hasFlag(flags, FLAG_0);
            user_id = stream.readInt64(exception);
            inviter_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_1)) {
                subscription_until_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                rank = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, via_invite);
            flags = setFlag(flags, FLAG_2, rank != null);
            stream.writeInt32(flags);
            stream.writeInt64(user_id);
            stream.writeInt64(inviter_id);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(subscription_until_date);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(rank);
            }
        }
    }

    public static class TL_channelParticipantSelf_layer222 extends TL_channelParticipantSelf {
        public static final int constructor = 0x4f607bef;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            via_invite = hasFlag(flags, FLAG_0);
            user_id = stream.readInt64(exception);
            inviter_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_1)) {
                subscription_until_date = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, via_invite);
            stream.writeInt32(flags);
            stream.writeInt64(user_id);
            stream.writeInt64(inviter_id);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(subscription_until_date);
            }
        }
    }

    public static class TL_channelParticipantSelf_layer185 extends TL_channelParticipantSelf {
        public static final int constructor = 0x35a8bfa7;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            via_invite = hasFlag(flags, FLAG_0);
            user_id = stream.readInt64(exception);
            inviter_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, via_invite);
            stream.writeInt32(flags);
            stream.writeInt64(user_id);
            stream.writeInt64(inviter_id);
            stream.writeInt32(date);
        }
    }

    public static class TL_channelParticipantSelf_layer133 extends ChannelParticipant {
        public static final int constructor = 0x28a8bc67;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt64(exception);
            inviter_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(peer.user_id);
            stream.writeInt64(inviter_id);
            stream.writeInt32(date);
        }
    }

    public static class TL_channelParticipantCreator extends ChannelParticipant {
        public static final int constructor = 0x2fe601d3;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt64(exception);
            admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                rank = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(peer.user_id);
            admin_rights.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(rank);
            }
        }
    }

    public static class TL_channelParticipantAdmin extends ChannelParticipant {
        public static final int constructor = 0x34c3bb53;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_edit = hasFlag(flags, FLAG_0);
            self = hasFlag(flags, FLAG_1);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_1)) {
                inviter_id = stream.readInt64(exception);
            }
            promoted_by = stream.readInt64(exception);
            date = stream.readInt32(exception);
            admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                rank = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, can_edit);
            flags = setFlag(flags, FLAG_1, self);
            stream.writeInt32(flags);
            stream.writeInt64(peer.user_id);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt64(inviter_id);
            }
            stream.writeInt64(promoted_by);
            stream.writeInt32(date);
            admin_rights.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(rank);
            }
        }
    }

    public static class TL_channelParticipantBanned extends ChannelParticipant {
        public static final int constructor = 0xD5F0AD91;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            left = hasFlag(flags, FLAG_0);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            kicked_by = stream.readInt64(exception);
            date = stream.readInt32(exception);
            banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                rank = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, left);
            flags = setFlag(flags, FLAG_2, rank != null);
            stream.writeInt32(flags);
            peer.serializeToStream(stream);
            stream.writeInt64(kicked_by);
            stream.writeInt32(date);
            banned_rights.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(rank);
            }
        }
    }

    public static class TL_channelParticipantBanned_layer222 extends TL_channelParticipantBanned {
        public static final int constructor = 0x6df8014e;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            left = hasFlag(flags, FLAG_0);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            kicked_by = stream.readInt64(exception);
            date = stream.readInt32(exception);
            banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, left);
            stream.writeInt32(flags);
            peer.serializeToStream(stream);
            stream.writeInt64(kicked_by);
            stream.writeInt32(date);
            banned_rights.serializeToStream(stream);
        }
    }

    public static class TL_channelParticipantBanned_layer125 extends TL_channelParticipantBanned {
        public static final int constructor = 0x1c0facaf;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            left = hasFlag(flags, FLAG_0);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            kicked_by = stream.readInt32(exception);
            date = stream.readInt32(exception);
            banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, left);
            stream.writeInt32(flags);
            stream.writeInt32((int) peer.user_id);
            stream.writeInt32((int) kicked_by);
            stream.writeInt32(date);
            banned_rights.serializeToStream(stream);
        }
    }

    public static class TL_channelParticipantLeft extends ChannelParticipant {
        public static final int constructor = 0x1b03f006;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            peer.serializeToStream(stream);
        }
    }

    public static class TL_channelParticipantLeft_layer125 extends TL_channelParticipantLeft {
        public static final int constructor = 0xc3c6796b;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) peer.user_id);
        }
    }

    public static class TL_channelParticipantBanned_layer131 extends TL_channelParticipantBanned {
        public static final int constructor = 0x50a1dfd6;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            left = hasFlag(flags, FLAG_0);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            kicked_by = stream.readInt32(exception);
            date = stream.readInt32(exception);
            banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, left);
            stream.writeInt32(flags);
            peer.serializeToStream(stream);
            stream.writeInt32((int) kicked_by);
            stream.writeInt32(date);
            banned_rights.serializeToStream(stream);
        }
    }

    public static class TL_channelParticipantCreator_layer103 extends TL_channelParticipantCreator {
        public static final int constructor = 0xe3e2e1f9;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) peer.user_id);
        }
    }

    public static class TL_channelParticipant_layer131 extends TL_channelParticipant {
        public static final int constructor = 0x15ebac1d;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) peer.user_id);
            stream.writeInt32(date);
        }
    }

    public static class TL_channelParticipantKicked_layer67 extends ChannelParticipant {
        public static final int constructor = 0x8cc5e69a;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            kicked_by = stream.readInt32(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) peer.user_id);
            stream.writeInt32((int) kicked_by);
            stream.writeInt32(date);
        }
    }

    public static class TL_channelParticipantSelf_layer131 extends TL_channelParticipantSelf {
        public static final int constructor = 0xa3289a6d;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            inviter_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) peer.user_id);
            stream.writeInt32((int) inviter_id);
            stream.writeInt32(date);
        }
    }

    public static class TL_channelParticipantAdmin_layer131 extends TL_channelParticipantAdmin {
        public static final int constructor = 0xccbebbaf;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_edit = hasFlag(flags, FLAG_0);
            self = hasFlag(flags, FLAG_1);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_1)) {
                inviter_id = stream.readInt32(exception);
            }
            promoted_by = stream.readInt32(exception);
            date = stream.readInt32(exception);
            admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                rank = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, can_edit);
            flags = setFlag(flags, FLAG_1, self);
            stream.writeInt32(flags);
            stream.writeInt32((int) peer.user_id);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32((int) inviter_id);
            }
            stream.writeInt32((int) promoted_by);
            stream.writeInt32(date);
            admin_rights.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(rank);
            }
        }
    }

    public static class TL_channelParticipantCreator_layer118 extends TL_channelParticipantCreator {
        public static final int constructor = 0x808d15a4;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                rank = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt32((int) peer.user_id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(rank);
            }
        }
    }

    public static class TL_channelParticipantCreator_layer131 extends TL_channelParticipantCreator {
        public static final int constructor = 0x447dca4b;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                rank = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt32((int) peer.user_id);
            admin_rights.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(rank);
            }
        }
    }

    public static class TL_channelParticipantModerator_layer67 extends TL_channelParticipantAdmin {
        public static final int constructor = 0x91057fef;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            inviter_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) peer.user_id);
            stream.writeInt32((int) inviter_id);
            stream.writeInt32(date);
        }
    }

    public static class TL_channelParticipantEditor_layer67 extends TL_channelParticipantAdmin {
        public static final int constructor = 0x98192d61;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            inviter_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) peer.user_id);
            stream.writeInt32((int) inviter_id);
            stream.writeInt32(date);
        }
    }

    public static class TL_channelParticipantAdmin_layer92 extends TL_channelParticipantAdmin {
        public static final int constructor = 0xa82fa898;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_edit = hasFlag(flags, FLAG_0);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            inviter_id = stream.readInt32(exception);
            promoted_by = stream.readInt32(exception);
            date = stream.readInt32(exception);
            admin_rights_layer92 = TL_channelAdminRights_layer92.TLdeserialize(stream, stream.readInt32(exception), exception);
            admin_rights = mergeAdminRights(admin_rights_layer92);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, can_edit);
            stream.writeInt32(flags);
            stream.writeInt32((int) peer.user_id);
            stream.writeInt32((int) inviter_id);
            stream.writeInt32((int) promoted_by);
            stream.writeInt32(date);
            admin_rights_layer92.serializeToStream(stream);
        }
    }

    public static class TL_channelParticipantAdmin_layer103 extends TL_channelParticipantAdmin {
        public static final int constructor = 0x5daa6e23;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_edit = hasFlag(flags, FLAG_0);
            self = hasFlag(flags, FLAG_1);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_1)) {
                inviter_id = stream.readInt32(exception);
            }
            promoted_by = stream.readInt32(exception);
            date = stream.readInt32(exception);
            admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, can_edit);
            flags = setFlag(flags, FLAG_1, self);
            stream.writeInt32(flags);
            stream.writeInt32((int) peer.user_id);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32((int) inviter_id);
            }
            stream.writeInt32((int) promoted_by);
            stream.writeInt32(date);
            admin_rights.serializeToStream(stream);
        }
    }

    public static class TL_chatParticipants_old extends TLGen_ChatParticipants_chatParticipants {
        public static final int constructor = 0x7841b415;

        public void readParams(InputSerializedData stream, boolean exception) {
            chat_id = stream.readInt32(exception);
            admin_id = stream.readInt32(exception);
            participants = Vector.deserialize(stream, ChatParticipant::TLdeserialize, exception);
            version = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) chat_id);
            stream.writeInt32((int) admin_id);
            Vector.serialize(stream, participants);
            stream.writeInt32(version);
        }
    }

    public static class TL_chatParticipantsForbidden_old extends TLGen_ChatParticipants_chatParticipantsForbidden {
        public static final int constructor = 0xfd2bb8a;

        public void readParams(InputSerializedData stream, boolean exception) {
            chat_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) chat_id);
        }
    }

    public static abstract class DecryptedMessageMedia extends TLObject {
        public int duration;
        public String mime_type;
        public long size;
        public byte[] key;
        public byte[] iv;
        public double lat;
        public double _long;
        public String phone_number;
        public String first_name;
        public String last_name;
        public long user_id;
        public int thumb_w;
        public int thumb_h;
        public ArrayList<DocumentAttribute> attributes = new ArrayList<>();
        public String caption;
        public String url;
        public int w;
        public int h;
        public String file_name;
        public String title;
        public String address;
        public String provider;
        public String venue_id;
        public long id;
        public long access_hash;
        public int date;
        public int dc_id;

        public static DecryptedMessageMedia TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            DecryptedMessageMedia result = null;
            switch (constructor) {
                case 0x57e0a9cb:
                    result = new TL_decryptedMessageMediaAudio();
                    break;
                case 0x35480a59:
                    result = new TL_decryptedMessageMediaGeoPoint();
                    break;
                case 0x588a0a97:
                    result = new TL_decryptedMessageMediaContact();
                    break;
                case 0x89f5c4a:
                    result = new TL_decryptedMessageMediaEmpty();
                    break;
                case 0x6abd9782:
                    result = new TL_decryptedMessageMediaDocument();
                    break;
                case 0x7afe8ae2:
                    result = new TL_decryptedMessageMediaDocument_layer101();
                    break;
                case 0xe50511d8:
                    result = new TL_decryptedMessageMediaWebPage();
                    break;
                case 0xf1fa8d78:
                    result = new TL_decryptedMessageMediaPhoto();
                    break;
                case 0x970c8c0e:
                    result = new TL_decryptedMessageMediaVideo();
                    break;
                case 0xb095434b:
                    result = new TL_decryptedMessageMediaDocument_layer8();
                    break;
                case 0x4cee6ef3:
                    result = new TL_decryptedMessageMediaVideo_layer8();
                    break;
                case 0x8a0df56f:
                    result = new TL_decryptedMessageMediaVenue();
                    break;
                case 0xfa95b0dd:
                    result = new TL_decryptedMessageMediaExternalDocument();
                    break;
                case 0x524a415d:
                    result = new TL_decryptedMessageMediaVideo_layer17();
                    break;
                case 0x6080758f:
                    result = new TL_decryptedMessageMediaAudio_layer8();
                    break;
                case 0x32798a8c:
                    result = new TL_decryptedMessageMediaPhoto_layer8();
                    break;
            }
            return TLdeserialize(DecryptedMessageMedia.class, result, stream, constructor, exception);
        }
    }

    public static class TL_decryptedMessageMediaAudio extends DecryptedMessageMedia {
        public static final int constructor = 0x57e0a9cb;

        public void readParams(InputSerializedData stream, boolean exception) {
            duration = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(duration);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
        }
    }

    public static class TL_decryptedMessageMediaGeoPoint extends DecryptedMessageMedia {
        public static final int constructor = 0x35480a59;

        public void readParams(InputSerializedData stream, boolean exception) {
            lat = stream.readDouble(exception);
            _long = stream.readDouble(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeDouble(lat);
            stream.writeDouble(_long);
        }
    }

    public static class TL_decryptedMessageMediaContact extends DecryptedMessageMedia {
        public static final int constructor = 0x588a0a97;

        public void readParams(InputSerializedData stream, boolean exception) {
            phone_number = stream.readString(exception);
            first_name = stream.readString(exception);
            last_name = stream.readString(exception);
            user_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(phone_number);
            stream.writeString(first_name);
            stream.writeString(last_name);
            stream.writeInt32((int) user_id);
        }
    }

    public static class TL_decryptedMessageMediaEmpty extends DecryptedMessageMedia {
        public static final int constructor = 0x89f5c4a;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_decryptedMessageMediaDocument extends DecryptedMessageMedia {
        public static final int constructor = 0x6abd9782;

        public byte[] thumb;

        public void readParams(InputSerializedData stream, boolean exception) {
            thumb = stream.readByteArray(exception);
            thumb_w = stream.readInt32(exception);
            thumb_h = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt64(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
            caption = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeByteArray(thumb);
            stream.writeInt32(thumb_w);
            stream.writeInt32(thumb_h);
            stream.writeString(mime_type);
            stream.writeInt64(size);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
            Vector.serialize(stream, attributes);
            stream.writeString(caption);
        }
    }

    public static class TL_decryptedMessageMediaDocument_layer101 extends TL_decryptedMessageMediaDocument {
        public static final int constructor = 0x7afe8ae2;

        public byte[] thumb;

        public void readParams(InputSerializedData stream, boolean exception) {
            thumb = stream.readByteArray(exception);
            thumb_w = stream.readInt32(exception);
            thumb_h = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
            caption = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeByteArray(thumb);
            stream.writeInt32(thumb_w);
            stream.writeInt32(thumb_h);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
            Vector.serialize(stream, attributes);
            stream.writeString(caption);
        }
    }

    public static class TL_decryptedMessageMediaWebPage extends DecryptedMessageMedia {
        public static final int constructor = 0xe50511d8;

        public void readParams(InputSerializedData stream, boolean exception) {
            url = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(url);
        }
    }

    public static class TL_decryptedMessageMediaPhoto extends DecryptedMessageMedia {
        public static final int constructor = 0xf1fa8d78;

        public byte[] thumb;

        public void readParams(InputSerializedData stream, boolean exception) {
            thumb = stream.readByteArray(exception);
            thumb_w = stream.readInt32(exception);
            thumb_h = stream.readInt32(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            size = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
            caption = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeByteArray(thumb);
            stream.writeInt32(thumb_w);
            stream.writeInt32(thumb_h);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeInt32((int) size);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
            stream.writeString(caption);
        }
    }

    public static class TL_decryptedMessageMediaVideo extends DecryptedMessageMedia {
        public static final int constructor = 0x970c8c0e;

        public byte[] thumb;

        public void readParams(InputSerializedData stream, boolean exception) {
            thumb = stream.readByteArray(exception);
            thumb_w = stream.readInt32(exception);
            thumb_h = stream.readInt32(exception);
            duration = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            size = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
            caption = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeByteArray(thumb);
            stream.writeInt32(thumb_w);
            stream.writeInt32(thumb_h);
            stream.writeInt32(duration);
            stream.writeString(mime_type);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeInt32((int) size);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
            stream.writeString(caption);
        }
    }

    public static class TL_decryptedMessageMediaDocument_layer8 extends TL_decryptedMessageMediaDocument {
        public static final int constructor = 0xb095434b;

        public byte[] thumb;

        public void readParams(InputSerializedData stream, boolean exception) {
            thumb = stream.readByteArray(exception);
            thumb_w = stream.readInt32(exception);
            thumb_h = stream.readInt32(exception);
            file_name = stream.readString(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeByteArray(thumb);
            stream.writeInt32(thumb_w);
            stream.writeInt32(thumb_h);
            stream.writeString(file_name);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
        }
    }

    public static class TL_decryptedMessageMediaVideo_layer8 extends TL_decryptedMessageMediaVideo {
        public static final int constructor = 0x4cee6ef3;

        public byte[] thumb;

        public void readParams(InputSerializedData stream, boolean exception) {
            thumb = stream.readByteArray(exception);
            thumb_w = stream.readInt32(exception);
            thumb_h = stream.readInt32(exception);
            duration = stream.readInt32(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            size = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeByteArray(thumb);
            stream.writeInt32(thumb_w);
            stream.writeInt32(thumb_h);
            stream.writeInt32(duration);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeInt32((int) size);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
        }
    }

    public static class TL_decryptedMessageMediaVenue extends DecryptedMessageMedia {
        public static final int constructor = 0x8a0df56f;

        public void readParams(InputSerializedData stream, boolean exception) {
            lat = stream.readDouble(exception);
            _long = stream.readDouble(exception);
            title = stream.readString(exception);
            address = stream.readString(exception);
            provider = stream.readString(exception);
            venue_id = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeDouble(lat);
            stream.writeDouble(_long);
            stream.writeString(title);
            stream.writeString(address);
            stream.writeString(provider);
            stream.writeString(venue_id);
        }
    }

    public static class TL_decryptedMessageMediaExternalDocument extends DecryptedMessageMedia {
        public static final int constructor = 0xfa95b0dd;

        public PhotoSize thumb;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            date = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            size = stream.readInt32(exception);
            thumb = PhotoSize.TLdeserialize(0, id, 0, stream, stream.readInt32(exception), exception);
            dc_id = stream.readInt32(exception);
            attributes = Vector.deserialize(stream, DocumentAttribute::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeInt32(date);
            stream.writeString(mime_type);
            stream.writeInt32((int) size);
            thumb.serializeToStream(stream);
            stream.writeInt32(dc_id);
            Vector.serialize(stream, attributes);
        }
    }

    public static class TL_decryptedMessageMediaVideo_layer17 extends TL_decryptedMessageMediaVideo {
        public static final int constructor = 0x524a415d;

        public byte[] thumb;

        public void readParams(InputSerializedData stream, boolean exception) {
            thumb = stream.readByteArray(exception);
            thumb_w = stream.readInt32(exception);
            thumb_h = stream.readInt32(exception);
            duration = stream.readInt32(exception);
            mime_type = stream.readString(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            size = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeByteArray(thumb);
            stream.writeInt32(thumb_w);
            stream.writeInt32(thumb_h);
            stream.writeInt32(duration);
            stream.writeString(mime_type);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeInt32((int) size);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
        }
    }

    public static class TL_decryptedMessageMediaAudio_layer8 extends TL_decryptedMessageMediaAudio {
        public static final int constructor = 0x6080758f;

        public void readParams(InputSerializedData stream, boolean exception) {
            duration = stream.readInt32(exception);
            size = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(duration);
            stream.writeInt32((int) size);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
        }
    }

    public static class TL_decryptedMessageMediaPhoto_layer8 extends TL_decryptedMessageMediaPhoto {
        public static final int constructor = 0x32798a8c;

        public byte[] thumb;

        public void readParams(InputSerializedData stream, boolean exception) {
            thumb = stream.readByteArray(exception);
            thumb_w = stream.readInt32(exception);
            thumb_h = stream.readInt32(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            size = stream.readInt32(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeByteArray(thumb);
            stream.writeInt32(thumb_w);
            stream.writeInt32(thumb_h);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeInt32((int) size);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
        }
    }

    public static abstract class ChatParticipant extends TLObject {

        public int flags = 0;
        public long user_id;
        public long inviter_id;
        public int date;
        public String rank;

        private static ChatParticipant fromConstructor(int constructor) {
            switch (constructor) {
                case TL_chatParticipantAdmin.constructor:
                    return new TL_chatParticipantAdmin();
                case TL_chatParticipantAdmin_layer222.constructor:
                    return new TL_chatParticipantAdmin_layer222();
                case TL_chatParticipantAdmin_layer131.constructor:
                    return new TL_chatParticipantAdmin_layer131();
                case TL_chatParticipant.constructor:
                    return new TL_chatParticipant();
                case TL_chatParticipant_layer222.constructor:
                    return new TL_chatParticipant_layer222();
                case TL_chatParticipant_layer131.constructor:
                    return new TL_chatParticipant_layer131();
                case TL_chatParticipantCreator.constructor:
                    return new TL_chatParticipantCreator();
                case TL_chatParticipantCreator_layer222.constructor:
                    return new TL_chatParticipantCreator_layer222();
                case TL_chatParticipantCreator_layer131.constructor:
                    return new TL_chatParticipantCreator_layer131();
            }
            return null;
        }

        public static ChatParticipant TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(ChatParticipant.class, fromConstructor(constructor), stream, constructor, exception);
        }

        public void setRank(long userId, String rank) {
            if (this.user_id == userId) {
                this.flags = setFlag(flags, FLAG_0, !TextUtils.isEmpty(rank));
                this.rank = TextUtils.isEmpty(rank) ? null : rank;
                if (this instanceof TL_chatChannelParticipant) {
                    final TL_chatChannelParticipant p = (TL_chatChannelParticipant) this;
                    if (p.channelParticipant != null/* && p.channelParticipant.user_id == userId*/) {
                        p.channelParticipant.rank = rank;
                    }
                }
            }
        }
    }

    public static class TL_chatParticipantAdmin_layer131 extends TL_chatParticipantAdmin {
        public static final int constructor = 0xe2d6e436;

        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt32(exception);
            inviter_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) user_id);
            stream.writeInt32((int) inviter_id);
            stream.writeInt32(date);
        }
    }

    public static class TL_chatParticipantAdmin extends ChatParticipant {
        public static final int constructor = 0x0360D5D2;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            user_id = stream.readInt64(exception);
            inviter_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                rank = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, rank != null);
            stream.writeInt32(flags);
            stream.writeInt64(user_id);
            stream.writeInt64(inviter_id);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(rank);
            }
        }
    }

    public static class TL_chatParticipantAdmin_layer222 extends TL_chatParticipantAdmin {
        public static final int constructor = 0xa0933f5b;

        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt64(exception);
            inviter_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(user_id);
            stream.writeInt64(inviter_id);
            stream.writeInt32(date);
        }
    }

    public static class TL_chatParticipant_layer131 extends TL_chatParticipant {
        public static final int constructor = 0xc8d7493e;

        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt32(exception);
            inviter_id = stream.readInt32(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) user_id);
            stream.writeInt32((int) inviter_id);
            stream.writeInt32(date);
        }
    }

    public static class TL_chatParticipantCreator_layer131 extends TL_chatParticipantCreator {
        public static final int constructor = 0xda13538a;

        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) user_id);
        }
    }

    public static class TL_chatParticipant extends ChatParticipant {
        public static final int constructor = 0x38E79FDE;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            user_id = stream.readInt64(exception);
            inviter_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                rank = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, rank != null);
            stream.writeInt32(flags);
            stream.writeInt64(user_id);
            stream.writeInt64(inviter_id);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(rank);
            }
        }
    }

    public static class TL_chatParticipant_layer222 extends TL_chatParticipant {
        public static final int constructor = 0xc02d4007;

        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt64(exception);
            inviter_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(user_id);
            stream.writeInt64(inviter_id);
            stream.writeInt32(date);
        }
    }

    public static class TL_chatParticipantCreator extends ChatParticipant {
        public static final int constructor = 0xE1F867B8;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            user_id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                rank = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, rank != null);
            stream.writeInt32(flags);
            stream.writeInt64(user_id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(rank);
            }
        }
    }

    public static class TL_chatParticipantCreator_layer222 extends TL_chatParticipantCreator {
        public static final int constructor = 0xe46bcee4;

        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(user_id);
        }
    }

    public static class TL_channelAdminLogEventActionChangeTheme extends TLGen_ChannelAdminLogEventAction {
        public static final int constructor = 0xfe69018d;

        public String prev_value;
        public String new_value;

        public void readParams(InputSerializedData stream, boolean exception) {
            prev_value = stream.readString(exception);
            new_value = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(prev_value);
            stream.writeString(new_value);
        }
    }

    public static class TL_channelAdminRights_layer92 extends TLObject {
        public static final int constructor = 0x5d7ceba5;

        public int flags;
        public boolean change_info;
        public boolean post_messages;
        public boolean edit_messages;
        public boolean delete_messages;
        public boolean ban_users;
        public boolean invite_users;
        public boolean pin_messages;
        public boolean add_admins;
        public boolean manage_call;

        public static TL_channelAdminRights_layer92 TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_channelAdminRights_layer92 result = TL_channelAdminRights_layer92.constructor != constructor ? null : new TL_channelAdminRights_layer92();
            return TLdeserialize(TL_channelAdminRights_layer92.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            change_info = hasFlag(flags, FLAG_0);
            post_messages = hasFlag(flags, FLAG_1);
            edit_messages = hasFlag(flags, FLAG_2);
            delete_messages = hasFlag(flags, FLAG_3);
            ban_users = hasFlag(flags, FLAG_4);
            invite_users = hasFlag(flags, FLAG_5);
            pin_messages = hasFlag(flags, FLAG_7);
            add_admins = hasFlag(flags, FLAG_9);
            manage_call = hasFlag(flags, FLAG_10);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, change_info);
            flags = setFlag(flags, FLAG_1, post_messages);
            flags = setFlag(flags, FLAG_2, edit_messages);
            flags = setFlag(flags, FLAG_3, delete_messages);
            flags = setFlag(flags, FLAG_4, ban_users);
            flags = setFlag(flags, FLAG_5, invite_users);
            flags = setFlag(flags, FLAG_7, pin_messages);
            flags = setFlag(flags, FLAG_9, add_admins);
            flags = setFlag(flags, FLAG_10, manage_call);
            stream.writeInt32(flags);
        }
    }

    private static TL_chatBannedRights mergeBannedRights(TL_channelBannedRights_layer92 rights) {
        if (rights == null) {
            return null;
        }
        TL_chatBannedRights newRights = new TL_chatBannedRights();
        newRights.view_messages = rights.view_messages;
        newRights.send_messages = rights.send_messages;
        newRights.send_media = rights.send_media;
        newRights.send_stickers = rights.send_stickers;
        newRights.send_gifs = rights.send_gifs;
        newRights.send_games = rights.send_games;
        newRights.send_inline = rights.send_inline;
        newRights.embed_links = rights.embed_links;
        newRights.send_polls = rights.send_media;
        newRights.change_info = true;
        newRights.invite_users = true;
        newRights.pin_messages = true;
        newRights.until_date = rights.until_date;
        return newRights;
    }

    private static TL_chatAdminRights mergeAdminRights(TL_channelAdminRights_layer92 rights) {
        if (rights == null) {
            return null;
        }
        TL_chatAdminRights newRights = new TL_chatAdminRights();
        newRights.change_info = rights.change_info;
        newRights.post_messages = rights.post_messages;
        newRights.edit_messages = rights.edit_messages;
        newRights.delete_messages = rights.delete_messages;
        newRights.ban_users = rights.ban_users;
        newRights.invite_users = rights.invite_users;
        newRights.pin_messages = rights.pin_messages;
        newRights.add_admins = rights.add_admins;
        return newRights;
    }

    public static class TL_chatForbidden_old extends TLGen_Chat_chatForbidden {
        public static final int constructor = 0xfb0ccc41;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            title = stream.readString(exception);
            date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(title);
            stream.writeInt32(date);
        }
    }

    public static class TL_chat_old2 extends TLGen_Chat_chat {
        public static final int constructor = 0x7312bc48;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            kicked = hasFlag(flags, FLAG_1);
            left = hasFlag(flags, FLAG_2);
            deactivated = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            title = stream.readString(exception);
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            participants_count = stream.readInt32(exception);
            date = stream.readInt32(exception);
            version = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, kicked);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, deactivated);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(title);
            photo.serializeToStream(stream);
            stream.writeInt32(participants_count);
            stream.writeInt32(date);
            stream.writeInt32(version);
        }
    }

    public static class TL_chat_layer131 extends TLGen_Chat_chat {
        public static final int constructor = 0x3bda1bde;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            kicked = hasFlag(flags, FLAG_1);
            left = hasFlag(flags, FLAG_2);
            deactivated = hasFlag(flags, FLAG_5);
            call_active = hasFlag(flags, FLAG_23);
            call_not_empty = hasFlag(flags, FLAG_24);
            id = stream.readInt32(exception);
            title = stream.readString(exception);
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            participants_count = stream.readInt32(exception);
            date = stream.readInt32(exception);
            version = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_6)) {
                migrated_to = TLGen_InputChannel.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, kicked);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, deactivated);
            flags = setFlag(flags, FLAG_23, call_active);
            flags = setFlag(flags, FLAG_24, call_not_empty);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(title);
            photo.serializeToStream(stream);
            stream.writeInt32(participants_count);
            stream.writeInt32(date);
            stream.writeInt32(version);
            if (hasFlag(flags, FLAG_6)) {
                migrated_to.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights.serializeToStream(stream);
            }
        }
    }

    public static class TL_channel_layer48 extends TLGen_Chat_channel {
        public static final int constructor = 0x4b1b7506;

        private boolean moderator;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            kicked = hasFlag(flags, FLAG_1);
            left = hasFlag(flags, FLAG_2);
            moderator = hasFlag(flags, FLAG_4);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            id = stream.readInt32(exception);
            access_hash = stream.readInt64(exception);
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            version = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, kicked);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_4, moderator);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeInt64(access_hash);
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeInt32(version);
            if (hasFlag(flags, FLAG_9)) {
                stream.writeString("");
            }
        }
    }

    public static class TL_channel_layer216 extends TLGen_Chat_channel {
        public static final int constructor = 0xfe685355;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            scam = hasFlag(flags, FLAG_19);
            has_link = hasFlag(flags, FLAG_20);
            has_geo = hasFlag(flags, FLAG_21);
            slowmode_enabled = hasFlag(flags, FLAG_22);
            call_active = hasFlag(flags, FLAG_23);
            call_not_empty = hasFlag(flags, FLAG_24);
            fake = hasFlag(flags, FLAG_25);
            gigagroup = hasFlag(flags, FLAG_26);
            noforwards = hasFlag(flags, FLAG_27);
            join_to_send = hasFlag(flags, FLAG_28);
            join_request = hasFlag(flags, FLAG_29);
            forum = hasFlag(flags, FLAG_30);
            flags2 = stream.readInt32(exception);
            stories_hidden = hasFlag(flags2, FLAG_1);
            stories_hidden_min = hasFlag(flags2, FLAG_2);
            stories_unavailable = hasFlag(flags2, FLAG_3);
            signature_profiles = hasFlag(flags2, FLAG_12);
            autotranslation = hasFlag(flags2, FLAG_15);
            broadcast_messages_allowed = hasFlag(flags2, FLAG_16);
            monoforum = hasFlag(flags2, FLAG_17);
            forum_tabs = hasFlag(flags2, FLAG_19);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stories_max_id = new TLGen_RecentStory();
                stories_max_id.flags |= TLObject.FLAG_0;
                stories_max_id.max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_8)) {
                profile_color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_9)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_10)) {
                level = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_11)) {
                subscription_until_date = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_13)) {
                bot_verification_icon = stream.readInt64(exception);
            }
            if (hasFlag(flags2, FLAG_14)) {
                send_paid_messages_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags2, FLAG_18)) {
                linked_monoforum_id = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            flags = setFlag(flags, FLAG_19, scam);
            flags = setFlag(flags, FLAG_20, has_link);
            flags = setFlag(flags, FLAG_21, has_geo);
            flags = setFlag(flags, FLAG_22, slowmode_enabled);
            flags = setFlag(flags, FLAG_23, call_active);
            flags = setFlag(flags, FLAG_24, call_not_empty);
            flags = setFlag(flags, FLAG_25, fake);
            flags = setFlag(flags, FLAG_26, gigagroup);
            flags = setFlag(flags, FLAG_27, noforwards);
            flags = setFlag(flags, FLAG_28, join_to_send);
            flags = setFlag(flags, FLAG_29, join_request);
            flags = setFlag(flags, FLAG_30, forum);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, stories_hidden);
            flags2 = setFlag(flags2, FLAG_2, stories_hidden_min);
            flags2 = setFlag(flags2, FLAG_3, stories_unavailable);
            flags2 = setFlag(flags2, FLAG_12, signature_profiles);
            flags2 = setFlag(flags2, FLAG_15, autotranslation);
            flags2 = setFlag(flags2, FLAG_16, broadcast_messages_allowed);
            flags2 = setFlag(flags2, FLAG_17, monoforum);
            flags2 = setFlag(flags2, FLAG_19, forum_tabs);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_8)) {
                profile_color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_9)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_10)) {
                stream.writeInt32(level);
            }
            if (hasFlag(flags2, FLAG_11)) {
                stream.writeInt32(subscription_until_date);
            }
            if (hasFlag(flags2, FLAG_13)) {
                stream.writeInt64(bot_verification_icon);
            }
            if (hasFlag(flags2, FLAG_14)) {
                stream.writeInt64(send_paid_messages_stars);
            }
            if (hasFlag(flags2, FLAG_18)) {
                stream.writeInt64(linked_monoforum_id);
            }
        }
    }

    public static class TL_channel_layer203 extends TLGen_Chat_channel {
        public static final int constructor = 0x7482147e;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            scam = hasFlag(flags, FLAG_19);
            has_link = hasFlag(flags, FLAG_20);
            has_geo = hasFlag(flags, FLAG_21);
            slowmode_enabled = hasFlag(flags, FLAG_22);
            call_active = hasFlag(flags, FLAG_23);
            call_not_empty = hasFlag(flags, FLAG_24);
            fake = hasFlag(flags, FLAG_25);
            gigagroup = hasFlag(flags, FLAG_26);
            noforwards = hasFlag(flags, FLAG_27);
            join_to_send = hasFlag(flags, FLAG_28);
            join_request = hasFlag(flags, FLAG_29);
            forum = hasFlag(flags, FLAG_30);
            flags2 = stream.readInt32(exception);
            stories_hidden = hasFlag(flags2, FLAG_1);
            stories_hidden_min = hasFlag(flags2, FLAG_2);
            stories_unavailable = hasFlag(flags2, FLAG_3);
            signature_profiles = hasFlag(flags2, FLAG_12);
            autotranslation = hasFlag(flags2, FLAG_15);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stories_max_id = new TLGen_RecentStory();
                stories_max_id.flags |= TLObject.FLAG_0;
                stories_max_id.max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_8)) {
                profile_color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_9)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_10)) {
                level = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_11)) {
                subscription_until_date = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_13)) {
                bot_verification_icon = stream.readInt64(exception);
            }
            if (hasFlag(flags2, FLAG_14)) {
                send_paid_messages_stars = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            flags = setFlag(flags, FLAG_19, scam);
            flags = setFlag(flags, FLAG_20, has_link);
            flags = setFlag(flags, FLAG_21, has_geo);
            flags = setFlag(flags, FLAG_22, slowmode_enabled);
            flags = setFlag(flags, FLAG_23, call_active);
            flags = setFlag(flags, FLAG_24, call_not_empty);
            flags = setFlag(flags, FLAG_25, fake);
            flags = setFlag(flags, FLAG_26, gigagroup);
            flags = setFlag(flags, FLAG_27, noforwards);
            flags = setFlag(flags, FLAG_28, join_to_send);
            flags = setFlag(flags, FLAG_29, join_request);
            flags = setFlag(flags, FLAG_30, forum);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, stories_hidden);
            flags2 = setFlag(flags2, FLAG_2, stories_hidden_min);
            flags2 = setFlag(flags2, FLAG_3, stories_unavailable);
            flags2 = setFlag(flags2, FLAG_12, signature_profiles);
            flags2 = setFlag(flags2, FLAG_15, autotranslation);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_8)) {
                profile_color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_9)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_10)) {
                stream.writeInt32(level);
            }
            if (hasFlag(flags2, FLAG_11)) {
                stream.writeInt32(subscription_until_date);
            }
            if (hasFlag(flags2, FLAG_13)) {
                stream.writeInt64(bot_verification_icon);
            }
            if (hasFlag(flags2, FLAG_14)) {
                stream.writeInt64(send_paid_messages_stars);
            }
        }
    }

    public static class TL_channel_layer199 extends TLGen_Chat_channel {
        public static final int constructor = 0xe00998b7;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            scam = hasFlag(flags, FLAG_19);
            has_link = hasFlag(flags, FLAG_20);
            has_geo = hasFlag(flags, FLAG_21);
            slowmode_enabled = hasFlag(flags, FLAG_22);
            call_active = hasFlag(flags, FLAG_23);
            call_not_empty = hasFlag(flags, FLAG_24);
            fake = hasFlag(flags, FLAG_25);
            gigagroup = hasFlag(flags, FLAG_26);
            noforwards = hasFlag(flags, FLAG_27);
            join_to_send = hasFlag(flags, FLAG_28);
            join_request = hasFlag(flags, FLAG_29);
            forum = hasFlag(flags, FLAG_30);
            flags2 = stream.readInt32(exception);
            stories_hidden = hasFlag(flags2, FLAG_1);
            stories_hidden_min = hasFlag(flags2, FLAG_2);
            stories_unavailable = hasFlag(flags2, FLAG_3);
            signature_profiles = hasFlag(flags2, FLAG_12);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stories_max_id = new TLGen_RecentStory();
                stories_max_id.flags |= TLObject.FLAG_0;
                stories_max_id.max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_8)) {
                profile_color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_9)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_10)) {
                level = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_11)) {
                subscription_until_date = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_13)) {
                bot_verification_icon = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            flags = setFlag(flags, FLAG_19, scam);
            flags = setFlag(flags, FLAG_20, has_link);
            flags = setFlag(flags, FLAG_21, has_geo);
            flags = setFlag(flags, FLAG_22, slowmode_enabled);
            flags = setFlag(flags, FLAG_23, call_active);
            flags = setFlag(flags, FLAG_24, call_not_empty);
            flags = setFlag(flags, FLAG_25, fake);
            flags = setFlag(flags, FLAG_26, gigagroup);
            flags = setFlag(flags, FLAG_27, noforwards);
            flags = setFlag(flags, FLAG_28, join_to_send);
            flags = setFlag(flags, FLAG_29, join_request);
            flags = setFlag(flags, FLAG_30, forum);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, stories_hidden);
            flags2 = setFlag(flags2, FLAG_2, stories_hidden_min);
            flags2 = setFlag(flags2, FLAG_3, stories_unavailable);
            flags2 = setFlag(flags2, FLAG_12, signature_profiles);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_8)) {
                profile_color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_9)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_10)) {
                stream.writeInt32(level);
            }
            if (hasFlag(flags2, FLAG_11)) {
                stream.writeInt32(subscription_until_date);
            }
            if (hasFlag(flags2, FLAG_13)) {
                stream.writeInt64(bot_verification_icon);
            }
        }
    }

    public static class TL_channel_layer195 extends TLGen_Chat_channel {
        public static final int constructor = 0xfe4478bd;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            scam = hasFlag(flags, FLAG_19);
            has_link = hasFlag(flags, FLAG_20);
            has_geo = hasFlag(flags, FLAG_21);
            slowmode_enabled = hasFlag(flags, FLAG_22);
            call_active = hasFlag(flags, FLAG_23);
            call_not_empty = hasFlag(flags, FLAG_24);
            fake = hasFlag(flags, FLAG_25);
            gigagroup = hasFlag(flags, FLAG_26);
            noforwards = hasFlag(flags, FLAG_27);
            join_to_send = hasFlag(flags, FLAG_28);
            join_request = hasFlag(flags, FLAG_29);
            forum = hasFlag(flags, FLAG_30);
            flags2 = stream.readInt32(exception);
            stories_hidden = hasFlag(flags2, FLAG_1);
            stories_hidden_min = hasFlag(flags2, FLAG_2);
            stories_unavailable = hasFlag(flags2, FLAG_3);
            signature_profiles = hasFlag(flags2, FLAG_12);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stories_max_id = new TLGen_RecentStory();
                stories_max_id.flags |= TLObject.FLAG_0;
                stories_max_id.max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_8)) {
                profile_color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_9)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_10)) {
                level = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_11)) {
                subscription_until_date = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            flags = setFlag(flags, FLAG_19, scam);
            flags = setFlag(flags, FLAG_20, has_link);
            flags = setFlag(flags, FLAG_21, has_geo);
            flags = setFlag(flags, FLAG_22, slowmode_enabled);
            flags = setFlag(flags, FLAG_23, call_active);
            flags = setFlag(flags, FLAG_24, call_not_empty);
            flags = setFlag(flags, FLAG_25, fake);
            flags = setFlag(flags, FLAG_26, gigagroup);
            flags = setFlag(flags, FLAG_27, noforwards);
            flags = setFlag(flags, FLAG_28, join_to_send);
            flags = setFlag(flags, FLAG_29, join_request);
            flags = setFlag(flags, FLAG_30, forum);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, stories_hidden);
            flags2 = setFlag(flags2, FLAG_2, stories_hidden_min);
            flags2 = setFlag(flags2, FLAG_3, stories_unavailable);
            flags2 = setFlag(flags2, FLAG_12, signature_profiles);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_8)) {
                profile_color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_9)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_10)) {
                stream.writeInt32(level);
            }
            if (hasFlag(flags2, FLAG_11)) {
                stream.writeInt32(subscription_until_date);
            }
        }
    }

    public static class TL_channel_layer185 extends TLGen_Chat_channel {
        public static final int constructor = 0xaadfc8f;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            scam = hasFlag(flags, FLAG_19);
            has_link = hasFlag(flags, FLAG_20);
            has_geo = hasFlag(flags, FLAG_21);
            slowmode_enabled = hasFlag(flags, FLAG_22);
            call_active = hasFlag(flags, FLAG_23);
            call_not_empty = hasFlag(flags, FLAG_24);
            fake = hasFlag(flags, FLAG_25);
            gigagroup = hasFlag(flags, FLAG_26);
            noforwards = hasFlag(flags, FLAG_27);
            join_to_send = hasFlag(flags, FLAG_28);
            join_request = hasFlag(flags, FLAG_29);
            forum = hasFlag(flags, FLAG_30);
            flags2 = stream.readInt32(exception);
            stories_hidden = hasFlag(flags2, FLAG_1);
            stories_hidden_min = hasFlag(flags2, FLAG_2);
            stories_unavailable = hasFlag(flags2, FLAG_3);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stories_max_id = new TLGen_RecentStory();
                stories_max_id.flags |= TLObject.FLAG_0;
                stories_max_id.max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_8)) {
                profile_color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_9)) {
                emoji_status = EmojiStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_10)) {
                level = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            flags = setFlag(flags, FLAG_19, scam);
            flags = setFlag(flags, FLAG_20, has_link);
            flags = setFlag(flags, FLAG_21, has_geo);
            flags = setFlag(flags, FLAG_22, slowmode_enabled);
            flags = setFlag(flags, FLAG_23, call_active);
            flags = setFlag(flags, FLAG_24, call_not_empty);
            flags = setFlag(flags, FLAG_25, fake);
            flags = setFlag(flags, FLAG_26, gigagroup);
            flags = setFlag(flags, FLAG_27, noforwards);
            flags = setFlag(flags, FLAG_28, join_to_send);
            flags = setFlag(flags, FLAG_29, join_request);
            flags = setFlag(flags, FLAG_30, forum);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, stories_hidden);
            flags2 = setFlag(flags2, FLAG_2, stories_hidden_min);
            flags2 = setFlag(flags2, FLAG_3, stories_unavailable);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_8)) {
                profile_color.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_9)) {
                emoji_status.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_10)) {
                stream.writeInt32(level);
            }
        }
    }

    public static class TL_channel_layer167 extends TLGen_Chat_channel {
        public static final int constructor = 0x8e87ccd8;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            scam = hasFlag(flags, FLAG_19);
            has_link = hasFlag(flags, FLAG_20);
            has_geo = hasFlag(flags, FLAG_21);
            slowmode_enabled = hasFlag(flags, FLAG_22);
            call_active = hasFlag(flags, FLAG_23);
            call_not_empty = hasFlag(flags, FLAG_24);
            fake = hasFlag(flags, FLAG_25);
            gigagroup = hasFlag(flags, FLAG_26);
            noforwards = hasFlag(flags, FLAG_27);
            join_to_send = hasFlag(flags, FLAG_28);
            join_request = hasFlag(flags, FLAG_29);
            forum = hasFlag(flags, FLAG_30);
            flags2 = stream.readInt32(exception);
            stories_hidden = hasFlag(flags2, FLAG_1);
            stories_hidden_min = hasFlag(flags2, FLAG_2);
            stories_unavailable = hasFlag(flags2, FLAG_3);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stories_max_id = new TLGen_RecentStory();
                stories_max_id.flags |= TLObject.FLAG_0;
                stories_max_id.max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color = PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            flags = setFlag(flags, FLAG_19, scam);
            flags = setFlag(flags, FLAG_20, has_link);
            flags = setFlag(flags, FLAG_21, has_geo);
            flags = setFlag(flags, FLAG_22, slowmode_enabled);
            flags = setFlag(flags, FLAG_23, call_active);
            flags = setFlag(flags, FLAG_24, call_not_empty);
            flags = setFlag(flags, FLAG_25, fake);
            flags = setFlag(flags, FLAG_26, gigagroup);
            flags = setFlag(flags, FLAG_27, noforwards);
            flags = setFlag(flags, FLAG_28, join_to_send);
            flags = setFlag(flags, FLAG_29, join_request);
            flags = setFlag(flags, FLAG_30, forum);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, stories_hidden);
            flags2 = setFlag(flags2, FLAG_2, stories_hidden_min);
            flags2 = setFlag(flags2, FLAG_3, stories_unavailable);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_7)) {
                color.serializeToStream(stream);
            }
        }
    }

    public static class TL_channel_layer166 extends TLGen_Chat_channel {
        public static final int constructor = 0x1981ea7e;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            scam = hasFlag(flags, FLAG_19);
            has_link = hasFlag(flags, FLAG_20);
            has_geo = hasFlag(flags, FLAG_21);
            slowmode_enabled = hasFlag(flags, FLAG_22);
            call_active = hasFlag(flags, FLAG_23);
            call_not_empty = hasFlag(flags, FLAG_24);
            fake = hasFlag(flags, FLAG_25);
            gigagroup = hasFlag(flags, FLAG_26);
            noforwards = hasFlag(flags, FLAG_27);
            join_to_send = hasFlag(flags, FLAG_28);
            join_request = hasFlag(flags, FLAG_29);
            forum = hasFlag(flags, FLAG_30);
            flags2 = stream.readInt32(exception);
            stories_hidden = hasFlag(flags2, FLAG_1);
            stories_hidden_min = hasFlag(flags2, FLAG_2);
            stories_unavailable = hasFlag(flags2, FLAG_3);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stories_max_id = new TLGen_RecentStory();
                stories_max_id.flags |= TLObject.FLAG_0;
                stories_max_id.max_id = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_6)) {
                color = new TL_peerColor();
                color.flags |= 1;
                color.color = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_5)) {
                if (color == null) {
                    color = new PeerColor();
                }
                color.background_emoji_id = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            flags = setFlag(flags, FLAG_19, scam);
            flags = setFlag(flags, FLAG_20, has_link);
            flags = setFlag(flags, FLAG_21, has_geo);
            flags = setFlag(flags, FLAG_22, slowmode_enabled);
            flags = setFlag(flags, FLAG_23, call_active);
            flags = setFlag(flags, FLAG_24, call_not_empty);
            flags = setFlag(flags, FLAG_25, fake);
            flags = setFlag(flags, FLAG_26, gigagroup);
            flags = setFlag(flags, FLAG_27, noforwards);
            flags = setFlag(flags, FLAG_28, join_to_send);
            flags = setFlag(flags, FLAG_29, join_request);
            flags = setFlag(flags, FLAG_30, forum);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, stories_hidden);
            flags2 = setFlag(flags2, FLAG_2, stories_hidden_min);
            flags2 = setFlag(flags2, FLAG_3, stories_unavailable);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
            if (hasFlag(flags2, FLAG_6)) {
                stream.writeInt32(color == null ? (int) (id % 7) : color.color);
            }
            if (hasFlag(flags2, FLAG_5)) {
                stream.writeInt64(color == null ? 0 : color.background_emoji_id);
            }
        }
    }

    public static class TL_channel_layer165 extends TLGen_Chat_channel {
        public static final int constructor = 0x94f592db;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            scam = hasFlag(flags, FLAG_19);
            has_link = hasFlag(flags, FLAG_20);
            has_geo = hasFlag(flags, FLAG_21);
            slowmode_enabled = hasFlag(flags, FLAG_22);
            call_active = hasFlag(flags, FLAG_23);
            call_not_empty = hasFlag(flags, FLAG_24);
            fake = hasFlag(flags, FLAG_25);
            gigagroup = hasFlag(flags, FLAG_26);
            noforwards = hasFlag(flags, FLAG_27);
            join_to_send = hasFlag(flags, FLAG_28);
            join_request = hasFlag(flags, FLAG_29);
            forum = hasFlag(flags, FLAG_30);
            flags2 = stream.readInt32(exception);
            stories_hidden = hasFlag(flags2, FLAG_1);
            stories_hidden_min = hasFlag(flags2, FLAG_2);
            stories_unavailable = hasFlag(flags2, FLAG_3);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                usernames = Vector.deserialize(stream, TLGen_Username::TLdeserialize, exception);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stories_max_id = new TLGen_RecentStory();
                stories_max_id.flags |= TLObject.FLAG_0;
                stories_max_id.max_id = stream.readInt32(exception);
            }
//            color = new TL_peerColor();
//            color.color = stream.readInt32(exception);
//            if (hasFlag(flags2, FLAG_5)) {
//                color.background_emoji_id = stream.readInt64(exception);
//            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            flags = setFlag(flags, FLAG_19, scam);
            flags = setFlag(flags, FLAG_20, has_link);
            flags = setFlag(flags, FLAG_21, has_geo);
            flags = setFlag(flags, FLAG_22, slowmode_enabled);
            flags = setFlag(flags, FLAG_23, call_active);
            flags = setFlag(flags, FLAG_24, call_not_empty);
            flags = setFlag(flags, FLAG_25, fake);
            flags = setFlag(flags, FLAG_26, gigagroup);
            flags = setFlag(flags, FLAG_27, noforwards);
            flags = setFlag(flags, FLAG_28, join_to_send);
            flags = setFlag(flags, FLAG_29, join_request);
            flags = setFlag(flags, FLAG_30, forum);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, stories_hidden);
            flags2 = setFlag(flags2, FLAG_2, stories_hidden_min);
            flags2 = setFlag(flags2, FLAG_3, stories_unavailable);
            stream.writeInt32(flags2);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
            if (hasFlag(flags2, FLAG_0)) {
                Vector.serialize(stream, usernames);
            }
            if (hasFlag(flags2, FLAG_4)) {
                stream.writeInt32(stories_max_id == null ? 0 : stories_max_id.max_id);
            }
//            stream.writeInt32(color == null ? (int) (id % 7) : color.color);
//            if (hasFlag(flags2, FLAG_5)) {
//                stream.writeInt64(color == null ? 0 : color.background_emoji_id);
//            }
        }
    }

    public static class TL_channel_layer67 extends TLGen_Chat_channel {
        public static final int constructor = 0xa14dca52;

        private boolean moderator;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            kicked = hasFlag(flags, FLAG_1);
            left = hasFlag(flags, FLAG_2);
            moderator = hasFlag(flags, FLAG_4);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            version = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, kicked);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_4, moderator);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeInt32(version);
            if (hasFlag(flags, FLAG_9)) {
                stream.writeString("");
            }
        }
    }

    public static class TL_channel_old extends TLGen_Chat_channel {
        public static final int constructor = 0x678e9587;

        private boolean explicit_content;
        private boolean moderator;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            kicked = hasFlag(flags, FLAG_1);
            left = hasFlag(flags, FLAG_2);
            moderator = hasFlag(flags, FLAG_4);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            explicit_content = hasFlag(flags, FLAG_9);
            id = stream.readInt32(exception);
            access_hash = stream.readInt64(exception);
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            version = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, kicked);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_4, moderator);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, explicit_content);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeInt64(access_hash);
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeInt32(version);
        }
    }

    public static class TL_chat_old extends TLGen_Chat_chat {
        public static final int constructor = 0x6e9c9bc7;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            title = stream.readString(exception);
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            participants_count = stream.readInt32(exception);
            date = stream.readInt32(exception);
            left = stream.readBool(exception);
            version = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) id);
            stream.writeString(title);
            photo.serializeToStream(stream);
            stream.writeInt32(participants_count);
            stream.writeInt32(date);
            stream.writeBool(left);
            stream.writeInt32(version);
        }
    }

    public static class TL_channel_layer131 extends TLGen_Chat_channel {
        public static final int constructor = 0xd31a961e;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            scam = hasFlag(flags, FLAG_19);
            has_link = hasFlag(flags, FLAG_20);
            has_geo = hasFlag(flags, FLAG_21);
            slowmode_enabled = hasFlag(flags, FLAG_22);
            call_active = hasFlag(flags, FLAG_23);
            call_not_empty = hasFlag(flags, FLAG_24);
            fake = hasFlag(flags, FLAG_25);
            gigagroup = hasFlag(flags, FLAG_26);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            version = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            flags = setFlag(flags, FLAG_19, scam);
            flags = setFlag(flags, FLAG_20, has_link);
            flags = setFlag(flags, FLAG_21, has_geo);
            flags = setFlag(flags, FLAG_22, slowmode_enabled);
            flags = setFlag(flags, FLAG_23, call_active);
            flags = setFlag(flags, FLAG_24, call_not_empty);
            flags = setFlag(flags, FLAG_25, fake);
            flags = setFlag(flags, FLAG_26, gigagroup);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeInt32(version);
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
        }
    }

    public static class TL_channel_layer104 extends TLGen_Chat_channel {
        public static final int constructor = 0x4df30834;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            scam = hasFlag(flags, FLAG_19);
            has_link = hasFlag(flags, FLAG_20);
            has_geo = hasFlag(flags, FLAG_21);
            slowmode_enabled = hasFlag(flags, FLAG_22);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            version = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights = TL_chatBannedRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            flags = setFlag(flags, FLAG_19, scam);
            flags = setFlag(flags, FLAG_20, has_link);
            flags = setFlag(flags, FLAG_21, has_geo);
            flags = setFlag(flags, FLAG_22, slowmode_enabled);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeInt32(version);
            if (hasFlag(flags, FLAG_9)) {
                stream.writeString("");
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                default_banned_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
        }
    }

    public static class TL_channelParticipantBanned_layer92 extends TL_channelParticipantBanned {
        public static final int constructor = 0x222c1886;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            left = hasFlag(flags, FLAG_0);
            peer = new TLGen_Peer_peerUser();
            peer.user_id = stream.readInt32(exception);
            kicked_by = stream.readInt32(exception);
            date = stream.readInt32(exception);
            banned_rights_layer92 = TL_channelBannedRights_layer92.TLdeserialize(stream, stream.readInt32(exception), exception);
            banned_rights = mergeBannedRights(banned_rights_layer92);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, left);
            stream.writeInt32(flags);
            stream.writeInt32((int) peer.user_id);
            stream.writeInt32((int) kicked_by);
            stream.writeInt32(date);
            banned_rights_layer92.serializeToStream(stream);
        }
    }

    public static class TL_channel_layer77 extends TLGen_Chat_channel {
        public static final int constructor = 0x450b7115;

        private TL_channelAdminRights_layer92 admin_rights_layer92;
        private TL_channelBannedRights_layer92 banned_rights_layer92;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            version = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights_layer92 = TL_channelAdminRights_layer92.TLdeserialize(stream, stream.readInt32(exception), exception);
                admin_rights = mergeAdminRights(admin_rights_layer92);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights_layer92 = TL_channelBannedRights_layer92.TLdeserialize(stream, stream.readInt32(exception), exception);
                banned_rights = mergeBannedRights(banned_rights_layer92);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeInt32(version);
            if (hasFlag(flags, FLAG_9)) {
                stream.writeString("");
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights_layer92.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights_layer92.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
        }
    }

    public static class TL_channel_layer72 extends TLGen_Chat_channel {
        public static final int constructor = 0xcb44b1c;

        private TL_channelAdminRights_layer92 admin_rights_layer92;
        private TL_channelBannedRights_layer92 banned_rights_layer92;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            version = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights_layer92 = TL_channelAdminRights_layer92.TLdeserialize(stream, stream.readInt32(exception), exception);
                admin_rights = mergeAdminRights(admin_rights_layer92);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights_layer92 = TL_channelBannedRights_layer92.TLdeserialize(stream, stream.readInt32(exception), exception);
                banned_rights = mergeBannedRights(banned_rights_layer92);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, kicked);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeInt32(version);
            if (hasFlag(flags, FLAG_9)) {
                stream.writeString("");
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights_layer92.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights_layer92.serializeToStream(stream);
            }
        }
    }

    public static class TL_channel_layer92 extends TLGen_Chat_channel {
        public static final int constructor = 0xc88974ac;

        private TL_channelAdminRights_layer92 admin_rights_layer92;
        private TL_channelBannedRights_layer92 banned_rights_layer92;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            left = hasFlag(flags, FLAG_2);
            broadcast = hasFlag(flags, FLAG_5);
            verified = hasFlag(flags, FLAG_7);
            megagroup = hasFlag(flags, FLAG_8);
            restricted = hasFlag(flags, FLAG_9);
            signatures = hasFlag(flags, FLAG_11);
            min = hasFlag(flags, FLAG_12);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_13)) {
                access_hash = stream.readInt64(exception);
            }
            title = stream.readString(exception);
            if (hasFlag(flags, FLAG_6)) {
                username = stream.readString(exception);
            }
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            version = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_9)) {
                stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights_layer92 = TL_channelAdminRights_layer92.TLdeserialize(stream, stream.readInt32(exception), exception);
                admin_rights = mergeAdminRights(admin_rights_layer92);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights_layer92 = TL_channelBannedRights_layer92.TLdeserialize(stream, stream.readInt32(exception), exception);
                banned_rights = mergeBannedRights(banned_rights_layer92);
            }
            if (hasFlag(flags, FLAG_17)) {
                participants_count = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, broadcast);
            flags = setFlag(flags, FLAG_7, verified);
            flags = setFlag(flags, FLAG_8, megagroup);
            flags = setFlag(flags, FLAG_9, restricted);
            flags = setFlag(flags, FLAG_11, signatures);
            flags = setFlag(flags, FLAG_12, min);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt64(access_hash);
            }
            stream.writeString(title);
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(username);
            }
            photo.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeInt32(version);
            if (hasFlag(flags, FLAG_9)) {
                stream.writeString("");
            }
            if (hasFlag(flags, FLAG_14)) {
                admin_rights_layer92.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                banned_rights_layer92.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt32(participants_count);
            }
        }
    }

    public static class TL_chat_layer92 extends TLGen_Chat_chat {
        public static final int constructor = 0xd91cdd54;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            kicked = hasFlag(flags, FLAG_1);
            left = hasFlag(flags, FLAG_2);
            deactivated = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            title = stream.readString(exception);
            photo = ChatPhoto.TLdeserialize(stream, stream.readInt32(exception), exception);
            participants_count = stream.readInt32(exception);
            date = stream.readInt32(exception);
            version = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_6)) {
                migrated_to = TLGen_InputChannel.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, kicked);
            flags = setFlag(flags, FLAG_2, left);
            flags = setFlag(flags, FLAG_5, deactivated);
            stream.writeInt32(flags);
            stream.writeInt32((int) id);
            stream.writeString(title);
            photo.serializeToStream(stream);
            stream.writeInt32(participants_count);
            stream.writeInt32(date);
            stream.writeInt32(version);
            if (hasFlag(flags, FLAG_6)) {
                migrated_to.serializeToStream(stream);
            }
        }
    }

    public static abstract class StickerSet extends TLObject {

        public int flags;
        public boolean installed;
        public boolean archived;
        public boolean official;
        public boolean masks;
        public boolean emojis;
        public boolean text_color;
        public boolean channel_emoji_status;
        public long id;
        public long access_hash;
        public String title;
        public String short_name;
        public int count;
        public int hash;
        public int installed_date;
        public ArrayList<PhotoSize> thumbs = new ArrayList<>();
        public int thumb_dc_id;
        public int thumb_version;
        public long thumb_document_id;
        public boolean gifs;
        public boolean creator;

        public static StickerSet TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            StickerSet result = null;
            switch (constructor) {
                case 0xa7a43b17:
                    result = new TL_stickerSet_old();
                    break;
                case 0x5585a139:
                    result = new TL_stickerSet_layer96();
                    break;
                case 0x6a90bcb7:
                    result = new TL_stickerSet_layer97();
                    break;
                case 0xeeb46f27:
                    result = new TL_stickerSet_layer121();
                    break;
                case 0x40e237a8:
                    result = new TL_stickerSet_layer126();
                    break;
                case 0xcd303b41:
                    result = new TL_stickerSet_layer75();
                    break;
                case 0xd7df217a:
                    result = new TL_stickerSet_layer143();
                    break;
                case 0x2dd14edc:
                    result = new TL_stickerSet();
                    break;
            }
            return TLdeserialize(StickerSet.class, result, stream, constructor, exception);
        }
    }

    public static class TL_stickerSet_old extends TL_stickerSet {
        public static final int constructor = 0xa7a43b17;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            title = stream.readString(exception);
            short_name = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(title);
            stream.writeString(short_name);
        }
    }

    public static class TL_stickerSet extends StickerSet {
        public static final int constructor = 0x2dd14edc;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            archived = hasFlag(flags, FLAG_1);
            official = hasFlag(flags, FLAG_2);
            masks = hasFlag(flags, FLAG_3);
            emojis = hasFlag(flags, FLAG_7);
            text_color = hasFlag(flags, FLAG_9);
            channel_emoji_status = hasFlag(flags, FLAG_10);
            creator = hasFlag(flags, FLAG_11);
            if (hasFlag(flags, FLAG_0)) {
                installed_date = stream.readInt32(exception);
            }
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            title = stream.readString(exception);
            short_name = stream.readString(exception);
            if (hasFlag(flags, FLAG_4)) {
                thumbs = Vector.deserialize(stream, (s, c, e) -> PhotoSize.TLdeserialize(0, 0, id, s, c, e), exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                thumb_dc_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                thumb_version = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                thumb_document_id = stream.readInt64(exception);
            }
            count = stream.readInt32(exception);
            hash = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, archived);
            flags = setFlag(flags, FLAG_2, official);
            flags = setFlag(flags, FLAG_3, masks);
            flags = setFlag(flags, FLAG_7, emojis);
            flags = setFlag(flags, FLAG_9, text_color);
            flags = setFlag(flags, FLAG_10, channel_emoji_status);
            flags = setFlag(flags, FLAG_11, creator);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(installed_date);
            }
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(title);
            stream.writeString(short_name);
            if (hasFlag(flags, FLAG_4)) {
                Vector.serialize(stream, thumbs);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(thumb_dc_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(thumb_version);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(thumb_document_id);
            }
            stream.writeInt32(count);
            stream.writeInt32(hash);
        }
    }

    public static class TL_stickerSet_layer143 extends TL_stickerSet {
        public static final int constructor = 0xd7df217a;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            archived = hasFlag(flags, FLAG_1);
            official = hasFlag(flags, FLAG_2);
            masks = hasFlag(flags, FLAG_3);
            emojis = hasFlag(flags, FLAG_7);
            if (hasFlag(flags, FLAG_0)) {
                installed_date = stream.readInt32(exception);
            }
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            title = stream.readString(exception);
            short_name = stream.readString(exception);
            if (hasFlag(flags, FLAG_4)) {
                thumbs = Vector.deserialize(stream, (s, c, e) -> PhotoSize.TLdeserialize(0, 0, id, s, c, e), exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                thumb_dc_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                thumb_version = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                thumb_document_id = stream.readInt64(exception);
            }
            count = stream.readInt32(exception);
            hash = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, archived);
            flags = setFlag(flags, FLAG_2, official);
            flags = setFlag(flags, FLAG_3, masks);
            flags = setFlag(flags, FLAG_7, emojis);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(installed_date);
            }
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(title);
            stream.writeString(short_name);
            if (hasFlag(flags, FLAG_4)) {
                Vector.serialize(stream, thumbs);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(thumb_dc_id);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(thumb_version);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(thumb_document_id);
            }
            stream.writeInt32(count);
            stream.writeInt32(hash);
        }
    }

    public static class TL_stickerSet_layer96 extends TL_stickerSet {
        public static final int constructor = 0x5585a139;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            archived = hasFlag(flags, FLAG_1);
            official = hasFlag(flags, FLAG_2);
            masks = hasFlag(flags, FLAG_3);
            if (hasFlag(flags, FLAG_0)) {
                installed_date = stream.readInt32(exception);
            }
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            title = stream.readString(exception);
            short_name = stream.readString(exception);
            count = stream.readInt32(exception);
            hash = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, archived);
            flags = setFlag(flags, FLAG_2, official);
            flags = setFlag(flags, FLAG_3, masks);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(installed_date);
            }
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(title);
            stream.writeString(short_name);
            stream.writeInt32(count);
            stream.writeInt32(hash);
        }
    }

    public static class TL_stickerSet_layer97 extends TL_stickerSet {
        public static final int constructor = 0x6a90bcb7;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            archived = hasFlag(flags, FLAG_1);
            official = hasFlag(flags, FLAG_2);
            masks = hasFlag(flags, FLAG_3);
            if (hasFlag(flags, FLAG_0)) {
                installed_date = stream.readInt32(exception);
            }
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            title = stream.readString(exception);
            short_name = stream.readString(exception);
            if (hasFlag(flags, FLAG_4)) {
                PhotoSize thumb = PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (thumb != null) {
                    thumbs.add(thumb);
                }
            }
            count = stream.readInt32(exception);
            hash = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, archived);
            flags = setFlag(flags, FLAG_2, official);
            flags = setFlag(flags, FLAG_3, masks);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(installed_date);
            }
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(title);
            stream.writeString(short_name);
            if (hasFlag(flags, FLAG_4)) {
                thumbs.get(0).serializeToStream(stream);
            }
            stream.writeInt32(count);
            stream.writeInt32(hash);
        }
    }

    public static class TL_stickerSet_layer126 extends TL_stickerSet {
        public static final int constructor = 0x40e237a8;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            archived = hasFlag(flags, FLAG_1);
            official = hasFlag(flags, FLAG_2);
            masks = hasFlag(flags, FLAG_3);
            if (hasFlag(flags, FLAG_0)) {
                installed_date = stream.readInt32(exception);
            }
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            title = stream.readString(exception);
            short_name = stream.readString(exception);
            if (hasFlag(flags, FLAG_4)) {
                thumbs = Vector.deserialize(stream, PhotoSize::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                thumb_dc_id = stream.readInt32(exception);
            }
            count = stream.readInt32(exception);
            hash = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, archived);
            flags = setFlag(flags, FLAG_2, official);
            flags = setFlag(flags, FLAG_3, masks);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(installed_date);
            }
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(title);
            stream.writeString(short_name);
            if (hasFlag(flags, FLAG_4)) {
                Vector.serialize(stream, thumbs);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(thumb_dc_id);
            }
            stream.writeInt32(count);
            stream.writeInt32(hash);
        }
    }

    public static class TL_stickerSet_layer121 extends TL_stickerSet {
        public static final int constructor = 0xeeb46f27;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            archived = hasFlag(flags, FLAG_1);
            official = hasFlag(flags, FLAG_2);
            masks = hasFlag(flags, FLAG_3);
            if (hasFlag(flags, FLAG_0)) {
                installed_date = stream.readInt32(exception);
            }
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            title = stream.readString(exception);
            short_name = stream.readString(exception);
            if (hasFlag(flags, FLAG_4)) {
                PhotoSize thumb = PhotoSize.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (thumb != null) {
                    thumbs.add(thumb);
                }
            }
            if (hasFlag(flags, FLAG_4)) {
                thumb_dc_id = stream.readInt32(exception);
            }
            count = stream.readInt32(exception);
            hash = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, archived);
            flags = setFlag(flags, FLAG_2, official);
            flags = setFlag(flags, FLAG_3, masks);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(installed_date);
            }
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(title);
            stream.writeString(short_name);
            if (hasFlag(flags, FLAG_4)) {
                thumbs.get(0).serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(thumb_dc_id);
            }
            stream.writeInt32(count);
            stream.writeInt32(hash);
        }
    }

    public static class TL_stickerSet_layer75 extends TL_stickerSet {
        public static final int constructor = 0xcd303b41;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            installed = hasFlag(flags, FLAG_0);
            archived = hasFlag(flags, FLAG_1);
            official = hasFlag(flags, FLAG_2);
            masks = hasFlag(flags, FLAG_3);
            id = stream.readInt64(exception);
            access_hash = stream.readInt64(exception);
            title = stream.readString(exception);
            short_name = stream.readString(exception);
            count = stream.readInt32(exception);
            hash = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, installed);
            flags = setFlag(flags, FLAG_1, archived);
            flags = setFlag(flags, FLAG_2, official);
            flags = setFlag(flags, FLAG_3, masks);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(access_hash);
            stream.writeString(title);
            stream.writeString(short_name);
            stream.writeInt32(count);
            stream.writeInt32(hash);
        }
    }

    public static class TL_inputMessagesFilterPhotoVideoDocuments extends TLGen_MessagesFilter {
        public static final int constructor = 0xd95e73bb;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_messages_messageEmpty extends TLObject {
        public static final int constructor = 0x3f4e0648;

        public static TL_messages_messageEmpty TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_messages_messageEmpty result = TL_messages_messageEmpty.constructor != constructor ? null : new TL_messages_messageEmpty();
            return TLdeserialize(TL_messages_messageEmpty.class, result, stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_messageFwdHeader_layer68 extends TLGen_MessageFwdHeader_messageFwdHeader {
        public static final int constructor = 0xc786ddcb;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                from_id = new TLGen_Peer_peerChannel();
                from_id.user_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_1)) {
                from_id = new TLGen_Peer_peerChannel();
                from_id.channel_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                channel_post = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32((int) from_id.user_id);
            }
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32((int) from_id.channel_id);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(channel_post);
            }
        }
    }

    public static class TL_messageFwdHeader_layer118 extends TLGen_MessageFwdHeader_messageFwdHeader {
        public static final int constructor = 0x353a686b;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                from_name = stream.readString(exception);
            }
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_1)) {
                from_id = new TLGen_Peer_peerChannel();
                from_id.channel_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                channel_post = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                post_author = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                saved_from_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                saved_from_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                psa_type = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32((int) from_id.user_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(from_name);
            }
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32((int) from_id.channel_id);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(channel_post);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(post_author);
            }
            if (hasFlag(flags, FLAG_4)) {
                saved_from_peer.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(saved_from_msg_id);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeString(psa_type);
            }
        }
    }

    public static class TL_messageFwdHeader_layer112 extends TLGen_MessageFwdHeader_messageFwdHeader {
        public static final int constructor = 0xec338270;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                from_name = stream.readString(exception);
            }
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_1)) {
                from_id = new TLGen_Peer_peerChannel();
                from_id.channel_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                channel_post = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                post_author = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                saved_from_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                saved_from_msg_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32((int) from_id.user_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(from_name);
            }
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32((int) from_id.channel_id);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(channel_post);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(post_author);
            }
            if (hasFlag(flags, FLAG_4)) {
                saved_from_peer.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(saved_from_msg_id);
            }
        }
    }

    public static class TL_messageFwdHeader_layer72 extends TLGen_MessageFwdHeader_messageFwdHeader {
        public static final int constructor = 0xfadff4ac;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_1)) {
                from_id = new TLGen_Peer_peerChannel();
                from_id.channel_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                channel_post = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                post_author = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32((int) from_id.user_id);
            }
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32((int) from_id.channel_id);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(channel_post);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(post_author);
            }
        }
    }

    public static class TL_messageFwdHeader_layer96 extends TLGen_MessageFwdHeader_messageFwdHeader {
        public static final int constructor = 0x559ebe6d;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_1)) {
                from_id = new TLGen_Peer_peerChannel();
                from_id.channel_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                channel_post = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                post_author = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                saved_from_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                saved_from_msg_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32((int) from_id.user_id);
            }
            stream.writeInt32(date);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32((int) from_id.channel_id);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32(channel_post);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(post_author);
            }
            if (hasFlag(flags, FLAG_4)) {
                saved_from_peer.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(saved_from_msg_id);
            }
        }
    }

    public static abstract class FileLocation extends TLObject {

        public int dc_id;
        public long volume_id;
        public int local_id;
        public long secret;
        public byte[] file_reference;
        public byte[] key;
        public byte[] iv;

        public static FileLocation TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            FileLocation result = null;
            switch (constructor) {
                case 0x7c596b46:
                    result = new TL_fileLocationUnavailable();
                    break;
                case 0x53d69076:
                    result = new TL_fileLocation_layer82();
                    break;
                case 0x91d11eb:
                    result = new TL_fileLocation_layer97();
                    break;
                case 0xbc7fc6cd:
                    result = new TL_fileLocationToBeDeprecated();
                    break;
                case 0x55555554:
                    result = new TL_fileEncryptedLocation();
                    break;
            }
            return TLdeserialize(FileLocation.class, result, stream, constructor, exception);
        }
    }

    public static class TL_fileLocationUnavailable extends FileLocation {
        public static final int constructor = 0x7c596b46;

        public void readParams(InputSerializedData stream, boolean exception) {
            volume_id = stream.readInt64(exception);
            local_id = stream.readInt32(exception);
            secret = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(volume_id);
            stream.writeInt32(local_id);
            stream.writeInt64(secret);
        }
    }

    public static class TL_fileLocation_layer82 extends TL_fileLocation_layer97 {
        public static final int constructor = 0x53d69076;

        public void readParams(InputSerializedData stream, boolean exception) {
            dc_id = stream.readInt32(exception);
            volume_id = stream.readInt64(exception);
            local_id = stream.readInt32(exception);
            secret = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(dc_id);
            stream.writeInt64(volume_id);
            stream.writeInt32(local_id);
            stream.writeInt64(secret);
        }
    }

    public static class TL_fileLocation_layer97 extends FileLocation {
        public static final int constructor = 0x91d11eb;

        public void readParams(InputSerializedData stream, boolean exception) {
            dc_id = stream.readInt32(exception);
            volume_id = stream.readInt64(exception);
            local_id = stream.readInt32(exception);
            secret = stream.readInt64(exception);
            file_reference = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(dc_id);
            stream.writeInt64(volume_id);
            stream.writeInt32(local_id);
            stream.writeInt64(secret);
            stream.writeByteArray(file_reference);
        }
    }

    public static class TL_fileLocationToBeDeprecated extends FileLocation {
        public static final int constructor = 0xbc7fc6cd;

        public void readParams(InputSerializedData stream, boolean exception) {
            volume_id = stream.readInt64(exception);
            local_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(volume_id);
            stream.writeInt32(local_id);
        }
    }

    public static class TL_fileEncryptedLocation extends FileLocation {
        public static final int constructor = 0x55555554;

        public void readParams(InputSerializedData stream, boolean exception) {
            dc_id = stream.readInt32(exception);
            volume_id = stream.readInt64(exception);
            local_id = stream.readInt32(exception);
            secret = stream.readInt64(exception);
            key = stream.readByteArray(exception);
            iv = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(dc_id);
            stream.writeInt64(volume_id);
            stream.writeInt32(local_id);
            stream.writeInt64(secret);
            stream.writeByteArray(key);
            stream.writeByteArray(iv);
        }
    }

    public static abstract class PhotoSize extends TLObject {
        public String type;
        public FileLocation location;
        public int w;
        public int h;
        public int size;
        public byte[] bytes;

        public int gradientTopColor, gradientBottomColor; //custom

        public static PhotoSize TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(0, 0, 0, stream, constructor, exception);
        }

        public static PhotoSize TLdeserialize(long photo_id, long document_id, long sticker_set_id, InputSerializedData stream, int constructor, boolean exception) {
            PhotoSize result = null;
            switch (constructor) {
                case 0xd8214d41:
                    result = new TL_photoPathSize();
                    break;
                case 0x77bfb61b:
                    result = new TL_photoSize_layer127();
                    break;
                case 0xe17e23c:
                    result = new TL_photoSizeEmpty();
                    break;
                case 0x5aa86a51:
                    result = new TL_photoSizeProgressive_layer127();
                    break;
                case 0xe0b0bc2e:
                    result = new TL_photoStrippedSize();
                    break;
                case 0xe9a734fa:
                    result = new TL_photoCachedSize_layer127();
                    break;
                case 0x75c78e60:
                    result = new TL_photoSize();
                    break;
                case 0x21e1ad6:
                    result = new TL_photoCachedSize();
                    break;
                case 0xfa3efb95:
                    result = new TL_photoSizeProgressive();
                    break;
            }
            result = TLdeserialize(PhotoSize.class, result, stream, constructor, exception);
            if (result != null && result.location == null) {
                if (!TextUtils.isEmpty(result.type) && (photo_id != 0 || document_id != 0 || sticker_set_id != 0)) {
                    result.location = new TL_fileLocationToBeDeprecated();
                    if (photo_id != 0) {
                        result.location.volume_id = -photo_id;
                        result.location.local_id = result.type.charAt(0);
                    } else if (document_id != 0) {
                        result.location.volume_id = -document_id;
                        result.location.local_id = 1000 + result.type.charAt(0);
                    } else if (sticker_set_id != 0) {
                        result.location.volume_id = -sticker_set_id;
                        result.location.local_id = 2000 + result.type.charAt(0);
                    }
                } else {
                    result.location = new TL_fileLocationUnavailable();
                }
            }
            return result;
        }
    }

    public static class TL_photoStrippedSize extends PhotoSize {
        public static final int constructor = 0xe0b0bc2e;

        public void readParams(InputSerializedData stream, boolean exception) {
            type = stream.readString(exception);
            bytes = stream.readByteArray(exception);
            w = h = 50;
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(type);
            stream.writeByteArray(bytes);
        }
    }

    public static class TL_photoSizeProgressive_layer127 extends TL_photoSizeProgressive {
        public static final int constructor = 0x5aa86a51;

        public void readParams(InputSerializedData stream, boolean exception) {
            type = stream.readString(exception);
            location = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            sizes = Vector.deserializeInt(stream, exception);
            if (!sizes.isEmpty()) {
                size = sizes.get(sizes.size() - 1);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(type);
            location.serializeToStream(stream);
            stream.writeInt32(w);
            stream.writeInt32(h);
            Vector.serializeInt(stream, sizes);
        }
    }

    public static class TL_photoSize_layer127 extends TL_photoSize {
        public static final int constructor = 0x77bfb61b;

        public void readParams(InputSerializedData stream, boolean exception) {
            type = stream.readString(exception);
            location = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            size = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(type);
            location.serializeToStream(stream);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeInt32(size);
        }
    }

    public static class TL_photoSizeEmpty extends PhotoSize {
        public static final int constructor = 0xe17e23c;

        public void readParams(InputSerializedData stream, boolean exception) {
            type = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(type);
        }
    }

    public static class TL_photoCachedSize_layer127 extends TL_photoCachedSize {
        public static final int constructor = 0xe9a734fa;

        public void readParams(InputSerializedData stream, boolean exception) {
            type = stream.readString(exception);
            location = FileLocation.TLdeserialize(stream, stream.readInt32(exception), exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            bytes = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(type);
            location.serializeToStream(stream);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeByteArray(bytes);
        }
    }

    public static class TL_photoSize extends PhotoSize {
        public static final int constructor = 0x75c78e60;

        public void readParams(InputSerializedData stream, boolean exception) {
            type = stream.readString(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            size = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(type);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeInt32(size);
        }
    }

    public static class TL_photoCachedSize extends PhotoSize {
        public static final int constructor = 0x21e1ad6;

        public void readParams(InputSerializedData stream, boolean exception) {
            type = stream.readString(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            bytes = stream.readByteArray(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(type);
            stream.writeInt32(w);
            stream.writeInt32(h);
            stream.writeByteArray(bytes);
        }
    }

    public static class TL_photoSizeProgressive extends PhotoSize {
        public static final int constructor = 0xfa3efb95;

        public ArrayList<Integer> sizes = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            type = stream.readString(exception);
            w = stream.readInt32(exception);
            h = stream.readInt32(exception);
            sizes = Vector.deserializeInt(stream, exception);
            if (!sizes.isEmpty()) {
                size = sizes.get(sizes.size() - 1);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(type);
            stream.writeInt32(w);
            stream.writeInt32(h);
            Vector.serializeInt(stream, sizes);
        }
    }

    public static class TL_chatInviteEmpty_layer122 extends TLGen_ExportedChatInvite {
        public static final int constructor = 0x69df3769;

        public void readParams(InputSerializedData stream, boolean exception) {

        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_chatInviteExported_layer122 extends TLGen_ExportedChatInvite_chatInviteExported {
        public static final int constructor = 0xfc2e05bc;

        public void readParams(InputSerializedData stream, boolean exception) {
            link = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(link);
        }
    }

    /** The message of an encrypted group call, in the end-to-end scheme. The calls send it as JSON. */
    public static class TL_groupCallMessage_layer216 extends TLGen_GroupCallMessage implements TLJsonBuilder.Serializable, TLJsonParser.Deserializable {
        public static final int constructor = 0x907ce88e;
        public static final String constructorName = "groupCallMessage";

        public long random_id;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            random_id = stream.readInt64(exception);
            message = TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(random_id);
            message.serializeToStream(stream);
        }

        public static TL_groupCallMessage_layer216 TLJsonDeserialize(TLJsonParser parser) {
            final String constructor = parser.readString("_");
            if (TextUtils.equals(constructor, constructorName)) {
                try {
                    final TL_groupCallMessage_layer216 result = new TL_groupCallMessage_layer216();
                    result.deserializeFromJson(parser);
                    return result;
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }

            return null;
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt64("random_id", random_id);
            builder.writeObject("message", message);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            random_id = parser.readInt64("random_id", 0);
            message = parser.readObject("message", TL_textWithEntities::TLJsonDeserialize);
            Objects.requireNonNull(message);
        }
    }

    public static class TL_textWithEntities extends TLObject implements TLJsonBuilder.Serializable, TLJsonParser.Deserializable {
        public static final int constructor = 0x751f3146;
        public static final String constructorName = "textWithEntities";

        public String text = "";
        public ArrayList<MessageEntity> entities = new ArrayList<>();

        public static TL_textWithEntities TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_textWithEntities result = TL_textWithEntities.constructor != constructor ? null : new TL_textWithEntities();
            return TLdeserialize(TL_textWithEntities.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            text = stream.readString(exception);
            entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            TlUtils.validateEntities(entities, text);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(text);
            Vector.serialize(stream, entities);
        }

        public static TL_textWithEntities TLJsonDeserialize(TLJsonParser parser) {
            final String constructor = parser.readString("_");
            if (TextUtils.equals(constructor, constructorName)) {
                try {
                    final TL_textWithEntities result = new TL_textWithEntities();
                    result.deserializeFromJson(parser);
                    return result;
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }

            return null;
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeString("text", text);
            builder.writeVector("entities", entities);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            text = parser.readString("text");
            entities = parser.readVector("entities", MessageEntity::TLJsonDeserialize);
            TlUtils.validateEntities(entities, text);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (this == obj) return true;
            if (obj instanceof TLRPC.TL_textWithEntities) {
                final TLRPC.TL_textWithEntities t = (TLRPC.TL_textWithEntities) obj;
                return TextUtils.equals(text, t.text) && MediaDataController.entitiesEqual(entities, t.entities);
            }
            if (obj instanceof String) {
                return entities.isEmpty() && TextUtils.equals(text, (String) obj);
            }
            return false;
        }
    }

    public static abstract class ReactionCount extends TLObject {

        public int flags;
        public int chosen_order;
        public boolean chosen; //custom
        public int lastDrawnPosition;
        public Reaction reaction;
        public int count;

        public static ReactionCount TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            ReactionCount result = null;
            switch (constructor) {
                case TL_reactionCount.constructor:
                    result = new TL_reactionCount();
                    break;
                case TL_reactionCount_layer144.constructor:
                    result = new TL_reactionCount_layer144();
                    break;
            }
            return TLdeserialize(ReactionCount.class, result, stream, constructor, exception);
        }
    }

    public static class TL_reactionCount extends ReactionCount {
        public static final int constructor = 0xa3d1cb80;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (chosen = hasFlag(flags, FLAG_0)) {
                chosen_order = stream.readInt32(exception);
            }
            reaction = Reaction.TLdeserialize(stream, stream.readInt32(exception), exception);
            count = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(chosen_order);
            }
            reaction.serializeToStream(stream);
            stream.writeInt32(count);
        }
    }

    public static class TL_reactionCount_layer144 extends TL_reactionCount {
        public static final int constructor = 0x6FB250D1;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            reaction = Reaction.TLdeserialize(stream, stream.readInt32(exception), exception);
            count = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            reaction.serializeToStream(stream);
            stream.writeInt32(count);
        }
    }

    public static class TL_userFull_layer162 extends TLGen_UserFull_userFull {
        public static final int constructor = 0x4fe1cc86;

        public ArrayList<TL_premiumGiftOption> premium_gifts = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            blocked = hasFlag(flags, FLAG_0);
            phone_calls_available = hasFlag(flags, FLAG_4);
            phone_calls_private = hasFlag(flags, FLAG_5);
            can_pin_message = hasFlag(flags, FLAG_7);
            has_scheduled = hasFlag(flags, FLAG_12);
            video_calls_available = hasFlag(flags, FLAG_13);
            voice_messages_forbidden = hasFlag(flags, FLAG_20);
            translations_disabled = hasFlag(flags, FLAG_23);
            stories_pinned_available = hasFlag(flags, FLAG_26);
            blocked_my_stories_from = hasFlag(flags, FLAG_27);
            id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_1)) {
                about = stream.readString(exception);
            }
            settings = TLGen_PeerSettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_21)) {
                personal_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                profile_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                fallback_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                bot_info = TLGen_BotInfo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            common_chats_count = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                ttl_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                this.theme = TLChatThemeHelper.ofEmoticon(stream.readString(exception));
            }
            if (hasFlag(flags, FLAG_16)) {
                private_forward_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                bot_group_admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                bot_broadcast_admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                premium_gifts = Vector.deserialize(stream, TL_premiumGiftOption::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_24)) {
                wallpaper = TLGen_WallPaper.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_25)) {
                stories = TLGen_PeerStories.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, blocked);
            flags = setFlag(flags, FLAG_4, phone_calls_available);
            flags = setFlag(flags, FLAG_5, phone_calls_private);
            flags = setFlag(flags, FLAG_7, can_pin_message);
            flags = setFlag(flags, FLAG_12, has_scheduled);
            flags = setFlag(flags, FLAG_13, video_calls_available);
            final String emoticon = TLChatThemeHelper.getEmoticon(theme);
            flags = setFlag(flags, FLAG_15, emoticon != null);
            flags = setFlag(flags, FLAG_20, voice_messages_forbidden);
            flags = setFlag(flags, FLAG_23, translations_disabled);
            flags = setFlag(flags, FLAG_26, stories_pinned_available);
            flags = setFlag(flags, FLAG_27, blocked_my_stories_from);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(about);
            }
            settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_21)) {
                personal_photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                profile_photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_22)) {
                fallback_photo.serializeToStream(stream);
            }
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                bot_info.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(pinned_msg_id);
            }
            stream.writeInt32(common_chats_count);
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(ttl_period);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeString(emoticon);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeString(private_forward_name);
            }
            if (hasFlag(flags, FLAG_17)) {
                bot_group_admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                bot_broadcast_admin_rights.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_19)) {
                Vector.serialize(stream, premium_gifts);
            }
            if (hasFlag(flags, FLAG_24)) {
                wallpaper.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_25)) {
                stories.serializeToStream(stream);
            }
        }
    }

    public static class TL_userFull_layer134 extends TLGen_UserFull_userFull {
        public static final int constructor = 0xd697ff05;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            blocked = hasFlag(flags, FLAG_0);
            phone_calls_available = hasFlag(flags, FLAG_4);
            phone_calls_private = hasFlag(flags, FLAG_5);
            can_pin_message = hasFlag(flags, FLAG_7);
            has_scheduled = hasFlag(flags, FLAG_12);
            video_calls_available = hasFlag(flags, FLAG_13);
            user = TLGen_User.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_1)) {
                about = stream.readString(exception);
            }
            settings = TLGen_PeerSettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                profile_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                bot_info = TLGen_BotInfo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            common_chats_count = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                ttl_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                this.theme = TLChatThemeHelper.ofEmoticon(stream.readString(exception));
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, blocked);
            flags = setFlag(flags, FLAG_4, phone_calls_available);
            flags = setFlag(flags, FLAG_5, phone_calls_private);
            flags = setFlag(flags, FLAG_7, can_pin_message);
            flags = setFlag(flags, FLAG_12, has_scheduled);
            flags = setFlag(flags, FLAG_13, video_calls_available);
            final String emoticon = TLChatThemeHelper.getEmoticon(theme);
            flags = setFlag(flags, FLAG_15, emoticon != null);
            stream.writeInt32(flags);
            user.serializeToStream(stream);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(about);
            }
            settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                profile_photo.serializeToStream(stream);
            }
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                bot_info.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(pinned_msg_id);
            }
            stream.writeInt32(common_chats_count);
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(ttl_period);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeString(emoticon);
            }
        }
    }

    public static class TL_userFull_layer101 extends TLGen_UserFull_userFull {
        public static final int constructor = 0x745559cc;

        public TL_contacts_link_layer101 link;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            blocked = hasFlag(flags, FLAG_0);
            phone_calls_available = hasFlag(flags, FLAG_4);
            phone_calls_private = hasFlag(flags, FLAG_5);
            can_pin_message = hasFlag(flags, FLAG_7);
            user = TLGen_User.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_1)) {
                about = stream.readString(exception);
            }
            link = TL_contacts_link_layer101.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                profile_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                bot_info = TLGen_BotInfo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            common_chats_count = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, blocked);
            flags = setFlag(flags, FLAG_4, phone_calls_available);
            flags = setFlag(flags, FLAG_5, phone_calls_private);
            flags = setFlag(flags, FLAG_7, can_pin_message);
            stream.writeInt32(flags);
            user.serializeToStream(stream);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(about);
            }
            link.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                profile_photo.serializeToStream(stream);
            }
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                bot_info.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(pinned_msg_id);
            }
            stream.writeInt32(common_chats_count);
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
        }
    }

    public static class TL_userFull_layer98 extends TLGen_UserFull_userFull {
        public static final int constructor = 0x8ea4a881;

        public TL_contacts_link_layer101 link;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            blocked = hasFlag(flags, FLAG_0);
            phone_calls_available = hasFlag(flags, FLAG_4);
            phone_calls_private = hasFlag(flags, FLAG_5);
            can_pin_message = hasFlag(flags, FLAG_7);
            user = TLGen_User.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_1)) {
                about = stream.readString(exception);
            }
            link = TL_contacts_link_layer101.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                profile_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                bot_info = TLGen_BotInfo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            common_chats_count = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, blocked);
            flags = setFlag(flags, FLAG_4, phone_calls_available);
            flags = setFlag(flags, FLAG_5, phone_calls_private);
            flags = setFlag(flags, FLAG_7, can_pin_message);
            stream.writeInt32(flags);
            user.serializeToStream(stream);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(about);
            }
            link.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                profile_photo.serializeToStream(stream);
            }
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                bot_info.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(pinned_msg_id);
            }
            stream.writeInt32(common_chats_count);
        }
    }

    public static class TL_userFull_layer131 extends TLGen_UserFull_userFull {
        public static final int constructor = 0x139a9a77;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            blocked = hasFlag(flags, FLAG_0);
            phone_calls_available = hasFlag(flags, FLAG_4);
            phone_calls_private = hasFlag(flags, FLAG_5);
            can_pin_message = hasFlag(flags, FLAG_7);
            has_scheduled = hasFlag(flags, FLAG_12);
            video_calls_available = hasFlag(flags, FLAG_13);
            user = TLGen_User.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_1)) {
                about = stream.readString(exception);
            }
            settings = TLGen_PeerSettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                profile_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                bot_info = TLGen_BotInfo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            common_chats_count = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                ttl_period = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, blocked);
            flags = setFlag(flags, FLAG_4, phone_calls_available);
            flags = setFlag(flags, FLAG_5, phone_calls_private);
            flags = setFlag(flags, FLAG_7, can_pin_message);
            flags = setFlag(flags, FLAG_12, has_scheduled);
            flags = setFlag(flags, FLAG_13, video_calls_available);
            stream.writeInt32(flags);
            user.serializeToStream(stream);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(about);
            }
            settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                profile_photo.serializeToStream(stream);
            }
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                bot_info.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(pinned_msg_id);
            }
            stream.writeInt32(common_chats_count);
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(ttl_period);
            }
        }
    }

    public static class TL_userFull_layer123 extends TLGen_UserFull_userFull {
        public static final int constructor = 0xedf17c12;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            blocked = hasFlag(flags, FLAG_0);
            phone_calls_available = hasFlag(flags, FLAG_4);
            phone_calls_private = hasFlag(flags, FLAG_5);
            can_pin_message = hasFlag(flags, FLAG_7);
            has_scheduled = hasFlag(flags, FLAG_12);
            video_calls_available = hasFlag(flags, FLAG_13);
            user = TLGen_User.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_1)) {
                about = stream.readString(exception);
            }
            settings = TLGen_PeerSettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                profile_photo = Photo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                bot_info = TLGen_BotInfo.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                pinned_msg_id = stream.readInt32(exception);
            }
            common_chats_count = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_11)) {
                folder_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, blocked);
            flags = setFlag(flags, FLAG_4, phone_calls_available);
            flags = setFlag(flags, FLAG_5, phone_calls_private);
            flags = setFlag(flags, FLAG_7, can_pin_message);
            flags = setFlag(flags, FLAG_12, has_scheduled);
            stream.writeInt32(flags);
            user.serializeToStream(stream);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(about);
            }
            settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                profile_photo.serializeToStream(stream);
            }
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                bot_info.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt32(pinned_msg_id);
            }
            stream.writeInt32(common_chats_count);
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32(folder_id);
            }
        }
    }

    public static class TL_wallPaper_layer94 extends TLGen_WallPaper_wallPaper {
        public static final int constructor = 0xf04f91ec;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            isDefault = hasFlag(flags, FLAG_1);
            access_hash = stream.readInt64(exception);
            slug = stream.readString(exception);
            document = Document.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            flags = setFlag(flags, FLAG_0, creator);
            flags = setFlag(flags, FLAG_1, isDefault);
            stream.writeInt32(flags);
            stream.writeInt64(access_hash);
            stream.writeString(slug);
            document.serializeToStream(stream);
        }
    }

    public static class TL_wallPaperNoFile_layer128 extends TLGen_WallPaper_wallPaperNoFile {
        public static final int constructor = 0x8af40b25;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            isDefault = hasFlag(flags, FLAG_1);
            dark = hasFlag(flags, FLAG_4);
            if (hasFlag(flags, FLAG_2)) {
                settings = TLGen_WallPaperSettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, isDefault);
            flags = setFlag(flags, FLAG_4, dark);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_2)) {
                settings.serializeToStream(stream);
            }
        }
    }

    public static abstract class EmojiStatus extends TLObject {

        public int until;

        public static EmojiStatus TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            EmojiStatus result = null;
            switch (constructor) {
                case TL_emojiStatusEmpty.constructor:
                    result = new TL_emojiStatusEmpty();
                    break;
                case TL_emojiStatus.constructor:
                    result = new TL_emojiStatus();
                    break;
                case TL_emojiStatusCollectible.constructor:
                    result = new TL_emojiStatusCollectible();
                    break;
                case TL_inputEmojiStatusCollectible.constructor:
                    result = new TL_inputEmojiStatusCollectible();
                    break;
                case TL_emojiStatus_layer197.constructor:
                    result = new TL_emojiStatus_layer197();
                    break;
                case TL_emojiStatusUntil_layer197.constructor:
                    result = new TL_emojiStatusUntil_layer197();
                    break;
            }
            result = TLdeserialize(EmojiStatus.class, result, stream, constructor, exception);
            if (result instanceof TL_emojiStatusUntil_layer197) {
                final TL_emojiStatusUntil_layer197 oldUntil = (TL_emojiStatusUntil_layer197) result;
                final TL_emojiStatus newUntil = new TL_emojiStatus();
                newUntil.document_id = oldUntil.document_id;
                newUntil.flags |= 1;
                newUntil.until = oldUntil.until;
                result = newUntil;
            }
            return result;
        }
    }

    public static class TL_emojiStatusEmpty extends EmojiStatus {
        public static final int constructor = 0x2de11aae;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_emojiStatus extends EmojiStatus {
        public static final int constructor = 0xe7ff068a;

        public int flags;
        public long document_id;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            document_id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                until = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(document_id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(until);
            }
        }
    }

    public static class TL_emojiStatus_layer197 extends TL_emojiStatus {
        public static final int constructor = 0x929b619d;

        public void readParams(InputSerializedData stream, boolean exception) {
            document_id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(document_id);
        }
    }

    public static class TL_emojiStatusUntil_layer197 extends EmojiStatus {
        public static final int constructor = 0xfa30a8c7;

        public long document_id;
        public int until;

        public void readParams(InputSerializedData stream, boolean exception) {
            document_id = stream.readInt64(exception);
            until = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(document_id);
            stream.writeInt32(until);
        }
    }

    public static class TL_emojiStatusCollectible extends EmojiStatus {
        public static final int constructor = 0x7184603b;

        public int flags;
        public long collectible_id;
        public long document_id;
        public String title;
        public String slug;
        public long pattern_document_id;
        public int center_color;
        public int edge_color;
        public int pattern_color;
        public int text_color;
        public int until;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            collectible_id = stream.readInt64(exception);
            document_id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            pattern_document_id = stream.readInt64(exception);
            center_color = stream.readInt32(exception);
            edge_color = stream.readInt32(exception);
            pattern_color = stream.readInt32(exception);
            text_color = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                until = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(collectible_id);
            stream.writeInt64(document_id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt64(pattern_document_id);
            stream.writeInt32(center_color);
            stream.writeInt32(edge_color);
            stream.writeInt32(pattern_color);
            stream.writeInt32(text_color);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(until);
            }
        }
    }

    public static class TL_inputEmojiStatusCollectible extends EmojiStatus {
        public static final int constructor = 0x7141dbf;

        public int flags;
        public long collectible_id;
        public int until;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            collectible_id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_0)) {
                until = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(collectible_id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(until);
            }
        }
    }

    public static class TL_decryptedMessageLayer extends TLObject {
        public static final int constructor = 0x1be31789;

        public byte[] random_bytes;
        public int layer;
        public int in_seq_no;
        public int out_seq_no;
        public DecryptedMessage message;

        public static TL_decryptedMessageLayer TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_decryptedMessageLayer result = TL_decryptedMessageLayer.constructor != constructor ? null : new TL_decryptedMessageLayer();
            return TLdeserialize(TL_decryptedMessageLayer.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            random_bytes = stream.readByteArray(exception);
            layer = stream.readInt32(exception);
            in_seq_no = stream.readInt32(exception);
            out_seq_no = stream.readInt32(exception);
            message = DecryptedMessage.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeByteArray(random_bytes);
            stream.writeInt32(layer);
            stream.writeInt32(in_seq_no);
            stream.writeInt32(out_seq_no);
            message.serializeToStream(stream);
        }
    }

    public static abstract class Reaction extends TLObject {

        public long tag_long_id; // custom

        public static Reaction TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            Reaction result = null;
            switch (constructor) {
                case 0x8935fc73:
                    result = new TL_reactionCustomEmoji();
                    break;
                case 0x79f5d419:
                    result = new TL_reactionEmpty();
                    break;
                case 0x1b2286b8:
                    result = new TL_reactionEmoji();
                    break;
                case TL_reactionPaid.constructor:
                    result = new TL_reactionPaid();
                    break;
            }
            return TLdeserialize(Reaction.class, result, stream, constructor, exception);
        }

        public boolean equals(@Nullable Reaction other) {
            if (other == null)
                return false;
            if (this instanceof TL_reactionEmpty && other instanceof TL_reactionEmpty)
                return true;
            //if (this instanceof TL_reactionPaid && other instanceof TL_reactionPaid)
            //    return true;
            if (this instanceof TL_reactionEmoji && other instanceof TL_reactionEmoji)
                return TextUtils.equals(((TL_reactionEmoji) this).emoticon, ((TL_reactionEmoji) other).emoticon);
            if (this instanceof TL_reactionCustomEmoji && other instanceof TL_reactionCustomEmoji)
                return ((TL_reactionCustomEmoji) this).document_id == ((TL_reactionCustomEmoji) other).document_id;
            return false;
        }
    }

    public static class TL_reactionCustomEmoji extends Reaction {
        public static final int constructor = 0x8935fc73;

        public long document_id;

        public void readParams(InputSerializedData stream, boolean exception) {
            document_id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(document_id);
        }
    }

    public static class TL_reactionEmpty extends Reaction {
        public static final int constructor = 0x79f5d419;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_reactionPaid extends Reaction {
        public static final int constructor = 0x523da4eb;

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_reactionEmoji extends Reaction {
        public static final int constructor = 0x1b2286b8;

        public String emoticon;

        public void readParams(InputSerializedData stream, boolean exception) {
            emoticon = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(emoticon);
        }
    }

    public static class TL_messages_sendMessage extends TLMethod<TLGen_Updates> {
        public static final int constructor = 0xfef48f62;

        public int flags;
        public boolean no_webpage;
        public boolean silent;
        public boolean background;
        public boolean clear_draft;
        public boolean noforwards;
        public boolean update_stickersets_order;
        public boolean invert_media;
        public boolean allow_paid_floodskip;
        public TLGen_InputPeer peer;
        public TLGen_InputReplyTo reply_to;
        public String message;
        public long random_id;
        public ReplyMarkup reply_markup;
        public ArrayList<MessageEntity> entities = new ArrayList<>();
        public int schedule_date;
        public int schedule_repeat_period;
        public TLGen_InputPeer send_as;
        public TLGen_InputQuickReplyShortcut quick_reply_shortcut;
        public long effect;
        public long allow_paid_stars;
        public TLGen_SuggestedPost suggested_post;
        public TLGen_InputRichMessage rich_message;

        public long ephemeralReceiverBotId; // custom

        @Override
        public String getName() {
            return "messages.sendMessage";
        }

        @Override
        public TLGen_Updates deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLGen_Updates.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (ephemeralReceiverBotId != 0) {
                // safety: send ephemeral message to nobody and crash for debug builds
                peer = new TLGen_InputPeer_inputPeerEmpty();
                if (BuildConfig.DEBUG_PRIVATE_VERSION) {
                    throw new IllegalStateException("ephemeral unsupported");
                }
            }

            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, no_webpage);
            flags = setFlag(flags, FLAG_5, silent);
            flags = setFlag(flags, FLAG_6, background);
            flags = setFlag(flags, FLAG_7, clear_draft);
            flags = setFlag(flags, FLAG_14, noforwards);
            flags = setFlag(flags, FLAG_15, update_stickersets_order);
            flags = setFlag(flags, FLAG_16, invert_media);
            flags = setFlag(flags, FLAG_19, allow_paid_floodskip);
            flags = setFlag(flags, FLAG_22, suggested_post != null);
            flags = setFlag(flags, FLAG_23, rich_message != null);
            stream.writeInt32(flags);
            peer.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                reply_to.serializeToStream(stream);
            }
            stream.writeString(message);
            stream.writeInt64(random_id);
            if (hasFlag(flags, FLAG_2)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_3)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(schedule_date);
            }
            if (hasFlag(flags, FLAG_24)) {
                stream.writeInt32(schedule_repeat_period);
            }
            if (hasFlag(flags, FLAG_13)) {
                send_as.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                quick_reply_shortcut.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                stream.writeInt64(effect);
            }
            if (hasFlag(flags, FLAG_21)) {
                stream.writeInt64(allow_paid_stars);
            }
            if (hasFlag(flags, FLAG_22)) {
                suggested_post.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_23)) {
                rich_message.serializeToStream(stream);
            }
        }
    }

    public static class TL_messages_sendMedia extends TLMethod<TLGen_Updates> {
        public static final int constructor = 0x57af76ca;

        public int flags;
        public boolean silent;
        public boolean background;
        public boolean clear_draft;
        public boolean noforwards;
        public boolean update_stickersets_order;
        public boolean invert_media;
        public TLGen_InputPeer peer;
        public TLGen_InputReplyTo reply_to;
        public InputMedia media;
        public String message;
        public boolean transcribed;
        public ArrayList<TLGen_TranscriptionTimestamp> transcription_timestamps;
        public long random_id;
        public ReplyMarkup reply_markup;
        public ArrayList<MessageEntity> entities = new ArrayList<>();
        public int schedule_date;
        public int schedule_repeat_period;
        public TLGen_InputPeer send_as;
        public TLGen_InputQuickReplyShortcut quick_reply_shortcut;
        public long effect;
        public long allow_paid_stars;
        public TLGen_SuggestedPost suggested_post;

        public long ephemeralReceiverBotId; // custom

        @Override
        public String getName() {
            return "messages.sendMedia";
        }

        @Override
        public TLGen_Updates deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLGen_Updates.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (ephemeralReceiverBotId != 0) {
                // safety: send ephemeral message to nobody and crash for debug builds
                peer = new TLGen_InputPeer_inputPeerEmpty();
                if (BuildConfig.DEBUG_PRIVATE_VERSION) {
                    throw new IllegalStateException("ephemeral unsupported");
                }
            }

            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_5, silent);
            flags = setFlag(flags, FLAG_6, background);
            flags = setFlag(flags, FLAG_7, clear_draft);
            flags = setFlag(flags, FLAG_14, noforwards);
            flags = setFlag(flags, FLAG_15, update_stickersets_order);
            flags = setFlag(flags, FLAG_16, invert_media);
            flags = setFlag(flags, FLAG_22, suggested_post != null);
            flags = setFlag(flags, FLAG_25, transcribed);
            flags = setFlag(flags, FLAG_26, transcription_timestamps != null);
            stream.writeInt32(flags);
            peer.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                reply_to.serializeToStream(stream);
            }
            media.serializeToStream(stream);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_26)) {
                Vector.serialize(stream, transcription_timestamps);
            }
            stream.writeInt64(random_id);
            if (hasFlag(flags, FLAG_2)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_3)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(schedule_date);
            }
            if (hasFlag(flags, FLAG_24)) {
                stream.writeInt32(schedule_repeat_period);
            }
            if (hasFlag(flags, FLAG_13)) {
                send_as.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_17)) {
                quick_reply_shortcut.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_18)) {
                stream.writeInt64(effect);
            }
            if (hasFlag(flags, FLAG_21)) {
                stream.writeInt64(allow_paid_stars);
            }
            if (hasFlag(flags, FLAG_22)) {
                suggested_post.serializeToStream(stream);
            }
        }
    }

    public static class TL_messages_getStatsURL extends TLMethod<TLGen_StatsURL> {
        public static final int constructor = 0x812c2ae6;

        public int flags;
        public boolean dark;
        public TLGen_InputPeer peer;
        public String params;

        @Override
        public String getName() {
            return "messages.getStatsURL";
        }

        @Override
        public TLGen_StatsURL deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLGen_StatsURL.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, dark);
            stream.writeInt32(flags);
            peer.serializeToStream(stream);
            stream.writeString(params);
        }
    }

    //manually created

    public static class TL_photoPathSize extends PhotoSize {
        public static final int constructor = 0xd8214d41;
        public Path svgPath;

        public void readParams(InputSerializedData stream, boolean exception) {
            type = stream.readString(exception);
            bytes = stream.readByteArray(exception);
            w = h = 512;
            svgPath = SvgHelper.doPath(SvgHelper.decompress(bytes));
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(type);
            stream.writeByteArray(bytes);
        }
    }

    //MessageMedia start
    public static abstract class MessageMedia extends TLObject {
        public byte[] bytes;
        public Audio audio_unused;
        public int flags;
        public boolean shipping_address_requested;
        public Photo photo;
        public TLGen_GeoPoint geo;
        public int heading;
        public String currency;
        public String description;
        public int receipt_msg_id;
        public long total_amount;
        public String start_param;
        public String title;
        public String address;
        public String provider;
        public String venue_id;
        public Video video_unused;
        public Document document;
        public ArrayList<Document> alt_documents = new ArrayList<>();
        public Photo video_cover;
        public int video_timestamp;
        public String captionLegacy;
        public TLGen_Game game;
        public String phone_number;
        public String first_name;
        public String last_name;
        public String vcard;
        public long user_id;
        public TLGen_WebPage webpage;
        public String venue_type;
        public boolean test;
        public int period;
        public int ttl_seconds;
        public int proximity_notification_radius;
        public boolean nopremium;
        public boolean spoiler;
        public int id;
        public TL_stories.StoryItem storyItem;
        public boolean via_mention;
        public TLGen_Peer peer;
        public boolean force_large_media;
        public boolean force_small_media;
        public boolean manual;
        public boolean safe;
        public boolean video;
        public boolean round;
        public boolean voice;
        public boolean live_photo;
        public long stars_amount;
        public ArrayList<TLGen_MessageExtendedMedia> extended_media = new ArrayList<>();
        public String attachPath; //custom for bot previews

        public static MessageMedia TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            MessageMedia result = null;
            switch (constructor) {
                case 0x29632a36:
                    result = new TL_messageMediaUnsupported_old();
                    break;
                case 0xc6b68300:
                    result = new TL_messageMediaAudio_layer45();
                    break;
                case 0xc8c45a2a:
                    result = new TL_messageMediaPhoto_old();
                    break;
                case 0x84551347:
                    result = new TL_messageMediaInvoice_layer145();
                    break;
                case 0xf6a548d3:
                    result = new TL_messageMediaInvoice();
                    break;
                case 0x9f84f49e:
                    result = new TL_messageMediaUnsupported();
                    break;
                case 0x3ded6320:
                    result = new TL_messageMediaEmpty();
                    break;
                case 0x68cb6283:
                    result = new TL_messageMediaStory();
                    break;
                case 0xcbb20d88:
                    result = new TL_messageMediaStory_layer162();
                    break;
                case 0xc79aee1d:
                    result = new MessageMediaStoryFull(); //custom
                    break;
                case 0xc79aee1f:
                    result = new MessageMediaStoryFull_old(); //custom
                    break;
                case 0x7912b71f:
                    result = new TL_messageMediaVenue_layer71();
                    break;
                case 0xb940c666:
                    result = new TL_messageMediaGeoLive();
                    break;
                case 0x7c3c2609:
                    result = new TL_messageMediaGeoLive_layer119();
                    break;
                case 0x2ec0533f:
                    result = new TL_messageMediaVenue();
                    break;
                case 0xa2d24290:
                    result = new TL_messageMediaVideo_old();
                    break;
                case 0x2fda2204:
                    result = new TL_messageMediaDocument_old();
                    break;
                case 0xf3e02ea8:
                    result = new TL_messageMediaDocument_layer68();
                    break;
                case 0xfdb19008:
                    result = new TL_messageMediaGame();
                    break;
                case 0x7c4414d3:
                    result = new TL_messageMediaDocument_layer74();
                    break;
                case 0x5e7d2f39:
                    result = new TL_messageMediaContact_layer81();
                    break;
                case TL_messageMediaPhoto.constructor:
                    result = new TL_messageMediaPhoto();
                    break;
                case TL_messageMediaPhoto_layer223.constructor:
                    result = new TL_messageMediaPhoto_layer223();
                    break;
                case TL_messageMediaPoll.constructor:
                    result = new TL_messageMediaPoll();
                    break;
                case TL_messageMediaPoll_layer223.constructor:
                    result = new TL_messageMediaPoll_layer223();
                    break;
                case TL_messageMediaGiveawayResults.constructor:
                    result = new TL_messageMediaGiveawayResults();
                    break;
                case TL_messageMediaGiveawayResults_layer186.constructor:
                    result = new TL_messageMediaGiveawayResults_layer186();
                    break;
                case TL_messageMediaGiveaway.constructor:
                    result = new TL_messageMediaGiveaway();
                    break;
                case TL_messageMediaGiveaway_layer186.constructor:
                    result = new TL_messageMediaGiveaway_layer186();
                    break;
                case TL_messageMediaGiveaway_layer167.constructor:
                    result = new TL_messageMediaGiveaway_layer167();
                    break;
                case TL_messageMediaPaidMedia.constructor:
                    result = new TL_messageMediaPaidMedia();
                    break;
                case TL_messageMediaToDo.constructor:
                    result = new TL_messageMediaToDo();
                    break;
                case TL_messageMediaWidget.constructor:
                    result = new TL_messageMediaWidget();
                    break;
                case TL_messageMediaWidget_layer233.constructor:
                    result = new TL_messageMediaWidget_layer233();
                    break;
                case TL_messageMediaWidget_old.constructor:
                    result = new TL_messageMediaWidget_old();
                    break;
                case 0xb5223b0f:
                    result = new TL_messageMediaPhoto_layer74();
                    break;
                case 0x3d8ce53d:
                    result = new TL_messageMediaPhoto_layer68();
                    break;
                case 0x5bcf1675:
                    result = new TL_messageMediaVideo_layer45();
                    break;
                case TL_messageMediaDice.constructor:
                    result = new TL_messageMediaDice();
                    break;
                case TL_messageMediaDice_layer220.constructor:
                    result = new TL_messageMediaDice_layer220();
                    break;
                case TL_messageMediaDice_layer111.constructor:
                    result = new TL_messageMediaDice_layer111();
                    break;
                case 0x56e0d474:
                    result = new TL_messageMediaGeo();
                    break;
                case 0xa32dd600:
                    result = new TL_messageMediaWebPage_layer165();
                    break;
                case 0xddf10c3b:
                    result = new TL_messageMediaWebPage();
                    break;
                case TL_messageMediaDocument.constructor:
                    result = new TL_messageMediaDocument();
                    break;
                case TL_messageMediaDocument_layer197_2.constructor:
                    result = new TL_messageMediaDocument_layer197_2();
                    break;
                case TL_messageMediaDocument_layer197.constructor:
                    result = new TL_messageMediaDocument_layer197();
                    break;
                case TL_messageMediaDocument_layer187.constructor:
                    result = new TL_messageMediaDocument_layer187();
                    break;
                case 0x9cb070d7:
                    result = new TL_messageMediaDocument_layer159();
                    break;
                case 0xcbf24940:
                    result = new TL_messageMediaContact_layer131();
                    break;
                case 0x70322949:
                    result = new TL_messageMediaContact();
                    break;
                case TL_messageMediaVideoStream.constructor:
                    result = new TL_messageMediaVideoStream();
                    break;
            }

            result = TLdeserialize(MessageMedia.class, result, stream, constructor, exception);
            if (result != null && result.video_unused != null) {
                TL_messageMediaDocument mediaDocument = new TL_messageMediaDocument();
                if (result.video_unused instanceof TL_videoEncrypted) {
                    mediaDocument.document = new TL_documentEncrypted();
                    mediaDocument.document.key = result.video_unused.key;
                    mediaDocument.document.iv = result.video_unused.iv;
                } else {
                    mediaDocument.document = new TL_document();
                }
                mediaDocument.flags = 3;
                mediaDocument.document.file_reference = new byte[0];
                mediaDocument.document.id = result.video_unused.id;
                mediaDocument.document.access_hash = result.video_unused.access_hash;
                mediaDocument.document.date = result.video_unused.date;
                if (result.video_unused.mime_type != null) {
                    mediaDocument.document.mime_type = result.video_unused.mime_type;
                } else {
                    mediaDocument.document.mime_type = "video/mp4";
                }
                mediaDocument.document.size = result.video_unused.size;
                mediaDocument.document.thumbs.add(result.video_unused.thumb);
                mediaDocument.document.dc_id = result.video_unused.dc_id;
                mediaDocument.captionLegacy = result.captionLegacy;
                TL_documentAttributeVideo attributeVideo = new TL_documentAttributeVideo();
                attributeVideo.w = result.video_unused.w;
                attributeVideo.h = result.video_unused.h;
                attributeVideo.duration = result.video_unused.duration;
                mediaDocument.document.attributes.add(attributeVideo);
                result = mediaDocument;
                if (mediaDocument.captionLegacy == null) {
                    mediaDocument.captionLegacy = "";
                }
            } else if (result != null && result.audio_unused != null) {
                TL_messageMediaDocument mediaDocument = new TL_messageMediaDocument();
                if (result.audio_unused instanceof TL_audioEncrypted) {
                    mediaDocument.document = new TL_documentEncrypted();
                    mediaDocument.document.key = result.audio_unused.key;
                    mediaDocument.document.iv = result.audio_unused.iv;
                } else {
                    mediaDocument.document = new TL_document();
                }
                mediaDocument.flags = 3;
                mediaDocument.document.file_reference = new byte[0];
                mediaDocument.document.id = result.audio_unused.id;
                mediaDocument.document.access_hash = result.audio_unused.access_hash;
                mediaDocument.document.date = result.audio_unused.date;
                if (result.audio_unused.mime_type != null) {
                    mediaDocument.document.mime_type = result.audio_unused.mime_type;
                } else {
                    mediaDocument.document.mime_type = "audio/ogg";
                }
                mediaDocument.document.size = result.audio_unused.size;
                TL_photoSizeEmpty thumb = new TL_photoSizeEmpty();
                thumb.type = "s";
                mediaDocument.document.thumbs.add(thumb);
                mediaDocument.document.dc_id = result.audio_unused.dc_id;
                mediaDocument.captionLegacy = result.captionLegacy;
                TL_documentAttributeAudio attributeAudio = new TL_documentAttributeAudio();
                attributeAudio.duration = result.audio_unused.duration;
                attributeAudio.voice = true;
                mediaDocument.document.attributes.add(attributeAudio);
                result = mediaDocument;
                if (mediaDocument.captionLegacy == null) {
                    mediaDocument.captionLegacy = "";
                }
            }
            return result;
        }
    }
    //MessageMedia end

    //EncryptedChat start
    public static abstract class EncryptedChat extends TLObject {
        public int flags;
        public int folder_id;
        public int id;
        public long access_hash;
        public int date;
        public long admin_id;
        public long participant_id;
        public byte[] g_a;
        public byte[] nonce;
        public byte[] g_a_or_b;
        public long key_fingerprint;
        public boolean history_deleted;
        public byte[] a_or_b; //custom
        public byte[] auth_key; //custom
        public long user_id; //custom
        public int ttl; //custom
        public int layer; //custom
        public int seq_in; //custom
        public int seq_out; //custom
        public int in_seq_no; //custom
        public int mtproto_seq; //custom
        public byte[] key_hash; //custom
        public short key_use_count_in; //custom
        public short key_use_count_out; //custom
        public long exchange_id; //custom
        public int key_create_date; //custom
        public long future_key_fingerprint; //custom
        public byte[] future_auth_key; //custom

        public static EncryptedChat TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            EncryptedChat result = null;
            switch (constructor) {
                case 0xfda9a7b7:
                    result = new TL_encryptedChatRequested_old();
                    break;
                case 0xc878527e:
                    result = new TL_encryptedChatRequested_layer115();
                    break;
                case 0xfa56ce36:
                    result = new TL_encryptedChat_layer131();
                    break;
                case 0x62718a82:
                    result = new TL_encryptedChatRequested_layer131();
                    break;
                case 0x6601d14f:
                    result = new TL_encryptedChat_old();
                    break;
                case 0xab7ec0a0:
                    result = new TL_encryptedChatEmpty();
                    break;
                case 0x3bf703dc:
                    result = new TL_encryptedChatWaiting_layer131();
                    break;
                case 0x13d6dd27:
                    result = new TL_encryptedChatDiscarded_layer122();
                    break;
                case 0x1e1c7c45:
                    result = new TL_encryptedChatDiscarded();
                    break;
                case 0x66b25953:
                    result = new TL_encryptedChatWaiting();
                    break;
                case 0x48f1d94c:
                    result = new TL_encryptedChatRequested();
                    break;
                case 0x61f0d4c7:
                    result = new TL_encryptedChat();
                    break;
            }
            return TLdeserialize(EncryptedChat.class, result, stream, constructor, exception);
        }
    }
    //EncryptedChat end

    //Message start
    public static class Message extends TLObject {
        public int id;
        public TLGen_Peer from_id;
        public int from_boosts_applied;
        public TLGen_Peer peer_id;
        public TLGen_Peer saved_peer_id;
        public int date;
        public int expire_date;
        public TLGen_MessageAction action;
        public String message;
        public MessageMedia media;
        public int flags;
        public int flags2;
        public boolean mentioned;
        public boolean media_unread;
        public boolean out;
        public boolean unread;
        public ArrayList<MessageEntity> entities = new ArrayList<>();
        public String via_bot_name;
        public ReplyMarkup reply_markup;
        public int views;
        public int forwards;
        public TLGen_MessageReplies replies;
        public int edit_date;
        public boolean silent;
        public boolean post;
        public boolean from_scheduled;
        public boolean legacy;
        public boolean reactions_are_possible;
        public boolean edit_hide;
        public boolean pinned;
        public TLGen_MessageFwdHeader fwd_from;
        public long via_bot_id;
        public long via_business_bot_id;
        public MessageReplyHeader reply_to;
        public String post_author;
        public long grouped_id;
        public TLGen_MessageReactions reactions;
        public ArrayList<TLGen_RestrictionReason> restriction_reason = new ArrayList<>();
        public int ttl_period;
        public int quick_reply_shortcut_id;
        public long effect;
        public boolean noforwards;
        public boolean invert_media;
        public boolean offline;
        public boolean video_processing_pending;
        public TLGen_FactCheck factcheck;
        public int report_delivery_until_date;
        public long paid_message_stars;
        public TLGen_SuggestedPost suggested_post;
        public boolean paid_suggested_post_stars;
        public boolean paid_suggested_post_ton;
        public int schedule_repeat_period;
        public String summary_from_language;
        public String from_rank;
        public TLGen_Peer guestchat_via_from;
        public TLGen_RichMessage rich_message;
        public boolean transcribed;
        public ArrayList<TLGen_TranscriptionTimestamp> transcription_timestamps;
        public int send_state = 0; //custom
        public int fwd_msg_id = 0; //custom
        public String attachPath = ""; //custom
        public HashMap<String, String> params; //custom
        public SparseArray<String> pollMediaAttachPaths; //custom
        public long random_id; //custom
        public int local_id = 0; //custom
        public long dialog_id; //custom
        public int ttl; //custom
        public int destroyTime; //custom
        public long destroyTimeMillis; //custom
        public int layer; //custom
        public int seq_in; //custom
        public int seq_out; //custom
        public boolean with_my_score;
        public Message replyMessage; //custom
        public int reqId; //custom
        public int realId; //custom
        public int stickerVerified = 1; //custom
        public boolean isThreadMessage; //custom
        public String voiceTranscription; //custom
        public boolean voiceTranscriptionOpen; //custom
        public boolean voiceTranscriptionRated; //custom
        public boolean voiceTranscriptionFinal; //custom
        public boolean voiceTranscriptionForce; //custom
        public long voiceTranscriptionId; //custom
        public boolean voiceTranscriptionLocal; //custom: [DICTATION] made on this device by tinyasr
        public int[] voiceTranscriptionWords; //custom: [DICTATION] per word: char start, char end, start ms, end ms
        public boolean preTranscriptionLayout; //custom: read from message#7600b9d3 (for the log), not kept
        public boolean voiceTranscriptionExpanded; //custom: a saved transcription was opened in full ("Show transcript") or closed and opened by hand: no preview any more
        public boolean premiumEffectWasPlayed; //custom
        public String originalLanguage; //custom
        public String videoSpeechLanguage; //custom: [DICTATION] what tinylid heard in the video ("<document id>|<epoch>|ru,uk", "<document id>|<epoch>|-fr"; only what it was sure of), for its live captions
        public String translatedToLanguage; //custom
        public TL_textWithEntities translatedText; //custom
        public TLGen_RichMessage translatedRichMessage; //custom
        public TL_textWithEntities translatedVoiceTranscription; //custom
        public TranslateController.PollText translatedPoll; //custom
        public TL_stories.StoryItem replyStory; //custom
        public TLGen_InputQuickReplyShortcut quick_reply_shortcut; //custom
        public long errorAllowedPriceStars; //custom
        public long errorNewPriceStars; //custom
        public boolean summarizedOpen; //custom
        public TL_textWithEntities summaryText; //custom
        public String translatedSummaryLanguage; //custom
        public TL_textWithEntities translatedSummaryText; //custom
        public int ephemeralAnchorMsgId; // custom
        public long ephemeralReceiverBotId; //custom
        public boolean welcomeTemplateFirst; // custom

        private static Message fromConstructor(int constructor) {
            switch (constructor) {
                case 0x1d86f70e:
                    return new TL_messageService_old2();
                case 0xa7ab1991:
                    return new TL_message_old3();
                case 0xc3060325:
                    return new TL_message_old4();
                case 0x555555fa:
                    return new TL_message_secret();
                case 0x555555f9:
                    return new TL_message_secret_layer72();
                case 0x90dddc11:
                    return new TL_message_layer72();
                case 0xc09be45f:
                    return new TL_message_layer68();
                case 0xc992e15c:
                    return new TL_message_layer47();
                case 0x5ba66c13:
                    return new TL_message_old7();
                case 0xc06b9607:
                    return new TL_messageService_layer48();
                case 0x83e5de54:
                    return new TL_messageEmpty_layer122();
                case 0x2bebfa86:
                    return new TL_message_old6();
                case 0x44f9b43d:
                    return new TL_message_layer104();
                case 0x90a6ca84:
                    return new TL_messageEmpty();
                case 0xa367e716:
                    return new TL_messageForwarded_old2();
                case 0x5f46804:
                    return new TL_messageForwarded_old();
                case 0x567699b3:
                    return new TL_message_old2();
                case 0x9f8d60bb:
                    return new TL_messageService_old();
                case 0x22eb6aba:
                    return new TL_message_old();
                case 0x555555F8:
                    return new TL_message_secret_old();
                case 0x452c0e65:
                    return new TL_message_layer117();
                case 0xf52e6b7f:
                    return new TL_legacy_message.TL_message_layer118();
                case 0x58ae39c9:
                    return new TL_legacy_message.TL_message_layer123();
                case 0xbce383d2:
                    return new TL_legacy_message.TL_message_layer131();
                case 0x85d6cbe2:
                    return new TL_legacy_message.TL_message_layer135();
                case TL_message.constructor:
                    return new TL_message();
                case 0x7600b9d3: { // before transcribed / transcription_timestamps: the same layout without the new flags
                    final TL_message message = new TL_message();
                    message.preTranscriptionLayout = true;
                    return message;
                }
                case TL_legacy_message.TL_message_layer226.constructor:
                    return new TL_legacy_message.TL_message_layer226();
                case TL_legacy_message.TL_message_layer224.constructor:
                    return new TL_legacy_message.TL_message_layer224();
                case TL_legacy_message.TL_message_layer222.constructor:
                    return new TL_legacy_message.TL_message_layer222();
                case TL_legacy_message.TL_message_layer220.constructor:
                    return new TL_legacy_message.TL_message_layer220();
                case TL_legacy_message.TL_message_layer216.constructor:
                    return new TL_legacy_message.TL_message_layer216();
                case TL_legacy_message.TL_message_layer205.constructor:
                    return new TL_legacy_message.TL_message_layer205();
                case TL_legacy_message.TL_message_layer199.constructor:
                    return new TL_legacy_message.TL_message_layer199();
                case TL_legacy_message.TL_message_layer195.constructor:
                    return new TL_legacy_message.TL_message_layer195();
                case TL_legacy_message.TL_message_layer180.constructor:
                    return new TL_legacy_message.TL_message_layer180();
                case 0xa4e97f37:
                case TL_legacy_message.TL_message_layer179.constructor:
                    return new TL_legacy_message.TL_message_layer179();
                case TL_legacy_message.TL_message_layer176.constructor:
                    return new TL_legacy_message.TL_message_layer176();
                case TL_legacy_message.TL_message_layer175.constructor:
                    return new TL_legacy_message.TL_message_layer175();
                case TL_legacy_message.TL_message_layer169.constructor:
                    return new TL_legacy_message.TL_message_layer169();
                case TL_legacy_message.TL_message_layer173.constructor:
                    return new TL_legacy_message.TL_message_layer173();
                case 0x9e19a1f6:
                    return new TL_messageService_layer118();
                case 0x286fa604:
                    return new TL_messageService_layer123();
                case TL_messageService_layer195.constructor:
                    return new TL_messageService_layer195();
                case TL_messageService_layer204.constructor:
                    return new TL_messageService_layer204();
                case TL_messageService.constructor:
                    return new TL_messageService();
                case 0xf07814c8:
                    return new TL_message_old5();
                default:
                    return null;
            }
        }

        public static Message TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            Message result = TLdeserialize(Message.class, fromConstructor(constructor), stream, constructor, exception);
            if (result != null && result.from_id == null) {
                if (result.id < 0 && result.random_id == 0) {
                    result.from_id = new TLGen_Peer_peerUser();
                } else {
                    result.from_id = result.peer_id;
                }
            }
            return result;
        }

        public void readAttachPath(InputSerializedData stream, long currentUserId) {
            boolean hasMedia = media != null && !(media instanceof TL_messageMediaEmpty) && !(media instanceof TL_messageMediaWebPage);
            boolean fixCaption = !TextUtils.isEmpty(message) &&
                    (media instanceof TL_messageMediaPhoto_old ||
                            media instanceof TL_messageMediaPhoto_layer68 ||
                            media instanceof TL_messageMediaPhoto_layer74 ||
                            media instanceof TL_messageMediaDocument_old ||
                            media instanceof TL_messageMediaDocument_layer68 ||
                            media instanceof TL_messageMediaDocument_layer74)
                    && message.startsWith("-1");
            if ((out || peer_id != null && from_id != null && peer_id.user_id != 0 && peer_id.user_id == from_id.user_id && from_id.user_id == currentUserId) && (id < 0 || hasMedia || send_state == 3) || legacy) {
                if (hasMedia && fixCaption) {
                    if (message.length() > 6 && message.charAt(2) == '_') {
                        params = new HashMap<>();
                        params.put("ve", message);
                    }
                    if (params != null || message.length() == 2) {
                        message = "";
                    }
                }
                if (stream.remaining() > 0) {
                    attachPath = stream.readString(false);
                    if (attachPath != null) {
                        boolean isPollWithAttachedMedia = false;
                        if (attachPath.startsWith("poll_with_media=")) {
                            attachPath = attachPath.substring(16);
                            isPollWithAttachedMedia = true;
                        }

                        if ((id < 0 || send_state == 3 || legacy || isPollWithAttachedMedia) && attachPath.startsWith("||")) {
                            String args[] = attachPath.split("\\|\\|");
                            if (args.length > 0) {
                                if (params == null) {
                                    params = new HashMap<>();
                                }
                                for (int a = 1; a < args.length - 1; a++) {
                                    String args2[] = args[a].split("\\|=\\|");
                                    if (args2.length == 2) {
                                        final String paramsKey = args2[0];
                                        final String paramsValue = args2[1];
                                        if (isPollWithAttachedMedia && paramsKey.startsWith("poll_attach_path_at_")) {
                                            try {
                                                final int pollIndex = Integer.parseInt(paramsKey.substring("poll_attach_path_at_".length()));
                                                PollAttachedMediaPack.setAttachPath(this, paramsValue, pollIndex);
                                            } catch (Throwable ignored) {}
                                        } else {
                                            params.put(paramsKey, paramsValue);
                                        }
                                    }
                                }
                                attachPath = args[args.length - 1].trim();
                                if (legacy) {
                                    layer = Utilities.parseInt(params.get("legacy_layer"));
                                }
                            }
                        } else {
                            attachPath = attachPath.trim();
                        }
                    }
                }
            }
            if ((flags & MESSAGE_FLAG_FWD) != 0 && id < 0) {
                fwd_msg_id = stream.readInt32(false);
            }
        }

        protected void writeAttachPath(OutputSerializedData stream) {
            if (stream instanceof TlViewer.CleanSerializedData) return;
            if (ApplicationLoader.isAndroidTestEnvironment()) {
                return;
            }

            if (this instanceof TL_message_secret || this instanceof TL_message_secret_layer72) {
                String path = attachPath != null ? attachPath : "";
                if (send_state == 1 && params != null && params.size() > 0) {
                    for (HashMap.Entry<String, String> entry : params.entrySet()) {
                        path = entry.getKey() + "|=|" + entry.getValue() + "||" + path;
                    }
                    path = "||" + path;
                }
                stream.writeString(path);
            } else {
                String path = !TextUtils.isEmpty(attachPath) ? attachPath : " ";
                if (legacy) {
                    if (params == null) {
                        params = new HashMap<>();
                    }
                    layer = LAYER;
                    params.put("legacy_layer", "" + LAYER);
                }
                boolean isPollWithAttachedMedia = false;
                if (pollMediaAttachPaths != null && pollMediaAttachPaths.size() > 0 && media instanceof TL_messageMediaPoll) {
                    if (params == null) {
                        params = new HashMap<>();
                    }
                    for (int a = 0, N = pollMediaAttachPaths.size(); a < N; a++) {
                        final int pollIndex = pollMediaAttachPaths.keyAt(a);
                        final String pollAttachPath = pollMediaAttachPaths.valueAt(a);
                        params.put("poll_attach_path_at_" + pollIndex, pollAttachPath);
                    }
                    isPollWithAttachedMedia = true;
                }
                if ((id < 0 || send_state == 3 || legacy || isPollWithAttachedMedia) && params != null && params.size() > 0) {
                    for (HashMap.Entry<String, String> entry : params.entrySet()) {
                        path = entry.getKey() + "|=|" + entry.getValue() + "||" + path;
                    }
                    path = "||" + path;
                }
                if (isPollWithAttachedMedia) {
                    path = "poll_with_media=" + path;
                }
                stream.writeString(path);
                if ((flags & MESSAGE_FLAG_FWD) != 0 && id < 0) {
                    stream.writeInt32(fwd_msg_id);
                }
            }
        }
    }

    public static class TL_messageEmpty_layer122 extends TL_messageEmpty {
        public static final int constructor = 0x83e5de54;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            peer_id = new TLGen_Peer_peerUser();
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
        }
    }

    public static class TL_messageEmpty extends Message {
        public static final int constructor = 0x90a6ca84;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            } else {
                peer_id = new TLGen_Peer_peerUser();
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_0)) {
                peer_id.serializeToStream(stream);
            }
        }
    }

    public static class TL_messageService_old2 extends TL_messageService {
        public static final int constructor = 0x1d86f70e;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            action = TLGen_MessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
            flags |= MESSAGE_FLAG_HAS_FROM_ID;
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            stream.writeInt32(date);
            action.serializeToStream(stream);
        }
    }

    public static class TL_message_layer72 extends TL_message {
        public static final int constructor = 0x90dddc11;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            silent = hasFlag(flags, FLAG_13);
            post = hasFlag(flags, FLAG_14);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                fwd_from = TLGen_MessageFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                via_bot_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TLRPC.TL_messageReplyHeader();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_9)) {
                media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (media != null) {
                    ttl = media.ttl_seconds;
                }
                if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                    message = media.captionLegacy;
                }
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                views = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                edit_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                post_author = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            flags = setFlag(flags, FLAG_13, silent);
            flags = setFlag(flags, FLAG_14, post);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32((int) from_id.user_id);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                fwd_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32((int) via_bot_id);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(reply_to.reply_to_msg_id);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_9)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(views);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeInt32(edit_date);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeString(post_author);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_message_layer68 extends TL_message {
        public static final int constructor = 0xc09be45f;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            silent = hasFlag(flags, FLAG_13);
            post = hasFlag(flags, FLAG_14);
            with_my_score = hasFlag(flags, FLAG_30);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (from_id == null) {
                from_id = peer_id;
            }
            if (hasFlag(flags, FLAG_2)) {
                fwd_from = TLGen_MessageFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                via_bot_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TLRPC.TL_messageReplyHeader();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_9)) {
                media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                    message = media.captionLegacy;
                }
            } else {
                media = new TL_messageMediaEmpty();
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                views = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                edit_date = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            flags = setFlag(flags, FLAG_13, silent);
            flags = setFlag(flags, FLAG_14, post);
            flags = setFlag(flags, FLAG_30, with_my_score);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32((int) from_id.user_id);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                fwd_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32((int) via_bot_id);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(reply_to.reply_to_msg_id);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_9)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(views);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeInt32(edit_date);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_message_layer47 extends TL_message {
        public static final int constructor = 0xc992e15c;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (from_id == null) {
                from_id = peer_id;
            }
            if (hasFlag(flags, FLAG_2)) {
                fwd_from = new TLGen_MessageFwdHeader_messageFwdHeader();
                TLGen_Peer peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (peer != null) {
                    fwd_from.from_id = peer;
                    fwd_from.flags |= 1;
                }
                fwd_from.date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                via_bot_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TLRPC.TL_messageReplyHeader();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_9)) {
                media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                    message = media.captionLegacy;
                }
            } else {
                media = new TL_messageMediaEmpty();
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                views = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32((int) from_id.user_id);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                if (fwd_from.from_id != null) {
                    fwd_from.from_id.serializeToStream(stream);
                }
                stream.writeInt32(fwd_from.date);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32((int) via_bot_id);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(reply_to.reply_to_msg_id);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_9)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(views);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_message_old7 extends TL_message {
        public static final int constructor = 0x5ba66c13;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (from_id == null) {
                from_id = peer_id;
            }
            if (hasFlag(flags, FLAG_2)) {
                fwd_from = new TLGen_MessageFwdHeader_messageFwdHeader();
                TLGen_Peer peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (peer != null) {
                    fwd_from.from_id = peer;
                    fwd_from.flags |= 1;
                }
                fwd_from.date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TLRPC.TL_messageReplyHeader();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_9)) {
                media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                    message = media.captionLegacy;
                }
            } else {
                media = new TL_messageMediaEmpty();
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                views = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32((int) from_id.user_id);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                if (fwd_from.from_id != null) {
                    fwd_from.from_id.serializeToStream(stream);
                }
                stream.writeInt32(fwd_from.date);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(reply_to.reply_to_msg_id);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_9)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(views);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_messageForwarded_old2 extends Message {
        public static final int constructor = 0xa367e716;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            fwd_from = new TLGen_MessageFwdHeader_messageFwdHeader();
            fwd_from.from_id = new TLGen_Peer_peerUser();
            fwd_from.from_id.user_id = stream.readInt32(exception);
            fwd_from.flags |= 1;
            fwd_from.date = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            flags |= MESSAGE_FLAG_FWD | MESSAGE_FLAG_HAS_FROM_ID | MESSAGE_FLAG_HAS_MEDIA;
            media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                message = media.captionLegacy;
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32((int) fwd_from.from_id.user_id);
            stream.writeInt32(fwd_from.date);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeString(message);
            media.serializeToStream(stream);
        }
    }

    public static class TL_message extends Message {
        public static final int constructor = 0xf901a47e;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            silent = hasFlag(flags, FLAG_13);
            post = hasFlag(flags, FLAG_14);
            from_scheduled = hasFlag(flags, FLAG_18);
            legacy = hasFlag(flags, FLAG_19);
            edit_hide = hasFlag(flags, FLAG_21);
            pinned = hasFlag(flags, FLAG_24);
            noforwards = hasFlag(flags, FLAG_26);
            invert_media = hasFlag(flags, FLAG_27);
            flags2 = stream.readInt32(exception);
            offline = hasFlag(flags2, FLAG_1);
            video_processing_pending = hasFlag(flags2, FLAG_4);
            paid_suggested_post_stars = hasFlag(flags2, FLAG_8);
            paid_suggested_post_ton = hasFlag(flags2, FLAG_9);
            transcribed = hasFlag(flags2, FLAG_14);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_29)) {
                from_boosts_applied = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_12)) {
                from_rank = stream.readString(exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_28)) {
                saved_peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                fwd_from = TLGen_MessageFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                via_bot_id = stream.readInt64(exception);
            }
            if (hasFlag(flags2, FLAG_0)) {
                via_business_bot_id = stream.readInt64(exception);
            }
            if (hasFlag(flags2, FLAG_19)) {
                guestchat_via_from = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = MessageReplyHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags2, FLAG_15)) {
                transcription_timestamps = Vector.deserialize(stream, TLGen_TranscriptionTimestamp::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (media != null) {
                    ttl = media.ttl_seconds;
                }
                if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                    message = media.captionLegacy;
                }
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                views = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                forwards = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_23)) {
                replies = TLGen_MessageReplies.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                edit_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                post_author = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                grouped_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_20)) {
                reactions = TLGen_MessageReactions.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_25)) {
                ttl_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_30)) {
                quick_reply_shortcut_id = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_2)) {
                effect = stream.readInt64(exception);
            }
            if (hasFlag(flags2, FLAG_3)) {
                factcheck = TLGen_FactCheck.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_5)) {
                report_delivery_until_date = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_6)) {
                paid_message_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags2, FLAG_7)) {
                suggested_post = TLGen_SuggestedPost.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags2, FLAG_10)) {
                schedule_repeat_period = stream.readInt32(exception);
            }
            if (hasFlag(flags2, FLAG_11)) {
                summary_from_language = stream.readString(exception);
            }
            if (hasFlag(flags2, FLAG_13)) {
                rich_message = TLGen_RichMessage.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            flags = setFlag(flags, FLAG_13, silent);
            flags = setFlag(flags, FLAG_14, post);
            flags = setFlag(flags, FLAG_18, from_scheduled);
            flags = setFlag(flags, FLAG_19, legacy);
            flags = setFlag(flags, FLAG_21, edit_hide);
            flags = setFlag(flags, FLAG_24, pinned);
            flags = setFlag(flags, FLAG_26, noforwards);
            flags = setFlag(flags, FLAG_27, invert_media);
            stream.writeInt32(flags);
            flags2 = setFlag(flags2, FLAG_1, offline);
            flags2 = setFlag(flags2, FLAG_4, video_processing_pending);
            flags2 = setFlag(flags2, FLAG_7, suggested_post != null);
            flags2 = setFlag(flags2, FLAG_8, paid_suggested_post_stars);
            flags2 = setFlag(flags2, FLAG_9, paid_suggested_post_ton);
            flags2 = setFlag(flags2, FLAG_12, from_rank != null);
            flags2 = setFlag(flags2, FLAG_13, rich_message != null);
            flags2 = setFlag(flags2, FLAG_14, transcribed);
            flags2 = setFlag(flags2, FLAG_15, transcription_timestamps != null);
            flags2 = setFlag(flags2, FLAG_19, guestchat_via_from != null);
            stream.writeInt32(flags2);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                from_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_29)) {
                stream.writeInt32(from_boosts_applied);
            }
            if (hasFlag(flags2, FLAG_12)) {
                stream.writeString(from_rank);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_28)) {
                saved_peer_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                fwd_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt64(via_bot_id);
            }
            if (hasFlag(flags2, FLAG_0)) {
                stream.writeInt64(via_business_bot_id);
            }
            if (hasFlag(flags2, FLAG_19)) {
                guestchat_via_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to.serializeToStream(stream);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            if (hasFlag(flags2, FLAG_15)) {
                Vector.serialize(stream, transcription_timestamps);
            }
            if (hasFlag(flags, FLAG_9)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(views);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(forwards);
            }
            if (hasFlag(flags, FLAG_23)) {
                replies.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeInt32(edit_date);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeString(post_author);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt64(grouped_id);
            }
            if (hasFlag(flags, FLAG_20)) {
                reactions.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_22)) {
                Vector.serialize(stream, restriction_reason);
            }
            if (hasFlag(flags, FLAG_25)) {
                stream.writeInt32(ttl_period);
            }
            if (hasFlag(flags, FLAG_30)) {
                stream.writeInt32(quick_reply_shortcut_id);
            }
            if (hasFlag(flags2, FLAG_2)) {
                stream.writeInt64(effect);
            }
            if (hasFlag(flags2, FLAG_3)) {
                factcheck.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_5)) {
                stream.writeInt32(report_delivery_until_date);
            }
            if (hasFlag(flags2, FLAG_6)) {
                stream.writeInt64(paid_message_stars);
            }
            if (hasFlag(flags2, FLAG_7)) {
                suggested_post.serializeToStream(stream);
            }
            if (hasFlag(flags2, FLAG_10)) {
                stream.writeInt32(schedule_repeat_period);
            }
            if (hasFlag(flags2, FLAG_11)) {
                stream.writeString(summary_from_language);
            }
            if (hasFlag(flags2, FLAG_13)) {
                rich_message.serializeToStream(stream);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_message_layer117 extends TL_message {
        public static final int constructor = 0x452c0e65;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            silent = hasFlag(flags, FLAG_13);
            post = hasFlag(flags, FLAG_14);
            from_scheduled = hasFlag(flags, FLAG_18);
            legacy = hasFlag(flags, FLAG_19);
            edit_hide = hasFlag(flags, FLAG_21);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                fwd_from = TLGen_MessageFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                via_bot_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TLRPC.TL_messageReplyHeader();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_9)) {
                media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (media != null) {
                    ttl = media.ttl_seconds; //custom
                }
                if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                    message = media.captionLegacy;
                }
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                views = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                edit_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                post_author = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                grouped_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                restriction_reason = Vector.deserialize(stream, TLGen_RestrictionReason::TLdeserialize, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            flags = setFlag(flags, FLAG_13, silent);
            flags = setFlag(flags, FLAG_14, post);
            flags = setFlag(flags, FLAG_18, from_scheduled);
            flags = setFlag(flags, FLAG_19, legacy);
            flags = setFlag(flags, FLAG_21, edit_hide);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32((int) from_id.user_id);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                fwd_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32((int) via_bot_id);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(reply_to.reply_to_msg_id);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_9)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(views);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeInt32(edit_date);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeString(post_author);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt64(grouped_id);
            }
            if (hasFlag(flags, FLAG_22)) {
                Vector.serialize(stream, restriction_reason);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_message_layer104 extends TL_message {
        public static final int constructor = 0x44f9b43d;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            silent = hasFlag(flags, FLAG_13);
            post = hasFlag(flags, FLAG_14);
            from_scheduled = hasFlag(flags, FLAG_18);
            legacy = hasFlag(flags, FLAG_19);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                fwd_from = TLGen_MessageFwdHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                via_bot_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TLRPC.TL_messageReplyHeader();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_9)) {
                media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (media != null) {
                    ttl = media.ttl_seconds; //custom
                }
                if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                    message = media.captionLegacy;
                }
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                views = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                edit_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                post_author = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                grouped_id = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            flags = setFlag(flags, FLAG_13, silent);
            flags = setFlag(flags, FLAG_14, post);
            flags = setFlag(flags, FLAG_18, from_scheduled);
            flags = setFlag(flags, FLAG_19, legacy);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32((int) from_id.user_id);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                fwd_from.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt32((int) via_bot_id);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(reply_to.reply_to_msg_id);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_9)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(views);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeInt32(edit_date);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeString(post_author);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt64(grouped_id);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_message_old6 extends TL_message {
        public static final int constructor = 0x2bebfa86;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception) | MESSAGE_FLAG_HAS_FROM_ID;
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                fwd_from = new TLGen_MessageFwdHeader_messageFwdHeader();
                fwd_from.from_id = new TLGen_Peer_peerUser();
                fwd_from.from_id.user_id = stream.readInt32(exception);
                fwd_from.flags |= 1;
                fwd_from.date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TLRPC.TL_messageReplyHeader();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_9)) {
                media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
                if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                    message = media.captionLegacy;
                }
            } else {
                media = new TL_messageMediaEmpty();
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32((int) fwd_from.from_id.user_id);
                stream.writeInt32(fwd_from.date);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(reply_to.reply_to_msg_id);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_9)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, entities);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_message_old5 extends TL_message {
        public static final int constructor = 0xf07814c8;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception) | MESSAGE_FLAG_HAS_FROM_ID | MESSAGE_FLAG_HAS_MEDIA;
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                fwd_from = new TLGen_MessageFwdHeader_messageFwdHeader();
                fwd_from.from_id = new TLGen_Peer_peerUser();
                fwd_from.from_id.user_id = stream.readInt32(exception);
                fwd_from.flags |= 1;
                fwd_from.date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TLRPC.TL_messageReplyHeader();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                message = media.captionLegacy;
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32((int) fwd_from.from_id.user_id);
                stream.writeInt32(fwd_from.date);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(reply_to.reply_to_msg_id);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            media.serializeToStream(stream);
            if (hasFlag(flags, FLAG_6)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, entities);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_messageService_layer48 extends TL_messageService {
        public static final int constructor = 0xc06b9607;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            silent = hasFlag(flags, FLAG_13);
            post = hasFlag(flags, FLAG_14);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (from_id == null) {
                from_id = peer_id;
            }
            date = stream.readInt32(exception);
            action = TLGen_MessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            flags = setFlag(flags, FLAG_13, silent);
            flags = setFlag(flags, FLAG_14, post);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32((int) from_id.user_id);
            }
            peer_id.serializeToStream(stream);
            stream.writeInt32(date);
            action.serializeToStream(stream);
        }
    }

    public static class TL_message_old4 extends TL_message {
        public static final int constructor = 0xc3060325;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception) | MESSAGE_FLAG_HAS_FROM_ID | MESSAGE_FLAG_HAS_MEDIA;
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                fwd_from = new TLGen_MessageFwdHeader_messageFwdHeader();
                fwd_from.from_id = new TLGen_Peer_peerUser();
                fwd_from.from_id.user_id = stream.readInt32(exception);
                fwd_from.flags |= 1;
                fwd_from.date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TLRPC.TL_messageReplyHeader();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                message = media.captionLegacy;
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_markup = ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32((int) fwd_from.from_id.user_id);
                stream.writeInt32(fwd_from.date);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(reply_to.reply_to_msg_id);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            media.serializeToStream(stream);
            if (hasFlag(flags, FLAG_6)) {
                reply_markup.serializeToStream(stream);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_message_old3 extends TL_message {
        public static final int constructor = 0xa7ab1991;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception) | MESSAGE_FLAG_HAS_FROM_ID | MESSAGE_FLAG_HAS_MEDIA;
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_2)) {
                fwd_from = new TLGen_MessageFwdHeader_messageFwdHeader();
                fwd_from.from_id = new TLGen_Peer_peerUser();
                fwd_from.from_id.user_id = stream.readInt32(exception);
                fwd_from.flags |= 1;
                fwd_from.date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TLRPC.TL_messageReplyHeader();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                message = media.captionLegacy;
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt32((int) fwd_from.from_id.user_id);
                stream.writeInt32(fwd_from.date);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(reply_to.reply_to_msg_id);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            media.serializeToStream(stream);
            writeAttachPath(stream);
        }
    }

    public static class TL_message_old2 extends TL_message {
        public static final int constructor = 0x567699b3;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception) | MESSAGE_FLAG_HAS_FROM_ID | MESSAGE_FLAG_HAS_MEDIA;
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                message = media.captionLegacy;
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeString(message);
            media.serializeToStream(stream);
            writeAttachPath(stream);
        }
    }

    public static class TL_messageService_old extends TL_messageService {
        public static final int constructor = 0x9f8d60bb;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            out = stream.readBool(exception);
            unread = stream.readBool(exception);
            flags |= MESSAGE_FLAG_HAS_FROM_ID;
            date = stream.readInt32(exception);
            action = TLGen_MessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            stream.writeBool(out);
            stream.writeBool(unread);
            stream.writeInt32(date);
            action.serializeToStream(stream);
        }
    }

    public static class TL_messageForwarded_old extends TL_messageForwarded_old2 {
        public static final int constructor = 0x5f46804;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            fwd_from = new TLGen_MessageFwdHeader_messageFwdHeader();
            fwd_from.from_id = new TLGen_Peer_peerUser();
            fwd_from.from_id.user_id = stream.readInt32(exception);
            fwd_from.flags |= 1;
            fwd_from.date = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            out = stream.readBool(exception);
            unread = stream.readBool(exception);
            flags |= MESSAGE_FLAG_FWD | MESSAGE_FLAG_HAS_FROM_ID | MESSAGE_FLAG_HAS_MEDIA;
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                message = media.captionLegacy;
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
            stream.writeInt32((int) fwd_from.from_id.user_id);
            stream.writeInt32(fwd_from.date);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            stream.writeBool(out);
            stream.writeBool(unread);
            stream.writeInt32(date);
            stream.writeString(message);
            media.serializeToStream(stream);
            writeAttachPath(stream);
        }
    }

    public static class TL_message_old extends TL_message {
        public static final int constructor = 0x22eb6aba;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            out = stream.readBool(exception);
            unread = stream.readBool(exception);
            flags |= MESSAGE_FLAG_HAS_FROM_ID | MESSAGE_FLAG_HAS_MEDIA;
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                message = media.captionLegacy;
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            stream.writeBool(out);
            stream.writeBool(unread);
            stream.writeInt32(date);
            stream.writeString(message);
            media.serializeToStream(stream);
            writeAttachPath(stream);
        }
    }

    public static class TL_message_secret extends TL_message {
        public static final int constructor = 0x555555fa;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            ttl = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                message = media.captionLegacy;
            }
            entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_11)) {
                via_bot_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TL_messageReplyHeader();
                reply_to.reply_to_random_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                grouped_id = stream.readInt64(exception);
            }
            TlUtils.validateEntities(entities, message);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(ttl);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeString(message);
            media.serializeToStream(stream);
            Vector.serialize(stream, entities);
            if (hasFlag(flags, FLAG_11)) {
                stream.writeString(via_bot_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt64(reply_to.reply_to_random_id);
            }
            if (hasFlag(flags, FLAG_17)) {
                stream.writeInt64(grouped_id);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_message_secret_layer72 extends TL_message {
        public static final int constructor = 0x555555f9;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            ttl = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                message = media.captionLegacy;
            }
            entities = Vector.deserialize(stream, MessageEntity::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_11)) {
                via_bot_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TL_messageReplyHeader();
                reply_to.reply_to_random_id = stream.readInt64(exception);
            }
            TlUtils.validateEntities(entities, message);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(ttl);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeString(message);
            media.serializeToStream(stream);
            Vector.serialize(stream, entities);
            if (hasFlag(flags, FLAG_11)) {
                stream.writeString(via_bot_name);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt64(reply_to.reply_to_random_id);
            }
            writeAttachPath(stream);
        }
    }

    public static class TL_message_secret_old extends TL_message_secret {
        public static final int constructor = 0x555555F8;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception) | MESSAGE_FLAG_HAS_FROM_ID | MESSAGE_FLAG_HAS_MEDIA;
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            id = stream.readInt32(exception);
            ttl = stream.readInt32(exception);
            from_id = new TLGen_Peer_peerUser();
            from_id.user_id = stream.readInt32(exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            media = MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (media != null && !TextUtils.isEmpty(media.captionLegacy)) {
                message = media.captionLegacy;
            }
            TlUtils.validateEntities(entities, message);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(ttl);
            stream.writeInt32((int) from_id.user_id);
            peer_id.serializeToStream(stream);
            stream.writeInt32(date);
            stream.writeString(message);
            media.serializeToStream(stream);
            writeAttachPath(stream);
        }
    }

    public static class TL_messageService_layer123 extends TL_messageService {
        public static final int constructor = 0x286fa604;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            silent = hasFlag(flags, FLAG_13);
            post = hasFlag(flags, FLAG_14);
            legacy = hasFlag(flags, FLAG_19);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                reply_to = MessageReplyHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            date = stream.readInt32(exception);
            action = TLGen_MessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            flags = setFlag(flags, FLAG_13, silent);
            flags = setFlag(flags, FLAG_14, post);
            flags = setFlag(flags, FLAG_19, legacy);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                from_id.serializeToStream(stream);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                reply_to.serializeToStream(stream);
            }
            stream.writeInt32(date);
            action.serializeToStream(stream);
            writeAttachPath(stream);
        }
    }

    public static class TL_messageService extends Message {
        public static final int constructor = 0x7a800e0a;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            silent = hasFlag(flags, FLAG_13);
            post = hasFlag(flags, FLAG_14);
            legacy = hasFlag(flags, FLAG_19);
            reactions_are_possible = hasFlag(flags, FLAG_9);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_28)) {
                saved_peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to = MessageReplyHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            date = stream.readInt32(exception);
            action = TLGen_MessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_20)) {
                reactions = TLGen_MessageReactions.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_25)) {
                ttl_period = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            flags = setFlag(flags, FLAG_13, silent);
            flags = setFlag(flags, FLAG_14, post);
            flags = setFlag(flags, FLAG_19, legacy);
            flags = setFlag(flags, FLAG_9, reactions_are_possible);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                from_id.serializeToStream(stream);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_28)) {
                saved_peer_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_3)) {
                reply_to.serializeToStream(stream);
            }
            stream.writeInt32(date);
            action.serializeToStream(stream);
            if (hasFlag(flags, FLAG_20)) {
                reactions.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_25)) {
                stream.writeInt32(ttl_period);
            }
        }
    }

    public static class TL_messageService_layer204 extends TL_messageService {
        public static final int constructor = 0xd3d28540;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            silent = hasFlag(flags, FLAG_13);
            post = hasFlag(flags, FLAG_14);
            legacy = hasFlag(flags, FLAG_19);
            reactions_are_possible = hasFlag(flags, FLAG_9);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                reply_to = MessageReplyHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            date = stream.readInt32(exception);
            action = TLGen_MessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_20)) {
                reactions = TLGen_MessageReactions.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_25)) {
                ttl_period = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            flags = setFlag(flags, FLAG_13, silent);
            flags = setFlag(flags, FLAG_14, post);
            flags = setFlag(flags, FLAG_19, legacy);
            flags = setFlag(flags, FLAG_9, reactions_are_possible);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                from_id.serializeToStream(stream);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                reply_to.serializeToStream(stream);
            }
            stream.writeInt32(date);
            action.serializeToStream(stream);
            if (hasFlag(flags, FLAG_20)) {
                reactions.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_25)) {
                stream.writeInt32(ttl_period);
            }
        }
    }

    public static class TL_messageService_layer195 extends TL_messageService {
        public static final int constructor = 0x2b085862;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            silent = hasFlag(flags, FLAG_13);
            post = hasFlag(flags, FLAG_14);
            legacy = hasFlag(flags, FLAG_19);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                reply_to = MessageReplyHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            date = stream.readInt32(exception);
            action = TLGen_MessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_25)) {
                ttl_period = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            flags = setFlag(flags, FLAG_13, silent);
            flags = setFlag(flags, FLAG_14, post);
            flags = setFlag(flags, FLAG_19, legacy);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                from_id.serializeToStream(stream);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                reply_to.serializeToStream(stream);
            }
            stream.writeInt32(date);
            action.serializeToStream(stream);
            if (hasFlag(flags, FLAG_25)) {
                stream.writeInt32(ttl_period);
            }
        }
    }

    public static class TL_messageService_layer118 extends TL_messageService {
        public static final int constructor = 0x9e19a1f6;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            unread = hasFlag(flags, FLAG_0);
            out = hasFlag(flags, FLAG_1);
            mentioned = hasFlag(flags, FLAG_4);
            media_unread = hasFlag(flags, FLAG_5);
            silent = hasFlag(flags, FLAG_13);
            post = hasFlag(flags, FLAG_14);
            legacy = hasFlag(flags, FLAG_19);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_8)) {
                from_id = new TLGen_Peer_peerUser();
                from_id.user_id = stream.readInt32(exception);
            }
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                reply_to = new TLRPC.TL_messageReplyHeader();
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            action = TLGen_MessageAction.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, unread);
            flags = setFlag(flags, FLAG_1, out);
            flags = setFlag(flags, FLAG_4, mentioned);
            flags = setFlag(flags, FLAG_5, media_unread);
            flags = setFlag(flags, FLAG_13, silent);
            flags = setFlag(flags, FLAG_14, post);
            flags = setFlag(flags, FLAG_19, legacy);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32((int) from_id.user_id);
            }
            peer_id.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(reply_to.reply_to_msg_id);
            }
            stream.writeInt32(date);
            action.serializeToStream(stream);
            writeAttachPath(stream);
        }
    }
    //Message end

    public static class TL_dialog_layer223 extends TLGen_Dialog_dialog {
        public static final int constructor = 0xd58a08c6;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            pinned = hasFlag(flags, FLAG_2);
            unread_mark = hasFlag(flags, FLAG_3);
            view_forum_as_messages = hasFlag(flags, FLAG_6);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            top_message = stream.readInt32(exception);
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            unread_mentions_count = stream.readInt32(exception);
            unread_reactions_count = stream.readInt32(exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                pts = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                draft = TLGen_DraftMessage.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                ttl_period = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, pinned);
            flags = setFlag(flags, FLAG_3, unread_mark);
            flags = setFlag(flags, FLAG_6, view_forum_as_messages);
            stream.writeInt32(flags);
            peer.serializeToStream(stream);
            stream.writeInt32(top_message);
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            stream.writeInt32(unread_mentions_count);
            stream.writeInt32(unread_reactions_count);
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(pts);
            }
            if (hasFlag(flags, FLAG_1)) {
                draft.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(ttl_period);
            }
        }
    }

    public static class TL_dialog_layer149 extends TLGen_Dialog_dialog {
        public static final int constructor = 0xa8edd0f5;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            pinned = hasFlag(flags, FLAG_2);
            unread_mark = hasFlag(flags, FLAG_3);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            top_message = stream.readInt32(exception);
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            unread_mentions_count = stream.readInt32(exception);
            unread_reactions_count = stream.readInt32(exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                pts = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                draft = TLGen_DraftMessage.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                folder_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                ttl_period = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_2, pinned);
            flags = setFlag(flags, FLAG_3, unread_mark);
            stream.writeInt32(flags);
            peer.serializeToStream(stream);
            stream.writeInt32(top_message);
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            stream.writeInt32(unread_mentions_count);
            stream.writeInt32(unread_reactions_count);
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(pts);
            }
            if (hasFlag(flags, FLAG_1)) {
                draft.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(folder_id);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(ttl_period);
            }
        }
    }

    //TL_dialog end

    //ChatParticipant start
    public static class TL_chatChannelParticipant extends ChatParticipant {
        public ChannelParticipant channelParticipant;
    }
    //ChatParticipant end

    //Chat start
    //Chat end

    public static class TL_messages_sendEncryptedMultiMedia extends TLMethod<TLGen_messages_SentEncryptedMessage> {
        public static final int constructor = 0xcacacaca;

        public ArrayList<TL_decryptedMessage> messages = new ArrayList<>();
        public ArrayList<TLGen_InputEncryptedFile> files = new ArrayList<>();

        @Override
        public String getName() {
            return "messages.sendEncryptedMultiMedia";
        }

        @Override
        public TLGen_messages_SentEncryptedMessage deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLGen_messages_SentEncryptedMessage.TLdeserialize(stream, constructor, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {

        }

        @Override
        public void freeResources() {

        }
    }

    public static class TL_attachMenuBot_layer162 extends TLGen_AttachMenuBot_attachMenuBot {
        public static final int constructor = 0xc8aa2cd2;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            inactive = hasFlag(flags, FLAG_0);
            has_settings = hasFlag(flags, FLAG_1);
            request_write_access = hasFlag(flags, FLAG_2);
            bot_id = stream.readInt64(exception);
            short_name = stream.readString(exception);
            peer_types = Vector.deserializeEnum(stream, TLGen_AttachMenuPeerType::TLdeserialize, exception);
            icons = Vector.deserialize(stream, TLGen_AttachMenuBotIcon::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, inactive);
            flags = setFlag(flags, FLAG_1, has_settings);
            flags = setFlag(flags, FLAG_2, request_write_access);
            stream.writeInt32(flags);
            stream.writeInt64(bot_id);
            stream.writeString(short_name);
            Vector.serializeEnum(stream, peer_types);
            Vector.serialize(stream, icons);
        }
    }

    public static class TL_messages_webViewResult extends TLObject {
        public static final int constructor = 0xaadf159b;

        public TLGen_BotInlineResult result;
        public ArrayList<TLGen_User> users = new ArrayList<>();

        public static TL_messages_webViewResult TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_messages_webViewResult result = TL_messages_webViewResult.constructor != constructor ? null : new TL_messages_webViewResult();
            return TLdeserialize(TL_messages_webViewResult.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            result = TLGen_BotInlineResult.TLdeserialize(stream, stream.readInt32(exception), exception);
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            result.serializeToStream(stream);
            Vector.serialize(stream, users);
        }
    }

    public static class RequestPeerType extends TLObject {

        public int flags;

        public Boolean creator;
        public TL_chatAdminRights user_admin_rights;
        public TL_chatAdminRights bot_admin_rights;
        public Boolean has_username;
        public Boolean forum;
        public Boolean bot_participant;

        public static RequestPeerType TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            RequestPeerType result = null;
            switch (constructor) {
                case TL_requestPeerTypeUser.constructor:
                    result = new TL_requestPeerTypeUser();
                    break;
                case TL_requestPeerTypeChat.constructor:
                    result = new TL_requestPeerTypeChat();
                    break;
                case TL_requestPeerTypeBroadcast.constructor:
                    result = new TL_requestPeerTypeBroadcast();
                    break;
                case TL_requestPeerTypeCreateBot.constructor:
                    result = new TL_requestPeerTypeCreateBot();
                    break;
            }
            return TLdeserialize(RequestPeerType.class, result, stream, constructor, exception);
        }
    }

    public static class TL_requestPeerTypeUser extends RequestPeerType {
        public static final int constructor = 0x5f3b8a00;

        public Boolean bot;
        public Boolean premium;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                bot = stream.readBool(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                premium = stream.readBool(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, bot != null);
            flags = setFlag(flags, FLAG_1, premium != null);
            stream.writeInt32(flags);
            if (bot != null) {
                stream.writeBool(bot);
            }
            if (premium != null) {
                stream.writeBool(premium);
            }
        }
    }

    public static class TL_requestPeerTypeChat extends RequestPeerType {
        public static final int constructor = 0xc9f06e1b;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            bot_participant = hasFlag(flags, FLAG_5);
            creator = hasFlag(flags, FLAG_0);
            if (hasFlag(flags, FLAG_3)) {
                has_username = stream.readBool(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                forum = stream.readBool(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                user_admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                bot_admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator != null && creator);
            flags = setFlag(flags, FLAG_1, user_admin_rights != null);
            flags = setFlag(flags, FLAG_2, bot_admin_rights != null);
            flags = setFlag(flags, FLAG_3, has_username != null);
            flags = setFlag(flags, FLAG_4, forum != null);
            flags = setFlag(flags, FLAG_5, bot_participant != null && bot_participant);
            stream.writeInt32(flags);
            if (has_username != null) {
                stream.writeBool(has_username);
            }
            if (forum != null) {
                stream.writeBool(forum);
            }
            if (user_admin_rights != null) {
                user_admin_rights.serializeToStream(stream);
            }
            if (bot_admin_rights != null) {
                bot_admin_rights.serializeToStream(stream);
            }
        }
    }

    public static class TL_requestPeerTypeBroadcast extends RequestPeerType {
        public static final int constructor = 0x339bef6c;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creator = hasFlag(flags, FLAG_0);
            if (hasFlag(flags, FLAG_3)) {
                has_username = stream.readBool(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                user_admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                bot_admin_rights = TL_chatAdminRights.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, creator != null && creator);
            flags = setFlag(flags, FLAG_1, user_admin_rights != null);
            flags = setFlag(flags, FLAG_2, bot_admin_rights != null);
            flags = setFlag(flags, FLAG_3, has_username != null);
            stream.writeInt32(flags);
            if (has_username != null) {
                stream.writeBool(has_username);
            }
            if (user_admin_rights != null) {
                user_admin_rights.serializeToStream(stream);
            }
            if (bot_admin_rights != null) {
                bot_admin_rights.serializeToStream(stream);
            }
        }
    }

    public static class TL_requestPeerTypeCreateBot extends RequestPeerType {
        public static final int constructor = 0x3e81e078;

        public boolean bot_managed;
        public String suggested_name;
        public String suggested_username;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            bot_managed = hasFlag(flags, FLAG_0);
            if (hasFlag(flags, FLAG_1)) {
                suggested_name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                suggested_username = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, bot_managed);
            flags = setFlag(flags, FLAG_1, suggested_name != null);
            flags = setFlag(flags, FLAG_2, suggested_username != null);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(suggested_name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(suggested_username);
            }
        }
    }

    public static class TL_simpleWebViewResultUrl extends TLObject {
        public static final int constructor = 0x882f76bb;

        public String url;

        public static TL_simpleWebViewResultUrl TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_simpleWebViewResultUrl result = TL_simpleWebViewResultUrl.constructor != constructor ? null : new TL_simpleWebViewResultUrl();
            return TLdeserialize(TL_simpleWebViewResultUrl.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            url = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(url);
        }
    }

    public static class TL_appWebViewResultUrl extends TLObject {
        public static final int constructor = 0x3c1b4f0d;

        public String url;

        public static TL_appWebViewResultUrl TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_appWebViewResultUrl result = TL_appWebViewResultUrl.constructor != constructor ? null : new TL_appWebViewResultUrl();
            return TLdeserialize(TL_appWebViewResultUrl.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            url = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(url);
        }
    }

    public static class TL_messageEntityCustomEmoji extends MessageEntity implements TLJsonBuilder.Serializable, TLJsonParser.Deserializable {
        public static final int constructor = 0xc8cf05f8;
        public static final String constructorName = "messageEntityCustomEmoji";

        public long document_id;
        public TLRPC.Document document; //custom

        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
            document_id = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
            stream.writeInt64(document_id);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
            builder.writeInt64("document_id", document_id);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
            document_id = parser.readInt64("document_id", 0);
        }

        @Override
        public int hashCode() {
            return Objects.hash(super.hashCode(), document_id);
        }
    }

    public static class TL_messageEntityFormattedDate extends MessageEntity implements TLJsonBuilder.Serializable, TLJsonParser.Deserializable {
        public static final int constructor = 0x904AC7C7;
        public static final String constructorName = "messageEntityFormattedDate";

        public boolean relative;
        public boolean short_time;
        public boolean long_time;
        public boolean short_date;
        public boolean long_date;
        public boolean day_of_week;
        public int date;

        public void applyFlags() {
            relative = hasFlag(flags, FLAG_0);
            short_time = hasFlag(flags, FLAG_1);
            long_time = hasFlag(flags, FLAG_2);
            short_date = hasFlag(flags, FLAG_3);
            long_date = hasFlag(flags, FLAG_4);
            day_of_week = hasFlag(flags, FLAG_5);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
            date = stream.readInt32(exception);
            applyFlags();
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, relative);
            flags = setFlag(flags, FLAG_1, short_time);
            flags = setFlag(flags, FLAG_2, long_time);
            flags = setFlag(flags, FLAG_3, short_date);
            flags = setFlag(flags, FLAG_4, long_date);
            flags = setFlag(flags, FLAG_5, day_of_week);
            stream.writeInt32(flags);
            stream.writeInt32(offset);
            stream.writeInt32(length);
            stream.writeInt32(date);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
            builder.writeBoolean("relative", relative);
            builder.writeBoolean("short_time", short_time);
            builder.writeBoolean("long_time", long_time);
            builder.writeBoolean("short_date", short_date);
            builder.writeBoolean("long_date", long_date);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
            relative = parser.readBoolean("relative", false);
            short_time = parser.readBoolean("short_time", false);
            long_time = parser.readBoolean("long_time", false);
            short_date = parser.readBoolean("short_date", false);
            long_date = parser.readBoolean("long_date", false);
        }
    }

    public static class TL_messageEntityDiffInsert extends MessageEntity implements TLJsonBuilder.Serializable, TLJsonParser.Deserializable {
        public static final int constructor = 0x71777116;
        public static final String constructorName = "messageEntityDiffInsert";

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static class TL_messageEntityDiffReplace extends MessageEntity implements TLJsonBuilder.Serializable, TLJsonParser.Deserializable {
        public static final int constructor = 0xc6c1e5a7;
        public static final String constructorName = "messageEntityDiffReplace";

        public String old_text;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
            old_text = stream.readString(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
            stream.writeString(old_text);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
            builder.writeString("old_text", old_text);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
            old_text = parser.readString("old_text");
        }
    }

    public static class TL_messageEntityDiffDelete extends MessageEntity implements TLJsonBuilder.Serializable, TLJsonParser.Deserializable {
        public static final int constructor = 0x652c1c5;
        public static final String constructorName = "messageEntityDiffDelete";

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            offset = stream.readInt32(exception);
            length = stream.readInt32(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(offset);
            stream.writeInt32(length);
        }

        @Override public void serializeToJson(TLJsonBuilder builder) {
            builder.writeString("_", constructorName);
            builder.writeInt32("offset", offset);
            builder.writeInt32("length", length);
        }

        @Override public void deserializeFromJson(TLJsonParser parser) {
            offset = parser.readInt32("offset", 0);
            length = parser.readInt32("length", 0);
        }
    }

    public static abstract class ForumTopic extends TLObject {
        public static TL_forumTopic TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(TL_forumTopic.class, fromConstructor(constructor), stream, constructor, exception);
        }

        protected static TL_forumTopic fromConstructor(int constructor) {
            switch (constructor) {
                case TL_forumTopicDeleted.constructor:      return new TL_forumTopicDeleted();
                case TL_forumTopic_layer147.constructor:    return new TL_forumTopic_layer147();
                case TL_forumTopic_layer215.constructor:    return new TL_forumTopic_layer215();
                case TL_forumTopic_layer223.constructor:    return new TL_forumTopic_layer223();
                case TL_forumTopic.constructor:             return new TL_forumTopic();
            }
            return null;
        }
    }

    public static class TL_forumTopicDeleted extends TL_forumTopic {
        public static final int constructor = 0x23f109b;

        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
        }
    }

    public static class TL_forumTopic_layer147 extends TL_forumTopic {
        public static final int constructor = 0x5920d6dc;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            my = hasFlag(flags, FLAG_1);
            closed = hasFlag(flags, FLAG_2);
            pinned = hasFlag(flags, FLAG_3);
            id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            title = stream.readString(exception);
            icon_color = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                icon_emoji_id = stream.readInt64(exception);
            }
            top_message = stream.readInt32(exception);
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            unread_mentions_count = stream.readInt32(exception);
            unread_reactions_count = stream.readInt32(exception);
            from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, my);
            flags = setFlag(flags, FLAG_2, closed);
            flags = setFlag(flags, FLAG_3, pinned);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(date);
            stream.writeString(title);
            stream.writeInt32(icon_color);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(icon_emoji_id);
            }
            stream.writeInt32(top_message);
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            stream.writeInt32(unread_mentions_count);
            stream.writeInt32(unread_reactions_count);
            from_id.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
        }
    }

    public static class TL_forumTopic_layer215 extends TL_forumTopic {
        public static final int constructor = 0x71701da9;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            my = hasFlag(flags, FLAG_1);
            closed = hasFlag(flags, FLAG_2);
            pinned = hasFlag(flags, FLAG_3);
            isShort = hasFlag(flags, FLAG_5);
            hidden = hasFlag(flags, FLAG_6);
            id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            title = stream.readString(exception);
            icon_color = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                icon_emoji_id = stream.readInt64(exception);
            }
            top_message = stream.readInt32(exception);
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            unread_mentions_count = stream.readInt32(exception);
            unread_reactions_count = stream.readInt32(exception);
            from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_4)) {
                draft = TLGen_DraftMessage.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, my);
            flags = setFlag(flags, FLAG_2, closed);
            flags = setFlag(flags, FLAG_3, pinned);
            flags = setFlag(flags, FLAG_5, isShort);
            flags = setFlag(flags, FLAG_6, hidden);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(date);
            stream.writeString(title);
            stream.writeInt32(icon_color);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(icon_emoji_id);
            }
            stream.writeInt32(top_message);
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            stream.writeInt32(unread_mentions_count);
            stream.writeInt32(unread_reactions_count);
            from_id.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_4)) {
                draft.serializeToStream(stream);
            }
        }
    }

    public static class TL_forumTopic_layer223 extends TL_forumTopic {
        public static final int constructor = 0xcdff0eca;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            my = hasFlag(flags, FLAG_1);
            closed = hasFlag(flags, FLAG_2);
            pinned = hasFlag(flags, FLAG_3);
            isShort = hasFlag(flags, FLAG_5);
            hidden = hasFlag(flags, FLAG_6);
            title_missing = hasFlag(flags, FLAG_7);
            id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            title = stream.readString(exception);
            icon_color = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                icon_emoji_id = stream.readInt64(exception);
            }
            top_message = stream.readInt32(exception);
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            unread_mentions_count = stream.readInt32(exception);
            unread_reactions_count = stream.readInt32(exception);
            from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_4)) {
                draft = TLGen_DraftMessage.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, my);
            flags = setFlag(flags, FLAG_2, closed);
            flags = setFlag(flags, FLAG_3, pinned);
            flags = setFlag(flags, FLAG_5, isShort);
            flags = setFlag(flags, FLAG_6, hidden);
            flags = setFlag(flags, FLAG_7, title_missing);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(date);
            if (peer == null) {
                // fake value for null-safety
                from_id.serializeToStream(stream);
            } else {
                peer.serializeToStream(stream);
            }
            stream.writeString(title);
            stream.writeInt32(icon_color);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(icon_emoji_id);
            }
            stream.writeInt32(top_message);
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            stream.writeInt32(unread_mentions_count);
            stream.writeInt32(unread_reactions_count);
            from_id.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_4)) {
                draft.serializeToStream(stream);
            }
        }
    }

    public static class TL_forumTopic extends ForumTopic {
        public static final int constructor = 0xFCDAD815;

        public int flags;
        public boolean my;
        public boolean closed;
        public boolean pinned;
        public boolean isShort;
        public boolean hidden;
        public boolean title_missing;
        public int id;
        public int date;
        public String title;
        public int icon_color;
        public long icon_emoji_id;
        public int top_message;
        public int read_inbox_max_id;
        public int read_outbox_max_id;
        public int unread_count;
        public int unread_mentions_count;
        public int unread_reactions_count;
        public int unread_poll_votes_count;
        public TLGen_Peer peer;
        public TLGen_Peer from_id;
        public TLGen_PeerNotifySettings notify_settings;
        public TLGen_DraftMessage draft;
        public Message topicStartMessage; // custom
        public ArrayList<MessageObject> groupedMessages; // custom
        public Message topMessage; // custom
        public String searchQuery; //custom
        public int pinnedOrder; // custom
        public int totalMessagesCount; // custom
        public boolean nopaid_messages_exception; // custom

        public static TL_forumTopic TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(TL_forumTopic.class, fromConstructor(constructor), stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            my = hasFlag(flags, FLAG_1);
            closed = hasFlag(flags, FLAG_2);
            pinned = hasFlag(flags, FLAG_3);
            isShort = hasFlag(flags, FLAG_5);
            hidden = hasFlag(flags, FLAG_6);
            title_missing = hasFlag(flags, FLAG_7);
            id = stream.readInt32(exception);
            date = stream.readInt32(exception);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            title = stream.readString(exception);
            icon_color = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                icon_emoji_id = stream.readInt64(exception);
            }
            top_message = stream.readInt32(exception);
            read_inbox_max_id = stream.readInt32(exception);
            read_outbox_max_id = stream.readInt32(exception);
            unread_count = stream.readInt32(exception);
            unread_mentions_count = stream.readInt32(exception);
            unread_reactions_count = stream.readInt32(exception);
            unread_poll_votes_count = stream.readInt32(exception);
            from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            notify_settings = TLGen_PeerNotifySettings.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_4)) {
                draft = TLGen_DraftMessage.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, my);
            flags = setFlag(flags, FLAG_2, closed);
            flags = setFlag(flags, FLAG_3, pinned);
            flags = setFlag(flags, FLAG_5, isShort);
            flags = setFlag(flags, FLAG_6, hidden);
            flags = setFlag(flags, FLAG_7, title_missing);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            stream.writeInt32(date);
            if (peer == null) {
                // fake value for null-safety
                from_id.serializeToStream(stream);
            } else {
                peer.serializeToStream(stream);
            }
            stream.writeString(title);
            stream.writeInt32(icon_color);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(icon_emoji_id);
            }
            stream.writeInt32(top_message);
            stream.writeInt32(read_inbox_max_id);
            stream.writeInt32(read_outbox_max_id);
            stream.writeInt32(unread_count);
            stream.writeInt32(unread_mentions_count);
            stream.writeInt32(unread_reactions_count);
            stream.writeInt32(unread_poll_votes_count);
            from_id.serializeToStream(stream);
            notify_settings.serializeToStream(stream);
            if (hasFlag(flags, FLAG_4)) {
                draft.serializeToStream(stream);
            }
        }
    }

    public static class TL_messageActionAttachMenuBotAllowed extends TLGen_MessageAction {
        public static final int constructor = 0xe7e75f97;

        public void readParams(InputSerializedData stream, boolean exception) {
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_messageActionRequestedPeer_layer168 extends TLGen_MessageAction_messageActionRequestedPeer {
        public static final int constructor = 0xfe77345d;

        public TLGen_Peer peer;

        public void readParams(InputSerializedData stream, boolean exception) {
            button_id = stream.readInt32(exception);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (peer == null) {
                return;
            }
            peers.add(peer);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(button_id);
            peer.serializeToStream(stream);
        }
    }

    public static class TL_inputReplyToStory_layer173 extends TLGen_InputReplyTo_inputReplyToStory {
        public static final int constructor = 0x15b0f283;

        public void readParams(InputSerializedData stream, boolean exception) {
            TLGen_InputUser user_id = TLGen_InputUser.TLdeserialize(stream, stream.readInt32(exception), exception);
            peer = new TLGen_InputPeer_inputPeerUser();
            peer.user_id = user_id.user_id;
            peer.access_hash = user_id.access_hash;
            story_id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            TLGen_InputPeer_inputPeerUser user_id = new TLGen_InputPeer_inputPeerUser();
            user_id.user_id = peer.user_id;
            user_id.access_hash = peer.access_hash;
            user_id.serializeToStream(stream);
            stream.writeInt32(story_id);
        }
    }

    public static class TL_inputMediaStory extends InputMedia {
        public static final int constructor = 0x89fdd778;

        public TLGen_InputPeer peer;
        public int id;

        public void readParams(InputSerializedData stream, boolean exception) {
            peer = TLGen_InputPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            id = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            peer.serializeToStream(stream);
            stream.writeInt32(id);
        }
    }

    public static class TL_messageMediaStory extends MessageMedia {
        public static final int constructor = 0x68cb6283;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            via_mention = hasFlag(flags, FLAG_1);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                storyItem = TL_stories.StoryItem.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, via_mention);
            stream.writeInt32(flags);
            peer.serializeToStream(stream);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_0)) {
                storyItem.serializeToStream(stream);
            }
        }
    }

    public static class TL_messageMediaStory_layer162 extends MessageMedia {
        public static final int constructor = 0xcbb20d88;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            via_mention = hasFlag(flags, FLAG_1);
            user_id = stream.readInt64(exception);
            id = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                storyItem = TL_stories.StoryItem.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            peer = new TLGen_Peer_peerUser();
            peer.user_id = user_id;
        }

        public void serializeToStream(OutputSerializedData stream) {
            if (storyItem != null) {
                flags |= 1;
            } else {
                flags &= ~1;
            }
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_1, via_mention);
            stream.writeInt32(flags);
            stream.writeInt64(peer.user_id);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_0)) {
                storyItem.serializeToStream(stream);
            }
        }
    }

    public static class TL_messageActionGiftCode_layer216 extends TLGen_MessageAction_messageActionGiftCode {
        public static final int constructor = 0x56d03994;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            via_giveaway = hasFlag(flags, FLAG_0);
            unclaimed = hasFlag(flags, FLAG_5);
            if (hasFlag(flags, FLAG_1)) {
                boost_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            days = stream.readInt32(exception) * 30;
            slug = stream.readString(exception);
            if (hasFlag(flags, FLAG_2)) {
                currency = stream.readString(exception);
                amount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                cryptoCurrency = stream.readString(exception);
                cryptoAmount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                message = TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, via_giveaway);
            flags = setFlag(flags, FLAG_5, unclaimed);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_1)) {
                boost_peer.serializeToStream(stream);
            }
            stream.writeInt32(Math.round(days / 30.0f));
            stream.writeString(slug);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(currency);
                stream.writeInt64(amount);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(cryptoCurrency);
                stream.writeInt64(cryptoAmount);
            }
            if (hasFlag(flags, FLAG_4)) {
                message.serializeToStream(stream);
            }
        }
    }

    public static class TL_messageActionGiftCode_layer189 extends TLGen_MessageAction_messageActionGiftCode {
        public static final int constructor = 0x678c2e09;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            via_giveaway = hasFlag(flags, FLAG_0);
            unclaimed = hasFlag(flags, FLAG_2);
            if (hasFlag(flags, FLAG_1)) {
                boost_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            days = stream.readInt32(exception) * 30;
            slug = stream.readString(exception);
            if (hasFlag(flags, FLAG_2)) {
                currency = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                amount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                cryptoCurrency = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                cryptoAmount = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, via_giveaway);
            flags = setFlag(flags, FLAG_2, unclaimed);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_1)) {
                boost_peer.serializeToStream(stream);
            }
            stream.writeInt32(Math.round(days / 30.0f));
            stream.writeString(slug);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(currency);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt64(amount);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(cryptoCurrency);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt64(cryptoAmount);
            }
        }
    }

    public static class TL_messageActionGiftCode_layer167 extends TLGen_MessageAction_messageActionGiftCode {
        public static final int constructor = 0xd2cfdb0e;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            via_giveaway = hasFlag(flags, FLAG_0);
            unclaimed = hasFlag(flags, FLAG_2);
            if (hasFlag(flags, FLAG_1)) {
                boost_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            days = stream.readInt32(exception) * 30;
            slug = stream.readString(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, via_giveaway);
            flags = setFlag(flags, FLAG_2, unclaimed);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_1)) {
                boost_peer.serializeToStream(stream);
            }
            stream.writeInt32(Math.round(days / 30.0f));
            stream.writeString(slug);
        }
    }

    
    
    public static class TL_messageMediaGiveawayResults extends MessageMedia {
        public static final int constructor = 0xceaa3ea1;

        public boolean only_new_subscribers;
        public boolean refunded;
        public long channel_id;
        public int additional_peers_count;
        public int launch_msg_id;
        public int winners_count;
        public int unclaimed_count;
        public ArrayList<Long> winners = new ArrayList<>();
        public int months;
        public long stars;
        public String prize_description;
        public int until_date;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            only_new_subscribers = hasFlag(flags, FLAG_0);
            refunded = hasFlag(flags, FLAG_2);
            channel_id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_3)) {
                additional_peers_count = stream.readInt32(exception);
            }
            launch_msg_id = stream.readInt32(exception);
            winners_count = stream.readInt32(exception);
            unclaimed_count = stream.readInt32(exception);
            winners = Vector.deserializeLong(stream, exception);
            if (hasFlag(flags, FLAG_4)) {
                months = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                prize_description = stream.readString(exception);
            }
            until_date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, only_new_subscribers);
            flags = setFlag(flags, FLAG_2, refunded);
            stream.writeInt32(flags);
            stream.writeInt64(channel_id);
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(additional_peers_count);
            }
            stream.writeInt32(launch_msg_id);
            stream.writeInt32(winners_count);
            stream.writeInt32(unclaimed_count);
            Vector.serializeLong(stream, winners);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(months);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt64(stars);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(prize_description);
            }
            stream.writeInt32(until_date);
        }
    }

    public static class TL_messageMediaGiveawayResults_layer186 extends TL_messageMediaGiveawayResults {
        public static final int constructor = 0xc6991068;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            only_new_subscribers = hasFlag(flags, FLAG_0);
            refunded = hasFlag(flags, FLAG_2);
            channel_id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_3)) {
                additional_peers_count = stream.readInt32(exception);
            }
            launch_msg_id = stream.readInt32(exception);
            winners_count = stream.readInt32(exception);
            unclaimed_count = stream.readInt32(exception);
            winners = Vector.deserializeLong(stream, exception);
            months = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_1)) {
                prize_description = stream.readString(exception);
            }
            until_date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, only_new_subscribers);
            flags = setFlag(flags, FLAG_2, refunded);
            stream.writeInt32(flags);
            stream.writeInt64(channel_id);
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(additional_peers_count);
            }
            stream.writeInt32(launch_msg_id);
            stream.writeInt32(winners_count);
            stream.writeInt32(unclaimed_count);
            Vector.serializeLong(stream, winners);
            stream.writeInt32(months);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(prize_description);
            }
            stream.writeInt32(until_date);
        }
    }

    public static class TL_messageMediaGiveaway extends MessageMedia {
        public static final int constructor = 0xaa073beb;

        public boolean only_new_subscribers;
        public boolean winners_are_visible;
        public ArrayList<Long> channels = new ArrayList<>();
        public ArrayList<String> countries_iso2 = new ArrayList<>();
        public String prize_description;
        public int quantity;
        public int months;
        public long stars;
        public int until_date;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            only_new_subscribers = hasFlag(flags, FLAG_0);
            winners_are_visible = hasFlag(flags, FLAG_2);
            channels = Vector.deserializeLong(stream, exception);
            if (hasFlag(flags, FLAG_1)) {
                countries_iso2 = Vector.deserializeString(stream, exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                prize_description = stream.readString(exception);
            }
            quantity = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_4)) {
                months = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                stars = stream.readInt64(exception);
            }
            until_date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, only_new_subscribers);
            flags = setFlag(flags, FLAG_2, winners_are_visible);
            stream.writeInt32(flags);
            Vector.serializeLong(stream, channels);
            if (hasFlag(flags, FLAG_1)) {
                Vector.serializeString(stream, countries_iso2);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(prize_description);
            }
            stream.writeInt32(quantity);
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt32(months);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt64(stars);
            }
            stream.writeInt32(until_date);
        }
    }

    public static class TL_messageMediaGiveaway_layer186 extends TL_messageMediaGiveaway {
        public static final int constructor = 0xdaad85b0;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            only_new_subscribers = hasFlag(flags, FLAG_0);
            winners_are_visible = hasFlag(flags, FLAG_2);
            channels = Vector.deserializeLong(stream, exception);
            if (hasFlag(flags, FLAG_1)) {
                countries_iso2 = Vector.deserializeString(stream, exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                prize_description = stream.readString(exception);
            }
            quantity = stream.readInt32(exception);
            months = stream.readInt32(exception);
            until_date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, only_new_subscribers);
            flags = setFlag(flags, FLAG_2, winners_are_visible);
            stream.writeInt32(flags);
            Vector.serializeLong(stream, channels);
            if (hasFlag(flags, FLAG_1)) {
                Vector.serializeString(stream, countries_iso2);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(prize_description);
            }
            stream.writeInt32(quantity);
            stream.writeInt32(months);
            stream.writeInt32(until_date);
        }
    }

    public static class TL_messageMediaGiveaway_layer167 extends TL_messageMediaGiveaway {
        public static final int constructor = 0x58260664;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            only_new_subscribers = hasFlag(flags, FLAG_0);
            channels = Vector.deserializeLong(stream, exception);
            if (hasFlag(flags, FLAG_1)) {
                countries_iso2 = Vector.deserializeString(stream, exception);
            }
            quantity = stream.readInt32(exception);
            months = stream.readInt32(exception);
            until_date = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, only_new_subscribers);
            stream.writeInt32(flags);
            Vector.serializeLong(stream, channels);
            if (hasFlag(flags, FLAG_1)) {
                Vector.serializeString(stream, countries_iso2);
            }
            stream.writeInt32(quantity);
            stream.writeInt32(months);
            stream.writeInt32(until_date);
        }
    }

    public static class TL_messageMediaPaidMedia extends MessageMedia {
        public static final int constructor = 0xa8852491;

        public void readParams(InputSerializedData stream, boolean exception) {
            stars_amount = stream.readInt64(exception);
            extended_media = Vector.deserialize(stream, TLGen_MessageExtendedMedia::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(stars_amount);
            Vector.serialize(stream, extended_media);
        }
    }

    public static class TL_messageMediaToDo extends MessageMedia {
        public static final int constructor = 0x8a53b014;
        
        public TLGen_TodoList todo;
        public ArrayList<TLGen_TodoCompletion> completions = new ArrayList<>();

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            todo = TLGen_TodoList.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_0)) {
                completions = Vector.deserialize(stream, TLGen_TodoCompletion::TLdeserialize, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            todo.serializeToStream(stream);
            if (hasFlag(flags, FLAG_0)) {
                Vector.serialize(stream, completions);
            }
        }
    }

    public static class TL_messageMediaWidget extends MessageMedia {
        public static final int constructor = 0x2238f214;

        public boolean is_copy;
        public boolean can_query;
        public boolean background_query;
        public int width;
        public int height;
        public byte[] payload;
        public String public_data;
        public long public_data_hash;
        public String chat_data;
        public long widget_id;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            is_copy = hasFlag(flags, FLAG_0);
            can_query = hasFlag(flags, FLAG_1);
            background_query = hasFlag(flags, FLAG_2);
            width = stream.readInt32(exception);
            height = stream.readInt32(exception);
            payload = stream.readByteArray(exception);
            if (hasFlag(flags, FLAG_3)) {
                public_data = stream.readString(exception);
                public_data_hash = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                chat_data = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                widget_id = stream.readInt64(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, is_copy);
            flags = setFlag(flags, FLAG_1, can_query);
            flags = setFlag(flags, FLAG_2, background_query);
            flags = setFlag(flags, FLAG_3, public_data != null);
            flags = setFlag(flags, FLAG_4, chat_data != null);
            flags = setFlag(flags, FLAG_5, widget_id != 0);
            stream.writeInt32(flags);
            stream.writeInt32(width);
            stream.writeInt32(height);
            stream.writeByteArray(payload);
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(public_data);
                stream.writeInt64(public_data_hash);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(chat_data);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt64(widget_id);
            }
        }
    }

    // layer 233 before the state became text (bytes, no public_data_hash), kept for messages cached with it; written
    // back in the current form
    public static class TL_messageMediaWidget_layer233 extends TL_messageMediaWidget {
        public static final int constructor = 0xa831bf37;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            is_copy = hasFlag(flags, FLAG_0);
            can_query = hasFlag(flags, FLAG_1);
            background_query = hasFlag(flags, FLAG_2);
            width = stream.readInt32(exception);
            height = stream.readInt32(exception);
            payload = stream.readByteArray(exception);
            if (hasFlag(flags, FLAG_3)) {
                public_data = new String(stream.readByteArray(exception), java.nio.charset.StandardCharsets.UTF_8);
            }
            if (hasFlag(flags, FLAG_4)) {
                chat_data = new String(stream.readByteArray(exception), java.nio.charset.StandardCharsets.UTF_8);
            }
            if (hasFlag(flags, FLAG_5)) {
                widget_id = stream.readInt64(exception);
            }
        }
    }

    // pre-release layer 233 (no flags), kept for messages cached with it
    public static class TL_messageMediaWidget_old extends TL_messageMediaWidget {
        public static final int constructor = 0xb7ed7b0d;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            width = stream.readInt32(exception);
            height = stream.readInt32(exception);
            payload = stream.readByteArray(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(width);
            stream.writeInt32(height);
            stream.writeByteArray(payload);
        }
    }


    public static class TL_payments_giveawayInfoResults_layer186 extends TLGen_payments_GiveawayInfo_giveawayInfoResults {
        public static final int constructor = 0xcd5570;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            winner = hasFlag(flags, FLAG_0);
            refunded = hasFlag(flags, FLAG_1);
            start_date = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                gift_code_slug = stream.readString(exception);
            }
            finish_date = stream.readInt32(exception);
            winners_count = stream.readInt32(exception);
            activated_count = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, winner);
            flags = setFlag(flags, FLAG_1, refunded);
            stream.writeInt32(flags);
            stream.writeInt32(start_date);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(gift_code_slug);
            }
            stream.writeInt32(finish_date);
            stream.writeInt32(winners_count);
            stream.writeInt32(activated_count);
        }
    }

    public static class TL_payments_checkedGiftCode extends TLObject {
        public static final int constructor = 0xeb983f8f;
        public static final long NO_USER_ID = -1L; //custom

        public int flags;
        public boolean via_giveaway;
        public TLGen_Peer from_id;
        public int giveaway_msg_id;
        public long to_id = NO_USER_ID;
        public int date;
        public int days;
        public int months;
        public int used_date;
        public TL_stories.Boost boost; //custom
        public ArrayList<TLGen_Chat> chats = new ArrayList<>();
        public ArrayList<TLGen_User> users = new ArrayList<>();

        public static TL_payments_checkedGiftCode TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_payments_checkedGiftCode result = TL_payments_checkedGiftCode.constructor != constructor ? null : new TL_payments_checkedGiftCode();
            return TLdeserialize(TL_payments_checkedGiftCode.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            via_giveaway = hasFlag(flags, FLAG_2);
            if (hasFlag(flags, FLAG_4)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                giveaway_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_0)) {
                to_id = stream.readInt64(exception);
            }
            date = stream.readInt32(exception);
            days = stream.readInt32(exception);
            months = (int) Math.round(days / 30.0f);
            if (hasFlag(flags, FLAG_1)) {
                used_date = stream.readInt32(exception);
            }
            chats = Vector.deserialize(stream, TLGen_Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = via_giveaway ? (flags | 4) : (flags & ~4);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_4)) {
                from_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(giveaway_msg_id);
            }
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(to_id);
            }
            stream.writeInt32(date);
            stream.writeInt32(days);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(used_date);
            }
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
        }
    }

    public static class TL_messageActionStarGift_layer211 extends TLGen_MessageAction_messageActionStarGift {
        public static final int constructor = 0x4717e8a4;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            name_hidden = hasFlag(flags, FLAG_0);
            saved = hasFlag(flags, FLAG_2);
            converted = hasFlag(flags, FLAG_3);
            upgraded = hasFlag(flags, FLAG_5);
            can_upgrade = hasFlag(flags, FLAG_10);
            refunded = hasFlag(flags, FLAG_9);
            prepaid_upgrade = hasFlag(flags, FLAG_13);
            gift = TL_stars.StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_1)) {
                message = TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                convert_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                upgrade_msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                upgrade_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
                saved_id = stream.readInt64(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, name_hidden);
            flags = setFlag(flags, FLAG_2, saved);
            flags = setFlag(flags, FLAG_3, converted);
            flags = setFlag(flags, FLAG_5, upgraded);
            flags = setFlag(flags, FLAG_10, can_upgrade);
            flags = setFlag(flags, FLAG_9, refunded);
            flags = setFlag(flags, FLAG_13, prepaid_upgrade);
            stream.writeInt32(flags);
            gift.serializeToStream(stream);
            if (hasFlag(flags, FLAG_1)) {
                message.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt64(convert_stars);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(upgrade_msg_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(upgrade_stars);
            }
            if (hasFlag(flags, FLAG_11)) {
                from_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_12)) {
                peer.serializeToStream(stream);
                stream.writeInt64(saved_id);
            }
        }
    }

    public static class TL_messageActionStarGiftUnique_layer210 extends TLGen_MessageAction_messageActionStarGiftUnique {
        public static final int constructor = 0x2e3ae60e;

        private long resale_stars;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            upgrade = hasFlag(flags, FLAG_0);
            transferred = hasFlag(flags, FLAG_1);
            saved = hasFlag(flags, FLAG_2);
            refunded = hasFlag(flags, FLAG_5);
            gift = TL_stars.StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                can_export_at = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                transfer_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
                saved_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                resale_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                can_transfer_at = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                can_resell_at = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, upgrade);
            flags = setFlag(flags, FLAG_1, transferred);
            flags = setFlag(flags, FLAG_2, saved);
            flags = setFlag(flags, FLAG_5, refunded);
            stream.writeInt32(flags);
            gift.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(can_export_at);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt64(transfer_stars);
            }
            if (hasFlag(flags, FLAG_6)) {
                from_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                peer.serializeToStream(stream);
                stream.writeInt64(saved_id);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(resale_stars);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(can_transfer_at);
            }
            if (hasFlag(flags, FLAG_10)) {
                stream.writeInt32(can_resell_at);
            }
        }
    }

    public static class PeerColor extends TLObject {
        public int flags;
        public int color;
        public long background_emoji_id;
        public long collectible_id;
        public long gift_emoji_id;
        
        public int accent_color;
        public ArrayList<Integer> colors;
        public int dark_accent_color;
        public ArrayList<Integer> dark_colors;

        public static PeerColor TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            PeerColor result = null;
            switch (constructor) {
                case TL_peerColor.constructor:
                    result = new TL_peerColor();
                    break;
                case TL_peerColorCollectible.constructor:
                    result = new TL_peerColorCollectible();
                    break;
                case TL_inputPeerColorCollectible.constructor:
                    result = new TL_inputPeerColorCollectible();
                    break;
            }
            return TLdeserialize(PeerColor.class, result, stream, constructor, exception);
        }
    }

    public static class TL_peerColor extends PeerColor {
        public static final int constructor = 0xb54b5acf;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            color = hasFlag(flags, FLAG_0) ? stream.readInt32(exception) : -1;
            if (hasFlag(flags, FLAG_1)) {
                background_emoji_id = stream.readInt64(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(color);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt64(background_emoji_id);
            }
        }
    }

    public static class TL_peerColorCollectible extends PeerColor {
        public static final int constructor = 0xb9c0639a;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            collectible_id = stream.readInt64(exception);
            gift_emoji_id = stream.readInt64(exception);
            background_emoji_id = stream.readInt64(exception);
            accent_color = stream.readInt32(exception);
            colors = Vector.deserializeInt(stream, exception);
            if (hasFlag(flags, FLAG_0)) {
                dark_accent_color = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                dark_colors = Vector.deserializeInt(stream, exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(collectible_id);
            stream.writeInt64(gift_emoji_id);
            stream.writeInt64(background_emoji_id);
            stream.writeInt32(accent_color);
            Vector.serializeInt(stream, colors);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt32(dark_accent_color);
            }
            if (hasFlag(flags, FLAG_1)) {
                Vector.serializeInt(stream, dark_colors);
            }
        }
    }
    
    public static class TL_inputPeerColorCollectible extends PeerColor {
        public static final int constructor = 0xb8ea86a9;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            collectible_id = stream.readInt64(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(collectible_id);
        }
    }

    public static class BroadcastRevenueBalances extends TLObject {

        public int flags;
        public boolean withdrawal_enabled;
        public long current_balance;
        public long available_balance;
        public long overall_revenue;

        public static BroadcastRevenueBalances TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            BroadcastRevenueBalances result = null;
            switch (constructor) {
                case TL_broadcastRevenueBalances.constructor:
                    result = new TL_broadcastRevenueBalances();
                    break;
                case TL_broadcastRevenueBalances_layer186.constructor:
                    result = new TL_broadcastRevenueBalances_layer186();
                    break;
            }
            return TLdeserialize(BroadcastRevenueBalances.class, result, stream, constructor, exception);
        }
    }

    public static class TL_broadcastRevenueBalances extends BroadcastRevenueBalances {
        public static final int constructor = 0xc3ff71e7;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            withdrawal_enabled = hasFlag(flags, FLAG_0);
            current_balance = stream.readInt64(exception);
            available_balance = stream.readInt64(exception);
            overall_revenue = stream.readInt64(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, withdrawal_enabled);
            stream.writeInt32(flags);
            stream.writeInt64(current_balance);
            stream.writeInt64(available_balance);
            stream.writeInt64(overall_revenue);
        }
    }

    public static class TL_broadcastRevenueBalances_layer186 extends TL_broadcastRevenueBalances {
        public static final int constructor = 0x8438f1c6;

        public void readParams(InputSerializedData stream, boolean exception) {
            current_balance = stream.readInt64(exception);
            available_balance = stream.readInt64(exception);
            overall_revenue = stream.readInt64(exception);
            withdrawal_enabled = true;
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(current_balance);
            stream.writeInt64(available_balance);
            stream.writeInt64(overall_revenue);
        }
    }

    public static <T extends TLObject> T deserialize(T object, InputSerializedData stream, boolean exception) {
        object.readParams(stream, exception);
        return object;
    }
    
    
    public static class TL_todoCompletion_layer216 extends TLGen_TodoCompletion_todoCompletion {
        public static final int constructor = 0x4cc120b7;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt32(exception);
            completed_by = new TLGen_Peer_peerUser();
            completed_by.user_id = stream.readInt64(exception);
            date = stream.readInt32(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(id);
            stream.writeInt64(DialogObject.getPeerDialogId(completed_by));
            stream.writeInt32(date);
        }
    }


    
    /** The first constructor with temporary codes: the url optional, the expiry at flags.1. */
    public static class TL_exportedNoPaidMessagesToken_layer232 extends TLGen_ExportedNoPaidMessagesToken_exportedNoPaidMessagesToken {
        public static final int constructor = 0xCF5105BE;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            token = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                expires = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, url != null);
            stream.writeInt32(flags);
            stream.writeString(token);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(url);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(expires);
            }
        }
    }

    /** Before temporary codes, still sent by servers that answer with the old constructor. */
    public static class TL_exportedNoPaidMessagesToken_legacy extends TLGen_ExportedNoPaidMessagesToken_exportedNoPaidMessagesToken {
        public static final int constructor = 0x9E8178A2;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            token = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                url = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, url != null);
            stream.writeInt32(flags);
            stream.writeString(token);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(url);
            }
        }
    }
}
