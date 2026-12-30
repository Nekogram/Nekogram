package org.telegram.tgnet;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.tlgen.*;

/** The full chats of old layers are read into the actual classes and written with the actual ids. */
public class ChatFullUpgradeTest {

    private static final long ID = 1234567890L;

    /** The old id and the last bit of `flags` that it has. */
    private static final int[][] CHATS = {
            {0xc9d31138, 19}, {0x46a6ffb4, 17}, {0x4dbdc099, 16}, {0x49a0a5d9, 16}, {0x8a1e2983, 15}, {0xf06c4018, 14}, {0xf3474af6, 13},
            {0x0dc8c181, 12}, {0x1b7c9db3, 11}, {0x22a235da, 7},
    };
    private static final int[] CHATS_WITH_INT_ID = {0x49a0a5d9, 0x8a1e2983, 0xf06c4018, 0xf3474af6, 0x0dc8c181, 0x1b7c9db3, 0x22a235da};
    /** The bits of the actual `chatFull`. */
    private static final int CHAT_BITS = 0x3ff9cc;

    /** The old id and the last bit of `flags` that it has, these layers have no `flags2`. */
    private static final int[][] CHANNELS = {
            {0x56662e2e, 29}, {0x59cff963, 28}, {0xe9b27a17, 27}, {0x2f532f3c, 27}, {0x548c3f93, 26}, {0x2548c037, 25}, {0x7a7de4f7, 23},
            {0xef3a6acd, 22}, {0xf0e6672a, 22},
    };
    private static final int[] CHANNELS_WITH_INT_ID = {0x2f532f3c, 0x548c3f93, 0x2548c037, 0x7a7de4f7, 0xef3a6acd, 0xf0e6672a};
    /** `exported_invite` was not optional. */
    private static final int[] WITH_INVITE = {0x0dc8c181, 0x1b7c9db3, 0x22a235da, 0xef3a6acd, 0xf0e6672a};
    /** The old id and the last bit of `flags2` that it has. */
    private static final int[][] CHANNELS_WITH_FLAGS2 = {
            {0xa04e8d3a, 24}, {0xe4e0b29d, 22}, {0xe07429de, 21}, {0x52d6806b, 20}, {0x9ff3b858, 17}, {0xbbab348d, 16}, {0x44c054a7, 12},
            {0x0f2bcb6f, 7}, {0x723027bd, 6}, {0xf2355507, 3},
    };

    private static int bitsAfter(int bit) {
        return -1 << (bit + 1);
    }

    private static boolean contains(int[] array, int value) {
        for (int i : array) {
            if (i == value) {
                return true;
            }
        }
        return false;
    }

    private static void writeId(SerializedData stream, boolean isInt, long id) {
        if (isInt) {
            stream.writeInt32((int) id);
        } else {
            stream.writeInt64(id);
        }
    }

    private static void writeInvite(SerializedData stream) {
        final TLGen_ExportedChatInvite invite = new TLGen_ExportedChatInvite_chatInviteExported();
        invite.link = "link";
        invite.serializeToStream(stream);
    }

    private static byte[] chat(int constructor, int flags) {
        final SerializedData stream = new SerializedData();
        stream.writeInt32(constructor);
        stream.writeInt32(flags);
        writeId(stream, contains(CHATS_WITH_INT_ID, constructor), ID);
        stream.writeString("about");
        final TLGen_ChatParticipants_chatParticipants participants = new TLGen_ChatParticipants_chatParticipants();
        participants.chat_id = ID;
        participants.serializeToStream(stream);
        new TLGen_PeerNotifySettings_peerNotifySettings().serializeToStream(stream);
        if (contains(WITH_INVITE, constructor) || constructor == TLGen_ChatFull_chatFull.constructor && (flags & TLObject.FLAG_13) != 0) {
            writeInvite(stream);
        }
        stream.writeInt32(7);
        return stream.toByteArray();
    }

    private static byte[] channel(int constructor, int flags, Integer flags2) {
        final boolean isInt = contains(CHANNELS_WITH_INT_ID, constructor);
        final SerializedData stream = new SerializedData();
        stream.writeInt32(constructor);
        stream.writeInt32(flags);
        if (flags2 != null) {
            stream.writeInt32(flags2);
        }
        writeId(stream, isInt, ID);
        stream.writeString("about");
        stream.writeInt32(1);
        stream.writeInt32(2);
        stream.writeInt32(3);
        new TLRPC.TL_photoEmpty().serializeToStream(stream);
        new TLGen_PeerNotifySettings_peerNotifySettings().serializeToStream(stream);
        if (contains(WITH_INVITE, constructor) || constructor == TLGen_ChatFull_channelFull.constructor && (flags & TLObject.FLAG_23) != 0) {
            writeInvite(stream);
        }
        stream.writeInt32(Vector.constructor);
        stream.writeInt32(0);
        writeId(stream, isInt, ID + 1);
        stream.writeInt32(4);
        writeId(stream, isInt, ID + 2);
        stream.writeInt32(5);
        return stream.toByteArray();
    }

    private static TLGen_ChatFull read(byte[] bytes) {
        final SerializedData stream = new SerializedData(bytes);
        final TLGen_ChatFull chat = TLGen_ChatFull.TLdeserialize(stream, stream.readInt32(true), true);
        assertEquals(0, stream.remaining());
        return chat;
    }

    private static byte[] write(TLObject object) {
        final SerializedData stream = new SerializedData();
        object.serializeToStream(stream);
        return stream.toByteArray();
    }

    /** The app sets a bit in an object of an old layer, the old writer kept the bit without the param. */
    @Test
    public void chats() {
        final int flags = TLObject.FLAG_6 | TLObject.FLAG_7;
        for (int[] old : CHATS) {
            for (int extra : new int[]{0, bitsAfter(old[1])}) {
                final TLGen_ChatFull chat = read(chat(old[0], flags | extra));
                assertTrue(chat instanceof TLGen_ChatFull_chatFull);
                assertEquals(ID, chat.id);
                assertEquals(7, chat.pinned_msg_id);
                assertTrue(chat.available_reactions instanceof TLGen_ChatReactions_chatReactionsNone);
                final int invite = contains(WITH_INVITE, old[0]) ? TLObject.FLAG_13 : 0;
                assertArrayEquals(chat(TLGen_ChatFull_chatFull.constructor, flags | invite | extra & ~CHAT_BITS), write(chat));
            }
        }
    }

    @Test
    public void channels() {
        final int flags = TLObject.FLAG_4 | TLObject.FLAG_14 | TLObject.FLAG_19;
        for (int[] old : CHANNELS) {
            for (int extra : new int[]{0, bitsAfter(old[1]) & ~(1 << 31)}) {
                final int invite = contains(WITH_INVITE, old[0]) ? TLObject.FLAG_23 : 0;
                checkChannel(channel(old[0], flags | extra, null), flags | invite, 0);
            }
        }
        for (int[] old : CHANNELS_WITH_FLAGS2) {
            for (int extra : new int[]{0, bitsAfter(old[1])}) {
                checkChannel(channel(old[0], flags, TLObject.FLAG_1 | extra), flags, TLObject.FLAG_1 | extra & bitsAfter(25));
            }
        }
    }

    private static void checkChannel(byte[] bytes, int flags, int flags2) {
        final TLGen_ChatFull channel = read(bytes);
        assertTrue(channel instanceof TLGen_ChatFull_channelFull);
        assertEquals(ID, channel.id);
        assertEquals(ID + 1, channel.migrated_from_chat_id);
        assertEquals(ID + 2, channel.linked_chat_id);
        assertEquals(5, channel.pts);
        assertTrue(channel.has_scheduled);
        assertTrue(channel.available_reactions instanceof TLGen_ChatReactions_chatReactionsNone);
        assertArrayEquals(channel(TLGen_ChatFull_channelFull.constructor, flags, flags2), write(channel));
    }

    /** `translations_disabled` of a basic group is kept in the flags word. */
    @Test
    public void translationsDisabled() {
        final TLGen_ChatFull chat = read(chat(TLGen_ChatFull_chatFull.constructor, TLObject.FLAG_6 | TLObject.FLAG_19));
        assertTrue(chat.translations_disabled);
        chat.translations_disabled = false;
        assertArrayEquals(chat(TLGen_ChatFull_chatFull.constructor, TLObject.FLAG_6), write(chat));
    }

    /** Layers 136-144 have a list of emoji, the class is hand-written. */
    @Test
    public void emojiReactions() {
        final SerializedData stream = new SerializedData();
        final byte[] base = chat(0xd18ee226, TLObject.FLAG_6 | TLObject.FLAG_18);
        stream.writeBytes(base);
        stream.writeInt32(Vector.constructor);
        stream.writeInt32(1);
        stream.writeString("A");
        final TLGen_ChatFull chat = read(stream.toByteArray());
        final TLGen_ChatReactions_chatReactionsSome some = (TLGen_ChatReactions_chatReactionsSome) chat.available_reactions;
        assertEquals("A", ((TLRPC.TL_reactionEmoji) some.reactions.get(0)).emoticon);
        assertArrayEquals(stream.toByteArray(), write(chat));
    }
}
