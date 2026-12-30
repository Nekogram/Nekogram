package org.telegram.tgnet.tl;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLParseException;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;

import java.util.ArrayList;

public class TL_chatlists {
    public static class TL_exportedChatlistInvite extends TLObject {
        public static final int constructor = 0xc5181ac;

        public int flags;
        public boolean revoked;
        public String title;
        public String url;
        public ArrayList<TLGen_Peer> peers = new ArrayList<>();

        public static TL_exportedChatlistInvite TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_exportedChatlistInvite result = TL_exportedChatlistInvite.constructor != constructor ? null : new TL_exportedChatlistInvite();
            return TLdeserialize(TL_exportedChatlistInvite.class, result, stream, constructor, exception);
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            revoked = hasFlag(flags, 1);
            title = stream.readString(exception);
            url = stream.readString(exception);
            peers = Vector.deserialize(stream, TLGen_Peer::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = revoked ? (flags | 1) : (flags & ~1);
            stream.writeInt32(flags);
            stream.writeString(title);
            stream.writeString(url);
            Vector.serialize(stream, peers);
        }
    }

    public static class TL_chatlists_chatlistInvite_layer195 extends TLGen_chatlists_ChatlistInvite_chatlistInvite {
        public static final int constructor = 0x1dcd839d;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            title = new TLRPC.TL_textWithEntities();
            title.text = stream.readString(exception);
            if ((flags & 1) > 0) {
                emoticon = stream.readString(exception);
            }
            peers = Vector.deserialize(stream, TLGen_Peer::TLdeserialize, exception);
            chats = Vector.deserialize(stream, TLGen_Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            title.serializeToStream(stream);
            if ((flags & 1) > 0) {
                stream.writeString(emoticon);
            }
            Vector.serialize(stream, peers);
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
        }
    }

}
