package org.telegram.tgnet.tl;

import androidx.annotation.Nullable;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.messenger.utils.tlutils.TLStarGiftAttributeHelper;
import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;

import java.util.ArrayList;

public class TL_stars {

    public static class StarGift extends TLObject {

        public int flags;
        public boolean limited;
        public boolean sold_out;
        public boolean birthday;
        public boolean require_premium;
        public boolean resale_ton_only;
        public boolean limited_per_user;
        public boolean peer_color_available;
        public int per_user_total;
        public int per_user_remains;
        public int locked_until_date;
        public boolean can_upgrade;
        public boolean auction;
        /** starGift.new: a new gift of the store, marked with the "new" ribbon. */
        public boolean is_new;
        public long id;
        public long gift_id;
        public TLRPC.Document sticker;
        public long stars;
        public int availability_remains;
        public int availability_total;
        public long availability_resale;
        public long convert_stars;
        public int first_sale_date;
        public int last_sale_date;
        public long upgrade_stars;
        public long resell_min_stars;
        public boolean theme_available;
        public boolean burned;
        public boolean crafted;
        public boolean onchain_sale;
        public boolean fixed_sale;
        public boolean my_sale;
        public int fee_bps;
        public TLGen_Peer theme_peer;
        public TLRPC.PeerColor peer_color;
        public TLGen_Peer host_id;

        public String title;
        public String slug;
        public int num;
        public TLGen_Peer owner_id;
        public String owner_name;
        public String owner_address;
        public ArrayList<TLGen_StarGiftAttribute> attributes = new ArrayList<>();
        public int availability_issued;
        public String gift_address;
        public TLGen_Peer released_by;
        public long value_amount;
        public String value_currency;
        public long value_usd_amount;
        public long value_week_ago_usd_amount;
        public @Nullable ArrayList<StarsAmount> resell_amount;
        public String auction_slug;
        public int gifts_per_round;
        public int offer_min_stars;
        public long offer_min_amount;
        public int auction_start_date;
        public int upgrade_variants;
        public TLGen_StarGiftBackground background;
        public int craft_chance_permille;

        public AmountUtils.Amount getResellAmount(AmountUtils.Currency currency) {
            if (resell_amount == null || resell_amount.isEmpty()) {
                return AmountUtils.Amount.fromNano(0, currency);
            }

            for (StarsAmount r : resell_amount) {
                if (r.getCurrency() == currency) {
                    return AmountUtils.Amount.of(r);
                }
            }

            return AmountUtils.Amount.fromNano(0, currency);
        }

        @Deprecated
        public long getResellStars() {
            AmountUtils.Amount amount = getResellAmount(AmountUtils.Currency.STARS);
            return amount != null ? amount.asDecimal() : 0;
        }

        private static StarGift fromConstructor(int constructor) {
            switch (constructor) {
                case TL_starGift.constructor:                   return new TL_starGift();
                case TL_starGiftUnique.constructor:             return new TL_starGiftUnique();
                case TL_starGiftUnique_layer238.constructor:    return new TL_starGiftUnique_layer238();
                case TL_starGiftUnique_layer234_old.constructor: return new TL_starGiftUnique_layer234_old();
                case TL_starGiftUnique_layer233.constructor:    return new TL_starGiftUnique_layer233();
                case TL_starGiftUnique_layer221.constructor:    return new TL_starGiftUnique_layer221();
                case TL_starGiftUnique_layer219.constructor:    return new TL_starGiftUnique_layer219();
                case TL_starGiftUnique_layer215.constructor:    return new TL_starGiftUnique_layer215();
                case TL_starGiftUnique_layer214.constructor:    return new TL_starGiftUnique_layer214();
                case TL_starGiftUnique_layer213.constructor:    return new TL_starGiftUnique_layer213();
                case TL_starGiftUnique_layer211.constructor:    return new TL_starGiftUnique_layer211();
                case TL_starGiftUnique_layer210.constructor:    return new TL_starGiftUnique_layer210();
                case TL_starGiftUnique_layer206.constructor:    return new TL_starGiftUnique_layer206();
                case TL_starGiftUnique_layer202.constructor:    return new TL_starGiftUnique_layer202();
                case TL_starGiftUnique_layer198.constructor:    return new TL_starGiftUnique_layer198();
                case TL_starGiftUnique_layer197.constructor:    return new TL_starGiftUnique_layer197();
                case TL_starGiftUnique_layer196.constructor:    return new TL_starGiftUnique_layer196();
                case TL_starGift_layer219.constructor:          return new TL_starGift_layer219();
                case TL_starGift_layer217.constructor:          return new TL_starGift_layer217();
                case TL_starGift_layer212.constructor:          return new TL_starGift_layer212();
                case TL_starGift_layer209.constructor:          return new TL_starGift_layer209();
                case TL_starGift_layer206.constructor:          return new TL_starGift_layer206();
                case TL_starGift_layer202.constructor:          return new TL_starGift_layer202();
                case TL_starGift_layer190.constructor:          return new TL_starGift_layer190();
                case TL_starGift_layer195.constructor:          return new TL_starGift_layer195();
            }
            return null;
        }

        public static StarGift TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(StarGift.class, fromConstructor(constructor), stream, constructor, exception);
        }

        @Nullable
        public TLRPC.Document getDocument() {
            if (sticker != null) {
                return sticker;
            }
            for (TLGen_StarGiftAttribute attr : attributes) {
                if (attr instanceof TLGen_StarGiftAttribute_starGiftAttributeModel) {
                    return ((TLGen_StarGiftAttribute_starGiftAttributeModel) attr).document;
                }
            }
            return null;
        }
    }

    public static class TL_starGiftUnique extends StarGift {
        public static final int constructor = 0xc6f3afb3;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            require_premium = hasFlag(flags, FLAG_6);
            resale_ton_only = hasFlag(flags, FLAG_7);
            theme_available = hasFlag(flags, FLAG_9);
            burned = hasFlag(flags, FLAG_14);
            crafted = hasFlag(flags, FLAG_15);
            onchain_sale = hasFlag(flags, FLAG_17);
            fixed_sale = hasFlag(flags, FLAG_19);
            my_sale = hasFlag(flags, FLAG_21);
            if (hasFlag(flags, FLAG_18)) {
                offer_min_amount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_20)) {
                fee_bps = stream.readInt32(exception);
            }
            id = stream.readInt64(exception);
            gift_id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                resell_amount = Vector.deserialize(stream,StarsAmount::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                value_amount = stream.readInt64(exception);
                value_currency = stream.readString(exception);
                value_usd_amount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color = TLRPC.PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                offer_min_stars = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                craft_chance_permille = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_22)) {
                value_week_ago_usd_amount = stream.readInt64(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_4, resell_amount != null && !resell_amount.isEmpty());
            flags = setFlag(flags, FLAG_6, require_premium);
            flags = setFlag(flags, FLAG_7, resale_ton_only);
            flags = setFlag(flags, FLAG_9, theme_available);
            flags = setFlag(flags, FLAG_14, burned);
            flags = setFlag(flags, FLAG_15, crafted);
            flags = setFlag(flags, FLAG_17, onchain_sale);
            flags = setFlag(flags, FLAG_19, fixed_sale);
            flags = setFlag(flags, FLAG_21, my_sale);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_18)) {
                stream.writeInt64(offer_min_amount);
            }
            if (hasFlag(flags, FLAG_20)) {
                stream.writeInt32(fee_bps);
            }
            stream.writeInt64(id);
            stream.writeInt64(gift_id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                Vector.serialize(stream, resell_amount);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(value_amount);
                stream.writeString(value_currency);
                stream.writeInt64(value_usd_amount);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(offer_min_stars);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeInt32(craft_chance_permille);
            }
            if (hasFlag(flags, FLAG_22)) {
                stream.writeInt64(value_week_ago_usd_amount);
            }
        }
    }
    public static class TL_starGiftUnique_layer238 extends TL_starGiftUnique {
        public static final int constructor = 0x87214192;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            require_premium = hasFlag(flags, FLAG_6);
            resale_ton_only = hasFlag(flags, FLAG_7);
            theme_available = hasFlag(flags, FLAG_9);
            burned = hasFlag(flags, FLAG_14);
            crafted = hasFlag(flags, FLAG_15);
            onchain_sale = hasFlag(flags, FLAG_17);
            fixed_sale = hasFlag(flags, FLAG_19);
            my_sale = hasFlag(flags, FLAG_21);
            if (hasFlag(flags, FLAG_18)) {
                offer_min_amount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_20)) {
                fee_bps = stream.readInt32(exception);
            }
            id = stream.readInt64(exception);
            gift_id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                resell_amount = Vector.deserialize(stream,StarsAmount::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                value_amount = stream.readInt64(exception);
                value_currency = stream.readString(exception);
                value_usd_amount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color = TLRPC.PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                offer_min_stars = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                craft_chance_permille = stream.readInt32(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_4, resell_amount != null && !resell_amount.isEmpty());
            flags = setFlag(flags, FLAG_6, require_premium);
            flags = setFlag(flags, FLAG_7, resale_ton_only);
            flags = setFlag(flags, FLAG_9, theme_available);
            flags = setFlag(flags, FLAG_14, burned);
            flags = setFlag(flags, FLAG_15, crafted);
            flags = setFlag(flags, FLAG_17, onchain_sale);
            flags = setFlag(flags, FLAG_19, fixed_sale);
            flags = setFlag(flags, FLAG_21, my_sale);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_18)) {
                stream.writeInt64(offer_min_amount);
            }
            if (hasFlag(flags, FLAG_20)) {
                stream.writeInt32(fee_bps);
            }
            stream.writeInt64(id);
            stream.writeInt64(gift_id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                Vector.serialize(stream, resell_amount);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(value_amount);
                stream.writeString(value_currency);
                stream.writeInt64(value_usd_amount);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(offer_min_stars);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeInt32(craft_chance_permille);
            }
        }
    }
    public static class TL_starGiftUnique_layer234_old extends TL_starGiftUnique {
        public static final int constructor = 0x5439ef98;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            require_premium = hasFlag(flags, FLAG_6);
            resale_ton_only = hasFlag(flags, FLAG_7);
            theme_available = hasFlag(flags, FLAG_9);
            burned = hasFlag(flags, FLAG_14);
            crafted = hasFlag(flags, FLAG_15);
            onchain_sale = hasFlag(flags, FLAG_17);
            if (hasFlag(flags, FLAG_18)) {
                offer_min_amount = stream.readInt64(exception);
            }
            id = stream.readInt64(exception);
            gift_id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                resell_amount = Vector.deserialize(stream,StarsAmount::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                value_amount = stream.readInt64(exception);
                value_currency = stream.readString(exception);
                value_usd_amount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color = TLRPC.PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                offer_min_stars = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                craft_chance_permille = stream.readInt32(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_4, resell_amount != null && !resell_amount.isEmpty());
            flags = setFlag(flags, FLAG_6, require_premium);
            flags = setFlag(flags, FLAG_7, resale_ton_only);
            flags = setFlag(flags, FLAG_9, theme_available);
            flags = setFlag(flags, FLAG_14, burned);
            flags = setFlag(flags, FLAG_15, crafted);
            flags = setFlag(flags, FLAG_17, onchain_sale);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_18)) {
                stream.writeInt64(offer_min_amount);
            }
            stream.writeInt64(id);
            stream.writeInt64(gift_id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                Vector.serialize(stream, resell_amount);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(value_amount);
                stream.writeString(value_currency);
                stream.writeInt64(value_usd_amount);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(offer_min_stars);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeInt32(craft_chance_permille);
            }
        }
    }
    public static class TL_starGiftUnique_layer233 extends TL_starGiftUnique {
        public static final int constructor = 0x85f0a9cd;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            require_premium = hasFlag(flags, FLAG_6);
            resale_ton_only = hasFlag(flags, FLAG_7);
            theme_available = hasFlag(flags, FLAG_9);
            burned = hasFlag(flags, FLAG_14);
            crafted = hasFlag(flags, FLAG_15);
            onchain_sale = hasFlag(flags, FLAG_17);
            id = stream.readInt64(exception);
            gift_id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                resell_amount = Vector.deserialize(stream,StarsAmount::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                value_amount = stream.readInt64(exception);
                value_currency = stream.readString(exception);
                value_usd_amount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color = TLRPC.PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                offer_min_stars = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                craft_chance_permille = stream.readInt32(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_4, resell_amount != null && !resell_amount.isEmpty());
            flags = setFlag(flags, FLAG_6, require_premium);
            flags = setFlag(flags, FLAG_7, resale_ton_only);
            flags = setFlag(flags, FLAG_9, theme_available);
            flags = setFlag(flags, FLAG_14, burned);
            flags = setFlag(flags, FLAG_15, crafted);
            flags = setFlag(flags, FLAG_17, onchain_sale);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(gift_id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                Vector.serialize(stream, resell_amount);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(value_amount);
                stream.writeString(value_currency);
                stream.writeInt64(value_usd_amount);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(offer_min_stars);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeInt32(craft_chance_permille);
            }
        }
    }
    public static class TL_starGiftUnique_layer221 extends TL_starGiftUnique {
        public static final int constructor = 0x569D64C9;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            require_premium = hasFlag(flags, FLAG_6);
            resale_ton_only = hasFlag(flags, FLAG_7);
            theme_available = hasFlag(flags, FLAG_9);
            id = stream.readInt64(exception);
            gift_id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                resell_amount = Vector.deserialize(stream,StarsAmount::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                value_amount = stream.readInt64(exception);
                value_currency = stream.readString(exception);
                value_usd_amount = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color = TLRPC.PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                offer_min_stars = stream.readInt32(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_4, resell_amount != null && !resell_amount.isEmpty());
            flags = setFlag(flags, FLAG_6, require_premium);
            flags = setFlag(flags, FLAG_7, resale_ton_only);
            flags = setFlag(flags, FLAG_9, theme_available);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(gift_id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                Vector.serialize(stream, resell_amount);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(value_amount);
                stream.writeString(value_currency);
                stream.writeInt64(value_usd_amount);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(offer_min_stars);
            }
        }
    }
    public static class TL_starGiftUnique_layer219 extends TL_starGiftUnique {
        public static final int constructor = 0xb0bf741b;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            require_premium = hasFlag(flags, FLAG_6);
            resale_ton_only = hasFlag(flags, FLAG_7);
            theme_available = hasFlag(flags, FLAG_9);
            id = stream.readInt64(exception);
            gift_id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                resell_amount = Vector.deserialize(stream,StarsAmount::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                value_amount = stream.readInt64(exception);
                value_currency = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color = TLRPC.PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_4, resell_amount != null && !resell_amount.isEmpty());
            flags = setFlag(flags, FLAG_6, require_premium);
            flags = setFlag(flags, FLAG_7, resale_ton_only);
            flags = setFlag(flags, FLAG_9, theme_available);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(gift_id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                Vector.serialize(stream, resell_amount);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(value_amount);
                stream.writeString(value_currency);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_12)) {
                host_id.serializeToStream(stream);
            }
        }
    }
    public static class TL_starGiftUnique_layer215 extends TL_starGiftUnique {
        public static final int constructor = 0x3a0893b8;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            require_premium = hasFlag(flags, FLAG_6);
            resale_ton_only = hasFlag(flags, FLAG_7);
            theme_available = hasFlag(flags, FLAG_9);
            id = stream.readInt64(exception);
            gift_id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                resell_amount = Vector.deserialize(stream,StarsAmount::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                value_amount = stream.readInt64(exception);
                value_currency = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color = TLRPC.PeerColor.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_4, resell_amount != null && !resell_amount.isEmpty());
            flags = setFlag(flags, FLAG_6, require_premium);
            flags = setFlag(flags, FLAG_7, resale_ton_only);
            flags = setFlag(flags, FLAG_9, theme_available);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(gift_id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                Vector.serialize(stream, resell_amount);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(value_amount);
                stream.writeString(value_currency);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_11)) {
                peer_color.serializeToStream(stream);
            }
        }
    }
    public static class TL_starGiftUnique_layer214 extends TL_starGiftUnique {
        public static final int constructor = 0x1befe865;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            require_premium = hasFlag(flags, FLAG_6);
            resale_ton_only = hasFlag(flags, FLAG_7);
            theme_available = hasFlag(flags, FLAG_9);
            id = stream.readInt64(exception);
            gift_id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                resell_amount = Vector.deserialize(stream,StarsAmount::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                value_amount = stream.readInt64(exception);
                value_currency = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_4, resell_amount != null && !resell_amount.isEmpty());
            flags = setFlag(flags, FLAG_6, require_premium);
            flags = setFlag(flags, FLAG_7, resale_ton_only);
            flags = setFlag(flags, FLAG_9, theme_available);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(gift_id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                Vector.serialize(stream, resell_amount);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(value_amount);
                stream.writeString(value_currency);
            }
            if (hasFlag(flags, FLAG_10)) {
                theme_peer.serializeToStream(stream);
            }
        }
    }
    public static class TL_starGiftUnique_layer213 extends TL_starGiftUnique {
        public static final int constructor = 0x26a5553e;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            require_premium = hasFlag(flags, FLAG_6);
            resale_ton_only = hasFlag(flags, FLAG_7);
            id = stream.readInt64(exception);
            gift_id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                resell_amount = Vector.deserialize(stream,StarsAmount::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                value_amount = stream.readInt64(exception);
                value_currency = stream.readString(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_4, resell_amount != null && !resell_amount.isEmpty());
            flags = setFlag(flags, FLAG_6, require_premium);
            flags = setFlag(flags, FLAG_7, resale_ton_only);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeInt64(gift_id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                Vector.serialize(stream, resell_amount);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(value_amount);
                stream.writeString(value_currency);
            }
        }
    }
    public static class TL_starGiftUnique_layer211 extends TL_starGiftUnique {
        public static final int constructor = 0x3a274d50;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            require_premium = hasFlag(flags, FLAG_6);
            resale_ton_only = hasFlag(flags, FLAG_7);
            id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                resell_amount = Vector.deserialize(stream,StarsAmount::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_4, resell_amount != null && !resell_amount.isEmpty());
            flags = setFlag(flags, FLAG_6, require_premium);
            flags = setFlag(flags, FLAG_7, resale_ton_only);

            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                Vector.serialize(stream, resell_amount);
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by.serializeToStream(stream);
            }
        }
    }
    public static class TL_starGiftUnique_layer210 extends TL_starGiftUnique {
        public static final int constructor = 0xf63778ae;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            require_premium = hasFlag(flags, FLAG_6);
            id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                resell_amount = new ArrayList<>();
                resell_amount.add(StarsAmount.ofStars(stream.readInt64(exception)));
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_6, require_premium);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(getResellStars());
            }
            if (hasFlag(flags, FLAG_5)) {
                released_by.serializeToStream(stream);
            }
        }
    }
    public static class TL_starGiftUnique_layer206 extends TL_starGiftUnique {
        public static final int constructor = 0x6411db89;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
            if (hasFlag(flags, 16)) {
                resell_amount = new ArrayList<>();
                resell_amount.add(StarsAmount.ofStars(stream.readInt64(exception)));
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(getResellStars());
            }
        }
    }
    public static class TL_starGiftUnique_layer202 extends TL_starGiftUnique {
        public static final int constructor = 0x5c62d151;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
            if (hasFlag(flags, 8)) {
                gift_address = stream.readString(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
            if (hasFlag(flags, 8)) {
                stream.writeString(gift_address);
            }
        }
    }
    public static class TL_starGiftUnique_layer198 extends TL_starGiftUnique {
        public static final int constructor = 0xf2fe7e4a;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                owner_address = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                owner_id.serializeToStream(stream);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(owner_address);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
        }
    }
    public static class TL_starGiftUnique_layer197 extends TL_starGiftUnique {
        public static final int constructor = 0x3482f322;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            id = stream.readInt64(exception);
            title = stream.readString(exception);
            slug = stream.readString(exception);
            num = stream.readInt32(exception);
            if (hasFlag(flags, 1)) {
                owner_id = new TLGen_Peer_peerUser();
                owner_id.user_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, 2)) {
                owner_name = stream.readString(exception);
            }
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            stream.writeString(title);
            stream.writeString(slug);
            stream.writeInt32(num);
            if (hasFlag(flags, 1)) {
                stream.writeInt64(owner_id.user_id);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(owner_name);
            }
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
        }
    }
    public static class TL_starGiftUnique_layer196 extends TL_starGiftUnique {
        public static final int constructor = 0x6a1407cd;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            id = stream.readInt64(exception);
            title = stream.readString(exception);
            num = stream.readInt32(exception);
            owner_id = new TLGen_Peer_peerUser();
            owner_id.user_id = stream.readInt64(exception);
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
            availability_issued = stream.readInt32(exception);
            availability_total = stream.readInt32(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(id);
            stream.writeString(title);
            stream.writeInt32(num);
            stream.writeInt64(owner_id.user_id);
            Vector.serialize(stream, attributes);
            stream.writeInt32(availability_issued);
            stream.writeInt32(availability_total);
        }
    }

    public static class TL_starGift extends StarGift {
        public static final int constructor = 0x313A9547;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, limited);
            flags = setFlag(flags, 2, sold_out);
            flags = setFlag(flags, 4, birthday);
            flags = setFlag(flags, 8, can_upgrade);
            flags = setFlag(flags, FLAG_7, require_premium);
            flags = setFlag(flags, FLAG_8, limited_per_user);
            flags = setFlag(flags, FLAG_10, peer_color_available);
            flags = setFlag(flags, FLAG_11, auction);
            flags = setFlag(flags, FLAG_13, background != null);
            flags = setFlag(flags, FLAG_14, is_new);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            sticker.serializeToStream(stream);
            stream.writeInt64(stars);
            if (hasFlag(flags, 1)) {
                stream.writeInt32(availability_remains);
                stream.writeInt32(availability_total);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(availability_resale);
            }
            stream.writeInt64(convert_stars);
            if (hasFlag(flags, 2)) {
                stream.writeInt32(first_sale_date);
                stream.writeInt32(last_sale_date);
            }
            if (hasFlag(flags, 8)) {
                stream.writeInt64(upgrade_stars);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(resell_min_stars);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, FLAG_6)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(per_user_total);
                stream.writeInt32(per_user_remains);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(locked_until_date);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeString(auction_slug);
                stream.writeInt32(gifts_per_round);
                stream.writeInt32(auction_start_date);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(upgrade_variants);
            }
            if (hasFlag(flags, FLAG_13)) {
                background.serializeToStream(stream);
            }
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            limited = hasFlag(flags, 1);
            sold_out = hasFlag(flags, 2);
            birthday = hasFlag(flags, 4);
            can_upgrade = hasFlag(flags, 8);
            require_premium = hasFlag(flags, FLAG_7);
            limited_per_user = hasFlag(flags, FLAG_8);
            peer_color_available = hasFlag(flags, FLAG_10);
            auction = hasFlag(flags, FLAG_11);
            is_new = hasFlag(flags, FLAG_14);
            id = stream.readInt64(exception);
            sticker = TLRPC.Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            stars = stream.readInt64(exception);
            if (hasFlag(flags, 1)) {
                availability_remains = stream.readInt32(exception);
                availability_total = stream.readInt32(exception);
            }
            if (hasFlag(flags, 16)) {
                availability_resale = stream.readInt64(exception);
            }
            convert_stars = stream.readInt64(exception);
            if (hasFlag(flags, 2)) {
                first_sale_date = stream.readInt32(exception);
                last_sale_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, 8)) {
                upgrade_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, 16)) {
                resell_min_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                per_user_total = stream.readInt32(exception);
                per_user_remains = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                locked_until_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                auction_slug = stream.readString(exception);
                gifts_per_round = stream.readInt32(exception);
                auction_start_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                upgrade_variants = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                background = TLGen_StarGiftBackground.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }
    }
    public static class TL_starGift_layer219 extends TL_starGift {
        public static final int constructor = 0x1B9A4D7F;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, limited);
            flags = setFlag(flags, 2, sold_out);
            flags = setFlag(flags, 4, birthday);
            flags = setFlag(flags, 8, can_upgrade);
            flags = setFlag(flags, FLAG_7, require_premium);
            flags = setFlag(flags, FLAG_8, limited_per_user);
            flags = setFlag(flags, FLAG_10, peer_color_available);
            flags = setFlag(flags, FLAG_11, auction);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            sticker.serializeToStream(stream);
            stream.writeInt64(stars);
            if (hasFlag(flags, 1)) {
                stream.writeInt32(availability_remains);
                stream.writeInt32(availability_total);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(availability_resale);
            }
            stream.writeInt64(convert_stars);
            if (hasFlag(flags, 2)) {
                stream.writeInt32(first_sale_date);
                stream.writeInt32(last_sale_date);
            }
            if (hasFlag(flags, 8)) {
                stream.writeInt64(upgrade_stars);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(resell_min_stars);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, FLAG_6)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(per_user_total);
                stream.writeInt32(per_user_remains);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(locked_until_date);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeString(auction_slug);
                stream.writeInt32(gifts_per_round);
            }
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            limited = hasFlag(flags, 1);
            sold_out = hasFlag(flags, 2);
            birthday = hasFlag(flags, 4);
            can_upgrade = hasFlag(flags, 8);
            require_premium = hasFlag(flags, FLAG_7);
            limited_per_user = hasFlag(flags, FLAG_8);
            peer_color_available = hasFlag(flags, FLAG_10);
            auction = hasFlag(flags, FLAG_11);
            id = stream.readInt64(exception);
            sticker = TLRPC.Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            stars = stream.readInt64(exception);
            if (hasFlag(flags, 1)) {
                availability_remains = stream.readInt32(exception);
                availability_total = stream.readInt32(exception);
            }
            if (hasFlag(flags, 16)) {
                availability_resale = stream.readInt64(exception);
            }
            convert_stars = stream.readInt64(exception);
            if (hasFlag(flags, 2)) {
                first_sale_date = stream.readInt32(exception);
                last_sale_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, 8)) {
                upgrade_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, 16)) {
                resell_min_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                per_user_total = stream.readInt32(exception);
                per_user_remains = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                locked_until_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                auction_slug = stream.readString(exception);
                gifts_per_round = stream.readInt32(exception);
            }
        }
    }
    public static class TL_starGift_layer217 extends TL_starGift {
        public static final int constructor = 0x80ac53c3;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, limited);
            flags = setFlag(flags, 2, sold_out);
            flags = setFlag(flags, 4, birthday);
            flags = setFlag(flags, 8, can_upgrade);
            flags = setFlag(flags, FLAG_7, require_premium);
            flags = setFlag(flags, FLAG_8, limited_per_user);
            flags = setFlag(flags, FLAG_10, peer_color_available);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            sticker.serializeToStream(stream);
            stream.writeInt64(stars);
            if (hasFlag(flags, 1)) {
                stream.writeInt32(availability_remains);
                stream.writeInt32(availability_total);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(availability_resale);
            }
            stream.writeInt64(convert_stars);
            if (hasFlag(flags, 2)) {
                stream.writeInt32(first_sale_date);
                stream.writeInt32(last_sale_date);
            }
            if (hasFlag(flags, 8)) {
                stream.writeInt64(upgrade_stars);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(resell_min_stars);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, FLAG_6)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(per_user_total);
                stream.writeInt32(per_user_remains);
            }
            if (hasFlag(flags, FLAG_9)) {
                stream.writeInt32(locked_until_date);
            }
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            limited = hasFlag(flags, 1);
            sold_out = hasFlag(flags, 2);
            birthday = hasFlag(flags, 4);
            can_upgrade = hasFlag(flags, 8);
            require_premium = hasFlag(flags, FLAG_7);
            limited_per_user = hasFlag(flags, FLAG_8);
            peer_color_available = hasFlag(flags, FLAG_10);
            id = stream.readInt64(exception);
            sticker = TLRPC.Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            stars = stream.readInt64(exception);
            if (hasFlag(flags, 1)) {
                availability_remains = stream.readInt32(exception);
                availability_total = stream.readInt32(exception);
            }
            if (hasFlag(flags, 16)) {
                availability_resale = stream.readInt64(exception);
            }
            convert_stars = stream.readInt64(exception);
            if (hasFlag(flags, 2)) {
                first_sale_date = stream.readInt32(exception);
                last_sale_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, 8)) {
                upgrade_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, 16)) {
                resell_min_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                per_user_total = stream.readInt32(exception);
                per_user_remains = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                locked_until_date = stream.readInt32(exception);
            }
        }
    }
    public static class TL_starGift_layer212 extends TL_starGift {
        public static final int constructor = 0xbcff5b;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, limited);
            flags = setFlag(flags, 2, sold_out);
            flags = setFlag(flags, 4, birthday);
            flags = setFlag(flags, 8, can_upgrade);
            flags = setFlag(flags, FLAG_7, require_premium);
            flags = setFlag(flags, FLAG_8, limited_per_user);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            sticker.serializeToStream(stream);
            stream.writeInt64(stars);
            if (hasFlag(flags, 1)) {
                stream.writeInt32(availability_remains);
                stream.writeInt32(availability_total);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(availability_resale);
            }
            stream.writeInt64(convert_stars);
            if (hasFlag(flags, 2)) {
                stream.writeInt32(first_sale_date);
                stream.writeInt32(last_sale_date);
            }
            if (hasFlag(flags, 8)) {
                stream.writeInt64(upgrade_stars);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(resell_min_stars);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, FLAG_6)) {
                released_by.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(per_user_total);
                stream.writeInt32(per_user_remains);
            }
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            limited = hasFlag(flags, 1);
            sold_out = hasFlag(flags, 2);
            birthday = hasFlag(flags, 4);
            can_upgrade = hasFlag(flags, 8);
            require_premium = hasFlag(flags, FLAG_7);
            limited_per_user = hasFlag(flags, FLAG_8);
            id = stream.readInt64(exception);
            sticker = TLRPC.Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            stars = stream.readInt64(exception);
            if (hasFlag(flags, 1)) {
                availability_remains = stream.readInt32(exception);
                availability_total = stream.readInt32(exception);
            }
            if (hasFlag(flags, 16)) {
                availability_resale = stream.readInt64(exception);
            }
            convert_stars = stream.readInt64(exception);
            if (hasFlag(flags, 2)) {
                first_sale_date = stream.readInt32(exception);
                last_sale_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, 8)) {
                upgrade_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, 16)) {
                resell_min_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                per_user_total = stream.readInt32(exception);
                per_user_remains = stream.readInt32(exception);
            }
        }
    }
    public static class TL_starGift_layer209 extends TL_starGift {
        public static final int constructor = 0x7f853c12;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, limited);
            flags = setFlag(flags, 2, sold_out);
            flags = setFlag(flags, 4, birthday);
            flags = setFlag(flags, 8, can_upgrade);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            sticker.serializeToStream(stream);
            stream.writeInt64(stars);
            if (hasFlag(flags, 1)) {
                stream.writeInt32(availability_remains);
                stream.writeInt32(availability_total);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(availability_resale);
            }
            stream.writeInt64(convert_stars);
            if (hasFlag(flags, 2)) {
                stream.writeInt32(first_sale_date);
                stream.writeInt32(last_sale_date);
            }
            if (hasFlag(flags, 8)) {
                stream.writeInt64(upgrade_stars);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(resell_min_stars);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, FLAG_6)) {
                released_by.serializeToStream(stream);
            }
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            limited = hasFlag(flags, 1);
            sold_out = hasFlag(flags, 2);
            birthday = hasFlag(flags, 4);
            can_upgrade = hasFlag(flags, 8);
            id = stream.readInt64(exception);
            sticker = TLRPC.Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            stars = stream.readInt64(exception);
            if (hasFlag(flags, 1)) {
                availability_remains = stream.readInt32(exception);
                availability_total = stream.readInt32(exception);
            }
            if (hasFlag(flags, 16)) {
                availability_resale = stream.readInt64(exception);
            }
            convert_stars = stream.readInt64(exception);
            if (hasFlag(flags, 2)) {
                first_sale_date = stream.readInt32(exception);
                last_sale_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, 8)) {
                upgrade_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, 16)) {
                resell_min_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                released_by = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }
    }
    public static class TL_starGift_layer206 extends TL_starGift {
        public static final int constructor = 0xc62aca28;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, limited);
            flags = setFlag(flags, 2, sold_out);
            flags = setFlag(flags, 4, birthday);
            flags = setFlag(flags, 8, can_upgrade);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            sticker.serializeToStream(stream);
            stream.writeInt64(stars);
            if (hasFlag(flags, 1)) {
                stream.writeInt32(availability_remains);
                stream.writeInt32(availability_total);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(availability_resale);
            }
            stream.writeInt64(convert_stars);
            if (hasFlag(flags, 2)) {
                stream.writeInt32(first_sale_date);
                stream.writeInt32(last_sale_date);
            }
            if (hasFlag(flags, 8)) {
                stream.writeInt64(upgrade_stars);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(resell_min_stars);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeString(title);
            }
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            limited = hasFlag(flags, 1);
            sold_out = hasFlag(flags, 2);
            birthday = hasFlag(flags, 4);
            can_upgrade = hasFlag(flags, 8);
            id = stream.readInt64(exception);
            sticker = TLRPC.Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            stars = stream.readInt64(exception);
            if (hasFlag(flags, 1)) {
                availability_remains = stream.readInt32(exception);
                availability_total = stream.readInt32(exception);
            }
            if (hasFlag(flags, 16)) {
                availability_resale = stream.readInt64(exception);
            }
            convert_stars = stream.readInt64(exception);
            if (hasFlag(flags, 2)) {
                first_sale_date = stream.readInt32(exception);
                last_sale_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, 8)) {
                upgrade_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, 16)) {
                resell_min_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                title = stream.readString(exception);
            }
        }
    }
    public static class TL_starGift_layer202 extends TL_starGift {
        public static final int constructor = 0x2cc73c8;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, limited);
            flags = setFlag(flags, 2, sold_out);
            flags = setFlag(flags, 4, birthday);
            flags = setFlag(flags, 8, can_upgrade);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            sticker.serializeToStream(stream);
            stream.writeInt64(stars);
            if (hasFlag(flags, 1)) {
                stream.writeInt32(availability_remains);
                stream.writeInt32(availability_total);
            }
            stream.writeInt64(convert_stars);
            if (hasFlag(flags, 2)) {
                stream.writeInt32(first_sale_date);
                stream.writeInt32(last_sale_date);
            }
            if (hasFlag(flags, 8)) {
                stream.writeInt64(upgrade_stars);
            }
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            limited = hasFlag(flags, 1);
            sold_out = hasFlag(flags, 2);
            birthday = hasFlag(flags, 4);
            can_upgrade = hasFlag(flags, 8);
            id = stream.readInt64(exception);
            sticker = TLRPC.Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            stars = stream.readInt64(exception);
            if (hasFlag(flags, 1)) {
                availability_remains = stream.readInt32(exception);
                availability_total = stream.readInt32(exception);
            }
            convert_stars = stream.readInt64(exception);
            if (hasFlag(flags, 2)) {
                first_sale_date = stream.readInt32(exception);
                last_sale_date = stream.readInt32(exception);
            }
            if (hasFlag(flags, 8)) {
                upgrade_stars = stream.readInt64(exception);
            }
        }
    }
    public static class TL_starGift_layer195 extends TL_starGift {
        public static final int constructor = 0x49c577cd;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, limited);
            flags = setFlag(flags, 2, sold_out);
            flags = setFlag(flags, 4, birthday);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            sticker.serializeToStream(stream);
            stream.writeInt64(stars);
            if (hasFlag(flags, 1)) {
                stream.writeInt32(availability_remains);
                stream.writeInt32(availability_total);
            }
            stream.writeInt64(convert_stars);
            if (hasFlag(flags, 2)) {
                stream.writeInt32(first_sale_date);
                stream.writeInt32(last_sale_date);
            }
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            limited = hasFlag(flags, 1);
            sold_out = hasFlag(flags, 2);
            birthday = hasFlag(flags, 4);
            id = stream.readInt64(exception);
            sticker = TLRPC.Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            stars = stream.readInt64(exception);
            if (hasFlag(flags, 1)) {
                availability_remains = stream.readInt32(exception);
                availability_total = stream.readInt32(exception);
            }
            convert_stars = stream.readInt64(exception);
            if (hasFlag(flags, 2)) {
                first_sale_date = stream.readInt32(exception);
                last_sale_date = stream.readInt32(exception);
            }
        }
    }
    public static class TL_starGift_layer190 extends TL_starGift {
        public static final int constructor = 0xaea174ee;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, limited);
            stream.writeInt32(flags);
            stream.writeInt64(id);
            sticker.serializeToStream(stream);
            stream.writeInt64(stars);
            if (hasFlag(flags, 1)) {
                stream.writeInt32(availability_remains);
                stream.writeInt32(availability_total);
            }
            stream.writeInt64(convert_stars);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            limited = hasFlag(flags, 1);
            id = stream.readInt64(exception);
            sticker = TLRPC.Document.TLdeserialize(stream, stream.readInt32(exception), exception);
            stars = stream.readInt64(exception);
            if (hasFlag(flags, 1)) {
                availability_remains = stream.readInt32(exception);
                availability_total = stream.readInt32(exception);
            }
            convert_stars = stream.readInt64(exception);
            sold_out = limited && availability_remains <= 0;
        }
    }
    public static class StarsTransaction extends TLObject {

        public int flags;
        public boolean refund;
        public boolean pending;
        public boolean failed;
        public boolean gift;
        public boolean reaction;
        public boolean stargift_upgrade;
        public boolean subscription;
        public boolean floodskip;
        public boolean paid_message;
        public boolean premium_gift;
        public boolean business_transfer;
        public boolean stargift_resale;
        public boolean posts_search;
        public boolean stargift_prepaid_upgrade;
        public boolean stargift_drop_original_details;
        public boolean phonegroup_message;
        public boolean stargift_auction_bid;
        public boolean offer;
        public String id;
        public StarsAmount amount = StarsAmount.ofStars(0);
        public int date;
        public TLGen_StarsTransactionPeer peer;
        public String title;
        public String description;
        public TLGen_WebDocument photo;
        public int transaction_date;
        public String transaction_url;
        public byte[] bot_payload;
        public int msg_id;
        public ArrayList<TLRPC.MessageMedia> extended_media = new ArrayList<>();
        public int subscription_period;
        public int giveaway_post_id;
        public StarGift stargift;
        public int floodskip_number;
        public int starref_commission_permille;
        public TLGen_Peer starref_peer;
        public StarsAmount starref_amount;
        public int paid_messages;
        public int premium_gift_months;
        public int ads_proceeds_from_date;
        public int ads_proceeds_to_date;

        public TLGen_Peer sent_by; //custom
        public TLGen_Peer received_by; //custom

        private static StarsTransaction fromConstructor(int constructor) {
            switch (constructor) {
                case TL_starsTransaction_layer181.constructor:      return new TL_starsTransaction_layer181();
                case TL_starsTransaction_layer182.constructor:      return new TL_starsTransaction_layer182();
                case TL_starsTransaction_layer185.constructor:      return new TL_starsTransaction_layer185();
                case TL_starsTransaction_layer186.constructor:      return new TL_starsTransaction_layer186();
                case TL_starsTransaction_layer188.constructor:      return new TL_starsTransaction_layer188();
                case TL_starsTransaction_layer191.constructor:      return new TL_starsTransaction_layer191();
                case TL_starsTransaction_layer194.constructor:      return new TL_starsTransaction_layer194();
                case TL_starsTransaction_layer199.constructor:      return new TL_starsTransaction_layer199();
                case TL_starsTransaction_layer199_2.constructor:    return new TL_starsTransaction_layer199_2();
                case TL_starsTransaction_layer205.constructor:      return new TL_starsTransaction_layer205();
                case TL_starsTransaction.constructor:               return new TL_starsTransaction();
            }
            return null;
        }

        public static StarsTransaction TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            return TLdeserialize(StarsTransaction.class, fromConstructor(constructor), stream, constructor, exception);
        }

    }
    public static class TL_starsTransaction_layer181 extends StarsTransaction {
        public static final int constructor = 0xcc7079b2;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            refund = hasFlag(flags, 8);
            id = stream.readString(exception);
            amount = StarsAmount.ofStars(stream.readInt64(exception));
            date = stream.readInt32(exception);
            peer = TLGen_StarsTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 1)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 8, refund);
            stream.writeInt32(flags);
            stream.writeString(id);
            stream.writeInt64(amount.amount);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, 1)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, 4)) {
                photo.serializeToStream(stream);
            }
        }
    }
    public static class TL_starsTransaction_layer182 extends TL_starsTransaction {
        public static final int constructor = 0xaa00c898;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            refund = hasFlag(flags, 8);
            pending = hasFlag(flags, 16);
            failed = hasFlag(flags, FLAG_6);
            id = stream.readString(exception);
            amount = StarsAmount.ofStars(stream.readInt64(exception));
            date = stream.readInt32(exception);
            peer = TLGen_StarsTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 1)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                transaction_date = stream.readInt32(exception);
                transaction_url = stream.readString(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 8, refund);
            flags = setFlag(flags, 16, pending);
            flags = setFlag(flags, FLAG_6, failed);
            stream.writeInt32(flags);
            stream.writeString(id);
            stream.writeInt64(amount.amount);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, 1)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, 4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(transaction_date);
                stream.writeString(transaction_url);
            }
        }
    }

    public static abstract class StarsAmount extends TLObject {
        public long amount;
        public int nanos;

        public abstract AmountUtils.Currency getCurrency();

        public static StarsAmount TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            StarsAmount result = null;
            switch (constructor) {
                case TL_starsAmount.constructor:
                    result = new TL_starsAmount();
                    break;
                case TL_starsTonAmount.constructor:
                    result = new TL_starsTonAmount();
                    break;
            }
            return TLdeserialize(StarsAmount.class, result, stream, constructor, exception);
        }

        public static StarsAmount ofStars(long stars) {
            TL_starsAmount starsAmount = new TL_starsAmount();
            starsAmount.amount = stars;
            return starsAmount;
        }

        public boolean equals(TL_stars.StarsAmount amount) {
            if (amount == null) return false;
            return this.amount == amount.amount && this.nanos == amount.nanos;
        }

        public double toDouble() {
            return amount + (double) nanos / 1_000_000_000L;
        }

        public boolean positive() {
            return amount == 0 ? nanos > 0 : amount > 0;
        }

        public boolean negative() {
            return amount == 0 ? nanos < 0 : amount < 0;
        }
    }
    public static class TL_starsTonAmount extends StarsAmount {
        public static final int constructor = 0x74aee3e0;

        @Override
        public AmountUtils.Currency getCurrency() {
            return AmountUtils.Currency.TON;
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            amount = stream.readInt64(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(amount);
        }
    }
    public static class TL_starsAmount extends StarsAmount {
        public static final int constructor = 0xbbb6b4a3;

        @Override
        public AmountUtils.Currency getCurrency() {
            return AmountUtils.Currency.STARS;
        }

        public void readParams(InputSerializedData stream, boolean exception) {
            amount = stream.readInt64(exception);
            nanos = stream.readInt32(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(amount);
            stream.writeInt32(nanos);
        }
    }

    public static class TL_starsTransaction extends StarsTransaction {
        public static final int constructor = 0x13659eb0;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            refund = hasFlag(flags, 8);
            pending = hasFlag(flags, 16);
            failed = hasFlag(flags, FLAG_6);
            gift = hasFlag(flags, FLAG_10);
            reaction = hasFlag(flags, FLAG_11);
            subscription = hasFlag(flags, FLAG_12);
            floodskip = hasFlag(flags, FLAG_15);
            stargift_upgrade = hasFlag(flags, FLAG_18);
            paid_message = hasFlag(flags, FLAG_19);
            premium_gift = hasFlag(flags, FLAG_20);
            business_transfer = hasFlag(flags, FLAG_21);
            stargift_resale = hasFlag(flags, FLAG_22);
            posts_search = hasFlag(flags, FLAG_24);
            stargift_prepaid_upgrade = hasFlag(flags, FLAG_25);
            stargift_drop_original_details = hasFlag(flags, FLAG_26);
            phonegroup_message = hasFlag(flags, FLAG_27);
            stargift_auction_bid = hasFlag(flags, FLAG_28);
            offer = hasFlag(flags, FLAG_29);
            id = stream.readString(exception);
            amount = StarsAmount.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            peer = TLGen_StarsTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 1)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                transaction_date = stream.readInt32(exception);
                transaction_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                bot_payload = stream.readByteArray(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                extended_media = Vector.deserialize(stream, TLRPC.MessageMedia::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                subscription_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                giveaway_post_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift = StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                floodskip_number = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                starref_commission_permille = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                starref_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
                starref_amount = StarsAmount.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                paid_messages = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_20)) {
                premium_gift_months = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_23)) {
                ads_proceeds_from_date = stream.readInt32(exception);
                ads_proceeds_to_date = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 8, refund);
            flags = setFlag(flags, 16, pending);
            flags = setFlag(flags, FLAG_6, failed);
            flags = setFlag(flags, FLAG_10, gift);
            flags = setFlag(flags, FLAG_11, reaction);
            flags = setFlag(flags, FLAG_12, subscription);
            flags = setFlag(flags, FLAG_15, floodskip);
            flags = setFlag(flags, FLAG_18, stargift_upgrade);
            flags = setFlag(flags, FLAG_19, paid_message);
            flags = setFlag(flags, FLAG_20, premium_gift);
            flags = setFlag(flags, FLAG_21, business_transfer);
            flags = setFlag(flags, FLAG_22, stargift_resale);
            flags = setFlag(flags, FLAG_24, posts_search);
            flags = setFlag(flags, FLAG_25, stargift_prepaid_upgrade);
            flags = setFlag(flags, FLAG_26, stargift_drop_original_details);
            flags = setFlag(flags, FLAG_27, phonegroup_message);
            flags = setFlag(flags, FLAG_28, stargift_auction_bid);
            flags = setFlag(flags, FLAG_29, offer);
            stream.writeInt32(flags);
            stream.writeString(id);
            amount.serializeToStream(stream);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, 1)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, 4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(transaction_date);
                stream.writeString(transaction_url);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeByteArray(bot_payload);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(msg_id);
            }
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, extended_media);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(subscription_period);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(giveaway_post_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeInt32(floodskip_number);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeInt32(starref_commission_permille);
            }
            if (hasFlag(flags, FLAG_17)) {
                starref_peer.serializeToStream(stream);
                starref_amount.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeInt32(paid_messages);
            }
            if (hasFlag(flags, FLAG_20)) {
                stream.writeInt32(premium_gift_months);
            }
            if (hasFlag(flags, FLAG_23)) {
                stream.writeInt32(ads_proceeds_from_date);
                stream.writeInt32(ads_proceeds_to_date);
            }
        }
    }
    public static class TL_starsTransaction_layer205 extends TL_starsTransaction {
        public static final int constructor = 0xa39fd94a;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            refund = hasFlag(flags, 8);
            pending = hasFlag(flags, 16);
            failed = hasFlag(flags, FLAG_6);
            gift = hasFlag(flags, FLAG_10);
            reaction = hasFlag(flags, FLAG_11);
            subscription = hasFlag(flags, FLAG_12);
            floodskip = hasFlag(flags, FLAG_15);
            stargift_upgrade = hasFlag(flags, FLAG_18);
            paid_message = hasFlag(flags, FLAG_19);
            premium_gift = hasFlag(flags, FLAG_20);
            stargift_resale = hasFlag(flags, FLAG_22);
            id = stream.readString(exception);
            amount = StarsAmount.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            peer = TLGen_StarsTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 1)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                transaction_date = stream.readInt32(exception);
                transaction_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                bot_payload = stream.readByteArray(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                extended_media = Vector.deserialize(stream, TLRPC.MessageMedia::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                subscription_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                giveaway_post_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift = StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                floodskip_number = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                starref_commission_permille = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                starref_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
                starref_amount = StarsAmount.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                paid_messages = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_20)) {
                premium_gift_months = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 8, refund);
            flags = setFlag(flags, 16, pending);
            flags = setFlag(flags, FLAG_6, failed);
            flags = setFlag(flags, FLAG_10, gift);
            flags = setFlag(flags, FLAG_11, reaction);
            flags = setFlag(flags, FLAG_12, subscription);
            flags = setFlag(flags, FLAG_15, floodskip);
            flags = setFlag(flags, FLAG_18, stargift_upgrade);
            flags = setFlag(flags, FLAG_19, paid_message);
            flags = setFlag(flags, FLAG_20, premium_gift);
            flags = setFlag(flags, FLAG_22, stargift_resale);
            stream.writeInt32(flags);
            stream.writeString(id);
            amount.serializeToStream(stream);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, 1)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, 4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(transaction_date);
                stream.writeString(transaction_url);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeByteArray(bot_payload);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(msg_id);
            }
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, extended_media);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(subscription_period);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(giveaway_post_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeInt32(floodskip_number);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeInt32(starref_commission_permille);
            }
            if (hasFlag(flags, FLAG_17)) {
                starref_peer.serializeToStream(stream);
                starref_amount.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeInt32(paid_messages);
            }
            if (hasFlag(flags, FLAG_20)) {
                stream.writeInt32(premium_gift_months);
            }
        }
    }
    public static class TL_starsTransaction_layer199_2 extends TL_starsTransaction {
        public static final int constructor = 0xecd50924;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            refund = hasFlag(flags, 8);
            pending = hasFlag(flags, 16);
            failed = hasFlag(flags, FLAG_6);
            gift = hasFlag(flags, FLAG_10);
            reaction = hasFlag(flags, FLAG_11);
            subscription = hasFlag(flags, FLAG_12);
            floodskip = hasFlag(flags, FLAG_15);
            stargift_upgrade = hasFlag(flags, FLAG_18);
            paid_message = hasFlag(flags, FLAG_19);
            premium_gift = hasFlag(flags, FLAG_20);
            id = stream.readString(exception);
            amount = StarsAmount.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            peer = TLGen_StarsTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 1)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                transaction_date = stream.readInt32(exception);
                transaction_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                bot_payload = stream.readByteArray(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                extended_media = Vector.deserialize(stream, TLRPC.MessageMedia::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                subscription_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                giveaway_post_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift = StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                floodskip_number = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                starref_commission_permille = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                starref_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
                starref_amount = StarsAmount.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                paid_messages = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 8, refund);
            flags = setFlag(flags, 16, pending);
            flags = setFlag(flags, FLAG_6, failed);
            flags = setFlag(flags, FLAG_10, gift);
            flags = setFlag(flags, FLAG_11, reaction);
            flags = setFlag(flags, FLAG_12, subscription);
            flags = setFlag(flags, FLAG_15, floodskip);
            flags = setFlag(flags, FLAG_18, stargift_upgrade);
            flags = setFlag(flags, FLAG_19, paid_message);
            flags = setFlag(flags, FLAG_20, premium_gift);
            stream.writeInt32(flags);
            stream.writeString(id);
            amount.serializeToStream(stream);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, 1)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, 4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(transaction_date);
                stream.writeString(transaction_url);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeByteArray(bot_payload);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(msg_id);
            }
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, extended_media);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(subscription_period);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(giveaway_post_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeInt32(floodskip_number);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeInt32(starref_commission_permille);
            }
            if (hasFlag(flags, FLAG_17)) {
                starref_peer.serializeToStream(stream);
                starref_amount.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeInt32(paid_messages);
            }
        }
    }
    public static class TL_starsTransaction_layer199 extends TL_starsTransaction {
        public static final int constructor = 0x64dfc926;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            refund = hasFlag(flags, 8);
            pending = hasFlag(flags, 16);
            failed = hasFlag(flags, FLAG_6);
            gift = hasFlag(flags, FLAG_10);
            reaction = hasFlag(flags, FLAG_11);
            subscription = hasFlag(flags, FLAG_12);
            floodskip = hasFlag(flags, FLAG_15);
            stargift_upgrade = hasFlag(flags, FLAG_18);
            paid_message = hasFlag(flags, FLAG_19);
            id = stream.readString(exception);
            amount = StarsAmount.TLdeserialize(stream, stream.readInt32(exception), exception);
            date = stream.readInt32(exception);
            peer = TLGen_StarsTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 1)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                transaction_date = stream.readInt32(exception);
                transaction_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                bot_payload = stream.readByteArray(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                extended_media = Vector.deserialize(stream, TLRPC.MessageMedia::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                subscription_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                giveaway_post_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift = StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                floodskip_number = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                starref_commission_permille = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_17)) {
                starref_peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
                starref_amount = StarsAmount.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 8, refund);
            flags = setFlag(flags, 16, pending);
            flags = setFlag(flags, FLAG_6, failed);
            flags = setFlag(flags, FLAG_10, gift);
            flags = setFlag(flags, FLAG_11, reaction);
            flags = setFlag(flags, FLAG_12, subscription);
            flags = setFlag(flags, FLAG_15, floodskip);
            flags = setFlag(flags, FLAG_18, stargift_upgrade);
            flags = setFlag(flags, FLAG_19, paid_message);
            stream.writeInt32(flags);
            stream.writeString(id);
            amount.serializeToStream(stream);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, 1)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, 4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(transaction_date);
                stream.writeString(transaction_url);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeByteArray(bot_payload);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(msg_id);
            }
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, extended_media);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(subscription_period);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(giveaway_post_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeInt32(floodskip_number);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeInt32(starref_commission_permille);
            }
            if (hasFlag(flags, FLAG_17)) {
                starref_peer.serializeToStream(stream);
                starref_amount.serializeToStream(stream);
            }
        }
    }
    public static class TL_starsTransaction_layer194 extends TL_starsTransaction {
        public static final int constructor = 0x35d4f276;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            refund = hasFlag(flags, 8);
            pending = hasFlag(flags, 16);
            failed = hasFlag(flags, FLAG_6);
            gift = hasFlag(flags, FLAG_10);
            reaction = hasFlag(flags, FLAG_11);
            subscription = hasFlag(flags, FLAG_12);
            floodskip = hasFlag(flags, FLAG_15);
            id = stream.readString(exception);
            amount = StarsAmount.ofStars(stream.readInt64(exception));
            date = stream.readInt32(exception);
            peer = TLGen_StarsTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 1)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                transaction_date = stream.readInt32(exception);
                transaction_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                bot_payload = stream.readByteArray(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                extended_media = Vector.deserialize(stream, TLRPC.MessageMedia::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                subscription_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                giveaway_post_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift = StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                floodskip_number = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 8, refund);
            flags = setFlag(flags, 16, pending);
            flags = setFlag(flags, FLAG_6, failed);
            flags = setFlag(flags, FLAG_10, gift);
            flags = setFlag(flags, FLAG_11, reaction);
            flags = setFlag(flags, FLAG_12, subscription);
            flags = setFlag(flags, FLAG_15, floodskip);
            stream.writeInt32(flags);
            stream.writeString(id);
            stream.writeInt64(amount.amount);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, 1)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, 4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(transaction_date);
                stream.writeString(transaction_url);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeByteArray(bot_payload);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(msg_id);
            }
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, extended_media);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(subscription_period);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(giveaway_post_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_15)) {
                stream.writeInt32(floodskip_number);
            }
        }
    }
    public static class TL_starsTransaction_layer191 extends TL_starsTransaction {
        public static final int constructor = 0xa9ee4c2;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            refund = hasFlag(flags, 8);
            pending = hasFlag(flags, 16);
            failed = hasFlag(flags, FLAG_6);
            gift = hasFlag(flags, FLAG_10);
            reaction = hasFlag(flags, FLAG_11);
            subscription = hasFlag(flags, FLAG_12);
            id = stream.readString(exception);
            amount = StarsAmount.ofStars(stream.readInt64(exception));
            date = stream.readInt32(exception);
            peer = TLGen_StarsTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 1)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                transaction_date = stream.readInt32(exception);
                transaction_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                bot_payload = stream.readByteArray(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                extended_media = Vector.deserialize(stream, TLRPC.MessageMedia::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                subscription_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                giveaway_post_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift = StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 8, refund);
            flags = setFlag(flags, 16, pending);
            flags = setFlag(flags, FLAG_6, failed);
            flags = setFlag(flags, FLAG_10, gift);
            flags = setFlag(flags, FLAG_11, reaction);
            flags = setFlag(flags, FLAG_12, subscription);
            stream.writeInt32(flags);
            stream.writeString(id);
            stream.writeInt64(amount.amount);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, 1)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, 4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(transaction_date);
                stream.writeString(transaction_url);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeByteArray(bot_payload);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(msg_id);
            }
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, extended_media);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(subscription_period);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(giveaway_post_id);
            }
            if (hasFlag(flags, FLAG_14)) {
                stargift.serializeToStream(stream);
            }
        }
    }
    public static class TL_starsTransaction_layer188 extends TL_starsTransaction {
        public static final int constructor = 0xee7522d5;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            refund = hasFlag(flags, 8);
            pending = hasFlag(flags, 16);
            failed = hasFlag(flags, FLAG_6);
            gift = hasFlag(flags, FLAG_10);
            reaction = hasFlag(flags, FLAG_11);
            subscription = hasFlag(flags, FLAG_12);
            id = stream.readString(exception);
            amount = StarsAmount.ofStars(stream.readInt64(exception));
            date = stream.readInt32(exception);
            peer = TLGen_StarsTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 1)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                transaction_date = stream.readInt32(exception);
                transaction_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                bot_payload = stream.readByteArray(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                extended_media = Vector.deserialize(stream, TLRPC.MessageMedia::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                subscription_period = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                giveaway_post_id = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 8, refund);
            flags = setFlag(flags, 16, pending);
            flags = setFlag(flags, FLAG_6, failed);
            flags = setFlag(flags, FLAG_10, gift);
            flags = setFlag(flags, FLAG_11, reaction);
            flags = setFlag(flags, FLAG_12, subscription);
            stream.writeInt32(flags);
            stream.writeString(id);
            stream.writeInt64(amount.amount);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, 1)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, 4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(transaction_date);
                stream.writeString(transaction_url);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeByteArray(bot_payload);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(msg_id);
            }
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, extended_media);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(subscription_period);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(giveaway_post_id);
            }
        }
    }
    public static class TL_starsTransaction_layer186 extends TL_starsTransaction {
        public static final int constructor = 0x433aeb2b;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            refund = hasFlag(flags, 8);
            pending = hasFlag(flags, 16);
            failed = hasFlag(flags, FLAG_6);
            gift = hasFlag(flags, FLAG_10);
            reaction = hasFlag(flags, FLAG_11);
            subscription = hasFlag(flags, FLAG_12);
            id = stream.readString(exception);
            amount = StarsAmount.ofStars(stream.readInt64(exception));
            date = stream.readInt32(exception);
            peer = TLGen_StarsTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 1)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                transaction_date = stream.readInt32(exception);
                transaction_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                bot_payload = stream.readByteArray(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                extended_media = Vector.deserialize(stream, TLRPC.MessageMedia::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_12)) {
                subscription_period = stream.readInt32(exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 8, refund);
            flags = setFlag(flags, 16, pending);
            flags = setFlag(flags, FLAG_6, failed);
            flags = setFlag(flags, FLAG_10, gift);
            flags = setFlag(flags, FLAG_11, reaction);
            flags = setFlag(flags, FLAG_12, subscription);
            stream.writeInt32(flags);
            stream.writeString(id);
            stream.writeInt64(amount.amount);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, 1)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, 4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(transaction_date);
                stream.writeString(transaction_url);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeByteArray(bot_payload);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(msg_id);
            }
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, extended_media);
            }
            if (hasFlag(flags, FLAG_12)) {
                stream.writeInt32(subscription_period);
            }
        }
    }
    public static class TL_starsTransaction_layer185 extends TL_starsTransaction {
        public static final int constructor = 0x2db5418f;

        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            refund = hasFlag(flags, 8);
            pending = hasFlag(flags, 16);
            failed = hasFlag(flags, FLAG_6);
            gift = hasFlag(flags, FLAG_10);
            id = stream.readString(exception);
            amount = StarsAmount.ofStars(stream.readInt64(exception));
            date = stream.readInt32(exception);
            peer = TLGen_StarsTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 1)) {
                title = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, 4)) {
                photo = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                transaction_date = stream.readInt32(exception);
                transaction_url = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                bot_payload = stream.readByteArray(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                extended_media = Vector.deserialize(stream, TLRPC.MessageMedia::TLdeserialize, exception);
            }
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 8, refund);
            flags = setFlag(flags, 16, pending);
            flags = setFlag(flags, FLAG_6, failed);
            flags = setFlag(flags, FLAG_10, gift);
            stream.writeInt32(flags);
            stream.writeString(id);
            stream.writeInt64(amount.amount);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, 1)) {
                stream.writeString(title);
            }
            if (hasFlag(flags, 2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, 4)) {
                photo.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                stream.writeInt32(transaction_date);
                stream.writeString(transaction_url);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeByteArray(bot_payload);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt32(msg_id);
            }
            if (hasFlag(flags, FLAG_9)) {
                Vector.serialize(stream, extended_media);
            }
        }
    }

    public static class TL_payments_starsStatus_layer194 extends TLGen_payments_StarsStatus_starsStatus {
        public static final int constructor = 0xbbfa316c;


        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            balance = StarsAmount.ofStars(stream.readInt64(exception));
            if (hasFlag(flags, 2)) {
                subscriptions = Vector.deserialize(stream, TLGen_StarsSubscription::TLdeserialize, exception);
            }
            if (hasFlag(flags, 4)) {
                subscriptions_next_offset = stream.readString(exception);
            }
            if (hasFlag(flags, 16)) {
                subscriptions_missing_balance = stream.readInt64(exception);
            }
            if (hasFlag(flags, 8)) {
                history = Vector.deserialize(stream, StarsTransaction::TLdeserialize, exception);
            }
            if (hasFlag(flags, 1)) {
                next_offset = stream.readString(exception);
            }
            chats = Vector.deserialize(stream, TLGen_Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
        }

        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt64(balance.amount);
            if (hasFlag(flags, 2)) {
                Vector.serialize(stream, subscriptions);
            }
            if (hasFlag(flags, 4)) {
                stream.writeString(subscriptions_next_offset);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(subscriptions_missing_balance);
            }
            if (hasFlag(flags, 8)) {
                Vector.serialize(stream, history);
            }
            if (hasFlag(flags, 1)) {
                stream.writeString(next_offset);
            }
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
        }
    }
    public static class TL_starsSubscription_old extends TLGen_StarsSubscription_starsSubscription {
        public static final int constructor = 0xd073f1e6;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            canceled = hasFlag(flags, 1);
            can_refulfill = hasFlag(flags, 2);
            missing_balance = hasFlag(flags, 4);
            id = stream.readString(exception);
            peer = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            until_date = stream.readInt32(exception);
            pricing = TLGen_StarsSubscriptionPricing.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, canceled);
            flags = setFlag(flags, 2, can_refulfill);
            flags = setFlag(flags, 4, missing_balance);
            stream.writeInt32(flags);
            stream.writeString(id);
            peer.serializeToStream(stream);
            stream.writeInt32(until_date);
            pricing.serializeToStream(stream);
        }
    }
    public static class starGiftAttributeBackdrop_layer202 extends TLGen_StarGiftAttribute_starGiftAttributeBackdrop {
        public static final int constructor = 0x94271762;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(name);
            stream.writeInt32(center_color);
            stream.writeInt32(edge_color);
            stream.writeInt32(pattern_color);
            stream.writeInt32(text_color);
            stream.writeInt32(TLStarGiftAttributeHelper.getRarityPermille(this));
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            name = stream.readString(exception);
            center_color = stream.readInt32(exception);
            edge_color = stream.readInt32(exception);
            pattern_color = stream.readInt32(exception);
            text_color = stream.readInt32(exception);
            rarity = TLStarGiftAttributeHelper.ofPermille(stream.readInt32(exception));
        }
    }
    public static class TL_savedStarGift_layer221_2 extends TLGen_SavedStarGift_savedStarGift {
        public static final int constructor = 0x389bb419;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            name_hidden = hasFlag(flags, 1);
            unsaved = hasFlag(flags, FLAG_5);
            refunded = hasFlag(flags, FLAG_9);
            can_upgrade = hasFlag(flags, FLAG_10);
            pinned_to_top = hasFlag(flags, FLAG_12);
            upgrade_separate = hasFlag(flags, FLAG_17);
            if (hasFlag(flags, 2)) {
                from_id = TLGen_Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            date = stream.readInt32(exception);
            gift = StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, 4)) {
                message = TLRPC.TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, 8)) {
                msg_id = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_11)) {
                saved_id = stream.readInt64(exception);
            }
            if (hasFlag(flags, 16)) {
                convert_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                upgrade_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                can_export_at = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                transfer_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_13)) {
                can_transfer_at = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_14)) {
                can_resell_at = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_15)) {
                collection_id = Vector.deserializeInt(stream, exception);
            }
            if (hasFlag(flags, FLAG_16)) {
                prepaid_upgrade_hash = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_18)) {
                drop_original_details_stars = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_19)) {
                gift_num = stream.readInt32(exception);
            }
            if (hasFlag(flags, FLAG_20)) {
                can_craft_at = stream.readInt32(exception);
                stream.readInt32(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, 1, name_hidden);
            flags = setFlag(flags, FLAG_5, unsaved);
            flags = setFlag(flags, FLAG_9, refunded);
            flags = setFlag(flags, FLAG_10, can_upgrade);
            flags = setFlag(flags, FLAG_12, pinned_to_top);
            flags = setFlag(flags, FLAG_17, upgrade_separate);
            stream.writeInt32(flags);
            if (hasFlag(flags, 2)) {
                from_id.serializeToStream(stream);
            }
            stream.writeInt32(date);
            gift.serializeToStream(stream);
            if (hasFlag(flags, 4)) {
                message.serializeToStream(stream);
            }
            if (hasFlag(flags, 8)) {
                stream.writeInt32(msg_id);
            }
            if (hasFlag(flags, FLAG_11)) {
                stream.writeInt64(saved_id);
            }
            if (hasFlag(flags, 16)) {
                stream.writeInt64(convert_stars);
            }
            if (hasFlag(flags, FLAG_6)) {
                stream.writeInt64(upgrade_stars);
            }
            if (hasFlag(flags, FLAG_7)) {
                stream.writeInt32(can_export_at);
            }
            if (hasFlag(flags, FLAG_8)) {
                stream.writeInt64(transfer_stars);
            }
            if (hasFlag(flags, FLAG_13)) {
                stream.writeInt32(can_transfer_at);
            }
            if (hasFlag(flags, FLAG_14)) {
                stream.writeInt32(can_resell_at);
            }
            if (hasFlag(flags, FLAG_15)) {
                Vector.serializeInt(stream, collection_id);
            }
            if (hasFlag(flags, FLAG_16)) {
                stream.writeString(prepaid_upgrade_hash);
            }
            if (hasFlag(flags, FLAG_18)) {
                stream.writeInt64(drop_original_details_stars);
            }
            if (hasFlag(flags, FLAG_19)) {
                stream.writeInt32(gift_num);
            }
            if (hasFlag(flags, FLAG_20)) {
                stream.writeInt32(can_craft_at);
                stream.writeInt32(0);
            }
        }
    }
    public static class PaidReactionPrivacy extends TLObject {
        public TLGen_InputPeer peer;

        public static PaidReactionPrivacy TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            PaidReactionPrivacy result = null;
            switch (constructor) {
                case paidReactionPrivacyDefault.constructor:
                    result = new paidReactionPrivacyDefault();
                    break;
                case paidReactionPrivacyAnonymous.constructor:
                    result = new paidReactionPrivacyAnonymous();
                    break;
                case paidReactionPrivacyPeer.constructor:
                    result = new paidReactionPrivacyPeer();
                    break;
            }
            return TLdeserialize(PaidReactionPrivacy.class, result, stream, constructor, exception);
        }

        public long getDialogId() {
            if (this instanceof paidReactionPrivacyDefault)
                return 0;
            if (this instanceof paidReactionPrivacyAnonymous)
                return UserObject.ANONYMOUS;
            if (this instanceof paidReactionPrivacyPeer)
                return DialogObject.getPeerDialogId(peer);
            return 0;
        }
    }
    public static class paidReactionPrivacyDefault extends PaidReactionPrivacy {
        public static final int constructor = 0x206ad49e;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }
    public static class paidReactionPrivacyAnonymous extends PaidReactionPrivacy {
        public static final int constructor = 0x1f0c1ad9;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }
    public static class paidReactionPrivacyPeer extends PaidReactionPrivacy {
        public static final int constructor = 0xdc6cfcf0;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            peer = TLGen_InputPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            peer.serializeToStream(stream);
        }
    }

    public static class resaleStarGifts extends TLObject {
        public static final int constructor = 0x4f4956e5;
        public static final int constructor_layer238 = 0x947a12df;

        public int flags;
        public int count;
        public ArrayList<TL_stars.StarGift> gifts = new ArrayList<>();
        public String next_offset;
        public ArrayList<TLGen_StarGiftAttribute> attributes = new ArrayList<>();
        public long attributes_hash;
        public ArrayList<TLGen_Chat> chats = new ArrayList<>();
        public ArrayList<TLGen_StarGiftAttributeCounter> counters = new ArrayList<>();
        public int unlisted_count;
        public ArrayList<TLGen_User> users = new ArrayList<>();

        public static resaleStarGifts TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            // the layer 238 constructor has the same layout without unlisted_count (flags.3)
            final resaleStarGifts result = resaleStarGifts.constructor != constructor && constructor_layer238 != constructor ? null : new resaleStarGifts();
            return TLdeserialize(resaleStarGifts.class, result, stream, constructor, exception);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            count = stream.readInt32(exception);
            gifts = Vector.deserialize(stream, TL_stars.StarGift::TLdeserialize, exception);
            if (hasFlag(flags, 1)) {
                next_offset = stream.readString(exception);
            }
            if (hasFlag(flags, 2)) {
                attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, exception);
                attributes_hash = stream.readInt64(exception);
            }
            chats = Vector.deserialize(stream, TLGen_Chat::TLdeserialize, exception);
            if (hasFlag(flags, 4)) {
                counters = Vector.deserialize(stream, TLGen_StarGiftAttributeCounter::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                unlisted_count = stream.readInt32(exception);
            }
            users = Vector.deserialize(stream, TLGen_User::TLdeserialize, exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            stream.writeInt32(count);
            Vector.serialize(stream, gifts);
            if (hasFlag(flags, 1)) {
                stream.writeString(next_offset);
            }
            if (hasFlag(flags, 2)) {
                Vector.serialize(stream, attributes);
                stream.writeInt64(attributes_hash);
            }
            Vector.serialize(stream, chats);
            if (hasFlag(flags, 4)) {
                Vector.serialize(stream, counters);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt32(unlisted_count);
            }
            Vector.serialize(stream, users);
        }
    }

    public static class starGiftUpgradeAttributes extends TLObject {
        public static final int constructor = 0x46c6e36f;

        public ArrayList<TLGen_StarGiftAttribute> attributes = new ArrayList<>();

        public static starGiftUpgradeAttributes TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final starGiftUpgradeAttributes result = starGiftUpgradeAttributes.constructor != constructor ? null : new starGiftUpgradeAttributes();
            return TLdeserialize(starGiftUpgradeAttributes.class, result, stream, constructor, exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            Vector.serialize(stream, attributes);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            attributes = Vector.deserialize(stream, TLGen_StarGiftAttribute::TLdeserialize, false);
        }
    }

}
