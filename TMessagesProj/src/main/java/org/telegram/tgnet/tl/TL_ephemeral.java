package org.telegram.tgnet.tl;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;

public class TL_ephemeral {

    /* Ephemeral Message */

    public static class TL_ephemeralMessage_layer229_old extends TLGen_EphemeralMessage_ephemeralMessage {
        public static final int constructor = 0x8EF3E491;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            out = hasFlag(flags, FLAG_0);
            welcome = hasFlag(flags, FLAG_5);
            invert_media = hasFlag(flags, FLAG_7);
            id = stream.readInt32(exception);
            from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            receiver_id = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_1)) {
                top_msg_id = stream.readInt32(exception);
            }
            date = stream.readInt32(exception);
            message = stream.readString(exception);
            if (hasFlag(flags, FLAG_2)) {
                entities = Vector.deserialize(stream, TLRPC.MessageEntity::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                media = TLRPC.MessageMedia.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                reply_markup = TLRPC.ReplyMarkup.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_to = TLRPC.MessageReplyHeader.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                rich_message = TLGen_RichMessage.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, out);
            flags = setFlag(flags, FLAG_2, entities != null);
            flags = setFlag(flags, FLAG_3, media != null);
            flags = setFlag(flags, FLAG_4, reply_markup != null);
            flags = setFlag(flags, FLAG_5, welcome);
            flags = setFlag(flags, FLAG_6, reply_to != null);
            flags = setFlag(flags, FLAG_7, invert_media);
            flags = setFlag(flags, FLAG_8, rich_message != null);
            stream.writeInt32(flags);
            stream.writeInt32(id);
            from_id.serializeToStream(stream);
            peer_id.serializeToStream(stream);
            stream.writeInt64(receiver_id);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(top_msg_id);
            }
            stream.writeInt32(date);
            stream.writeString(message);
            if (hasFlag(flags, FLAG_2)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_3)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                reply_to.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                rich_message.serializeToStream(stream);
            }
        }
    }

    /* Methods */

    public static class TL_editMessage extends TLMethod_messages_editMessage {
        public static final int constructor = 0x22bae135;

        public int flags;
        public boolean invert_media;
        public boolean welcome;
        public TLGen_InputUser receiver_id;

        @Override
        public String getName() {
            return "ephemeral.editMessage";
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, message != null);
            flags = setFlag(flags, FLAG_1, entities != null);
            flags = setFlag(flags, FLAG_2, reply_markup != null);
            flags = setFlag(flags, FLAG_3, media != null);
            flags = setFlag(flags, FLAG_4, rich_message != null);
            flags = setFlag(flags, FLAG_5, invert_media);
            flags = setFlag(flags, FLAG_6, welcome);
            flags = setFlag(flags, FLAG_7, peer != null);
            flags = setFlag(flags, FLAG_8, transcribed);
            flags = setFlag(flags, FLAG_9, transcription_timestamps != null);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_7)) {
                peer.serializeToStream(stream);
            }
            receiver_id.serializeToStream(stream);
            stream.writeInt32(id);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(message);
            }
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, transcription_timestamps);
            }
            if (hasFlag(flags, FLAG_3)) {
                media.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_1)) {
                Vector.serialize(stream, entities);
            }
            if (hasFlag(flags, FLAG_2)) {
                reply_markup.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                rich_message.serializeToStream(stream);
            }
        }
    }
}
