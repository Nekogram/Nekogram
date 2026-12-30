package org.telegram.ui.TON;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Stars.BotStarsController;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.Stars.StarsIntroActivity;
import org.telegram.ui.TwoStepVerificationActivity;
import org.telegram.ui.TwoStepVerificationSetupActivity;
import org.telegram.ui.Wallet.GramWallet;
import org.telegram.ui.Wallet.TransactionCell;
import org.telegram.ui.Wallet.WalletActivity;

/**
 * Withdraws Gram Earnings of the own account straight to the built-in wallet (payments.withdrawStarsRevenueToWallet,
 * layer 234): the whole available balance, confirmed with a temporary 2FA password. Designs "GramEarnings · Withdraw
 * alert", "… sending", "… sent · toast".
 */
public class GramEarningsWithdraw {

    /** Replaces ⚙ and 💎 with the Settings and Gram icons, as in "(⚙ Settings → 💎 Money)". */
    public static CharSequence withIcons(CharSequence text) {
        final android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(text);
        replaceIcon(sb, "⚙", R.drawable.msg_settings, -1);
        replaceIcon(sb, "💎", R.drawable.mini_gram_16, org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhiteBlueIcon);
        return sb;
    }

    private static void replaceIcon(android.text.SpannableStringBuilder sb, String symbol, int drawable, int colorKey) {
        int index;
        while ((index = sb.toString().indexOf(symbol)) >= 0) {
            final org.telegram.ui.Components.ColoredImageSpan span = new org.telegram.ui.Components.ColoredImageSpan(drawable);
            span.setSize(AndroidUtilities.dp(16));
            if (colorKey >= 0) span.setColorKey(colorKey);
            sb.replace(index, index + symbol.length(), "x");
            sb.setSpan(span, index, index + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    public static boolean isAvailable(int currentAccount) {
        return MessagesController.getInstance(currentAccount).config.walletAvailable.get();
    }

    /**
     * Withdraws what the server allows right now: available_balance of the revenue stats, not the balance shown on
     * the screen (current_balance also counts Grams that cannot be withdrawn yet). Loads fresh stats first.
     */
    public static void showAvailable(BaseFragment fragment, org.telegram.ui.Stories.recorder.ButtonWithCounterView button) {
        if (fragment == null || button == null || button.isLoading()) return;
        button.setLoading(true);
        loadStatus(fragment.getCurrentAccount(), (status, err) -> {
            button.setLoading(false);
            if (fragment.getContext() == null || fragment.getParentActivity() == null) return;
            if (err != null) {
                BulletinFactory.showError(err);
                return;
            }
            if (status != null && !status.withdrawal_enabled) {
                // not "no Grams yet": there may be Grams, withdrawing them is off for the account
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, getString(R.string.GramEarningsWithdrawDisabled)).show();
                return;
            }
            final long amount = status == null || status.available_balance == null ? 0 : Math.max(0, status.available_balance.amount);
            if (amount <= 0) {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, getString(R.string.GramEarningsWithdrawNothing)).show();
                return;
            }
            show(fragment, amount, null);
        });
    }

    /** Fresh revenue stats: the Gram Earnings that can be withdrawn right now, in nanograms (0 when none or disabled). */
    public static void loadAvailable(int currentAccount, Utilities.Callback2<Long, TLRPC.TL_error> done) {
        loadStatus(currentAccount, (status, err) -> {
            final long amount = status == null || status.available_balance == null || !status.withdrawal_enabled ? 0 : status.available_balance.amount;
            done.run(Math.max(0, amount), err);
        });
    }

    /**
     * Fresh revenue stats: the Gram Earnings balance, as on the Gram Earnings screen (current_balance), in nanograms;
     * 0 when withdrawing is disabled.
     */
    public static void loadBalance(int currentAccount, Utilities.Callback2<Long, TLRPC.TL_error> done) {
        loadStatus(currentAccount, (status, err) -> {
            final long amount = status == null || status.current_balance == null || !status.withdrawal_enabled ? 0 : status.current_balance.amount;
            done.run(Math.max(0, amount), err);
        });
    }

    /**
     * The Gram Earnings a purchase can count on: the withdrawable part (available_balance, on production as a rule
     * equal to the balance). Private builds on the test server take the balance shown on the Gram Earnings screen:
     * almost none of it is withdrawable there. Only there: a private build on production would promise Grams the
     * server doesn't move, and the purchase would wait for them in vain.
     */
    public static void loadForPurchase(int currentAccount, Utilities.Callback2<Long, TLRPC.TL_error> done) {
        if (org.telegram.messenger.BuildVars.DEBUG_PRIVATE_VERSION && ConnectionsManager.getInstance(currentAccount).isTestBackend()) {
            loadBalance(currentAccount, done);
        } else {
            loadAvailable(currentAccount, done);
        }
    }

    private static void loadStatus(int currentAccount, Utilities.Callback2<TLGen_StarsRevenueStatus, TLRPC.TL_error> done) {
        final TLMethod_payments_getStarsRevenueStats req = new TLMethod_payments_getStarsRevenueStats();
        req.ton = true;
        req.peer = new TLGen_InputPeer_inputPeerSelf();
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() ->
            done.run(res instanceof TLGen_payments_StarsRevenueStats ? ((TLGen_payments_StarsRevenueStats) res).status : null, err)));
    }

    // ===== Paying with Gram Earnings =====

    /** How long a purchase waits for withdrawn Grams to reach the wallet. */
    private static final long PURCHASE_WAIT_MS = 3 * 60 * 1000L;

    /**
     * "Use Gram Earnings?" (design "UseGramEarnings · Buy gift · alert"): the wallet alone can't pay {@code needed}, the
     * wallet with Gram Earnings can. Proceed withdraws them (the server always moves the whole available balance),
     * waits until the wallet holds {@code needed} and runs {@code onReady}.
     */
    public static void showUseForPurchase(Context context, int currentAccount, long available, long needed, Theme.ResourcesProvider resourcesProvider,
                                          Utilities.Callback<Boolean> setLoading, Runnable onReady) {
        new AlertDialog.Builder(context, resourcesProvider)
            .setTitle(getString(R.string.GramEarningsUseTitle))
            .setMessage(AndroidUtilities.replaceTags(formatString(R.string.GramEarningsUseText, formatString(R.string.GiftOnchainGramAmount, GramWallet.formatGrams(available)))))
            .setNegativeButton(getString(R.string.Cancel), null)
            .setPositiveButton(getString(R.string.Proceed), (di, w) -> {
                final BaseFragment host = LaunchActivity.getSafeLastFragment();
                if (host == null) return;
                final TwoStepVerificationActivity passwordFragment = new TwoStepVerificationActivity();
                passwordFragment.setDelegate(1, password -> withdraw(host, available, password, passwordFragment, null, () -> {
                    if (setLoading != null) setLoading.run(true);
                    // over the gift sheet the purchase was started from, not on the screen under it
                    BulletinFactory.global().createSimpleBulletin(R.raw.contact_check, getString(R.string.GramEarningsUseMoving)).show();
                    awaitWallet(currentAccount, needed, System.currentTimeMillis() + PURCHASE_WAIT_MS, 0, arrived -> {
                        if (setLoading != null) setLoading.run(false);
                        if (!arrived) {
                            BulletinFactory.global().createSimpleBulletin(R.raw.error, getString(R.string.GramEarningsUseLate)).setDuration(Bulletin.DURATION_PROLONG).show();
                        } else if (LaunchActivity.getSafeLastFragment() == host && UserConfig.selectedAccount == currentAccount) {
                            onReady.run();
                        } else {
                            // the user went elsewhere during the wait (up to minutes): no confirmation sheet out of
                            // nowhere, the Grams are in the wallet for whenever they return to the gift
                            BulletinFactory.global().createSimpleBulletin(R.raw.contact_check, getString(R.string.GramEarningsUseArrived)).setDuration(Bulletin.DURATION_PROLONG).show();
                        }
                    });
                }));
                passwordFragment.preload(() -> {
                    // over a gift sheet: the password screen opens as a sheet above it
                    final BaseFragment.BottomSheetParams params = new BaseFragment.BottomSheetParams();
                    params.transitionFromLeft = true;
                    params.allowNestedScroll = false;
                    host.showAsSheet(passwordFragment, params);
                });
            })
            .show();
    }

    private static void awaitWallet(int currentAccount, long needed, long deadline, int tick, Utilities.Callback<Boolean> done) {
        final GramWallet wallet = GramWallet.getInstance(currentAccount);
        if (wallet.getBalance() >= needed) {
            done.run(true);
            return;
        }
        if (System.currentTimeMillis() > deadline) {
            done.run(false);
            return;
        }
        if (tick % 5 == 0) {
            wallet.invalidateState(); // the streaming usually reports the balance first
        }
        AndroidUtilities.runOnUIThread(() -> awaitWallet(currentAccount, needed, deadline, tick + 1, done), 2000);
    }

    /**
     * @param amount             the amount shown in the alert and withdrawn, in nanograms
     * @param fallbackToFragment called with the entered password when the direct withdrawal is not enabled for the
     *                           user (FEATURE_DISABLED): the caller may continue with the Fragment withdrawal; null
     *                           shows an explanation instead
     */
    public static void show(BaseFragment fragment, long amount, Utilities.Callback2<TLGen_InputCheckPasswordSRP, TwoStepVerificationActivity> fallbackToFragment) {
        if (fragment == null || fragment.getContext() == null) return;
        new AlertDialog.Builder(fragment.getContext(), fragment.getResourceProvider())
            .setTitle(formatString(R.string.GramEarningsWithdrawTitle, GramWallet.formatGramsWithUnit(amount)))
            .setMessage(withIcons(getString(R.string.GramEarningsWithdrawText)))
            .setNegativeButton(getString(R.string.Cancel), null)
            .setPositiveButton(getString(R.string.GramEarningsWithdrawButton), (di, w) -> {
                final TwoStepVerificationActivity passwordFragment = new TwoStepVerificationActivity();
                passwordFragment.setDelegate(1, password -> withdraw(fragment, amount, password, passwordFragment, fallbackToFragment, null));
                passwordFragment.preload(() -> fragment.presentFragment(passwordFragment));
            })
            .show();
    }

    /** A withdrawal under way, by account: a second "Done" on the password screen must not start another one. */
    private static final boolean[] withdrawing = new boolean[UserConfig.MAX_ACCOUNT_COUNT];

    /** @param onWithdrawn instead of the history animation and the toast: a purchase waits for the Grams */
    private static void withdraw(BaseFragment fragment, long amount, TLGen_InputCheckPasswordSRP password, TwoStepVerificationActivity passwordFragment,
                                 Utilities.Callback2<TLGen_InputCheckPasswordSRP, TwoStepVerificationActivity> fallbackToFragment, Runnable onWithdrawn) {
        final int currentAccount = fragment.getCurrentAccount();
        if (withdrawing[currentAccount]) return;
        withdrawing[currentAccount] = true;
        doWithdraw(fragment, amount, password, passwordFragment, fallbackToFragment, onWithdrawn);
    }

    /**
     * PASSWORD_TOO_FRESH_* / SESSION_TOO_FRESH_*: the same explanation as the Fragment withdrawal gives, over the
     * password screen. False for any other error.
     */
    private static boolean showTooFresh(TLRPC.TL_error error, TwoStepVerificationActivity passwordFragment) {
        if (error == null || error.text == null || !error.text.startsWith("PASSWORD_TOO_FRESH_") && !error.text.startsWith("SESSION_TOO_FRESH_")) return false;
        if (passwordFragment.getContext() == null) return true;
        final android.text.SpannableStringBuilder text = new android.text.SpannableStringBuilder();
        text.append(getString(R.string.WithdrawChannelAlertText));
        text.append("\n\n• ").append(AndroidUtilities.replaceTags(getString(R.string.EditAdminTransferAlertText1)));
        text.append("\n• ").append(AndroidUtilities.replaceTags(getString(R.string.EditAdminTransferAlertText2)));
        text.append("\n\n").append(getString(R.string.EditAdminTransferAlertText3));
        passwordFragment.showDialog(new AlertDialog.Builder(passwordFragment.getContext(), passwordFragment.getResourceProvider())
            .setTitle(getString(R.string.EditAdminTransferAlertTitle))
            .setMessage(text)
            .setPositiveButton(getString(R.string.OK), null)
            .create());
        return true;
    }

    private static void doWithdraw(BaseFragment fragment, long amount, TLGen_InputCheckPasswordSRP password, TwoStepVerificationActivity passwordFragment,
                                   Utilities.Callback2<TLGen_InputCheckPasswordSRP, TwoStepVerificationActivity> fallbackToFragment, Runnable onWithdrawn) {
        final int currentAccount = fragment.getCurrentAccount();
        final ConnectionsManager connections = ConnectionsManager.getInstance(currentAccount);
        final TLMethod_account_getTmpPassword tmpReq = new TLMethod_account_getTmpPassword();
        tmpReq.password = password != null ? password : new TLGen_InputCheckPasswordSRP_inputCheckPasswordEmpty();
        tmpReq.period = 60;
        connections.sendRequest(tmpReq, (tmpResponse, tmpError) -> AndroidUtilities.runOnUIThread(() -> {
            if (tmpError != null) {
                if ("SRP_ID_INVALID".equals(tmpError.text)) {
                    connections.sendRequest(new TLMethod_account_getPassword(), (response2, error2) -> AndroidUtilities.runOnUIThread(() -> {
                        if (error2 == null) {
                            final TLGen_account_Password currentPassword = (TLGen_account_Password) response2;
                            passwordFragment.setCurrentPasswordInfo(null, currentPassword);
                            TwoStepVerificationActivity.initPasswordNewAlgo(currentPassword);
                            doWithdraw(fragment, amount, passwordFragment.getNewSrpPassword(), passwordFragment, fallbackToFragment, onWithdrawn);
                        } else {
                            // or the password screen keeps its progress forever
                            withdrawing[currentAccount] = false;
                            passwordFragment.needHideProgress();
                            BulletinFactory.showError(error2);
                        }
                    }), ConnectionsManager.RequestFlagWithoutLogin);
                    return;
                }
                withdrawing[currentAccount] = false;
                passwordFragment.needHideProgress();
                if (showTooFresh(tmpError, passwordFragment)) return;
                if ("PASSWORD_MISSING".equals(tmpError.text)) {
                    passwordFragment.showDialog(new AlertDialog.Builder(passwordFragment.getContext(), passwordFragment.getResourceProvider())
                        .setTitle(getString(R.string.EditAdminTransferAlertTitle))
                        .setMessage(getString(R.string.GramEarningsWithdrawNoPassword))
                        .setNegativeButton(getString(R.string.Cancel), null)
                        .setPositiveButton(getString(R.string.EditAdminTransferSetPassword), (d, i) ->
                            passwordFragment.presentFragment(new TwoStepVerificationSetupActivity(TwoStepVerificationSetupActivity.TYPE_INTRO, null)))
                        .create());
                    return;
                }
                if (!"PASSWORD_HASH_INVALID".equals(tmpError.text)) {
                    passwordFragment.finishFragment();
                }
                BulletinFactory.showError(tmpError);
                return;
            }
            final TLMethod_payments_withdrawStarsRevenueToWallet req = new TLMethod_payments_withdrawStarsRevenueToWallet();
            req.ton = true; // the server ignores amount and always withdraws the whole available balance
            req.peer = MessagesController.getInstance(currentAccount).getInputPeer(UserConfig.getInstance(currentAccount).getClientUserId());
            req.tmp_password = ((TLGen_account_TmpPassword) tmpResponse).tmp_password;
            connections.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                withdrawing[currentAccount] = false;
                final boolean featureDisabled = error != null && ("API_WITHDRAWAL_FEATURE_DISABLED".equals(error.text) || "FEATURE_DISABLED".equals(error.text));
                if (featureDisabled && fallbackToFragment != null) {
                    fallbackToFragment.run(password, passwordFragment);
                    return;
                }
                passwordFragment.needHideProgress();
                // a fresh password or session is explained over the password screen, which stays for it
                if (showTooFresh(error, passwordFragment)) return;
                passwordFragment.finishFragment();
                if (error != null) {
                    final int textRes;
                    if (error.text != null && error.text.startsWith("FLOOD_WAIT")) {
                        BulletinFactory.global().createSimpleBulletin(R.raw.error, getString(R.string.FloodWait)).show();
                        return;
                    }
                    if (error.text != null && error.text.startsWith("TMP_PASSWORD")) {
                        // the temporary password ran out or wasn't taken: the password has to be entered again
                        BulletinFactory.global().createSimpleBulletin(R.raw.error, getString(R.string.GramEarningsWithdrawTryAgain)).show();
                        return;
                    }
                    switch (error.text) {
                        case "WALLET_CREATING":        textRes = R.string.GiftOnchainErrorWalletCreating; break;
                        case "WALLET_UNAVAILABLE":     textRes = R.string.GiftOnchainErrorWalletUnavailableFixed; break;
                        case "STARS_REVENUE_ONLY_TON": textRes = R.string.GramEarningsWithdrawOnlyTon; break;
                        case "AVAILABLE_BALANCE_TOO_SMALL":
                        case "AMOUNT_TOO_SMALL":       textRes = R.string.GramEarningsWithdrawNothing; break;
                        case "API_WITHDRAWAL_FEATURE_DISABLED":
                        case "FEATURE_DISABLED":       textRes = R.string.GramEarningsWithdrawUnavailable; break;
                        default:                       textRes = 0;
                    }
                    if (textRes != 0) {
                        // a purchase's withdrawal is started over a gift sheet: the toast goes over it
                        (onWithdrawn != null ? BulletinFactory.global() : BulletinFactory.of(fragment)).createSimpleBulletin(R.raw.error, getString(textRes)).show();
                    } else {
                        BulletinFactory.showError(error);
                    }
                    return;
                }
                if (onWithdrawn != null) {
                    onWithdrawn.run();
                } else {
                    // true is "initiated", not sent: the row is followed until the blockchain confirms it, the toast
                    // comes then. The Gram Earnings screen draws it as a wallet transfer "Sending…" meanwhile; started
                    // from the stats screen its id is remembered the same way, so the history shows a wallet transfer
                    // and not a Fragment withdrawal
                    track(fragment, amount);
                    if (fallbackToFragment != null) {
                        StarsController.getTonInstance(currentAccount).invalidateTransactions(true);
                    }
                }
                StarsController.getTonInstance(currentAccount).invalidateBalance();
                BotStarsController.getInstance(currentAccount).invalidateTransactions(UserConfig.getInstance(currentAccount).getClientUserId(), true);
                BotStarsController.getInstance(currentAccount).getTONRevenueStats(UserConfig.getInstance(currentAccount).getClientUserId(), true);
                GramWallet.getInstance(currentAccount).invalidateState();
            }));
        }));
    }

    private static void showSent(BaseFragment fragment, long amount) {
        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check,
            formatString(R.string.GramEarningsWithdrawSent, GramWallet.formatGramsWithUnit(amount)),
            withIcons(getString(R.string.GramEarningsWithdrawSentText)),
            getString(R.string.Open), () -> fragment.presentFragment(new WalletActivity())
        ).setDuration(Bulletin.DURATION_PROLONG).show();
    }

    // ===== Earnings history =====
    //
    // The server lists a withdrawal to the wallet like a Fragment withdrawal (starsTransactionPeerFragment, pending
    // until the blockchain confirms it) and gives no address. The client knows which rows it started: the first new
    // outgoing Fragment row after a successful call is that withdrawal, its id is kept to draw it as a wallet
    // transfer later too. Rows withdrawn from another device stay Fragment rows.

    private static final String PREF_WALLET_WITHDRAWS = "gram_earnings_wallet_withdraws";
    private static final int MAX_REMEMBERED = 100;
    /** How much earlier than the call the server may date the row: clocks of the client and the server differ. */
    private static final int MATCH_SLACK_SECONDS = 120;
    private static final long TRACK_MS = 10 * 60 * 1000L;
    private static final long POLL_MS = 4000;
    private static final String ID_PREFIX = "earnings:";

    private static final class Tracked {
        final int account;
        final String key;
        final long amount;
        final int startedAt;
        final long startedMs = System.currentTimeMillis();
        final java.lang.ref.WeakReference<BaseFragment> fragment;
        String serverId;
        boolean confirmed;

        Tracked(int account, long amount, BaseFragment fragment) {
            this.account = account;
            this.amount = amount;
            this.key = Long.toHexString(Utilities.random.nextLong());
            this.startedAt = ConnectionsManager.getInstance(account).getCurrentTime();
            this.fragment = new java.lang.ref.WeakReference<>(fragment);
        }

        boolean expired() {
            return System.currentTimeMillis() - startedMs > TRACK_MS;
        }
    }

    private static final Tracked[] tracked = new Tracked[UserConfig.MAX_ACCOUNT_COUNT];
    @SuppressWarnings("unchecked")
    private static final java.util.HashSet<String>[] remembered = new java.util.HashSet[UserConfig.MAX_ACCOUNT_COUNT];

    private static void track(BaseFragment fragment, long amount) {
        final int account = fragment.getCurrentAccount();
        final Tracked t = tracked[account] = new Tracked(account, amount, fragment);
        notifyHistory(account);
        AndroidUtilities.runOnUIThread(() -> poll(t), 1000);
    }

    private static java.util.HashSet<String> remembered(int account) {
        if (remembered[account] == null) {
            remembered[account] = new java.util.HashSet<>(MessagesController.getMainSettings(account).getStringSet(PREF_WALLET_WITHDRAWS, java.util.Collections.emptySet()));
        }
        return remembered[account];
    }

    private static void remember(int account, String id) {
        final java.util.HashSet<String> ids = remembered(account);
        if (!ids.add(id)) return;
        if (ids.size() > MAX_REMEMBERED) {
            // ids are opaque: drop arbitrary old ones, recent withdrawals are the ones on screen
            final java.util.Iterator<String> it = ids.iterator();
            while (ids.size() > MAX_REMEMBERED && it.hasNext()) {
                if (!it.next().equals(id)) it.remove();
            }
        }
        MessagesController.getMainSettings(account).edit().putStringSet(PREF_WALLET_WITHDRAWS, new java.util.HashSet<>(ids)).apply();
    }

    private static boolean isCandidate(Tracked t, TL_stars.StarsTransaction tx) {
        return tx != null && tx.id != null && tx.peer instanceof TLGen_StarsTransactionPeer_starsTransactionPeerFragment
            && tx.amount != null && tx.amount.amount < 0 && tx.date >= t.startedAt - MATCH_SLACK_SECONDS
            && !remembered(t.account).contains(tx.id);
    }

    /** Polls the first page of the history until the server row of the withdrawal is confirmed. */
    private static void poll(Tracked t) {
        if (tracked[t.account] != t || t.confirmed) return;
        if (t.expired()) {
            tracked[t.account] = null;
            notifyHistory(t.account);
            return;
        }
        final TLMethod_payments_getStarsTransactions req = new TLMethod_payments_getStarsTransactions();
        req.ton = true;
        req.peer = new TLGen_InputPeer_inputPeerSelf();
        req.offset = "";
        req.limit = 10;
        ConnectionsManager.getInstance(t.account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (tracked[t.account] != t) return;
            if (res instanceof TLGen_payments_StarsStatus) {
                final TLGen_payments_StarsStatus status = (TLGen_payments_StarsStatus) res;
                MessagesController.getInstance(t.account).putUsers(status.users, false);
                MessagesController.getInstance(t.account).putChats(status.chats, false);
                TL_stars.StarsTransaction row = null;
                for (TL_stars.StarsTransaction tx : status.history) {
                    if (t.serverId != null ? t.serverId.equals(tx.id) : isCandidate(t, tx)) {
                        row = tx;
                        break;
                    }
                }
                if (row != null) {
                    if (t.serverId == null) {
                        t.serverId = row.id;
                        remember(t.account, row.id);
                    }
                    putRow(t.account, row);
                    if (!row.pending) {
                        t.confirmed = true;
                        onConfirmed(t);
                        return;
                    }
                }
            }
            AndroidUtilities.runOnUIThread(() -> poll(t), POLL_MS);
        }));
    }

    /** Puts the fresh server row into the loaded history in place, without reloading it: the row keeps its cell. */
    private static void putRow(int account, TL_stars.StarsTransaction row) {
        final StarsController c = StarsController.getTonInstance(account);
        for (int type : new int[] { StarsController.ALL_TRANSACTIONS, StarsController.OUTGOING_TRANSACTIONS }) {
            final java.util.ArrayList<TL_stars.StarsTransaction> list = c.transactions[type];
            boolean replaced = false;
            for (int i = 0; i < list.size(); ++i) {
                if (row.id.equals(list.get(i).id)) {
                    list.set(i, row);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) list.add(0, row);
        }
        notifyHistory(account);
    }

    private static void onConfirmed(Tracked t) {
        StarsController.getTonInstance(t.account).invalidateBalance();
        BotStarsController.getInstance(t.account).getTONRevenueStats(UserConfig.getInstance(t.account).getClientUserId(), true);
        GramWallet.getInstance(t.account).invalidateState();
        final BaseFragment fragment = t.fragment.get();
        if (fragment != null && fragment.getParentActivity() != null && org.telegram.ui.LaunchActivity.getLastFragment() == fragment) {
            showSent(fragment, t.amount);
        }
    }

    private static void notifyHistory(int account) {
        org.telegram.messenger.NotificationCenter.getInstance(account).postNotificationName(org.telegram.messenger.NotificationCenter.starTransactionsLoaded);
    }

    /**
     * Adds the Gram Earnings history of the own account: withdrawals to the wallet as wallet transfers (the one
     * just started on top while the server has not listed it yet), the rest as usual.
     */
    public static void fillHistory(int account, int type, java.util.List<TL_stars.StarsTransaction> transactions,
                                   java.util.ArrayList<org.telegram.ui.Components.UItem> items, TransactionCell.SmartWalletAddressFormatter formatter) {
        final Tracked t = tracked[account];
        final String address = GramWallet.getInstance(account).getAddress();
        formatter.clear();
        formatter.add(address);
        formatter.done();
        if (t != null && t.serverId == null && !t.expired() && type != StarsController.INCOMING_TRANSACTIONS) {
            final TL_wallet.walletTransaction placeholder = new TL_wallet.walletTransaction();
            placeholder.id = ID_PREFIX + t.key;
            placeholder.pending = true;
            placeholder.amount = t.amount;
            placeholder.date = t.startedAt;
            placeholder.peer = new TransactionCell.EarningsWithdrawPeer(address);
            items.add(TransactionCell.Factory.of(placeholder, formatter));
        }
        final java.util.HashSet<String> ids = remembered(account);
        for (TL_stars.StarsTransaction tx : transactions) {
            if (tx.id != null && (ids.contains(tx.id) || t != null && tx.id.equals(t.serverId)) && tx.amount != null) {
                final TL_wallet.walletTransaction row = new TL_wallet.walletTransaction();
                // the same id as the placeholder: the row keeps its cell when the server lists it
                row.id = ID_PREFIX + (t != null && tx.id.equals(t.serverId) ? t.key : tx.id);
                row.pending = tx.pending && !tx.failed;
                row.failed = tx.failed;
                row.amount = Math.abs(tx.amount.amount);
                row.date = tx.date;
                row.peer = new TransactionCell.EarningsWithdrawPeer(address);
                items.add(TransactionCell.Factory.of(row, formatter));
            } else {
                items.add(StarsIntroActivity.StarsTransactionView.Factory.asTransaction(tx, false));
            }
        }
    }
}
