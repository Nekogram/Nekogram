package org.telegram.utils.recorder.round;

import androidx.annotation.Nullable;

import org.telegram.tlgen.*;

import java.util.ArrayList;
import java.util.Collections;

/**
 * The display metadata of a recording. Events come stamped with the encoder input time of the frame that first shows
 * them and are placed on the file's timeline when the writer stores that frame: just before the frame's own time, so
 * the player applies them from that frame on and not from the one before. Thread-safe.
 */
final class RoundVideoDisplayLog {

    static final int MAX_EVENTS = 1024;

    private static final int MAP = 0;
    private static final int LAYOUT = 1;
    private static final int SHAPE = 2;
    private static final int POSITION = 3;
    private static final int KINDS = 4;

    /** How far before its frame an event lands: under half the shortest frame interval of any recording. */
    private static final long MAX_LEAD_US = 8_000L;

    private static final class Entry {
        final long frameUs;
        long timeUs;
        final boolean instant;
        final TLGen_VideoMessageTrackEventData data;

        Entry(long frameUs, long timeUs, boolean instant, TLGen_VideoMessageTrackEventData data) {
            this.frameUs = frameUs;
            this.timeUs = timeUs;
            this.instant = instant;
            this.data = data;
        }
    }

    private final ArrayList<Entry> pending = new ArrayList<>();
    private final ArrayList<Entry> events = new ArrayList<>();
    private long lastOutputUs = -1;

    /** An event shown first by the frame given to the encoder at {@code frameUs}. */
    synchronized void add(long frameUs, boolean instant, TLGen_VideoMessageTrackEventData data) {
        pending.add(new Entry(frameUs, 0, instant, data));
    }

    /** The writer stored the video frame given to the encoder at {@code sourceUs} at {@code outputUs} of the file. */
    synchronized void onVideoSample(long sourceUs, long outputUs) {
        if (!pending.isEmpty()) {
            final long timeUs = lastOutputUs < 0 || outputUs <= lastOutputUs ? outputUs
                    : outputUs - Math.min((outputUs - lastOutputUs) / 2, MAX_LEAD_US);
            for (int i = 0; i < pending.size(); i++) {
                final Entry entry = pending.get(i);
                if (entry.frameUs <= sourceUs) {
                    entry.timeUs = timeUs;
                    events.add(entry);
                    pending.remove(i--);
                }
            }
        }
        lastOutputUs = outputUs;
    }

    /** A new segment starts its encoder timeline over: events of frames that were never stored are dropped. */
    synchronized void startSegment() {
        pending.clear();
    }

    /** A new file starts. */
    synchronized void startFile() {
        pending.clear();
        lastOutputUs = -1;
    }

    /**
     * The file is cut to {@code startUs .. endUs}: the state at the start becomes instant events at 0, later events
     * move with the picture, and events past the end go.
     */
    synchronized void keepRange(long startUs, long endUs) {
        pending.clear();
        sort(events);
        final Entry[] state = new Entry[KINDS];
        final ArrayList<Entry> kept = new ArrayList<>();
        for (int i = 0; i < events.size(); i++) {
            final Entry entry = events.get(i);
            if (entry.timeUs <= startUs) {
                state[kindOf(entry.data)] = entry;
            } else if (entry.timeUs < endUs) {
                entry.timeUs -= startUs;
                kept.add(entry);
            }
        }
        events.clear();
        for (int kind = 0; kind < KINDS; kind++) {
            if (state[kind] != null) {
                events.add(new Entry(0, 0, true, state[kind].data));
            }
        }
        events.addAll(kept);
    }

    /**
     * The metadata with pts in ticks of {@code timescale}, or null when it would show nothing but one camera over the
     * whole frame in a circle, as every client shows a round without it.
     */
    @Nullable
    synchronized TLGen_VideoMessageDisplayMetadata build(int timescale, int frameWidth, int frameHeight) {
        final ArrayList<Entry> sorted = new ArrayList<>(events);
        sort(sorted);
        final TLGen_VideoMessageTrackEventData[] target = new TLGen_VideoMessageTrackEventData[KINDS];
        final boolean[] lastInstant = new boolean[KINDS];
        final ArrayList<Entry> result = new ArrayList<>();
        boolean plain = true;
        for (int i = 0; i < sorted.size(); i++) {
            final Entry entry = sorted.get(i);
            final int kind = kindOf(entry.data);
            final TLGen_VideoMessageTrackEventData current = target[kind] != null ? target[kind] : defaultOf(kind);
            if (current != null && same(current, entry.data) && (!entry.instant || target[kind] == null || lastInstant[kind])) {
                continue;
            }
            target[kind] = entry.data;
            lastInstant[kind] = entry.instant;
            result.add(entry);
            if (kind != MAP || !isWholeFrame((TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap) entry.data, frameWidth, frameHeight)) {
                plain = false;
            }
        }
        if (plain) {
            return null;
        }
        thinMoves(result);
        final TLGen_VideoMessageDisplayMetadata metadata = new TLGen_VideoMessageDisplayMetadata();
        for (int i = 0; i < result.size() && i < MAX_EVENTS; i++) {
            final Entry entry = result.get(i);
            final TLGen_VideoMessageTrackEvent event = new TLGen_VideoMessageTrackEvent();
            event.pts = entry.timeUs * timescale / 1_000_000L;
            event.instant = entry.instant;
            event.data = entry.data;
            metadata.events.add(event);
        }
        return metadata;
    }

    /** Past the limit, every other drag step goes first: the window still follows the finger, more coarsely. */
    private static void thinMoves(ArrayList<Entry> list) {
        while (list.size() > MAX_EVENTS) {
            boolean removed = false;
            boolean skip = false;
            for (int i = 0; i < list.size() && list.size() > MAX_EVENTS; i++) {
                if (list.get(i).data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove) {
                    if (skip) {
                        list.remove(i--);
                        removed = true;
                    }
                    skip = !skip;
                }
            }
            if (!removed) {
                return;
            }
        }
    }

    private static void sort(ArrayList<Entry> list) {
        Collections.sort(list, (a, b) -> Long.compare(a.timeUs, b.timeUs));
    }

    private static int kindOf(TLGen_VideoMessageTrackEventData data) {
        if (data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap) {
            return MAP;
        } else if (data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout) {
            return LAYOUT;
        } else if (data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape) {
            return SHAPE;
        }
        return POSITION;
    }

    /** What a player assumes before the first event of the kind; none for the track map. */
    @Nullable
    private static TLGen_VideoMessageTrackEventData defaultOf(int kind) {
        switch (kind) {
            case LAYOUT:
                return new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout();
            case SHAPE: {
                final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape shape = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape();
                shape.shape = TLGen_VideoMessageShape.videoMessageShapeCircle;
                return shape;
            }
            case POSITION:
                return new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner();
            default:
                return null;
        }
    }

    private static boolean isWholeFrame(TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap map, int frameWidth, int frameHeight) {
        final TLGen_Rect rect = map.primary == null ? null : map.primary.rect;
        return map.secondary == null && rect != null && rect.x == 0 && rect.y == 0
                && rect.w == frameWidth * 10 && rect.h == frameHeight * 10;
    }

    private static boolean same(TLGen_VideoMessageTrackEventData a, TLGen_VideoMessageTrackEventData b) {
        if (a instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap && b instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap) {
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap x = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap) a;
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap y = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap) b;
            return same(x.primary, y.primary) && same(x.secondary, y.secondary);
        } else if (a instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout && b instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout) {
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout x = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout) a;
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout y = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout) b;
            return x.swapped == y.swapped && x.pip == y.pip;
        } else if (a instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape && b instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape) {
            final TLGen_VideoMessageShape x = ((TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape) a).shape;
            final TLGen_VideoMessageShape y = ((TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape) b).shape;
            return x != null && x == y;
        } else if (a instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner && b instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner) {
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner x = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner) a;
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner y = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner) b;
            return x.left == y.left && x.bottom == y.bottom;
        } else if (a instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove && b instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove) {
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove x = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove) a;
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove y = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove) b;
            return x.x == y.x && x.y == y.y;
        }
        return false;
    }

    private static boolean same(TLGen_VideoMessageMappedTrack a, TLGen_VideoMessageMappedTrack b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.rect != null && b.rect != null && a.rect.x == b.rect.x && a.rect.y == b.rect.y
                && a.rect.w == b.rect.w && a.rect.h == b.rect.h;
    }
}
