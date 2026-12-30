package org.telegram.tgnet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.messenger.utils.tlutils.TLChatThemeHelper;
import org.telegram.messenger.utils.tlutils.TLStarGiftAttributeHelper;
import org.telegram.tgnet.tl.TL_bots;
import org.telegram.tlgen.*;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** The other types with `upgrade` lines: objects of old ids are read into the actual classes and written with the actual ids. */
public class TypeUpgradeTest {

    private static byte[] bytes(String hex) {
        final byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return bytes;
    }

    private static String write(TLObject object) {
        final SerializedData stream = new SerializedData();
        object.serializeToStream(stream);
        final StringBuilder hex = new StringBuilder();
        for (byte b : stream.toByteArray()) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }

    private static TLObject read(String type, String hex) throws Exception {
        final Method method = Class.forName("org.telegram.tlgen." + type).getMethod("TLdeserialize", InputSerializedData.class, int.class, boolean.class);
        final SerializedData stream = new SerializedData(bytes(hex));
        final TLObject object = (TLObject) method.invoke(null, stream, stream.readInt32(true), true);
        assertEquals(type + " " + hex, 0, stream.remaining());
        return object;
    }

    @Test
    public void upgrade() throws Exception {
        final Set<String> ids = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(getClass().getResourceAsStream("/tl_upgrade.txt"), StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.startsWith("#")) {
                    continue;
                }
                final String[] parts = line.split(" ");
                assertNotEquals(parts[1].substring(0, 8), parts[2].substring(0, 8));
                assertEquals(line, parts[2], write(read(parts[0], parts[1])));
                assertEquals(line, parts[2], write(read(parts[0], parts[2])));
                ids.add(parts[1].substring(0, 8));
            }
        }
        assertEquals(129, ids.size());
    }

    /** `Vector<int>` became `Vector<long>`, a number keeps its sign. */
    @Test
    public void vectorOfInts() throws Exception {
        final TLObject action = read("TLGen_MessageAction", "37738a48" + "15c4b51c" + "03000000" + "28db0b00" + "ffffff7f" + "feffffff");
        assertTrue(action instanceof TLGen_MessageAction_messageActionChatAddUser);
        assertEquals(Arrays.asList(777000L, 2147483647L, -2L), ((TLGen_MessageAction_messageActionChatAddUser) action).users);
        assertEquals("00fdce15" + "15c4b51c" + "03000000" + "28db0b0000000000" + "ffffff7f00000000" + "feffffffffffffff", write(action));
    }

    /** `convert`: the theme was an emoticon. */
    @Test
    public void chatTheme() throws Exception {
        final TLObject action = read("TLGen_MessageAction", "456378aa" + "03616263");
        assertTrue(action instanceof TLGen_MessageAction_messageActionSetChatTheme);
        assertEquals("abc", TLChatThemeHelper.getEmoticon(((TLGen_MessageAction_messageActionSetChatTheme) action).theme));
        assertEquals("3abd1bb9" + "04fcdfc3" + "03616263", write(action));
    }

    /** `drop`: the gifts are read, but neither they nor their bit are written. */
    @Test
    public void premiumGifts() throws Exception {
        final String settings = "4bc84124" + "00000000";
        final String notifySettings = "0c2c6299" + "00000000";
        final String gift = "1943c374" + "00000000" + "03000000" + "03555344" + "0a00000000000000" + "00000000";
        final TLObject user = read("TLGen_UserFull", "3ffcb1c4" + "00800800" + "0700000000000000" + settings + notifySettings + "05000000" + "03616263" +
            "15c4b51c" + "02000000" + gift + gift);
        assertTrue(user instanceof TLGen_UserFull_userFull);
        assertEquals("abc", TLChatThemeHelper.getEmoticon(((TLGen_UserFull) user).theme));
        assertEquals("ad74c712" + "00800000" + "00000000" + "0700000000000000" + settings + notifySettings + "05000000" + "04fcdfc3" + "03616263", write(user));
    }

    /** `convert` of a required param: the rarity was a number, the peers were ids of users. */
    @Test
    public void starGiftAttributes() throws Exception {
        final TLObject backdrop = read("TLGen_StarGiftAttribute", "9c853dd9" + "03616263" + "01000000" + "02000000" + "03000000" + "04000000" + "05000000" + "0f000000");
        assertTrue(backdrop instanceof TLGen_StarGiftAttribute_starGiftAttributeBackdrop);
        assertEquals(15, TLStarGiftAttributeHelper.getRarityPermille((TLGen_StarGiftAttribute) backdrop));
        assertEquals("e404259f" + "03616263" + "01000000" + "02000000" + "03000000" + "04000000" + "05000000" + "37774336" + "0f000000", write(backdrop));

        final TLObject details = read("TLGen_StarGiftAttribute", "4b4f2cc0" + "01000000" + "0700000000000000" + "0800000000000000" + "05000000");
        assertEquals(7, ((TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails) details).sender_id.user_id);
        assertEquals("6cf2bfe0" + "01000000" + "22175159" + "0700000000000000" + "22175159" + "0800000000000000" + "05000000", write(details));
    }

    /** `external`: these old ids stay as they are. */
    @Test
    public void externalIds() throws Exception {
        final String backdrop = "62172794" + "03616263" + "02000000" + "03000000" + "04000000" + "05000000" + "0f000000";
        assertTrue(read("TLGen_StarGiftAttribute", backdrop) instanceof TLGen_StarGiftAttribute_starGiftAttributeBackdrop);
        assertEquals(backdrop, write(read("TLGen_StarGiftAttribute", backdrop)));

        final String message = "8ee87c90" + "0700000000000000" + "46311f75" + "03616263" + "15c4b51c" + "00000000";
        final TLObject object = read("TLGen_GroupCallMessage", message);
        assertEquals(7, ((TLRPC.TL_groupCallMessage_layer216) object).random_id);
        assertEquals("abc", ((TLGen_GroupCallMessage) object).message.text);
        assertEquals(message, write(object));
    }

    /** The duration of a gift was in months, now it is in days. */
    @Test
    public void giftMonths() throws Exception {
        final String hex = "9439d056" + "00000000" + "0c000000" + "03616263";
        final TLObject action = read("TLGen_MessageAction", hex);
        assertTrue(action instanceof TLGen_MessageAction_messageActionGiftCode);
        assertEquals(360, ((TLGen_MessageAction_messageActionGiftCode) action).days);
        assertEquals("abc", ((TLGen_MessageAction_messageActionGiftCode) action).slug);
        assertEquals(hex, write(action));
    }

    /** The domain has no bit in the old id. */
    @Test
    public void botAllowed() throws Exception {
        final String hex = "feafe9ab" + "03616263";
        final TLObject action = read("TLGen_MessageAction", hex);
        assertEquals("abc", ((TLGen_MessageAction_messageActionBotAllowed) action).domain);
        assertEquals(hex, write(action));
    }

    /** `botInfoEmpty` has no params and is not `botInfo`. */
    @Test
    public void emptyBotInfo() throws Exception {
        final TLObject info = read("TLGen_BotInfo", "ce372ebb");
        assertTrue(info instanceof TL_bots.TL_botInfoEmpty_layer48);
        assertFalse(info instanceof TLGen_BotInfo_botInfo);
        assertEquals("ce372ebb", write(info));
    }

    @Test
    public void folder() {
        assertTrue(new TLGen_Dialog_dialogFolder().isFolder);
        assertFalse(new TLGen_Dialog_dialog().isFolder);
    }
}
