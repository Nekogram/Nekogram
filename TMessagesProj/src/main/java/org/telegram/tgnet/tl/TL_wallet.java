package org.telegram.tgnet.tl;

import android.text.TextUtils;

import androidx.annotation.Keep;
import androidx.annotation.Nullable;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;
import org.telegram.ui.Wallet.WalletEngine2.SendPhase;

import java.util.ArrayList;
import java.util.Objects;

public class TL_wallet {
    public static class WalletTransactionPeer extends TLObject {

        public long user_id;
        public long channel_id;
        public String address;
        public String domain;

        public static WalletTransactionPeer TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            WalletTransactionPeer result = null;
            switch (constructor) {
                case walletTransactionPeerUser.constructor:
                    result = new walletTransactionPeerUser();
                    break;
                case walletTransactionPeerAddress.constructor:
                    result = new walletTransactionPeerAddress();
                    break;
                case walletTransactionPeerUnsupported.constructor:
                    result = new walletTransactionPeerUnsupported();
                    break;
                case walletTransactionPeerOnramp.constructor:
                    result = new walletTransactionPeerOnramp();
                    break;
                case walletTransactionPeerChannel.constructor:
                    result = new walletTransactionPeerChannel();
                    break;
                case walletTransactionPeerTelegramGift.constructor:
                    result = new walletTransactionPeerTelegramGift();
                    break;
                case walletTransactionPeerOnchainGift.constructor:
                    result = new walletTransactionPeerOnchainGift();
                    break;
                case walletTransactionPeerStaking.constructor:
                    result = new walletTransactionPeerStaking();
                    break;
            }
            return TLdeserialize(WalletTransactionPeer.class, result, stream, constructor, exception);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (!(obj instanceof WalletTransactionPeer)) return false;
            final WalletTransactionPeer peer = (WalletTransactionPeer) obj;
            if (peer instanceof walletTransactionPeerUser) {
                if (!(this instanceof walletTransactionPeerUser)) return false;
                final walletTransactionPeerUser a = (walletTransactionPeerUser) this;
                final walletTransactionPeerUser b = (walletTransactionPeerUser) peer;
                return a.user_id == b.user_id && TextUtils.equals(a.address, b.address);
            } else if (peer instanceof walletTransactionPeerChannel) {
                if (!(this instanceof walletTransactionPeerChannel)) return false;
                final walletTransactionPeerChannel a = (walletTransactionPeerChannel) this;
                final walletTransactionPeerChannel b = (walletTransactionPeerChannel) peer;
                return a.channel_id == b.channel_id && TextUtils.equals(a.address, b.address);
            } else if (peer instanceof walletTransactionPeerAddress) {
                if (!(this instanceof walletTransactionPeerAddress)) return false;
                final walletTransactionPeerAddress a = (walletTransactionPeerAddress) this;
                final walletTransactionPeerAddress b = (walletTransactionPeerAddress) peer;
                return TextUtils.equals(a.address, b.address);
            } else if (peer instanceof walletTransactionPeerTelegramGift) {
                if (!(this instanceof walletTransactionPeerTelegramGift)) return false;
                return ((walletTransactionPeerTelegramGift) this).own_profile == ((walletTransactionPeerTelegramGift) peer).own_profile;
            } else if (peer instanceof walletTransactionPeerOnchainGift) {
                if (!(this instanceof walletTransactionPeerOnchainGift)) return false;
                return Objects.equals(((walletTransactionPeerOnchainGift) this).action, ((walletTransactionPeerOnchainGift) peer).action);
            } else if (peer instanceof walletTransactionPeerStaking) {
                if (!(this instanceof walletTransactionPeerStaking)) return false;
                return Objects.equals(((walletTransactionPeerStaking) this).action, ((walletTransactionPeerStaking) peer).action);
            } else if (peer instanceof walletTransactionPeerUnsupported) {
                return this instanceof walletTransactionPeerUnsupported;
            }
            return false;
        }
    }
    public static class walletTransactionPeerUser extends WalletTransactionPeer {
        public static final int constructor = 0xd4ea706d;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            int flags = stream.readInt32(exception);
            user_id = stream.readInt64(exception);
            address = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                domain = stream.readString(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            flags = setFlag(flags, FLAG_0, domain != null);
            stream.writeInt32(flags);
            stream.writeInt64(user_id);
            stream.writeString(address);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(domain);
            }
        }
    }
    public static class walletTransactionPeerChannel extends WalletTransactionPeer {
        public static final int constructor = 0x54e70c31;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            int flags = stream.readInt32(exception);
            channel_id = stream.readInt64(exception);
            address = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                domain = stream.readString(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            flags = setFlag(flags, FLAG_0, domain != null);
            stream.writeInt32(flags);
            stream.writeInt64(channel_id);
            stream.writeString(address);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(domain);
            }
        }
    }
    public static class walletTransactionPeerAddress extends WalletTransactionPeer {
        public static final int constructor = 0x62cc1bc;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            int flags = stream.readInt32(exception);
            address = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                domain = stream.readString(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            flags = setFlag(flags, FLAG_0, domain != null);
            stream.writeInt32(flags);
            stream.writeString(address);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(domain);
            }
        }
    }
    public static class walletTransactionPeerOnramp extends WalletTransactionPeer {
        public static final int constructor = 0xe595186e;

        public String provider_name;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            int flags = stream.readInt32(exception);
            address = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                domain = stream.readString(exception);
            }
            provider_name = stream.readString(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            flags = setFlag(flags, FLAG_0, domain != null);
            stream.writeInt32(flags);
            stream.writeString(address);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(domain);
            }
            stream.writeString(provider_name);
        }
    }
    public static class walletTransactionPeerTelegramGift extends WalletTransactionPeer {
        public static final int constructor = 0xf4729499;

        public boolean own_profile;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            int flags = stream.readInt32(exception);
            own_profile = hasFlag(flags, FLAG_0);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            flags = setFlag(flags, FLAG_0, own_profile);
            stream.writeInt32(flags);
        }
    }
    public static class walletTransactionPeerOnchainGift extends WalletTransactionPeer {
        public static final int constructor = 0x4af4aff8;

        public WalletOnchainGiftAction action;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            action = WalletOnchainGiftAction.TLdeserialize(stream, stream.readInt32(exception), exception);
            address = org.telegram.ui.Wallet.OnchainGiftTransaction.counterpartyOf(action); //custom: the other side of an offer, not serialized
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            action.serializeToStream(stream);
        }
    }

    public static class WalletOnchainGiftAction extends TLObject {

        public static WalletOnchainGiftAction TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            WalletOnchainGiftAction result = null;
            switch (constructor) {
                case walletOnchainGiftActionBuy.constructor:
                    result = new walletOnchainGiftActionBuy();
                    break;
                case walletOnchainGiftActionChangePrice.constructor:
                    result = new walletOnchainGiftActionChangePrice();
                    break;
                case walletOnchainGiftActionDelist.constructor:
                    result = new walletOnchainGiftActionDelist();
                    break;
                case walletOnchainGiftActionOfferCreate.constructor:
                    result = new walletOnchainGiftActionOfferCreate();
                    break;
                case walletOnchainGiftActionOfferAccept.constructor:
                    result = new walletOnchainGiftActionOfferAccept();
                    break;
                case walletOnchainGiftActionOfferCancel.constructor:
                    result = new walletOnchainGiftActionOfferCancel();
                    break;
                case walletOnchainGiftActionOfferDecline.constructor:
                    result = new walletOnchainGiftActionOfferDecline();
                    break;
                case walletOnchainGiftActionOfferExpire.constructor:
                    result = new walletOnchainGiftActionOfferExpire();
                    break;
            }
            return TLdeserialize(WalletOnchainGiftAction.class, result, stream, constructor, exception);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            return obj != null && obj.getClass() == getClass();
        }

        @Override
        public int hashCode() {
            return getClass().hashCode();
        }
    }
    public static class walletOnchainGiftActionBuy extends WalletOnchainGiftAction {
        public static final int constructor = 0xf932b52d;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }
    /** A lot put on sale (no old_price) or repriced (old_price set). */
    public static class walletOnchainGiftActionChangePrice extends WalletOnchainGiftAction {
        public static final int constructor = 0x480a59bd;

        public int flags;
        public long old_price;
        public long new_price;

        public boolean hasOldPrice() {
            return hasFlag(flags, FLAG_0);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                old_price = stream.readInt64(exception);
            }
            new_price = stream.readInt64(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeInt64(old_price);
            }
            stream.writeInt64(new_price);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (!(obj instanceof walletOnchainGiftActionChangePrice) || obj.getClass() != getClass()) return false;
            final walletOnchainGiftActionChangePrice o = (walletOnchainGiftActionChangePrice) obj;
            return hasOldPrice() == o.hasOldPrice() && old_price == o.old_price && new_price == o.new_price;
        }

        @Override
        public int hashCode() {
            return Objects.hash(getClass(), hasOldPrice(), old_price, new_price);
        }
    }
    public static class walletOnchainGiftActionDelist extends WalletOnchainGiftAction {
        public static final int constructor = 0x9a082f8e;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }
    public static class walletOnchainGiftActionOfferCreate extends WalletOnchainGiftAction {
        public static final int constructor = 0xe50fd20e;

        public int flags;
        public String offer_address;
        public String counterparty_address;
        public long price;
        public long amount;
        public long service_fee;
        public int expires_at;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            offer_address = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                counterparty_address = stream.readString(exception);
            }
            price = stream.readInt64(exception);
            amount = stream.readInt64(exception);
            service_fee = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_1)) {
                expires_at = stream.readInt32(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, counterparty_address != null);
            stream.writeInt32(flags);
            stream.writeString(offer_address);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(counterparty_address);
            }
            stream.writeInt64(price);
            stream.writeInt64(amount);
            stream.writeInt64(service_fee);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt32(expires_at);
            }
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (!(obj instanceof walletOnchainGiftActionOfferCreate) || obj.getClass() != getClass()) return false;
            final walletOnchainGiftActionOfferCreate o = (walletOnchainGiftActionOfferCreate) obj;
            return TextUtils.equals(offer_address, o.offer_address) && TextUtils.equals(counterparty_address, o.counterparty_address) && price == o.price && amount == o.amount && service_fee == o.service_fee && expires_at == o.expires_at;
        }

        @Override
        public int hashCode() {
            return Objects.hash(getClass(), offer_address, counterparty_address, price, amount, service_fee, expires_at);
        }
    }
    public static class walletOnchainGiftActionOfferAccept extends WalletOnchainGiftAction {
        public static final int constructor = 0xf4d60e48;

        public int flags;
        public boolean buyer;
        public String offer_address;
        public String counterparty_address;
        public long price;
        public long service_fee;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            buyer = hasFlag(flags, FLAG_0);
            offer_address = stream.readString(exception);
            counterparty_address = stream.readString(exception);
            price = stream.readInt64(exception);
            service_fee = stream.readInt64(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, buyer);
            stream.writeInt32(flags);
            stream.writeString(offer_address);
            stream.writeString(counterparty_address);
            stream.writeInt64(price);
            stream.writeInt64(service_fee);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (!(obj instanceof walletOnchainGiftActionOfferAccept) || obj.getClass() != getClass()) return false;
            final walletOnchainGiftActionOfferAccept o = (walletOnchainGiftActionOfferAccept) obj;
            return buyer == o.buyer && TextUtils.equals(offer_address, o.offer_address) && TextUtils.equals(counterparty_address, o.counterparty_address) && price == o.price && service_fee == o.service_fee;
        }

        @Override
        public int hashCode() {
            return Objects.hash(getClass(), buyer, offer_address, counterparty_address, price, service_fee);
        }
    }
    public static class walletOnchainGiftActionOfferCancel extends WalletOnchainGiftAction {
        public static final int constructor = 0x65c8b78d;

        public int flags;
        public String offer_address;
        public String counterparty_address;
        public long price;
        public long refund_amount;
        public long fine;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            offer_address = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                counterparty_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                price = stream.readInt64(exception);
            }
            refund_amount = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_2)) {
                fine = stream.readInt64(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, counterparty_address != null);
            stream.writeInt32(flags);
            stream.writeString(offer_address);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(counterparty_address);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt64(price);
            }
            stream.writeInt64(refund_amount);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt64(fine);
            }
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (!(obj instanceof walletOnchainGiftActionOfferCancel) || obj.getClass() != getClass()) return false;
            final walletOnchainGiftActionOfferCancel o = (walletOnchainGiftActionOfferCancel) obj;
            return flags == o.flags && TextUtils.equals(offer_address, o.offer_address) && TextUtils.equals(counterparty_address, o.counterparty_address) && price == o.price && refund_amount == o.refund_amount && fine == o.fine;
        }

        @Override
        public int hashCode() {
            return Objects.hash(getClass(), offer_address, counterparty_address, price, refund_amount, fine);
        }
    }
    public static class walletOnchainGiftActionOfferDecline extends WalletOnchainGiftAction {
        public static final int constructor = 0xc5a854ec;

        public int flags;
        public String offer_address;
        public String counterparty_address;
        public long price;
        public long refund_amount;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            offer_address = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                counterparty_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                price = stream.readInt64(exception);
            }
            refund_amount = stream.readInt64(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, counterparty_address != null);
            stream.writeInt32(flags);
            stream.writeString(offer_address);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(counterparty_address);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt64(price);
            }
            stream.writeInt64(refund_amount);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (!(obj instanceof walletOnchainGiftActionOfferDecline) || obj.getClass() != getClass()) return false;
            final walletOnchainGiftActionOfferDecline o = (walletOnchainGiftActionOfferDecline) obj;
            return TextUtils.equals(offer_address, o.offer_address) && TextUtils.equals(counterparty_address, o.counterparty_address) && price == o.price && refund_amount == o.refund_amount;
        }

        @Override
        public int hashCode() {
            return Objects.hash(getClass(), offer_address, counterparty_address, price, refund_amount);
        }
    }
    public static class walletOnchainGiftActionOfferExpire extends WalletOnchainGiftAction {
        public static final int constructor = 0xda858ed0;

        public int flags;
        public String offer_address;
        public String counterparty_address;
        public long price;
        public long refund_amount;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            offer_address = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                counterparty_address = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                price = stream.readInt64(exception);
            }
            refund_amount = stream.readInt64(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, counterparty_address != null);
            stream.writeInt32(flags);
            stream.writeString(offer_address);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(counterparty_address);
            }
            if (hasFlag(flags, FLAG_1)) {
                stream.writeInt64(price);
            }
            stream.writeInt64(refund_amount);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (!(obj instanceof walletOnchainGiftActionOfferExpire) || obj.getClass() != getClass()) return false;
            final walletOnchainGiftActionOfferExpire o = (walletOnchainGiftActionOfferExpire) obj;
            return TextUtils.equals(offer_address, o.offer_address) && TextUtils.equals(counterparty_address, o.counterparty_address) && price == o.price && refund_amount == o.refund_amount;
        }

        @Override
        public int hashCode() {
            return Objects.hash(getClass(), offer_address, counterparty_address, price, refund_amount);
        }
    }
    public static class walletTransactionPeerUnsupported extends WalletTransactionPeer {
        public static final int constructor = 0x728bed5a;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {}
        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }
    public static class walletTransactionPeerStaking extends WalletTransactionPeer {
        public static final int constructor = 0x9f7783f7;

        public TLGen_WalletStakingAction action;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            action = TLGen_WalletStakingAction.TLdeserialize(stream, stream.readInt32(exception), exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            action.serializeToStream(stream);
        }
    }

    @Keep
    public static class walletTransaction extends TLObject {
        public static final int constructor = 0x952dc143;

        public static walletTransaction TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final walletTransaction result = walletTransaction.constructor != constructor ? null : new walletTransaction();
            return TLdeserialize(walletTransaction.class, result, stream, constructor, exception);
        }

        public boolean incoming;
        public boolean failed;
        public boolean key_change;
        public boolean comment_encrypted;
        public boolean gasless;
        public boolean suspected_spam;
        public String id;
        public long amount;
        public long fee;
        public int date;
        public WalletTransactionPeer peer;
        public String comment;
        public String tx_hash;
        public nftItem nft;

        public boolean comment_encrypted_preparing; //custom, comment still contains local plaintext
        public boolean pending; //custom
        public SendPhase phase; //custom
        public boolean preview; //custom
        public boolean feeUnknown; //custom
        public String traceFeesNanograms; //custom
        public long validUntil; //custom
        public boolean traceSucceeded; //custom
        public boolean traceIncomplete; //custom
        public String operationId; //custom
        public long random_id; //custom, not serialized
        public int localMessageId; //custom, local chat message used by the send flight
        public String messageHash; //custom
        public String gaslessMessageBodyHash; //custom
        public String normalMessageBodyHash; //custom

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            int flags = stream.readInt32(exception);
            incoming = hasFlag(flags, FLAG_0);
            gasless = hasFlag(flags, FLAG_1);
            failed = hasFlag(flags, FLAG_2);
            key_change = hasFlag(flags, FLAG_5);
            comment_encrypted = hasFlag(flags, FLAG_6);
            suspected_spam = hasFlag(flags, FLAG_8);
            id = stream.readString(exception);
            amount = stream.readInt64(exception);
            fee = stream.readInt64(exception);
            date = stream.readInt32(exception);
            peer = WalletTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                comment = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                tx_hash = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                nft = nftItem.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            flags = setFlag(flags, FLAG_0, incoming);
            flags = setFlag(flags, FLAG_1, gasless);
            flags = setFlag(flags, FLAG_2, failed);
            flags = setFlag(flags, FLAG_3, comment != null);
            flags = setFlag(flags, FLAG_4, tx_hash != null);
            flags = setFlag(flags, FLAG_5, key_change);
            flags = setFlag(flags, FLAG_6, comment_encrypted);
            flags = setFlag(flags, FLAG_7, nft != null);
            flags = setFlag(flags, FLAG_8, suspected_spam);
            stream.writeInt32(flags);
            stream.writeString(id);
            stream.writeInt64(amount);
            stream.writeInt64(fee);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(comment);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeString(tx_hash);
            }
            if (hasFlag(flags, FLAG_7)) {
                nft.serializeToStream(stream);
            }
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof walletTransaction)) return false;
            final walletTransaction t = (walletTransaction) obj;
            return
                TextUtils.equals(this.id, t.id) &&
                this.incoming == t.incoming &&
                this.pending == t.pending &&
                this.key_change == t.key_change &&
                this.failed == t.failed &&
                this.amount == t.amount &&
                this.fee == t.fee &&
                this.date == t.date &&
                peerEquals(this.peer, t.peer) &&
                this.comment_encrypted == t.comment_encrypted &&
                this.comment_encrypted_preparing == t.comment_encrypted_preparing &&
                TextUtils.equals(this.comment, t.comment) &&
                TextUtils.equals(this.tx_hash, t.tx_hash) &&
                Objects.equals(this.nft, t.nft) &&
                this.preview == t.preview && //custom
                this.feeUnknown == t.feeUnknown && //custom
                Objects.equals(this.traceFeesNanograms, t.traceFeesNanograms) && //custom
                this.validUntil == t.validUntil && //custom
                this.traceSucceeded == t.traceSucceeded && //custom
                this.traceIncomplete == t.traceIncomplete && //custom
                Objects.equals(this.operationId, t.operationId) && //custom
                Objects.equals(this.messageHash, t.messageHash) && //custom
                this.phase == t.phase; //custom
        }

        private static boolean peerEquals(WalletTransactionPeer a, WalletTransactionPeer b) {
            return a == b || (a != null && b != null && a.equals(b));
        }

        public boolean set(walletTransaction t) {
            // assuming id is the same
            if (
                this.incoming != t.incoming ||
                this.pending != t.pending ||
                this.key_change != t.key_change ||
                this.failed != t.failed ||
                this.amount != t.amount ||
                this.fee != t.fee ||
                this.date != t.date ||
                !peerEquals(this.peer, t.peer) ||
                this.comment_encrypted != t.comment_encrypted ||
                this.suspected_spam != t.suspected_spam ||
                this.comment_encrypted_preparing != t.comment_encrypted_preparing ||
                !TextUtils.equals(this.comment, t.comment) ||
                !TextUtils.equals(this.tx_hash, t.tx_hash) ||
                !Objects.equals(this.nft, t.nft) ||
                this.preview != t.preview || //custom
                this.feeUnknown != t.feeUnknown || //custom
                !TextUtils.equals(this.traceFeesNanograms, t.traceFeesNanograms) || //custom
                this.validUntil != t.validUntil || //custom
                this.traceSucceeded != t.traceSucceeded || //custom
                this.traceIncomplete != t.traceIncomplete || //custom
                !TextUtils.equals(this.operationId, t.operationId) || //custom
                !TextUtils.equals(this.messageHash, t.messageHash) || //custom
                this.phase != t.phase //custom
            ) {
                this.incoming = t.incoming;
                this.pending = t.pending;
                this.key_change = t.key_change;
                this.failed = t.failed;
                this.amount = t.amount;
                this.fee = t.fee;
                this.date = t.date;
                this.peer = t.peer;
                this.comment_encrypted = t.comment_encrypted;
                this.suspected_spam = t.suspected_spam;
                this.comment_encrypted_preparing = t.comment_encrypted_preparing;
                this.comment = t.comment;
                this.tx_hash = t.tx_hash;
                this.nft = t.nft;
                this.preview = t.preview; //custom
                this.feeUnknown = t.feeUnknown; //custom
                this.traceFeesNanograms = t.traceFeesNanograms; //custom
                this.validUntil = t.validUntil; //custom
                this.traceSucceeded = t.traceSucceeded; //custom
                this.traceIncomplete = t.traceIncomplete; //custom
                this.operationId = t.operationId; //custom
                this.messageHash = t.messageHash; //custom
                this.phase = t.phase; //custom
                return true;
            }
            return false;
        }
    }
    public static class mnemonic_decryptedKeyPart extends TLObject {
        public static final int constructor = 0x8b90dd08;

        public static mnemonic_decryptedKeyPart TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final mnemonic_decryptedKeyPart result = mnemonic_decryptedKeyPart.constructor != constructor ? null : new mnemonic_decryptedKeyPart();
            return TLdeserialize(mnemonic_decryptedKeyPart.class, result, stream, constructor, exception);
        }

        public byte[] share;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeByteArray(share);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            share = stream.readByteArray(exception);
        }
    }
    public static class nftItem extends TLObject {
        public static final int constructor = 0x173dfaf3;

        public String collection_address;
        public String address;
        public String owner_address;
        public String index;
        public String name;
        public String description;
        public TLGen_WebDocument image;
        public TLGen_WebDocument image_small;
        public TLGen_WebDocument content_url;
        public TLGen_WebDocument lottie;
        public ArrayList<TLGen_wallet_NftAttribute> attributes = new ArrayList<>();
        public TLGen_DataJSON extra;
        public TL_stars.StarGift gift;

        public static nftItem TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final nftItem result = nftItem.constructor != constructor ? null : new nftItem();
            return TLdeserialize(nftItem.class, result, stream, constructor, exception);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            int flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                collection_address = stream.readString(exception);
            }
            address = stream.readString(exception);
            owner_address = stream.readString(exception);
            index = stream.readString(exception);
            if (hasFlag(flags, FLAG_1)) {
                name = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                description = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                image = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                image_small = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_5)) {
                content_url = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_6)) {
                lottie = TLGen_WebDocument.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_7)) {
                attributes = Vector.deserialize(stream, TLGen_wallet_NftAttribute::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_8)) {
                extra = TLGen_DataJSON.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_9)) {
                gift = TL_stars.StarGift.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            flags = setFlag(flags, FLAG_0, collection_address != null);
            flags = setFlag(flags, FLAG_1, name != null);
            flags = setFlag(flags, FLAG_2, description != null);
            flags = setFlag(flags, FLAG_3, image != null);
            flags = setFlag(flags, FLAG_4, image_small != null);
            flags = setFlag(flags, FLAG_5, content_url != null);
            flags = setFlag(flags, FLAG_6, lottie != null);
            flags = setFlag(flags, FLAG_7, attributes != null && !attributes.isEmpty());
            flags = setFlag(flags, FLAG_8, extra != null);
            flags = setFlag(flags, FLAG_9, gift != null);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                stream.writeString(collection_address);
            }
            stream.writeString(address);
            stream.writeString(owner_address);
            stream.writeString(index);
            if (hasFlag(flags, FLAG_1)) {
                stream.writeString(name);
            }
            if (hasFlag(flags, FLAG_2)) {
                stream.writeString(description);
            }
            if (hasFlag(flags, FLAG_3)) {
                image.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_4)) {
                image_small.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_5)) {
                content_url.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_6)) {
                lottie.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_7)) {
                Vector.serialize(stream, attributes);
            }
            if (hasFlag(flags, FLAG_8)) {
                extra.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_9)) {
                gift.serializeToStream(stream);
            }
        }

        public boolean isGift() {
            return (
                content_url != null && content_url.url != null && content_url.url.startsWith("https://nft.fragment.com/gift/") ||
                image != null && image.url != null && image.url.startsWith("https://nft.fragment.com/gift/")
            );
        }
        public boolean isUsername() {
            return (
                content_url != null && content_url.url != null && content_url.url.startsWith("https://nft.fragment.com/username/") ||
                image != null && image.url != null && image.url.startsWith("https://nft.fragment.com/username/")
            );
        }
        public boolean isPhoneNumber() {
            return (
                content_url != null && content_url.url != null && content_url.url.startsWith("https://nft.fragment.com/number/") ||
                image != null && image.url != null && image.url.startsWith("https://nft.fragment.com/number/")
            );
        }
    }
    public static class card extends TLObject {
        public static final int constructor = 0x20876ce1;

        public int flags;
        public ArrayList<TLGen_wallet_CardSticker> stickers = new ArrayList<>();
        public nftItem bg_nft_item;
        public String address;
        /** Free funds of the wallet, the staked part not included. */
        public long balance;
        /** Staked Grams at the pool's current rate, cached by the server; valid only with {@link #hasStakedBalance()}. */
        public long staked_balance;
        /** Forecast for the next 30 days at the current APR, nanograms; valid only with {@link #hasMonthlyProfit()}. */
        public long monthly_profit;

        public static card TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final card result;
            switch (constructor) {
                case card.constructor:          result = new card(); break;
                case card_layer239.constructor: result = new card_layer239(); break;
                default:                        result = null; break;
            }
            return TLdeserialize(card.class, result, stream, constructor, exception);
        }

        /** Absent means not known yet, not zero: a present 0 is a confirmed absence of staking. */
        public boolean hasStakedBalance() {
            return hasFlag(flags, FLAG_2);
        }

        public void setStakedBalance(boolean has, long value) {
            flags = setFlag(flags, FLAG_2, has);
            staked_balance = has ? value : 0;
        }

        public boolean hasMonthlyProfit() {
            return hasFlag(flags, FLAG_3);
        }

        public void setMonthlyProfit(boolean has, long value) {
            flags = setFlag(flags, FLAG_3, has);
            monthly_profit = has ? value : 0;
        }

        /** The free and the staked funds together. */
        public long totalBalance() {
            return balance + (hasStakedBalance() ? Math.max(0, staked_balance) : 0);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_0)) {
                stickers = Vector.deserialize(stream, TLGen_wallet_CardSticker::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                bg_nft_item = nftItem.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            address = stream.readString(exception);
            balance = stream.readInt64(exception);
            if (hasFlag(flags, FLAG_2)) {
                staked_balance = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                monthly_profit = stream.readInt64(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, stickers != null && !stickers.isEmpty());
            flags = setFlag(flags, FLAG_1, bg_nft_item != null);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                Vector.serialize(stream, stickers);
            }
            if (hasFlag(flags, FLAG_1)) {
                bg_nft_item.serializeToStream(stream);
            }
            stream.writeString(address);
            stream.writeInt64(balance);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt64(staked_balance);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt64(monthly_profit);
            }
        }
    }

    /** The card without staked_balance: older layers, and cards cached before it. */
    public static class card_layer239 extends card {
        public static final int constructor = 0x8ed043b1;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            flags &= ~(FLAG_2 | FLAG_3);
            if (hasFlag(flags, FLAG_0)) {
                stickers = Vector.deserialize(stream, TLGen_wallet_CardSticker::TLdeserialize, exception);
            }
            if (hasFlag(flags, FLAG_1)) {
                bg_nft_item = nftItem.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            address = stream.readString(exception);
            balance = stream.readInt64(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, stickers != null && !stickers.isEmpty());
            flags = setFlag(flags, FLAG_1, bg_nft_item != null);
            flags &= ~(FLAG_2 | FLAG_3);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_0)) {
                Vector.serialize(stream, stickers);
            }
            if (hasFlag(flags, FLAG_1)) {
                bg_nft_item.serializeToStream(stream);
            }
            stream.writeString(address);
            stream.writeInt64(balance);
        }
    }

    public static class walletStakingInfo extends TLObject {
        public static final int constructor = 0xd90a0d4a;

        public int flags;
        public boolean halted;
        public boolean deposits_closed;
        public double apr;
        public long staked;
        public long available;
        public long pending_ton;
        public int round_closes_at;
        public long daily_profit;
        public long monthly_profit;
        public long earned_total;

        public static walletStakingInfo TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final walletStakingInfo result;
            switch (constructor) {
                case walletStakingInfo.constructor:          result = new walletStakingInfo(); break;
                case walletStakingInfo_layer237.constructor: result = new walletStakingInfo_layer237(); break;
                default:                                     result = null; break;
            }
            return TLdeserialize(walletStakingInfo.class, result, stream, constructor, exception);
        }

        /** Forecast for the current position at the current rate, not earned yet. */
        public boolean hasDailyProfit() {
            return hasFlag(flags, FLAG_2);
        }

        public boolean hasMonthlyProfit() {
            return hasFlag(flags, FLAG_3);
        }

        /** Absent while the history syncs or when the profit can't be told; present 0 is a real zero. */
        public boolean hasEarnedTotal() {
            return hasFlag(flags, FLAG_4);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            halted = hasFlag(flags, FLAG_0);
            deposits_closed = hasFlag(flags, FLAG_1);
            apr = stream.readDouble(exception);
            staked = stream.readInt64(exception);
            available = stream.readInt64(exception);
            pending_ton = stream.readInt64(exception);
            round_closes_at = stream.readInt32(exception);
            if (hasFlag(flags, FLAG_2)) {
                daily_profit = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                monthly_profit = stream.readInt64(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                earned_total = stream.readInt64(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, halted);
            flags = setFlag(flags, FLAG_1, deposits_closed);
            stream.writeInt32(flags);
            stream.writeDouble(apr);
            stream.writeInt64(staked);
            stream.writeInt64(available);
            stream.writeInt64(pending_ton);
            stream.writeInt32(round_closes_at);
            if (hasFlag(flags, FLAG_2)) {
                stream.writeInt64(daily_profit);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeInt64(monthly_profit);
            }
            if (hasFlag(flags, FLAG_4)) {
                stream.writeInt64(earned_total);
            }
        }
    }

    /** The answer without the profit fields: older layers, and info cached before them. */
    public static class walletStakingInfo_layer237 extends walletStakingInfo {
        public static final int constructor = 0x77f36bf3;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            flags &= ~(FLAG_2 | FLAG_3 | FLAG_4);
            halted = hasFlag(flags, FLAG_0);
            deposits_closed = hasFlag(flags, FLAG_1);
            apr = stream.readDouble(exception);
            staked = stream.readInt64(exception);
            available = stream.readInt64(exception);
            pending_ton = stream.readInt64(exception);
            round_closes_at = stream.readInt32(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, halted);
            flags = setFlag(flags, FLAG_1, deposits_closed);
            flags &= ~(FLAG_2 | FLAG_3 | FLAG_4);
            stream.writeInt32(flags);
            stream.writeDouble(apr);
            stream.writeInt64(staked);
            stream.writeInt64(available);
            stream.writeInt64(pending_ton);
            stream.writeInt32(round_closes_at);
        }
    }
}
