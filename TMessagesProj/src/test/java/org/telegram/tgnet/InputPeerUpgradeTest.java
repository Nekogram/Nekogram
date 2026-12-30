package org.telegram.tgnet;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.tlgen.*;

/** The 32-bit input peers of the local database are read into the actual classes and written with 64-bit ids. */
public class InputPeerUpgradeTest {

    private static final int[] IDS = {1, 777000, Integer.MAX_VALUE, 0, -1, Integer.MIN_VALUE};
    private static final long HASH = 0x8123456789abcdefL;
    private static final int MSG_ID = 42;

    /** An `Integer` takes 4 bytes, a `Long` takes 8. */
    private static byte[] bytes(Object... values) {
        final SerializedData stream = new SerializedData();
        for (Object value : values) {
            if (value instanceof Integer) {
                stream.writeInt32((Integer) value);
            } else {
                stream.writeInt64((Long) value);
            }
        }
        return stream.toByteArray();
    }

    private static TLGen_InputPeer read(byte[] bytes) {
        final SerializedData stream = new SerializedData(bytes);
        final TLGen_InputPeer peer = TLGen_InputPeer.TLdeserialize(stream, stream.readInt32(true), true);
        assertEquals(0, stream.remaining());
        return peer;
    }

    private static void assertWritten(byte[] expected, TLGen_InputPeer peer) {
        final SerializedData stream = new SerializedData();
        peer.serializeToStream(stream);
        assertArrayEquals(expected, stream.toByteArray());
    }

    @Test
    public void user() {
        for (int id : IDS) {
            final TLGen_InputPeer peer = read(bytes(0x7b8e7de6, id, HASH));
            assertTrue(peer instanceof TLGen_InputPeer_inputPeerUser);
            assertEquals(id, peer.user_id);
            assertEquals(HASH, peer.access_hash);
            assertWritten(bytes(0xdde8a54c, (long) id, HASH), peer);
        }
    }

    @Test
    public void chat() {
        for (int id : IDS) {
            final TLGen_InputPeer peer = read(bytes(0x179be863, id));
            assertTrue(peer instanceof TLGen_InputPeer_inputPeerChat);
            assertEquals(id, peer.chat_id);
            assertWritten(bytes(0x35a95cb9, (long) id), peer);
        }
    }

    @Test
    public void channel() {
        for (int id : IDS) {
            final TLGen_InputPeer peer = read(bytes(0x20adaef8, id, HASH));
            assertTrue(peer instanceof TLGen_InputPeer_inputPeerChannel);
            assertEquals(id, peer.channel_id);
            assertEquals(HASH, peer.access_hash);
            assertWritten(bytes(0x27bcbbfc, (long) id, HASH), peer);
        }
    }

    @Test
    public void userFromMessage() {
        for (int id : IDS) {
            final TLGen_InputPeer peer = read(bytes(0x17bae2e6, 0x20adaef8, 5, HASH, MSG_ID, id));
            assertTrue(peer instanceof TLGen_InputPeer_inputPeerUserFromMessage);
            assertTrue(peer.peer instanceof TLGen_InputPeer_inputPeerChannel);
            assertEquals(MSG_ID, peer.msg_id);
            assertEquals(id, peer.user_id);
            assertWritten(bytes(0xa87b0a1c, 0x27bcbbfc, 5L, HASH, MSG_ID, (long) id), peer);
        }
    }

    @Test
    public void channelFromMessage() {
        for (int id : IDS) {
            final TLGen_InputPeer peer = read(bytes(0x9c95f7bb, 0x179be863, 5, MSG_ID, id));
            assertTrue(peer instanceof TLGen_InputPeer_inputPeerChannelFromMessage);
            assertTrue(peer.peer instanceof TLGen_InputPeer_inputPeerChat);
            assertEquals(MSG_ID, peer.msg_id);
            assertEquals(id, peer.channel_id);
            assertWritten(bytes(0xbd2a0840, 0x35a95cb9, 5L, MSG_ID, (long) id), peer);
        }
    }
}
