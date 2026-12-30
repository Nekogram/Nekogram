package org.telegram.ui.Wallet;

import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tlgen.*;
import org.telegram.utils.json.SafeJson;

/**
 * Polls one submitted message. Lifecycle and callbacks run on the UI thread.
 *
 * Besides wallet.getTransactionsByMsgHash it looks the message up on chain (toncenter traces by msg_hash): when the
 * server's wallet index lags or hangs, the finished trace still completes the send, and the log compares the expected
 * message hash with what the chain has.
 */
public class GramWalletPolling {
    private static final long[] DELAYS_MS = {500, 1000, 3000, 5000, 10000};
    // the server holds getTransactionsByMsgHash up to ~30 s before it answers: wait past that, not cut it off
    private static final long REQUEST_TIMEOUT_MS = 45_000;
    private static final long CHAIN_CHECK_FIRST_MS = 8_000;
    private static final long CHAIN_CHECK_EVERY_MS = 10_000;

    public final int currentAccount;
    public final String messageHash;
    private final String walletAddress;
    private final IGramWalletPollingSubscriber subscriber;
    private final IGramWalletChainSubscriber chainSubscriber;
    private boolean running;
    private int generation;
    private int attempt;
    private int requestId = -1;
    private int chainGeneration;
    private int chainRequestId = -1;

    public interface IGramWalletPollingSubscriber {
        /** Return true once a terminal transaction has been handled; false to keep polling. */
        boolean onTransactions(TLGen_wallet_Transactions result);
    }

    public interface IGramWalletChainSubscriber {
        /**
         * The message's trace is complete on chain. {@code id} is "lt:hash" of the wallet's own transaction in it, as
         * the server's history ids are; {@code success} whether that transaction went through. Return true once handled.
         */
        boolean onChainTransaction(String id, String txHash, boolean success);
    }

    public GramWalletPolling(int currentAccount, String messageHash, String walletAddress,
                             IGramWalletPollingSubscriber subscriber, IGramWalletChainSubscriber chainSubscriber) {
        this.currentAccount = currentAccount;
        this.messageHash = messageHash;
        this.walletAddress = walletAddress;
        this.subscriber = subscriber;
        this.chainSubscriber = chainSubscriber;
    }

    public boolean isRunning() {
        return running;
    }

    public void start() {
        if (running || TextUtils.isEmpty(messageHash)) return;
        running = true;
        attempt = 0;
        schedule();
        if (chainSubscriber != null && !TextUtils.isEmpty(walletAddress)) {
            AndroidUtilities.runOnUIThread(chainCheck, CHAIN_CHECK_FIRST_MS);
        }
    }

    public void stop() {
        running = false;
        ++generation;
        ++chainGeneration;
        AndroidUtilities.cancelRunOnUIThread(poll);
        AndroidUtilities.cancelRunOnUIThread(timeout);
        AndroidUtilities.cancelRunOnUIThread(chainCheck);
        cancelRequest();
        if (chainRequestId >= 0) {
            connections().cancelRequest(chainRequestId, true);
            chainRequestId = -1;
        }
    }

    private ConnectionsManager connections() {
        return ConnectionsManager.getInstance(currentAccount);
    }

    private void cancelRequest() {
        if (requestId >= 0) {
            connections().cancelRequest(requestId, true);
            requestId = -1;
        }
    }

    private void schedule() {
        if (!running) return;
        long delay = DELAYS_MS[attempt];
        if (attempt < DELAYS_MS.length - 1) ++attempt;
        AndroidUtilities.runOnUIThread(poll, delay);
    }

    private final Runnable timeout = this::onRequestTimeout;

    private void onRequestTimeout() {
        if (!running) return;
        FileLog.d("[gram-wallet-polling] account=" + currentAccount + " msg_hash=" + messageHash
                + " no answer in " + REQUEST_TIMEOUT_MS + " ms");
        ++generation;
        cancelRequest();
        schedule();
    }

    private final Runnable chainCheck = this::requestChainTrace;

    private void scheduleChainCheck() {
        if (!running) return;
        AndroidUtilities.cancelRunOnUIThread(chainCheck);
        AndroidUtilities.runOnUIThread(chainCheck, CHAIN_CHECK_EVERY_MS);
    }

    private void requestChainTrace() {
        if (!running || chainRequestId >= 0) return;
        final int requestGeneration = ++chainGeneration;
        final TLMethod_toncenter_performApiRequest request = new TLMethod_toncenter_performApiRequest();
        request.endpoint = "/api/v3/traces";
        request.query = "msg_hash=" + Uri.encode(messageHash) + "&include_actions=false";
        chainRequestId = connections().sendRequestTyped(request, AndroidUtilities::runOnUIThread, (response, error) -> {
            if (!running || chainGeneration != requestGeneration) return;
            chainRequestId = -1;
            boolean handled = false;
            if (response != null && response.response != null) {
                try {
                    handled = onChainTrace(SafeJson.parseObject(response.response.data));
                } catch (Exception e) {
                    FileLog.e("[gram-wallet-polling] chain: bad traces response for msg_hash=" + messageHash, e);
                }
            } else {
                FileLog.d("[gram-wallet-polling] chain: msg_hash=" + messageHash + " errorCode=" + (error == null ? "none" : error.code));
            }
            if (handled) {
                stop();
            } else {
                scheduleChainCheck();
            }
        }, MessagesController.getInstance(currentAccount).webFileDatacenterId, 0);
    }

    /** Returns true when the trace is complete and the subscriber took the wallet's transaction in it. */
    private boolean onChainTrace(JSONObject response) {
        final JSONArray traces = response.optJSONArray("traces");
        final JSONObject trace = traces == null ? null : traces.optJSONObject(0);
        if (trace == null) {
            FileLog.d("[gram-wallet-polling] chain: msg_hash=" + messageHash + " not on chain yet");
            return false;
        }
        final JSONObject info = trace.optJSONObject("trace_info");
        final String state = info == null ? "" : info.optString("trace_state");
        final boolean complete = !trace.optBoolean("is_incomplete", true) && "complete".equals(state)
                && (info == null || info.optInt("pending_messages", 0) == 0);
        final JSONObject transactions = trace.optJSONObject("transactions");
        final JSONArray order = trace.optJSONArray("transactions_order");
        // the wallet's first transaction in the trace: the one the sent message (or the relayer's, gasless) made
        JSONObject own = null;
        if (transactions != null && order != null) {
            for (int i = 0; i < order.length() && own == null; ++i) {
                final JSONObject tx = transactions.optJSONObject(order.optString(i));
                if (tx != null && GramWallet.addressEquals(tx.optString("account"), walletAddress)) own = tx;
            }
        }
        if (own == null) {
            FileLog.d("[gram-wallet-polling] chain: msg_hash=" + messageHash + " trace=" + trace.optString("trace_id")
                    + " state=" + state + ", no transaction of the wallet yet");
            return false;
        }
        final JSONObject description = own.optJSONObject("description");
        final JSONObject compute = description == null ? null : description.optJSONObject("compute_ph");
        final JSONObject action = description == null ? null : description.optJSONObject("action");
        final boolean success = description != null && !description.optBoolean("aborted", false)
                && (compute == null || compute.optBoolean("success", true))
                && (action == null || action.optBoolean("success", true));
        final JSONObject inMsg = own.optJSONObject("in_msg");
        final String txHash = own.optString("hash");
        final String id = own.optString("lt") + ":" + txHash;
        FileLog.d("[gram-wallet-polling] chain: expected msg_hash=" + messageHash
                + ", trace=" + trace.optString("trace_id") + " (external " + trace.optString("external_hash") + ")"
                + " state=" + state + " complete=" + complete
                + ", wallet tx id=" + id + " in_msg=" + (inMsg == null ? "none" : inMsg.optString("hash"))
                + " success=" + success);
        return complete && !TextUtils.isEmpty(txHash) && chainSubscriber.onChainTransaction(id, txHash, success);
    }

    private final Runnable poll = this::requestTransactions;

    private void requestTransactions() {
        if (!running) return;
        final int requestGeneration = ++generation;
        final TLMethod_wallet_getTransactionsByMsgHash request = new TLMethod_wallet_getTransactionsByMsgHash();
        request.msg_hash.add(messageHash);
        AndroidUtilities.runOnUIThread(timeout, REQUEST_TIMEOUT_MS);
        requestId = connections().sendRequestTyped(request, AndroidUtilities::runOnUIThread, (result, error) -> {
            if (!running || generation != requestGeneration) return;
            requestId = -1;
            AndroidUtilities.cancelRunOnUIThread(timeout);
            FileLog.d("[gram-wallet-polling] account=" + currentAccount + " msg_hash=" + messageHash
                    + " transactions=" + (result == null ? "none" : result.transactions.size())
                    + " errorCode=" + (error == null ? "none" : error.code));
            if (error == null && result != null && subscriber.onTransactions(result)) {
                stop();
            } else if (running && generation == requestGeneration) {
                // Empty results and RPC errors are not transaction failures.
                schedule();
            }
        });
    }
}
