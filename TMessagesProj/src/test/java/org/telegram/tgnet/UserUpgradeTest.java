package org.telegram.tgnet;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.tlgen.*;

/** The users of old layers are read into the actual classes and written with the actual ids. */
public class UserUpgradeTest {

    private static final int ID = 1234567890;
    private static final int FLAGS = TLObject.FLAG_1 | TLObject.FLAG_3 | TLObject.FLAG_14;

    /** A bot with a name and a username. */
    private static byte[] user(int constructor, int flags, Integer flags2, boolean isInt) {
        final SerializedData stream = new SerializedData();
        stream.writeInt32(constructor);
        stream.writeInt32(flags);
        if (flags2 != null) {
            stream.writeInt32(flags2);
        }
        if (isInt) {
            stream.writeInt32(ID);
        } else {
            stream.writeInt64(ID);
        }
        stream.writeString("name");
        if ((flags & TLObject.FLAG_3) != 0) {
            stream.writeString("username");
        }
        stream.writeInt32(5);
        return stream.toByteArray();
    }

    private static byte[] actual(int flags, int flags2) {
        return user(TLGen_User_user.constructor, flags, flags2, false);
    }

    private static TLGen_User read(byte[] bytes) {
        final SerializedData stream = new SerializedData(bytes);
        final TLGen_User user = TLGen_User.TLdeserialize(stream, stream.readInt32(true), true);
        assertEquals(0, stream.remaining());
        return user;
    }

    private static byte[] write(TLObject object) {
        final SerializedData stream = new SerializedData();
        object.serializeToStream(stream);
        return stream.toByteArray();
    }

    private static void check(byte[] old, int flags2) {
        final TLGen_User user = read(old);
        assertTrue(user instanceof TLGen_User_user);
        assertEquals(ID, user.id);
        assertEquals("name", user.first_name);
        assertEquals("username", user.username);
        assertEquals(5, user.bot_info_version);
        assertTrue(user.bot);
        assertArrayEquals(actual(FLAGS, flags2), write(user));
    }

    /** The app sets a bit in an object of an old layer, the old writer kept the bit without the param. */
    @Test
    public void users() {
        check(user(0x31774388, FLAGS, TLObject.FLAG_1 | TLObject.FLAG_21 | TLObject.FLAG_22, false), TLObject.FLAG_1);
        check(user(0x8f97c628, FLAGS, TLObject.FLAG_1 | TLObject.FLAG_5 | TLObject.FLAG_8 | TLObject.FLAG_15, false), TLObject.FLAG_1);
        check(user(0x5d99adee, FLAGS, null, false), 0);
        check(user(0x3ff6ecb0, FLAGS | TLObject.FLAG_30, null, false), 0);
        check(user(0x938458c1, FLAGS | TLObject.FLAG_28 | TLObject.FLAG_30, null, true), 0);
    }

    @Test
    public void empty() {
        final SerializedData old = new SerializedData();
        old.writeInt32(0x200250ba);
        old.writeInt32(ID);
        final SerializedData now = new SerializedData();
        now.writeInt32(TLGen_User_userEmpty.constructor);
        now.writeInt64(ID);
        final TLGen_User user = read(old.toByteArray());
        assertTrue(user instanceof TLGen_User_userEmpty);
        assertArrayEquals(now.toByteArray(), write(user));
    }

    /** The bit of `username` follows the value. */
    @Test
    public void username() {
        final TLGen_User user = read(actual(FLAGS, 0));
        user.username = null;
        assertArrayEquals(actual(FLAGS & ~TLObject.FLAG_3, 0), write(user));
        user.username = "username";
        assertArrayEquals(actual(FLAGS, 0), write(user));
    }

    /** `bot` and `bot_info_version`, `restricted` and `restriction_reason` share a bit, it is set by the first ones. */
    @Test
    public void sharedBits() {
        final TLGen_User_user user = new TLGen_User_user();
        user.bot = true;
        user.bot_info_version = 5;
        user.restricted = true;
        final TLGen_User_user copy = (TLGen_User_user) read(write(user));
        assertTrue(copy.bot);
        assertTrue(copy.restricted);
        assertEquals(5, copy.bot_info_version);
        copy.bot = false;
        copy.restricted = false;
        final TLGen_User_user last = (TLGen_User_user) read(write(copy));
        assertFalse(last.bot);
        assertFalse(last.restricted);
    }

    /** Hand-written classes: `stories_max_id` was `int`, `userContact` has no actual constructor. */
    @Test
    public void external() {
        final SerializedData stream = new SerializedData();
        stream.writeInt32(0x020b1422);
        stream.writeInt32(0);
        stream.writeInt32(TLObject.FLAG_5);
        stream.writeInt64(ID);
        stream.writeInt32(9);
        final TLGen_User user = read(stream.toByteArray());
        assertTrue(user instanceof TLGen_User_user);
        assertEquals(9, user.stories_max_id.max_id);
        assertArrayEquals(stream.toByteArray(), write(user));

        final TLRPC.TL_userContact_old2 contact = new TLRPC.TL_userContact_old2();
        contact.id = ID;
        contact.first_name = "name";
        contact.last_name = "";
        contact.username = "";
        contact.phone = "42";
        contact.photo = new TLRPC.TL_userProfilePhotoEmpty();
        contact.status = new TLGen_UserStatus_userStatusEmpty();
        final TLGen_User copy = read(write(contact));
        assertTrue(copy instanceof TLRPC.TL_userContact_old2);
        assertFalse(copy instanceof TLGen_User_user);
        assertEquals(ID, copy.id);
        assertNull(copy.color);
    }
}
