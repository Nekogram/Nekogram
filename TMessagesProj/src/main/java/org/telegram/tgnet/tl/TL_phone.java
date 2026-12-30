package org.telegram.tgnet.tl;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLParseException;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;

import java.util.ArrayList;

import me.vkryl.core.BitwiseUtils;

public class TL_phone {

    public static class TL_phoneCallProtocol_layer110 extends TLGen_PhoneCallProtocol_phoneCallProtocol {
        public static final int constructor = 0xa2bb35cb;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            udp_p2p = hasFlag(flags, 1);
            udp_reflector = hasFlag(flags, 2);
            min_layer = stream.readInt32(exception);
            max_layer = stream.readInt32(exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, udp_p2p);
            flags = setFlag(flags, 2, udp_reflector);
            stream.writeInt32(flags);
            stream.writeInt32(min_layer);
            stream.writeInt32(max_layer);
        }
    }

    public static class groupCallDonor extends TLObject {
        public static final int constructor = 0xee430c85;

        public int flags;
        public boolean top;
        public boolean my;
        public boolean anonymous;
        public TLGen_Peer peer_id;
        public long stars;

        public static groupCallDonor TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(
                groupCallDonor.class,
                constructor == groupCallDonor.constructor ?
                    new groupCallDonor() :
                    null,
                stream,
                constructor,
                exception
            );
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, top);
            flags = setFlag(flags, FLAG_1, my);
            flags = setFlag(flags, FLAG_2, anonymous);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_3)) {
                peer_id.serializeToStream(stream);
            }
            stream.writeInt64(stars);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            top = hasFlag(flags, FLAG_0);
            my = hasFlag(flags, FLAG_1);
            anonymous = hasFlag(flags, FLAG_2);
            if (hasFlag(flags, FLAG_3)) {
                peer_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            stars = stream.readInt64(exception);
        }
    }
}
