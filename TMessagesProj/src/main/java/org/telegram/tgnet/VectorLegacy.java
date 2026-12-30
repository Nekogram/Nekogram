package org.telegram.tgnet;

import java.util.ArrayList;
import org.telegram.tlgen.*;

public class VectorLegacy {
    private VectorLegacy() {

    }

    public static ArrayList<Long> deserialize_IntAsLong(InputSerializedData stream, boolean exception) {
        ArrayList<Integer> res = Vector.deserializeInt(stream, exception);
        ArrayList<Long> result = new ArrayList<>(res.size());
        for (int num : res) {
            result.add((long) num);
        }
        return result;
    }

    public static ArrayList<TLGen_Peer> deserialize_IntUserIdAsPeer(InputSerializedData stream, boolean exception) {
        ArrayList<Integer> userIds = Vector.deserializeInt(stream, exception);
        final ArrayList<TLGen_Peer> result = new ArrayList<>(userIds.size());
        for (int userId: userIds) {
            TLGen_Peer_peerUser user = new TLGen_Peer_peerUser();
            user.user_id = userId;
            result.add(user);
        }

        return result;
    }

    public static void serialize_PeerAsIntUserId(OutputSerializedData stream, ArrayList<TLGen_Peer> objects) {
        stream.writeInt32(Vector.constructor);
        final int count = objects.size();
        stream.writeInt32(count);
        for (int a = 0; a < count; a++) {
            stream.writeInt32((int) objects.get(a).user_id);
        }
    }

    public static ArrayList<TLGen_Peer> deserialize_LongUserIdAsPeer(InputSerializedData stream, boolean exception) {
        ArrayList<Long> userIds = Vector.deserializeLong(stream, exception);
        final ArrayList<TLGen_Peer> result = new ArrayList<>(userIds.size());
        for (long userId: userIds) {
            TLGen_Peer_peerUser user = new TLGen_Peer_peerUser();
            user.user_id = userId;
            result.add(user);
        }

        return result;
    }

    public static void serialize_PeerAsLongUserId(OutputSerializedData stream, ArrayList<TLGen_Peer> objects) {
        stream.writeInt32(Vector.constructor);
        final int count = objects.size();
        stream.writeInt32(count);
        for (int a = 0; a < count; a++) {
            stream.writeInt64(objects.get(a).user_id);
        }
    }
}
