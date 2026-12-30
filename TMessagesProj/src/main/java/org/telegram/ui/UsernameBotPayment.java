package org.telegram.ui;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Gifts.OnchainGiftConfirmSheet;
import org.telegram.ui.Gifts.OnchainGiftSale;
import org.telegram.ui.Wallet.GramWallet;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Locale;

/**
 * The one-time payment that lets a collectible username be assigned to bots. It is for the username, not for one bot.
 * The server sees it some time after the chain does (bot_allowed of the collectible info), and until then keeps
 * answering an assignment with the same payment: a sent payment is remembered, over restarts too, so that it is never
 * offered twice, and the username goes to the chosen bot once the server allows it.
 */
class UsernameBotPayment {

    /** A payment the server took: if bots aren't allowed after this long, something went wrong and it may be offered again. */
    private static final int ACCEPTED_TTL = 24 * 60 * 60;
    /**
     * A payment the server didn't confirm to have taken: the signed message is valid for minutes, and after that it
     * can't reach the chain any more.
     */
    private static final int UNCONFIRMED_TTL = 15 * 60;
    private static final long POLL_INTERVAL_MS = 5000;
    private static final long POLL_SLOW_INTERVAL_MS = 15000;
    private static final int POLL_FAST_COUNT = 12;
    /** About ten minutes; after that the username's card starts it again. */
    private static final int POLL_COUNT = 48;

    private static final HashMap<String, Runnable> polls = new HashMap<>();

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("username_bot_payments", Context.MODE_PRIVATE);
    }

    private static String key(int currentAccount, String username) {
        return UserConfig.getInstance(currentAccount).getClientUserId() + "_" + username.toLowerCase(Locale.ROOT);
    }

    /** Whether a payment for the username is sent and the server hasn't allowed bots yet. */
    static boolean isPending(int currentAccount, String username) {
        final String key = key(currentAccount, username);
        final int date = prefs().getInt(key + "_date", 0);
        final int ttl = prefs().getBoolean(key + "_accepted", false) ? ACCEPTED_TTL : UNCONFIRMED_TTL;
        return date != 0 && ConnectionsManager.getInstance(currentAccount).getCurrentTime() - date < ttl;
    }

    /** The bot that gets the username once the pending payment is processed, or 0. */
    static long pendingBot(int currentAccount, String username) {
        return isPending(currentAccount, username) ? prefs().getLong(key(currentAccount, username) + "_bot", 0) : 0;
    }

    private static void setPending(int currentAccount, String username, long botId) {
        final String key = key(currentAccount, username);
        prefs().edit()
            .putInt(key + "_date", ConnectionsManager.getInstance(currentAccount).getCurrentTime())
            .putLong(key + "_bot", botId)
            .remove(key + "_accepted")
            // on the disk before the wallet signs: a payment lost here would be offered twice
            .commit();
    }

    private static void setAccepted(int currentAccount, String username) {
        prefs().edit().putBoolean(key(currentAccount, username) + "_accepted", true).apply();
    }

    private static void clear(int currentAccount, String username) {
        final String key = key(currentAccount, username);
        prefs().edit().remove(key + "_date").remove(key + "_bot").remove(key + "_accepted").apply();
        stopPoll(key);
    }

    /** The bot a still pending payment is for: the last choice counts. */
    static void setPendingBot(int currentAccount, String username, long botId) {
        final String key = key(currentAccount, username);
        prefs().edit().putLong(key + "_bot", botId).apply();
        if (botId != 0) {
            poll(currentAccount, username, 0);
        } else {
            stopPoll(key);
        }
    }

    /** The username is assigned: a pending payment must not move it from there later. */
    static void onAssigned(int currentAccount, String username, boolean toBot) {
        if (toBot) {
            clear(currentAccount, username);
        } else if (isPending(currentAccount, username)) {
            setPendingBot(currentAccount, username, 0);
        }
    }

    /** A fresh info of the username: finishes the assignment its payment was for, or goes on waiting. */
    static void onInfo(int currentAccount, String username, TLGen_fragment_CollectibleInfo info) {
        if (!isPending(currentAccount, username)) {
            return;
        }
        final long botId = pendingBot(currentAccount, username);
        if (!info.bot_allowed) {
            if (botId != 0) {
                poll(currentAccount, username, 0);
            }
        } else if (botId == 0) {
            clear(currentAccount, username);
        } else {
            finish(currentAccount, username, botId);
        }
    }

    private static void stopPoll(String key) {
        final Runnable poll = polls.remove(key);
        if (poll != null) {
            AndroidUtilities.cancelRunOnUIThread(poll);
        }
    }

    private static void poll(int currentAccount, String username, int count) {
        poll(currentAccount, username, count, count < POLL_FAST_COUNT ? POLL_INTERVAL_MS : POLL_SLOW_INTERVAL_MS);
    }

    private static void poll(int currentAccount, String username, int count, long delay) {
        final String key = key(currentAccount, username);
        stopPoll(key);
        if (count >= POLL_COUNT) {
            return;
        }
        final Runnable[] poll = new Runnable[1];
        poll[0] = () -> {
            // the account was logged out, or another one took its place
            if (!key.equals(key(currentAccount, username))) {
                polls.remove(key);
                return;
            }
            final TLMethod_fragment_getCollectibleInfo req = new TLMethod_fragment_getCollectibleInfo();
            final TLGen_InputCollectible_inputCollectibleUsername input = new TLGen_InputCollectible_inputCollectibleUsername();
            input.username = username;
            req.collectible = input;
            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                if (polls.get(key) != poll[0]) {
                    return;
                }
                final long botId = pendingBot(currentAccount, username);
                if (botId == 0) {
                    polls.remove(key);
                } else if (res instanceof TLGen_fragment_CollectibleInfo && ((TLGen_fragment_CollectibleInfo) res).bot_allowed) {
                    polls.remove(key);
                    finish(currentAccount, username, botId);
                } else {
                    poll(currentAccount, username, count + 1);
                }
            }));
        };
        polls.put(key, poll[0]);
        AndroidUtilities.runOnUIThread(poll[0], delay);
    }

    /** Until when the assignment is not asked for again: its answer is on the way, or the server told to wait. */
    private static final HashMap<String, Long> assignAfter = new HashMap<>();

    /** Bots are allowed now: the assignment that needed the payment. Every extra request makes the server's wait longer. */
    private static void finish(int currentAccount, String username, long botId) {
        final String key = key(currentAccount, username);
        final Long after = assignAfter.get(key);
        if (after != null && SystemClock.elapsedRealtime() < after) {
            return;
        }
        final MessagesController controller = MessagesController.getInstance(currentAccount);
        TLGen_User bot = controller.getUser(botId);
        if (bot == null) {
            bot = MessagesStorage.getInstance(currentAccount).getUserSync(botId);
            controller.putUser(bot, true);
        }
        if (bot == null) {
            clear(currentAccount, username);
            return;
        }
        final String name = UserObject.getUserName(bot);
        assignAfter.put(key, Long.MAX_VALUE);
        UsernameAssign.requestAssign(currentAccount, username, bot, (res, err) -> {
            assignAfter.remove(key);
            if (pendingBot(currentAccount, username) != botId) {
                return;
            }
            if (res instanceof TLGen_fragment_AssignUsernameResult_assignUsernameResultAssigned) {
                clear(currentAccount, username);
                UsernameAssign.onAssignedLater(currentAccount, username, botId, formatString(R.string.FragmentUsernameAssigned, "@" + username, name));
            } else if (err != null && err.text != null && err.text.startsWith("FLOOD_WAIT_")) {
                final long wait = Utilities.parseInt(err.text) * 1000L;
                assignAfter.put(key, SystemClock.elapsedRealtime() + wait);
                poll(currentAccount, username, 0, wait);
            } else if (err != null) {
                // the permission stays with the username: the next try is an ordinary assignment
                clear(currentAccount, username);
                UsernameAssign.showError(UsernameAssign.topBulletins(), err.text);
            }
        });
    }

    private static WeakReference<OnchainGiftConfirmSheet> shown;

    /** The payment's confirmation; the pending state starts as soon as the wallet begins to send. */
    static void show(Context context, int currentAccount, String username, TLGen_User bot, TLGen_fragment_AssignUsernameResult_assignUsernameResultWallet tx,
                     Theme.ResourcesProvider resourcesProvider) {
        final String at = "@" + username;
        final String name = UserObject.getUserName(bot);
        final GramWallet.PreparedMessage message = new GramWallet.PreparedMessage(tx.nft_address, tx.amount, tx.payload, null, GramWallet.PreparedMessage.MODE_DEFAULT);
        final boolean[] broadcast = new boolean[1];
        // one payment on the screen: a second sheet under the first would still offer to pay after the first has
        final OnchainGiftConfirmSheet open = shown == null ? null : shown.get();
        if (open != null && open.isShowing()) {
            return;
        }
        final OnchainGiftConfirmSheet sheet = new OnchainGiftConfirmSheet(context, currentAccount, null, resourcesProvider);
        shown = new WeakReference<>(sheet);
        sheet.setTexts(getString(R.string.FragmentUsernameBotPayTitle), AndroidUtilities.replaceTags(formatString(R.string.FragmentUsernameBotPayText, at)));
        sheet.tableView.addRow(getString(R.string.FragmentUsernameBotPayUsername), at);
        sheet.tableView.addRow(getString(R.string.FragmentUsernameBotPayTarget), name);
        sheet.tableView.addRow(getString(R.string.GiftOnchainRowPrice), OnchainGiftSale.gramPlain(tx.amount));
        sheet.setConfirmText(getString(R.string.FragmentUsernameBotPayButton))
            .setNotEnoughText(R.string.FragmentUsernameBotPayNotEnough)
            .setMessage(message)
            .setBeforeSend(send -> {
                if (isPending(currentAccount, username)) {
                    // paid from somewhere else while this sheet was open
                    sheet.dismiss();
                    send.run(null);
                } else {
                    send.run(message);
                }
            })
            .setOnQueued(() -> setPending(currentAccount, username, bot.id))
            .setOnBroadcast(() -> {
                broadcast[0] = true;
                setAccepted(currentAccount, username);
                setPendingBot(currentAccount, username, bot.id);
            })
            .setCallbacks(() -> {
                UsernameAssign.topBulletins().createSimpleBulletin(R.raw.contact_check, AndroidUtilities.replaceTags(formatString(R.string.FragmentUsernameBotPaySent, at, name))).show();
            }, success -> {
                if (success) {
                    setAccepted(currentAccount, username);
                    return;
                }
                if (!broadcast[0] && message.handedToServer) {
                    // it may still reach the chain
                    setPendingBot(currentAccount, username, bot.id);
                    UsernameAssign.showError(UsernameAssign.topBulletins(), GramWallet.ERROR_SEND_UNCERTAIN);
                    return;
                }
                clear(currentAccount, username);
                UsernameAssign.topBulletins().createSimpleBulletin(R.raw.error, AndroidUtilities.replaceTags(formatString(R.string.FragmentUsernameBotPayFailed, at))).show();
            }, error -> {
                if (GramWallet.ERROR_SEND_UNCERTAIN.equals(error)) {
                    setPendingBot(currentAccount, username, bot.id);
                    UsernameAssign.showError(UsernameAssign.topBulletins(), error);
                    return;
                }
                clear(currentAccount, username);
                UsernameAssign.showError(sheet.getBulletinFactory(), error);
            })
            .show();
    }
}
