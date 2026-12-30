package org.telegram.messenger;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLMethod;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.BubbleActivity;
import org.telegram.ui.Components.ForegroundDetector;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.PhotoViewer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;

/** FeedTelemetry on the app: a screen's reads sent per channel, and each user's feed-event outbox. */
public final class FeedReports {

    /** The screen's own activity (the app, or a bubble) is in the foreground, and nothing is over the screen. */
    public static boolean isVisible(BaseFragment screen) {
        Activity activity = screen == null ? null : screen.getParentActivity();
        return !(activity instanceof BubbleActivity ? ApplicationLoader.externalInterfacePaused : ApplicationLoader.mainInterfacePaused) && !isCovered(screen);
    }

    /** `screen` is visible, or the selected tab of a visible MainTabsActivity. */
    public static boolean isOnView(BaseFragment screen) {
        if (screen.getParentLayout() != null) for (BaseFragment f : screen.getParentLayout().getFragmentStack()) {
            if (f instanceof MainTabsActivity && ((MainTabsActivity) f).getCurrentVisibleFragment() == screen) return isVisible(f) && !hasDialog(screen);
        }
        return isVisible(screen);
    }

    /**
     * Something is over `screen`: a screen pushed in its own layout (in split mode the chat's is the right pane), a layer
     * or a sheet-layout screen over everything, a sheet (the in-app browser, Instant View, stories), a dialog or a share
     * sheet it shows, the media viewer, the passcode lock (reads.md §3). A context menu (a popup) is not.
     */
    public static boolean isCovered(BaseFragment screen) {
        INavigationLayout layout = screen == null ? null : screen.getParentLayout();
        LaunchActivity app = screen != null && screen.getParentActivity() instanceof LaunchActivity ? (LaunchActivity) screen.getParentActivity() : null;
        INavigationLayout layers = app != null ? app.getLayersActionBarLayout() : null;
        INavigationLayout sheet = app == null || app.sheetFragmentsStack.isEmpty() ? null : app.sheetFragmentsStack.get(app.sheetFragmentsStack.size() - 1);
        return layout == null || layout.getSafeLastFragment() != screen || BaseFragment.hasSheets(screen) || hasDialog(screen) || SharedConfig.isWaitingForPasscodeEnter
            || layers != null && layers != layout && layers.getLastFragment() != null || sheet != null && sheet != layout
            || PhotoViewer.hasInstance() && PhotoViewer.getInstance().isVisible();
    }

    /** Server time now, s: the device clock plus the MTProto session's offset (events.md D14); every event_time and the outbox's age. */
    public static int now(int account) {
        return ConnectionsManager.getInstance(account).getCurrentTime();
    }

    /** The app's top screen over `screen` now (a sheet's, a layer's or its layout's last), compared by identity. */
    public static Object top(BaseFragment screen) {
        LaunchActivity app = screen != null && screen.getParentActivity() instanceof LaunchActivity ? (LaunchActivity) screen.getParentActivity() : null;
        if (app != null && !app.sheetFragmentsStack.isEmpty()) return app.sheetFragmentsStack.get(app.sheetFragmentsStack.size() - 1).getLastFragment();
        INavigationLayout layers = app != null ? app.getLayersActionBarLayout() : null;
        if (layers != null && layers.getLastFragment() != null) return layers.getLastFragment();
        return screen != null && screen.getParentLayout() != null ? screen.getParentLayout().getSafeLastFragment() : null;
    }

    /** A dialog or a share sheet `screen` shows (BaseFragment.showDialog). */
    public static boolean hasDialog(BaseFragment screen) {
        return screen.getVisibleDialog() != null && screen.getVisibleDialog().isShowing();
    }

    /** At least half of `view` is in its window horizontally (a pager's or the main tabs' slide), shown and not faded out. */
    public static boolean isHalfOnScreen(View view) {
        if (view == null || !view.isShown() || view.getWidth() <= 0) return false;
        float alpha = 1;
        for (View v = view; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) alpha *= v.getAlpha();
        int[] at = new int[2];
        view.getLocationInWindow(at);
        return alpha >= .5f && Math.min(at[0] + view.getWidth(), view.getRootView().getWidth()) - Math.max(at[0], 0) >= view.getWidth() / 2f;
    }

    // A feed visit: its screen's while that is the latest chat screen of its account, ended by a return from more than
    // 5 minutes in the background (the app's own stop and start).
    private static final FeedTelemetry.Screens screens = new FeedTelemetry.Screens();
    private static long backgroundSince, longAwayEnded;

    static {
        if (ForegroundDetector.getInstance() != null) ForegroundDetector.getInstance().addListener(new ForegroundDetector.Listener() {
            @Override public void onBecameBackground() { backgroundSince = SystemClock.elapsedRealtime(); }
            @Override public void onBecameForeground() {
                long now = SystemClock.elapsedRealtime();
                if (backgroundSince != 0 && now - backgroundSince > 5 * 60 * 1000) longAwayEnded = now;
                backgroundSince = 0;
            }
        });
    }

    public static FeedTelemetry.Visit newVisit(FeedTelemetry.Attribution rec, int[] ids, long groupId) {
        return new FeedTelemetry.Visit(rec, ids, groupId, SystemClock.elapsedRealtime());
    }

    /** A chat screen was created (not a thread's): any earlier one loses its visit. */
    public static void openChat(int account, Object screen) {
        screens.open(account, screen);
    }

    public static void closeChat(int account, Object screen) {
        screens.close(account, screen);
    }

    public static boolean isVisitOn(int account, Object screen, FeedTelemetry.Visit visit) {
        return screens.isLatest(account, screen) && longAwayEnded <= visit.since;
    }

    /** A screen's reads: its tracker, whose finished reads go per channel, at most 100 a call (messages.reportReadMetrics), a second after the first. */
    public static final class Reads implements FeedTelemetry.Reads.Sink {
        public final FeedTelemetry.Reads tracker;
        private final int account;
        private final String owner;
        private final ArrayList<FeedTelemetry.Metric> pending = new ArrayList<>();
        private final Runnable flush = this::flush;

        /** `surface`: the place's (FeedTelemetry.place), or News's page. */
        public Reads(int account, String surface) {
            this.account = account;
            owner = owner(account);
            tracker = new FeedTelemetry.Reads(SystemClock::uptimeMillis, surface, this); // stops in deep sleep, as iOS's uptime
        }

        @Override public void add(FeedTelemetry.Metric metric) {
            metric.eventTime = now(account);
            if (pending.isEmpty()) AndroidUtilities.runOnUIThread(flush, 1000);
            pending.add(metric);
        }

        /** The screen is gone: its reads end and go now. */
        public void finish() {
            tracker.setActive(false);
            flush();
        }

        private void flush() {
            AndroidUtilities.cancelRunOnUIThread(flush);
            int now = (int) (SystemClock.elapsedRealtime() / 1000);
            cancel(inFlight.due(now));
            // One call per peer as sent: a channel, or one forward's inputPeerChannelFromMessage (reads.md §6).
            LinkedHashMap<String, ArrayList<FeedTelemetry.Metric>> byPeer = new LinkedHashMap<>();
            HashMap<String, TLGen_InputPeer> peers = new HashMap<>();
            for (FeedTelemetry.Metric m : pending) {
                TLGen_InputPeer peer = peer(account, m.dialogId, 0, m.via, m.viaMsg);
                if (peer == null) continue;
                String key = m.dialogId + (peer instanceof TLGen_InputPeer_inputPeerChannelFromMessage ? "/" + m.via + ":" + m.viaMsg : "");
                if (!byPeer.containsKey(key)) byPeer.put(key, new ArrayList<>());
                byPeer.get(key).add(m);
                peers.put(key, peer);
            }
            pending.clear();
            for (String key : byPeer.keySet()) for (List<FeedTelemetry.Metric> call : FeedTelemetry.calls(byPeer.get(key))) {
                TLMethod_messages_reportReadMetrics req = new TLMethod_messages_reportReadMetrics();
                req.peer = peers.get(key);
                req.metrics = new ArrayList<>();
                for (FeedTelemetry.Metric m : call) {
                    TLGen_InputMessageReadMetric t = new TLGen_InputMessageReadMetric();
                    t.msg_id = m.msgId;
                    t.view_id = m.viewId;
                    t.time_in_view_ms = m.inView;
                    t.active_time_in_view_ms = m.active;
                    t.height_to_viewport_ratio_permille = m.height;
                    t.seen_range_ratio_permille = m.seen;
                    t.flags = 8 | 16;
                    t.surface = m.surface;
                    t.event_time = m.eventTime;
                    if (m.attr != null) { // the rank only with an id (the API's rank 0 is "outside the slate")
                        t.flags |= (m.attr.role != null ? 4 : 0) | (m.attr.id != null ? 1 | 2 : 0);
                        t.recommendation_id = m.attr.id != null ? m.attr.id : 0;
                        t.recommendation_rank = m.attr.rank;
                        t.recommendation_role = m.attr.role;
                    }
                    req.metrics.add(t);
                }
                // At most once (O7): no resend by tgnet on a server error or a flood wait, none held past the hour (the
                // age). Not sent if the screen's user has signed out (or another is in the slot).
                sendAs(owner, account, req, (response, error) -> {}, ConnectionsManager.RequestFlagFailOnServerErrors, now + 3600);
            }
        }
    }

    // The (channel, post) pairs given a list_view in this app session, per account.
    private static final HashMap<Integer, HashSet<String>> listViewsSent = new HashMap<>();

    /** A chat list's views (UI thread): each list_view an action through the outbox, timed at its standstill's start. */
    public static FeedTelemetry.ListViews listViews(int account) {
        if (!listViewsSent.containsKey(account)) listViewsSent.put(account, new HashSet<>());
        return new FeedTelemetry.ListViews(SystemClock::uptimeMillis, listViewsSent.get(account), (dialogId, msgId, start, end) -> {
            TLGen_Chat chat = MessagesController.getInstance(account).getChat(-dialogId);
            FeedTelemetry.Event e = new FeedTelemetry.Event(dialogId, chat != null && !chat.min ? chat.access_hash : 0, msgId, "list_view", null, "chat_list", null,
                now(account) - (int) ((SystemClock.uptimeMillis() - start) / 1000), Utilities.random.nextLong());
            e.duration = (int) (end - start);
            event(account, e);
        });
    }

    private static final DispatchQueue queue = new DispatchQueue("feedEvents");
    // Per user and backend, not per account slot: a user's queued events never go out under the next one in the slot.
    private static final HashMap<String, FeedTelemetry.Outbox> outboxes = new HashMap<>();

    /** An action on a post: logged now, then batched, persisted and retried by the user's outbox (messages.reportFeedEvents). */
    public static void event(int account, FeedTelemetry.Event event) {
        enqueue(owner(account), event);
    }

    // What waits for the server's answer to a call (Event.isCall), by its random id (on `queue`).
    private static final HashMap<Long, Runnable> answers = new HashMap<>();

    /** A call (Interesting / Not interested) as an event; `answered` runs on the UI thread once the server has answered it, however late. */
    public static void event(int account, FeedTelemetry.Event event, Runnable answered) {
        String owner = owner(account);
        if (owner == null) return;
        queue.postRunnable(() -> {
            answers.put(event.randomId, answered);
            outbox(owner).enqueue(event);
        });
    }

    private static void enqueue(String owner, FeedTelemetry.Event event) {
        if (owner != null) queue.postRunnable(() -> outbox(owner).enqueue(event));
    }

    /** open_media's kind; null for a sticker. */
    public static String mediaKind(MessageObject item) {
        return item.isSticker() || item.isAnimatedSticker() ? null : item.isRoundVideo() ? "round" : item.isGif() ? "gif" : item.isVideo() ? "video"
            : item.isVoice() ? "voice" : item.getDocument() != null ? "document" : "photo";
    }

    /** A chat's external link until Browser.openUrl opens it, a forward header's open_channel until its ChatActivity opens (UI thread). */
    public static final FeedTelemetry.PendingLink pendingLink = new FeedTelemetry.PendingLink();

    // An open_iv under way and its link, until Browser's first Instant View answer for it (UI thread).
    private static FeedTelemetry.Event ivEvent;
    private static String ivUrl;

    /** A screen's timed actions (FeedTelemetry.Timed owns the one under way): each held in its user's outbox at its tap, so a kill sends it untimed. */
    public static FeedTelemetry.Timed timed(int account) {
        String owner = owner(account);
        return new FeedTelemetry.Timed(SystemClock::uptimeMillis, (event, duration) -> {
            if (event == ivEvent) ivEvent = null;
            event.duration = duration;
            enqueue(owner, event);
        });
    }

    public static void hold(int account, FeedTelemetry.Event event, String url) {
        ivEvent = url != null ? event : null;
        ivUrl = url;
        String owner = owner(account);
        FeedTelemetry.Event copy = FeedTelemetry.Event.decode(event.encode());
        if (owner != null) queue.postRunnable(() -> outbox(owner).hold(copy));
    }

    /** Browser.openUrl's Instant View answer for `url`: if it fell back to the browser, the open_iv of that link is an external link. */
    public static void instantViewAnswered(String url, boolean shown) {
        if (ivEvent == null || !url.equals(ivUrl)) return;
        ivUrl = null; // its first answer only: not a later link inside the article
        if (shown) return;
        ivEvent.action = "open_link";
        ivEvent.kind = "external";
    }

    // Our requests in flight (UI thread). tgnet's cleanUp at a logout drops queued and running requests but keeps one
    // parked while signed out (waitingLoginRequests: a 401 zeroes tgnet's user before Java's logout) and would send it
    // under the next user of the slot; the logout cancels them.
    private static final FeedTelemetry.InFlight inFlight = new FeedTelemetry.InFlight();

    /** On the UI thread, where every logout runs: sends `req` if `owner` is still signed in to `account`; its token, or 0. */
    private static int sendAs(String owner, int account, TLMethod<?> req, RequestDelegate done, int flags, int cancelAt) {
        if (owner == null || !owner.equals(owner(account))) return 0;
        int[] token = {0};
        token[0] = ConnectionsManager.getInstance(account).sendRequestSync(req, (response, error) -> {
            AndroidUtilities.runOnUIThread(() -> inFlight.answered(account, token[0]));
            done.run(response, error);
        }, null, null, flags, ConnectionsManager.DEFAULT_DATACENTER_ID, ConnectionsManager.ConnectionTypeGeneric, true);
        inFlight.add(account, token[0], cancelAt);
        return token[0];
    }

    private static void cancel(List<int[]> requests) {
        for (int[] r : requests) ConnectionsManager.getInstance(r[0]).cancelRequest(r[1], false);
    }

    private static void cancelSent(int account, int token) {
        cancel(inFlight.take(account, token));
    }

    /** ConnectionsManager.onConnectionStateChanged (UI thread): a drop cancels the account's reads in flight (O7). */
    public static void connectionChanged(int account, int state) {
        if (state != ConnectionsManager.ConnectionStateConnected && state != ConnectionsManager.ConnectionStateUpdating) cancel(inFlight.dropped(account));
    }

    /** MessagesController.performLogout (UI thread): our requests still queued go nowhere. The user's outbox stays on
     *  disk, sent at that user's next login (up to the hour). */
    public static void loggedOut(int account) {
        cancelSent(account, 0);
    }

    /** The account started: send what an earlier run left in its user's outbox. */
    public static void resume(int account) {
        String owner = owner(account);
        if (owner != null) queue.postRunnable(() -> outbox(owner).resume());
    }

    private static String owner(int account) {
        UserConfig config = UserConfig.getInstance(account);
        return config.isClientActivated() ? config.getClientUserId() + (ConnectionsManager.getInstance(account).isTestBackend() ? "t" : "") : null;
    }

    /**
     * A post's channel: its access hash from the action, or the one in memory now; a forward's source not known with its
     * hash goes as the message it was seen in, `via`:`viaMsg` (inputPeerChannelFromMessage); null if none of these (not
     * sent). No storage lookup: it runs on the UI thread.
     */
    private static TLGen_InputPeer peer(int account, long dialogId, long accessHash, long via, int viaMsg) {
        TLGen_Chat chat = accessHash != 0 ? null : MessagesController.getInstance(account).getChat(-dialogId);
        if (chat != null && !chat.min && chat.access_hash != 0) accessHash = chat.access_hash;
        if (accessHash != 0) {
            TLGen_InputPeer_inputPeerChannel peer = new TLGen_InputPeer_inputPeerChannel();
            peer.channel_id = -dialogId;
            peer.access_hash = accessHash;
            return peer;
        }
        TLGen_InputPeer in = via != 0 ? MessagesController.getInstance(account).getInputPeer(via) : null;
        if (in != null && !(in instanceof TLGen_InputPeer_inputPeerEmpty)) {
            TLGen_InputPeer_inputPeerChannelFromMessage peer = new TLGen_InputPeer_inputPeerChannelFromMessage();
            peer.peer = in;
            peer.msg_id = viaMsg;
            peer.channel_id = -dialogId;
            return peer;
        }
        return null;
    }

    private static FeedTelemetry.Outbox outbox(String owner) {
        if (outboxes.get(owner) == null) outboxes.put(owner, new FeedTelemetry.Outbox(new Env(owner), 1000, 2000));
        return outboxes.get(owner);
    }

    private static final class Env implements FeedTelemetry.Outbox.Env {
        private final String owner;

        Env(String owner) { this.owner = owner; }

        private static SharedPreferences prefs() { return ApplicationLoader.applicationContext.getSharedPreferences("feed_events", Context.MODE_PRIVATE); }

        @Override public void post(Runnable r, long delayMs) { queue.postRunnable(r, delayMs); }
        @Override public void cancel(Runnable r) { queue.cancelRunnable(r); }
        @Override public int wallSeconds() { // the age on the events' own clock: the user's slot's, else the selected one's
            int account = UserConfig.selectedAccount;
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) if (owner.equals(owner(a))) account = a;
            return now(account);
        }
        @Override public String load() { return prefs().getString("outbox" + owner, ""); }
        @Override public void save(String data) { prefs().edit().putString("outbox" + owner, data).apply(); }
        @Override public void log(String text) {}

        @Override public Runnable send(List<FeedTelemetry.Event> batch, FeedTelemetry.Outbox.Done done) {
            int account = -1; // the slot the user is signed in to now (none: kept, up to the hour)
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) if (owner.equals(owner(a))) account = a;
            if (account < 0) {
                queue.postRunnable(() -> done.done(FeedTelemetry.Outbox.RETRY), 0);
                return null;
            }
            TLMethod_messages_reportFeedEvents events = new TLMethod_messages_reportFeedEvents();
            TLMethod<?> req = events;
            for (FeedTelemetry.Event e : batch) {
                TLGen_InputPeer peer = peer(account, e.dialogId, e.accessHash, e.via, e.viaMsg);
                if (peer == null) {
                    queue.postRunnable(() -> done.done(FeedTelemetry.Outbox.REFUSED), 0);
                    return null;
                }
                if (e.isCall()) { // feed.likePost / feed.dislikePost: a call of its own (the outbox sends it alone)
                    TLMethod_feed_likePost like = new TLMethod_feed_likePost();
                    TLMethod_feed_dislikePost dislike = new TLMethod_feed_dislikePost();
                    like.peer = dislike.peer = peer;
                    like.msg_id = dislike.msg_id = e.msgId;
                    req = e.action.equals(FeedTelemetry.Event.LIKE) ? like : dislike;
                    break;
                }
                TLGen_InputFeedEvent t = new TLGen_InputFeedEvent();
                t.peer = peer;
                t.msg_id = e.msgId;
                t.action = e.action;
                t.surface = e.surface;
                t.flags = 32 | 64;
                if (e.attr != null) {
                    t.flags |= (e.attr.role != null ? 4 : 0) | (e.attr.id != null ? 1 | 2 : 0);
                    t.recommendation_id = e.attr.id != null ? e.attr.id : 0;
                    t.recommendation_rank = e.attr.rank;
                    t.recommendation_role = e.attr.role;
                }
                if (e.kind != null) {
                    t.flags |= 8;
                    t.kind = e.kind;
                }
                if (e.duration != null) {
                    t.flags |= 16;
                    t.duration_ms = e.duration;
                }
                t.event_time = e.eventTime;
                t.random_id = e.randomId;
                events.events.add(t);
            }
            TLMethod<?> request = req;
            // The user check and the send on the UI thread, where logouts run; the outbox's timeout cancels it.
            int slot = account;
            int[] token = {0};
            AndroidUtilities.runOnUIThread(() -> {
                token[0] = sendAs(owner, slot, request, (response, error) -> {
                    int result = FeedTelemetry.Outbox.classify(error != null ? error.text : null, error != null ? error.code : 0, TLGen_Bool.boolTrue.is(response));
                    queue.postRunnable(() -> {
                        done.done(result);
                        if (result == FeedTelemetry.Outbox.RETRY || result >= 0) return; // not taken yet: it goes again
                        for (FeedTelemetry.Event e : batch) {
                            Runnable answered = answers.remove(e.randomId);
                            if (answered != null) AndroidUtilities.runOnUIThread(answered);
                        }
                    }, 0);
                }, ConnectionsManager.RequestFlagFailOnServerErrors, 0);
                if (token[0] == 0) queue.postRunnable(() -> done.done(FeedTelemetry.Outbox.RETRY), 0); // signed out meanwhile
            });
            return () -> AndroidUtilities.runOnUIThread(() -> {
                if (token[0] != 0) cancelSent(slot, token[0]);
            });
        }
    }
}
