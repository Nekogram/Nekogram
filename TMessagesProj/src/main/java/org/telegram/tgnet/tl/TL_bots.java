package org.telegram.tgnet.tl;

import android.graphics.Path;

import org.telegram.messenger.SvgHelper;
import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;

import java.util.ArrayList;

public class TL_bots {

    public static class TL_botInfoEmpty_layer48 extends TLGen_BotInfo {
        public static final int constructor = 0xbb2e37ce;


        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_botInfo_layer131 extends TLGen_BotInfo_botInfo {
        public static final int constructor = 0x98e81d3a;


        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt32(exception);
            description = stream.readString(exception);
            commands = Vector.deserialize(stream, TLGen_BotCommand::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) user_id);
            stream.writeString(description);
            Vector.serialize(stream, commands);
        }
    }

    public static class TL_botInfo_layer48 extends TLGen_BotInfo_botInfo {
        public static final int constructor = 0x9cf585d;

        private int version;


        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt32(exception);
            version = stream.readInt32(exception);
            stream.readString(exception);
            description = stream.readString(exception);
            commands = Vector.deserialize(stream, TLGen_BotCommand::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32((int) user_id);
            stream.writeInt32(version);
            stream.writeString("");
            stream.writeString(description);
            Vector.serialize(stream, commands);
        }
    }

    public static class TL_botInfo_layer139 extends TLGen_BotInfo_botInfo {
        public static final int constructor = 0x1b74b335;


        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt64(exception);
            description = stream.readString(exception);
            commands = Vector.deserialize(stream, TLGen_BotCommand::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(user_id);
            stream.writeString(description);
            Vector.serialize(stream, commands);
        }
    }

    public static class TL_botInfo_layer140 extends TLGen_BotInfo_botInfo {
        public static final int constructor = 0xe4169b5d;


        public void readParams(InputSerializedData stream, boolean exception) {
            user_id = stream.readInt64(exception);
            description = stream.readString(exception);
            commands = Vector.deserialize(stream, TLGen_BotCommand::TLdeserialize, exception);
            menu_button = TLGen_BotMenuButton.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(user_id);
            stream.writeString(description);
            Vector.serialize(stream, commands);
            menu_button.serializeToStream(stream);
        }
    }

    public static class botAppSettings extends TLObject {
        public static final int constructor = 0xc99b1950;

        public int flags;
        public byte[] placeholder_path;
        public Path placeholder_svg_path; //custom
        public int background_color;
        public int background_dark_color;
        public int header_color;
        public int header_dark_color;

        public static botAppSettings TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final botAppSettings result = botAppSettings.constructor != constructor ? null : new botAppSettings();
            return TLdeserialize(botAppSettings.class, result, stream, constructor, exception);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                placeholder_path = stream.readByteArray(exception);
                placeholder_svg_path = SvgHelper.doPath(SvgHelper.decompress(placeholder_path));
            }
            if (hasFlag(flags, 2)) {
                background_color = stream.readInt32(exception);
            }
            if (hasFlag(flags, 4)) {
                background_dark_color = stream.readInt32(exception);
            }
            if (hasFlag(flags, 8)) {
                header_color = stream.readInt32(exception);
            }
            if (hasFlag(flags, 16)) {
                header_dark_color = stream.readInt32(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, 1)) {
                stream.writeByteArray(placeholder_path);
            }
            if (hasFlag(flags, 2)) {
                stream.writeInt32(background_color);
            }
            if (hasFlag(flags, 4)) {
                stream.writeInt32(background_dark_color);
            }
            if (hasFlag(flags, 8)) {
                stream.writeInt32(header_color);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt32(header_dark_color);
            }
        }
    }

    public static abstract class BotVerifierSettings extends TLObject {
        public static final int constructor = 0xb0cd6617;

        public int flags;
        public boolean can_modify_custom_description;
        public long icon;
        public String company;
        public TLRPC.TL_textWithEntities custom_description;

        public static BotVerifierSettings TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(BotVerifierSettings.class, fromConstructor(constructor), stream, constructor, exception);
        }

        private static BotVerifierSettings fromConstructor(int constructor) {
            switch (constructor) {
                case TL_botVerifierSettings.constructor:
                    return new TL_botVerifierSettings();
                case TL_botVerifierSettings_layer229.constructor:
                    return new TL_botVerifierSettings_layer229();
                default:
                    return null;
            }
        }
    }

    public static class TL_botVerifierSettings extends BotVerifierSettings {
        public static final int constructor = 0xA12AEFFF;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_modify_custom_description = hasFlag(flags, FLAG_1);
            icon = stream.readInt64(exception);
            company = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                custom_description = TLRPC.TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, custom_description != null);
            flags = setFlag(flags, FLAG_1, can_modify_custom_description);
            stream.writeInt32(flags);
            stream.writeInt64(icon);
            stream.writeString(company);
            if (hasFlag(flags, FLAG_0)) {
                custom_description.serializeToStream(stream);
            }
        }
    }

    public static class TL_botVerifierSettings_layer229 extends TL_botVerifierSettings {
        public static final int constructor = 0xB0CD6617;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            can_modify_custom_description = hasFlag(flags, FLAG_1);
            icon = stream.readInt64(exception);
            company = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                custom_description = new TLRPC.TL_textWithEntities();
                custom_description.text = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, custom_description != null);
            flags = setFlag(flags, FLAG_1, can_modify_custom_description);
            stream.writeInt32(flags);
            stream.writeInt64(icon);
            stream.writeString(company);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(custom_description.text);
            }
        }
    }
    public static class botVerification_layer229 extends TLGen_BotVerification_botVerification {
        public static final int constructor = 0xf93cd45c;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            bot_id = stream.readInt64(exception);
            icon = stream.readInt64(exception);
            description = new TLRPC.TL_textWithEntities();
            description.text = stream.readString(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(bot_id);
            stream.writeInt64(icon);
            stream.writeString(description == null ? "" : description.text);
        }
    }
}
