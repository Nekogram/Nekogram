package org.telegram.ui.Gifts;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.AppGlobalConfig;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.BillingController;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LoadingSpan;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.Stars.StarsIntroActivity;
import org.telegram.ui.Wallet.GramWallet;
import org.telegram.ui.TON.GramEarningsWithdraw;
import org.telegram.ui.Wallet.WalletActivity;

/**
 * On-chain Fragment listings of unique gifts (layer 234): buying a lot, listing a gift from the wallet, changing a
 * fixed sale's price and cancelling the listing. The server prepares the transaction (a legacy listing's
 * payments.starGiftOnchainSalePayload or a fixed price sale's payments.starGiftOnchainFixedSalePayload), the built-in
 * wallet signs it and sends it with wallet.sendTransfer.
 */
public class OnchainGiftSale {

    /** Left in the wallet for the network fee when Gram Earnings are moved there to buy a lot. */
    private static final long EARNINGS_FEE_RESERVE = 100_000_000L;

    /**
     * Whether the gift goes through the on-chain market methods (layer 234: listing, price change, cancel and buying
     * via payments.*StarGiftOnchain*), not the old ones (payments.updateStarGiftPrice): {@code onchain_sale}, whether
     * the gift is minted or not. fixed_sale implies it; fixed_sale alone is still accepted as the test server sent it
     * before that semantics.
     */
    public static boolean usesOnchainMarket(TL_stars.StarGift gift) {
        return gift instanceof TL_stars.TL_starGiftUnique && (((TL_stars.TL_starGiftUnique) gift).onchain_sale || ((TL_stars.TL_starGiftUnique) gift).fixed_sale);
    }

    /**
     * An on-chain lot: a gift of the on-chain market ({@link #usesOnchainMarket}) that is on sale. A fixed_sale one is
     * repriced in place, a legacy Fragment listing is cancelled and listed again.
     */
    public static boolean isOnchainLot(TL_stars.StarGift gift) {
        return usesOnchainMarket(gift) && gift.resell_amount != null && !gift.resell_amount.isEmpty();
    }

    /**
     * The price of an on-chain lot in nanograms: resell_amount, what the buyer pays (the price the seller set). The
     * platform's fee comes out of it ({@link #sellerAmount}); the prepared transaction adds the contract's gas.
     */
    public static long price(TL_stars.StarGift gift) {
        return gift == null ? 0 : gift.getResellAmount(AmountUtils.Currency.TON).asNano();
    }

    /** The platform's fee of a sale of this gift in basis points (starGiftUnique.fee_bps), -1 when it didn't come. */
    public static int feeBps(TL_stars.TL_starGiftUnique gift) {
        return gift != null && (gift.flags & org.telegram.tgnet.TLObject.FLAG_20) != 0 && gift.fee_bps >= 0 ? gift.fee_bps : -1;
    }

    /** The platform's fee of {@code price} nanograms at {@code feeBps} (1 bps = 0.01%), without overflow. */
    public static long platformFee(long price, int feeBps) {
        if (price <= 0 || feeBps <= 0) return 0;
        return price / 10_000L * feeBps + price % 10_000L * feeBps / 10_000L;
    }

    /** What the seller gets of {@code price}: the price less the platform's fee. */
    public static long sellerAmount(long price, int feeBps) {
        return price - platformFee(price, feeBps);
    }

    /** "2%", "2.5%": a fee in basis points as a percentage. */
    public static String feePercent(int feeBps) {
        return new java.math.BigDecimal(feeBps).movePointLeft(2).stripTrailingZeros().toPlainString() + "%";
    }

    /** The table rows of a price the seller sets: the platform's fee with its share and what the seller receives. */
    static void addSellerRows(OnchainGiftConfirmSheet sheet, long price, int feeBps, Theme.ResourcesProvider resourcesProvider) {
        if (feeBps < 0) return;
        if (feeBps > 0) {
            sheet.tableView.addRow(getString(R.string.GiftOnchainOfferRowPlatformFee), TextUtils.concat(gramPlain(platformFee(price, feeBps)), " ",
                org.telegram.ui.Components.ButtonSpan.make(feePercent(feeBps), null, resourcesProvider)));
        }
        sheet.tableView.addRow(getString(R.string.GiftOnchainRowYouReceive), gramPlain(sellerAmount(price, feeBps)));
    }

    /**
     * Buys an on-chain lot ({@link #isOnchainLot}). For oneself ({@code recipientId} 0 or the own id) the NFT lands in
     * the buyer's wallet and shows on the profile; as a gift (the market opened from "Send a Gift") buyStarGiftOnchain
     * gets the recipient's peer, which decides the address the NFT goes to.
     *
     * @param caption  the gift's caption on the recipient's card, null for none
     * @param showName the sender's name shown publicly in the gift's details (else name_hidden)
     * @param onSent   the server took the signed purchase (not through on chain yet): the confirmation sheet has closed
     * @param onBought the purchase went through
     */
    public static void buy(Context context, int currentAccount, TL_stars.TL_starGiftUnique gift, long recipientId, TLRPC.TL_textWithEntities caption, boolean showName,
                           Theme.ResourcesProvider resourcesProvider, Utilities.Callback<Boolean> setLoading, BulletinFactory bulletins, Runnable onSent, Runnable onBought) {
        if (gift == null || TextUtils.isEmpty(gift.slug)) return;
        final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        final long toId = recipientId != 0 && recipientId != selfId ? recipientId : 0;
        final TLRPC.InputPeer peer = toId != 0 ? MessagesController.getInstance(currentAccount).getInputPeer(toId) : null;
        if (toId != 0 && peer == null) return;
        // the lot's price: what the server checks expected_amount against and what the buyer pays (the contract's gas
        // comes on top in the prepared messages)
        final long expectedAmount = price(gift);
        final long walletBalance = GramWallet.getInstance(currentAccount).getBalance();
        if (walletBalance < expectedAmount && GramEarningsWithdraw.isAvailable(currentAccount)) {
            // The wallet alone is short: Gram Earnings may cover the rest ("Use Gram Earnings?")
            if (setLoading != null) setLoading.run(true);
            GramEarningsWithdraw.loadForPurchase(currentAccount, (earnings, err) -> {
                if (setLoading != null) setLoading.run(false);
                if (earnings > 0 && walletBalance + earnings >= expectedAmount + EARNINGS_FEE_RESERVE) {
                    GramEarningsWithdraw.showUseForPurchase(context, currentAccount, earnings, expectedAmount, resourcesProvider, setLoading,
                        () -> buy(context, currentAccount, gift, recipientId, caption, showName, resourcesProvider, setLoading, bulletins, onSent, onBought));
                } else {
                    OnchainGiftConfirmSheet.checkBalance(context, currentAccount, resourcesProvider, bulletins, expectedAmount, R.string.GiftOnchainNotEnoughToBuy);
                }
            });
            return;
        }
        if (!OnchainGiftConfirmSheet.checkBalance(context, currentAccount, resourcesProvider, bulletins, expectedAmount, R.string.GiftOnchainNotEnoughToBuy)) {
            return;
        }
        final TL_stars.buyStarGiftOnchain req = new TL_stars.buyStarGiftOnchain();
        req.slug = gift.slug;
        req.expected_amount = expectedAmount;
        req.peer = peer;
        req.message = caption;
        req.show_name = showName;
        final String name = giftName(gift);
        prepare(context, currentAccount, req, gift.fixed_sale, resourcesProvider, setLoading, bulletins, (message, fixed) -> {
            // a legacy lot's message carries exactly the price; a fixed sale's messages carry the price and the
            // contract's gas (its price is checked by the server against expected_amount)
            if (!fixed && message.amount != expectedAmount) {
                showAlert(context, resourcesProvider, getString(byKind(fixed, R.string.GiftOnchainErrorPriceChanged, R.string.GiftOnchainErrorPriceChangedFixed, R.string.GiftOnchainErrorPriceChangedFixed)), fixed);
                return;
            }
            // the wallet's history shows the purchase while it is being sent, not a transfer to the sale contract
            message.withPending(new TL_wallet.walletOnchainGiftActionBuy(), gift);
            final OnchainGiftConfirmSheet sheet = new OnchainGiftConfirmSheet(context, currentAccount, gift, resourcesProvider);
            // the exact price, as in the Price row under it (gramText would round it); the gas the contract takes
            // on top has a row of its own
            sheet.setTexts(getString(R.string.GiftOnchainBuyConfirmTitle), AndroidUtilities.replaceTags(formatString(fixed ? R.string.GiftOnchainBuyConfirmTextFixed : R.string.GiftOnchainBuyConfirmText, name,
                formatString(R.string.GiftOnchainGramAmount, AmountUtils.Amount.fromNano(expectedAmount, AmountUtils.Currency.TON).asFormatString()))));
            sheet.tableView.addRow(getString(R.string.GiftOnchainRowPrice), gramWithUsd(expectedAmount));
            if (message.amount > expectedAmount) {
                sheet.tableView.addRow(getString(R.string.GiftOnchainRowContractFee), gramPlain(message.amount - expectedAmount));
            }
            if (toId != 0) {
                sheet.tableView.addRow(getString(R.string.WalletRecipient), DialogObject.getName(currentAccount, toId));
                // the caption the recipient's card will carry
                if (caption != null && !TextUtils.isEmpty(caption.text)) {
                    final CharSequence text = new SpannableStringBuilder(caption.text);
                    org.telegram.messenger.MessageObject.addEntitiesToText(text, caption.entities, false, false, false, false);
                    sheet.tableView.addRow(getString(R.string.Message), org.telegram.messenger.Emoji.replaceEmoji(text, null, false));
                }
            } else {
                sheet.tableView.addRow(getString(R.string.GiftOnchainRowYouReceive), name);
            }
            addAttributeRows(sheet, gift);
            sheet.setConfirmText(getString(R.string.GiftOnchainBuyConfirmButton))
                .setNotEnoughText(R.string.GiftOnchainNotEnoughToBuy)
                .setMessage(message)
                .setCallbacks(() -> {
                    if (onSent != null) onSent.run();
                    // a gift for someone goes to their address, not to this wallet
                    showGlobalBulletin(gift, toId != 0 ?
                        formatString(R.string.GiftOnchainBuySentTo, name, DialogObject.getShortName(currentAccount, toId)) :
                        formatString(R.string.GiftOnchainBuySent, name));
                }, success -> {
                    if (!success) {
                        showGlobalBulletin(gift, formatString(R.string.GiftOnchainFailed, name));
                        return;
                    }
                    if (onBought != null) onBought.run();
                    // the seller's profile, when the lot was opened from it, and any other loaded list with this gift
                    StarsController.getInstance(currentAccount).invalidateProfileGiftsWith(gift.slug);
                    if (toId != 0) {
                        // a gift: the NFT goes to the recipient's address, not to this wallet
                        StarsController.getInstance(currentAccount).invalidateProfileGifts(toId);
                        showGlobalBulletin(gift, formatString(R.string.GiftOnchainBoughtTo, name, DialogObject.getShortName(currentAccount, toId)));
                    } else {
                        StarsController.getInstance(currentAccount).invalidateProfileGifts(selfId);
                        GramWallet.getInstance(currentAccount).onCollectibleReceived(gift.gift_address);
                        showGlobalBulletin(gift, formatString(R.string.GiftOnchainBought, name));
                    }
                }, error -> showError(context, currentAccount, resourcesProvider, sheet.getBulletinFactory(), error, fixed))
                .show();
        });
    }

    /**
     * Lists a gift that is in the user's wallet for {@code amount} nanograms. The server picks the contract: a
     * standalone fixed price sale (its sale contract's deploy and the NFT transfer in one wallet message) or a legacy
     * Fragment listing; the confirmation is worded for what it prepared. The lot is active once the sale contract
     * confirms it owns the NFT.
     */
    public static void list(Context context, int currentAccount, TL_stars.TL_starGiftUnique gift, long amount, Theme.ResourcesProvider resourcesProvider,
                            Utilities.Callback<Boolean> setLoading, BulletinFactory bulletins, Runnable onSent) {
        if (gift == null || TextUtils.isEmpty(gift.slug)) return;
        final TL_stars.updateStarGiftOnchainPrice req = new TL_stars.updateStarGiftOnchainPrice();
        req.slug = gift.slug;
        req.amount = amount;
        final String name = giftName(gift);
        // the kind for an error's wording, as far as the gift tells it before the server answers
        prepare(context, currentAccount, req, gift.onchain_sale ? (Boolean) gift.fixed_sale : null, resourcesProvider, setLoading, bulletins, (message, fixed) -> {
            // the wallet's pending row: "put on sale" is a price change without an old price
            final TL_wallet.walletOnchainGiftActionChangePrice listing = new TL_wallet.walletOnchainGiftActionChangePrice();
            listing.new_price = amount;
            message.withPending(listing, gift);
            final OnchainGiftConfirmSheet sheet = new OnchainGiftConfirmSheet(context, currentAccount, gift, resourcesProvider);
            sheet.setTexts(getString(fixed ? R.string.GiftOnchainSellFixed : R.string.GiftOnchainSellTitle),
                AndroidUtilities.replaceTags(formatString(fixed ? R.string.GiftOnchainSellFixedConfirmText : R.string.GiftOnchainSellConfirmText, name, gramText(amount))));
            sheet.tableView.addRow(getString(R.string.GiftOnchainRowPrice), gramWithUsd(amount));
            addSellerRows(sheet, amount, feeBps(gift), resourcesProvider);
            sheet.tableView.addRow(getString(R.string.GiftOnchainRowContractFee), gramPlain(message.amount));
            addAttributeRows(sheet, gift);
            sheet.setNote(getString(fixed ? R.string.GiftOnchainSellNoteFixed : R.string.GiftOnchainSellHint))
                .setConfirmText(getString(R.string.GiftOnchainSellButton))
                .setNotEnoughText(R.string.GiftOnchainNotEnoughForFee)
                .setMessage(message)
                .setCallbacks(() -> {
                    if (onSent != null) onSent.run();
                    // a fixed price sale is not on Fragment
                    showGlobalBulletin(gift, formatString(fixed ? R.string.GiftOnchainSellSentFixed : R.string.GiftOnchainSellSent, name));
                    syncGiftState(currentAccount, gift.slug, true, amount);
                }, success -> showGlobalBulletin(gift, formatString(!success ? R.string.GiftOnchainFailed : fixed ? R.string.GiftOnchainListedFixed : R.string.GiftOnchainListed, name)),
                    error -> showError(context, currentAccount, resourcesProvider, sheet.getBulletinFactory(), error, fixed))
                .show();
        });
    }

    /**
     * Changes the price of an active fixed price sale in place (one message to the sale contract). A legacy listing
     * can't be repriced: it is cancelled and listed again.
     */
    public static void changePrice(Context context, int currentAccount, TL_stars.TL_starGiftUnique gift, long amount, Theme.ResourcesProvider resourcesProvider,
                                   Utilities.Callback<Boolean> setLoading, BulletinFactory bulletins, Runnable onSent) {
        if (gift == null || TextUtils.isEmpty(gift.slug)) return;
        final TL_stars.updateStarGiftOnchainPrice req = new TL_stars.updateStarGiftOnchainPrice();
        req.slug = gift.slug;
        req.amount = amount;
        final String name = giftName(gift);
        // only a fixed price sale is repriced in place
        prepare(context, currentAccount, req, true, resourcesProvider, setLoading, bulletins, (message, fixed) -> {
            // the wallet's pending row: the price change from the lot's current base price (the flag marks old_price
            // as present; without a known one the row reads as a listing)
            final TL_wallet.walletOnchainGiftActionChangePrice reprice = new TL_wallet.walletOnchainGiftActionChangePrice();
            final long oldPrice = gift.getResellAmount(AmountUtils.Currency.TON).asNano();
            if (oldPrice > 0) {
                reprice.flags |= org.telegram.tgnet.TLObject.FLAG_0;
                reprice.old_price = oldPrice;
            }
            reprice.new_price = amount;
            message.withPending(reprice, gift);
            final OnchainGiftConfirmSheet sheet = new OnchainGiftConfirmSheet(context, currentAccount, gift, resourcesProvider);
            sheet.setTexts(getString(R.string.Gift2ChangePrice), AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainChangePriceConfirmText, name, gramText(amount))));
            sheet.tableView.addRow(getString(R.string.GiftOnchainRowPrice), gramWithUsd(amount));
            addSellerRows(sheet, amount, feeBps(gift), resourcesProvider);
            sheet.tableView.addRow(getString(R.string.GiftOnchainRowContractFee), gramPlain(message.amount));
            sheet.setConfirmText(getString(R.string.Gift2ChangePrice))
                .setNotEnoughText(R.string.GiftOnchainNotEnoughForFee)
                .setMessage(message)
                .setCallbacks(() -> {
                    if (onSent != null) onSent.run();
                    showGlobalBulletin(gift, formatString(R.string.GiftOnchainChangePriceSent, name));
                    syncGiftState(currentAccount, gift.slug, true, amount);
                }, success -> showGlobalBulletin(gift, success ? formatString(R.string.GiftOnchainPriceChanged, name, gramText(amount)) : formatString(R.string.GiftOnchainFailed, name)),
                    error -> showError(context, currentAccount, resourcesProvider, sheet.getBulletinFactory(), error, fixed))
                .show();
        });
    }

    /** Cancels an active on-chain listing; the NFT stays in the wallet. */
    public static void cancel(Context context, int currentAccount, TL_stars.TL_starGiftUnique gift, Theme.ResourcesProvider resourcesProvider,
                              Utilities.Callback<Boolean> setLoading, BulletinFactory bulletins, Runnable onSent) {
        if (gift == null || TextUtils.isEmpty(gift.slug)) return;
        final TL_stars.cancelStarGiftOnchainSale req = new TL_stars.cancelStarGiftOnchainSale();
        req.slug = gift.slug;
        final String name = giftName(gift);
        prepare(context, currentAccount, req, gift.fixed_sale, resourcesProvider, setLoading, bulletins, (message, fixed) -> {
            // the wallet's pending row: the gift taken off sale
            message.withPending(new TL_wallet.walletOnchainGiftActionDelist(), gift);
            final OnchainGiftConfirmSheet sheet = new OnchainGiftConfirmSheet(context, currentAccount, gift, resourcesProvider);
            sheet.setTexts(formatString(R.string.Gift2UnlistTitle, name), getString(fixed ? R.string.GiftOnchainUnlistConfirmTextFixed : R.string.GiftOnchainUnlistConfirmText));
            sheet.tableView.addRow(getString(R.string.GiftOnchainRowContractFee), gramPlain(message.amount));
            sheet.setConfirmText(getString(R.string.Gift2ActionUnlist))
                .setNotEnoughText(R.string.GiftOnchainNotEnoughForFee)
                .setMessage(message)
                .setCallbacks(() -> {
                    if (onSent != null) onSent.run();
                    showGlobalBulletin(gift, formatString(R.string.GiftOnchainUnlistSent, name));
                    syncGiftState(currentAccount, gift.slug, false, 0);
                }, success -> showGlobalBulletin(gift, formatString(success ? R.string.GiftOnchainUnlisted : R.string.GiftOnchainFailed, name)),
                    error -> showError(context, currentAccount, resourcesProvider, sheet.getBulletinFactory(), error, fixed))
                .show();
        });
    }

    /**
     * Pauses between polls of the gift after a listing change. The wallet's message goes to the NFT, the NFT moves to
     * (or back from) the sale contract, and only then does the server index it: the transaction completing is not
     * the moment the server knows, so the cached copies are replaced once getUniqueStarGift agrees.
     */
    private static final int[] SYNC_DELAYS_MS = { 3_000, 3_000, 4_000, 5_000, 10_000, 15_000, 30_000, 60_000 };

    /**
     * Polls the gift until it is an on-chain lot ({@link #isOnchainLot}) or not, as {@code onSale} says, and, when
     * {@code price} isn't 0, sells for that base price; then puts it into the wallet's and the profile's lists.
     */
    public static void syncGiftState(int currentAccount, String slug, boolean onSale, long price) {
        if (TextUtils.isEmpty(slug)) return;
        syncGiftState(currentAccount, slug, onSale, price, 0);
    }

    private static void syncGiftState(int currentAccount, String slug, boolean onSale, long price, int attempt) {
        AndroidUtilities.runOnUIThread(() -> {
            final TL_stars.getUniqueStarGift req = new TL_stars.getUniqueStarGift();
            req.slug = slug;
            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                TL_stars.TL_starGiftUnique fresh = null;
                if (res instanceof TL_stars.TL_payments_uniqueStarGift) {
                    final TL_stars.TL_payments_uniqueStarGift r = (TL_stars.TL_payments_uniqueStarGift) res;
                    MessagesController.getInstance(currentAccount).putUsers(r.users, false);
                    MessagesController.getInstance(currentAccount).putChats(r.chats, false);
                    if (r.gift instanceof TL_stars.TL_starGiftUnique) {
                        fresh = (TL_stars.TL_starGiftUnique) r.gift;
                    }
                }
                final boolean settled = fresh != null && isOnchainLot(fresh) == onSale
                    && (!onSale || price == 0 || fresh.getResellAmount(AmountUtils.Currency.TON).asNano() == price);
                if (!settled && attempt + 1 < SYNC_DELAYS_MS.length) {
                    syncGiftState(currentAccount, slug, onSale, price, attempt + 1);
                    return;
                }
                if (fresh != null) {
                    GramWallet.getInstance(currentAccount).getCollectibles().replaceGift(fresh);
                    StarsController.getInstance(currentAccount).replaceUniqueGiftLocally(fresh);
                    // an open resale catalog of this gift: the lot's cell gets the new price, or leaves once unlisted
                    ResaleGiftsFragment.onLotSynced(currentAccount, fresh);
                }
            }));
        }, SYNC_DELAYS_MS[attempt]);
    }

    /** Pauses between polls of a gift that is moving between Telegram and the wallet: about twelve minutes in all. */
    private static final int[] OWNER_SYNC_DELAYS_MS = { 5_000, 10_000, 15_000, 30_000, 60_000, 120_000, 180_000, 300_000 };

    /**
     * A gift was moved to the built-in wallet ({@code toWallet}) or from it to the own profile. The server learns it
     * only when the transfer is indexed, minutes later at times (a gift on its way to the wallet carries an intermediary
     * wallet as its owner meanwhile), while the profile's list is reloaded once, right away, and may get the old copy.
     * Polls the gift until its owner is the wallet (or Telegram), then replaces the cached copies and reloads the list.
     */
    public static void syncGiftOwner(int currentAccount, String slug, boolean toWallet) {
        if (TextUtils.isEmpty(slug)) return;
        syncGiftOwner(currentAccount, slug, toWallet, 0);
    }

    private static void syncGiftOwner(int currentAccount, String slug, boolean toWallet, int attempt) {
        AndroidUtilities.runOnUIThread(() -> {
            final TL_stars.getUniqueStarGift req = new TL_stars.getUniqueStarGift();
            req.slug = slug;
            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                TL_stars.TL_starGiftUnique fresh = null;
                if (res instanceof TL_stars.TL_payments_uniqueStarGift) {
                    final TL_stars.TL_payments_uniqueStarGift r = (TL_stars.TL_payments_uniqueStarGift) res;
                    MessagesController.getInstance(currentAccount).putUsers(r.users, false);
                    MessagesController.getInstance(currentAccount).putChats(r.chats, false);
                    if (r.gift instanceof TL_stars.TL_starGiftUnique) {
                        fresh = (TL_stars.TL_starGiftUnique) r.gift;
                    }
                }
                final boolean settled = fresh != null && (toWallet ?
                    GramWallet.addressEquals(fresh.owner_address, GramWallet.getInstance(currentAccount).getAddress()) :
                    TextUtils.isEmpty(fresh.owner_address));
                if (!settled) {
                    if (attempt + 1 < OWNER_SYNC_DELAYS_MS.length) {
                        syncGiftOwner(currentAccount, slug, toWallet, attempt + 1);
                    }
                    return;
                }
                if (toWallet) {
                    GramWallet.getInstance(currentAccount).getCollectibles().replaceGift(fresh);
                }
                StarsController.getInstance(currentAccount).replaceUniqueGiftLocally(fresh);
                StarsController.getInstance(currentAccount).invalidateProfileGifts(UserConfig.getInstance(currentAccount).getClientUserId());
            }));
        }, OWNER_SYNC_DELAYS_MS[attempt]);
    }

    /** Model / Symbol / Backdrop rows with rarity, like the gift sheet. */
    public static void addAttributeRows(OnchainGiftConfirmSheet sheet, TL_stars.StarGift gift) {
        final TL_stars.starGiftAttributeModel model = StarsController.findAttribute(gift.attributes, TL_stars.starGiftAttributeModel.class);
        final TL_stars.starGiftAttributePattern pattern = StarsController.findAttribute(gift.attributes, TL_stars.starGiftAttributePattern.class);
        final TL_stars.starGiftAttributeBackdrop backdrop = StarsController.findAttribute(gift.attributes, TL_stars.starGiftAttributeBackdrop.class);
        addAttributeRow(sheet, getString(R.string.Gift2AttributeModel), model);
        addAttributeRow(sheet, getString(R.string.Gift2AttributeSymbol), pattern);
        addAttributeRow(sheet, getString(R.string.Gift2AttributeBackdrop), backdrop);
    }

    // Same rarity pill (permille or tier, with its color) as the gift sheet's attribute rows.
    private static void addAttributeRow(OnchainGiftConfirmSheet sheet, CharSequence title, TL_stars.StarGiftAttribute attribute) {
        if (attribute == null) return;
        final Integer[] color = new Integer[1];
        final CharSequence rarity = org.telegram.ui.Stars.StarGiftSheet.getRarityName(attribute.rarity, color);
        sheet.tableView.addRow(title, attribute.name, TextUtils.isEmpty(rarity) ? null : rarity, null, color[0]);
    }

    /** "**708 Gram**" for texts. */
    public static String gramText(long nano) {
        // The offer/sale designs write "708 Gram", "0.5 Gram" (not the wallet's plural "Grams").
        return LocaleController.formatString(R.string.GiftOnchainGramAmount, GramWallet.formatGrams(nano));
    }

    /** Gram icon + amount, for table rows. */
    public static CharSequence gramPlain(long nano) {
        return StarsIntroActivity.replaceStarsWithPlain(true, "⭐️ " + AmountUtils.Amount.fromNano(nano, AmountUtils.Currency.TON).asFormatString(), .8f);
    }

    /** Gram icon + the amount struck through: a price that no longer holds. */
    public static CharSequence gramStruck(long nano) {
        final SpannableStringBuilder sb = new SpannableStringBuilder(gramPlain(nano));
        sb.setSpan(new android.text.style.StrikethroughSpan(), TextUtils.indexOf(sb, ' ') + 1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    /** Gram icon + amount + "(~$778.80)". */
    public static CharSequence gramWithUsd(long nano) {
        final SpannableStringBuilder sb = new SpannableStringBuilder(gramPlain(nano));
        final String usd = usd(nano);
        if (usd != null) sb.append(" (~").append(usd).append(")");
        return sb;
    }

    /** "$778.80" or null when the rate is unknown. */
    public static String usd(long nano) {
        final double usd = AmountUtils.Amount.fromNano(nano, AmountUtils.Currency.TON).convertToUsd();
        if (usd <= 0) return null;
        return BillingController.getInstance().formatCurrency((long) (usd * 100), "USD", 2);
    }

    /**
     * Asks the server to prepare an on-chain sale operation. whenPrepared gets what the wallet signs (its amount is
     * the total it sends) and whether it is a fixed price sale: payments.starGiftOnchainFixedSalePayload with its
     * messages signed in one wallet message, gasless_messages as their relayer alternative.
     */
    /** {@code kind}: the sale's kind as far as known before the server answers (true fixed price, false Fragment, null unknown), for the error texts. */
    private static void prepare(Context context, int currentAccount, TLMethod<TL_stars.StarGiftOnchainSalePayload> req, Boolean kind, Theme.ResourcesProvider resourcesProvider,
                                Utilities.Callback<Boolean> setLoading, BulletinFactory bulletins, Utilities.Callback2<GramWallet.PreparedMessage, Boolean> whenPrepared) {
        if (setLoading != null) setLoading.run(true);
        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (response, error) -> {
            if (setLoading != null) setLoading.run(false);
            GramWallet.PreparedMessage message = null;
            final boolean fixed = response instanceof TL_stars.TL_payments_starGiftOnchainFixedSalePayload;
            try {
                if (fixed) {
                    final TL_stars.TL_payments_starGiftOnchainFixedSalePayload payload = (TL_stars.TL_payments_starGiftOnchainFixedSalePayload) response;
                    if (payload.messages != null && !payload.messages.isEmpty()) {
                        message = GramWallet.PreparedMessage.of(payload);
                    }
                } else if (response instanceof TL_stars.TL_payments_starGiftOnchainSalePayload) {
                    final TL_stars.TL_payments_starGiftOnchainSalePayload payload = (TL_stars.TL_payments_starGiftOnchainSalePayload) response;
                    if (!TextUtils.isEmpty(payload.nft_address)) {
                        message = GramWallet.PreparedMessage.of(payload);
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
                showError(context, currentAccount, resourcesProvider, bulletins, GramWallet.ERROR_UNSUPPORTED_SEND_MODE, fixed);
                return;
            }
            if (message == null) {
                showError(context, currentAccount, resourcesProvider, bulletins, error, kind);
                return;
            }
            if (!message.isSignable()) {
                showError(context, currentAccount, resourcesProvider, bulletins, GramWallet.ERROR_UNSUPPORTED_SEND_MODE, fixed);
                return;
            }
            whenPrepared.run(message, fixed);
        });
    }

    public static void showNotEnough(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins, CharSequence text) {
        new AlertDialog.Builder(context, resourcesProvider)
            .setTitle(getString(R.string.WalletNotEnoughGram))
            .setMessage(text)
            .setNegativeButton(getString(R.string.WalletNotNow), null)
            // the wallet's Add Funds: the address, the QR code and the top-up
            .setPositiveButton(getString(R.string.WalletTopUp), (di, w) -> WalletActivity.openWalletQRAlert(context, currentAccount, resourcesProvider))
            .show();
    }

    public static void showError(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins, TLRPC.TL_error error) {
        showError(context, currentAccount, resourcesProvider, bulletins, error, null);
    }

    public static void showError(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins, TLRPC.TL_error error, Boolean fixed) {
        showError(context, currentAccount, resourcesProvider, bulletins, error == null || error.text == null ? "NULL_ERROR" : error.text, fixed);
    }

    public static void showError(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins, String error) {
        showError(context, currentAccount, resourcesProvider, bulletins, error, null);
    }

    /**
     * {@code fixed}: the kind of sale the error is about, for its wording: true a fixed price sale, false a Fragment
     * listing (the texts name Fragment), null unknown (offers): the texts that don't name it.
     */
    public static void showError(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins, String error, Boolean fixed) {
        // An action or a decision needed: an alert (titled by the kind of sale). A passing state or what already
        // happened (the wallet is being created, the gift's sale changed meanwhile): a toast.
        final CharSequence text;
        boolean toast = false;
        switch (error) {
            case "STARGIFT_ONCHAIN_SALE_DISABLED":
                text = getString(byKind(fixed, R.string.GiftOnchainErrorSaleDisabled, R.string.GiftOnchainErrorSaleDisabledFixed, R.string.GiftOnchainErrorSaleDisabledFixed));
                break;
            case "STARGIFT_ONCHAIN_PRICE_CHANGED":
                text = getString(byKind(fixed, R.string.GiftOnchainErrorPriceChanged, R.string.GiftOnchainErrorPriceChangedFixed, R.string.GiftOnchainErrorPriceChangedFixed));
                break;
            case "STARGIFT_ONCHAIN_PRICE_INVALID": {
                final AppGlobalConfig config = MessagesController.getInstance(currentAccount).config;
                final long min = config.tonStarGiftResaleAmountMin.get(), max = config.tonStarGiftResaleAmountMax.get();
                text = min > 0 && max > min ? formatString(R.string.GiftOnchainErrorPriceInvalidRange, gramText(min), gramText(max)) : getString(R.string.GiftOnchainErrorPriceInvalid);
                break;
            }
            case "STARGIFT_ONCHAIN_NOT_MINTED":
                text = getString(byKind(fixed, R.string.GiftOnchainErrorNotMinted, R.string.GiftOnchainErrorNotMintedFixed, R.string.GiftOnchainErrorNotMintedFixed));
                break;
            case "STARGIFT_ONCHAIN_NOT_OWNER":
                text = getString(byKind(fixed, R.string.GiftOnchainErrorNotOwner, R.string.GiftOnchainErrorNotOwnerFixed, R.string.GiftOnchainErrorNotOwner));
                break;
            case "STARGIFT_ONCHAIN_SELF_PURCHASE":
                text = getString(byKind(fixed, R.string.GiftOnchainErrorSelfPurchase, R.string.GiftOnchainErrorSelfPurchaseFixed, R.string.GiftOnchainErrorSelfPurchaseFixed));
                break;
            case GramWallet.ERROR_UNSUPPORTED_SEND_MODE:
                text = getString(R.string.GiftOnchainErrorUnsupported);
                break;
            case GramWallet.ERROR_SEND_FAILED:
            case "WALLET_TRANSFER_SEND_FAILED": // wallet.sendTransfer: the server didn't take the signed message
                // over the confirmation sheet, which stays open for another try
                text = getString(R.string.GiftOnchainErrorSendFailed);
                break;
            case GramWallet.ERROR_CANCELLED:
            case "PASSCODE_FAILED": // the passcode sheet closed without the passcode
                // the user closed the wallet's password or passcode request themselves: nothing was sent, nothing to tell
                return;
            case "STARGIFT_ONCHAIN_NOT_FOR_SALE":
            case "STARGIFT_ONCHAIN_ITEM_NOT_FOUND":
                text = getString(byKind(fixed, R.string.GiftOnchainErrorNotForSale, R.string.GiftOnchainErrorNotForSaleFixed, R.string.GiftOnchainErrorNotForSaleFixed));
                toast = true;
                break;
            case "STARGIFT_ONCHAIN_SALE_ACTIVE":
                text = getString(byKind(fixed, R.string.GiftOnchainErrorSaleActive, R.string.GiftOnchainErrorSaleActiveFixed, R.string.GiftOnchainErrorSaleActiveFixed));
                toast = true;
                break;
            case "STARGIFT_ONCHAIN_SALE_INACTIVE":
                text = getString(byKind(fixed, R.string.GiftOnchainErrorSaleInactive, R.string.GiftOnchainErrorSaleInactiveFixed, R.string.GiftOnchainErrorSaleInactiveFixed));
                toast = true;
                break;
            case "WALLET_CREATING":
                text = getString(R.string.GiftOnchainErrorWalletCreating);
                toast = true;
                break;
            case GramWallet.ERROR_UNLOCK_FAILED:
            case "LOCAL_STORAGE_ERROR":
                // the wallet's keys on this device couldn't be read: unlocking failed or the storage did
                text = getString(R.string.WalletErrorUnlockFailed);
                toast = true;
                break;
            case "TRANSACTION_CREATION_FAILED":
                text = getString(R.string.GiftOnchainErrorTransactionFailed);
                toast = true;
                break;
            case "STARGIFT_ONCHAIN_OFFER_NOT_ACTIVE":
                // accepted, declined, withdrawn or expired meanwhile (its card may not be updated yet)
                text = getString(R.string.GiftOnchainErrorOfferNotActive);
                toast = true;
                break;
            case "STARGIFT_ONCHAIN_OFFER_ALREADY_ACTIVE":
                // the gift itself doesn't tell that an offer for it is out: "Offer to Buy" stays in its menu
                text = getString(R.string.GiftOnchainOfferErrorAlreadyActive);
                toast = true;
                break;
            case "STARGIFT_ONCHAIN_OFFER_INTENT_CONFLICT":
                text = getString(R.string.GiftOnchainOfferErrorTryAgain);
                toast = true;
                break;
            case "PEER_INVALID":
                // buyStarGiftOnchain with a peer: a legacy Fragment lot can't be bought for someone else (a fixed
                // price sale can, so there it is about the recipient)
                text = getString(byKind(fixed, R.string.GiftOnchainErrorBuyForSelfOnly, R.string.GiftOnchainErrorBuyRecipient, R.string.GiftOnchainErrorBuyRecipient));
                break;
            case "WALLET_UNAVAILABLE": {
                new AlertDialog.Builder(context, resourcesProvider)
                    .setTitle(getString(R.string.GiftOnchainWalletTitle))
                    .setMessage(getString(byKind(fixed, R.string.GiftOnchainErrorWalletUnavailable, R.string.GiftOnchainErrorWalletUnavailableFixed, R.string.GiftOnchainErrorWalletUnavailableFixed)))
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .setPositiveButton(getString(R.string.GiftOnchainOpenWallet), (di, w) -> {
                        final BaseFragment last = LaunchActivity.getSafeLastFragment();
                        if (last != null) {
                            last.presentFragment(new WalletActivity());
                        }
                    })
                    .show();
                return;
            }
            default: {
                if (bulletins != null) {
                    bulletins.showForError(error);
                } else {
                    BulletinFactory.showError(error);
                }
                return;
            }
        }
        if (toast && bulletins != null) {
            bulletins.createErrorBulletin(text, resourcesProvider).show();
        } else {
            showAlert(context, resourcesProvider, text, fixed);
        }
    }

    /** The text for a Fragment listing (fixed false), a fixed price sale (true) or an unknown kind (null, offers). */
    private static int byKind(Boolean fixed, int fragment, int fixedSale, int unknown) {
        return fixed == null ? unknown : fixed ? fixedSale : fragment;
    }

    public static void showAlert(Context context, Theme.ResourcesProvider resourcesProvider, CharSequence text) {
        showAlert(context, resourcesProvider, text, null);
    }

    /** Titled "Fragment" for a Fragment listing, "Fixed Price Sale" for a fixed price sale, the app's name otherwise. */
    public static void showAlert(Context context, Theme.ResourcesProvider resourcesProvider, CharSequence text, Boolean fixed) {
        new AlertDialog.Builder(context, resourcesProvider)
            .setTitle(getString(fixed == null ? R.string.AppName : fixed ? R.string.GiftOnchainErrorTitleFixed : R.string.GiftOnchainErrorTitle))
            .setMessage(text)
            .setPositiveButton(getString(R.string.OK), null)
            .show();
    }

    public static String giftName(TL_stars.StarGift gift) {
        return gift.title + " #" + LocaleController.formatNumber(gift.num, ',');
    }

    // Attached to the current fragment: the sheets that started the transfer are usually closed by now.
    public static void showGlobalBulletin(TL_stars.StarGift gift, CharSequence text) {
        AndroidUtilities.runOnUIThread(() -> {
            final BaseFragment fragment = LaunchActivity.getSafeLastFragment();
            final BulletinFactory factory = fragment != null ? BulletinFactory.of(fragment) : BulletinFactory.global();
            final TLRPC.Document document = gift.getDocument();
            final Bulletin bulletin = document != null ?
                factory.createEmojiBulletin(document, text) :
                factory.createSimpleBulletin(R.raw.contact_check, text);
            bulletin.ignoreDetach().show();
        });
    }
}
