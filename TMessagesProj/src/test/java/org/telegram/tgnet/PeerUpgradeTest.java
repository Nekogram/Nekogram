package org.telegram.tgnet;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.tlgen.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** The 32-bit peers of the local database are read into the actual classes and written with 64-bit ids. */
public class PeerUpgradeTest {

    private static final int[] IDS = {1, 777000, Integer.MAX_VALUE, 0, -1, Integer.MIN_VALUE};

    private static byte[] bytes32(int constructor, int id) {
        return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(constructor).putInt(id).array();
    }

    private static byte[] bytes64(int constructor, long id) {
        return ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(constructor).putLong(id).array();
    }

    private static TLGen_Peer read(byte[] bytes) {
        final SerializedData stream = new SerializedData(bytes);
        final TLGen_Peer peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(true), true);
        assertEquals(0, stream.remaining());
        return peer;
    }

    private static byte[] write(TLGen_Peer peer) {
        final SerializedData stream = new SerializedData();
        peer.serializeToStream(stream);
        return stream.toByteArray();
    }

    private static void assertPeer(Class<?> type, long userId, long chatId, long channelId, TLGen_Peer peer) {
        assertTrue(type.isInstance(peer));
        assertEquals(userId, peer.user_id);
        assertEquals(chatId, peer.chat_id);
        assertEquals(channelId, peer.channel_id);
    }

    @Test
    public void user() {
        for (int id : IDS) {
            final TLGen_Peer peer = read(bytes32(0x9db1bc6d, id));
            assertPeer(TLGen_Peer_peerUser.class, id, 0, 0, peer);
            assertArrayEquals(bytes64(0x59511722, id), write(peer));
        }
    }

    @Test
    public void chat() {
        for (int id : IDS) {
            final TLGen_Peer peer = read(bytes32(0xbad0e5bb, id));
            assertPeer(TLGen_Peer_peerChat.class, 0, id, 0, peer);
            assertArrayEquals(bytes64(0x36c6019a, id), write(peer));
        }
    }

    @Test
    public void channel() {
        for (int id : IDS) {
            final TLGen_Peer peer = read(bytes32(0xbddde532, id));
            assertPeer(TLGen_Peer_peerChannel.class, 0, 0, id, peer);
            assertArrayEquals(bytes64(0xa2a5371e, id), write(peer));
        }
    }

    @Test
    public void actualIds() {
        final long id = 7_000_000_000L;
        assertPeer(TLGen_Peer_peerUser.class, id, 0, 0, read(bytes64(0x59511722, id)));
        assertPeer(TLGen_Peer_peerChat.class, 0, id, 0, read(bytes64(0x36c6019a, id)));
        assertPeer(TLGen_Peer_peerChannel.class, 0, 0, id, read(bytes64(0xa2a5371e, id)));
    }
}
