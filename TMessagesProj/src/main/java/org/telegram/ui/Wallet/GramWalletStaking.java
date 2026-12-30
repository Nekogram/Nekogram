package org.telegram.ui.Wallet;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.tlgen.*;

import java.util.ArrayList;

/**
 * Gram staking (liquid staking through a pool): the position from wallet.getStakingInfo and the stake / unstake sends.
 * All amounts are nanos. The server caches the pool's snapshot for a couple of minutes, so after a send the info is
 * polled until it changes instead of being updated by the client.
 */
public class GramWalletStaking {

    /** The pool stakes the attached amount less this; the rest is its gas reserve, returned. */
    public static final long STAKE_GAS_RESERVE = 1_000_000_000L;
    /** What stake_all leaves in the wallet (the deposit's own fee, then enough for an unstake-all). */
    public static final long STAKE_ALL_RESERVE = 60_000_000L;
    /** The smallest amount the screen lets one stake (the pool takes anything above its gas reserve). */
    public static final long MIN_STAKE = 1_000_000_000L;
    /** The smallest amount the screen lets one unstake while not withdrawing all. */
    public static final long MIN_UNSTAKE = 100_000_000L;
    /** What an unstake attaches: the burn's fee, its remainder returned; the server's value is what is sent. */
    public static final long UNSTAKE_VALUE = 1_050_000_000L;
    /** A prepared unstake asking for more than this is not signed. */
    private static final long UNSTAKE_VALUE_LIMIT = 1_500_000_000L;
    /**
     * Room for the network fee on top of the attached value (a wallet message costs well under a thousandth of a Gram).
     * Small enough for what stake_all leaves: its reserve plus the returned gas reserve pay for an unstake-all.
     */
    public static final long FEE_RESERVE = 5_000_000L;

    private static final long FRESH_MS = 60_000;
    /** After a failed request: every update of the wallet asks for the info, and a failing one must not go out each time. */
    private static final long RETRY_MS = 15_000;
    private static final long[] POLL_DELAYS_MS = {4_000, 10_000, 30_000, 60_000, 120_000};
    private static final long[] SETTLE_DELAYS_MS = {3_000, 8_000, 15_000, 35_000, 60_000};
    /** Fees and the pool's rounding: a balance this close to the expected one has got the operation. */
    private static final long SETTLE_TOLERANCE = 100_000_000L;
    private static final long ROUND_CLOSE_DELAY_MS = 30_000;
    /** How old the server's snapshot of the pool can be. */
    private static final int SNAPSHOT_AGE = 150;
    /** A change of the position smaller than this is the pool's accrual, not the operation being followed. */
    private static final long POLL_CHANGE_MIN = 10_000_000L;

    private static final GramWalletStaking[] instances = new GramWalletStaking[UserConfig.MAX_ACCOUNT_COUNT];

    public static GramWalletStaking getInstance(int account) {
        GramWalletStaking instance = instances[account];
        if (instance == null) {
            synchronized (GramWalletStaking.class) {
                instance = instances[account];
                if (instance == null) {
                    instances[account] = instance = new GramWalletStaking(account);
                }
            }
        }
        return instance;
    }

    public final int currentAccount;
    private TL_wallet.walletStakingInfo info;
    private long loadedAt;
    private long failedAt;
    private int requestId = -1;

    private TL_wallet.walletStakingInfo pollBase;
    private int pollStep = -1;
    private final Runnable pollRunnable = this::poll;
    private final Runnable roundClosed = this::onRoundClosed;
    private int scheduledRoundClose;
    /** Server time when the position was last seen with nothing pending: withdrawal requests before it are paid. */
    private int noPendingSince;
    /** A wallet.stake / wallet.unstake is in flight: it ends in a signed send or an error. */
    private boolean preparing;
    /** The total shown while a sent operation is followed, -1 when none is. */
    private long heldTotal = -1;
    /** The free balance when the followed send began, and how much the changed position must have moved it. */
    private long sendBalance;
    private long expectedShift;
    /** The position has changed and the free balance hasn't followed it yet, -1 otherwise. */
    private int settleStep = -1;
    private final Runnable settleRunnable = this::settle;
    private final NotificationCenter.NotificationCenterDelegate walletObserver = (id, account, args) -> {
        if (settleStep >= 0 && isSettled()) stopSettling();
    };
    /** The stake or unstake the server is asked to prepare; another number once that one is dropped. */
    private int prepareToken;
    private int prepareRequestId = -1;
    private Runnable prepareRetry;

    private GramWalletStaking(int account) {
        currentAccount = account;
        info = readCache();
        noPendingSince = prefs().getInt("no_pending_since", 0);
    }

    /** Whether staking is shown at all: the server sends the key only while the wallet is ready. */
    public boolean isEnabled() {
        return MessagesController.getInstance(currentAccount).config.walletStaking.get() && GramWallet.getInstance(currentAccount).isReady();
    }

    /** The last known position, null until the first answer (the cached one from the last run included). */
    public TL_wallet.walletStakingInfo getInfo() {
        return isEnabled() ? info : null;
    }

    /** The staked part of the wallet's funds, 0 while it isn't known. */
    public long getStaked() {
        final TL_wallet.walletStakingInfo info = getInfo();
        return info == null ? 0 : Math.max(0, info.staked);
    }

    /** The server's forecast for the next 30 days, 0 while it has sent none: it is never worked out here. */
    public long getMonthlyProfit() {
        final TL_wallet.walletStakingInfo info = getInfo();
        return info != null && info.hasMonthlyProfit() ? Math.max(0, info.monthly_profit) : 0;
    }

    /**
     * Free + staked Grams: what the balance is shown as. Only {@link GramWallet#getBalance()} can be spent.
     * While a stake or unstake is followed the two parts change at different moments (the balance at once, the
     * position with the server's next snapshot, or the other way round), and their sum would drop or double for that
     * time: the total stays what it was when the send began until both have changed.
     */
    public long getTotalBalance() {
        if ((pollStep >= 0 || settleStep >= 0) && heldTotal >= 0 && isEnabled()) {
            return heldTotal;
        }
        return GramWallet.getInstance(currentAccount).getBalance() + getStaked();
    }

    /** Everything that is the wallet's: the total and the withdrawal still waiting for its payout. */
    public long getAllFunds() {
        final TL_wallet.walletStakingInfo info = getInfo();
        return getTotalBalance() + (info == null ? 0 : Math.max(0, info.pending_ton));
    }

    public boolean hasPosition() {
        final TL_wallet.walletStakingInfo info = getInfo();
        return info != null && (info.staked > 0 || info.pending_ton > 0);
    }

    /** Pending payout and the round hasn't closed yet. */
    public boolean hasPendingPayout() {
        final TL_wallet.walletStakingInfo info = getInfo();
        return info != null && info.pending_ton > 0;
    }

    /**
     * A withdrawal request whose payout is still in pending_ton. pending_ton is a total, so the rows get no amount, only
     * the countdown: all requests made since the position last had nothing pending wait for the same round.
     */
    public boolean isAwaitingPayout(TL_wallet.walletTransaction t) {
        if (t == null || !(t.peer instanceof TL_wallet.walletTransactionPeerStaking)) return false;
        if (((TL_wallet.walletTransactionPeerStaking) t.peer).action != TLGen_WalletStakingAction.walletStakingActionWithdrawPending) return false;
        return hasPendingPayout() && t.date >= noPendingSince;
    }

    /** 44:24, or 1:05:09 from an hour on. */
    public static String formatCountdown(int seconds) {
        seconds = Math.max(0, seconds);
        final int h = seconds / 3600, m = seconds / 60 % 60, s = seconds % 60;
        return h > 0 ? String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s) : String.format(java.util.Locale.US, "%d:%02d", m, s);
    }

    /** Seconds until the current round closes, 0 once it has. */
    public int secondsToRoundClose() {
        final TL_wallet.walletStakingInfo info = getInfo();
        if (info == null || info.round_closes_at <= 0) return 0;
        return Math.max(0, info.round_closes_at - ConnectionsManager.getInstance(currentAccount).getCurrentTime());
    }

    /** A stake or unstake is being prepared or was just sent: the position is about to change, so new operations wait. */
    public boolean isUpdating() {
        return preparing || pollStep >= 0 || GramWallet.getInstance(currentAccount).hasPendingStaking();
    }

    /** Whether the info came from the server at or after {@code elapsedRealtime} (the cached one from the last run never did). */
    public boolean loadedSince(long elapsedRealtime) {
        return info != null && loadedAt > 0 && loadedAt >= elapsedRealtime;
    }

    public static void cleanup(int account) {
        final GramWalletStaking instance = instances[account];
        if (instance != null) instance.reset();
        // also when staking was never touched in this run: the next account of this slot must not read this position
        prefs(account).edit().clear().apply();
    }

    private void reset() {
        if (requestId >= 0) {
            ConnectionsManager.getInstance(currentAccount).cancelRequest(requestId, true);
            requestId = -1;
        }
        dropPrepare();
        AndroidUtilities.cancelRunOnUIThread(pollRunnable);
        AndroidUtilities.cancelRunOnUIThread(roundClosed);
        pollStep = -1;
        pollBase = null;
        stopSettling();
        heldTotal = -1;
        scheduledRoundClose = 0;
        preparing = false;
        info = null;
        loadedAt = 0;
        failedAt = 0;
        noPendingSince = 0;
        loadWaiters.clear();
        prefs().edit().clear().apply();
    }

    private final ArrayList<Runnable> loadWaiters = new ArrayList<>();

    /** Runs once a fresh info is here or its request has failed, at once when there is nothing to ask for. */
    public void whenLoaded(Runnable callback) {
        load(false);
        if (requestId < 0) {
            callback.run();
            return;
        }
        loadWaiters.add(callback);
    }

    public void load(boolean force) {
        if (!isEnabled() || requestId >= 0) return;
        if (!force && info != null && SystemClock.elapsedRealtime() - loadedAt < FRESH_MS) return;
        if (!force && failedAt > 0 && SystemClock.elapsedRealtime() - failedAt < RETRY_MS) return;
        requestId = ConnectionsManager.getInstance(currentAccount).sendRequestTyped(new TLMethod_wallet_getStakingInfo(), AndroidUtilities::runOnUIThread, (res, err) -> {
            requestId = -1;
            failedAt = res != null ? 0 : SystemClock.elapsedRealtime();
            if (res != null) {
                setInfo(res);
            } else if (err != null) {
                FileLog.e("wallet staking: getStakingInfo " + err.text);
                if ("WALLET_STAKING_DISABLED".equals(err.text) || "WALLET_CREATING".equals(err.text) || "WALLET_UNAVAILABLE".equals(err.text)) {
                    setInfo(null);
                }
            }
            final ArrayList<Runnable> waiters = new ArrayList<>(loadWaiters);
            loadWaiters.clear();
            for (Runnable waiter : waiters) waiter.run();
        });
    }

    private void setInfo(TL_wallet.walletStakingInfo res) {
        final long previousPending = info != null ? info.pending_ton : 0;
        info = res;
        loadedAt = SystemClock.elapsedRealtime();
        writeCache(res);
        // while a send is being followed the server's snapshot may still predate it, and a request made elsewhere may be
        // newer than the snapshot too
        if (res != null && res.pending_ton <= 0 && pollStep < 0) {
            noPendingSince = Math.max(noPendingSince, ConnectionsManager.getInstance(currentAccount).getCurrentTime() - SNAPSHOT_AGE);
            prefs().edit().putInt("no_pending_since", noPendingSince).apply();
        }
        if (res != null && previousPending > 0 && res.pending_ton < previousPending) {
            // a payout arrived: the balance changed with it
            GramWallet.getInstance(currentAccount).invalidateState();
        }
        scheduleRoundClose();
        if (pollStep >= 0 && changed(pollBase, res)) {
            // what left the position and isn't a pending payout is in the free balance, and the reverse
            stopPolling(res == null || pollBase == null ? 0 : (pollBase.staked - res.staked) + (pollBase.pending_ton - res.pending_ton));
        }
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.walletStakingUpdate);
    }

    private static boolean changed(TL_wallet.walletStakingInfo a, TL_wallet.walletStakingInfo b) {
        if (a == null || b == null) return a != b;
        return Math.abs(a.staked - b.staked) >= POLL_CHANGE_MIN || a.pending_ton != b.pending_ton || Math.abs(a.available - b.available) >= POLL_CHANGE_MIN;
    }

    /** Polls the info with growing pauses until it differs from what it was when the send started. */
    public void pollAfterSend(TL_wallet.walletStakingInfo base) {
        AndroidUtilities.cancelRunOnUIThread(pollRunnable);
        if (pollStep < 0) {
            heldTotal = getTotalBalance();
            sendBalance = heldTotal - getStaked();
            stopSettling();
        }
        pollBase = base;
        pollStep = 0;
        AndroidUtilities.runOnUIThread(pollRunnable, POLL_DELAYS_MS[0]);
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.walletStakingUpdate);
    }

    private void poll() {
        if (pollStep < 0) return;
        load(true);
        pollStep++;
        if (pollStep >= POLL_DELAYS_MS.length) {
            stopPolling(0);
            return;
        }
        AndroidUtilities.runOnUIThread(pollRunnable, POLL_DELAYS_MS[pollStep]);
    }

    /** {@code shift}: how much the position's change must move the free balance, 0 when the position stayed. */
    private void stopPolling(long shift) {
        AndroidUtilities.cancelRunOnUIThread(pollRunnable);
        pollStep = -1;
        pollBase = null;
        expectedShift = shift;
        if (heldTotal >= 0 && Math.abs(shift) > SETTLE_TOLERANCE && !isSettled()) {
            settleStep = 0;
            NotificationCenter.getInstance(currentAccount).addObserver(walletObserver, NotificationCenter.walletUpdate);
            GramWallet.getInstance(currentAccount).invalidateState();
            AndroidUtilities.runOnUIThread(settleRunnable, SETTLE_DELAYS_MS[0]);
        } else {
            heldTotal = -1;
        }
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.walletStakingUpdate);
    }

    private boolean isSettled() {
        return Math.abs(GramWallet.getInstance(currentAccount).getBalance() - sendBalance - expectedShift) <= SETTLE_TOLERANCE;
    }

    /** Asks for the wallet's state with growing pauses until the free balance has the position's change. */
    private void settle() {
        if (settleStep < 0) return;
        settleStep++;
        if (isSettled() || settleStep >= SETTLE_DELAYS_MS.length) {
            stopSettling();
            return;
        }
        GramWallet.getInstance(currentAccount).invalidateState();
        AndroidUtilities.runOnUIThread(settleRunnable, SETTLE_DELAYS_MS[settleStep]);
    }

    private void stopSettling() {
        if (settleStep < 0) return;
        AndroidUtilities.cancelRunOnUIThread(settleRunnable);
        settleStep = -1;
        NotificationCenter.getInstance(currentAccount).removeObserver(walletObserver, NotificationCenter.walletUpdate);
        if (pollStep < 0) {
            heldTotal = -1;
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.walletStakingUpdate);
        }
    }

    private void scheduleRoundClose() {
        if (info == null || info.pending_ton <= 0 || info.round_closes_at <= 0) {
            AndroidUtilities.cancelRunOnUIThread(roundClosed);
            scheduledRoundClose = 0;
            return;
        }
        if (scheduledRoundClose == info.round_closes_at) return;
        scheduledRoundClose = info.round_closes_at;
        AndroidUtilities.cancelRunOnUIThread(roundClosed);
        final long delay = secondsToRoundClose() * 1000L + ROUND_CLOSE_DELAY_MS;
        AndroidUtilities.runOnUIThread(roundClosed, delay);
    }

    private void onRoundClosed() {
        scheduledRoundClose = 0;
        load(true);
        GramWallet.getInstance(currentAccount).invalidateState();
    }

    /** The pending payout as a transaction sheet's subject: not a history row, the amount is pending_ton. */
    public static class PendingPayoutPeer extends TL_wallet.walletTransactionPeerStaking {
        public PendingPayoutPeer() {
            action = TLGen_WalletStakingAction.walletStakingActionWithdraw;
        }
    }

    public TL_wallet.walletTransaction pendingPayoutTransaction() {
        final TL_wallet.walletStakingInfo info = getInfo();
        if (info == null || info.pending_ton <= 0) return null;
        final TL_wallet.walletTransaction t = new TL_wallet.walletTransaction();
        t.peer = new PendingPayoutPeer();
        t.incoming = true;
        t.amount = info.pending_ton;
        return t;
    }

    // ---- sends

    /**
     * Stakes {@code amount} (what goes into the pool): the message attaches it plus the pool's gas reserve, which the
     * pool returns. {@code all}: the server attaches the whole fresh balance less its reserve.
     */
    public void stake(long amount, boolean all, Utilities.Callback<String> whenSent) {
        final TLMethod_wallet_stake req = new TLMethod_wallet_stake();
        req.stake_all = all;
        req.amount = all ? 0 : amount + STAKE_GAS_RESERVE;
        final long balance = GramWallet.getInstance(currentAccount).getBalance();
        prepare(req, true, prepared -> {
            if (all ? prepared.value > balance || prepared.value <= STAKE_GAS_RESERVE : prepared.value != req.amount) {
                return "WALLET_STAKING_PREPARED_MISMATCH";
            }
            return null;
        }, prepared -> TLGen_WalletStakingAction.walletStakingActionDeposit, prepared -> -(prepared.value - STAKE_GAS_RESERVE), whenSent);
    }

    /** Withdraws {@code amount} of the position ({@code all}: the whole of it, which keeps growing). */
    public void unstake(long amount, boolean all, Utilities.Callback<String> whenSent) {
        final TLMethod_wallet_unstake req = new TLMethod_wallet_unstake();
        req.withdraw_all = all;
        req.amount = all ? 0 : amount;
        prepare(req, true, prepared -> prepared.value <= 0 || prepared.value > UNSTAKE_VALUE_LIMIT ? "WALLET_STAKING_PREPARED_MISMATCH" : null,
            prepared -> TLGen_WalletStakingAction.walletStakingActionWithdrawPending, prepared -> 0, whenSent);
    }

    private interface Check {
        String run(TLGen_wallet_StakingPrepared prepared);
    }

    private interface ActionOf {
        TLGen_WalletStakingAction run(TLGen_wallet_StakingPrepared prepared);
    }

    private interface AmountOf {
        long run(TLGen_wallet_StakingPrepared prepared);
    }

    /**
     * Drops a stake or unstake the server hasn't prepared yet, when its screen is left: an answer that comes later,
     * maybe hours later once the network is back, must not be signed with nobody looking. False when there is nothing
     * to drop, the wallet having the message already included.
     */
    public boolean cancelPrepare() {
        if (prepareRequestId < 0 && prepareRetry == null) {
            return false;
        }
        dropPrepare();
        preparing = false;
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.walletStakingUpdate);
        return true;
    }

    private void dropPrepare() {
        prepareToken++;
        if (prepareRequestId >= 0) {
            ConnectionsManager.getInstance(currentAccount).cancelRequest(prepareRequestId, true);
            prepareRequestId = -1;
        }
        if (prepareRetry != null) {
            AndroidUtilities.cancelRunOnUIThread(prepareRetry);
            prepareRetry = null;
        }
    }

    private void prepare(org.telegram.tgnet.TLMethod<TLGen_wallet_StakingPrepared> req, boolean retry, Check check, ActionOf action, AmountOf amount, Utilities.Callback<String> sent) {
        if (retry) {
            if (isUpdating()) {
                sent.run("WALLET_STAKING_BUSY");
                return;
            }
            preparing = true;
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.walletStakingUpdate);
        }
        final Utilities.Callback<String> whenSent = error -> {
            preparing = false;
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.walletStakingUpdate);
            sent.run(error);
        };
        final int token = ++prepareToken;
        prepareRequestId = ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (prepared, err) -> {
            if (token != prepareToken) {
                return;
            }
            prepareRequestId = -1;
            if (err != null || prepared == null) {
                final String error = err != null ? err.text : "NULL_RESPONSE";
                if (retry && "WALLET_STAKING_POOL_UNREACHABLE".equals(error)) {
                    prepareRetry = () -> {
                        prepareRetry = null;
                        prepare(req, false, check, action, amount, sent);
                    };
                    AndroidUtilities.runOnUIThread(prepareRetry, 1500);
                    return;
                }
                whenSent.run(error);
                return;
            }
            final String mismatch = check.run(prepared);
            if (mismatch != null) {
                FileLog.e("wallet staking: prepared value " + prepared.value + " refused");
                whenSent.run(mismatch);
                return;
            }
            final GramWallet wallet = GramWallet.getInstance(currentAccount);
            if (wallet.hasPendingOutgoing()) {
                // the balance the checks use doesn't include that send yet
                whenSent.run("WALLET_STAKING_TRANSFER_PENDING");
                return;
            }
            if (prepared.value + FEE_RESERVE > wallet.getBalance()) {
                // mode 3 ignores errors: an inner message the balance can't pay would be signed and silently dropped
                whenSent.run("WALLET_STAKING_BALANCE_LOW");
                return;
            }
            final GramWallet.PreparedMessage message = new GramWallet.PreparedMessage(prepared.destination, prepared.value, prepared.body, null, GramWallet.PreparedMessage.MODE_DEFAULT)
                .withPendingStaking(action.run(prepared), amount.run(prepared));
            final TL_wallet.walletStakingInfo base = info;
            wallet.sendPreparedMessage(message, whenSent, success -> {
                if (success) {
                    pollAfterSend(base);
                } else {
                    stopPolling(0);
                    load(true);
                }
                wallet.invalidateState();
            }, () -> pollAfterSend(base));
        });
    }

    // ---- cache

    private SharedPreferences prefs() {
        return prefs(currentAccount);
    }

    private static SharedPreferences prefs(int account) {
        return ApplicationLoader.applicationContext.getSharedPreferences("wallet_staking_" + account, Context.MODE_PRIVATE);
    }

    private TL_wallet.walletStakingInfo readCache() {
        try {
            // the file is the slot's: a position left by the slot's previous account is not this one's
            final long userId = UserConfig.getInstance(currentAccount).getClientUserId();
            if (prefs().getLong("user_id", 0) != userId) {
                prefs().edit().clear().putLong("user_id", userId).apply();
                return null;
            }
            final String hex = prefs().getString("info", null);
            if (TextUtils.isEmpty(hex)) return null;
            final SerializedData data = new SerializedData(Utilities.hexToBytes(hex));
            final TL_wallet.walletStakingInfo result = TL_wallet.walletStakingInfo.TLdeserialize(data, data.readInt32(false), false);
            data.cleanup();
            return result;
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    private void writeCache(TL_wallet.walletStakingInfo value) {
        if (value == null) {
            prefs().edit().remove("info").apply();
            return;
        }
        final SerializedData data = new SerializedData(value.getObjectSize());
        value.serializeToStream(data);
        prefs().edit().putString("info", Utilities.bytesToHex(data.toByteArray())).putLong("user_id", UserConfig.getInstance(currentAccount).getClientUserId()).apply();
        data.cleanup();
    }

    /** Errors of wallet.stake / wallet.unstake and of the checks above as text, null for the generic error bulletin. */
    public static CharSequence errorText(String error) {
        if (error == null) return null;
        switch (error) {
            case "WALLET_STAKE_AMOUNT_TOO_SMALL":
                return LocaleController.getString(R.string.WalletStakingErrorTooSmall);
            case "WALLET_UNSTAKE_AMOUNT_TOO_SMALL":
                return LocaleController.getString(R.string.WalletUnstakingErrorTooSmall);
            case "WALLET_STAKING_DEPOSITS_CLOSED":
                return LocaleController.getString(R.string.WalletStakingErrorDepositsClosed);
            case "WALLET_STAKING_POOL_HALTED":
                return LocaleController.getString(R.string.WalletStakingErrorHalted);
            case "WALLET_STAKING_POOL_UNREACHABLE":
                return LocaleController.getString(R.string.WalletStakingErrorUnreachable);
            case "WALLET_STAKING_NOTHING":
                return LocaleController.getString(R.string.WalletStakingErrorNothing);
            case "WALLET_STAKING_BALANCE_LOW":
                return LocaleController.getString(R.string.WalletStakingErrorBalanceLow);
            case "WALLET_STAKING_DISABLED":
                return LocaleController.getString(R.string.WalletStakingErrorDisabled);
            case "WALLET_STAKING_PREPARED_MISMATCH":
                return LocaleController.getString(R.string.WalletStakingErrorMismatch);
            case "WALLET_STAKING_TRANSFER_PENDING":
                return LocaleController.getString(R.string.WalletStakingWaitTransfer);
            case "WALLET_STAKING_BUSY":
                return LocaleController.getString(R.string.WalletStakingUpdating);
            case "WALLET_CREATING":
                return LocaleController.getString(R.string.GiftOnchainErrorWalletCreating);
            case "WALLET_UNAVAILABLE":
                return LocaleController.getString(R.string.WalletStakingErrorWalletUnavailable);
        }
        return null;
    }
}
