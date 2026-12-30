package org.telegram.ui.Wallet;

import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.messenger.PasskeysController.ktxCallback;
import static org.telegram.ui.web.BotWebViewContainer.obj;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.voip.ConferenceCall;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.TypefaceSpan;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.PasscodeActivity;
import org.telegram.ui.Stars.StarsIntroActivity;
import org.telegram.utils.json.SafeJson;

import java.lang.ref.WeakReference;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

public class GramWallet implements GramWalletStreaming.IGramWalletStreamingSubscriber {

    public final int currentAccount;
    private WalletEngine2 engine;

    WalletEngine2 tonConnectEngine() { return engine; }
    public GramWalletStorage storage;
    private String engineAddress;
    private TLGen_WalletState state;
    private TLGen_Update_updateWalletGaslessInfo gasless;
    public final GramWalletTonConnect tonConnect;
    public final CurrenciesController currencies;
    private Boolean hasWaltBalance;
    private String waltBalanceLink;

    private long serverBalanceReceivedTime;
    private long streamingBalanceReceivedTime;
    private boolean balanceFromStreaming;

    private boolean usePasscodeSetting;

    private TransactionsList transactions;
    private CollectiblesList nfts;
    private ArrayList<TL_wallet.walletTransaction> pendingTransactions = new ArrayList<>();
    private final HashMap<TL_wallet.walletTransaction, Utilities.Callback<Boolean>> completionCallbacks = new HashMap<>();
    /** Run once the server took the signed message (sendTransfer succeeded): it is out, never to be signed again. */
    private final HashMap<TL_wallet.walletTransaction, Runnable> broadcastCallbacks = new HashMap<>();
    private ArrayList<PendingDisableBackup> pendingDisableBackups = new ArrayList<>();

    private class PendingDisableBackup {
        public String msg_hash;
        public SecretPhrase secretPhrase;
        public byte[] publicKey;

        public void disableBackup() {
            final SecretPhrase owned = secretPhrase;
            secretPhrase = null;
            try {
                proveChallenge(owned, (proof, error4) -> {
                    if (proof == null) {
                        err("disable backup: failed to prove challenge: " + (error4 == null ? "NULL_ERROR" : error4));
                        return;
                    }
                    final TLMethod_wallet_disableBackup disableBackup = new TLMethod_wallet_disableBackup();
                    disableBackup.new_public_key = publicKey;
                    disableBackup.proof = new TLGen_WalletOwnershipProof();
                    disableBackup.proof.signature = proof.signature;
                    disableBackup.proof.timestamp = proof.timestamp;
                    getConnectionsManager().sendRequestTyped(disableBackup, AndroidUtilities::runOnUIThread, (state, error5) -> {
                        if (state == null) {
                            err("disable backup: failed to disable backup on server: " + (error5 == null ? "NULL_ERROR" : error5));
                            return;
                        }
                        updateState(state);
                        onWalletChanged();
                        AndroidUtilities.runOnUIThread(() -> {
                            final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                            if (lastFragment == null) return;
                            BulletinFactory.of(lastFragment)
                                    .createSimpleBulletin(R.raw.contact_check, LocaleController.getString(R.string.WalletBackupDisabled), LocaleController.getString(R.string.WalletBackupDisabledInfo))
                                    .setDuration(Bulletin.DURATION_PROLONG)
                                    .show();
                        }, 1000);
                    });
                });
            } finally {
                owned.close();
            }
        }
    }

    @Nullable
    private GramWalletStreaming streaming;
    private final HashMap<TL_wallet.walletTransaction, GramWalletPolling> polling = new HashMap<>();
    private String pollingAddress;

    private static volatile GramWallet[] Instance = new GramWallet[UserConfig.MAX_ACCOUNT_COUNT];

    public static GramWallet getInstance(int num) {
        GramWallet localInstance = Instance[num];
        if (localInstance == null) {
            synchronized (GramWallet.class) {
                localInstance = Instance[num];
                if (localInstance == null) {
                    Instance[num] = localInstance = new GramWallet(num);
                }
            }
        }
        return localInstance;
    }

    public static void ensureLocalWalletBalances(int currentAccount, Runnable whenDone) {
        if (!MessagesController.getInstance(currentAccount).config.walletAvailable.get()) {
            whenDone.run();
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            final GramWallet wallet = getInstance(currentAccount);
            final NotificationCenter notifications = NotificationCenter.getInstance(currentAccount);
            class WaitForBalances implements Runnable, NotificationCenter.NotificationCenterDelegate {
                private boolean finished;
                private boolean stakingAsked, stakingLoaded;

                @Override
                public void run() {
                    if (finished) return;
                    finished = true;
                    AndroidUtilities.cancelRunOnUIThread(this);
                    notifications.removeObserver(this, NotificationCenter.walletUpdate);
                    whenDone.run();
                }

                private void check() {
                    if (finished || wallet.state == null) return;
                    if (!stakingAsked) {
                        stakingAsked = true;
                        GramWalletStaking.getInstance(currentAccount).whenLoaded(() -> {
                            stakingLoaded = true;
                            check();
                        });
                    }
                    if (finished || !stakingLoaded) return;
                    for (PreviousWallet previous : wallet.previousWallets) {
                        if (previous.loading) return;
                    }
                    run();
                }

                @Override
                public void didReceivedNotification(int id, int account, Object... args) {
                    if (id == NotificationCenter.walletUpdate) {
                        check();
                    }
                }
            }
            final WaitForBalances waiter = new WaitForBalances();
            notifications.addObserver(waiter, NotificationCenter.walletUpdate);
            AndroidUtilities.runOnUIThread(waiter, 10_000);
            if (wallet.state == null && wallet.requestingStateId < 0) {
                wallet.requestState();
            }
            wallet.refreshPreviousWallets();
            waiter.check();
        });
    }

    private void log(String s) {
        FileLog.d("[gram-wallet] " + s);
    }
    private void err(String s) {
        FileLog.e("[gram-wallet] " + s);
    }
    private void err(String s, Throwable e) {
        FileLog.e("[gram-wallet] " + s, e);
    }

    public GramWallet(int account) {
        currentAccount = account;
        loadPrefs();
        currencies = new CurrenciesController(this);
        requestState();
        requestGaslessInfo();
        requestWaltBalance();
        tonConnect = new GramWalletTonConnect(this);
        GramWalletStorage.addChangeListener(onLocalWalletsChanged);
        refreshPreviousWallets();
    }

    /** The state has come and there is no wallet yet: it won't become ready by itself. */
    public boolean isMissing() {
        return state instanceof TLGen_WalletState_walletStateEmpty;
    }

    /** The state has come (a wallet or none): until then the balance reads 0. */
    public boolean isStateLoaded() {
        return state != null;
    }

    private final ArrayList<Runnable> stateWaiters = new ArrayList<>();

    /** Runs once the state request answers, loaded or not; asks for the state if no request is on the way. */
    public void whenStateLoaded(Runnable callback) {
        if (state != null) {
            callback.run();
            return;
        }
        stateWaiters.add(callback);
        if (requestingStateId == -1) requestState();
    }

    private void runStateWaiters() {
        final ArrayList<Runnable> waiters = new ArrayList<>(stateWaiters);
        stateWaiters.clear();
        for (Runnable waiter : waiters) waiter.run();
    }

    public boolean isReady() {
        return state instanceof TLGen_WalletState_walletState && engine != null && storage != null;
    }

    private ArrayList<WeakReference<Runnable>> whenReadyCallbacks = new ArrayList<>();
    private ArrayList<WeakReference<Runnable>> whenReadyGaslessCallbacks = new ArrayList<>();

    public void whenReady(Runnable callback) {
        if (isReady()) {
            callback.run();
            return;
        }
        whenReadyCallbacks.add(new WeakReference<>(callback));
    }

    public void whenReadyGasless(Runnable callback) {
        if (isReady() && gasless != null) {
            callback.run();
            return;
        }
        whenReadyGaslessCallbacks.add(new WeakReference<>(callback));
    }

    public String getAddress() {
        if (!(state instanceof TLGen_WalletState_walletState)) return null;
        final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
        return state.address;
    }

    public byte[] getPublicKey() {
        if (!(state instanceof TLGen_WalletState_walletState)) return null;
        final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
        return state.public_key;
    }

    public long getBalance() {
        if (!(state instanceof TLGen_WalletState_walletState)) return 0;
        final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
        return state.balance;
    }

    public boolean isBackupEnabled() {
        if (!(state instanceof TLGen_WalletState_walletState)) return false;
        final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
        return state.backup_enabled;
    }

    public boolean canEnableBackup() {
        if (!(state instanceof TLGen_WalletState_walletState)) return false;
        final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
        return state.can_enable_backup && storage != null && storage.containsSecretPhrase(state.public_key);
    }

    public boolean canExportPhrase() {
        if (!(state instanceof TLGen_WalletState_walletState)) return false;
        final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
        return state.can_export_phrase || storage != null && storage.containsSecretPhrase(state.public_key);
    }

    public boolean canSend() {
        if (!(state instanceof TLGen_WalletState_walletState)) return false;
        final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
        return state.backup_enabled || storage != null && storage.containsSecretPhrase(state.public_key);
    }

    public boolean cantAccessWallet() {
        if (!(state instanceof TLGen_WalletState_walletState)) return false;
        final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
        return !state.backup_enabled && !(storage != null && storage.containsSecretPhrase(state.public_key));
    }

    public boolean isGaslessAvailable() {
        return gasless != null && gasless.available && gasless.left > 0 && !TextUtils.isEmpty(gasless.relayer_address);
    }
    public TLGen_Update_updateWalletGaslessInfo getGasless() {
        return gasless;
    }
    public boolean hasWaltBalance() {
        return hasWaltBalance != null && hasWaltBalance && !TextUtils.isEmpty(waltBalanceLink);
    }
    public String getWaltUrl() {
        return waltBalanceLink;
    }

    public void updateState(TLGen_WalletState state) {
        if (state == null) return;
        final boolean balanceChanged = state instanceof TLGen_WalletState_walletState
                && (!(this.state instanceof TLGen_WalletState_walletState)
                || ((TLGen_WalletState_walletState) this.state).balance
                != ((TLGen_WalletState_walletState) state).balance);
        this.state = state;
        onStateUpdate();
        notifyUpdate();
        runStateWaiters();
        if (balanceChanged && transactions != null) {
            transactions.invalidate();
        }
    }

    public void onUpdate(TLGen_Update_updateWalletState update) {
        if (update == null) return;
        updateState(update.state);
    }

    public void onUpdate(TLGen_Update_updateWalletGaslessInfo update) {
        gasless = update;
        onStateUpdate();
        notifyUpdate();
    }

    public void onUpdate(TLGen_Update_updateSentWalletTransaction update) {
        if (!isValidMessageHash(update.msg_hash)) return;
        for (TL_wallet.walletTransaction pending : new ArrayList<>(pendingTransactions)) {
            if (sameMessageHash(pending.messageHash, update.msg_hash)) {
                applySentTransaction(pending, update);
                return;
            }
        }
        if (update.transaction != null) {
            TL_wallet.walletTransaction transaction = update.transaction;
            transaction.messageHash = update.msg_hash;
            transaction.gasless = update.gasless;
            transaction.pending = false;
            pendingTransactions.add(0, transaction);
            getTransactions().updatedTransactions();
            getTransactions().notifyUpdate();
        }
    }

    public static boolean messageMatchesTransaction(MessageObject message, TL_wallet.walletTransaction transaction) {
        if (message == null || message.messageOwner == null || transaction == null
                || !message.isOutOwner()
                || !(message.messageOwner.action instanceof TLGen_MessageAction_messageActionGramTransfer)) return false;
        TLGen_MessageAction_messageActionGramTransfer action = (TLGen_MessageAction_messageActionGramTransfer) message.messageOwner.action;
        return (transaction.random_id != 0 && message.messageOwner.random_id == transaction.random_id)
                || (transaction.localMessageId != 0 && message.getId() == transaction.localMessageId)
                || (!TextUtils.isEmpty(transaction.id) && TextUtils.equals(transaction.id, action.transaction_id));
    }

    public TL_wallet.walletTransaction findTransaction(MessageObject msg) {
        if (msg == null || msg.messageOwner == null) return null;
        if (!(msg.messageOwner.action instanceof TLGen_MessageAction_messageActionGramTransfer)) return null;
        final TLGen_MessageAction_messageActionGramTransfer action = (TLGen_MessageAction_messageActionGramTransfer) msg.messageOwner.action;
        if (!TextUtils.isEmpty(action.transaction_id)) {
            if (transactions != null) {
                for (int i = 0; i < transactions.allTransactions.size(); ++i) {
                    final TL_wallet.walletTransaction t = transactions.allTransactions.get(i);
                    if (TextUtils.equals(t.id, action.transaction_id))
                        return t;
                }
            }
        }
        if (msg.messageOwner.random_id != 0) {
            for (final TL_wallet.walletTransaction t : pendingTransactions) {
                if (t.random_id == msg.messageOwner.random_id) {
                    return t;
                }
            }
        }
        return null;
    }

    private void processTransferUpdates(TLGen_Updates updates) {
        Utilities.stageQueue.postRunnable(() -> MessagesController.getInstance(currentAccount).processUpdates(updates, false));
    }

    private TLGen_Update_updateSentWalletTransaction getSentTransaction(TLGen_Updates updates) {
        if (updates == null) return null;
        if (updates.update instanceof TLGen_Update_updateSentWalletTransaction) {
            return (TLGen_Update_updateSentWalletTransaction) updates.update;
        }
        for (TLGen_Update update : updates.updates) {
            if (update instanceof TLGen_Update_updateSentWalletTransaction) {
                return (TLGen_Update_updateSentWalletTransaction) update;
            }
        }
        return null;
    }

    private void applySentTransaction(TL_wallet.walletTransaction pending, TLGen_Update_updateSentWalletTransaction update) {
        pending.messageHash = update.msg_hash;
        pending.gasless = update.gasless;
        if (update.transaction != null) {
            applyConfirmedTransaction(pending, update.transaction);
        } else {
            onWalletPageUpdate();
        }
    }

    private void applyConfirmedTransaction(TL_wallet.walletTransaction pending, TL_wallet.walletTransaction remote) {
        // a staking send confirmed as a plain transfer to the pool (the stream, an index that hasn't classified it yet)
        // stays the staking operation with its net amount until the server lists it as one
        final boolean keepStaking = pending.peer instanceof TL_wallet.walletTransactionPeerStaking
                && !(remote.peer instanceof TL_wallet.walletTransactionPeerStaking);
        pending.id = remote.id;
        pending.incoming = remote.incoming;
        pending.gasless = remote.gasless;
        pending.failed = remote.failed;
        pending.key_change = remote.key_change;
        pending.comment_encrypted = remote.comment_encrypted;
        pending.comment_encrypted_preparing = false;
        if (!keepStaking) pending.amount = remote.amount;
        pending.fee = remote.fee;
        pending.date = remote.date;
        // the gift put on a pending gift operation's row (PreparedMessage.withPending) stays only while the confirmed
        // row is a gift operation too: on a plain transfer it would read as the gift sent to that address
        final boolean dropPendingGift = pending.peer instanceof TL_wallet.walletTransactionPeerOnchainGift
                && !(remote.peer instanceof TL_wallet.walletTransactionPeerOnchainGift);
        if (!keepStaking) pending.peer = mergeRecipientPeer(pending.peer, remote.peer);
        pending.comment = remote.comment;
        pending.tx_hash = remote.tx_hash;
        if (remote.nft != null) pending.nft = remote.nft;
        else if (dropPendingGift) pending.nft = null;
        for (int i = pendingTransactions.size() - 1; i >= 0; --i) {
            TL_wallet.walletTransaction other = pendingTransactions.get(i);
            if (other != pending && !other.pending && !TextUtils.isEmpty(remote.id) && TextUtils.equals(other.id, remote.id)) {
                pendingTransactions.remove(i);
            }
        }
        completePendingTransaction(pending, !remote.failed, remote.tx_hash);
        if (pending.nft != null && nfts != null) {
            nfts.onTransferUpdated(pending);
            nfts.invalidate();
        }
    }

    /** A staking operation sent from this device that the server hasn't confirmed yet. */
    public boolean hasPendingStaking() {
        for (TL_wallet.walletTransaction t : pendingTransactions) {
            if (t.pending && t.peer instanceof TL_wallet.walletTransactionPeerStaking) return true;
        }
        return false;
    }

    /** A send from this device that the server hasn't confirmed yet: the balance it reports doesn't include it. */
    public boolean hasPendingOutgoing() {
        for (TL_wallet.walletTransaction t : pendingTransactions) {
            if (t.pending && !t.incoming) return true;
        }
        return false;
    }

    public void invalidateState() {
        if (transactions != null) {
            transactions.invalidate();
        }
        if (requestingStateId >= 0) return;
        requestState();
    }

    /** A collectible was moved into this wallet from outside (e.g. a gift withdrawn from the profile). */
    public void onCollectibleReceived(String nftAddress) {
        onCollectibleReceived(nftAddress, null);
    }

    /**
     * {@code slug}: a gift that had no NFT before it was moved here has no address to look for yet, it is recognised
     * by its slug. Without either the wait could never end, and every poll reloads the collectibles from their start.
     */
    public void onCollectibleReceived(String nftAddress, String slug) {
        AndroidUtilities.cancelRunOnUIThread(collectibleReceivedPoll);
        receivedCollectibleAddress = nftAddress;
        receivedCollectibleSlug = slug;
        receivedCollectibleAttempt = 0;
        refreshReceivedCollectible();
        scheduleReceivedCollectiblePoll();
    }

    // The index picks up an on-chain transfer with a delay, so keep refreshing until it shows the collectible.
    private static final long[] COLLECTIBLE_RECEIVED_DELAYS_MS = {1500, 2500, 4000, 6000, 10000, 15000, 20000};
    private String receivedCollectibleAddress;
    private String receivedCollectibleSlug;
    private int receivedCollectibleAttempt;
    private final Runnable collectibleReceivedPoll = () -> {
        if (hasReceivedCollectible()) return;
        refreshReceivedCollectible();
        scheduleReceivedCollectiblePoll();
    };

    private void scheduleReceivedCollectiblePoll() {
        if (receivedCollectibleAttempt >= COLLECTIBLE_RECEIVED_DELAYS_MS.length) return;
        AndroidUtilities.runOnUIThread(collectibleReceivedPoll, COLLECTIBLE_RECEIVED_DELAYS_MS[receivedCollectibleAttempt++]);
    }

    private void refreshReceivedCollectible() {
        getCollectibles().invalidate();
        getTransactions().invalidate();
        invalidateState();
    }

    private boolean hasReceivedCollectible() {
        if (TextUtils.isEmpty(receivedCollectibleAddress) && TextUtils.isEmpty(receivedCollectibleSlug)) return false;
        if (nfts == null || transactions == null) return false;
        boolean listed = false;
        for (TL_wallet.nftItem item : nfts.serverCollectibles) {
            if (isReceivedCollectible(item)) {
                listed = true;
                break;
            }
        }
        if (!listed) return false;
        for (TL_wallet.walletTransaction t : transactions.transactions) {
            if (t.incoming && isReceivedCollectible(t.nft)) return true;
        }
        return false;
    }

    private boolean isReceivedCollectible(TL_wallet.nftItem item) {
        if (item == null) return false;
        if (!TextUtils.isEmpty(receivedCollectibleAddress)) return addressEquals(item.address, receivedCollectibleAddress);
        return item.gift instanceof TL_stars.TL_starGiftUnique && TextUtils.equals(((TL_stars.TL_starGiftUnique) item.gift).slug, receivedCollectibleSlug);
    }

    private int requestingStateId = -1;

    private void requestState() {
        log("requesting state");
        requestingStateId = getConnectionsManager().sendRequestTyped(new TLMethod_wallet_getState(), AndroidUtilities::runOnUIThread, (state, err) -> {
            requestingStateId = -1;
            if (state == null) {
                err("requesting gasless info: " + (err != null ? err.text : "NULL_ERROR"));
                runStateWaiters();
                return;
            }
            final long now = System.currentTimeMillis();
            if (state instanceof TLGen_WalletState_walletState && this.state instanceof TLGen_WalletState_walletState && balanceFromStreaming) {
                final TLGen_WalletState_walletState oldState = (TLGen_WalletState_walletState) this.state;
                final TLGen_WalletState_walletState newState = (TLGen_WalletState_walletState) state;
                if (now - streamingBalanceReceivedTime < 30 * 1000) {
                    // preserve balance from streaming, server might return cached balance value
                    newState.balance = oldState.balance;
                } else {
                    serverBalanceReceivedTime = now;
                    balanceFromStreaming = false;
                }
            } else {
                serverBalanceReceivedTime = now;
                balanceFromStreaming = false;
            }
            this.state = state;
            onStateUpdate();
            notifyUpdate();
            runStateWaiters();
        });
    }

    private int requestingGaslessInfoId = -1;
    private void requestGaslessInfo() {
        log("requesting gasless info");
        requestingGaslessInfoId = getConnectionsManager().sendRequestTyped(new TLMethod_wallet_getGaslessInfo(), AndroidUtilities::runOnUIThread, (gasless, err) -> {
            requestingGaslessInfoId = -1;
            if (gasless == null) {
                err("requesting gasless info: " + (err != null ? err.text : "NULL_ERROR"));
                return;
            }
            processTransferUpdates(gasless);
        });
    }

    private int requestingWaltId = -1;
    private void requestWaltBalance() {
        log("requesting has walt balance");
        requestingWaltId = getConnectionsManager().sendRequestTyped(new TLMethod_wallet_getExistingWaltBalance(), AndroidUtilities::runOnUIThread, (balance, error) -> {
            requestingWaltId = -1;
            if (balance != null) {
                hasWaltBalance = balance.has_balance;
                waltBalanceLink = balance.url;
            }
            if (hasWaltBalance()) {
                notifyUpdate();
            }
        });
    }

    private void cancel() {
        if (requestingStateId >= 0) {
            getConnectionsManager().cancelRequest(requestingStateId, true);
            requestingStateId = -1;
        }
        if (requestingGaslessInfoId >= 0) {
            getConnectionsManager().cancelRequest(requestingGaslessInfoId, true);
            requestingGaslessInfoId = -1;
        }
        if (requestingWaltId >= 0) {
            getConnectionsManager().cancelRequest(requestingWaltId, true);
            requestingWaltId = -1;
        }
    }

    public static void cleanup(int currentAccount) {
        final GramWallet localInstance = Instance[currentAccount];
        if (localInstance != null) {
            localInstance.reset();
        }
    }

    public void reset() {
        GramWalletStorage.removeChangeListener(onLocalWalletsChanged);
        previousWallets.clear();
        cachedAddressInfos.clear();
        if (engine != null) {
            engine.close();
            engine = null;
            engineAddress = null;
        }
        if (nfts != null) nfts.clear();
        cancel();
        stopPolling();
        listeningTokens.clear();
        if (streaming != null) {
            streaming.stop();
            streaming = null;
        }
        AndroidUtilities.cancelRunOnUIThread(refreshStreamingHistory);
        AndroidUtilities.cancelRunOnUIThread(refreshCollectibles);
        synchronized (GramWallet.class) {
            if (Instance[currentAccount] == this) {
                Instance[currentAccount] = null;
            }
        }
    }

    private int lastListenToken = 0;
    private HashSet<Integer> listeningTokens = new HashSet<>();

    public Runnable listen() {
        final int token = lastListenToken++;
        final boolean wasEmpty = listeningTokens.isEmpty();
        listeningTokens.add(token);
        if (wasEmpty) onWalletPageUpdate();
        return () -> {
            listeningTokens.remove(token);
            if (listeningTokens.isEmpty()) onWalletPageUpdate();
        };
    }
    private void onWalletPageUpdate() {
        updatePolling();
        final boolean shouldOpen = isReady() && !TextUtils.isEmpty(getAddress()) && !listeningTokens.isEmpty();
        final boolean isOpen = streaming != null && streaming.isRunning();
        if (isOpen != shouldOpen || isOpen && streaming != null && !TextUtils.equals(streaming.address, getAddress())) {
            if (shouldOpen) {
                if (streaming != null && !TextUtils.equals(streaming.address, getAddress())) {
                    streaming.stop();
                    streaming = null;
                }
                if (streaming == null) {
                    streaming = new GramWalletStreaming(currentAccount, getAddress(), this);
                }
                if (!streaming.isRunning()) streaming.start();
            } else {
                if (streaming != null) {
                    streaming.stop();
                }
                AndroidUtilities.cancelRunOnUIThread(refreshStreamingHistory);
            }
        }

    }

    private void stopPolling() {
        for (GramWalletPolling poller : polling.values()) poller.stop();
        polling.clear();
    }

    private void updatePolling() {
        if (!TextUtils.equals(pollingAddress, getAddress())) {
            stopPolling();
            pollingAddress = getAddress();
        }
        if (!isReady() || TextUtils.isEmpty(getAddress())) {
            stopPolling();
            return;
        }
        for (TL_wallet.walletTransaction pending : new ArrayList<>(polling.keySet())) {
            if (!pending.pending
                    || !TextUtils.equals(polling.get(pending).messageHash, pending.messageHash)) {
                polling.remove(pending).stop();
            }
        }
        for (TL_wallet.walletTransaction pending : pendingTransactions) {
            if (!pending.pending || TextUtils.isEmpty(pending.messageHash) || polling.containsKey(pending)) continue;
            GramWalletPolling poller = new GramWalletPolling(currentAccount, pending.messageHash, getAddress(), result -> {
                foldSameIdRows(result.transactions);
                for (TL_wallet.walletTransaction remote : result.transactions) {
                    MessagesController.getInstance(currentAccount).putUsers(result.users, false);
                    MessagesController.getInstance(currentAccount).putChats(result.chats, false);
                    applyConfirmedTransaction(pending, remote);
                    invalidateState();
                    return true;
                }
                return false;
            }, (id, txHash, success) -> {
                // the trace is complete on chain while the server hasn't confirmed: finish the send by the chain,
                // with the server's id format so its history row replaces this one once the server catches up
                if (!pending.pending) return true;
                log("send completed by the chain: msg_hash=" + pending.messageHash + ", id=" + id + ", success=" + success);
                pending.id = id;
                completePendingTransaction(pending, success, txHash);
                if (pending.nft != null && nfts != null) {
                    nfts.onTransferUpdated(pending);
                    nfts.invalidate();
                }
                invalidateState();
                return true;
            });
            polling.put(pending, poller);
            poller.start();
        }
    }

    @Override
    public void onEvent(JSONObject event) {
        if (streaming == null || !TextUtils.equals(streaming.address, getAddress())) return;
        final String type = event.optString("type");
        final String finality = event.optString("finality");
        log("streaming " + type + ", finality: " + finality);
        if ("account_state_change".equals(type)) {
            if ("finalized".equals(finality) && state instanceof TLGen_WalletState_walletState) {
                final JSONObject accountState = event.optJSONObject("state");
                if (accountState != null) {
                    try {
                        final long balance = Long.parseLong(accountState.getString("balance"));
                        if (balance >= 0 && ((TLGen_WalletState_walletState) state).balance != balance) {
                            log("streaming updates balance to " + balance);
                            streamingBalanceReceivedTime = System.currentTimeMillis();
                            balanceFromStreaming = true;
                            ((TLGen_WalletState_walletState) state).balance = balance;
                            onStateUpdate();
                            notifyUpdate();
                            if (transactions != null) {
                                transactions.invalidate();
                            }
                        }
                    } catch (Exception e) {
                        err("Invalid streaming balance");
                    }
                }
            }
        }
        if (transactions != null) {
            transactions.onStreamEvent(event);
        }
        if ("confirmed".equals(finality) || "finalized".equals(finality) || "trace_invalidated".equals(type)) {
            AndroidUtilities.cancelRunOnUIThread(refreshStreamingHistory);
            AndroidUtilities.runOnUIThread(refreshStreamingHistory, 250);
        }
    }

    private void clearPendingTransactions() {
        stopPolling();
        pendingTransactions.clear();
        for (PendingDisableBackup pending : pendingDisableBackups) {
            if (pending.secretPhrase != null) pending.secretPhrase.close();
        }
        pendingDisableBackups.clear();
        if (transactions != null) {
            transactions.clear();
            transactions.updatedTransactions();
            transactions.notifyUpdate();
        }
        onWalletPageUpdate();
    }

    private void completePendingTransaction(TL_wallet.walletTransaction pending, boolean success, String tx_hash) {
        if (!pending.pending) return;
        final TransactionsList transactions = getTransactions();
        pending.failed = !success;
        pending.pending = false;
        if (!TextUtils.isEmpty(tx_hash)) {
            pending.tx_hash = tx_hash;
        }
        if (pending.key_change) {
            PendingDisableBackup disableBackup = null;
            for (PendingDisableBackup p : pendingDisableBackups) {
                if (TextUtils.equals(p.msg_hash, pending.messageHash)) {
                    disableBackup = p;
                    break;
                }
            }
            if (disableBackup != null) {
                if (success) {
                    disableBackup.disableBackup();
                } else if (disableBackup.secretPhrase != null) {
                    disableBackup.secretPhrase.close();
                }
                pendingDisableBackups.remove(disableBackup);
            }
        }
        final Utilities.Callback<Boolean> whenCompleted = completionCallbacks.remove(pending);
        if (whenCompleted != null) whenCompleted.run(success);
        log("completed pending transaction: msg_hash=" + pending.messageHash
                + ", body_hash=" + pending.gaslessMessageBodyHash
                + ", transaction_id=" + pending.id
                + ", tx_hash=" + pending.tx_hash + ", success=" + success);
        transactions.updatedTransactions();
        transactions.notifyUpdate();
        onWalletPageUpdate();
    }

    private boolean isValidMessageHash(String hash) {
        if (TextUtils.isEmpty(hash)) return false;
        return transactionHashKey(hash) != null;
    }

    private boolean sameMessageHash(String first, String second) {
        return !TextUtils.isEmpty(first) && !TextUtils.isEmpty(second) && sameTransactionHash(first, second);
    }

    public static boolean addressEquals(String first, String second) {
        String a = transferRawAddress(first);
        String b = transferRawAddress(second);
        return a != null && a.equals(b);
    }

    private static String rawAddressToFriendly(String raw) {
        return rawAddressToFriendly(raw, false);
    }

    private static String rawAddressToFriendly(String raw, boolean bounceable) {
        // Bounceable, url-safe, unpadded presentation matching the server and the streaming address_book.
        try {
            int colon = raw.indexOf(':');
            if (colon < 0) return raw;
            int wc = Integer.parseInt(raw.substring(0, colon));
            String hex = raw.substring(colon + 1);
            if (hex.length() != 64) return raw;
            byte[] bytes = new byte[36];
            bytes[0] = bounceable ? (byte) 0x11 : 0x51;
            bytes[1] = (byte) wc;
            for (int i = 0; i < 32; ++i) {
                bytes[2 + i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
            }
            int crc = 0;
            for (int i = 0; i < 34; ++i) {
                crc ^= (bytes[i] & 0xff) << 8;
                for (int b = 0; b < 8; ++b) {
                    crc = (crc & 0x8000) != 0 ? ((crc << 1) ^ 0x1021) & 0xffff : (crc << 1) & 0xffff;
                }
            }
            bytes[34] = (byte) (crc >>> 8);
            bytes[35] = (byte) crc;
            return android.util.Base64.encodeToString(bytes,
                    android.util.Base64.URL_SAFE | android.util.Base64.NO_PADDING | android.util.Base64.NO_WRAP);
        } catch (Exception e) {
            return raw;
        }
    }

    public static boolean transactionMatches(TL_wallet.walletTransaction a, TL_wallet.walletTransaction b) {
        return (
            !TextUtils.isEmpty(a.id) && TextUtils.equals(a.id, b.id) ||
            sameTransactionHash(a.tx_hash, b.tx_hash) ||
            sameTransactionHash(a.messageHash, b.messageHash) ||
            !a.incoming && !b.incoming
                    && (sameTransactionHash(a.gaslessMessageBodyHash, b.gaslessMessageBodyHash)
                    || sameTransactionHash(a.normalMessageBodyHash, b.normalMessageBodyHash))
        );
    }

    /**
     * For each source transaction in order: replaces the first row of target that is the same object
     * or {@link #transactionMatches} it, otherwise appends it. Indexed by match keys instead of comparing every pair.
     */
    public static void mergeTransactions(ArrayList<TL_wallet.walletTransaction> target, List<TL_wallet.walletTransaction> source) {
        final java.util.IdentityHashMap<TL_wallet.walletTransaction, java.util.TreeSet<Integer>> byObject = new java.util.IdentityHashMap<>();
        final HashMap<String, java.util.TreeSet<Integer>> byKey = new HashMap<>();
        for (int i = 0; i < target.size(); ++i) {
            indexTransaction(byObject, byKey, i, target.get(i), true);
        }
        for (TL_wallet.walletTransaction t : source) {
            int found = firstIndex(byObject.get(t), -1);
            for (String key : transactionMatchKeys(t)) {
                found = firstIndex(byKey.get(key), found);
            }
            if (found >= 0) {
                final TL_wallet.walletTransaction old = target.get(found);
                if (old != t) {
                    indexTransaction(byObject, byKey, found, old, false);
                    target.set(found, t);
                    indexTransaction(byObject, byKey, found, t, true);
                }
            } else {
                target.add(t);
                indexTransaction(byObject, byKey, target.size() - 1, t, true);
            }
        }
    }

    private static int firstIndex(java.util.TreeSet<Integer> indices, int current) {
        if (indices == null || indices.isEmpty()) return current;
        final int first = indices.first();
        return current < 0 ? first : Math.min(current, first);
    }

    private static void indexTransaction(
        java.util.IdentityHashMap<TL_wallet.walletTransaction, java.util.TreeSet<Integer>> byObject,
        HashMap<String, java.util.TreeSet<Integer>> byKey,
        int index, TL_wallet.walletTransaction t, boolean add
    ) {
        java.util.TreeSet<Integer> indices = byObject.get(t);
        if (add) {
            if (indices == null) byObject.put(t, indices = new java.util.TreeSet<>());
            indices.add(index);
        } else if (indices != null) {
            indices.remove(index);
        }
        for (String key : transactionMatchKeys(t)) {
            indices = byKey.get(key);
            if (add) {
                if (indices == null) byKey.put(key, indices = new java.util.TreeSet<>());
                indices.add(index);
            } else if (indices != null) {
                indices.remove(index);
            }
        }
    }

    /** Two transactions share a key exactly when {@link #transactionMatches} is true for them */
    private static ArrayList<String> transactionMatchKeys(TL_wallet.walletTransaction t) {
        final ArrayList<String> keys = new ArrayList<>(5);
        if (t == null) return keys;
        if (!TextUtils.isEmpty(t.id)) keys.add("i" + t.id);
        addHashMatchKey(keys, 't', t.tx_hash);
        addHashMatchKey(keys, 'm', t.messageHash);
        if (!t.incoming) {
            addHashMatchKey(keys, 'g', t.gaslessMessageBodyHash);
            addHashMatchKey(keys, 'n', t.normalMessageBodyHash);
        }
        return keys;
    }

    private static void addHashMatchKey(ArrayList<String> keys, char field, String hash) {
        if (TextUtils.isEmpty(hash)) return;
        // sameTransactionHash: equal strings always match, valid hashes match by their bytes
        final String key = transactionHashKey(hash);
        keys.add(key != null ? field + "x" + key : field + "r" + hash);
    }

    /**
     * The server lists one transaction with several messages as several rows with the same id: an on-chain gift
     * listing comes as the NFT's row (amount 0) and the gasless fee's row (no NFT). Merged by id one at a time they
     * replaced each other, and the gift came and went with every page. Folds them into one row: the one with the NFT
     * (else the first), with the rows' amounts summed.
     */
    static void foldSameIdRows(ArrayList<TL_wallet.walletTransaction> rows) {
        if (rows == null || rows.size() < 2) return;
        for (int i = 0; i < rows.size(); ++i) {
            TL_wallet.walletTransaction kept = rows.get(i);
            if (kept == null || TextUtils.isEmpty(kept.id)) continue;
            for (int j = i + 1; j < rows.size(); ++j) {
                final TL_wallet.walletTransaction other = rows.get(j);
                if (other == null || !TextUtils.equals(other.id, kept.id)) continue;
                rows.remove(j--);
                final TL_wallet.walletTransaction dropped;
                if (kept.nft == null && other.nft != null) {
                    other.amount += kept.amount;
                    rows.set(i, other);
                    dropped = kept;
                    kept = other;
                } else {
                    kept.amount += other.amount;
                    dropped = other;
                }
                // the on-chain gift operation's peer (its action) wins over a plain address peer
                if (dropped.peer instanceof TL_wallet.walletTransactionPeerOnchainGift && !(kept.peer instanceof TL_wallet.walletTransactionPeerOnchainGift)) {
                    kept.peer = dropped.peer;
                }
            }
        }
    }

    public static boolean sameTransactionHash(String first, String second) {
        if (TextUtils.isEmpty(first) || TextUtils.isEmpty(second)) return false;
        if (TextUtils.equals(first, second)) return true;
        final String a = transactionHashKey(first);
        return a != null && a.equals(transactionHashKey(second));
    }

    // hash string -> lowercase hex of its 32 bytes, or "" when it isn't a valid hash.
    // Matching runs on the main thread for every pair of transactions, so the decoding is cached.
    private static final android.util.LruCache<String, String> transactionHashKeys = new android.util.LruCache<>(4096);

    /** Canonical form of a hex or (url-safe) base64 transaction hash, null when invalid */
    @Nullable
    public static String transactionHashKey(String hash) {
        if (TextUtils.isEmpty(hash)) return null;
        String key = transactionHashKeys.get(hash);
        if (key == null) {
            key = computeTransactionHashKey(hash);
            transactionHashKeys.put(hash, key);
        }
        return key.isEmpty() ? null : key;
    }

    private static String computeTransactionHashKey(String hash) {
        if (isHex64(hash)) return hash.toLowerCase(Locale.ROOT);
        final byte[] bytes;
        try {
            bytes = android.util.Base64.decode(hash.replace('-', '+').replace('_', '/'), android.util.Base64.DEFAULT);
        } catch (IllegalArgumentException e) {
            return "";
        }
        if (bytes.length != 32) return "";
        final StringBuilder sb = new StringBuilder(64);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 15, 16));
            sb.append(Character.forDigit(b & 15, 16));
        }
        return sb.toString();
    }

    private static boolean isHex64(String s) {
        if (s.length() != 64) return false;
        for (int i = 0; i < 64; ++i) {
            final char c = s.charAt(i);
            if (!(c >= '0' && c <= '9' || c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F')) return false;
        }
        return true;
    }

    private static String transferRawAddress(String address) {
        if (address == null) return null;
        if (address.matches("-?[0-9]+:[0-9a-fA-F]{64}")) return address.toLowerCase(Locale.ROOT);
        try {
            byte[] bytes = android.util.Base64.decode(address.replace('-', '+').replace('_', '/'), android.util.Base64.DEFAULT);
            if (bytes.length != 36) return null;
            // Compare workchain + account ID, ignoring friendly-address presentation flags.
            StringBuilder raw = new StringBuilder().append((int) bytes[1]).append(':');
            for (int i = 2; i < 34; ++i) {
                raw.append(Character.forDigit((bytes[i] >> 4) & 15, 16));
                raw.append(Character.forDigit(bytes[i] & 15, 16));
            }
            return raw.toString();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private final Runnable refreshStreamingHistory = () -> {
        if (streaming != null && streaming.isRunning()) invalidateState();
    };

    /**
     * A confirmed row that moves a collectible or is an on-chain gift operation: a sale to a buyer, an accepted offer,
     * an NFT that arrived change the collectibles without any send of this client. A plain Gram transfer doesn't.
     */
    private static boolean touchesCollectibles(TL_wallet.walletTransaction t) {
        return t != null && !t.pending && (t.nft != null || t.peer instanceof TL_wallet.walletTransactionPeerOnchainGift);
    }

    private final Runnable refreshCollectibles = () -> refreshCollectiblesNow();

    private void refreshCollectiblesNow() {
        // only a list that was created, nobody shows the collectibles otherwise
        if (nfts != null) nfts.invalidate();
        // the profile lists the wallet's gifts too, and no update tells it of a lot sold to a buyer or an accepted
        // offer: its loaded list is reloaded with the collectibles
        org.telegram.ui.Stars.StarsController.getInstance(currentAccount).invalidateProfileGifts(UserConfig.getInstance(currentAccount).getClientUserId());
    }

    // The history learnt of a new row that touches the collectibles: one refresh for the rows of one change.
    private void scheduleCollectiblesRefresh() {
        AndroidUtilities.cancelRunOnUIThread(refreshCollectibles);
        AndroidUtilities.runOnUIThread(refreshCollectibles, 300);
    }

    public void notifyUpdate() {
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.walletUpdate, this);
    }

    private void onStateUpdate() {
        final String address;
        final byte[] public_key;
        if (state instanceof TLGen_WalletState_walletState) {
            final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
            address = state.address;
            public_key = state.public_key;
        } else {
            address = null;
            public_key = null;
        }
        if (storage != null && !TextUtils.equals(storage.getAddress(), address)) {
            if (address == null) {
                log("received empty state, leaving wallet storage of " + storage.getAddress());
            } else {
                log("received new state of " + address + ", leaving wallet storage of " + storage.getAddress());
            }
            storage = null;
        }
        if (!TextUtils.isEmpty(address) && storage == null) {
            log("setting up wallet storage of " + address);
            storage = new GramWalletStorage(ApplicationLoader.applicationContext, currentAccount, address);
            log("storage public keys = " + storage.getPublicKeys().length);
        }
        if (nfts != null) nfts.setAddress(address);
        if (engine != null && !TextUtils.equals(engineAddress, address)) {
            engine.close();
            engine = null;
            engineAddress = null;
        }
        if (!TextUtils.isEmpty(address) && public_key != null && (engine == null || !TextUtils.equals(engineAddress, address))) {
            if (engine != null) {
                log("closing wallet-engine of " + engineAddress);
                engine.close();
                engine = null;
            }
            log("creating wallet-engine for " + address);
            try {
                engine = new WalletEngine2(currentAccount, engineAddress = address, public_key);
            } catch (Exception e) {
                err("failed to create engine!", e);
                engineAddress = null;
            }
        }
        if (state instanceof TLGen_WalletState_walletState && engine != null) {
            for (WeakReference<Runnable> ref : whenReadyCallbacks) {
                final Runnable runnable = ref.get();
                if (runnable != null) {
                    AndroidUtilities.runOnUIThread(runnable);
                }
            }
            whenReadyCallbacks.clear();
        }
        if (state instanceof TLGen_WalletState_walletState && engine != null && gasless != null) {
            for (WeakReference<Runnable> ref : whenReadyGaslessCallbacks) {
                final Runnable runnable = ref.get();
                if (runnable != null) {
                    AndroidUtilities.runOnUIThread(runnable);
                }
            }
            whenReadyGaslessCallbacks.clear();
        }
        if (!TextUtils.equals(previousWalletAddress, address)) {
            refreshPreviousWallets();
        }
        onWalletPageUpdate();
    }

    public boolean needsPasscode() {
        return usePasscodeSetting && !SharedConfig.passcodeHash.isEmpty();
    }

    public boolean needsFingerprint() {
        if (!(state instanceof TLGen_WalletState_walletState)) return false;
        return storage != null && storage.isProtectedByFingerprint();
    }

    public void setNeedsPasscode(boolean value) {
        if (usePasscodeSetting == value) return;
        usePasscodeSetting = value;
        savePrefs();
    }

    public void setNeedsFingerprint(boolean value, Utilities.Callback<Boolean> whenDone) {
        if (storage == null) {
            if (whenDone != null) whenDone.run(false);
            return;
        }
        storage.setProtectedByFingerprint(value, error -> {
            if (whenDone != null) whenDone.run(error == null);
        });
    }

    public void emulateDisableBackup(Utilities.Callback2<Long, String> whenDone) {
        log("emulate disable backup: when ready");
        whenReadyGasless(() -> {
            log("emulate disable backup: ready");
            if (getBalance() <= 0) {
                whenDone.run(500_000L, null);
                return;
            }
//            if (gasless != null && gasless.available && gasless.left > 0) {
//                log("emulate disable backup: we have gasless");
//                whenDone.run(0L, null);
//                return;
//            }
            if (engine == null) {
                err("emulate disable backup: no engine!");
                whenDone.run(null, "NULL_ENGINE");
                return;
            }
            engine.emulateRotateKey((transaction, error) -> {
                if (transaction == null) {
                    err("emulate disable backup, no transaction: " + (error != null ? error : "NULL_ERROR"));
                    whenDone.run(null, error != null ? error : "NULL_ERROR");
                    return;
                }
                whenDone.run(transaction.fee, null);
            });
        });
    }

    public static class PreparedDisableBackup implements AutoCloseable {
        public TLMethod_wallet_sendTransfer transfer;
        public SecretPhrase newSecretPhrase;
        public byte[] newPublicKey;

        @Override public void close() {
            if (newSecretPhrase != null) newSecretPhrase.close();
        }
    }

    public void prepareDisableBackup(Utilities.Callback2<PreparedDisableBackup, String /* error, null if successful */> whenDone) {
        log("prepare disable backup");
        getSecretPhrase(true, false, (secretPhrase, error) -> {
            if (secretPhrase == null) {
                err("prepare disable backup, cant get secret phrase: " + (error == null ? "NULL_ERROR" : error));
                whenDone.run(null, error == null ? "NULL_ERROR" : error);
                return;
            }
            final String gasless_address = gasless != null && gasless.available && !TextUtils.isEmpty(gasless.relayer_address) && false ? gasless.relayer_address : null;
            log("prepare disable backup: preparing transfer");
            engine.prepareRotateKey(secretPhrase, gasless_address, (transfer, newSecretPhrase, newPublicKey, error2) -> {
                if (transfer == null || newSecretPhrase == null || newPublicKey == null) {
                    err("prepare disable backup, failed to prepare transfer: " + (error2 == null ? "NULL_ERROR" : error2));
                    whenDone.run(null, error2 == null ? "NULL_ERROR" : error2);
                    return;
                }
                log("prepare disable backup: transfer ready, initing storage with new secret phrase!");
                final PreparedDisableBackup prepared = new PreparedDisableBackup();
                prepared.newPublicKey = newPublicKey;
                prepared.newSecretPhrase = newSecretPhrase.copy();
                prepared.transfer = transfer;
                storage.init(
                    UserConfig.getInstance(currentAccount).getClientUserId(),
                    newPublicKey,
                    newSecretPhrase,
                    error3 -> {
                        if (error3 != null) {
                            prepared.close();
                            err("prepare disable backup, failed to save secret phrase to local storage: " + error3);
                            whenDone.run(null, error3);
                        } else {
                            log("prepare disable backup: done!");
                            whenDone.run(prepared, null);
                        }
                    }
                );
            });
        });
    }
    public void disableBackup(PreparedDisableBackup prepared, Utilities.Callback<String> whenSent) {
        log("disable backup: getting phrase...");
        getSecretPhrase((currentPhrase, error) -> {
            if (currentPhrase == null) {
                err("disable backup: no current phrase " + (error == null ? "NULL_ERROR" : error));
                whenSent.run(error == null ? "NULL_ERROR" : error);
                return;
            }
            log("disable backup: ready!");
            if (engine == null) {
                err("disable backup: no engine");
                whenSent.run("NULL_ENGINE");
                return;
            }
            final String address = getAddress();
            final byte[] publicKey = getPublicKey();
            if (TextUtils.isEmpty(address)) {
                err("disable backup: empty address");
                whenSent.run("NULL_ADDRESS");
                return;
            }
            if (publicKey == null || publicKey.length <= 0) {
                err("disable backup: no public key");
                whenSent.run("NULL_PUBLIC_KEY");
                return;
            }

            final SecretPhrase replacement;
            try {
                replacement = prepared.newSecretPhrase.copy();
            } catch (IllegalStateException e) {
                whenSent.run("CANCELLED");
                return;
            }
            final TransactionsList transactions = getTransactions();
            final TL_wallet.walletTransaction transaction = new TL_wallet.walletTransaction();
            transaction.key_change = true;
            transaction.incoming = false;
            transaction.pending = true;
            transaction.comment = null;
            transaction.comment_encrypted = false;
            transaction.date = getConnectionsManager().getCurrentTime();
            transaction.amount = 0;
            final TL_wallet.walletTransactionPeerAddress peerAddress = new TL_wallet.walletTransactionPeerAddress();
            peerAddress.address = address;
            transaction.peer = peerAddress;

            final Runnable fail = () -> {
                replacement.close();
                log("disable backup: fail!");
                transaction.pending = false;
                transaction.failed = true;
                transactions.updatedTransactions();
                transactions.notifyUpdate();
                transactions.invalidate();
                onWalletPageUpdate();
            };

            transaction.gasless = prepared.transfer.data_gasless != null;
            transaction.random_id = prepared.transfer.random_id;
            transaction.gaslessMessageBodyHash = prepared.transfer.gaslessMessageBodyHash;
            transaction.normalMessageBodyHash = prepared.transfer.normalMessageBodyHash;
            pendingTransactions.add(0, transaction);
            transactions.updatedTransactions();
            transactions.notifyUpdate();
            onWalletPageUpdate();
            if (whenSent != null) {
                whenSent.run(null);
            }
            log("disable backup: prepared sendTransfer, sending");
            getConnectionsManager().sendRequestTyped(prepared.transfer, AndroidUtilities::runOnUIThread, (updates, error3) -> {
                final TLGen_Update_updateSentWalletTransaction sentTransfer = getSentTransaction(updates);
                if (updates != null) processTransferUpdates(updates);
                if (sentTransfer == null || !isValidMessageHash(sentTransfer.msg_hash)) {
                    fail.run();
                    err("disable backup: sendTransfer: " + (error3 != null && error3.text != null ? error3.text : "NULL_ERROR"));
                    return;
                }
                log("disable backup: transfer is sent, msg_hash=" + sentTransfer.msg_hash + ", gasless=" + sentTransfer.gasless);
                final PendingDisableBackup pending = new PendingDisableBackup();
                pending.msg_hash = sentTransfer.msg_hash;
                pending.publicKey = prepared.newPublicKey;
                pending.secretPhrase = replacement;
//                pending.publicKey = publicKey;
//                pending.secretPhrase = currentPhrase;
                if (sentTransfer.transaction != null) {
                    pending.disableBackup();
                } else {
                    pendingDisableBackups.add(pending);
                }
                applySentTransaction(transaction, sentTransfer);
            });
        });
    }
    public void disableBackupWithoutUpdatingPhrase(Utilities.Callback<String> whenDone) {
        log("disableBackupWithoutUpdatingPhrase");
        makeSureSecretPhraseBackedUpLocally(true, false, (error) -> {
            if (error != null) {
                err("disableBackupWithoutUpdatingPhrase: " + error);
                whenDone.run(error);
                return;
            }

            log("sending disableBackup to server");
            PasswordRequest.open(currentAccount, password -> {
                final TLMethod_wallet_disableBackup req = new TLMethod_wallet_disableBackup();
                req.password = password;
                return req;
            }, (state, error2, password) -> {
                if (error2 != null) {
                    err("failed to disable backup: " + (error2.text != null ? error2.text : "NULL_ERROR"));
                    whenDone.run(error2.text == null ? "NULL_ERROR" : error2.text);
                    return;
                }
                updateState(state);
                whenDone.run(null);
            }, true, true);
        });
    }

    private static final int MAX_MNEMONIC_BACKUP_SIZE = 215;

    private static byte[] padMnemonicBackup(byte[] phrase) {
        final byte[] padded = new byte[MAX_MNEMONIC_BACKUP_SIZE];
        Arrays.fill(padded, (byte) ' ');
        int offset = 0;
        boolean separator = false;
        try {
            // Join words with a single ASCII space without creating an immutable secret String.
            for (byte value : phrase) {
                if (SecretPhrase.isSeparator(value)) {
                    separator = offset > 0;
                    continue;
                }
                if (separator) {
                    if (offset == padded.length) throw new IllegalArgumentException("MNEMONIC_BACKUP_TOO_LONG");
                    padded[offset++] = ' ';
                    separator = false;
                }
                if (offset == padded.length) throw new IllegalArgumentException("MNEMONIC_BACKUP_TOO_LONG");
                padded[offset++] = value;
            }
            return padded;
        } catch (RuntimeException e) {
            Arrays.fill(padded, (byte) 0);
            throw e;
        }
    }

    private static byte[][] splitMnemonicBackup(byte[] padded, SecureRandom random) {
        if (padded.length != MAX_MNEMONIC_BACKUP_SIZE) {
            throw new IllegalArgumentException("INVALID_MNEMONIC_BACKUP_SIZE");
        }
        final byte[][] shares = new byte[3][MAX_MNEMONIC_BACKUP_SIZE];
        try {
            random.nextBytes(shares[0]);
            random.nextBytes(shares[1]);
            for (int i = 0; i < padded.length; ++i) {
                shares[2][i] = (byte) (padded[i] ^ shares[0][i] ^ shares[1][i]);
            }
            return shares;
        } catch (RuntimeException e) {
            for (byte[] share : shares) Arrays.fill(share, (byte) 0);
            throw e;
        }
    }

    public void enableBackup(Utilities.Callback<String> whenDone) {
        log("enable backup: when ready...");
        whenReady(() -> {
            log("enable backup: ready! getting secret phrase...");
            getSecretPhrase((borrowed, error3) -> {
                if (borrowed == null) {
                    err("enable backup: didnt get secret phrase: " + (error3 == null ? "NULL_ERROR" : error3));
                    whenDone.run(error3 == null ? "NULL_ERROR" : error3);
                    return;
                }
                final SecretPhrase phrase = borrowed.copy();
                final Utilities.Callback<String> finish = error -> {
                    phrase.close();
                    whenDone.run(error);
                };
                log("enable backup: got secret phrase");
                final byte[] public_key;
                try {
                    public_key = WalletEngine2.secretPhraseToPublicKey(phrase);
                } catch (Exception e) {
                    err("failed to get public key from secret phrase", e);
                    finish.run(e == null || e.getMessage() == null ? "NULL_ERROR" : e.getMessage());
                    return;
                }

                getConnectionsManager().sendRequestTyped(new TLMethod_wallet_getBackupHolderDcs(), AndroidUtilities::runOnUIThread, (holders, error) -> {
                    if (holders == null) {
                        err("enable backup: didnt get backup holders: " + (error == null || error.text == null ? "NULL_ERROR" : error.text));
                        finish.run(error == null || error.text == null ? "NULL_ERROR" : error.text);
                        return;
                    }

                    final int holdersCount = holders.objects.size();
                    if (holdersCount != 3) {
                        err("enable backup: expected three backup holders");
                        finish.run("INVALID_BACKUP_HOLDERS_COUNT");
                        return;
                    }

                    final byte[][] parts = new byte[holdersCount][];
                    byte[] phraseBytes = null, secret = null;
                    byte[][] shares = null;
                    try {
                        phraseBytes = phrase.copyBytes();
                        secret = padMnemonicBackup(phraseBytes);
                        shares = splitMnemonicBackup(secret, new SecureRandom());
                        if (BuildVars.LOGS_ENABLED) {
                            final byte[] reconstructed = new byte[secret.length];
                            try {
                                for (byte[] share : shares) {
                                    for (int i = 0; i < share.length; ++i) {
                                        reconstructed[i] ^= share[i];
                                    }
                                }
                                log("enable backup: diagnostics sharesReconstructPaddedMnemonic=" + Arrays.equals(secret, reconstructed));
                            } finally {
                                Arrays.fill(reconstructed, (byte) 0);
                            }
                        }

                        for (int i = 0; i < holdersCount; ++i) {
                            final TLGen_wallet_HolderDc holder = holders.objects.get(i);
                            Long privateKey = null, holderKey = null, sharedKey = null;
                            final SerializedData serialized = new SerializedData();
                            byte[] partBytes = null;
                            try {
                                final TL_wallet.mnemonic_decryptedKeyPart part = new TL_wallet.mnemonic_decryptedKeyPart();
                                part.share = shares[i];
                                part.serializeToStream(serialized);
                                partBytes = serialized.toByteArray();
                                privateKey = ConferenceCall.key_generate_temporary_private_key();
                                final byte[] publicKey = ConferenceCall.key_to_public_key(privateKey);
                                holderKey = ConferenceCall.key_from_public_key(holder.public_key);
                                sharedKey = ConferenceCall.key_from_ecdh(privateKey, holderKey);
                                final byte[] encrypted = ConferenceCall.encrypt_message_for_one(sharedKey, partBytes);
                                final byte[] envelope = new byte[32 + encrypted.length];
                                System.arraycopy(publicKey, 0, envelope, 0, 32);
                                System.arraycopy(encrypted, 0, envelope, 32, encrypted.length);
                                parts[i] = envelope;
                            } finally {
                                if (partBytes != null) Arrays.fill(partBytes, (byte) 0);
                                serialized.cleanup();
                                for (Long key : new Long[] {sharedKey, holderKey, privateKey}) {
                                    if (key != null) {
                                        try {
                                            ConferenceCall.key_destroy(key);
                                        } catch (Exception ignore) {
                                        }
                                    }
                                }
                            }
                        }
                    } catch (Exception e) {
                        err("enable backup", e);
                        finish.run(e.getMessage() == null ? "NULL_ERROR" : e.getMessage());
                        return;
                    } finally {
                        if (phraseBytes != null) Arrays.fill(phraseBytes, (byte) 0);
                        if (secret != null) Arrays.fill(secret, (byte) 0);
                        if (shares != null) for (byte[] share : shares) Arrays.fill(share, (byte) 0);
                    }
                    for (int i = 0; i < parts.length; ++i) {
                        if (parts[i] == null) {
                            err("part " + i + " is null");
                            finish.run("PART_" + i + "_NULL");
                            return;
                        }
                    }

                    final TLMethod_wallet_enableBackup request = new TLMethod_wallet_enableBackup();
                    request.parts = new ArrayList<>(Arrays.asList(parts));
                    request.new_public_key = public_key;
                    proveChallenge(phrase, (proof, error4) -> {
                        if (proof == null) {
                            finish.run(error4 == null ? "NULL_ERROR" : error4);
                            return;
                        }

                        request.proof = new TLGen_WalletOwnershipProof();
                        request.proof.timestamp = proof.timestamp;
                        request.proof.signature = proof.signature;
                        getConnectionsManager().sendRequestTyped(request, AndroidUtilities::runOnUIThread, (state, error5) -> {
                            if (error5 != null) {
                                err("enable backup: server rejected request code=" + error5.code + " error=" + error5.text);
                                finish.run(error5.text == null ? "NULL_ERROR" : error5.text);
                                return;
                            }
                            log("enable backup: server accepted request");
                            updateState(state);
                            finish.run(null);
                        });
                    });
//                    PasswordRequest.open(currentAccount, password -> {
//                        request.password = password;
//                        if (BuildVars.LOGS_ENABLED) {
//                            log("enable backup: diagnostics sending parts=" + request.parts.size()
//                                + " requestBytes=" + request.getObjectSize() + " passwordPresent=" + (password != null));
//                        }
//                        return request;
//                    }, (state, error4, password) -> {
//                        if (error4 != null) {
//                            err("enable backup: server rejected request code=" + error4.code + " error=" + error4.text);
//                            finish.run(error4.text == null ? "NULL_ERROR" : error4.text);
//                            return;
//                        }
//                        log("enable backup: server accepted request");
//                        updateState(state);
//                        finish.run(null);
//                    });
                });
            });
        });
    }

    public Runnable emulateSend(String address, long amount, String comment, byte[] comment_recipient_public_key, Utilities.Callback2<TL_wallet.walletTransaction, String> whenDone) {
        class EmulationRequest implements Runnable {
            private volatile boolean cancelled;
            private Runnable cancelEmulation;

            @Override
            public synchronized void run() {
                if (cancelled) return;
                cancelEmulation = engine.emulateSend(address, amount, comment, comment_recipient_public_key, (transaction, error) -> {
                    if (!cancelled) whenDone.run(transaction, error);
                });
            }

            public synchronized void cancel() {
                if (cancelled) return;
                cancelled = true;
                if (cancelEmulation != null) {
                    cancelEmulation.run();
                    cancelEmulation = null;
                }
            }
        }
        final EmulationRequest request = new EmulationRequest();
        whenReady(request);
        return request::cancel;
    }

    public Runnable emulateSendNFT(String address, TL_wallet.nftItem collectible, Utilities.Callback2<TL_wallet.walletTransaction, String> whenDone) {
        return emulateSendNFT(address, collectible, null, whenDone);
    }

    public Runnable emulateSendNFT(String address, TL_wallet.nftItem collectible, String comment, Utilities.Callback2<TL_wallet.walletTransaction, String> whenDone) {
        class EmulationRequest implements Runnable {
            private volatile boolean cancelled;
            private Runnable cancelEmulation;

            @Override
            public synchronized void run() {
                if (cancelled) return;
                cancelEmulation = engine.emulateSendNFT(address, collectible.address, comment, (transaction, error) -> {
                    if (transaction != null) {
                        transaction.nft = collectible;
                        transaction.comment = comment;
                        transaction.date = getConnectionsManager().getCurrentTime();
                    }
                    if (!cancelled) whenDone.run(transaction, error);
                });
            }

            public synchronized void cancel() {
                if (cancelled) return;
                cancelled = true;
                if (cancelEmulation != null) {
                    cancelEmulation.run();
                    cancelEmulation = null;
                }
            }
        }
        final EmulationRequest request = new EmulationRequest();
        whenReady(request);
        return request::cancel;
    }

    public void send(String address, long amount, String comment, Utilities.Callback<String> whenSent) {
        send(address, amount, comment, null, whenSent);
    }

    public void send(String address, long amount, String comment, byte[] comment_recipient_public_key, Utilities.Callback<String> whenSent) {
        send(null, address, amount, comment, comment_recipient_public_key, whenSent);
    }

    public void send(TLGen_User user, String address, long amount, Utilities.Callback<String> whenSent) {
        send(user, address, amount, null, null, whenSent);
    }

    public void send(TLGen_User user, String address, long amount, String comment, Utilities.Callback<String> whenSent) {
        send(user, address, amount, comment, null, whenSent);
    }

    public void send(TLGen_User user, String address, long amount, String comment, byte[] comment_recipient_public_key, Utilities.Callback<String> whenSent) {
        send(user, address, amount, comment, comment_recipient_public_key, null, null, whenSent);
    }

    public void send(TLGen_User user, String address, long amount, String comment, byte[] commentPublicKey,
                     String domain, Utilities.Callback<String> whenSent) {
        send(user, address, amount, comment, commentPublicKey, null, domain, whenSent);
    }

    public void send(TLGen_User user, String address, long amount, String comment, byte[] commentPublicKey,
                     String domain, Utilities.Callback<String> whenSent,
                     Utilities.Callback<TL_wallet.walletTransaction> whenQueued) {
        send(user, address, amount, comment, commentPublicKey, null, domain, whenSent, whenQueued);
    }

    static TL_wallet.WalletTransactionPeer createRecipientPeer(TLGen_User user, String address, String domain) {
        final TL_wallet.WalletTransactionPeer peer;
        if (user != null) {
            peer = new TL_wallet.walletTransactionPeerUser();
            peer.user_id = user.id;
        } else {
            peer = new TL_wallet.walletTransactionPeerAddress();
        }
        peer.address = address;
        peer.domain = TextUtils.isEmpty(domain) || "null".equals(domain) ? null : domain;
        return peer;
    }

    static TL_wallet.WalletTransactionPeer mergeRecipientPeer(TL_wallet.WalletTransactionPeer local,
                                                               TL_wallet.WalletTransactionPeer remote) {
        if (remote != null && local != null && addressEquals(local.address, remote.address)) {
            if (TextUtils.isEmpty(remote.domain) || "null".equals(remote.domain)) remote.domain = local.domain;
            if (remote instanceof TL_wallet.walletTransactionPeerAddress && local instanceof TL_wallet.walletTransactionPeerUser) {
                local.domain = remote.domain;
                return local;
            }
        }
        return remote;
    }

    public void sendNFT(String address, TL_wallet.nftItem collectible, Utilities.Callback<String> whenSent) {
        sendNFT(null, address, collectible, whenSent);
    }

    public void sendNFT(TLGen_User user, String address, TL_wallet.nftItem collectible, Utilities.Callback<String> whenSent) {
        sendNFT(user, address, collectible, null, whenSent);
    }

    public void sendNFT(TLGen_User user, String address, TL_wallet.nftItem collectible, String comment, Utilities.Callback<String> whenSent) {
        send(user, address, 0, comment, null, collectible, null, whenSent);
    }

    private void send(TLGen_User user, String address, long amount, String comment, byte[] comment_recipient_public_key, TL_wallet.nftItem collectible, String domain, Utilities.Callback<String> whenSent) {
        send(user, address, amount, comment, comment_recipient_public_key, collectible, domain, whenSent, null);
    }

    private void send(TLGen_User user, String address, long amount, String comment, byte[] comment_recipient_public_key,
                      TL_wallet.nftItem collectible, String domain, Utilities.Callback<String> whenSent,
                      Utilities.Callback<TL_wallet.walletTransaction> whenQueued) {
        send(user, address, amount, comment, comment_recipient_public_key, collectible, domain, whenSent, whenQueued, null, null, null);
    }

    /**
     * A wallet message prepared by the server for an on-chain gift operation (Fragment listings:
     * payments.starGiftOnchainSalePayload; TON offers: payments.starGiftOnchainOfferTxMessage). It is signed as is:
     * the destination, value, body and state init are never changed or recomputed on the client.
     */
    public static final class PreparedMessage {
        /** Wallet send mode used by the engine for exact-amount transfers: pay fees separately + ignore errors. */
        public static final int MODE_DEFAULT = 3;

        public final String address;
        public final long amount;
        public final byte[] body;
        public final byte[] stateInit;
        public final int mode;
        /** The same operation for a gas-paying relayer (sent as data_gasless), or null. */
        public PreparedMessage gasless;
        /**
         * All the messages one wallet message sends, in the server's order (this one's fields are the first's, its
         * amount their total), or null for a single message: a fixed price sale is listed with the sale contract's
         * deploy and the NFT transfer signed together.
         */
        private List<PreparedMessage> batch;
        /** See {@link #withPending}; null: the pending row is a plain transfer to {@link #address}. */
        private TL_wallet.WalletOnchainGiftAction pendingAction;
        private TL_stars.StarGift pendingGift;
        /** See {@link #asTopUp}. */
        private boolean topUp;
        /** See {@link #withPendingStaking}. */
        private TLGen_WalletStakingAction pendingStaking;
        private long pendingStakingAmount;
        /**
         * wallet.sendTransfer with this message went to the server: from then on a failed send may still have been
         * broadcast, so it is not "nothing sent" any more.
         */
        public volatile boolean handedToServer;

        public PreparedMessage(String address, long amount, byte[] body, byte[] stateInit, int mode) {
            this.address = address;
            this.amount = amount;
            this.body = body;
            this.stateInit = stateInit;
            this.mode = mode;
        }

        public List<PreparedMessage> messages() {
            return batch != null ? batch : Collections.singletonList(this);
        }

        /** Whether the engine signs every message exactly as the server prepared it (see {@link #MODE_DEFAULT}). */
        public boolean isSignable() {
            for (PreparedMessage m : messages()) {
                if (m.mode != MODE_DEFAULT) return false;
            }
            return true;
        }

        /** Gasless variant (payments.starGiftOnchainOfferTx.gasless_message); one the wallet can't sign as is is dropped. */
        public PreparedMessage withGasless(PreparedMessage gasless) {
            this.gasless = gasless != null && gasless.isSignable() ? gasless : null;
            return this;
        }

        /**
         * What the operation is, for its row in the wallet's history while it is being sent: the row is made like the
         * server's walletTransactionPeerOnchainGift one with this action and gift (the gift's plate with the status,
         * the gift sheet on a tap) instead of a transfer to the contract's address. Changes nothing in what is signed.
         */
        public PreparedMessage withPending(TL_wallet.WalletOnchainGiftAction action, TL_stars.StarGift gift) {
            this.pendingAction = action;
            this.pendingGift = gift;
            return this;
        }

        /**
         * A staking operation: the pending row is drawn like the server's walletTransactionPeerStaking one with this
         * action and amount (net: the pool's gas reserve isn't shown), not as a transfer to the pool or the jetton wallet.
         */
        public PreparedMessage withPendingStaking(TLGen_WalletStakingAction action, long amount) {
            this.pendingStaking = action;
            this.pendingStakingAmount = amount;
            return this;
        }

        /**
         * A payment the server credits by the comment in its body (a listing for Stars paid with Grams): the address is
         * a top-up one, so the confirmed row, a plain transfer there, keeps showing the purchase of the pending gift
         * (see {@link #withPending}) instead of offering to send to that address again.
         */
        public PreparedMessage asTopUp() {
            this.topUp = true;
            return this;
        }

        public static PreparedMessage of(TLGen_payments_StarGiftOnchainSalePayload_starGiftOnchainSalePayload payload) {
            return new PreparedMessage(payload.nft_address, payload.amount, payload.payload, null, MODE_DEFAULT);
        }

        /**
         * A fixed price sale operation: its messages in one wallet message, with gasless_messages as the alternative
         * set (not an addition) for a relayer.
         */
        public static PreparedMessage of(TLGen_payments_StarGiftOnchainSalePayload_starGiftOnchainFixedSalePayload payload) {
            final PreparedMessage message = of(payload.messages);
            if (payload.gasless_messages != null && !payload.gasless_messages.isEmpty()) {
                message.withGasless(of(payload.gasless_messages));
            }
            return message;
        }

        public static PreparedMessage of(List<TLGen_payments_StarGiftOnchainOfferTxMessage> messages) {
            if (messages == null || messages.isEmpty() || messages.size() > 255) {
                throw new IllegalArgumentException("Invalid prepared message count");
            }
            if (messages.size() == 1) {
                return of(messages.get(0));
            }
            final ArrayList<PreparedMessage> list = new ArrayList<>(messages.size());
            long total = 0;
            for (TLGen_payments_StarGiftOnchainOfferTxMessage m : messages) {
                final PreparedMessage message = of(m);
                list.add(message);
                total += message.amount;
            }
            final PreparedMessage first = list.get(0);
            final PreparedMessage result = new PreparedMessage(first.address, total, first.body, first.stateInit, first.mode);
            result.batch = Collections.unmodifiableList(list);
            return result;
        }

        public static PreparedMessage of(TLGen_payments_StarGiftOnchainOfferTxMessage message) {
            final byte[] stateInit = message.init_state != null ? TonBoc.stateInit(message.init_state.code, message.init_state.data) : null;
            return new PreparedMessage(message.destination, message.value, message.body, stateInit, message.mode);
        }
    }

    /**
     * Sends a server-prepared on-chain message. whenSent gets null or an error; whenCompleted receives whether the
     * queued transaction eventually succeeded.
     */
    public void sendPreparedMessage(PreparedMessage message, Utilities.Callback<String> whenSent, Utilities.Callback<Boolean> whenCompleted) {
        sendPreparedMessage(message, whenSent, whenCompleted, null);
    }

    /**
     * {@code whenSent} runs once the send is queued (before signing), {@code whenBroadcast} only after the server took
     * the signed message, {@code whenCompleted} with the on-chain outcome.
     */
    public void sendPreparedMessage(PreparedMessage message, Utilities.Callback<String> whenSent, Utilities.Callback<Boolean> whenCompleted, Runnable whenBroadcast) {
        final GramWalletTonConnect.Transaction raw;
        final String friendlyAddress;
        try {
            raw = preparedTransaction(message);
            friendlyAddress = raw.messages.get(0).address;
        } catch (Exception e) {
            err("sendPreparedMessage: invalid message", e);
            if (whenSent != null) whenSent.run(e.getMessage() == null ? "NULL_ERROR" : e.getMessage());
            return;
        }
        GramWalletTonConnect.Transaction rawGasless = null;
        if (message.gasless != null) {
            try {
                rawGasless = preparedTransaction(message.gasless);
            } catch (Exception e) {
                err("sendPreparedMessage: invalid gasless message, sending the normal one", e);
            }
        }
        send(null, friendlyAddress, message.amount, null, null, null, null, whenSent, whenCompleted == null && whenBroadcast == null ? null : transaction -> {
            if (whenCompleted != null) completionCallbacks.put(transaction, whenCompleted);
            if (whenBroadcast != null) broadcastCallbacks.put(transaction, whenBroadcast);
        }, raw, rawGasless, message);
    }

    /** Emulates sendPreparedMessage with a fake signature to estimate its fee; never unlocks the phrase. */
    public Runnable emulatePreparedMessage(PreparedMessage message, Utilities.Callback2<TL_wallet.walletTransaction, String> whenDone) {
        final GramWalletTonConnect.Transaction raw;
        try {
            raw = preparedTransaction(message);
        } catch (Exception e) {
            err("emulatePreparedMessage: invalid message", e);
            AndroidUtilities.runOnUIThread(() -> whenDone.run(null, e.getMessage() == null ? "NULL_ERROR" : e.getMessage()));
            return () -> {};
        }
        final boolean[] cancelled = new boolean[1];
        whenReady(() -> {
            if (cancelled[0]) return;
            if (engine == null) {
                whenDone.run(null, "NULL_ENGINE");
                return;
            }
            engine.previewTonConnect(raw, (transaction, error) -> {
                if (!cancelled[0]) whenDone.run(transaction, error);
            });
        });
        return () -> cancelled[0] = true;
    }

    /** A queued send that wasn't signed or wasn't taken by the server (wallet.sendTransfer failed). */
    public static final String ERROR_SEND_FAILED = "WALLET_SEND_FAILED";
    /**
     * wallet.sendTransfer failed or answered without the sent transaction after the signed message went to the server:
     * it may still be broadcast, so the same payment must not be offered again right away.
     */
    public static final String ERROR_SEND_UNCERTAIN = "WALLET_SEND_UNCERTAIN";

    /** The user closed the password request the send needed for the secret phrase: nothing was queued, no error to show. */
    public static final String ERROR_CANCELLED = "WALLET_SEND_CANCELLED";
    /** The device's protection of the wallet's keys couldn't be passed (no fingerprint or credential, timed out). */
    public static final String ERROR_UNLOCK_FAILED = "WALLET_UNLOCK_FAILED";

    /**
     * The send didn't start because the user closed the wallet's own request for the password (ERROR_CANCELLED) or
     * the passcode (PASSCODE_FAILED): the caller takes its loading state back and shows no error.
     */
    public static boolean isCancelled(String error) {
        return ERROR_CANCELLED.equals(error) || "PASSCODE_FAILED".equalsIgnoreCase(error);
    }

    /** Error text of a message this wallet can't sign exactly as the server prepared it. */
    public static final String ERROR_UNSUPPORTED_SEND_MODE = "WALLET_UNSUPPORTED_SEND_MODE";

    /** All the prepared messages as one TON Connect transaction: the engine signs them in one wallet message. */
    private static GramWalletTonConnect.Transaction preparedTransaction(PreparedMessage prepared) throws Exception {
        final JSONArray messages = new JSONArray();
        for (PreparedMessage m : prepared.messages()) {
            if (m.mode != PreparedMessage.MODE_DEFAULT) {
                // The engine always signs exact-amount messages with mode 3; signing a different mode than the server
                // prepared could lose funds (e.g. carry-balance modes), so refuse instead.
                throw new IllegalArgumentException(ERROR_UNSUPPORTED_SEND_MODE);
            }
            final String address;
            if (m.address.indexOf(':') >= 0) {
                // Deploying messages (with state init) go non-bounceable, like TON Connect wallets do.
                address = rawAddressToFriendly(m.address, m.stateInit == null);
            } else {
                address = m.address;
            }
            final JSONObject message = new JSONObject()
                .put("address", address)
                .put("amount", Long.toString(m.amount));
            if (m.body != null && m.body.length > 0) {
                message.put("payload", android.util.Base64.encodeToString(m.body, android.util.Base64.NO_WRAP));
            }
            if (m.stateInit != null && m.stateInit.length > 0) {
                message.put("stateInit", android.util.Base64.encodeToString(m.stateInit, android.util.Base64.NO_WRAP));
            }
            messages.put(message);
        }
        return new GramWalletTonConnect.Transaction(new JSONObject().put("messages", messages));
    }

    private static String depositAddress(TLGen_payments_StarGiftDepositPayload deposit) {
        return deposit.nft_address.indexOf(':') >= 0 ? rawAddressToFriendly(deposit.nft_address, true) : deposit.nft_address;
    }

    private static GramWalletTonConnect.Transaction depositTransaction(TLGen_payments_StarGiftDepositPayload deposit) throws Exception {
        return new GramWalletTonConnect.Transaction(new JSONObject().put("messages", new JSONArray().put(new JSONObject()
                .put("address", depositAddress(deposit))
                .put("amount", Long.toString(deposit.amount))
                .put("payload", android.util.Base64.encodeToString(deposit.payload, android.util.Base64.NO_WRAP)))));
    }

    /** Sends a server-prepared NFT transfer (payments.depositStarGift) moving the collectible to a Telegram account. */
    public void depositNFT(TLGen_User user, TL_wallet.nftItem collectible, TLGen_payments_StarGiftDepositPayload deposit, Utilities.Callback<String> whenSent) {
        depositNFT(user, collectible, deposit, whenSent, null);
    }

    /** whenCompleted receives whether the queued transaction eventually succeeded. */
    public void depositNFT(TLGen_User user, TL_wallet.nftItem collectible, TLGen_payments_StarGiftDepositPayload deposit, Utilities.Callback<String> whenSent, Utilities.Callback<Boolean> whenCompleted) {
        final GramWalletTonConnect.Transaction raw;
        final String address;
        try {
            address = depositAddress(deposit);
            raw = depositTransaction(deposit);
        } catch (Exception e) {
            err("depositNFT: invalid payload", e);
            if (whenSent != null) whenSent.run(e.getMessage() == null ? "NULL_ERROR" : e.getMessage());
            return;
        }
        send(user, address, 0, null, null, collectible, null, whenSent, whenCompleted == null ? null : transaction -> completionCallbacks.put(transaction, whenCompleted), raw, null, null);
    }

    /** Emulates depositNFT with a fake signature to estimate its fee; never unlocks the phrase. */
    public Runnable emulateDepositNFT(TLGen_payments_StarGiftDepositPayload deposit, Utilities.Callback2<TL_wallet.walletTransaction, String> whenDone) {
        final GramWalletTonConnect.Transaction raw;
        try {
            raw = depositTransaction(deposit);
        } catch (Exception e) {
            err("emulateDepositNFT: invalid payload", e);
            AndroidUtilities.runOnUIThread(() -> whenDone.run(null, e.getMessage() == null ? "NULL_ERROR" : e.getMessage()));
            return () -> {};
        }
        final boolean[] cancelled = new boolean[1];
        whenReady(() -> {
            if (cancelled[0]) return;
            if (engine == null) {
                whenDone.run(null, "NULL_ENGINE");
                return;
            }
            engine.previewTonConnect(raw, (transaction, error) -> {
                if (!cancelled[0]) whenDone.run(transaction, error);
            });
        });
        return () -> cancelled[0] = true;
    }

    private void send(TLGen_User user, String address, long amount, String comment, byte[] comment_recipient_public_key,
                      TL_wallet.nftItem collectible, String domain, Utilities.Callback<String> whenSent,
                      Utilities.Callback<TL_wallet.walletTransaction> whenQueued, GramWalletTonConnect.Transaction raw,
                      GramWalletTonConnect.Transaction rawGasless, PreparedMessage prepared) {
        final String sourceAddress = getAddress();
        log("send to " + address + ", amount " + amount + ", when ready...");
        whenReady(() -> {
            final Runnable runnable = () -> {
                log("send " + address + ": ready, get secret phrase");
                // A password request closed by the user is reported (ERROR_CANCELLED) like a closed passcode sheet
                // (PASSCODE_FAILED): without it the caller never heard back and its button kept loading. Callers tell
                // the two from errors with isCancelled().
                getSecretPhrase(false, true, true, (phrase, error) -> {
                    if (error != null) {
                        if (whenSent != null) whenSent.run(error);
                        else if (!isCancelled(error)) BulletinFactory.showError(error);
                        return;
                    }
                    if (phrase == null) {
                        if (whenSent != null) whenSent.run("NULL_ERROR");
                        else BulletinFactory.showError("NULL_ERROR");
                        return;
                    }
                    if (engine == null) {
                        if (whenSent != null) whenSent.run("NULL_ENGINE");
                        else BulletinFactory.showError("NULL_ENGINE");
                        return;
                    }

                    if (collectible != null && !addressEquals(sourceAddress, getAddress())) {
                        if (whenSent != null) whenSent.run("WALLET_CHANGED");
                        return;
                    }
                    final TransactionsList transactions = getTransactions();
                    final TL_wallet.walletTransaction transaction = new TL_wallet.walletTransaction();
                    transaction.incoming = false;
                    transaction.pending = true;
                    transaction.comment = comment;
                    transaction.comment_encrypted = false;
                    transaction.comment_encrypted_preparing = collectible == null
                            && comment_recipient_public_key != null && !TextUtils.isEmpty(comment);
                    transaction.date = getConnectionsManager().getCurrentTime();
                    transaction.amount = amount;
                    transaction.nft = collectible;
                    if (prepared != null && prepared.pendingAction != null) {
                        // A server-prepared gift operation: the row is made the way the server's one will be (drawn
                        // through OnchainGiftTransaction), not as a transfer to the sale or offer contract. Only its
                        // look: the row stays outgoing for the matching, and isn't tracked as a collectible transfer.
                        final TL_wallet.walletTransactionPeerOnchainGift peer = new TL_wallet.walletTransactionPeerOnchainGift();
                        peer.action = prepared.pendingAction;
                        peer.address = OnchainGiftTransaction.counterpartyOf(peer.action);
                        transaction.peer = peer;
                        transaction.nft = pendingGiftItem(prepared.pendingGift);
                        transaction.amount = pendingGiftAmount(peer.action, amount);
                    } else if (prepared != null && prepared.pendingStaking != null) {
                        final TL_wallet.walletTransactionPeerStaking peer = new TL_wallet.walletTransactionPeerStaking();
                        peer.action = prepared.pendingStaking;
                        peer.address = address;
                        transaction.peer = peer;
                        transaction.amount = prepared.pendingStakingAmount;
                    } else if (raw != null && collectible != null) {
                        // Server-prepared deposit: the destination is the gift contract, show it like server's gift transfer.
                        final TL_wallet.walletTransactionPeerTelegramGift peer = new TL_wallet.walletTransactionPeerTelegramGift();
                        peer.own_profile = user != null && user.id == UserConfig.getInstance(currentAccount).getClientUserId();
                        transaction.peer = peer;
                    } else {
                        transaction.peer = createRecipientPeer(user, address, domain);
                    }

                    final Runnable fail = () -> {
                        if (!transaction.pending && !transaction.failed && !TextUtils.isEmpty(transaction.id)) return;
                        transaction.pending = false;
                        transaction.failed = true;
                        broadcastCallbacks.remove(transaction);
                        final Utilities.Callback<Boolean> whenCompleted = completionCallbacks.remove(transaction);
                        if (whenCompleted != null) whenCompleted.run(false);
                        if (collectible != null && nfts != null) nfts.onTransferUpdated(transaction);
                        transactions.updatedTransactions();
                        transactions.notifyUpdate();
                        transactions.invalidate();
                        onWalletPageUpdate();
                    };
                    final long random_id = Utilities.random.nextLong();
                    transaction.random_id = random_id;
                    if (prepared != null && prepared.topUp) rememberTopUp(prepared);
                    pendingTransactions.add(0, transaction);
                    if (collectible != null) getCollectibles().onTransferQueued(transaction);
                    transactions.updatedTransactions();
                    transactions.notifyUpdate();
                    onWalletPageUpdate();

                    final SendMessagesHelper sendMessages = SendMessagesHelper.getInstance(currentAccount);
                    final MessageObject localMessage = user != null && user.id != UserConfig.getInstance(currentAccount).getClientUserId() && collectible == null
                            ? sendMessages.createSendingGramTransfer(user, address, amount, transaction.comment, transaction.comment_encrypted, transaction.comment_encrypted_preparing, random_id)
                            : null;
                    // Normal chat history does not restore random_id from storage.
                    transaction.localMessageId = localMessage == null ? 0 : localMessage.getId();

                    if (whenQueued != null) whenQueued.run(transaction);
                    if (whenSent != null) {
                        whenSent.run(null);
                    }

                    final String relayer_address = gasless == null || TextUtils.isEmpty(gasless.relayer_address) || !gasless.available ? null : gasless.relayer_address;

                    log("prepare sending");
                    final Utilities.Callback3<TLMethod_wallet_sendTransfer, String, String> onPrepared = (sendTransfer, encrypted_comment, error2) -> {
                        if (sendTransfer == null) {
                            fail.run();
                            sendMessages.completeSendingGramTransfer(localMessage, null, false);
                            err("failed sending: " + (error2 != null ? error2 : "NULL_ERROR"));
                            return;
                        }
                        if (encrypted_comment != null) {
                            transaction.comment = encrypted_comment;
                            transaction.comment_encrypted = true;
                        }
                        if (addressEquals(getAddress(), address)) {
                            sendTransfer.data_gasless = null;
                        }
                        transaction.comment_encrypted_preparing = false;
                        sendMessages.updateSendingGramTransferComment(localMessage, transaction.comment, transaction.comment_encrypted);
                        transaction.gasless = sendTransfer.data_gasless != null;
                        transaction.gaslessMessageBodyHash = sendTransfer.gaslessMessageBodyHash;
                        transaction.normalMessageBodyHash = sendTransfer.normalMessageBodyHash;
                        transactions.updatedTransactions();
                        transactions.notifyUpdate();
                        sendTransfer.random_id = random_id;
                        sendTransfer.user_id = MessagesController.getInstance(currentAccount).getInputUser(user);
                        onWalletPageUpdate();
                        log("prepared sendTransfer, sending");
                        if (prepared != null) prepared.handedToServer = true;
                        getConnectionsManager().sendRequestTyped(sendTransfer, AndroidUtilities::runOnUIThread, (updates, error3) -> {
                            final TLGen_Update_updateSentWalletTransaction sentTransfer = getSentTransaction(updates);
                            final boolean success = error3 == null && sentTransfer != null && isValidMessageHash(sentTransfer.msg_hash);
                            final boolean confirmed = !transaction.pending && !transaction.failed && !TextUtils.isEmpty(transaction.id);
                            sendMessages.completeSendingGramTransfer(localMessage, updates, success || confirmed);
                            if (updates != null) processTransferUpdates(updates);
                            if (!success) {
                                fail.run();
                                err("sendTransfer: " + (error3 != null && error3.text != null ? error3.text : "NULL_ERROR"));
                                return;
                            }

                            log("transfer is sent, msg_hash=" + sentTransfer.msg_hash + ", gasless=" + sentTransfer.gasless);
                            final Runnable whenBroadcast = broadcastCallbacks.remove(transaction);
                            if (whenBroadcast != null) whenBroadcast.run();

                            applySentTransaction(transaction, sentTransfer);
                        });
                    };
                    if (raw != null && rawGasless != null) {
                        engine.prepareTonConnectTransferPair(phrase, raw, rawGasless, "prepared:" + random_id,
                                (transfer, prepareError) -> onPrepared.run(transfer, null, prepareError));
                    } else if (raw != null) {
                        engine.prepareTonConnectTransfer(phrase, raw, "deposit:" + random_id,
                                (transfer, prepareError) -> onPrepared.run(transfer, null, prepareError));
                    } else if (collectible != null) {
                        engine.prepareSendNFT(phrase, address, collectible.address, comment,
                                (transfer, prepareError) -> onPrepared.run(transfer, null, prepareError));
                    } else {
                        engine.prepareSend(phrase, address, amount, comment, comment_recipient_public_key, relayer_address, onPrepared);
                    }
                });
            };
            if (needsPasscode() && !needsFingerprint()) {
                log("send " + address + ": asking passcode");
                final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                if (lastFragment == null) {
                    // nowhere to ask the passcode: told like a closed passcode sheet, or the caller waits forever
                    if (whenSent != null) whenSent.run("PASSCODE_FAILED");
                    return;
                }
                final BaseFragment.BottomSheetParams bottomSheetParams = new BaseFragment.BottomSheetParams();
                bottomSheetParams.transitionFromLeft = true;
                bottomSheetParams.allowNestedScroll = false;
                final boolean[] entered = new boolean[]{false};
                final PasscodeActivity fragment = new PasscodeActivity(PasscodeActivity.TYPE_ENTER_CODE_TO_GRAM_WALLET) {
                    @Override
                    public void onFragmentDestroy() {
                        super.onFragmentDestroy();
                        if (!entered[0] && whenSent != null) {
                            whenSent.run("PASSCODE_FAILED");
                        }
                    }
                };
                fragment.setOnEnteredCode(() -> {
                    if (entered[0]) return;
                    entered[0] = true;
                    runnable.run();
                });
                lastFragment.showAsSheet(fragment, bottomSheetParams);
            } else {
                runnable.run();
            }
        });
    }

    public void decryptTransactionComment(String encryptedComment, String senderAddress, Utilities.Callback2<String /* comment */, String /* error */> whenDone) {
        log("decrypting transaction comment");
        getSecretPhrase(true, false, (phrase, error) -> {
            if (phrase == null) {
                err("decrypting transaction comment, failed to get secret phrase");
                whenDone.run(null, error == null ? "NULL_ERROR" : error);
                return;
            }
            final String comment;
            try {
                comment = WalletEngine2.decryptComment(phrase, senderAddress, encryptedComment);
            } catch (Exception e) {
                err("failed to decrypt comment", e);
                whenDone.run(null, e == null || e.getMessage() == null ? "NULL_ERROR" : e.getMessage());
                return;
            }
            whenDone.run(comment, null);
        });
    }

    public static class PreviousWallet {
        public final String address;
        public int lastUsage;
        public long balance = -1;
        public byte[] publicKey;
        public boolean loading = true;
        public boolean outdated = false;

        private final GramWalletStorage storage;

        private PreviousWallet(GramWalletStorage storage) {
            this.storage = storage;
            address = storage.getAddress();
        }
    }

    private final ArrayList<PreviousWallet> previousWallets = new ArrayList<>();
    private final List<PreviousWallet> previousWalletsView = Collections.unmodifiableList(previousWallets);
    private String previousWalletAddress;
    private final Runnable onLocalWalletsChanged = () -> {
        refreshPreviousWallets();
        notifyUpdate();
    };

    public List<PreviousWallet> getPreviousWallets() {
        return previousWalletsView;
    }

    public long getBalanceOfPreviousWallets() {
        // Until the state came the current wallet's address is unknown, and the stored wallets hold it too: it would
        // be counted as an old one.
        if (TextUtils.isEmpty(getAddress())) return 0;
        long balance = 0;
        for (PreviousWallet wallet : previousWallets) {
            if (!wallet.outdated && wallet.balance >= 0) balance += wallet.balance;
        }
        return balance;
    }

    private void refreshPreviousWallets() {
        previousWalletAddress = getAddress();
        final ArrayList<String> addresses = GramWalletStorage.getWallets(ApplicationLoader.applicationContext,
                UserConfig.getInstance(currentAccount).getClientUserId());
        addresses.remove(previousWalletAddress);
        final HashMap<String, PreviousWallet> existing = new HashMap<>();
        for (PreviousWallet wallet : previousWallets) existing.put(wallet.address, wallet);
        previousWallets.clear();
        for (String address : addresses) {
            PreviousWallet wallet = existing.get(address);
            if (wallet == null) {
                wallet = new PreviousWallet(new GramWalletStorage(ApplicationLoader.applicationContext, currentAccount, address));
            }
            wallet.lastUsage = wallet.storage.getLastUsage();
            previousWallets.add(wallet);
            getAddressBalanceAndPublicKey(address);
            updatePreviousWallet(cachedAddressInfos.get(address));
        }
        Collections.sort(previousWallets, (a, b) -> Integer.compare(b.lastUsage, a.lastUsage));
    }

    private void updatePreviousWallet(AddressInfo info) {
        if (info == null) return;
        for (PreviousWallet wallet : previousWallets) {
            if (!TextUtils.equals(wallet.address, info.address)) continue;
            wallet.balance = info.balance;
            wallet.publicKey = info.publicKey;
            wallet.loading = !info.done;
            wallet.outdated = info.publicKey != null && info.publicKey.length > 0 && !wallet.storage.containsSecretPhrase(info.publicKey);
        }
    }

    /** The phrase is valid only during received.run(); copy it before retaining it. */
    public void getSecretPhrase(Utilities.Callback2<SecretPhrase /* secretPhrase */, String /* error */> received) {
        getSecretPhrase(false, true, received);
    }

    public void getSecretPhrase(boolean sheet, boolean progress, Utilities.Callback2<SecretPhrase /* secretPhrase */, String /* error */> received) {
        getSecretPhrase(sheet, progress, false, received);
    }

    /**
     * {@code reportCancel}: a password request closed without a result is delivered as {@link #ERROR_CANCELLED}.
     * Without it nothing is delivered then, as before: only for callers that take that error without showing it.
     */
    private void getSecretPhrase(boolean sheet, boolean progress, boolean reportCancel, Utilities.Callback2<SecretPhrase /* secretPhrase */, String /* error */> received) {
        log("getSecretPhrase: whenReady...");
        whenReady(() -> {
            log("getSecretPhrase: ready!");
            final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
            if (storage.containsSecretPhrase(state.public_key)) {
                log("getSecretPhrase: device has secured phrase, requesting");
                storage.getSecretPhrase(state.public_key, secretPhrase -> {
                    if (secretPhrase != null) {
                        received.run(secretPhrase, null);
                        return;
                    }
                    final Exception storageError = storage.getLastError();
                    final String reason = storageError != null ? storageError.getMessage() : null;
                    if ("AUTH_CANCELED".equals(reason)) {
                        // the fingerprint or device credential prompt closed without unlocking: as a closed password
                        // request, delivered only to callers that take the cancel
                        log("getSecretPhrase: unlock canceled");
                        if (reportCancel) received.run(null, ERROR_CANCELLED);
                        return;
                    }
                    err("getSecretPhrase: local phrase unavailable: " + reason);
                    received.run(null, reason != null && reason.startsWith("AUTH_") ? ERROR_UNLOCK_FAILED : "LOCAL_STORAGE_ERROR");
                });
                return;
            }
            if (!state.backup_enabled) {
                err("getSecretPhrase: no server backup!");
                received.run(null, "NO_LOCAL_BACKUP");
                return;
            }
            log("getSecretPhrase: exportSecretPhrase through password request");
            PasswordRequest.open(currentAccount, password -> {
                final TLMethod_wallet_exportSecretPhrase req = new TLMethod_wallet_exportSecretPhrase();
                req.password = password;
                return req;
            }, (secretParts, error, password) -> {
                if (secretParts == null) {
                    err("getSecretPhrase: no secret parts: " + (error != null && error.text != null ? error.text : "NULL_ERROR"));
                    received.run(null, error != null && error.text != null ? error.text : "NULL_ERROR");
                    return;
                }
                fetchSecretPhrase(secretParts, (phrase, error2) -> received.run(phrase, error2));
            }, sheet, progress, null, !reportCancel ? null : () -> {
                err("getSecretPhrase: password request closed without a result");
                received.run(null, ERROR_CANCELLED);
            });
        });
    }

    private void fetchSecretPhrase(TLGen_wallet_SecretPhraseParts secretPhraseParts, Utilities.Callback2<SecretPhrase /* secretPhrase */, String /* error */> received) {
        final ArrayList<Integer> dcs = secretPhraseParts.dcs;
        if (dcs.size() <= 0) {
            err("getSecretPhrase: no secret parts, zero dcs");
            received.run(null, "WALLET_SECRET_PARTS_EMPTY");
            return;
        }

        final AlertDialog progressDialog = new AlertDialog(getContext(), AlertDialog.ALERT_TYPE_SPINNER);
        progressDialog.showDelayed(500);

        final long private_key = ConferenceCall.key_generate_temporary_private_key();
        final byte[] public_key = ConferenceCall.key_to_public_key(private_key);

        final boolean[] loaded = new boolean[dcs.size()];
        final TLGen_wallet_EncryptedSecretPhrasePart[] parts = new TLGen_wallet_EncryptedSecretPhrasePart[dcs.size()];
        final TLRPC.TL_error[] errors = new TLRPC.TL_error[dcs.size()];

        for (int i = 0; i < dcs.size(); ++i) {
            final int index = i;
            final int dc = dcs.get(i);
            log("getSecretPhrase: requesting " + index + " part from dc" + dc);
            final TLMethod_wallet_fetchEncryptedSecretPhrasePart request = new TLMethod_wallet_fetchEncryptedSecretPhrasePart();
            request.token = secretPhraseParts.token;
            request.public_key = public_key;
            getConnectionsManager().sendRequestTyped(request, AndroidUtilities::runOnUIThread, (part, err) -> {
                loaded[index] = true;
                parts[index] = part;
                errors[index] = err;

                log("getSecretPhrase: received " + index + " part from dc" + dc);

                boolean allLoaded = true;
                for (int j = 0; j < loaded.length; ++j)
                    if (!loaded[j])
                        allLoaded = false;
                if (!allLoaded) return;

                log("getSecretPhrase: received all parts");
                completeFetchingSecretPhrase(private_key, parts, errors, received, progressDialog);
            }, dc, 0);
        }
    }

    private void completeFetchingSecretPhrase(long private_key, TLGen_wallet_EncryptedSecretPhrasePart[] parts, TLRPC.TL_error[] errors, Utilities.Callback2<SecretPhrase /* secretPhrase */, String /* error */> received, AlertDialog progressDialog) {
        final Utilities.Callback2<SecretPhrase /* secretPhrase */, String /* error */> done = (phrase, error) -> {
            AndroidUtilities.runOnUIThread(() -> {
                SecretPhrase.deliver(phrase, value -> {
                    progressDialog.dismiss();
                    if (phrase != null && !phrase.isEmpty() && state instanceof TLGen_WalletState_walletState && storage != null && !storage.containsSecretPhrase(((TLGen_WalletState_walletState) state).public_key)) {
                        final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
                        storage.init(UserConfig.getInstance(currentAccount).getClientUserId(), state.public_key, phrase, null);
                    }
                    received.run(value, error);
                });
            });
        };
        for (int i = 0; i < parts.length; ++i) {
            if (parts[i] == null) {
                final TLRPC.TL_error error = errors[i];
                err("getSecretPhrase: part " + i + ": " + (errors != null && error.text != null ? error.text : "NULL_ERROR"));
                done.run(null, errors != null && error.text != null ? error.text : "NULL_ERROR");
                return;
            } else if (parts[i].data.length < 33) {
                err("getSecretPhrase: part " + i + " length < 33 (len=" + parts[i].data.length + ")");
                done.run(null, "WALLET_PART_" + i + "_INVALID");
                return;
            }
        }

        Utilities.stageQueue.postRunnable(() -> {
            SecretPhrase phrase = null;
            byte[] seed = null;
            try {
                for (int i = 0; i < parts.length; ++i) {
                    final int index = i;
                    final byte[] partFirst = Arrays.copyOfRange(parts[i].data, 0, 32);
                    final byte[] partSecond = Arrays.copyOfRange(parts[i].data, 32, parts[i].data.length);
                    final long pubId = ConferenceCall.key_from_public_key(partFirst);
                    final long symId = ConferenceCall.key_from_ecdh(private_key, pubId);
                    final byte[] plain = ConferenceCall.decrypt_message_for_one(symId, partSecond);
                    ConferenceCall.key_destroy(pubId);
                    final SerializedData data = new SerializedData(plain);
                    TL_wallet.mnemonic_decryptedKeyPart part = null;
                    try {
                        part = TL_wallet.mnemonic_decryptedKeyPart.TLdeserialize(data, data.readInt32(false), false);
                        if (part == null || part.share == null) {
                            err("getSecretPhrase: couldn't decrypt " + index + " part");
                            done.run(null, "WALLET_PART_" + index + "_CANT_DECRYPT");
                            return;
                        }
                        if (seed == null) {
                            seed = part.share.clone();
                        } else {
                            if (part.share.length != seed.length) {
                                err("getSecretPhrase: part " + index + " has length " + part.share.length + " while other had " + seed.length);
                                done.run(null, "WALLET_PART_SHARE_UNEQUAL_LENGHTS");
                                return;
                            }
                            for (int j = 0; j < seed.length; ++j) seed[j] ^= part.share[j];
                        }
                    } finally {
                        if (part != null && part.share != null) Arrays.fill(part.share, (byte) 0);
                        Arrays.fill(plain, (byte) 0);
                        data.cleanup();
                    }
                }
                if (seed == null) {
                    err("getSecretPhrase: no parts???");
                    done.run(null, "WALLET_NO_PARTS");
                    return;
                }

                phrase = new SecretPhrase(seed);
                Arrays.fill(seed, (byte) 0);
                final byte[] derivedPublicKey = WalletEngine2.secretPhraseToPublicKey(phrase);
                final byte[] serverPublicKey = state instanceof TLGen_WalletState_walletState ? ((TLGen_WalletState_walletState) state).public_key : null;
                final boolean mnemonicMatchesServerKey = derivedPublicKey != null && serverPublicKey != null && Arrays.equals(derivedPublicKey, serverPublicKey);
                if (!mnemonicMatchesServerKey) {
                    err("getSecretPhrase: mnemonic public key doesn't match one from server: server=" + Utilities.bytesToHex(serverPublicKey) + " derived=" + Utilities.bytesToHex(derivedPublicKey));
                    phrase.close();
                    done.run(null, "WALLET_WORDS_DONT_MATCH");
                    return;
                }
            } catch (Throwable e) {
                if (phrase != null) phrase.close();
                final String error = e == null || e.getMessage() == null ? "NULL_ERROR" : e.getMessage();
                done.run(null, error);
                err("getSecretPhrase: encryption error", e);
                return;
            } finally {
                if (seed != null) Arrays.fill(seed, (byte) 0);
            }

            log("getSecretPhrase, received the phrase!");
            done.run(phrase, null);
        });
    }

    public void makeSureSecretPhraseBackedUpLocally(Utilities.Callback<String /* error */> whenDone) {
        makeSureSecretPhraseBackedUpLocally(false, true, whenDone);
    }

    public void makeSureSecretPhraseBackedUpLocally(boolean sheet, boolean progress, Utilities.Callback<String /* error */> whenDone) {
        whenReady(() -> {
            final TLGen_WalletState_walletState state = (TLGen_WalletState_walletState) this.state;
            if (storage != null && TextUtils.equals(storage.getAddress(), state.address) && storage.containsSecretPhrase(state.public_key)) {
                whenDone.run(null);
                return;
            }
            getSecretPhrase(sheet, progress, (phrase, error) -> {
                if (error != null || phrase == null) {
                    whenDone.run(error != null ? error : "LOCAL_STORAGE_ERROR");
                    return;
                }
                if (storage == null) {
                    whenDone.run("STORAGE_NULL");
                    return;
                }
                if (!TextUtils.equals(storage.getAddress(), state.address)) {
                    whenDone.run("STORAGE_CHANGED");
                    return;
                }
                final SecretPhrase result = phrase.copy();
                storage.init(
                    UserConfig.getInstance(currentAccount).getClientUserId(),
                    state.public_key,
                    phrase,
                    error2 -> SecretPhrase.deliver(result, value -> whenDone.run(error2))
                );
            });
        });
    }

    public void createNewWallet(Utilities.Callback<String> whenDone) {
        PasswordRequest.open(currentAccount, password -> {
            final TLMethod_wallet_replaceWallet req = new TLMethod_wallet_replaceWallet();
            req.wallet = new TLGen_InputWalletReplacement_inputWalletNew();
            req.password = password;
            return req;
        }, (state, error, password) -> {
            if (error != null) {
                whenDone.run(error.text == null ? "NULL_ERROR" : error.text);
                return;
            }
            updateState(state);
            onWalletChanged();
            whenDone.run(null);
        });
    }

    public void importWallet(SecretPhrase phrase, Utilities.Callback<String /* error */> whenDone) {
        importWallet(false, true, phrase, whenDone);
    }

    public void importWallet(boolean sheet, boolean progress, SecretPhrase phrase, Utilities.Callback<String> whenDone) {
        try {
            if (!WalletEngine2.isTgWalletSecretPhrase(phrase)) {
                whenDone.run("WRONG_CONTRACT");
                return;
            }
        } catch (Exception e) {}
        final byte[] public_key, anchor_public_key;
        try {
            public_key = WalletEngine2.secretPhraseToPublicKey(phrase);
            anchor_public_key = WalletEngine2.secretPhraseToAnchorPublicKey(phrase);
        } catch (Exception e) {
            whenDone.run("INVALID_PHRASE");
            return;
        }
        final SecretPhrase owned = phrase.copy();
        log("import wallet: requesting proof challenge");
        PasswordRequest.<TLGen_WalletState>open(currentAccount, (password, send) -> {
            proveChallenge(owned, true, (proof, err2) -> {
                if (proof == null) {
                    whenDone.run(err2 == null ? "NULL_ERROR" : err2);
                    send.run(null);
                    return;
                }
                final TLMethod_wallet_replaceWallet req = new TLMethod_wallet_replaceWallet();
                final TLGen_InputWalletReplacement_inputWalletImported replacement = new TLGen_InputWalletReplacement_inputWalletImported();
                replacement.public_key = proof.publicKey;
                replacement.anchor_public_key = anchor_public_key;
                replacement.proof = new TLGen_WalletOwnershipProof();
                replacement.proof.signature = proof.signature;
                replacement.proof.timestamp = proof.timestamp;
                req.wallet = replacement;
                req.password = password;
                send.run(req);
            });
        }, (state, error, password) -> {
            if (error != null && "WALLET_PROOF_EXPIRED".equalsIgnoreCase(error.text)) {
                return;
            } else if (error != null) {
                whenDone.run(error.text == null ? "NULL_ERROR" : error.text);
                return;
            }
            updateState(state);
            // Import completes only after local persistence; propagate storage/authentication failures.
            new GramWalletStorage(getContext(), currentAccount, getAddress())
                .init(UserConfig.getInstance(currentAccount).getClientUserId(), public_key, owned, whenDone);
            onWalletChanged();
        }, sheet, progress, owned::close);
    }

    private void onWalletChanged() {
        clearPendingTransactions();
        gasless = null;
        requestGaslessInfo();
    }

    private void proveChallenge(SecretPhrase phrase, Utilities.Callback2<WalletEngine2.ImportedWalletProof, String /* error */> whenDone) {
        proveChallenge(phrase, false, whenDone);
    }

    private void proveChallenge(SecretPhrase input, boolean forImport, Utilities.Callback2<WalletEngine2.ImportedWalletProof, String /* error */> whenDone) {
        final SecretPhrase phrase = input.copy();
        log("requesting proof challenge");
        getConnectionsManager().sendRequestTyped(new TLMethod_wallet_getProofChallenge(), AndroidUtilities::runOnUIThread, (challenge, err) -> {
            if (challenge == null) {
                phrase.close();
                whenDone.run(null, err == null ? "NULL_ERROR" : err.text);
                return;
            }
            final int now = getConnectionsManager().getCurrentTime();
            log("received proof challenge, expires at " + challenge.expires + ", now = " + now + ", expires in " + (challenge.expires - now) + "s");
            Utilities.stageQueue.postRunnable(() -> {
                WalletEngine2.ImportedWalletProof _proof = null;
                Exception _exception = null;
                try {
                    _proof = forImport
                            ? WalletEngine2.createImportProof(phrase, challenge.domain, challenge.payload, now)
                            : WalletEngine2.createOwnershipProof(phrase, challenge.domain, challenge.payload, now);
                } catch (Exception e) {
                    err("createImportProof", e);
                    _exception = e;
                } finally {
                    phrase.close();
                }
                final WalletEngine2.ImportedWalletProof proof = _proof;
                final Exception exception = _exception;
                AndroidUtilities.runOnUIThread(() -> {
                    if (proof == null) {
                        err("failed to prove: " + (exception == null || exception.getMessage() == null ? "PROOF_ERROR" : exception.getMessage()), exception);
                        whenDone.run(null, exception == null || exception.getMessage() == null ? "PROOF_ERROR" : exception.getMessage());
                    } else {
                        log("proof done");
                        whenDone.run(proof, null);
                    }
                });
            });
        });
    }

    private final HashMap<String, TL_wallet.walletTransaction> transactionsCache = new HashMap<>();
    public void getTransaction(String id, Utilities.Callback<TL_wallet.walletTransaction> whenDone) {
        if (transactions != null) {
            for (TL_wallet.walletTransaction transaction : transactions.allTransactions) {
                if (TextUtils.equals(transaction.id, id)) {
                    whenDone.run(transaction);
                    return;
                }
            }
        }
        if (transactionsCache.get(id) != null) {
            whenDone.run(transactionsCache.get(id));
            return;
        }
        final TLMethod_wallet_getTransactionsByIDs request = new TLMethod_wallet_getTransactionsByIDs();
        request.id.add(id);
        getConnectionsManager().sendRequestTyped(request, AndroidUtilities::runOnUIThread, (transactions, error) -> {
            if (transactions == null || transactions.transactions.isEmpty()) {
                whenDone.run(null);
                return;
            }
            final TL_wallet.walletTransaction transaction = transactions.transactions.get(0);
            transactionsCache.put(id, transaction);
            whenDone.run(transaction);
        });
    }

    private final HashMap<Long, TLGen_WalletUserAddress> cachedWalletResolvesByUser = new HashMap<>();
    private final HashMap<String, TLGen_WalletUserAddress> cachedWalletResolvesByAddress = new HashMap<>();
    public void resolveWallet(TLGen_User user, boolean force, Utilities.Callback2<TLGen_WalletUserAddress, String /* error */> whenDone) {
        if (user == null) {
            whenDone.run(null, null);
            return;
        }
        if (cachedWalletResolvesByUser.containsKey(user.id)) {
            whenDone.run(cachedWalletResolvesByUser.get(user.id), null);
            return;
        }
        final TLMethod_wallet_getUserAddresses req = new TLMethod_wallet_getUserAddresses();
        req.force = force;
        req.id.add(MessagesController.getInstance(currentAccount).getInputUser(user));
        getConnectionsManager().sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            if (res == null || res.addresses.size() <= 0) {
                whenDone.run(null, err == null ? null : err.text);
                return;
            }
            MessagesController.getInstance(currentAccount).putUsers(res.users, false);
            final TLGen_WalletUserAddress resolved = res.addresses.get(0);
            if (resolved.user_id == 0 || resolved.user_id != user.id) {
                whenDone.run(null, err == null ? null : err.text);
                return;
            }
            cachedWalletResolvesByUser.put(user.id, resolved);
            cachedWalletResolvesByAddress.put(resolved.address, resolved);
            whenDone.run(resolved, null);
        });
    }
    public void resolveWallet(String address, Utilities.Callback2<TLGen_WalletUserAddress, String /* error */> whenDone) {
        if (address == null) {
            whenDone.run(null, null);
            return;
        }
        if (cachedWalletResolvesByAddress.containsKey(address)) {
            whenDone.run(cachedWalletResolvesByAddress.get(address), null);
            return;
        }
        final TLMethod_wallet_getUserAddresses req = new TLMethod_wallet_getUserAddresses();
        req.addresses.add(address);
        getConnectionsManager().sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            if (res == null || res.addresses.size() <= 0) {
                resolveWalletPublicKey(address, publicKey -> {
                    if (publicKey == null) {
                        whenDone.run(null, null);
                        return;
                    }
                    final TLGen_WalletUserAddress walletAddress = new TLGen_WalletUserAddress();
                    walletAddress.user_id = 0;
                    walletAddress.address = address;
                    walletAddress.public_key = publicKey;
                    cachedWalletResolvesByAddress.put(walletAddress.address, walletAddress);
                    whenDone.run(walletAddress, null);
                });
                return;
            }
            MessagesController.getInstance(currentAccount).putUsers(res.users, false);
            org.telegram.messenger.MessagesStorage.getInstance(currentAccount).putUsersAndChats(res.users, null, true, true);
            final TLGen_WalletUserAddress resolved = res.addresses.get(0);
            if (resolved.user_id != 0) {
                cachedWalletResolvesByUser.put(resolved.user_id, resolved);
            }
            cachedWalletResolvesByAddress.put(resolved.address, resolved);
            whenDone.run(resolved, err == null ? null : err.text);
        });
    }

    public static class AddressInfo {
        public String address;
        public long balance = -1;
        public byte[] publicKey;
        public int time;
        public boolean done;
        public ArrayList<Utilities.Callback<AddressInfo>> whenDone = new ArrayList<>();
    }

    private final HashMap<String, AddressInfo> cachedAddressInfos = new HashMap<>();

    public AddressInfo getAddressBalanceAndPublicKey(String address) {
        return getAddressBalanceAndPublicKey(address, null);
    }

    public AddressInfo getAddressBalanceAndPublicKey(String address, Utilities.Callback<AddressInfo> whenDone) {
        AddressInfo _info = cachedAddressInfos.get(address);
        if (_info != null && !_info.done) {
            if (whenDone != null) {
                _info.whenDone.add(whenDone);
            }
            return null;
        }
        if (_info != null && _info.done && now() < _info.time + 5 * 60) {
            if (whenDone != null) {
                whenDone.run(_info);
            }
            return _info;
        }

        final AddressInfo info = new AddressInfo();
        info.address = address;
        info.time = now();
        if (whenDone != null) {
            info.whenDone.add(whenDone);
        }
        cachedAddressInfos.put(address, info);

        Utilities.raceCallbacks(
            () -> {
                if (cachedAddressInfos.get(address) != info) return;
                info.done = true;
                updatePreviousWallet(info);
                for (Utilities.Callback<AddressInfo> callback : info.whenDone)
                    callback.run(info);
                info.whenDone.clear();
                notifyUpdate();
            },
            done -> {
                final TLMethod_toncenter_performApiRequest request = new TLMethod_toncenter_performApiRequest();
                request.endpoint = "/api/v3/walletInformation";
                request.query = "address=" + Uri.encode(address) + "&use_v2=false";
                getConnectionsManager().sendRequestTyped(request, AndroidUtilities::runOnUIThread, (response, error) -> {
                    if (response != null) {
                        try {
                            final JSONObject obj = SafeJson.parseObject(response.response.data);
                            final String balanceString = obj.getString("balance");
                            info.balance = Long.parseLong(balanceString);
                            if (cachedAddressInfos.get(address) == info) {
                                updatePreviousWallet(info);
                                notifyUpdate();
                            }
                        } catch (Exception e) {
                            err("failed to get balance of " + address, e);
                        }
                    }
                    done.run();
                }, MessagesController.getInstance(currentAccount).webFileDatacenterId, 0);
            },
            done -> {
                resolveWalletPublicKey(address, publicKey -> {
                    info.publicKey = publicKey;
                    if (cachedAddressInfos.get(address) == info) {
                        updatePreviousWallet(info);
                        notifyUpdate();
                    }
                    done.run();
                });
            }
        );

        return null;
    }
    private void resolveWalletPublicKey(String address, Utilities.Callback<byte[]> whenDone) {
        final TLMethod_toncenter_performApiRequest request = new TLMethod_toncenter_performApiRequest();
        request.post = true;
        request.endpoint = "/api/v2/runGetMethod";
        request.payload = obj("address", address, "method", "get_public_key", "stack", new JSONArray()).toString();
        getConnectionsManager().sendRequestTyped(request, AndroidUtilities::runOnUIThread, (response, error) -> {
            byte[] public_key = null;
            if (response != null) {
                try {
                    final JSONObject obj = SafeJson.parseObject(response.response.data);
                    final JSONArray stack;
                    if (obj.has("stack")) {
                        stack = obj.getJSONArray("stack");
                        if (obj.has("exit_code") && obj.getInt("exit_code") != 0) {
                            throw new Exception("received exit code: " + obj.getInt("exit_code"));
                        }
                    } else {
                        final JSONObject result = obj.getJSONObject("result");
                        if (result.has("exit_code") && result.getInt("exit_code") != 0) {
                            throw new Exception("received exit code: " + result.getInt("exit_code"));
                        }
                        stack = result.getJSONArray("stack");
                    }
                    final String valueString;
                    if (stack.get(0) instanceof JSONArray) {
                        valueString = stack.getJSONArray(0).getString(1);
                    } else if (stack.get(0) instanceof JSONObject) {
                        valueString = stack.getJSONObject(0).getString("value");
                    } else {
                        valueString = "";
                    }
                    if (valueString.startsWith("0x")) {
                        public_key = Utilities.hexToBytes(valueString.substring(2));
                    }
                } catch (Exception e) {
                    err("failed to get public key of " + address, e);
                }
            }
            whenDone.run(public_key);
        }, MessagesController.getInstance(currentAccount).webFileDatacenterId, 0);
    }

    public CollectiblesList getCollectibles() {
        if (nfts == null) {
            nfts = new CollectiblesList();
        }
        return nfts;
    }

    /** Whether the gift may be crafted: wallet.getNfts gives a craft chance only to such gifts. */
    public static boolean isCraftable(TL_wallet.nftItem nft) {
        return nft != null && nft.gift instanceof TL_stars.TL_starGiftUnique && !nft.gift.crafted && TLObject.hasFlag(nft.gift.flags, TLObject.FLAG_16);
    }

    /** A fresher copy of a wallet gift keeps the craft chance wallet.getNfts gave it: getUniqueStarGift omits it. */
    public static void keepCraftChance(TL_stars.StarGift from, TL_stars.StarGift to) {
        if (from == null || to == null || TLObject.hasFlag(to.flags, TLObject.FLAG_16) || !TLObject.hasFlag(from.flags, TLObject.FLAG_16)) return;
        to.flags |= TLObject.FLAG_16;
        to.craft_chance_permille = from.craft_chance_permille;
    }

    /**
     * The wallet's record of a gift that sits in this wallet: the loaded collectible with the gift's NFT address or,
     * while the collectibles (loaded in pages) don't have it, a minimal one made from the gift. Enough for a transfer
     * the server prepares ({@link #depositNFT}): its pending transaction shows the gift, the collectibles track it by
     * the address.
     */
    public TL_wallet.nftItem collectibleOf(TL_stars.TL_starGiftUnique gift) {
        if (gift == null || TextUtils.isEmpty(gift.gift_address)) return null;
        for (TL_wallet.nftItem item : getCollectibles().serverCollectibles) {
            if (addressEquals(item.address, gift.gift_address)) return item;
        }
        final TL_wallet.nftItem item = new TL_wallet.nftItem();
        item.address = gift.gift_address;
        item.owner_address = getAddress();
        item.index = "";
        item.name = gift.title + " #" + gift.num;
        item.gift = gift;
        return item;
    }

    /** Top-up payments' comments (PreparedMessage.asTopUp) with the gifts they buy, oldest first; at most this many. */
    private static final int TOP_UP_LIMIT = 50;
    private ArrayList<String> topUpComments;
    private HashMap<String, TL_stars.StarGift> topUpGifts;

    private SharedPreferences topUpPrefs() {
        return getContext().getSharedPreferences("gram_wallet_topups" + currentAccount, Activity.MODE_PRIVATE);
    }

    private void loadTopUps() {
        if (topUpGifts != null) return;
        topUpComments = new ArrayList<>();
        topUpGifts = new HashMap<>();
        try {
            final JSONArray array = new JSONArray(topUpPrefs().getString("list", "[]"));
            for (int i = 0; i < array.length(); ++i) {
                final JSONObject entry = array.getJSONObject(i);
                final byte[] bytes = android.util.Base64.decode(entry.getString("gift"), android.util.Base64.NO_WRAP);
                final org.telegram.tgnet.SerializedData data = new org.telegram.tgnet.SerializedData(bytes);
                final TL_stars.StarGift gift = TL_stars.StarGift.TLdeserialize(data, data.readInt32(false), false);
                data.cleanup();
                if (gift == null) continue;
                final String comment = entry.getString("comment");
                topUpComments.add(comment);
                topUpGifts.put(comment, gift);
            }
        } catch (Exception e) {
            err("failed to load top-ups", e);
        }
    }

    /** Keeps the gift a top-up payment buys by the payment's comment, which its confirmed row carries too. */
    private void rememberTopUp(PreparedMessage prepared) {
        if (prepared.pendingGift == null || prepared.body == null) return;
        final String comment = WalletEngine2.textCommentFromBody(android.util.Base64.encodeToString(prepared.body, android.util.Base64.NO_WRAP));
        if (TextUtils.isEmpty(comment)) return;
        loadTopUps();
        if (!topUpGifts.containsKey(comment)) topUpComments.add(comment);
        topUpGifts.put(comment, prepared.pendingGift);
        while (topUpComments.size() > TOP_UP_LIMIT) {
            topUpGifts.remove(topUpComments.remove(0));
        }
        try {
            final JSONArray array = new JSONArray();
            for (String c : topUpComments) {
                final TL_stars.StarGift gift = topUpGifts.get(c);
                final org.telegram.tgnet.SerializedData data = new org.telegram.tgnet.SerializedData(gift.getObjectSize());
                gift.serializeToStream(data);
                array.put(new JSONObject().put("comment", c).put("gift", android.util.Base64.encodeToString(data.toByteArray(), android.util.Base64.NO_WRAP)));
                data.cleanup();
            }
            topUpPrefs().edit().putString("list", array.toString()).apply();
        } catch (Exception e) {
            err("failed to save top-ups", e);
        }
    }

    /**
     * A top-up payment's row, a plain outgoing transfer to the top-up address, drawn as the purchase of its gift (as
     * while it was pending): read as a transfer it would offer to send there again, and a second payment with the same
     * comment is never credited.
     */
    private void tagTopUpRows(ArrayList<TL_wallet.walletTransaction> rows) {
        if (rows.isEmpty()) return;
        loadTopUps();
        if (topUpGifts.isEmpty()) return;
        for (int i = 0; i < rows.size(); ++i) {
            final TL_wallet.walletTransaction row = rows.get(i);
            if (row == null || row.incoming || TextUtils.isEmpty(row.comment) || !(row.peer instanceof TL_wallet.walletTransactionPeerAddress)) continue;
            final TL_stars.StarGift gift = topUpGifts.get(row.comment);
            if (gift == null) continue;
            final TL_wallet.walletTransactionPeerOnchainGift peer = new TL_wallet.walletTransactionPeerOnchainGift();
            peer.action = new TL_wallet.walletOnchainGiftActionBuy();
            row.peer = peer;
            row.nft = pendingGiftItem(gift);
            row.amount = -Math.abs(row.amount);
        }
    }

    /**
     * The gift of a pending on-chain gift operation ({@link PreparedMessage#withPending}) as its row's NFT: the loaded
     * collectible with the gift's address or a minimal one (a gift being bought isn't in the wallet), null without a
     * unique gift. Only shown: the row is never tracked as a collectible transfer.
     */
    private TL_wallet.nftItem pendingGiftItem(TL_stars.StarGift gift) {
        if (!(gift instanceof TL_stars.TL_starGiftUnique)) return null;
        final TL_stars.TL_starGiftUnique unique = (TL_stars.TL_starGiftUnique) gift;
        for (TL_wallet.nftItem item : getCollectibles().serverCollectibles) {
            if (item.gift instanceof TL_stars.TL_starGiftUnique && addressEquals(item.address, unique.gift_address)) return item;
        }
        final TL_wallet.nftItem item = new TL_wallet.nftItem();
        item.address = unique.gift_address == null ? "" : unique.gift_address;
        item.owner_address = "";
        item.index = "";
        item.name = unique.title + " #" + unique.num;
        item.gift = unique;
        return item;
    }

    /**
     * The amount of a pending on-chain gift operation's row. OnchainGiftTransaction reads the kind and the sign from
     * it: what the wallet sends is negative, as in the server's rows (a positive Buy would read as "Sold"). Accepting or
     * withdrawing an offer brings Grams in, and 0 leaves the figures to the action (its price, its refund) instead of
     * showing the gas sent as received.
     */
    private static long pendingGiftAmount(TL_wallet.WalletOnchainGiftAction action, long amount) {
        if (action instanceof TL_wallet.walletOnchainGiftActionOfferAccept || action instanceof TL_wallet.walletOnchainGiftActionOfferCancel) {
            return 0;
        }
        return -Math.abs(amount);
    }

    public class CollectiblesList {

        public final ArrayList<TL_wallet.nftItem> collectibles = new ArrayList<>();
        private final ArrayList<TL_wallet.nftItem> serverCollectibles = new ArrayList<>();
        private final ArrayList<TL_wallet.walletTransaction> collectibleTransfers = new ArrayList<>();
        private final ArrayList<Runnable> listeners = new ArrayList<>();
        private String address = getAddress();
        private String lastOffset = "";
        private boolean endReached;
        private boolean loaded;
        private boolean loading;
        private boolean refreshing;
        private boolean refreshPending; // an invalidate() came during a refresh: one more runs after it
        private long refreshedAt; // when the first of the loaded pages was asked for
        private String error;
        private int reqId = -1;

        private CollectiblesList() {}

        private void setAddress(String address) {
            if (!TextUtils.equals(this.address, address)) {
                this.address = address;
                clear();
            }
        }

        public boolean isLoading() {
            return loading;
        }

        public boolean isLoaded() {
            return loaded;
        }

        public boolean isEndReached() {
            return endReached;
        }

        public String getError() {
            return error;
        }

        /**
         * The whole inventory as the server had it after {@code since} (SystemClock.elapsedRealtime): every page is
         * loaded, without an error, no request is on its way (a refresh keeps the old pages until its answer), and
         * the pages were asked for after that moment. Only then an NFT that isn't listed has left the wallet: the list
         * outlives the wallet's screen, and a complete one may be as old as the previous visit.
         */
        boolean isCompleteSince(long since) {
            return loaded && endReached && !loading && error == null && refreshedAt >= since;
        }

        public void load() {
            if (loading || endReached) return;
            load(!loaded);
        }

        public void invalidate() {
            if (refreshing) {
                // The refresh on its way may have been answered before the change this call is about, and it would
                // be the last word: run one more after it.
                refreshPending = true;
                return;
            }
            cancelRequest();
            load(true);
        }

        private void load(boolean refresh) {
            if (TextUtils.isEmpty(address)) return;

            final TLMethod_wallet_getNfts req = new TLMethod_wallet_getNfts();
            req.offset = refresh ? "" : lastOffset;
            req.limit = TextUtils.isEmpty(req.offset) ? 5 : 20;
            loading = true;
            refreshing = refresh;
            error = null;
            notifyUpdate();

            final long askedAt = android.os.SystemClock.elapsedRealtime();
            reqId = getConnectionsManager().sendRequestTyped(req, AndroidUtilities::runOnUIThread, (result, failure) -> {
                reqId = -1;
                loading = refreshing = false;
                if (result != null) {
                    if (refresh) {
                        serverCollectibles.clear();
                        refreshedAt = askedAt;
                    }
                    for (TL_wallet.nftItem item : result.items) {
                        appendOrReplace(item);
                    }
                    lastOffset = result.next_offset;
                    endReached = TextUtils.isEmpty(lastOffset);
                    loaded = true;
                    // Retire successful sends only after the complete inventory agrees.
                    // Until then, the index may still return the previous owner's NFT.
                    if (endReached) {
                        for (int i = collectibleTransfers.size() - 1; i >= 0; --i) {
                            TL_wallet.walletTransaction transfer = collectibleTransfers.get(i);
                            if (!transfer.pending && !transfer.failed && !containsCollectible(transfer.nft.address)) {
                                collectibleTransfers.remove(i);
                            }
                        }
                    }
                    updateVisibleCollectibles();
                } else {
                    if (refresh) loaded = endReached = false;
                    error = failure == null ? "Could not load collectibles" : failure.text;
                }
                if (refreshPending) {
                    // Only an invalidate() from outside sets it, never this answer: the second refresh ends here
                    // with nothing pending. Its load() notifies, with the list marked as loading again.
                    refreshPending = false;
                    invalidate();
                    if (loading) return;
                }
                notifyUpdate();
            });
        }

        private void appendOrReplace(TL_wallet.nftItem item) {
            for (int i = 0; i < serverCollectibles.size(); ++i) {
                if (addressEquals(serverCollectibles.get(i).address, item.address)) {
                    serverCollectibles.set(i, item);
                    return;
                }
            }
            serverCollectibles.add(item);
        }

        /** Puts a fresh copy of a unique gift into the loaded collectibles, e.g. after a Fragment listing changed. */
        public void replaceGift(TL_stars.TL_starGiftUnique gift) {
            if (gift == null || TextUtils.isEmpty(gift.slug)) return;
            boolean changed = false;
            for (TL_wallet.nftItem item : serverCollectibles) {
                if (item.gift instanceof TL_stars.TL_starGiftUnique && item.gift != gift && TextUtils.equals(((TL_stars.TL_starGiftUnique) item.gift).slug, gift.slug)) {
                    keepCraftChance(item.gift, gift);
                    item.gift = gift;
                    changed = true;
                }
            }
            if (changed) notifyUpdate();
        }

        /** Whether the collectible is being sent away and should no longer be shown as owned. */
        public boolean isSending(String address) {
            for (TL_wallet.walletTransaction transfer : collectibleTransfers) {
                if (!transfer.failed && transfer.nft != null && addressEquals(transfer.nft.address, address)) return true;
            }
            return false;
        }

        private boolean containsCollectible(String address) {
            for (TL_wallet.nftItem item : serverCollectibles) {
                if (addressEquals(item.address, address)) return true;
            }
            return false;
        }

        private void onTransferQueued(TL_wallet.walletTransaction transfer) {
            collectibleTransfers.add(transfer);
            updateVisibleCollectibles();
            notifyUpdate();
        }

        private void onTransferUpdated(TL_wallet.walletTransaction transfer) {
            for (TL_wallet.walletTransaction tracked : collectibleTransfers) {
                if (tracked != transfer) continue;
                if (transfer.failed && !containsCollectible(transfer.nft.address)) {
                    serverCollectibles.add(0, transfer.nft);
                }
                updateVisibleCollectibles();
                notifyUpdate();
                return;
            }
        }

        /** Whether the loaded collectibles have the NFT and it isn't being sent away. */
        public boolean has(String nftAddress) {
            if (TextUtils.isEmpty(nftAddress)) return false;
            for (TL_wallet.nftItem item : collectibles) {
                if (addressEquals(item.address, nftAddress)) return true;
            }
            return false;
        }

        private void updateVisibleCollectibles() {
            collectibles.clear();
            for (TL_wallet.nftItem item : serverCollectibles) {
                boolean sending = false;
                for (TL_wallet.walletTransaction transfer : collectibleTransfers) {
                    if (!transfer.failed && addressEquals(transfer.nft.address, item.address)) {
                        sending = true;
                        break;
                    }
                }
                if (!sending) collectibles.add(item);
            }
        }

        public void cancel() {
            cancelRequest();
            notifyUpdate();
        }

        private void cancelRequest() {
            if (reqId >= 0) {
                getConnectionsManager().cancelRequest(reqId, true);
                reqId = -1;
            }
            if (refreshing) loaded = endReached = false;
            loading = refreshing = false;
            refreshPending = false;
        }

        public void clear() {
            cancelRequest();
            collectibles.clear();
            serverCollectibles.clear();
            collectibleTransfers.clear();
            lastOffset = "";
            loaded = endReached = false;
            error = null;
            notifyUpdate();
        }

        public void subscribe(Runnable listener) {
            if (!listeners.contains(listener)) listeners.add(listener);
        }

        public void unsubscribe(Runnable listener) {
            listeners.remove(listener);
        }

        private void notifyUpdate() {
            for (Runnable listener : new ArrayList<>(listeners)) listener.run();
        }
    }

    public TransactionsList getTransactions() {
        if (transactions == null) {
            transactions = new TransactionsList();
        }
        return transactions;
    }

    public class TransactionsList {

        public final TransactionCell.SmartWalletAddressFormatter addressFormatter = new TransactionCell.SmartWalletAddressFormatter();
        public ArrayList<TL_wallet.walletTransaction> transactions = new ArrayList<>();
        public ArrayList<TL_wallet.walletTransaction> allTransactions = new ArrayList<>();
        private final HashSet<String> streamTransactionIds = new HashSet<>();
        private final HashMap<String, String> streamTraces = new HashMap<>(); // transaction id -> trace, until finalized
        // stream id -> row that represents it; a signed send keeps its own object, whose id becomes the server id later
        private final HashMap<String, TL_wallet.walletTransaction> streamRows = new HashMap<>();
        // trace -> this device's staking send in it: the pool's refunds and payouts in that trace are part of its row
        private final HashMap<String, TL_wallet.walletTransaction> stakingTraces = new HashMap<>();

        private void onStreamEvent(JSONObject event) {
            final String type = event.optString("type");
            if ("trace_invalidated".equals(type)) {
                invalidateStreamTrace(event.optString("trace_external_hash_norm"));
                return;
            }
            if (!"transactions".equals(type)) return;
            final String finality = event.optString("finality");
            final boolean finalized = "finalized".equals(finality);
            if (!finalized && !"confirmed".equals(finality)) return;
            final JSONArray array = event.optJSONArray("transactions");
            if (array == null) return;
            boolean updated = false;
            final ArrayList<String> skippedIds = new ArrayList<>();
            TL_wallet.walletTransaction signedRow = null;
            final String trace = event.optString("trace_external_hash_norm");
            for (int i = 0; i < array.length(); ++i) {
                // the stream describes a staking trace as plain transfers: the send keeps its staking row (see
                // reconcileSignedTransaction), so find it before the pool's messages back to the wallet come
                final JSONObject transaction = array.optJSONObject(i);
                if (transaction == null || TextUtils.isEmpty(trace) || stakingTraces.containsKey(trace)) continue;
                final TL_wallet.walletTransaction converted = fromStreamTransaction(transaction, event);
                final TL_wallet.walletTransaction staking = converted != null ? pendingStakingSend(converted) : null;
                if (staking != null) stakingTraces.put(trace, staking);
            }
            final TL_wallet.walletTransaction stakingSend = TextUtils.isEmpty(trace) ? null : stakingTraces.get(trace);
            for (int i = 0; i < array.length(); ++i) {
                final JSONObject transaction = array.optJSONObject(i);
                if (transaction == null || transaction.optBoolean("emulated")
                        || "pending".equals(transaction.optString("finality"))) continue;
                final String id = streamTransactionId(transaction);
                if (id == null) continue;
                final TL_wallet.walletTransaction converted = fromStreamTransaction(transaction, event);
                if (converted == null) {
                    skippedIds.add(id);
                    continue;
                }
                if (stakingSend != null && converted.incoming) {
                    // one trace, one row: the server may list the trace under this transaction
                    if (!streamRows.containsKey(id)) streamRows.put(id, stakingSend);
                    continue;
                }
                final TL_wallet.walletTransaction signed = reconcileSignedTransaction(converted);
                if (signed != null) signedRow = signed;
                final TL_wallet.walletTransaction existing = findStreamRow(id, converted);
                if (existing != null) {
                    streamRows.put(id, existing);
                    if (signed != null) {
                        existing.gasless = converted.gasless;
                        existing.gaslessMessageBodyHash = converted.gaslessMessageBodyHash;
                        existing.normalMessageBodyHash = converted.normalMessageBodyHash;
                        if (converted.nft != null) {
                            existing.nft = converted.nft;
                            existing.peer = converted.peer;
                            existing.amount = converted.amount;
                            existing.comment = converted.comment;
                        }
                        updated = true;
                    }
                    if (finalized) streamTraces.remove(id);
                    continue;
                }
                if (signed == null && matchesPendingTransaction(converted)) {
                    // A pending send placeholder owns this row; the RPC update will complete it.
                    streamTransactionIds.remove(id);
                    streamTraces.remove(id);
                    continue;
                }
                // Insert the signed send itself: the RPC callback still holds it and sets the
                // server id on it, so the server's history row replaces it instead of duplicating.
                final TL_wallet.walletTransaction row = signed != null ? signed : converted;
                insertStreamTransaction(row);
                streamRows.put(id, row);
                streamTransactionIds.add(id);
                if (finalized) streamTraces.remove(id);
                else streamTraces.put(id, event.optString("trace_external_hash_norm"));
                log("stream inserted " + id + (row.id != null && !TextUtils.equals(row.id, id) ? " as " + row.id : ""));
                updated = true;
                resolveStreamPeer(row);
                // not for the signed send: it is this client's own, its completion refreshes the collectibles itself
                if (signed == null && touchesCollectibles(row)) scheduleCollectiblesRefresh();
            }
            if (signedRow != null) {
                // The server may list the trace under another of its transactions (e.g. the excess
                // returned by an NFT contract after a transfer), which the stream skips as too small.
                for (String id : skippedIds) {
                    if (!streamRows.containsKey(id)) streamRows.put(id, signedRow);
                }
            }
            if (updated) {
                updatedTransactions();
                notifyUpdate();
            }
        }

        private String streamTransactionId(JSONObject transaction) {
            final String lt = transaction.optString("lt", "");
            final String hash = transaction.optString("hash", "");
            return TextUtils.isEmpty(lt) || TextUtils.isEmpty(hash) ? null : lt + ":" + hash;
        }

        @Nullable
        private TL_wallet.walletTransaction fromStreamTransaction(JSONObject transaction, JSONObject event) {
            try {
                if (!addressEquals(transaction.getString("account"), getAddress())) return null;
                final JSONObject description = transaction.getJSONObject("description");
                if (description.optBoolean("destroyed")) return null;
                final boolean aborted = description.optBoolean("aborted");
                final JSONObject compute = description.optJSONObject("compute_ph");
                final boolean executed = compute != null && !compute.optBoolean("skipped");
                // When the account executed code, a failed run (non-zero exit) is never a clean transfer.
                if (executed && !(compute.optBoolean("success") && compute.optInt("exit_code") == 0)) return null;

                final String address = getAddress();
                final JSONObject input = transaction.optJSONObject("in_msg");
                final ArrayList<JSONObject> transfers = new ArrayList<>();
                boolean bounced = false;
                final JSONArray outputs = transaction.optJSONArray("out_msgs");
                if (outputs != null) {
                    for (int i = 0; i < outputs.length(); ++i) {
                        final JSONObject output = outputs.optJSONObject(i);
                        if (output == null) continue;
                        if (output.optBoolean("bounced")) { bounced = true; continue; }
                        // External-out messages carry no TON value.
                        if (output.isNull("value")) continue;
                        final long value = Long.parseLong(output.getString("value"));
                        if (value > 0 && !addressEquals(output.getString("destination"), address)) transfers.add(output);
                    }
                }
                final boolean incoming = !bounced
                        && input != null
                        // External-in messages have neither an internal source nor a value.
                        && !input.isNull("source")
                        && !input.isNull("value")
                        && addressEquals(input.getString("destination"), address)
                        && !addressEquals(input.getString("source"), address)
                        && !input.optBoolean("bounced")
                        && Long.parseLong(input.getString("value")) > 0
                        && transfers.isEmpty();
                final boolean outgoing = !incoming && !bounced && !aborted && transfers.size() == 1;
                if (!incoming && !outgoing) return null;
                if (outgoing) {
                    // Only trust a send whose action phase actually succeeded; failed sends
                    // surface through the pending-transaction flow instead.
                    final JSONObject action = description.optJSONObject("action");
                    if (action == null || !action.optBoolean("success") || action.optBoolean("no_funds") || action.optInt("result_code") != 0) return null;
                }
                final JSONObject message = incoming ? input : transfers.get(0);
                final long amount = Long.parseLong(message.getString("value"));
                // The minimum keeps out incoming dust. An outgoing message is the wallet's own signed send, often
                // below it (a fixed price sale's price change or cancel is a fraction of a Gram): filtered out, its
                // pending row never completes when the server's history has nothing for the message hash.
                if (incoming && amount < MessagesController.getInstance(currentAccount).config.walletTransferMinNanos.get()) return null;

                final TL_wallet.walletTransaction result = new TL_wallet.walletTransaction();
                result.id = streamTransactionId(transaction);
                if (result.id == null) return null;
                result.tx_hash = transaction.getString("hash");
                result.messageHash = message.optString("hash", null);
                if (outgoing && input != null) {
                    final JSONObject inputContent = input.optJSONObject("message_content");
                    if (inputContent != null) {
                        if (input.isNull("source")) {
                            result.normalMessageBodyHash = inputContent.optString("hash", null);
                        } else {
                            result.gaslessMessageBodyHash = inputContent.optString("hash", null);
                        }
                    }
                }
                result.incoming = incoming;
                result.amount = incoming ? amount : -amount;
                result.date = transaction.getInt("now");
                result.fee = Long.parseLong(transaction.getString("total_fees"));
                result.feeUnknown = false;
                result.failed = false;
                result.pending = false;
                result.phase = WalletEngine2.SendPhase.CONFIRMED;
                result.comment_encrypted = WalletEngine2.isEncryptedComment(message);
                final JSONObject content = message.optJSONObject("message_content");
                final String body = content == null ? null : content.optString("body", null);
                final JSONObject decoded = content == null ? null : content.optJSONObject("decoded");
                if (result.comment_encrypted) {
                    try {
                        result.comment = WalletEngine2.encryptedCommentPayload(body);
                    } catch (Exception e) {
                        result.comment_encrypted = false;
                    }
                } else if (decoded != null && "text_comment".equals(decoded.optString("type"))) {
                    result.comment = decoded.optString("comment", null);
                } else {
                    result.comment = WalletEngine2.textCommentFromBody(body);
                }
                if (result.comment != null && result.comment.isEmpty()) result.comment = null;
                final String peerAddress = incoming ? input.getString("source") : message.getString("destination");
                final JSONObject info = addressBookInfo(event, peerAddress);
                final TL_wallet.walletTransactionPeerAddress peer = new TL_wallet.walletTransactionPeerAddress();
                peer.address = info == null ? rawAddressToFriendly(peerAddress) : info.optString("user_friendly", peerAddress);
                peer.domain = info == null || info.isNull("domain") ? null : info.optString("domain", null);
                if (!addressEquals(peer.address, peerAddress)) return null;
                result.peer = peer;
                return result;
            } catch (Exception e) {
                err("stream transaction parse failed", e);
                return null;
            }
        }

        private JSONObject addressBookInfo(JSONObject event, String address) {
            final JSONObject book = event.optJSONObject("address_book");
            if (book == null || address == null) return null;
            for (java.util.Iterator<String> it = book.keys(); it.hasNext();) {
                final String key = it.next();
                if (addressEquals(key, address)) return book.optJSONObject(key);
            }
            return null;
        }

        private boolean matchesPendingTransaction(TL_wallet.walletTransaction t) {
            for (TL_wallet.walletTransaction pending : pendingTransactions) {
                if (pending.incoming != t.incoming) continue;
                if (!TextUtils.isEmpty(pending.id) && TextUtils.equals(pending.id, t.id)
                        || sameTransactionHash(pending.tx_hash, t.tx_hash)
                        || sameTransactionHash(pending.messageHash, t.messageHash)) return true;
            }
            return false;
        }

        /** This device's staking send that {@code remote} is, without confirming it. */
        private TL_wallet.walletTransaction pendingStakingSend(TL_wallet.walletTransaction remote) {
            if (remote.incoming) return null;
            for (TL_wallet.walletTransaction pending : pendingTransactions) {
                if (pending.incoming || !(pending.peer instanceof TL_wallet.walletTransactionPeerStaking)) continue;
                if (sameTransactionHash(pending.gaslessMessageBodyHash, remote.gaslessMessageBodyHash)
                        || sameTransactionHash(pending.normalMessageBodyHash, remote.normalMessageBodyHash)) {
                    return pending;
                }
            }
            return null;
        }

        private TL_wallet.walletTransaction reconcileSignedTransaction(TL_wallet.walletTransaction remote) {
            if (remote.incoming) return null;
            for (TL_wallet.walletTransaction pending : new ArrayList<>(pendingTransactions)) {
                final boolean gasless = sameTransactionHash(pending.gaslessMessageBodyHash, remote.gaslessMessageBodyHash);
                final boolean normal = sameTransactionHash(pending.normalMessageBodyHash, remote.normalMessageBodyHash);
                if (pending.incoming || !(gasless || normal)) continue;
                remote.gasless = gasless;
                if (remote.nft == null && pending.nft != null && !(pending.peer instanceof TL_wallet.walletTransactionPeerStaking)) {
                    // The stream describes the TON message to the NFT contract, not the
                    // collectible transfer. Retain the signed send's display metadata.
                    remote.nft = pending.nft;
                    remote.peer = pending.peer;
                    remote.amount = pending.amount;
                    remote.comment = pending.comment;
                }
                if (pending.pending || pending.failed || TextUtils.isEmpty(pending.id)) {
                    // Update the object retained by the RPC callback too, including after an RPC failure.
                    applyConfirmedTransaction(pending, remote);
                } else {
                    // Already confirmed by the server: keep its id so its history row matches.
                    pending.gasless = remote.gasless;
                }
                pending.pending = false;
                pending.failed = false;
                pending.phase = remote.phase;
                pendingTransactions.remove(pending);
                final GramWalletPolling poller = polling.remove(pending);
                if (poller != null) poller.stop();
                return pending;
            }
            return null;
        }

        private boolean containsRow(TL_wallet.walletTransaction row) {
            for (int i = 0; i < transactions.size(); ++i) {
                if (transactions.get(i) == row) return true;
            }
            return false;
        }

        private TL_wallet.walletTransaction findStreamRow(String id, TL_wallet.walletTransaction converted) {
            final TL_wallet.walletTransaction row = streamRows.get(id);
            if (row != null) {
                if (containsRow(row)) return row;
                final TL_wallet.walletTransaction byRowId = findTransactionById(transactions, row.id);
                if (byRowId != null) return byRowId;
            }
            final TL_wallet.walletTransaction byId = findTransactionById(transactions, id);
            if (byId != null) return byId;
            for (TL_wallet.walletTransaction t : transactions) {
                if (transactionMatches(t, converted)) return t;
            }
            return null;
        }

        private boolean isStreamRow(TL_wallet.walletTransaction t) {
            for (String id : streamTransactionIds) {
                if (streamRows.get(id) == t) return true;
            }
            return false;
        }

        /** Server row lookup: by id, then by stream rows whose id differs from the server's (signed sends, NFT transfers). */
        private TL_wallet.walletTransaction findLocalTransaction(TL_wallet.walletTransaction remote) {
            final TL_wallet.walletTransaction byId = findTransactionById(transactions, remote.id);
            if (byId != null) return byId;
            final TL_wallet.walletTransaction byStreamId = streamRows.get(remote.id);
            if (byStreamId != null && containsRow(byStreamId)) return byStreamId;
            for (String id : streamTransactionIds) {
                final TL_wallet.walletTransaction row = streamRows.get(id);
                if (row != null && containsRow(row) && transactionMatches(row, remote)) return row;
            }
            return null;
        }

        /** The server now lists {@code remote}; stream rows representing it no longer need to be retained. */
        private void forgetStreamRows(TL_wallet.walletTransaction remote) {
            streamTraces.remove(remote.id);
            final TL_wallet.walletTransaction aliased = streamRows.get(remote.id);
            for (String id : new ArrayList<>(streamTransactionIds)) {
                final TL_wallet.walletTransaction row = streamRows.get(id);
                if (TextUtils.equals(id, remote.id) || row != null && (row == aliased || transactionMatches(row, remote))) {
                    streamTransactionIds.remove(id);
                    streamTraces.remove(id);
                }
            }
        }

        private boolean replaceFromRemote(TL_wallet.walletTransaction local, TL_wallet.walletTransaction remote) {
            boolean updated = local.set(remote);
            if (!TextUtils.equals(local.id, remote.id)) {
                local.id = remote.id;
                updated = true;
            }
            return updated;
        }

        private void invalidateStreamTrace(String trace) {
            if (TextUtils.isEmpty(trace)) return;
            boolean updated = false;
            for (String id : new ArrayList<>(streamTraces.keySet())) {
                if (!sameTransactionHash(streamTraces.get(id), trace)) continue;
                streamTraces.remove(id);
                streamTransactionIds.remove(id);
                final TL_wallet.walletTransaction row = streamRows.remove(id);
                for (int i = transactions.size() - 1; i >= 0; --i) {
                    if (transactions.get(i) == row || TextUtils.equals(transactions.get(i).id, id)) {
                        transactions.remove(i);
                        updated = true;
                    }
                }
            }
            if (updated) {
                updatedTransactions();
                notifyUpdate();
            }
        }

        private void resolveStreamPeer(TL_wallet.walletTransaction t) {
            if (!(t.peer instanceof TL_wallet.walletTransactionPeerAddress)) return;
            final String address = t.peer.address;
            final String domain = t.peer.domain;
            final String id = t.id;
            resolveWallet(address, (resolved, error) -> {
                if (resolved == null || resolved.user_id == 0) return;
                if (MessagesController.getInstance(currentAccount).getUser(resolved.user_id) == null) return;
                boolean updated = false;
                for (TL_wallet.walletTransaction local : transactions) {
                    if (!TextUtils.equals(local.id, id) || !(local.peer instanceof TL_wallet.walletTransactionPeerAddress)) continue;
                    TL_wallet.walletTransactionPeerUser peer = new TL_wallet.walletTransactionPeerUser();
                    peer.user_id = resolved.user_id;
                    peer.address = address;
                    peer.domain = domain;
                    local.peer = peer;
                    updated = true;
                }
                if (updated) {
                    updatedTransactions();
                    notifyUpdate();
                }
            });
        }

        private void insertStreamTransaction(TL_wallet.walletTransaction t) {
            int index = 0;
            while (index < transactions.size() && transactions.get(index).date >= t.date) ++index;
            transactions.add(index, t);
        }

        private String lastOffset = "";
        private boolean endReached;

        private boolean loadingInvalidation;
        private int invalidationReqId = -1;

        private boolean loading;
        private int reqId = -1;

        private TransactionsList() {}

        public boolean isLoading() {
            return loading;
        }

        public boolean hasEndReached() {
            return endReached;
        }

        public void invalidate() {
            if (loadingInvalidation) return;

            // something happened, we are expecting new transaction
            // fetch first page of transactions, update ones that are already locally
            // if we see a gap, reset the list

            final TLMethod_wallet_getTransactions req = new TLMethod_wallet_getTransactions();
            req.inbound = true;
            req.outbound = true;
            req.limit = 10;
            req.offset = "";

            loadingInvalidation = true;
            invalidationReqId = getConnectionsManager().sendRequestTyped(req, AndroidUtilities::runOnUIThread, (result, error) -> {
                invalidationReqId = -1;
                loadingInvalidation = false;
                boolean updated = false;
                if (result != null) {
                    MessagesController.getInstance(currentAccount).putUsers(result.users, false);
                    MessagesController.getInstance(currentAccount).putChats(result.chats, false);
                    // the server's rows: folding merges the rows of one id, and a full page would look like the last one
                    final int count = result.transactions.size();
                    foldSameIdRows(result.transactions);

                    boolean hasTransactionsFromLocal = false;
                    for (TL_wallet.walletTransaction remoteTransaction : result.transactions) {
                        if (findLocalTransaction(remoteTransaction) != null) {
                            hasTransactionsFromLocal = true;
                            break;
                        }
                    }
                    if (!hasTransactionsFromLocal) {
                        updated = true;
                        // None of the rows was known. A list that has never loaded gets its first page here:
                        // that is the wallet being opened, not a change of the collectibles.
                        final boolean hadHistory = !this.transactions.isEmpty() || endReached;
                        final boolean wasLoading = loading;
                        if (loading) cancel();
                        final ArrayList<TL_wallet.walletTransaction> streamed = new ArrayList<>();
                        for (TL_wallet.walletTransaction local : this.transactions) {
                            if (isStreamRow(local)) {
                                streamed.add(local);
                            }
                        }
                        for (TL_wallet.walletTransaction remote : result.transactions) {
                            forgetStreamRows(remote);
                            if (hadHistory && touchesCollectibles(remote)) scheduleCollectiblesRefresh();
                        }
                        this.transactions.clear();
                        this.transactions.addAll(result.transactions);
                        // The wallet index can lag behind the stream; retain unmatched live transactions.
                        for (TL_wallet.walletTransaction entry : streamed) {
                            if (isStreamRow(entry)) {
                                insertStreamTransaction(entry);
                            }
                        }
                        lastOffset = result.next_offset;
                        // no next_offset is the end too: an empty offset would ask for the first page again
                        endReached = count < req.limit || TextUtils.isEmpty(result.next_offset);
                        if (wasLoading) load();
                    } else {
                        for (int j = result.transactions.size() - 1; j >= 0; --j) {
                            final TL_wallet.walletTransaction remoteTransaction = result.transactions.get(j);
                            final TL_wallet.walletTransaction localTransaction = findLocalTransaction(remoteTransaction);
                            forgetStreamRows(remoteTransaction);
                            if (localTransaction != null) {
                                // A known row is news only when it turns into a gift's one: the stream shows the
                                // Grams of a sale as a plain transfer, the server's row names the gift.
                                final boolean known = touchesCollectibles(localTransaction);
                                if (replaceFromRemote(localTransaction, remoteTransaction)) {
                                    updated = true;
                                }
                                if (!known && touchesCollectibles(localTransaction)) scheduleCollectiblesRefresh();
                            } else {
                                transactions.add(0, remoteTransaction);
                                updated = true;
                                if (touchesCollectibles(remoteTransaction)) scheduleCollectiblesRefresh();
                            }
                        }
                    }
                }
                if (updated) {
                    updatedTransactions();
                    notifyUpdate();
                }
            });
        }

        private void updatedTransactions() {
            tagTopUpRows(pendingTransactions);
            tagTopUpRows(transactions);
            for (int i = pendingTransactions.size() - 1; i >= 0; --i) {
                final TL_wallet.walletTransaction pending = pendingTransactions.get(i);
                if (TextUtils.isEmpty(pending.id) && TextUtils.isEmpty(pending.tx_hash) && TextUtils.isEmpty(pending.messageHash)) continue;
                for (TL_wallet.walletTransaction remote : transactions) {
                    if ((!TextUtils.isEmpty(pending.id) && TextUtils.equals(pending.id, remote.id))
                            || pending.incoming == remote.incoming && (sameTransactionHash(pending.tx_hash, remote.tx_hash)
                            || sameTransactionHash(pending.messageHash, remote.messageHash))) {
                        // Keep the signed body hashes so a later stream event for this send matches the row.
                        if (TextUtils.isEmpty(remote.gaslessMessageBodyHash)) remote.gaslessMessageBodyHash = pending.gaslessMessageBodyHash;
                        if (TextUtils.isEmpty(remote.normalMessageBodyHash)) remote.normalMessageBodyHash = pending.normalMessageBodyHash;
                        pendingTransactions.remove(i);
                        final GramWalletPolling poller = polling.remove(pending);
                        if (poller != null) poller.stop();
                        break;
                    }
                }
            }
            // A stream row gets the server id once its send completes; drop the server's copy if it came first.
            final HashSet<String> ids = new HashSet<>();
            for (int i = 0; i < transactions.size(); ++i) {
                final String id = transactions.get(i).id;
                if (!TextUtils.isEmpty(id) && !ids.add(id)) {
                    transactions.remove(i--);
                }
            }
            allTransactions.clear();
            allTransactions.addAll(pendingTransactions);
            allTransactions.addAll(transactions);
            allTransactions.sort((a, b) -> Integer.compare(b.date, a.date));
            addressFormatter.clear();
            for (TL_wallet.walletTransaction t : allTransactions) {
                if (t != null && t.peer != null && t.peer.address != null) {
                    addressFormatter.add(t.peer.address);
                }
            }
            addressFormatter.done();
        }

        public void load() {
            if (loading) return;
            if (endReached) return;

            final TLMethod_wallet_getTransactions req = new TLMethod_wallet_getTransactions();
            req.inbound = true;
            req.outbound = true;
            req.limit = 10;
            req.offset = lastOffset;

            // without it every scroll tick asked for the same page again while the first request was on its way
            loading = true;
            reqId = getConnectionsManager().sendRequestTyped(req, AndroidUtilities::runOnUIThread, (result, error) -> {
                reqId = -1;
                loading = false;

                if (result != null) {
                    MessagesController.getInstance(currentAccount).putUsers(result.users, false);
                    MessagesController.getInstance(currentAccount).putChats(result.chats, false);

                    // the server's rows, before the rows of one id are folded (a gasless gift listing is two): a full
                    // page of 10 folded to 9 looked like the last page and the older history never loaded
                    final int count = result.transactions.size();
                    foldSameIdRows(result.transactions);
                    for (TL_wallet.walletTransaction transaction : result.transactions) {
                        appendOrReplace(transaction);
                    }

                    lastOffset = result.next_offset;
                    // no next_offset is the end too: an empty offset would ask for the first page again
                    if (count < req.limit || TextUtils.isEmpty(result.next_offset))
                        endReached = true;
                } else {
                    endReached = true;
                }

                updatedTransactions();
                notifyUpdate();
            });
        }

        public boolean isEndReached() {
            return endReached;
        }

        public void clear() {
            cancel();
            transactions.clear();
            streamTransactionIds.clear();
            streamTraces.clear();
            streamRows.clear();
            lastOffset = "";
            endReached = false;
            updatedTransactions();
        }

        @Nullable
        private TL_wallet.walletTransaction findTransactionById(ArrayList<TL_wallet.walletTransaction> list, String id) {
            for (int i = 0; i < list.size(); ++i)
                if (TextUtils.equals(list.get(i).id, id))
                    return list.get(i);
            return null;
        }

        public void cancel() {
            if (reqId >= 0) {
                getConnectionsManager().cancelRequest(reqId, true);
                reqId = -1;
            }
            if (invalidationReqId >= 0) {
                getConnectionsManager().cancelRequest(invalidationReqId, true);
                invalidationReqId = -1;
            }
            loading = false;
            loadingInvalidation = false;
        }

        private void appendOrReplace(TL_wallet.walletTransaction t) {
            if (t == null) return;
            final TL_wallet.walletTransaction local = findLocalTransaction(t);
            forgetStreamRows(t);
            if (local != null) {
                replaceFromRemote(local, t);
                return;
            }
            transactions.add(t);
        }

        private void notifyUpdate() {
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.walletTransactionsUpdate, this, GramWallet.this);
        }
    }

    private ConnectionsManager getConnectionsManager() {
        return ConnectionsManager.getInstance(currentAccount);
    }

    private int now() {
        return getConnectionsManager().getCurrentTime();
    }

    private void loadPrefs() {
        try {
            final SharedPreferences prefs = getContext().getSharedPreferences("gram_wallet", Activity.MODE_PRIVATE);
            usePasscodeSetting = prefs.getBoolean("passcode", true);
        } catch (Exception e) {
            err("failed to load prefs", e);
        }
    }

    private void savePrefs() {
        try {
            final SharedPreferences prefs = getContext().getSharedPreferences("gram_wallet", Activity.MODE_PRIVATE);
            prefs.edit()
                    .putBoolean("passcode", usePasscodeSetting)
                    .apply();
        } catch (Exception e) {
            err("failed to save prefs", e);
        }
    }

    private static final long TWO_DECIMAL_THRESHOLD = 1_000_000_000L / 100;
    private static DecimalFormat gramsFormat;

    public static String formatGrams(long amount) {
        return formatGrams(amount, false);
    }
    public static String formatGrams(long amount, boolean manyZeros) {
        if (amount > -TWO_DECIMAL_THRESHOLD && amount < TWO_DECIMAL_THRESHOLD || manyZeros) {
            return StarsIntroActivity.formatTON(amount);
        }
        if (gramsFormat == null) {
            gramsFormat = new DecimalFormat("0.##", new DecimalFormatSymbols(Locale.US));
        }
        return gramsFormat.format(amount / 1_000_000_000.0);
    }

    // Balances are truncated (two decimals from one gram, three below), so the shown amount is never more than what's available.
    public static String formatGramsBalance(long amount, boolean manyZeros) {
        final boolean overOne = amount <= -1_000_000_000L || amount >= 1_000_000_000L;
        if (manyZeros && overOne) {
            return formatGrams(amount, true);
        }
        final int decimals = manyZeros ? 4 : overOne ? 2 : 3;
        return BigDecimal.valueOf(amount, 9).setScale(decimals, RoundingMode.DOWN).stripTrailingZeros().toPlainString();
    }

    public static CharSequence formatGramsWithUnit(long amount) {
        return formatGramsWithUnit(amount, false);
    }

    public static CharSequence formatGramsWithUnit(long amount, boolean manyZeros) {
        return formatGramsWithUnit(formatGrams(amount, manyZeros));
    }

    public static CharSequence formatGramsBalanceWithUnit(long amount, boolean manyZeros) {
        return formatGramsWithUnit(formatGramsBalance(amount, manyZeros));
    }

    public static CharSequence formatGramsWithUnit(CharSequence formattedAmount) {
        return formatAmountWithUnit("Grams", R.string.Grams_other, formattedAmount);
    }

    public static CharSequence formatGramCapital(long amount) {
        return formatGramCapital(amount, false);
    }

    public static CharSequence formatGramCapital(long amount, boolean manyZeros) {
        return formatGramCapital(formatGrams(amount, manyZeros));
    }

    public static CharSequence formatGramCapital(CharSequence formattedAmount) {
        return formatAmountWithUnit("GramCapital", R.string.GramCapital_other, formattedAmount);
    }

    private static CharSequence formatAmountWithUnit(String key, int otherRes, CharSequence formattedAmount) {
        // Wallet transfer amounts use an en dash for the outgoing sign.
        final String number = formattedAmount.toString().replace('\u2013', '-');
        String template = getString(otherRes);
        if (number.indexOf('.') < 0) {
            try {
                final long integer = Long.parseLong(number);
                final int plural = integer >= -Integer.MAX_VALUE && integer <= Integer.MAX_VALUE ? (int) Math.abs(integer) : (int) (100 + Math.abs(integer % 100));
                template = LocaleController.getPluralString(key, plural);
            } catch (NumberFormatException ignored) {}
        }
        return AndroidUtilities.replaceCharSequence("%1$s", template, formattedAmount);
    }

    public static SpannableStringBuilder formatGramsScaled(long amount) {
        return formatGramsScaled(amount, 0.8f);
    }

    public static SpannableStringBuilder formatGramsScaled(long amount, float scale) {
        return formatGramsScaled(formatGrams(amount), scale);
    }

    public static SpannableStringBuilder formatGramsScaled(String value, float scale) {
        final SpannableStringBuilder result = new SpannableStringBuilder(value);
        final int point = value.indexOf('.');
        if (point >= 0 && point + 1 < value.length()) {
            result.setSpan(
                    new RelativeSizeSpan(scale),
                    point + 1,
                    value.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            );
        }
        return result;
    }

    public CharSequence formatCurrency(long nanogramsAmount) {
        return formatCurrency(nanogramsAmount, false);
    }

    public CharSequence formatCurrency(long nanogramsAmount, boolean manyZeros) {
        final String currency = currencies.getCurrency();
        final TLGen_CurrencyRate currencyRate = currencies.getSelectedCurrencyRate();
        if (currencyRate == null) return "";
        final String symbol = currencyRate.symbol;
        final String thousandsSeparator = currencyRate.thousandsSeparator;
        final String decimalSeparator = currencyRate.decimalSeparator;
        final boolean symbolLeft = currencyRate.symbolLeft;
        final boolean spaceBetween = currencyRate.spaceBetween;
        final boolean dropZeros = currencyRate.dropZeros;
        final int exp = currencyRate.exp;
        double rate = currencyRate.rate;
        if (rate <= 0 || Double.isNaN(rate) || Double.isInfinite(rate)) return "";

        rate *= MessagesController.getInstance(currentAccount).config.tonUsdRate.get();

        final int fractionDigits = Math.max(0, Math.min(exp, 20));
        final BigDecimal convertedAmount = BigDecimal.valueOf(nanogramsAmount)
                .multiply(BigDecimal.valueOf(rate))
                .movePointLeft(9);
        BigDecimal amount;
        int maximumFractionDigits = fractionDigits;
        if (manyZeros && convertedAmount.signum() != 0) {
            amount = convertedAmount
                    .round(new MathContext(3, RoundingMode.HALF_UP))
                    .stripTrailingZeros();
            maximumFractionDigits = Math.max(
                    fractionDigits,
                    Math.min(20, Math.max(0, amount.scale()))
            );
        } else {
            amount = convertedAmount.setScale(fractionDigits, RoundingMode.HALF_UP);
        }

        final DecimalFormatSymbols formatSymbols = new DecimalFormatSymbols(Locale.US);
        final boolean useGrouping = !TextUtils.isEmpty(thousandsSeparator);
        if (useGrouping) {
            formatSymbols.setGroupingSeparator(thousandsSeparator.charAt(0));
        }
        formatSymbols.setDecimalSeparator(
                TextUtils.isEmpty(decimalSeparator) ? '.' : decimalSeparator.charAt(0)
        );

        final DecimalFormat formatter = new DecimalFormat("#,##0", formatSymbols);
        formatter.setGroupingUsed(useGrouping);
        formatter.setMinimumFractionDigits(dropZeros ? 0 : fractionDigits);
        formatter.setMaximumFractionDigits(maximumFractionDigits);
        formatter.setRoundingMode(RoundingMode.HALF_UP);

        final boolean negative = amount.signum() < 0;
        final String number = formatter.format(amount.abs());
        final String displaySymbol = TextUtils.isEmpty(symbol) ? currency : symbol;
        final String spacing = spaceBetween ? "\u00A0" : "";
        final String value = symbolLeft
                ? displaySymbol + spacing + number
                : number + spacing + displaySymbol;
        final String result = negative ? "-" + value : value;

        int dirhamIndex = result.indexOf('\u20C3');
        if (dirhamIndex >= 0) {
            SpannableStringBuilder ssb = new SpannableStringBuilder(result);
            ssb.setSpan(new TypefaceSpan(AndroidUtilities.getTypeface("fonts/gram.ttf")), dirhamIndex, dirhamIndex + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return ssb;
        }
        return result;
    }

    private Context getContext() {
        final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
        if (lastFragment != null && lastFragment.getContext() != null)
            return lastFragment.getContext();
        return ApplicationLoader.applicationContext;
    }

    public static final class SecretPhrase implements AutoCloseable {
        private final byte[] bytes;
        private boolean closed;

        public SecretPhrase(byte[] bytes) {
            if (bytes == null) throw new IllegalArgumentException("Missing recovery phrase");
            this.bytes = bytes.clone();
        }

        public static SecretPhrase fromWords(List<String> words) {
            int size = Math.max(0, words.size() - 1);
            ArrayList<byte[]> encoded = new ArrayList<>();
            try {
                for (String word : words) {
                    byte[] value = word.getBytes(StandardCharsets.UTF_8);
                    encoded.add(value);
                    size = Math.addExact(size, value.length);
                }
                byte[] bytes = new byte[size];
                try {
                    int offset = 0;
                    for (int i = 0; i < encoded.size(); i++) {
                        if (i > 0) bytes[offset++] = ' ';
                        byte[] word = encoded.get(i);
                        System.arraycopy(word, 0, bytes, offset, word.length);
                        offset += word.length;
                    }
                    return new SecretPhrase(bytes);
                } finally {
                    Arrays.fill(bytes, (byte) 0);
                }
            } finally {
                for (byte[] word : encoded) Arrays.fill(word, (byte) 0);
            }
        }

        private void checkOpen() {
            if (closed) throw new IllegalStateException("Recovery phrase is closed");
        }

        private static boolean isSeparator(byte b) {
            return b == ' ' || b == '\t' || b == '\n' || b == '\r' || b == '\f' || b == 11;
        }

        public synchronized int wordCount() {
            checkOpen();
            int count = 0;
            boolean inWord = false;
            for (byte b : bytes) {
                if (isSeparator(b)) inWord = false;
                else if (!inWord) { count++; inWord = true; }
            }
            return count;
        }

        public synchronized boolean isEmpty() { return wordCount() == 0; }
        public synchronized int byteCount() { checkOpen(); return bytes.length; }

        public synchronized byte[] copyBytes() { checkOpen(); return bytes.clone(); }
        public synchronized SecretPhrase copy() { checkOpen(); return new SecretPhrase(bytes); }

        public synchronized SecretPhrase firstWords(int count) {
            checkOpen();
            if (count <= 0) throw new IllegalArgumentException("Invalid word count");
            int start = 0;
            while (start < bytes.length && isSeparator(bytes[start])) start++;
            int end = start;
            for (int i = 0; i < count; i++) {
                if (end == bytes.length) throw new IllegalArgumentException("Not enough recovery words");
                while (end < bytes.length && !isSeparator(bytes[end])) end++;
                if (i + 1 < count) while (end < bytes.length && isSeparator(bytes[end])) end++;
            }
            byte[] selected = Arrays.copyOfRange(bytes, start, end);
            try { return new SecretPhrase(selected); }
            finally { Arrays.fill(selected, (byte) 0); }
        }

        public synchronized ArrayList<String> toWordsForDisplay() {
            checkOpen();
            ArrayList<String> words = new ArrayList<>();
            int offset = 0;
            while (offset < bytes.length) {
                while (offset < bytes.length && isSeparator(bytes[offset])) offset++;
                int start = offset;
                while (offset < bytes.length && !isSeparator(bytes[offset])) offset++;
                if (offset > start) words.add(new String(bytes, start, offset - start, StandardCharsets.UTF_8));
            }
            return words;
        }

        @Override public synchronized void close() {
            Arrays.fill(bytes, (byte) 0);
            closed = true;
        }

        @Override public String toString() { return "SecretPhrase[redacted]"; }

        static void deliver(SecretPhrase phrase, Utilities.Callback<SecretPhrase> callback) {
            try { if (callback != null) callback.run(phrase); }
            finally { if (phrase != null) phrase.close(); }
        }
    }

}
