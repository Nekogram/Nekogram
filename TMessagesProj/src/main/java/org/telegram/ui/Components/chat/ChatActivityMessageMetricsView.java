package org.telegram.ui.Components.chat;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.net.Uri;
import android.os.SystemClock;
import android.util.LongSparseArray;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FeedReports;
import org.telegram.messenger.FeedTelemetry;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.PhotoViewer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;

/**
 * A chat's reads: its posts in the viewport the chat's bars leave, an album as one post (by its grouped id, reported under
 * its lowest id, its rows past the list's edge extrapolated from its photos and the album's layout). By reads.md §6's one
 * rule: a channel's posts; elsewhere only forwarded channel posts, under their source channel and post, the surface by
 * place (`FeedTelemetry.place`; Saved: actions only, no reads). Reads count while the chat is visible (`FeedReports.isVisible`, not
 * under its search results list); leaving ends them. A visit from the feed attributes a channel's reads while it is on
 * (`FeedReports.isVisitOn`), and its link, Instant View and media opens (N17).
 */
public class ChatActivityMessageMetricsView extends View implements ViewTreeObserver.OnPreDrawListener,
        ViewTreeObserver.OnScrollChangedListener, ViewTreeObserver.OnGlobalLayoutListener {

    private final boolean DRAW_DEBUG;
    private final RectF viewPortInsets = new RectF();
    private final RectF viewPort = new RectF();
    private final RectF tmpRect = new RectF();
    private final LongSparseArray<Row> rows = new LongSparseArray<>();
    private final Runnable tick = this::tick;
    private FeedTelemetry.Timed timed;
    private final FeedTelemetry.SameLink sameLink = new FeedTelemetry.SameLink();
    private ChatActivity chat;
    private MessageObject playing; // the message of a timed open_media played in place
    private long dialogId;
    private boolean channel;
    private String surface;
    private ViewGroup root, list;
    private FeedReports.Reads reads;
    private boolean updateInNextDraw, ticking;

    public ChatActivityMessageMetricsView(Context context) {
        super(context);
        DRAW_DEBUG = SharedConfig.debugViewMetrics;
    }

    public void init(ChatActivity chat, long dialogId, ViewGroup root, ViewGroup list) {
        this.chat = chat;
        this.dialogId = dialogId;
        this.root = root;
        this.list = list;
        timed = FeedReports.timed(chat.getCurrentAccount());
        channel = ChatObject.isChannelAndNotMegaGroup(chat.getCurrentChat());
        surface = FeedTelemetry.place(dialogId, channel, chat.isComments, UserObject.isBot(chat.getCurrentUser()),
            dialogId == UserConfig.getInstance(chat.getCurrentAccount()).getClientUserId());
        if (!surface.equals("saved")) reads = new FeedReports.Reads(chat.getCurrentAccount(), surface);
    }

    public void setViewportPadding(float left, float top, float right, float bottom) {
        viewPortInsets.set(left, top, right, bottom);
        invalidateViewPort();
    }

    /** A touch, a wheel scroll or a key of the user's on the chat. */
    public void setIsUserActive() {
        if (reads != null) reads.tracker.userActivity();
        timed.touch(SystemClock.uptimeMillis());
    }

    /** A link tapped in a post: open_iv or open_link by News's rule (FeedTelemetry.linkKind), one for a double tap. */
    public void feedLink(MessageObject message, String url) {
        String kind = FeedTelemetry.linkKind(url, url != null && Browser.isInternalUrl(url, null));
        if (kind == null || sameLink.repeat(url, SystemClock.uptimeMillis())) return;
        if ("iv".equals(kind)) { // at its open, after any "Open link?" dialog (Browser.openUrl, or the chat's cached page)
            String ivUrl = Browser.withoutWebAuthTokens(Uri.parse(url)).toString();
            FeedReports.pendingLink.hold(url, () -> feedAction(message, "open_iv", null, ivUrl));
        } else if ("external".equals(kind)) FeedReports.pendingLink.hold(url, () -> feedAction(message, "open_link", kind, null)); // at the browser's open
        else feedAction(message, "open_link", kind, null);
    }

    /** The Instant View button: open_iv, one for a double tap (by the page's URL, as a link). */
    public void feedInstantView(MessageObject message, String url) {
        if (!sameLink.repeat(url, SystemClock.uptimeMillis())) feedAction(message, "open_iv", null, null);
    }

    /**
     * An action on a post the chat's reads would send (`source`): the place's surface, under the post's channel and id (an
     * album's lowest, as its read); a visit's slate and role while it is on, else none. Timed until the chat is back
     * (FeedTelemetry.Timed).
     */
    public void feedAction(MessageObject message, String action, String kind, String ivUrl) {
        action(message, action, kind, ivUrl, false);
    }

    /** A tap on the header of a forward from `source`, opening it with `args`: open_channel (FeedTelemetry.forwardHeader), sent when that screen opens. */
    public void feedForwardHeader(MessageObject message, TLGen_Chat source, android.os.Bundle args) {
        TLGen_MessageFwdHeader fwd = message != null && message.getId() > 0 ? message.messageOwner.fwd_from : null;
        if (fwd == null || !(fwd.from_id instanceof TLGen_Peer_peerChannel) || fwd.from_id.channel_id != source.id) return;
        int account = chat.getCurrentAccount();
        FeedTelemetry.Event event = FeedTelemetry.forwardHeader(surface, message.getDialogId(), message.getId(), source.id, fwd.channel_post,
            FeedReports.now(account), Utilities.random.nextLong());
        if (event != null) FeedReports.pendingLink.hold(args, () -> FeedReports.event(account, event));
    }

    /** A voice, round or track played in place by a tap: open_media until its play stops (or the chat closes). */
    public void feedPlay(MessageObject message) {
        action(message, "open_media", FeedReports.mediaKind(message), null, true);
    }

    private void action(MessageObject message, String action, String kind, String ivUrl, boolean play) {
        long[] source = message != null && message.getDialogId() == dialogId ? source(message) : null;
        if (source == null) return;
        long groupId = message.messageOwner.grouped_id;
        int id = (int) source[1];
        androidx.collection.LongSparseArray<MessageObject.GroupedMessages> map = chat.getGroupedMessagesMap();
        for (int i = 0; groupId != 0 && i < map.size(); i++) {
            MessageObject.GroupedMessages part = map.valueAt(i);
            if (!part.messages.isEmpty() && part.messages.get(0).messageOwner.grouped_id == groupId) id = Math.min(id, lowestId(part));
        }
        TLGen_Chat from = MessagesController.getInstance(chat.getCurrentAccount()).getChat(-source[0]);
        FeedTelemetry.Event event = new FeedTelemetry.Event(source[0], from != null && !from.min ? from.access_hash : 0, id, action, kind, surface,
            chat.feedVisit != null ? chat.feedVisit.of(id, groupId) : null, FeedReports.now(chat.getCurrentAccount()), Utilities.random.nextLong());
        if (!channel) {
            event.via = dialogId;
            event.viaMsg = message.getId();
        }
        playing = play ? message : null;
        timed.begin(event, action.equals("open_media"), play || PhotoViewer.hasInstance() && PhotoViewer.getInstance().isVisible());
        FeedReports.hold(chat.getCurrentAccount(), event, ivUrl); // a kill sends it untimed
        startTick(100);
    }

    private void invalidateViewPort() {
        viewPort.set(viewPortInsets.left, viewPortInsets.top, getMeasuredWidth() - viewPortInsets.right, getMeasuredHeight() - viewPortInsets.bottom);
    }

    public void finish() {
        stopTick();
        timed.close();
        if (reads != null) reads.finish();
    }

    private void startTick(long delay) {
        if (ticking) return;
        ticking = true;
        AndroidUtilities.runOnUIThread(tick, delay);
    }

    private void stopTick() {
        AndroidUtilities.cancelRunOnUIThread(tick);
        ticking = false;
    }

    private void tick() {
        ticking = false;
        // Not under the search results list, nor slid aside by the hashtag search's pager (or not yet slid in), nor a
        // post from News before its scroll to its top.
        boolean visible = FeedReports.isVisible(chat), active = visible && !chat.isSearchListShown() && FeedReports.isHalfOnScreen(list) && !chat.isNewsPreviewPending();
        MediaController player = MediaController.getInstance();
        if (timed.event == null) playing = null;
        timed.tick(visible, visible, playing != null ? player.isPlayingMessage(playing) && !player.isMessagePaused()
            : PhotoViewer.hasInstance() && PhotoViewer.getInstance().isVisible(), FeedReports.top(chat));
        processCurrentFrame();
        if (reads != null) {
            reads.tracker.setActive(active);
            reads.tracker.tick();
        }
        // Outside a channel only while a forwarded channel post shows, a read is open or an action is timed.
        if (channel || rows.size() > 0 || timed.event != null || reads != null && !reads.tracker.idle()) startTick(active ? 100 : 400);
    }

    /** The channel post a message stands for (FeedTelemetry.source); null: it sends nothing. */
    private long[] source(MessageObject m) {
        TLGen_MessageFwdHeader fwd = m.messageOwner.fwd_from;
        long from = fwd != null && fwd.from_id instanceof TLGen_Peer_peerChannel ? fwd.from_id.channel_id : 0;
        return m.getId() > 0 ? FeedTelemetry.source(channel, dialogId, m.getId(), from, fwd != null ? fwd.channel_post : 0) : null;
    }

    /**
     * A post on screen: its cells' union and their photos', its lowest (source) id, its channel and a message of it here;
     * an album's rows (all its parts') and those its cells lay out.
     */
    private static final class Row {
        final RectF rect = new RectF(), photo = new RectF();
        long groupId, channel;
        int message;
        int id = Integer.MAX_VALUE, first = Integer.MAX_VALUE, last = -1;
        float[] layout;
        final HashMap<MessageObject.GroupedMessages, Integer> offsets = new HashMap<>();
    }

    /** An album's rows: its loaded parts' (a split album's parts are groups of their own), one under another in id order. */
    private void albumLayout(Row row, MessageObject.GroupedMessages group) {
        ArrayList<MessageObject.GroupedMessages> parts = new ArrayList<>();
        androidx.collection.LongSparseArray<MessageObject.GroupedMessages> map = chat.getGroupedMessagesMap();
        for (int i = 0; i < map.size(); i++) {
            MessageObject.GroupedMessages part = map.valueAt(i);
            // !contains: after a send one group sits in the map under its local and its server key.
            if (!parts.contains(part) && !part.messages.isEmpty() && part.messages.get(0).messageOwner.grouped_id == row.groupId) parts.add(part);
        }
        if (group != null && !group.messages.isEmpty() && !parts.contains(group)) parts.add(group); // emptied by deletes: a cell may still hold it
        row.layout = new float[0];
        if (parts.isEmpty()) return;
        Collections.sort(parts, (x, y) -> Integer.compare(lowestId(x), lowestId(y)));
        row.id = Math.min(row.id, lowestId(parts.get(0)));
        float unit = 1; // a compact album's, from a part with positions
        for (MessageObject.GroupedMessages part : parts) for (MessageObject.GroupedMessagePosition p : part.posArray) if (p.compactUnit > 0) unit = p.compactUnit;
        for (MessageObject.GroupedMessages part : parts) {
            int base = row.layout.length;
            row.offsets.put(part, base);
            if (part.posArray.isEmpty()) (row.layout = Arrays.copyOf(row.layout, base + 1))[base] = loneRow(part.messages.get(0), unit);
            for (MessageObject.GroupedMessagePosition p : part.posArray) if (base + p.maxY >= row.layout.length) row.layout = Arrays.copyOf(row.layout, base + p.maxY + 1);
            // Row heights: ph, times the row's own unit in a compact album (its rows scale by their widths).
            for (MessageObject.GroupedMessagePosition p : part.posArray) for (int y = p.minY; y <= p.maxY; y++) row.layout[base + y] = Math.max(row.layout[base + y], p.ph * (p.compactUnit > 0 ? p.compactUnit : 1) / (p.maxY - p.minY + 1));
        }
    }

    /** A one-message part's (no positions) one row, as calculate() lays out a row: a file or a track 100, a photo its share of the max height. */
    private static float loneRow(MessageObject m, float unit) {
        if (m.isDocument() || m.isMusic()) return 100;
        TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(m.photoThumbs, AndroidUtilities.getPhotoSize());
        return (size != null && size.w > 0 && size.h > 0 ? Math.min(1, 800f / 814 * size.h / size.w) : 1) * unit;
    }

    private static MessageObject.GroupedMessages partOf(Row row, int id) {
        for (MessageObject.GroupedMessages part : row.offsets.keySet()) for (MessageObject m : part.messages) if (m.getId() == id) return part;
        return null;
    }

    private int lowestId(MessageObject.GroupedMessages part) {
        int id = Integer.MAX_VALUE;
        for (MessageObject m : part.messages) {
            long[] source = source(m);
            if (source != null) id = (int) Math.min(id, source[1]);
        }
        return id;
    }

    private void processCurrentFrame() {
        if (root == null || list == null || reads == null) return;
        if (chat.feedVisit != null && !FeedReports.isVisitOn(chat.getCurrentAccount(), chat, chat.feedVisit)) chat.feedVisit = null;
        rows.clear();
        for (int a = 0, N = list.getChildCount(); a < N; a++) {
            View child = list.getChildAt(a);
            ChatMessageCell cell = child instanceof ChatMessageCell ? (ChatMessageCell) child : null;
            MessageObject message = cell != null ? cell.getMessageObject() : null;
            long[] source = message != null && message.getDialogId() == dialogId ? source(message) : null;
            if (source == null || !ViewPositionWatcher.computeRectInParent(child, root, tmpRect)) continue;
            long groupId = message.messageOwner.grouped_id; // the server's: a split album's parts have their own local ids
            Row row = rows.get(groupId != 0 ? groupId : message.getId());
            if (row == null) {
                rows.put(groupId != 0 ? groupId : message.getId(), row = new Row());
                row.rect.set(tmpRect);
                row.groupId = groupId;
                row.channel = source[0];
                row.message = message.getId();
            }
            row.rect.union(tmpRect);
            row.id = (int) Math.min(row.id, source[1]);
            MessageObject.GroupedMessages group = cell.getCurrentMessagesGroup();
            MessageObject.GroupedMessagePosition position = cell.getCurrentPosition();
            if (groupId == 0) continue;
            if (row.layout == null) albumLayout(row, group);
            // A one-message part's cell (or a sliced one's) has no group or position: its part, whose one row it is.
            MessageObject.GroupedMessages part = group != null ? group : partOf(row, message.getId());
            Integer offset = part != null ? row.offsets.get(part) : null;
            if (offset == null || position == null && !part.posArray.isEmpty()) continue;
            // A photo or video album scales by its photos (a caption cell is taller); a file or music album by its cells, whose
            // photo is an icon or unset. A photo geometry outside the cell (stale from a recycled cell) is never read.
            ImageReceiver image = cell.getPhotoImage();
            boolean photo = !(part.isDocuments || message.isDocument() || message.isMusic()) && image.getImageHeight() > 0 && image.getImageY() >= 0 && image.getImageY2() <= child.getHeight();
            float photoTop = photo ? tmpRect.top + image.getImageY() : tmpRect.top;
            row.photo.union(tmpRect.left, photoTop, tmpRect.right, photo ? photoTop + image.getImageHeight() : tmpRect.bottom);
            row.first = Math.min(row.first, offset + (position != null ? position.minY : 0));
            row.last = Math.max(row.last, offset + (position != null ? position.maxY : 0));
        }
        ArrayList<FeedTelemetry.Entry> entries = new ArrayList<>();
        for (int a = 0; a < rows.size(); a++) {
            Row row = rows.valueAt(a);
            if (row.last >= 0) {
                float[] bounds = FeedTelemetry.albumBounds(row.rect.top, row.rect.bottom, row.photo.top, row.photo.bottom, row.layout, row.first, row.last);
                row.rect.top = bounds[0];
                row.rect.bottom = bounds[1];
            }
            FeedTelemetry.Entry entry = FeedTelemetry.inView(row.channel, row.id, row.groupId, row.rect.top, row.rect.bottom, viewPort.top, viewPort.bottom,
                chat.feedVisit != null ? chat.feedVisit.of(row.id, row.groupId) : null);
            if (entry == null) continue;
            if (!channel) {
                entry.via = dialogId;
                entry.viaMsg = row.message;
            }
            entries.add(entry);
        }
        reads.tracker.update(entries);
        if (DRAW_DEBUG) invalidate();
    }

    private ViewTreeObserver observer;

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        observer = getViewTreeObserver();
        observer.addOnPreDrawListener(this);
        observer.addOnGlobalLayoutListener(this);
        observer.addOnScrollChangedListener(this);
        startTick(100);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (observer != null && observer.isAlive()) {
            observer.removeOnPreDrawListener(this);
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnScrollChangedListener(this);
        }
        observer = null;
        stopTick();
        if (reads != null) reads.tracker.setActive(false);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        invalidateViewPort();
    }

    @Override
    public void onScrollChanged() {
        updateInNextDraw = true;
    }

    @Override
    public void onGlobalLayout() {
        updateInNextDraw = true;
    }

    @Override
    public boolean onPreDraw() {
        if (updateInNextDraw) {
            processCurrentFrame();
            updateInNextDraw = false;
            if (rows.size() > 0) startTick(100); // a forward scrolled in
        }
        return true;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (!DRAW_DEBUG) return;
        canvas.drawRect(viewPort, Theme.DEBUG_RED_STROKE);
        for (int a = 0; a < rows.size(); a++) canvas.drawRect(rows.valueAt(a).rect, Theme.DEBUG_GREEN_STROKE);
    }
}
