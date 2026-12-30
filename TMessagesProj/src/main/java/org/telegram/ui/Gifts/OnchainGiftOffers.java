package org.telegram.ui.Gifts;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Wallet.GramWallet;

/**
 * Direct TON offers on on-chain gifts (layer 234): the buyer funds an offer escrow, the owner accepts or declines it
 * from the 777000 card. Every step except declining returns a payments.starGiftOnchainOfferTx whose message is signed
 * by the built-in wallet exactly as prepared by the server.
 */
public class OnchainGiftOffers {

    /** Allowed offer durations, seconds: 6, 12, 24, 36, 48, 72 hours. */
    public static final int[] DURATIONS = { 21600, 43200, 86400, 129600, 172800, 259200 };
    public static final long MIN_AMOUNT = 1_000_000_000L;               // 1 Gram, when the gift names no minimum
    public static final long MAX_AMOUNT = 1_000_000L * 1_000_000_000L;  // 1 000 000 Gram

    /** How long the server keeps an offer intent (and refuses another random_id for the same gift). */
    private static final long INTENT_TTL_MS = 30 * 60 * 1000L;

    /**
     * random_id of an offer intent. sendStarGiftOnchainOffer registers the intent on the server before anything is
     * signed and keeps it for 30 minutes, bound to its amount and duration: the same random_id with other terms is
     * STARGIFT_ONCHAIN_OFFER_INTENT_CONFLICT. So the random_id of the same offer (gift, amount, duration) used in the
     * last 30 minutes is reused, across sheets and restarts (kept in the account's database); other terms get a new
     * one. The window counts from the last use: each call may extend the intent on the server.
     */
    public static void intentRandomId(int currentAccount, String slug, long amount, int duration, Utilities.Callback<Long> done) {
        final long newRandomId = org.telegram.messenger.SendMessagesHelper.getInstance(currentAccount).getNextRandomId();
        org.telegram.messenger.MessagesStorage.getInstance(currentAccount).getOnchainOfferIntent(slug, amount, duration, INTENT_TTL_MS, newRandomId, done);
    }

    /** The deployment was signed and sent: the next offer of this gift is a new intent. */
    public static void forgetIntents(int currentAccount, String slug) {
        org.telegram.messenger.MessagesStorage.getInstance(currentAccount).removeOnchainOfferIntents(slug);
    }

    /** Smallest offer the owner accepts: starGiftUnique.offer_min_amount (nanograms), 1 Gram if not set. */
    public static long minAmount(TL_stars.TL_starGiftUnique gift) {
        return gift != null && gift.offer_min_amount > 0 ? gift.offer_min_amount : MIN_AMOUNT;
    }

    /** The spec's ceiling, 1 000 000 Gram, whatever the gift's minimum. */
    public static long maxAmount(TL_stars.TL_starGiftUnique gift) {
        return MAX_AMOUNT;
    }

    /** The smallest step of the Confirm Offer rows: 0.0001 Gram. */
    private static final long ROW_UNIT = 100_000L;

    /**
     * Whether an on-chain offer can be made for this gift: it is on chain now (owner_address: in a wallet, not in
     * Telegram), the server names an on-chain minimum (offer_min_amount), not ours, not for sale, wallet available.
     * A gift in Telegram takes only the off-chain offer ({@link #canOfferOffchain}), even when it has a gift_address.
     */
    public static boolean canOffer(int currentAccount, TL_stars.TL_starGiftUnique gift, boolean inMyWallet) {
        if (gift == null || TextUtils.isEmpty(gift.gift_address) || TextUtils.isEmpty(gift.owner_address) || TextUtils.isEmpty(gift.slug) || inMyWallet) return false;
        if (gift.offer_min_amount <= 0) return false;
        // onchain_sale only says which market methods the gift takes (layer 234): a gift on sale takes no offers
        if (gift.resell_amount != null && !gift.resell_amount.isEmpty()) return false;
        final MessagesController controller = MessagesController.getInstance(currentAccount);
        if (!controller.config.walletAvailable.get()) return false;
        final long ownerId = org.telegram.messenger.DialogObject.getPeerDialogId(gift.owner_id);
        if (ownerId != 0 && ownerId == org.telegram.messenger.UserConfig.getInstance(currentAccount).getClientUserId()) return false;
        if (!TextUtils.isEmpty(gift.owner_address)) {
            final String myAddress = GramWallet.getInstance(currentAccount).getAddress();
            if (myAddress != null && GramWallet.addressEquals(gift.owner_address, myAddress)) return false;
        }
        return true;
    }

    /**
     * Whether an off-chain offer (Stars or Grams through Telegram, payments.sendStarGiftOffer) can be made for this
     * gift: it is in Telegram (no owner_address), the server names an off-chain minimum (offer_min_stars) and the owner
     * is known, the offer goes to their peer.
     */
    public static boolean canOfferOffchain(TL_stars.TL_starGiftUnique gift) {
        return gift != null && TextUtils.isEmpty(gift.owner_address) && gift.offer_min_stars > 0 && gift.owner_id != null;
    }

    /** Offer card of 777000 that still waits for a decision. */
    public static boolean isPending(int currentAccount, TLGen_MessageAction_messageActionStarGiftOnchainOffer action) {
        return !action.accepted && !action.declined && !action.cancelled && !action.expired && !action.settled && !action.cancelling
            && action.expires_at > ConnectionsManager.getInstance(currentAccount).getCurrentTime();
    }

    /**
     * Buyer's card that can still be withdrawn: no outcome yet. expires_at having passed doesn't end it: the escrow is
     * refunded only by the server's expiry, and until that executed the buyer may withdraw (the fine may be zero by then).
     */
    public static boolean canWithdraw(TLGen_MessageAction_messageActionStarGiftOnchainOffer action) {
        return action.buyer && !action.accepted && !action.declined && !action.cancelled && !action.expired && !action.settled && !action.cancelling;
    }

    /** Whether the card has its button: Withdraw for the buyer, Review for the owner (only while the offer runs). */
    public static boolean hasAction(int currentAccount, TLGen_MessageAction_messageActionStarGiftOnchainOffer action) {
        return action.buyer ? canWithdraw(action) : isPending(currentAccount, action);
    }

    /**
     * Offers whose Review or Withdraw is under way, by offer_id, with the uptime (ms) they are held until: from the tap
     * through the server's answer and the confirmation, and for a while after the signed message was sent, until the
     * server edits the card. A second tap in that time would prepare and sign the same operation again.
     */
    private static final java.util.HashMap<Long, Long> busy = new java.util.HashMap<>();
    private static final long BUSY_REQUEST_MS = 30_000L;
    private static final long BUSY_QUEUED_MS = 5 * 60_000L;
    private static final long BUSY_SENT_MS = 60_000L;

    private static boolean begin(long offerId) {
        final long now = android.os.SystemClock.elapsedRealtime();
        final Long until = busy.get(offerId);
        if (until != null && until > now) return false;
        busy.put(offerId, now + BUSY_REQUEST_MS);
        busyChanged();
        return true;
    }

    private static void hold(long offerId, long ms) {
        busy.put(offerId, ms == Long.MAX_VALUE ? Long.MAX_VALUE : android.os.SystemClock.elapsedRealtime() + ms);
        busyChanged();
    }

    private static void end(long offerId) {
        busy.remove(offerId);
        sentOps.remove(offerId);
        busyChanged();
    }

    /** Offers in {@link #busy} whose withdrawal or acceptance the user has confirmed: it is on its way. */
    private static final java.util.HashSet<Long> sentOps = new java.util.HashSet<>();

    /** Held from the user's confirmation of the operation until the send's outcome or the server's edit of the card. */
    private static void holdSent(long offerId, long ms) {
        sentOps.add(offerId);
        hold(offerId, ms);
    }

    /** The cards redraw their button: loading border on or off. */
    private static void busyChanged() {
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.onchainOfferBusyChanged);
    }

    /**
     * Offers the owner has declined or is declining, by account and offer_id, with the uptime they are held until:
     * the request and then a while for the server to edit the card. Kept apart from {@link #busy}, which the Confirm
     * Sale sheet the decline may come from releases as it closes.
     */
    private static final java.util.HashMap<String, Long> declineSent = new java.util.HashMap<>();

    private static boolean isDeclineSent(int currentAccount, long offerId) {
        final Long until = declineSent.get(acceptKey(currentAccount, offerId));
        if (until == null) return false;
        if (until > android.os.SystemClock.elapsedRealtime()) return true;
        declineSent.remove(acceptKey(currentAccount, offerId));
        return false;
    }

    /**
     * Whether the card's Review or Withdraw is under way: the button takes no taps and shows the loading border. For
     * the owner it lasts as long as a sent acceptance is held, until the server edits the card.
     */
    public static boolean isBusy(int currentAccount, long offerId) {
        final Long until = busy.get(offerId);
        if (until != null && until > android.os.SystemClock.elapsedRealtime()) return true;
        return isAcceptSent(currentAccount, offerId) || isDeclineSent(currentAccount, offerId);
    }

    /**
     * Whether an operation on the offer is on its way: a confirmed withdrawal, acceptance or decline. Opening Review or
     * the withdrawal's alert is {@link #isBusy} but no operation yet.
     */
    public static boolean isSent(int currentAccount, long offerId) {
        final Long until = busy.get(offerId);
        if (until != null && until > android.os.SystemClock.elapsedRealtime() && sentOps.contains(offerId)) return true;
        return isAcceptSent(currentAccount, offerId) || isDeclineSent(currentAccount, offerId);
    }

    /**
     * Offers whose acceptance the owner has signed and sent, by account and offer_id, with the uptime they are held
     * until. The card stays pending until the server edits it after settlement; a decline meanwhile would race the
     * acceptance on chain (a cancelled escrow bounces the sale, its gas is lost), so it is not offered.
     */
    private static final java.util.HashMap<String, Long> acceptSent = new java.util.HashMap<>();
    private static final long ACCEPT_SENT_MS = 10 * 60_000L;
    /** Seconds before an offer's expiry after which its acceptance is no longer signed (it has to settle in time). */
    private static final int ACCEPT_SETTLE_MARGIN_S = 10;

    private static String acceptKey(int currentAccount, long offerId) {
        return currentAccount + ":" + offerId;
    }

    /** The owner's acceptance of this offer is on its way: no Decline until its outcome. */
    public static boolean isAcceptSent(int currentAccount, long offerId) {
        final Long until = acceptSent.get(acceptKey(currentAccount, offerId));
        if (until == null) return false;
        if (until > android.os.SystemClock.elapsedRealtime()) return true;
        acceptSent.remove(acceptKey(currentAccount, offerId));
        return false;
    }

    /**
     * The card in one line, for the chat list and notifications: the offer while it waits, its outcome once it has one
     * (the server only edits the card, so the last message of the chat is this card in every state).
     */
    public static CharSequence summaryText(TLGen_MessageAction_messageActionStarGiftOnchainOffer action) {
        final String giftName = nbsp(action.gift != null ? OnchainGiftSale.giftName(action.gift) : "");
        final String amount = nbsp(OnchainGiftSale.gramText(action.amount));
        final boolean accepted = action.accepted || action.settled;
        if (action.buyer) {
            if (accepted) return AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferNoteAccepted, amount, giftName));
            if (action.declined) return AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferNoteDeclined, amount, giftName));
            if (action.cancelled) return AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferNoteWithdrawn, amount, giftName));
        } else if (accepted) {
            return AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferNoteYouSold, giftName, amount));
        }
        // the outcome first: the chat list cuts the line short
        final int summary = action.declined ? R.string.GiftOnchainOfferSummaryYouDeclined :
            action.cancelled ? R.string.GiftOnchainOfferSummaryWithdrawn :
            action.expired ? (action.buyer ? R.string.GiftOnchainOfferSummaryYourExpired : R.string.GiftOnchainOfferSummaryExpired) : 0;
        if (summary == 0) return cardText(action);
        return AndroidUtilities.replaceTags(formatString(summary, amount, giftName));
    }

    /** Text of the 777000 card: "You offered…" / "You were offered…". */
    public static CharSequence cardText(TLGen_MessageAction_messageActionStarGiftOnchainOffer action) {
        // As in the designs: "708 Gram ($778.80) for" (non-breaking spaces in the strings) and the gift name each stay on one line.
        final String giftName = nbsp(action.gift != null ? OnchainGiftSale.giftName(action.gift) : "");
        final String amount = nbsp(OnchainGiftSale.gramText(action.amount));
        if (action.buyer) {
            return AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferOut, amount, giftName));
        }
        final String usd = nbsp(OnchainGiftSale.usd(action.amount));
        return AndroidUtilities.replaceTags(usd != null ?
            formatString(R.string.GiftOnchainOfferIn, amount, usd, giftName) :
            formatString(R.string.GiftOnchainOfferInNoUsd, amount, giftName));
    }

    private static String nbsp(String s) {
        return s == null ? null : s.replace(' ', '\u00A0');
    }

    /**
     * Status line under the card text, null when the card shows none: a declined or accepted offer is told by the
     * separate service lines of the chat, the card only loses its button (and gets the "sold" ribbon for the owner).
     */
    public static CharSequence cardStatus(int currentAccount, TLGen_MessageAction_messageActionStarGiftOnchainOffer action) {
        // settled: the Accept went through on chain, the NFT's transfer to the buyer may still be in progress
        if (action.settled && !action.accepted) return getString(R.string.GiftOnchainOfferStatusSettled);
        if (action.accepted || action.declined) return null;
        if (action.cancelled) return getString(R.string.GiftOnchainOfferStatusWithdrawn);
        if (action.cancelling) return getString(R.string.GiftOnchainOfferStatusCancelling);
        final int remaining = remainingSeconds(currentAccount, action);
        if (action.expired) return getString(R.string.GiftOnchainOfferStatusExpired);
        // expires_at passed is not a confirmed expiry and refund yet: the card's expired flag tells that
        if (remaining == 0) return getString(R.string.GiftOnchainOfferStatusExpiring);
        return AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferExpiresIn, formatCountdown(remaining)));
    }

    /**
     * The resolution message of an offer: a finished offer (accepted, declined, expired or withdrawn) comes again as a
     * message of its own, with the card's action in its final state and a reply to the card. It is drawn as an ordinary
     * service message with the outcome lines, not as a second card; the card itself carries no outcome lines.
     */
    public static boolean isResolution(TLRPC.Message message) {
        return message != null && message.action instanceof TLGen_MessageAction_messageActionStarGiftOnchainOffer
            && message.reply_to != null && message.reply_to.reply_to_msg_id != 0;
    }

    /** The resolution message's text: the outcome lines, one per line. */
    public static CharSequence resolutionText(TLGen_MessageAction_messageActionStarGiftOnchainOffer action) {
        final java.util.ArrayList<CharSequence> notes = outcomeNotes(action);
        if (notes.isEmpty()) return summaryText(action);
        final android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        for (int i = 0; i < notes.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(notes.get(i));
        }
        return sb;
    }

    /** The outcome lines of an offer, drawn by the client from the action's flags. */
    private static java.util.ArrayList<CharSequence> outcomeNotes(TLGen_MessageAction_messageActionStarGiftOnchainOffer action) {
        final java.util.ArrayList<CharSequence> notes = new java.util.ArrayList<>();
        final String giftName = nbsp(action.gift != null ? OnchainGiftSale.giftName(action.gift) : "");
        final String amount = nbsp(OnchainGiftSale.gramText(action.amount));
        final boolean accepted = action.accepted || action.settled;
        if (action.buyer) {
            if (accepted) {
                notes.add(AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferNoteAccepted, amount, giftName)));
            } else if (action.declined) {
                notes.add(AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferNoteDeclined, amount, giftName)));
            } else if (action.cancelled) {
                notes.add(AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferNoteWithdrawn, amount, giftName)));
            }
            // the actual refund and fine come with the card once the cancel or expiry executed on chain (not the
            // prepared transaction's figures); a fine present as 0 is a known zero and isn't shown
            if (!accepted && (action.flags & TLObject.FLAG_4) != 0) {
                notes.add(AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferNoteRefunded, nbsp(OnchainGiftSale.gramText(action.buyer_refund)))));
            }
            if (action.cancelled && (action.flags & TLObject.FLAG_5) != 0 && action.fine > 0) {
                notes.add(AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferNoteFine, nbsp(OnchainGiftSale.gramText(action.fine)))));
            }
        } else {
            if (accepted) {
                notes.add(getString(R.string.GiftOnchainOfferNoteYouAccepted));
                // settled already pays the seller; accepted (the NFT transferred) is the final state of the same sale
                notes.add(AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferNoteYouSold, giftName, amount)));
            } else if (action.declined) {
                notes.add(getString(R.string.GiftOnchainOfferNoteYouDeclined));
            }
        }
        return notes;
    }

    public static int remainingSeconds(int currentAccount, TLGen_MessageAction_messageActionStarGiftOnchainOffer action) {
        return Math.max(0, action.expires_at - ConnectionsManager.getInstance(currentAccount).getCurrentTime());
    }

    /** Ticking clock like the designs: 23:59:59, hours not wrapped (a 72 h offer starts at 71:59:59). */
    private static String formatCountdown(int seconds) {
        return String.format(java.util.Locale.US, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    /** Owner sold the gift by this offer: the card's ribbon says "sold" instead of the number. */
    public static boolean isSold(TLGen_MessageAction_messageActionStarGiftOnchainOffer action) {
        return !action.buyer && (action.accepted || action.settled);
    }

    /**
     * Buyer: prepares the funding of the offer escrow and asks to confirm it.
     *
     * @param ownerDialogId owner's Telegram id for the text, 0 when the gift is owned by an address only
     * @param randomId      kept by the caller for retries of the same intent
     */
    public static void send(Context context, int currentAccount, TL_stars.TL_starGiftUnique gift, long ownerDialogId, long amount, int duration, long randomId,
                            Theme.ResourcesProvider resourcesProvider, Utilities.Callback<Boolean> setLoading, BulletinFactory bulletins, Runnable onSent, Runnable onBroadcast) {
        final TLMethod_payments_sendStarGiftOnchainOffer req = new TLMethod_payments_sendStarGiftOnchainOffer();
        req.slug = gift.slug;
        req.amount = amount;
        req.duration = duration;
        req.random_id = randomId;
        final String giftName = OnchainGiftSale.giftName(gift);
        if (setLoading != null) setLoading.run(true);
        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (tx, error) -> {
            if (setLoading != null) setLoading.run(false);
            if (tx == null || tx.message == null) {
                if (error != null && "STARGIFT_ONCHAIN_OFFER_INTENT_CONFLICT".equals(error.text)) {
                    // this random_id is bound to other terms on the server: the retry takes a new one
                    forgetIntents(currentAccount, gift.slug);
                }
                OnchainGiftSale.showError(context, currentAccount, resourcesProvider, bulletins, error);
                return;
            }
            final GramWallet.PreparedMessage message = prepared(context, resourcesProvider, bulletins, currentAccount, tx);
            if (message == null) return;

            showOfferConfirm(context, currentAccount, gift, ownerDialogId, amount, tx, message, resourcesProvider, bulletins, onSent, onBroadcast);
        });
    }

    /** Buyer: withdraws an offer from their 777000 card (early withdrawal is fined). */
    public static void withdraw(Context context, int currentAccount, int msgId, TLGen_MessageAction_messageActionStarGiftOnchainOffer action,
                                Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins) {
        final long offerId = action.offer_id;
        if (!begin(offerId)) return;
        final TLMethod_payments_cancelStarGiftOnchainOffer req = new TLMethod_payments_cancelStarGiftOnchainOffer();
        req.offer_msg_id = msgId;
        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (tx, error) -> {
            if (tx == null || tx.message == null) {
                end(offerId);
                OnchainGiftSale.showError(context, currentAccount, resourcesProvider, bulletins, error);
                return;
            }
            final GramWallet.PreparedMessage message = prepared(context, resourcesProvider, bulletins, currentAccount, tx);
            if (message == null) {
                end(offerId);
                return;
            }
            // the alert has no fee line, but the wallet has to cover the message and its network fee
            OnchainGiftConfirmSheet.estimateFee(currentAccount, message, networkFee -> {
                showWithdrawAlert(context, currentAccount, action, tx, message, networkFee, resourcesProvider, bulletins);
            });
        });
    }

    /** Owner: accepts an offer from their 777000 card; the sale completes after the on-chain settlement. */
    public static void accept(Context context, int currentAccount, int msgId, TLGen_MessageAction_messageActionStarGiftOnchainOffer action,
                              Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins) {
        final long offerId = action.offer_id;
        // the acceptance already went out (its sheet closed while the send was on its way): a second one would be
        // signed and sent again
        if (isAcceptSent(currentAccount, offerId)) {
            showAcceptSent(bulletins);
            return;
        }
        if (!begin(offerId)) return;
        final TLMethod_payments_acceptStarGiftOnchainOffer req = new TLMethod_payments_acceptStarGiftOnchainOffer();
        req.offer_msg_id = msgId;
        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (tx, error) -> {
            if (tx == null || tx.message == null) {
                end(offerId);
                if (error != null && "STARGIFT_ONCHAIN_SALE_ACTIVE".equals(error.text)) {
                    OnchainGiftSale.showAlert(context, resourcesProvider, getString(R.string.GiftOnchainOfferUnlistFirst));
                    return;
                }
                OnchainGiftSale.showError(context, currentAccount, resourcesProvider, bulletins, error);
                return;
            }
            final GramWallet.PreparedMessage message = prepared(context, resourcesProvider, bulletins, currentAccount, tx);
            if (message == null) {
                end(offerId);
                return;
            }
            if (tx.gasless_message != null) {
                // Gasless Accept: the server's relayer variant goes as data_gasless next to the normal message
                try {
                    message.withGasless(GramWallet.PreparedMessage.of(tx.gasless_message));
                } catch (Exception e) {
                    org.telegram.messenger.FileLog.e(e);
                }
            }

            showSaleConfirm(context, currentAccount, msgId, action, message, resourcesProvider, bulletins);
        });
    }

    private static void showOfferConfirm(Context context, int currentAccount, TL_stars.TL_starGiftUnique gift, long ownerDialogId, long amount,
                                         TLGen_payments_StarGiftOnchainOfferTx tx, GramWallet.PreparedMessage message,
                                         Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins, Runnable onSent, Runnable onBroadcast) {
        final String giftName = OnchainGiftSale.giftName(gift);
        final OnchainGiftConfirmSheet sheet = new OnchainGiftConfirmSheet(context, currentAccount, gift, resourcesProvider);
        final String ownerName = ownerDialogId != 0 ? org.telegram.messenger.DialogObject.getShortName(currentAccount, ownerDialogId) : null;
        sheet.setTexts(getString(R.string.GiftOnchainOfferConfirmTitle), AndroidUtilities.replaceTags(!TextUtils.isEmpty(ownerName) ?
            formatString(R.string.GiftOnchainOfferConfirmTextUser, ownerName, giftName) :
            formatString(R.string.GiftOnchainOfferConfirmText, giftName)));

        // The amount entered is what the offer costs (layer 234, as a listing's price): the platform's fee (the gift's
        // fee_bps) is inside it, the owner gets the rest. message.value adds the contract's rent and execution budget.
        // Design "Confirm Offer": "Your offer" is the owner's share, "Platform fee 14.16 [2%]", "You pay" the amount.
        final int feeBps = OnchainGiftSale.feeBps(gift);
        final long service = OnchainGiftSale.platformFee(amount, feeBps);
        // The rows show four decimals at most: the contract's budget comes to the nanogram. "You pay" is rounded up, so
        // the figure never understates what the wallet sends, and the contract's row is what is left of it, so the rows
        // still add up.
        final long shownTotal = (message.amount + ROW_UNIT - 1) / ROW_UNIT * ROW_UNIT;
        final long shownContract = Math.max(0, shownTotal - amount);
        sheet.tableView.addRow(getString(R.string.GiftOnchainOfferRowYourOffer), OnchainGiftSale.gramPlain(amount - service));
        if (service > 0) {
            sheet.tableView.addRow(getString(R.string.GiftOnchainOfferRowPlatformFee), TextUtils.concat(OnchainGiftSale.gramPlain(service), " ",
                org.telegram.ui.Components.ButtonSpan.make(OnchainGiftSale.feePercent(feeBps), null, resourcesProvider)));
        }
        if (message.amount > amount) {
            sheet.tableView.addRow(getString(R.string.GiftOnchainRowContractFee), OnchainGiftSale.gramPlain(shownContract));
        }
        sheet.tableView.addRow(getString(R.string.GiftOnchainOfferRowYouPay), OnchainGiftSale.gramPlain(shownTotal));
        sheet.tableView.addRow(getString(R.string.GiftOnchainRowYouReceive), giftName);
        final int expiresAt = tx.expires_at;
        if (expiresAt > 0) {
            sheet.tableView.addRow(getString(R.string.GiftOnchainOfferRowExpires), LocaleController.formatDateTime(expiresAt, true));
        }
        // the wallet's history shows "Offer sent" while the funding is being sent, not a transfer to the escrow
        final TL_wallet.walletOnchainGiftActionOfferCreate pending = new TL_wallet.walletOnchainGiftActionOfferCreate();
        pending.offer_address = tx.offer_address;
        if (!TextUtils.isEmpty(gift.owner_address)) {
            pending.flags |= TLObject.FLAG_0;
            pending.counterparty_address = gift.owner_address;
        }
        pending.price = amount;
        pending.amount = message.amount;
        pending.service_fee = service;
        if (expiresAt > 0) {
            pending.flags |= TLObject.FLAG_1;
            pending.expires_at = expiresAt;
        }
        message.withPending(pending, gift);
        // the final refund is what the card reports once the decline or expiry executed, not a figure known now
        sheet.setNote(AndroidUtilities.replaceTags(getString(R.string.GiftOnchainOfferRefundNote)))
            .setNotEnoughText(R.string.GiftOnchainNotEnoughToBuy)
            .setMessage(message)
            // the deployment counts as sent (its intent done with, "Offer sent") only once the server took it: a send
            // that fails before that may be retried with the same intent
            .setOnBroadcast(() -> {
                if (onBroadcast != null) onBroadcast.run();
                final CharSequence text = AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferSentText,
                    OnchainGiftSale.gramText(message.amount), LocaleController.formatDateTime(expiresAt, true)));
                AndroidUtilities.runOnUIThread(() -> {
                    final BulletinFactory factory = globalBulletins();
                    factory.createSimpleBulletin(R.raw.contact_check, getString(R.string.GiftOnchainOfferSentTitle), text).ignoreDetach().show();
                });
            })
            .setCallbacks(() -> {
                if (onSent != null) onSent.run();
            }, success -> {
                // the sheets are closed by now: a deployment that wasn't signed, wasn't taken by the server or failed
                // on chain is told here; a sent one by "Offer sent" and then the card
                if (!success) showFailed(gift, R.string.GiftOnchainOfferFailed);
            }, err -> OnchainGiftSale.showError(context, currentAccount, resourcesProvider, sheet.getBulletinFactory(), err))
            .show();
    }

    private static void showWithdrawAlert(Context context, int currentAccount, TLGen_MessageAction_messageActionStarGiftOnchainOffer action,
                                          TLGen_payments_StarGiftOnchainOfferTx tx, GramWallet.PreparedMessage message, long networkFee,
                                          Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins) {
        final long fine = tx.fine > 0 ? tx.fine : 0;
        // the escrow holds the amount offered, the platform's fee inside it, and a withdrawn offer returns it less the
        // fine. Still an estimate: the card tells the actual refund once the withdrawal executed.
        final long refund = Math.max(0, action.amount - fine);
        final CharSequence text = AndroidUtilities.replaceTags(fine > 0 ?
            formatString(R.string.GiftOnchainOfferWithdrawFee, OnchainGiftSale.gramText(fine), OnchainGiftSale.gramText(refund)) :
            formatString(R.string.GiftOnchainOfferWithdrawFree, OnchainGiftSale.gramText(refund)));
        final CharSequence button = fine > 0 ?
            formatString(R.string.GiftOnchainOfferWithdrawFor, OnchainGiftSale.gramText(fine)) :
            getString(R.string.GiftOnchainOfferWithdraw);
        // the wallet's history shows "Offer cancelled" with the estimated refund while the withdrawal is being sent
        final TL_wallet.walletOnchainGiftActionOfferCancel pending = new TL_wallet.walletOnchainGiftActionOfferCancel();
        pending.offer_address = action.offer_address;
        pending.flags |= TLObject.FLAG_1;
        pending.price = action.amount;
        pending.refund_amount = refund;
        if (tx.fine > 0) {
            pending.flags |= TLObject.FLAG_2;
            pending.fine = tx.fine;
        }
        message.withPending(pending, action.gift);
        // held while the dialog is up; once the withdrawal is sent, until the server has had time to edit the card
        final long offerId = action.offer_id;
        final boolean[] sent = new boolean[1];
        hold(offerId, Long.MAX_VALUE);
        new AlertDialog.Builder(context, resourcesProvider)
            .setOnDismissListener(d -> {
                if (!sent[0]) end(offerId);
            })
            .setTitle(getString(R.string.GiftOnchainOfferWithdrawTitle))
            .setMessage(text)
            .setNegativeButton(getString(R.string.Cancel), null)
            .setPositiveButton(button, (di, w) -> {
                if (!OnchainGiftConfirmSheet.checkBalance(context, currentAccount, resourcesProvider, bulletins, message.amount + networkFee, R.string.GiftOnchainNotEnoughForFee)) {
                    return;
                }
                final org.telegram.messenger.browser.Browser.Progress p = di.makeButtonLoading(w);
                p.init();
                // the dialog stays with its button loading until the server takes the signed message
                final boolean[] closed = new boolean[1];
                final Runnable close = () -> {
                    if (closed[0]) return;
                    closed[0] = true;
                    p.end();
                    di.dismiss();
                };
                // queued: the dialog closing no longer releases the offer, the send's outcome does (or, should
                // the wallet never report one, the time running out)
                sent[0] = true;
                holdSent(offerId, BUSY_QUEUED_MS);
                GramWallet.getInstance(currentAccount).sendPreparedMessage(message, err -> {
                    if (err != null) {
                        end(offerId);
                        close.run();
                        OnchainGiftSale.showError(context, currentAccount, resourcesProvider, bulletins, err);
                    }
                }, success -> {
                    close.run();
                    if (!success) {
                        end(offerId);
                        showFailed(action.gift, R.string.GiftOnchainOfferWithdrawFailed);
                    }
                }, () -> {
                    holdSent(offerId, BUSY_SENT_MS);
                    close.run();
                    // "Withdrawing…" only once the server took the signed message; the card tells the rest
                    globalBulletins().createSimpleBulletin(R.raw.contact_check, getString(R.string.GiftOnchainOfferWithdrawSent)).ignoreDetach().show();
                });
            })
            .show();
    }

    private static void showSaleConfirm(Context context, int currentAccount, int msgId, TLGen_MessageAction_messageActionStarGiftOnchainOffer action, GramWallet.PreparedMessage message,
                                        Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins) {
        final String giftName = action.gift != null ? OnchainGiftSale.giftName(action.gift) : "";
        final OnchainGiftConfirmSheet sheet = new OnchainGiftConfirmSheet(context, currentAccount, action.gift, resourcesProvider);
        sheet.setTexts(getString(R.string.GiftOnchainOfferSellTitle), AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferSellText, giftName, OnchainGiftSale.gramText(action.amount))));
        sheet.tableView.addRow(getString(R.string.GiftOnchainRowPrice), OnchainGiftSale.gramWithUsd(action.amount));
        // the offer's amount is what the buyer pays: the owner gets it less the platform's fee, as from a listing
        OnchainGiftSale.addSellerRows(sheet, action.amount, action.fee_bps, resourcesProvider);
        if (action.gift != null) {
            OnchainGiftSale.addAttributeRows(sheet, action.gift);
            if (action.gift.availability_total > 0) {
                sheet.tableView.addRow(getString(R.string.Gift2Availability),
                    LocaleController.formatPluralStringComma("Gift2QuantityIssued1", action.gift.availability_issued) + LocaleController.formatPluralStringComma("Gift2QuantityIssued2", action.gift.availability_total));
            }
        }
        // the wallet's history shows "Offer accepted for…" while the acceptance is being sent
        final TL_wallet.walletOnchainGiftActionOfferAccept pending = new TL_wallet.walletOnchainGiftActionOfferAccept();
        pending.offer_address = action.offer_address;
        pending.price = action.amount;
        message.withPending(pending, action.gift);
        // held while the sheet is up; once the sale is sent, until the server has had time to edit the card
        final long offerId = action.offer_id;
        final boolean[] sent = new boolean[1];
        hold(offerId, Long.MAX_VALUE);
        sheet.setOnDismissListener(d -> {
            if (!sent[0]) end(offerId);
        });
        // Decline in place of Cancel, the cross at the top left closes the sheet
        sheet.showCloseButton()
            .setNegativeAction(getString(R.string.GiftOnchainOfferDecline), () ->
                decline(context, currentAccount, msgId, action, resourcesProvider, sheet.getBulletinFactory(), sheet::dismiss));
        // the offer may expire while the sheet is up: an acceptance signed after that bounces off the escrow. A little
        // before expires_at, so the acceptance has time to settle
        sheet.setDeadline(action.expires_at - ACCEPT_SETTLE_MARGIN_S, () ->
            globalBulletins().createErrorBulletin(getString(R.string.GiftOnchainOfferStatusExpired)).ignoreDetach().show());
        sheet.setConfirmText(getString(R.string.GiftOnchainOfferSellButton))
            .setNotEnoughText(R.string.GiftOnchainNotEnoughForFee)
            .setMessage(message)
            .setCallbacks(() -> {
                    sent[0] = true;
                    holdSent(offerId, BUSY_SENT_MS);
                    acceptSent.put(acceptKey(currentAccount, offerId), android.os.SystemClock.elapsedRealtime() + ACCEPT_SENT_MS);
                    busyChanged();
                    globalBulletins().createSimpleBulletin(R.raw.contact_check, formatString(R.string.GiftOnchainOfferSellSent, giftName)).ignoreDetach().show();
                }, success -> {
                    if (success) {
                        // the sale counts only after settlement and the NFT's transfer: the card tells the outcome
                        globalBulletins().createSimpleBulletin(R.raw.contact_check, formatString(R.string.GiftOnchainOfferAcceptedToast, giftName), 3).ignoreDetach().show();
                    } else {
                        end(offerId);
                        acceptSent.remove(acceptKey(currentAccount, offerId));
                        busyChanged();
                        showFailed(action.gift, R.string.GiftOnchainOfferSellFailed);
                    }
                }, err -> OnchainGiftSale.showError(context, currentAccount, resourcesProvider, sheet.getBulletinFactory(), err))
            .show();
    }

    /** Owner: declines an offer; the escrow is refunded asynchronously, nothing to sign. */
    public static void decline(Context context, int currentAccount, int msgId, TLGen_MessageAction_messageActionStarGiftOnchainOffer action,
                               Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins) {
        decline(context, currentAccount, msgId, action, resourcesProvider, bulletins, null);
    }

    /** @param onDeclined after the server declined it (the Confirm Sale sheet closes) */
    public static void decline(Context context, int currentAccount, int msgId, TLGen_MessageAction_messageActionStarGiftOnchainOffer action,
                               Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins, Runnable onDeclined) {
        if (isAcceptSent(currentAccount, action.offer_id)) {
            showAcceptSent(bulletins);
            return;
        }
        if (isDeclineSent(currentAccount, action.offer_id)) return;
        final String giftName = action.gift != null ? OnchainGiftSale.giftName(action.gift) : "";
        new AlertDialog.Builder(context, resourcesProvider)
            .setTitle(getString(R.string.GiftOnchainOfferDeclineTitle))
            .setMessage(AndroidUtilities.replaceTags(formatString(R.string.GiftOnchainOfferDeclineText, OnchainGiftSale.gramText(action.amount), giftName)))
            .setNegativeButton(getString(R.string.Cancel), null)
            .setPositiveButton(getString(R.string.GiftOnchainOfferDecline), (di, w) -> {
                // accepted from another entry while this dialog was up
                if (isAcceptSent(currentAccount, action.offer_id)) {
                    showAcceptSent(bulletins);
                    return;
                }
                if (isDeclineSent(currentAccount, action.offer_id)) return;
                final String key = acceptKey(currentAccount, action.offer_id);
                declineSent.put(key, android.os.SystemClock.elapsedRealtime() + BUSY_REQUEST_MS);
                busyChanged();
                final TLMethod_payments_declineStarGiftOnchainOffer req = new TLMethod_payments_declineStarGiftOnchainOffer();
                req.offer_msg_id = msgId;
                ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (updates, error) -> {
                    if (updates != null) {
                        // until the server's edit of the card takes its button away
                        declineSent.put(key, android.os.SystemClock.elapsedRealtime() + BUSY_SENT_MS);
                        busyChanged();
                        MessagesController.getInstance(currentAccount).processUpdates(updates, false);
                        if (onDeclined != null) onDeclined.run();
                        globalBulletins().createSimpleBulletin(R.raw.contact_check, getString(R.string.GiftOnchainOfferDeclined)).ignoreDetach().show();
                    } else {
                        declineSent.remove(key);
                        busyChanged();
                        OnchainGiftSale.showError(context, currentAccount, resourcesProvider, bulletins, error);
                    }
                });
            })
            .makeRed(AlertDialog.BUTTON_POSITIVE)
            .show();
    }

    private static void showAcceptSent(BulletinFactory bulletins) {
        (bulletins != null ? bulletins : globalBulletins()).createSimpleBulletin(R.raw.error, getString(R.string.GiftOnchainOfferAcceptSent)).show();
    }

    private static GramWallet.PreparedMessage prepared(Context context, Theme.ResourcesProvider resourcesProvider, BulletinFactory bulletins, int currentAccount, TLGen_payments_StarGiftOnchainOfferTx tx) {
        try {
            return GramWallet.PreparedMessage.of(tx.message);
        } catch (Exception e) {
            org.telegram.messenger.FileLog.e(e);
            OnchainGiftSale.showError(context, currentAccount, resourcesProvider, bulletins, GramWallet.ERROR_UNSUPPORTED_SEND_MODE);
            return null;
        }
    }

    /**
     * The queued transaction of an offer step didn't go through: it wasn't signed, the server didn't take it or it
     * failed on chain. The sheet that started it is closed by then, so it is told over the current screen.
     *
     * @param resId text with one %s argument, the gift's name
     */
    private static void showFailed(TL_stars.StarGift gift, int resId) {
        final String giftName = gift != null ? OnchainGiftSale.giftName(gift) : "";
        AndroidUtilities.runOnUIThread(() ->
            globalBulletins().createErrorBulletin(formatString(resId, giftName)).ignoreDetach().show());
    }

    private static BulletinFactory globalBulletins() {
        final org.telegram.ui.ActionBar.BaseFragment fragment = org.telegram.ui.LaunchActivity.getSafeLastFragment();
        return fragment != null ? BulletinFactory.of(fragment) : BulletinFactory.global();
    }
}
