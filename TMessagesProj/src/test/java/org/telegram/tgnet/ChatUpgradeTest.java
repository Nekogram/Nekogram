package org.telegram.tgnet;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.tlgen.*;

/** The chats of old layers are read into the actual classes and written with the actual ids. */
public class ChatUpgradeTest {

    private static final int ID = 1234567890;
    private static final int CHANNEL_FLAGS = TLObject.FLAG_5 | TLObject.FLAG_6 | TLObject.FLAG_17;

    private static void writeId(SerializedData stream, boolean isInt) {
        if (isInt) {
            stream.writeInt32(ID);
        } else {
            stream.writeInt64(ID);
        }
    }

    /** A public channel with the number of subscribers. */
    private static byte[] channel(int constructor, int flags, Integer flags2) {
        final SerializedData stream = new SerializedData();
        stream.writeInt32(constructor);
        stream.writeInt32(flags);
        if (flags2 != null) {
            stream.writeInt32(flags2);
        }
        stream.writeInt64(ID);
        stream.writeString("title");
        stream.writeString("username");
        new TLRPC.TL_chatPhotoEmpty().serializeToStream(stream);
        stream.writeInt32(3);
        stream.writeInt32(4);
        return stream.toByteArray();
    }

    private static byte[] forbidden(int constructor, Integer flags, boolean isInt, boolean hasDate) {
        final SerializedData stream = new SerializedData();
        stream.writeInt32(constructor);
        if (flags != null) {
            stream.writeInt32(flags);
        }
        writeId(stream, isInt);
        stream.writeInt64(7);
        stream.writeString("title");
        if (hasDate) {
            stream.writeInt32(8);
        }
        return stream.toByteArray();
    }

    /** `chatEmpty` and `chatForbidden`. */
    private static byte[] small(int constructor, boolean isInt, String title) {
        final SerializedData stream = new SerializedData();
        stream.writeInt32(constructor);
        writeId(stream, isInt);
        if (title != null) {
            stream.writeString(title);
        }
        return stream.toByteArray();
    }

    private static TLGen_Chat read(byte[] bytes) {
        final SerializedData stream = new SerializedData(bytes);
        final TLGen_Chat chat = TLGen_Chat.TLdeserialize(stream, stream.readInt32(true), true);
        assertEquals(0, stream.remaining());
        assertEquals(ID, chat.id);
        return chat;
    }

    private static byte[] write(TLObject object) {
        final SerializedData stream = new SerializedData();
        object.serializeToStream(stream);
        return stream.toByteArray();
    }

    /** The app sets a bit in an object of an old layer, the old writer kept the bit without the param. */
    @Test
    public void channels() {
        checkChannel(channel(0xd49f34c6, CHANNEL_FLAGS, TLObject.FLAG_15 | TLObject.FLAG_22), TLObject.FLAG_15);
        checkChannel(channel(0x1c32b11c, CHANNEL_FLAGS, TLObject.FLAG_15 | TLObject.FLAG_20), TLObject.FLAG_15);
        checkChannel(channel(0x83259464, CHANNEL_FLAGS, TLObject.FLAG_4 | TLObject.FLAG_7 | TLObject.FLAG_18), 0);
        checkChannel(channel(0x8261ac61, CHANNEL_FLAGS, null), 0);
    }

    private static void checkChannel(byte[] old, int flags2) {
        final TLGen_Chat chat = read(old);
        assertTrue(chat instanceof TLGen_Chat_channel);
        assertTrue(chat.broadcast);
        assertEquals("title", chat.title);
        assertEquals("username", chat.username);
        assertEquals(3, chat.date);
        assertEquals(4, chat.participants_count);
        assertArrayEquals(channel(TLGen_Chat_channel.constructor, CHANNEL_FLAGS, flags2), write(chat));
    }

    @Test
    public void forbiddenChannels() {
        final int flags = TLObject.FLAG_8;
        checkForbidden(forbidden(0x289da732, flags | TLObject.FLAG_10 | TLObject.FLAG_16, true, true), flags | TLObject.FLAG_16, true);
        checkForbidden(forbidden(0x8537784f, flags | TLObject.FLAG_16, true, false), flags, false);
        checkForbidden(forbidden(0x2d85832c, null, true, false), 0, false);
    }

    private static void checkForbidden(byte[] old, int flags, boolean hasDate) {
        final TLGen_Chat chat = read(old);
        assertTrue(chat instanceof TLGen_Chat_channelForbidden);
        assertEquals("title", chat.title);
        assertEquals(7, chat.access_hash);
        assertArrayEquals(forbidden(TLGen_Chat_channelForbidden.constructor, flags, false, hasDate), write(chat));
    }

    /** `chatEmpty` has no title in the scheme. */
    @Test
    public void chats() {
        for (byte[] bytes : new byte[][]{small(0x9ba2d800, true, null), small(TLGen_Chat_chatEmpty.constructor, false, null)}) {
            final TLGen_Chat chat = read(bytes);
            assertTrue(chat instanceof TLGen_Chat_chatEmpty);
            assertEquals("DELETED", chat.title);
            assertArrayEquals(small(TLGen_Chat_chatEmpty.constructor, false, null), write(chat));
        }
        final TLGen_Chat chat = read(small(0x07328bdb, true, "title"));
        assertTrue(chat instanceof TLGen_Chat_chatForbidden);
        assertEquals("title", chat.title);
        assertArrayEquals(small(TLGen_Chat_chatForbidden.constructor, false, "title"), write(chat));
    }

    /** `kicked` is only in the hand-written class of layer 131. */
    @Test
    public void kicked() {
        final SerializedData stream = new SerializedData();
        stream.writeInt32(0x3bda1bde);
        stream.writeInt32(TLObject.FLAG_1);
        stream.writeInt32(ID);
        stream.writeString("title");
        new TLRPC.TL_chatPhotoEmpty().serializeToStream(stream);
        stream.writeInt32(2);
        stream.writeInt32(3);
        stream.writeInt32(4);
        final TLGen_Chat chat = read(stream.toByteArray());
        assertTrue(chat instanceof TLGen_Chat_chat);
        assertTrue(chat.kicked);
        assertFalse(chat.left);
        assertEquals(4, chat.version);
        assertArrayEquals(stream.toByteArray(), write(chat));
    }
}
