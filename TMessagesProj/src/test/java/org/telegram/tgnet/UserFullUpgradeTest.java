package org.telegram.tgnet;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import org.telegram.tlgen.*;

/** The full users of old layers are read into the actual class and written with the actual id. */
public class UserFullUpgradeTest {

    private static final long ID = 5000000000L;
    /** The old id and the bits of `flags2` whose params it does not have. */
    private static final int[][] OLD = {
            {0xb90c2afd, bits(28)},
            {0x06cbe645, bits(19, 27, 28)},
            {0xa02bc13e, bits(19, 25, 26, 27, 28)},
            {0xc577b5ad, bits(19, 22, 23, 24, 25, 26, 27, 28)},
    };

    private static int bits(int... numbers) {
        int result = 0;
        for (int n : numbers) {
            result |= 1 << n;
        }
        return result;
    }

    /** A user with the bio and the number of gifts, both have `manual` bits. */
    private static byte[] bytes(int constructor, int flags2) {
        final SerializedData stream = new SerializedData();
        stream.writeInt32(constructor);
        stream.writeInt32(TLObject.FLAG_1 | TLObject.FLAG_4);
        stream.writeInt32(flags2);
        stream.writeInt64(ID);
        stream.writeString("bio");
        new TLGen_PeerSettings_peerSettings().serializeToStream(stream);
        new TLGen_PeerNotifySettings_peerNotifySettings().serializeToStream(stream);
        stream.writeInt32(3);
        stream.writeInt32(7);
        return stream.toByteArray();
    }

    private static TLGen_UserFull read(byte[] bytes) {
        final SerializedData stream = new SerializedData(bytes);
        final TLGen_UserFull user = TLGen_UserFull.TLdeserialize(stream, stream.readInt32(true), true);
        assertEquals(0, stream.remaining());
        return user;
    }

    private static void check(int constructor, int flags2, int expectedFlags2) {
        final TLGen_UserFull user = read(bytes(constructor, flags2));
        assertEquals(ID, user.id);
        assertEquals("bio", user.about);
        assertEquals(3, user.common_chats_count);
        assertEquals(7, user.stargifts_count);
        assertEquals(expectedFlags2, user.flags2);
        assertNull(user.note);

        final SerializedData stream = new SerializedData();
        user.serializeToStream(stream);
        assertArrayEquals(bytes(TLGen_UserFull_userFull.constructor, expectedFlags2), stream.toByteArray());
    }

    @Test
    public void oldIds() {
        for (int[] old : OLD) {
            check(old[0], TLObject.FLAG_8, TLObject.FLAG_8);
        }
    }

    /** The app sets a bit in an object of an old layer, the old writer kept the bit without the param. */
    @Test
    public void bitsWithoutParams() {
        for (int[] old : OLD) {
            check(old[0], TLObject.FLAG_8 | old[1], TLObject.FLAG_8);
        }
    }
}
