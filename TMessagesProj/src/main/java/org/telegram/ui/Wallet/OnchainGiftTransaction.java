package org.telegram.ui.Wallet;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.text.TextUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.telegram.messenger.R;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.ui.Gifts.OnchainGiftSale;
import org.telegram.ui.Stars.StarsIntroActivity;

/**
 * An on-chain gift operation of the wallet's history (walletTransactionPeerOnchainGift, layer 234): Fragment
 * listings and Gram offers. Designs "OfferTransactions · Wallet · bold status" (the list row) and
 * "OfferTransaction_* · cover" (the gift sheet of the transaction).
 */
public final class OnchainGiftTransaction {

    public static final int KIND_BOUGHT = 0;
    public static final int KIND_SOLD = 1;
    public static final int KIND_OFFER_ACCEPTED = 2;
    public static final int KIND_LISTED = 3;
    public static final int KIND_DELISTED = 4;
    public static final int KIND_OFFER_SENT = 5;
    public static final int KIND_OFFER_CANCELLED = 6;
    public static final int KIND_OFFER_DECLINED = 7;
    public static final int KIND_OFFER_EXPIRED = 8;
    public static final int KIND_PRICE_CHANGED = 9;

    public final int kind;
    /** The row's icon and its background: green for what comes in or is exchanged, blue for what goes out. */
    public final int icon;
    public final boolean green;
    /** +1 or -1 item in the amount column, 0 when the amount is in Grams ({@link #grams}). */
    public final int item;
    /** Signed nanograms of the operation: what left (negative) or reached (positive) the wallet. */
    public final long grams;
    /** The price of the gift (0 when unknown), the platform's fee and the fine of an early withdrawal. */
    public final long price, serviceFee, fine;
    /** The price before a {@link #KIND_PRICE_CHANGED}, 0 otherwise. */
    public long oldPrice;
    public final int expiresAt;
    /** The fine is known (OfferCancel's fine present, possibly 0); absent means unknown. */
    public boolean fineKnown;
    /** The other side (buyer, seller, owner the offer went to), null when the server names none. */
    public final String counterparty;
    /** R.string label of {@link #counterparty} in the sheet. */
    public final int counterpartyLabel;

    private OnchainGiftTransaction(int kind, int icon, boolean green, int item, long grams, long price, long serviceFee, long fine,
                                   int expiresAt, String counterparty, int counterpartyLabel) {
        this.kind = kind;
        this.icon = icon;
        this.green = green;
        this.item = item;
        this.grams = grams;
        this.price = price;
        this.serviceFee = serviceFee;
        this.fine = fine;
        this.expiresAt = expiresAt;
        this.counterparty = TextUtils.isEmpty(counterparty) ? null : counterparty;
        this.counterpartyLabel = counterpartyLabel;
    }

    /** Null for a transaction that is not an on-chain gift operation. */
    public static OnchainGiftTransaction of(TL_wallet.walletTransaction t) {
        if (t == null || !(t.peer instanceof TL_wallet.walletTransactionPeerOnchainGift)) return null;
        final TL_wallet.WalletOnchainGiftAction action = ((TL_wallet.walletTransactionPeerOnchainGift) t.peer).action;
        final int swap = R.drawable.wallet_transaction_swap, in = R.drawable.wallet_transaction_in, out = R.drawable.wallet_transaction_out;
        if (action instanceof TL_wallet.walletOnchainGiftActionBuy) {
            // a lot bought: the buyer's wallet paid its price, the seller's got the price less the platform's fee
            final boolean sold = t.amount > 0 || t.amount == 0 && !t.incoming;
            long price = Math.abs(t.amount), serviceFee = 0;
            final int feeBps = sold && t.amount > 0 && t.nft != null && t.nft.gift instanceof TL_stars.TL_starGiftUnique ?
                OnchainGiftSale.feeBps((TL_stars.TL_starGiftUnique) t.nft.gift) : -1;
            if (feeBps > 0 && feeBps < 10_000) {
                // the record has what the seller received; the price the buyer paid is that before the fee
                price = new BigDecimal(t.amount).multiply(BigDecimal.valueOf(10_000)).divide(BigDecimal.valueOf(10_000 - feeBps), 0, RoundingMode.HALF_UP).longValue();
                serviceFee = price - t.amount;
            }
            // the seller's amount column shows the Grams received, not "-1 item" (unlike the designs): what the
            // sale brought is what the seller looks for; without an amount the row falls back to the item
            return new OnchainGiftTransaction(sold ? KIND_SOLD : KIND_BOUGHT, swap, true, sold ? (t.amount > 0 ? 0 : -1) : +1, t.amount,
                price, serviceFee, 0, 0, null, sold ? R.string.GiftOnchainRowBuyer : R.string.GiftOnchainRowSeller);
        } else if (action instanceof TL_wallet.walletOnchainGiftActionChangePrice) {
            // without an old price it is the listing itself: the gift leaves for the sale contract
            final TL_wallet.walletOnchainGiftActionChangePrice a = (TL_wallet.walletOnchainGiftActionChangePrice) action;
            if (!a.hasOldPrice()) {
                return new OnchainGiftTransaction(KIND_LISTED, out, false, -1, t.amount, a.new_price, 0, 0, 0, null, 0);
            }
            final OnchainGiftTransaction o = new OnchainGiftTransaction(KIND_PRICE_CHANGED, R.drawable.wallet_transaction_reprice, true, 0, t.amount, a.new_price, 0, 0, 0, null, 0);
            o.oldPrice = a.old_price;
            return o;
        } else if (action instanceof TL_wallet.walletOnchainGiftActionDelist) {
            return new OnchainGiftTransaction(KIND_DELISTED, in, true, +1, t.amount, 0, 0, 0, 0, null, 0);
        } else if (action instanceof TL_wallet.walletOnchainGiftActionOfferCreate) {
            final TL_wallet.walletOnchainGiftActionOfferCreate a = (TL_wallet.walletOnchainGiftActionOfferCreate) action;
            final long sent = t.amount != 0 ? -Math.abs(t.amount) : -a.amount;
            return new OnchainGiftTransaction(KIND_OFFER_SENT, out, false, 0, sent, a.price, a.service_fee, 0, a.expires_at,
                a.counterparty_address, R.string.WalletRecipient);
        } else if (action instanceof TL_wallet.walletOnchainGiftActionOfferAccept) {
            final TL_wallet.walletOnchainGiftActionOfferAccept a = (TL_wallet.walletOnchainGiftActionOfferAccept) action;
            // price excludes the platform's fee, which the buyer paid on top. The buyer's record moves nothing
            // (amount 0, the funds left at OfferCreate), so its sheet shows what the gift cost: price + fee.
            // The seller's record is +price.
            return a.buyer ?
                new OnchainGiftTransaction(KIND_BOUGHT, swap, true, +1, t.amount != 0 ? -Math.abs(t.amount) : -(a.price + a.service_fee), a.price, a.service_fee, 0, 0,
                    a.counterparty_address, R.string.GiftOnchainRowSeller) :
                new OnchainGiftTransaction(KIND_OFFER_ACCEPTED, swap, true, 0, t.amount != 0 ? Math.abs(t.amount) : a.price, a.price, a.service_fee, 0, 0,
                    a.counterparty_address, R.string.GiftOnchainRowBuyer);
        } else if (action instanceof TL_wallet.walletOnchainGiftActionOfferCancel) {
            final TL_wallet.walletOnchainGiftActionOfferCancel a = (TL_wallet.walletOnchainGiftActionOfferCancel) action;
            final OnchainGiftTransaction o = refund(KIND_OFFER_CANCELLED, t, a.refund_amount, a.price, a.fine, a.counterparty_address);
            o.fineKnown = (a.flags & org.telegram.tgnet.TLObject.FLAG_2) != 0;
            return o;
        } else if (action instanceof TL_wallet.walletOnchainGiftActionOfferDecline) {
            final TL_wallet.walletOnchainGiftActionOfferDecline a = (TL_wallet.walletOnchainGiftActionOfferDecline) action;
            return refund(KIND_OFFER_DECLINED, t, a.refund_amount, a.price, 0, a.counterparty_address);
        } else if (action instanceof TL_wallet.walletOnchainGiftActionOfferExpire) {
            final TL_wallet.walletOnchainGiftActionOfferExpire a = (TL_wallet.walletOnchainGiftActionOfferExpire) action;
            return refund(KIND_OFFER_EXPIRED, t, a.refund_amount, a.price, 0, a.counterparty_address);
        }
        return null;
    }

    private static OnchainGiftTransaction refund(int kind, TL_wallet.walletTransaction t, long refund, long price, long fine, String counterparty) {
        return new OnchainGiftTransaction(kind, R.drawable.wallet_transaction_in, true, 0, t.amount != 0 ? Math.abs(t.amount) : refund,
            price, 0, fine, 0, counterparty, R.string.WalletRecipient);
    }

    /** The other side of an offer, for the address formatter and the row's title (walletTransactionPeerOnchainGift has none). */
    public static String counterpartyOf(TL_wallet.WalletOnchainGiftAction action) {
        if (action instanceof TL_wallet.walletOnchainGiftActionOfferCreate) return ((TL_wallet.walletOnchainGiftActionOfferCreate) action).counterparty_address;
        if (action instanceof TL_wallet.walletOnchainGiftActionOfferAccept) return ((TL_wallet.walletOnchainGiftActionOfferAccept) action).counterparty_address;
        if (action instanceof TL_wallet.walletOnchainGiftActionOfferCancel) return ((TL_wallet.walletOnchainGiftActionOfferCancel) action).counterparty_address;
        if (action instanceof TL_wallet.walletOnchainGiftActionOfferDecline) return ((TL_wallet.walletOnchainGiftActionOfferDecline) action).counterparty_address;
        if (action instanceof TL_wallet.walletOnchainGiftActionOfferExpire) return ((TL_wallet.walletOnchainGiftActionOfferExpire) action).counterparty_address;
        return null;
    }

    /** The row's bold status under the gift's name: "Bought for ◇ 708", "Offer sent". */
    public CharSequence listStatus() {
        switch (kind) {
            case KIND_BOUGHT:          return withGrams(R.string.WalletOnchainGiftBoughtFor, price != 0 ? price : Math.abs(grams));
            case KIND_SOLD:            return withGrams(R.string.WalletOnchainGiftSoldFor, grams != 0 ? Math.abs(grams) : price);
            case KIND_OFFER_ACCEPTED:  return withGrams(R.string.WalletOnchainGiftOfferAcceptedFor, Math.abs(grams));
            case KIND_LISTED:          return price != 0 ? withGrams(R.string.WalletOnchainGiftPutOnSaleFor, price) : getString(R.string.WalletOnchainGiftPutOnSale);
            case KIND_DELISTED:        return getString(R.string.WalletOnchainGiftRemovedFromSale);
            case KIND_PRICE_CHANGED:   return withGrams(R.string.WalletOnchainGiftRepriced, price);
            case KIND_OFFER_SENT:      return getString(R.string.WalletOnchainGiftOfferSent);
            case KIND_OFFER_CANCELLED: return getString(R.string.WalletOnchainGiftOfferCancelled);
            case KIND_OFFER_DECLINED:  return getString(R.string.WalletOnchainGiftOfferDeclined);
            case KIND_OFFER_EXPIRED:   return getString(R.string.WalletOnchainGiftOfferExpired);
        }
        return "";
    }

    /** The pill under the gift's name in the sheet: "Purchased", "Offer accepted". */
    public String sheetStatus() {
        switch (kind) {
            case KIND_BOUGHT:          return getString(R.string.WalletOnchainGiftStatusPurchased);
            case KIND_SOLD:            return getString(R.string.WalletOnchainGiftStatusSold);
            case KIND_OFFER_ACCEPTED:  return getString(R.string.WalletOnchainGiftStatusOfferAccepted);
            case KIND_LISTED:          return getString(R.string.WalletOnchainGiftStatusPutOnSale);
            case KIND_DELISTED:        return getString(R.string.WalletOnchainGiftStatusRemovedFromSale);
            case KIND_PRICE_CHANGED:   return getString(R.string.WalletOnchainGiftStatusPriceChanged);
            case KIND_OFFER_SENT:      return getString(R.string.WalletOnchainGiftOfferSent);
            case KIND_OFFER_CANCELLED: return getString(R.string.WalletOnchainGiftOfferCancelled);
            case KIND_OFFER_DECLINED:  return getString(R.string.WalletOnchainGiftOfferDeclined);
            case KIND_OFFER_EXPIRED:   return getString(R.string.WalletOnchainGiftOfferExpired);
        }
        return "";
    }

    private static CharSequence withGrams(int resId, long nano) {
        return StarsIntroActivity.replaceStarsWithPlain(true, formatString(resId, "⭐️ " + GramWallet.formatGrams(nano)), .7f);
    }
}
