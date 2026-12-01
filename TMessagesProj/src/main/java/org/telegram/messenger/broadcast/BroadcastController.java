package org.telegram.messenger.broadcast;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;

/**
 * Decides which broadcast parts to fetch, when, and at which quality, and when
 * the player gets them. It replaces tgcalls' StreamingMediaContext; its rules
 * follow hls.js 1.7.3 where hls.js has one (live position, ABR, abandon). It
 * never parses parts: the client hands it each listener-audio part's duration.
 * It runs both formats: unified (RTMP streams), where the player is the clock,
 * and listener (large group calls, RTC live stories), where the controller owns
 * the clock and tells the client when each segment plays.
 *
 * Every method and every Host call happens on one thread. Answers may arrive
 * synchronously from inside a Host call; they are handled after the call returns.
 */
public final class BroadcastController {

    public static final int QUALITY_THUMBNAIL = 0;
    public static final int QUALITY_MEDIUM = 1;
    public static final int QUALITY_FULL = 2;

    public static final int NETWORK_WIFI = 0;
    public static final int NETWORK_CELLULAR = 1;

    static final long PART_MS = 1000;
    static final long TARGET_LATENCY_MS = 3 * PART_MS;          // liveSyncDurationCount 3
    static final long STALL_LATENCY_STEP_MS = PART_MS;          // liveSyncOnStallIncrease 1, at most one target duration
    static final long WINDOW_MS = 30_000;                       // what the server keeps
    static final long START_BUFFER_MS = 2000;
    static final long LISTENER_START_BUFFER_MS = 1000;
    static final long RESUME_BUFFER_MS = 2000;
    static final int MAX_LOADING_SEGMENTS = 2;
    static final long MAX_BUFFER_MS = 30_000;                   // maxBufferLength
    static final long NOT_READY_RETRY_MS = 100;
    static final long EDGE_RETRY_MS = 1000;
    static final long ABANDON_CHECK_MS = 100;
    static final long PLAYBACK_POLL_MS = 100;
    /*
     * Unified format only, and not from the guide (it keeps hls.js's defaults, no catch-up): a
     * stream that has fallen behind its target latency plays slightly faster until it is back.
     * It speeds up only with more than CATCH_UP_MIN_BUFFER_MS delivered ahead of the player, so
     * it never plays itself into a stall.
     */
    static final float CATCH_UP_RATE = 1.05f;
    static final long CATCH_UP_START_MS = 500;                  // behind the target by more than this
    static final long CATCH_UP_STOP_MS = 100;                   // back within this of the target
    static final long CATCH_UP_MIN_BUFFER_MS = 1000;
    /*
     * The edge is carried on by the local clock between answers; a publisher that paused or a
     * server edge that moves slower than real time would make that guess run ahead. Catching up
     * starts or goes on only with an edge asked for at most this long ago.
     */
    static final long CATCH_UP_EDGE_MAX_AGE_MS = 10_000;
    static final double BW_FACTOR = 0.95;                       // abrBandWidthFactor
    static final double BW_UP_FACTOR = 0.7;                     // abrBandWidthUpFactor
    static final int BITRATE_HISTORY = 10;

    public interface Cancellable {
        void cancel();
    }

    public interface LiveEdgeCallback {
        /** The live edge in server ms (newest part's start + 1000); 0 or less is a failure. */
        void onLiveEdge(long edgeMs);
    }

    public static final class PartRequest {
        public final long timestampMs;
        public final int videoChannel;
        public final int videoQuality;

        PartRequest(long timestampMs, int videoChannel, int videoQuality) {
            this.timestampMs = timestampMs;
            this.videoChannel = videoChannel;
            this.videoQuality = videoQuality;
        }

        @Override
        public String toString() {
            return "part{" + timestampMs + ", ch=" + videoChannel + ", q=" + videoQuality + "}";
        }
    }

    public static final class PartAnswer {
        public static final int DATA = 0;
        public static final int NOT_READY = 1;
        public static final int RESYNC = 2;
        public static final int REJOIN = 3;

        public final int type;
        public final byte[] data;
        public final int length;
        /** Server time when it answered, ms. */
        public final long responseTimestampMs;
        /** Listener format: the audio part's duration in ms (0 when nobody speaks). */
        public final int durationMs;
        /** Listener format: endpoint -> video channel id, from the audio part's map; null for other parts. */
        public final Map<String, Integer> videoChannels;

        private PartAnswer(int type, byte[] data, int length, long responseTimestampMs, int durationMs, Map<String, Integer> videoChannels) {
            this.type = type;
            this.data = data;
            this.length = length;
            this.responseTimestampMs = responseTimestampMs;
            this.durationMs = durationMs;
            this.videoChannels = videoChannels;
        }

        private PartAnswer(int type, byte[] data, int length, long responseTimestampMs) {
            this(type, data, length, responseTimestampMs, 0, null);
        }

        public static PartAnswer data(byte[] data, int length, long responseTimestampMs) {
            return new PartAnswer(DATA, data, length, responseTimestampMs);
        }

        public PartAnswer withDuration(int durationMs) {
            return new PartAnswer(type, data, length, responseTimestampMs, durationMs, videoChannels);
        }

        public PartAnswer withAudioInfo(int durationMs, Map<String, Integer> videoChannels) {
            return new PartAnswer(type, data, length, responseTimestampMs, durationMs, videoChannels);
        }

        public static PartAnswer notReady(long responseTimestampMs) {
            return new PartAnswer(NOT_READY, null, 0, responseTimestampMs);
        }

        public static PartAnswer resync(long responseTimestampMs) {
            return new PartAnswer(RESYNC, null, 0, responseTimestampMs);
        }

        public static PartAnswer rejoin() {
            return new PartAnswer(REJOIN, null, 0, 0);
        }
    }

    public interface PartCallback {
        void onAnswer(PartAnswer answer);
    }

    /** A loaded segment handed to the player; its bytes belong to the player from then on. */
    public static final class Segment {
        public final long timestampMs;
        public final int quality;
        public final byte[] data;
        public final int length;
        public final int durationMs;
        /** Listener format: one loaded part per watched endpoint. */
        public final ArrayList<VideoPart> videoParts = new ArrayList<>();

        Segment(long timestampMs, int quality, byte[] data, int length, int durationMs) {
            this.timestampMs = timestampMs;
            this.quality = quality;
            this.data = data;
            this.length = length;
            this.durationMs = durationMs;
        }
    }

    public static final class VideoPart {
        public final String endpointId;
        public final int channel;
        public final int quality;
        public final byte[] data;
        public final int length;

        VideoPart(String endpointId, int channel, int quality, byte[] data, int length) {
            this.endpointId = endpointId;
            this.channel = channel;
            this.quality = quality;
            this.data = data;
            this.length = length;
        }
    }

    /** A watched participant: its endpoint and the quality range its tile allows. */
    public static final class VideoChannelRequest {
        public final String endpointId;
        public final int minQuality;
        public final int maxQuality;

        public VideoChannelRequest(String endpointId, int minQuality, int maxQuality) {
            this.endpointId = endpointId;
            this.minQuality = minQuality;
            this.maxQuality = Math.max(minQuality, maxQuality);
        }
    }

    public interface Host {
        /** Monotonic clock, ms. */
        long nowMs();

        Cancellable schedule(long delayMs, Runnable action);

        void requestLiveEdge(LiveEdgeCallback callback);

        Cancellable loadPart(PartRequest request, PartCallback callback);

        /** Start or jump the player: what it plays next starts at this stream position. */
        void setUnifiedPosition(long positionMs);

        /** Segments arrive in timestamp order, each directly after the previous one unless a jump came between. */
        void deliver(Segment segment);

        /** Unified format: the player's speed, 1 normally, above 1 while it catches up with the live edge. */
        default void setPlaybackRate(float rate) {
        }

        /** Listener format: the playhead enters the segment at hostTimeMs (nowMs's clock), offsetMs into it. */
        default void play(long timestampMs, long hostTimeMs, int offsetMs) {
        }

        void requestRejoin();

        void log(String message);
    }

    private static final int STATE_IDLE = 0;
    private static final int STATE_WAITING_EDGE = 1;
    private static final int STATE_RUNNING = 2;
    private static final int STATE_REJOINING = 3;
    private static final int STATE_STOPPED = 4;

    private final class Load {
        final long timestampMs;
        int quality;
        Cancellable request;
        Cancellable retry;
        int issueId;
        long requestStartMs;
        boolean startedOnIdleLink;
        byte[] data;
        int length;
        int durationMs;
        final java.util.LinkedHashMap<String, VideoLoad> video = new java.util.LinkedHashMap<>();
        long segmentStartMs;
        boolean segmentStartedOnIdleLink;
        long segmentBytes;

        Load(long timestampMs) {
            this.timestampMs = timestampMs;
        }

        boolean isLoaded() {
            return data != null;
        }

        /** The audio (or unified) part and every video part have loaded. */
        boolean isComplete() {
            if (data == null) {
                return false;
            }
            for (VideoLoad v : video.values()) {
                if (v.data == null) {
                    return false;
                }
            }
            return true;
        }

        boolean isInFlight() {
            return request != null;
        }
    }

    private final class VideoLoad {
        final String endpointId;
        int channel;
        int quality;
        Cancellable request;
        Cancellable retry;
        int issueId;
        long requestStartMs;
        boolean startedOnIdleLink;
        byte[] data;
        int length;

        VideoLoad(String endpointId, int channel, int quality) {
            this.endpointId = endpointId;
            this.channel = channel;
            this.quality = quality;
        }

        boolean isInFlight() {
            return request != null;
        }
    }

    private final Host host;
    private int generation;
    private int state = STATE_IDLE;

    private final TreeMap<Long, Load> loads = new TreeMap<>();
    private long nextFetchMs;
    /** End of the last segment handed to the player; the player's buffer ends here. */
    private long deliveredEndMs = -1;
    /** Where the player is told to start once the start buffer is loaded there; -1 when playing. */
    private long pendingStartMs = -1;
    private boolean holdingForStall;
    private int stallCount;

    private long liveEdgeMs;
    private long liveEdgeAtMs;
    private Cancellable wakeTimer;
    private Cancellable edgeRetry;
    private Cancellable abandonTimer;
    private long rejoinStartedAtMs;

    private long playerPositionMs = -1;
    private boolean playerIsPlaying;
    private float playbackRate = 1f;
    private boolean edgeRefreshInFlight;
    private boolean hasPlayed;
    /** Parts went to the player after a start or a stall; it has not moved since. */
    private boolean awaitingPlayback;

    private int inFlightCount;
    private long lastLoadCompletedAtMs;
    private int lastLoadedQuality = -1;

    private int networkClass = NETWORK_WIFI;
    private final EwmaBandwidthEstimator[] estimators = new EwmaBandwidthEstimator[2];
    /** The class's estimate was reset by an abandon: its default is the lower level's bitrate. */
    private final boolean[] estimateReset = new boolean[2];
    private final long[][] bitrateHistory = new long[3][BITRATE_HISTORY];
    private final int[] bitrateHistoryCount = new int[3];
    private final int[] bitrateHistoryNext = new int[3];
    private static final long[] SEED_BITRATES = {300_000, 1_000_000, 3_300_000};

    private final int minQuality = QUALITY_MEDIUM;   // a stream never asks for thumbnails
    private int maxQuality = QUALITY_FULL;

    private final boolean listener;

    // Listener clock: the latest announced play, the delivered segments not yet announced.
    private static final class Play {
        final long timestampMs;
        final long startMs;
        final int offsetMs;
        final int durationMs;
        final Segment segment;

        Play(Segment segment, long startMs, int offsetMs) {
            this.timestampMs = segment.timestampMs;
            this.startMs = startMs;
            this.offsetMs = offsetMs;
            this.durationMs = segment.durationMs;
            this.segment = segment;
        }

        /** Its audio has played. */
        long audioEndMs() {
            return startMs + Math.max(durationMs - offsetMs, 0);
        }

        /** It ends here at the latest, whatever its audio. */
        long latestEndMs() {
            return startMs + Math.max(PART_MS - offsetMs, 0);
        }
    }

    private final java.util.ArrayDeque<Segment> unplayed = new java.util.ArrayDeque<>();
    private final ArrayList<VideoChannelRequest> videoRequests = new ArrayList<>();
    /** The newest audio part's endpoint -> channel map. */
    private Map<String, Integer> latestVideoChannels;
    private final Map<String, Integer> lastVideoQuality = new java.util.HashMap<>();
    private final Map<String, Integer> deliveredVideoQuality = new java.util.HashMap<>();
    private static final long AUDIO_BITRATE = 100_000;
    private Play lastPlay;
    private boolean listenerPlaying;
    private int listenerStartOffsetMs;
    private Cancellable listenerTimer;

    /** Unified format (RTMP streams). */
    public BroadcastController(Host host) {
        this(host, false);
    }

    public BroadcastController(Host host, boolean listener) {
        this.host = host;
        this.listener = listener;
    }

    // region Public interface

    public void start() {
        if (state != STATE_IDLE) {
            return;
        }
        host.log("start");
        requestEdge();
    }

    public void stop() {
        if (state == STATE_STOPPED) {
            return;
        }
        host.log("stop");
        state = STATE_STOPPED;
        generation++;
        cancelLoads(true);
        cancel(wakeTimer);
        cancel(edgeRetry);
        cancel(abandonTimer);
        cancel(listenerTimer);
        wakeTimer = edgeRetry = abandonTimer = listenerTimer = null;
        unplayed.clear();
        lastPlay = null;
        listenerPlaying = false;
        cancelRefetches();
    }

    /** Listener format: the participants the UI shows; carried into the next play. */
    public void setRequestedVideoChannels(java.util.List<VideoChannelRequest> requests) {
        final Map<String, Integer> previousCeilings = new java.util.HashMap<>();
        for (VideoChannelRequest request : videoRequests) {
            previousCeilings.put(request.endpointId, request.maxQuality);
        }
        videoRequests.clear();
        videoRequests.addAll(requests);
        for (VideoChannelRequest request : videoRequests) {
            final Integer previous = previousCeilings.get(request.endpointId);
            if (previous != null && request.maxQuality > previous) {
                refetchRaised(request.endpointId);
            }
        }
        // refetches of removed endpoints go too
        for (int i = refetches.size() - 1; i >= 0; i--) {
            if (findRequest(refetches.get(i).endpointId) == null) {
                cancelRefetch(refetches.remove(i));
            }
        }
        // a removed endpoint's loads are cancelled; a lowered ceiling keeps what is buffered
        for (Load load : loads.values()) {
            final Iterator<Map.Entry<String, VideoLoad>> iterator = load.video.entrySet().iterator();
            while (iterator.hasNext()) {
                final VideoLoad v = iterator.next().getValue();
                if (findRequest(v.endpointId) == null) {
                    cancelVideo(v);
                    iterator.remove();
                }
            }
        }
        if (state == STATE_RUNNING) {
            deliverReady();
            // segments that waited only for a removed endpoint are done: fetch the next ones
            pump();
        }
    }

    private VideoChannelRequest findRequest(String endpointId) {
        for (VideoChannelRequest request : videoRequests) {
            if (request.endpointId.equals(endpointId)) {
                return request;
            }
        }
        return null;
    }

    public void setNetworkClass(int networkClass) {
        this.networkClass = networkClass == NETWORK_CELLULAR ? NETWORK_CELLULAR : NETWORK_WIFI;
    }

    /**
     * Unified format: while nobody watches the video, the next parts are fetched at
     * the floor; a viewer gives the ceiling back. Loads in flight and parts already
     * fetched keep their level, nothing is fetched again.
     */
    public void setVideoWatched(boolean watched) {
        maxQuality = watched ? QUALITY_FULL : minQuality;
    }

    /** The player's report: its stream position, and whether it is moving. */
    public void updatePlayback(long positionMs, boolean isPlaying) {
        playerPositionMs = positionMs;
        final boolean wasPlaying = playerIsPlaying;
        playerIsPlaying = isPlaying;
        if (isPlaying && !hasPlayed) {
            hasPlayed = true;
            scheduleAbandonCheck();
        }
        if (state == STATE_STOPPED || pendingStartMs >= 0 || deliveredEndMs < 0) {
            updatePlaybackRate();
            return;
        }
        if (isPlaying) {
            awaitingPlayback = false;
        }
        if (!isPlaying && hasPlayed && !holdingForStall && !awaitingPlayback) {
            // not moving while asked to play is a stall: hold parts until the
            // resume buffer is loaded ahead of the player again
            holdingForStall = true;
            stallCount++;
            host.log("stall at " + positionMs + ", buffered to " + deliveredEndMs);
        } else if (isPlaying && !wasPlaying && holdingForStall) {
            holdingForStall = false;
        }
        updatePlaybackRate();
        deliverReady();
        pump();
    }

    /** How far the player is behind the live edge, the edge carried on by the clock since it was asked. */
    long latencyMs() {
        if (liveEdgeAtMs <= 0 || playerPositionMs < 0) {
            return -1;
        }
        return edgeNowMs() - playerPositionMs;
    }

    private long targetLatencyMs() {
        return TARGET_LATENCY_MS + Math.min(stallCount * STALL_LATENCY_STEP_MS, PART_MS);
    }

    private void updatePlaybackRate() {
        float rate = 1f;
        final long latency = latencyMs();
        final boolean steady = !listener && state == STATE_RUNNING && playerIsPlaying && !holdingForStall && pendingStartMs < 0 && latency >= 0;
        if (steady && deliveredEndMs - playerPositionMs > CATCH_UP_MIN_BUFFER_MS) {
            final long behind = latency - targetLatencyMs();
            if (behind > (playbackRate > 1f ? CATCH_UP_STOP_MS : CATCH_UP_START_MS)) {
                if (host.nowMs() - liveEdgeAtMs > CATCH_UP_EDGE_MAX_AGE_MS) {
                    // the guess is old: the speed stays as it is until a fresh edge confirms it
                    refreshEdge();
                    rate = playbackRate;
                } else {
                    rate = CATCH_UP_RATE;
                }
            }
        }
        if (rate != playbackRate) {
            playbackRate = rate;
            host.log("playback rate " + rate + ", latency " + latency + " ms, target " + targetLatencyMs() + " ms");
            host.setPlaybackRate(rate);
        }
    }

    float playbackRate() {
        return playbackRate;
    }

    public void rejoined() {
        if (state != STATE_REJOINING) {
            return;
        }
        final long tookMs = host.nowMs() - rejoinStartedAtMs;
        host.log("rejoined after " + tookMs + " ms");
        if (tookMs > WINDOW_MS) {
            resync();
            return;
        }
        state = STATE_RUNNING;
        nextFetchMs = bufferEndMs();
        pump();
    }

    // endregion

    // region Live edge and start

    private void requestEdge() {
        state = STATE_WAITING_EDGE;
        final int requestGeneration = generation;
        host.requestLiveEdge(edgeMs -> host.schedule(0, () -> {
            if (requestGeneration != generation || state != STATE_WAITING_EDGE) {
                return;
            }
            onLiveEdge(edgeMs);
        }));
    }

    /** A new edge for the latency only: what is fetched and where the player is stay as they are. */
    private void refreshEdge() {
        if (edgeRefreshInFlight) {
            return;
        }
        edgeRefreshInFlight = true;
        final int requestGeneration = generation;
        host.requestLiveEdge(edgeMs -> host.schedule(0, () -> {
            if (requestGeneration != generation) {
                return;
            }
            edgeRefreshInFlight = false;
            if (state == STATE_RUNNING && edgeMs > 0) {
                liveEdgeMs = edgeMs;
                liveEdgeAtMs = host.nowMs();
                updatePlaybackRate();
            }
        }));
    }

    private void retryEdgeLater() {
        cancel(edgeRetry);
        edgeRetry = host.schedule(EDGE_RETRY_MS, () -> {
            edgeRetry = null;
            if (state == STATE_WAITING_EDGE) {
                requestEdge();
            }
        });
    }

    private void onLiveEdge(long edgeMs) {
        if (edgeMs <= 0) {
            retryEdgeLater();
            return;
        }
        liveEdgeMs = edgeMs;
        liveEdgeAtMs = host.nowMs();
        final long position = liveSyncPosition(edgeMs);
        if (position <= 0) {
            // the broadcast has not begun
            retryEdgeLater();
            return;
        }
        final long segmentStart = floorToPart(position);
        state = STATE_RUNNING;
        if (deliveredEndMs < 0) {
            host.log("edge " + edgeMs + ", starting at " + position);
            startAt(position);
        } else if (!listener && edgeMs < deliveredEndMs - WINDOW_MS) {
            // not from the guide: the edge is further behind what was played than the server keeps,
            // so the stream's timeline began again (the stream was restarted); its parts after the
            // old buffer will never come, the player starts over on the new one
            host.log("edge " + edgeMs + " behind the buffer at " + deliveredEndMs + ": a new timeline, starting at " + position);
            dropUndelivered();
            startAt(position);
        } else if (position <= deliveredEndMs) {
            // at or behind what the player was given: continue after it, never seek back
            nextFetchMs = Math.max(nextFetchMs, bufferEndMs());
            host.log("edge " + edgeMs + ", anchor " + position + " inside the buffer, continuing at " + nextFetchMs);
        } else {
            // past the buffer: a jump, taken once the start buffer is loaded there
            host.log("edge " + edgeMs + ", jumping to " + position);
            dropUndelivered();
            startAt(position);
        }
        pump();
    }

    private void startAt(long position) {
        pendingStartMs = position;
        nextFetchMs = floorToPart(position);
    }

    /** hls.js liveSyncPosition: min(max(edge - window, edge - targetLatency), edge - one part). */
    long liveSyncPosition(long edgeMs) {
        final long targetLatency = targetLatencyMs();
        return Math.min(Math.max(edgeMs - WINDOW_MS, edgeMs - targetLatency), edgeMs - PART_MS);
    }

    private long edgeNowMs() {
        return liveEdgeMs + (host.nowMs() - liveEdgeAtMs);
    }

    private static long floorToPart(long ms) {
        return Math.floorDiv(ms, PART_MS) * PART_MS;
    }

    // endregion

    // region Fetching

    private long playheadMs() {
        if (listener) {
            return listenerPositionMs();
        }
        if (pendingStartMs >= 0) {
            return pendingStartMs;
        }
        return playerPositionMs >= 0 ? playerPositionMs : Math.max(deliveredEndMs, 0);
    }

    /** Loaded and loading ahead of the playhead, for how far ahead to fetch. */
    private long aheadOfPlayheadMs() {
        if (listener && pendingStartMs < 0 && deliveredEndMs >= 0) {
            // a resync's gap is not buffer: count what was delivered, then what is loading
            return listenerAheadMs() + (nextFetchMs - deliveredEndMs);
        }
        return nextFetchMs - playheadMs();
    }

    private int incompleteCount() {
        int count = 0;
        for (Load load : loads.values()) {
            if (!load.isComplete()) {
                count++;
            }
        }
        return count;
    }

    private void pump() {
        if (state != STATE_RUNNING) {
            return;
        }
        cancel(wakeTimer);
        wakeTimer = null;
        while (incompleteCount() < MAX_LOADING_SEGMENTS && aheadOfPlayheadMs() < MAX_BUFFER_MS) {
            final long edge = edgeNowMs();
            final long end = nextFetchMs + PART_MS;
            if (end > edge) {
                wakeTimer = host.schedule(end - edge, () -> {
                    wakeTimer = null;
                    pump();
                });
                return;
            }
            final Load load = new Load(nextFetchMs);
            loads.put(load.timestampMs, load);
            nextFetchMs += PART_MS;
            load.quality = listener ? 0 : chooseQuality();
            load.segmentStartMs = host.nowMs();
            load.segmentStartedOnIdleLink = inFlightCount == 0;
            issue(load);
            if (listener) {
                planVideo(load, latestVideoChannels);
            }
        }
    }

    private void issue(Load load) {
        load.retry = null;
        load.requestStartMs = host.nowMs();
        load.startedOnIdleLink = inFlightCount == 0;
        inFlightCount++;
        final int requestGeneration = generation;
        final int issueId = ++load.issueId;
        // listener audio parts have no channel; a stream is channel 1
        final PartRequest request = listener ? new PartRequest(load.timestampMs, 0, 0) : new PartRequest(load.timestampMs, 1, load.quality);
        // a placeholder until loadPart returns, so a synchronous answer finds the load in flight
        load.request = () -> {};
        final Cancellable handle = host.loadPart(request, answer -> host.schedule(0, () -> {
            if (requestGeneration != generation || load.issueId != issueId || loads.get(load.timestampMs) != load || !load.isInFlight()) {
                return;
            }
            onAnswer(load, answer);
        }));
        if (handle != null && load.issueId == issueId && load.isInFlight()) {
            load.request = handle;
        }
    }

    private void onAnswer(Load load, PartAnswer answer) {
        final long now = host.nowMs();
        load.request = null;
        inFlightCount--;
        switch (answer.type) {
            case PartAnswer.DATA: {
                load.data = answer.data;
                load.length = answer.length;
                load.durationMs = answer.durationMs;
                if (listener) {
                    load.segmentBytes += answer.length;
                    if (answer.videoChannels != null) {
                        latestVideoChannels = answer.videoChannels;
                        // the segment's own map corrects it: wrong channels again, missing endpoints added
                        planVideo(load, answer.videoChannels);
                    }
                    completeIfLoaded(load, now);
                    break;
                }
                sampleBandwidth(load, now, answer.length);
                recordBitrate(load.quality, answer.length);
                lastLoadCompletedAtMs = now;
                lastLoadedQuality = load.quality;
                deliverReady();
                pump();
                break;
            }
            case PartAnswer.NOT_READY: {
                sampleTTFBIfAlone(load, now);
                load.retry = host.schedule(NOT_READY_RETRY_MS, () -> {
                    if (loads.get(load.timestampMs) == load && !load.isLoaded() && state == STATE_RUNNING) {
                        issue(load);
                    }
                });
                break;
            }
            case PartAnswer.RESYNC: {
                sampleTTFBIfAlone(load, now);
                host.log("resync at " + load.timestampMs);
                if (listener) {
                    resyncListener(answer.responseTimestampMs);
                } else {
                    resync();
                }
                break;
            }
            case PartAnswer.REJOIN: {
                host.log("rejoin needed at " + load.timestampMs);
                cancelLoads(false);
                state = STATE_REJOINING;
                rejoinStartedAtMs = now;
                host.requestRejoin();
                break;
            }
        }
    }

    private void resync() {
        // ask for the edge again and request nothing until it answers; the buffer plays on
        cancelLoads(false);
        cancel(wakeTimer);
        wakeTimer = null;
        requestEdge();
    }

    /** Cancels in-flight loads and pending retries; keeps what has loaded unless dropAll. */
    private void cancelLoads(boolean dropAll) {
        final Iterator<Map.Entry<Long, Load>> iterator = loads.entrySet().iterator();
        while (iterator.hasNext()) {
            final Load load = iterator.next().getValue();
            if (load.isInFlight()) {
                load.request.cancel();
                load.request = null;
                load.issueId++;
                inFlightCount--;
            }
            cancel(load.retry);
            load.retry = null;
            for (VideoLoad v : load.video.values()) {
                cancelVideo(v);
            }
            if (dropAll || !load.isComplete()) {
                iterator.remove();
            }
        }
        nextFetchMs = bufferEndMs();
    }

    private void dropUndelivered() {
        cancelLoads(true);
        cancelRefetches();
        holdingForStall = false;
    }

    /** End of what is loaded contiguously from the player's buffer end (or the pending start). */
    private long bufferEndMs() {
        long end = pendingStartMs >= 0 ? floorToPart(pendingStartMs) : Math.max(deliveredEndMs, 0);
        while (true) {
            final Load load = loads.get(end);
            if (load == null || !load.isComplete()) {
                break;
            }
            end += PART_MS;
        }
        if (pendingStartMs < 0 && deliveredEndMs < 0) {
            return 0;
        }
        return end;
    }

    // endregion

    // region Delivery

    private void deliverReady() {
        if (listener) {
            deliverListener();
            return;
        }
        if (pendingStartMs >= 0) {
            if (bufferEndMs() - pendingStartMs < START_BUFFER_MS) {
                return;
            }
            final long position = pendingStartMs;
            pendingStartMs = -1;
            holdingForStall = false;
            host.log("player starts at " + position);
            awaitingPlayback = true;
            host.setUnifiedPosition(position);
            deliveredEndMs = floorToPart(position);
            handOver();
            return;
        }
        if (deliveredEndMs < 0) {
            return;
        }
        if (holdingForStall) {
            final long position = playerPositionMs >= 0 ? playerPositionMs : deliveredEndMs;
            if (bufferEndMs() - position < RESUME_BUFFER_MS) {
                return;
            }
            host.log("resume buffer loaded ahead of " + position);
            holdingForStall = false;
            awaitingPlayback = true;
        }
        handOver();
    }

    private void handOver() {
        while (true) {
            final Load load = loads.get(deliveredEndMs);
            if (load == null || !load.isLoaded()) {
                break;
            }
            loads.remove(deliveredEndMs);
            deliveredEndMs += PART_MS;
            host.deliver(new Segment(load.timestampMs, load.quality, load.data, load.length, load.durationMs));
        }
    }

    // endregion

    // region Quality

    private EwmaBandwidthEstimator estimator() {
        return estimators[networkClass];
    }

    /**
     * The estimate the level choice and the abandon rule may use: one with enough
     * samples, or the one an abandon reset to the lower level's bitrate (hls.js goes on
     * with that default). Before either, every channel takes its ceiling.
     */
    private boolean hasEstimate(EwmaBandwidthEstimator estimator) {
        return estimator != null && (estimator.canEstimate() || estimateReset[networkClass]);
    }

    private EwmaBandwidthEstimator estimatorOrCreate() {
        EwmaBandwidthEstimator estimator = estimators[networkClass];
        if (estimator == null) {
            estimator = estimators[networkClass] = new EwmaBandwidthEstimator(EwmaBandwidthEstimator.DEFAULT_ESTIMATE_BPS);
        }
        return estimator;
    }

    long levelBitrate(int quality) {
        final int count = bitrateHistoryCount[quality];
        if (count == 0) {
            return SEED_BITRATES[quality];
        }
        long sum = 0;
        for (int i = 0; i < count; i++) {
            sum += bitrateHistory[quality][i];
        }
        return sum / count;
    }

    private void recordBitrate(int quality, int bytes) {
        bitrateHistory[quality][bitrateHistoryNext[quality]] = bytes * 8L * 1000 / PART_MS;
        bitrateHistoryNext[quality] = (bitrateHistoryNext[quality] + 1) % BITRATE_HISTORY;
        bitrateHistoryCount[quality] = Math.min(bitrateHistoryCount[quality] + 1, BITRATE_HISTORY);
    }

    private double bufferStarvationSec() {
        if (pendingStartMs >= 0 || deliveredEndMs < 0) {
            return 0;
        }
        if (listener) {
            return listenerAheadMs() / 1000.0;
        }
        final long position = playerPositionMs >= 0 ? playerPositionMs : deliveredEndMs;
        return Math.max(0, bufferEndMs() - position) / 1000.0;
    }

    /**
     * hls.js level choice (nextAutoLevel through getNextABRAutoLevel and
     * findBestLevel) for the stream's one channel between its floor and ceiling.
     */
    int chooseQuality() {
        final EwmaBandwidthEstimator estimator = estimator();
        if (!hasEstimate(estimator)) {
            return maxQuality;
        }
        final double bandwidth = estimator.getEstimate();
        final double ttfbSec = estimator.getEstimateTTFB() / 1000.0;
        final double buffer = bufferStarvationSec();
        for (int pass = 0; pass < 2; pass++) {
            final double budget = pass == 0 ? buffer : buffer + 1;
            for (int quality = maxQuality; quality >= minQuality; quality--) {
                if (fits(quality, bandwidth, ttfbSec, budget)) {
                    return quality;
                }
            }
        }
        // nothing fits: the floor if it is cheaper than the current choice
        final int current = lastLoadedQuality >= 0 ? Math.min(lastLoadedQuality, maxQuality) : maxQuality;
        return levelBitrate(minQuality) < levelBitrate(current) ? minQuality : current;
    }

    private boolean fits(int quality, double bandwidth, double ttfbSec, double budgetSec) {
        final long bitrate = levelBitrate(quality);
        final boolean upSwitch = lastLoadedQuality >= 0 && quality > lastLoadedQuality;
        final double factor = upSwitch ? BW_UP_FACTOR : BW_FACTOR;
        if (bitrate > factor * bandwidth) {
            return false;
        }
        final double fetchSec = ttfbSec + bitrate * (PART_MS / 1000.0) / bandwidth;
        return fetchSec <= budgetSec;
    }

    /**
     * One sample per segment: its bytes over the time the link was busy with it,
     * minus the TTFB estimate when it started on an idle link, floored at 50 ms.
     */
    private void sampleBandwidth(Load load, long now, int bytes) {
        final EwmaBandwidthEstimator estimator = estimatorOrCreate();
        final long busyStart = Math.max(load.requestStartMs, lastLoadCompletedAtMs);
        double durationMs = now - busyStart;
        if (load.startedOnIdleLink) {
            durationMs -= estimator.getEstimateTTFB();
        }
        estimator.sample(durationMs, bytes);
    }

    /** Not-ready and error answers with nothing else in flight measure the round trip. */
    private void sampleTTFBIfAlone(Load load, long now) {
        sampleTTFBIfAlone(load.startedOnIdleLink, load.requestStartMs, now);
    }

    private void sampleTTFBIfAlone(boolean startedOnIdleLink, long requestStartMs, long now) {
        if (startedOnIdleLink && inFlightCount == 0) {
            estimatorOrCreate().sampleTTFB(now - requestStartMs);
        }
    }

    double ttfbEstimateMs() {
        return estimatorOrCreate().getEstimateTTFB();
    }

    // endregion

    // region Abandon

    private void scheduleAbandonCheck() {
        cancel(abandonTimer);
        abandonTimer = host.schedule(ABANDON_CHECK_MS, () -> {
            abandonTimer = null;
            if (state == STATE_STOPPED) {
                return;
            }
            abandonRulesCheck();
            scheduleAbandonCheck();
        });
    }

    /**
     * hls.js _abandonRulesCheck on whole-response loads (no byte progress): judged
     * on time alone, watching each part from when the previous segment finished
     * loading. Never before the first play, never without an estimate, never below
     * the floor.
     */
    private void abandonRulesCheck() {
        if (state != STATE_RUNNING || !hasPlayed) {
            return;
        }
        final EwmaBandwidthEstimator estimator = estimator();
        if (!hasEstimate(estimator)) {
            return;
        }
        final long now = host.nowMs();
        if (!listener) {
            final ArrayList<Load> candidates = new ArrayList<>();
            for (Load load : loads.values()) {
                if (load.isInFlight() && load.quality > minQuality) {
                    candidates.add(load);
                }
            }
            for (Load load : candidates) {
                final int nextQuality = abandonTarget(estimator, now, load.requestStartMs, load.quality, minQuality, load.timestampMs);
                if (nextQuality < 0) {
                    continue;
                }
                load.request.cancel();
                load.request = null;
                inFlightCount--;
                load.quality = nextQuality;
                issue(load);
            }
            return;
        }
        // listener: video parts only, never audio
        final ArrayList<Load> segments = new ArrayList<>(loads.values());
        for (Load load : segments) {
            final ArrayList<VideoLoad> candidates = new ArrayList<>();
            for (VideoLoad v : load.video.values()) {
                final VideoChannelRequest request = findRequest(v.endpointId);
                if (v.isInFlight() && request != null && v.quality > request.minQuality) {
                    candidates.add(v);
                }
            }
            for (VideoLoad v : candidates) {
                final VideoChannelRequest request = findRequest(v.endpointId);
                final int nextQuality = abandonTarget(estimator(), now, v.requestStartMs, v.quality, request.minQuality, load.timestampMs);
                if (nextQuality < 0) {
                    continue;
                }
                cancelVideo(v);
                v.quality = nextQuality;
                issueVideo(load, v);
            }
        }
    }

    /**
     * hls.js _abandonRulesCheck for one in-flight part on time alone (whole-response
     * loads have no byte progress), watched from when the previous segment finished
     * loading. Returns the lower quality to fetch it at instead, or -1 to keep it.
     */
    private int abandonTarget(EwmaBandwidthEstimator estimator, long now, long requestStartMs, int quality, int floor, long timestampMs) {
        final double durationSec = PART_MS / 1000.0;
        final double ttfbEstimate = estimator.getEstimateTTFB();
        final long watchStart = Math.max(requestStartMs, lastLoadCompletedAtMs);
        final double timeLoading = now - watchStart;
        if (timeLoading <= Math.max(ttfbEstimate, 1000 * durationSec / 2)) {
            return -1;
        }
        final double starvation = bufferStarvationSec();
        final double bandwidth = estimator.getEstimate();
        final double ttfbSec = ttfbEstimate / 1000.0;
        final double fragLoadedDelay = durationSec * levelBitrate(quality) / bandwidth + ttfbSec;
        if (fragLoadedDelay <= starvation) {
            return -1;
        }
        int nextQuality = quality;
        double nextDelay = Double.POSITIVE_INFINITY;
        for (int q = quality - 1; q >= floor; q--) {
            nextQuality = q;
            nextDelay = ttfbSec + durationSec * levelBitrate(q) / bandwidth;
            if (nextDelay < Math.min(starvation, durationSec + ttfbSec)) {
                break;
            }
        }
        if (nextQuality == quality || nextDelay >= fragLoadedDelay || nextDelay > durationSec * 10) {
            return -1;
        }
        // hls.js samples timeLoading as a TTFB here, among a TTFB sample per fragment; ours come
        // only from lone not-ready answers, so it would stay, and loads on an idle link have the
        // TTFB taken off their time: a link would read several times faster than it is
        final long nextBitrate = levelBitrate(nextQuality);
        if (estimator.getEstimate() * BW_UP_FACTOR > nextBitrate) {
            estimators[networkClass] = new EwmaBandwidthEstimator(nextBitrate);
            estimateReset[networkClass] = true;
        }
        host.log("abandon " + timestampMs + " q" + quality + " -> q" + nextQuality
            + ", loading " + (long) timeLoading + " ms, buffer " + String.format("%.2f", starvation) + " s");
        return nextQuality;
    }

    // endregion

    // region Listener video

    /**
     * Video parts of a listener segment for the requested endpoints, by the given
     * map. Start never waits for video: without a map there is no video yet.
     */
    private void planVideo(Load load, Map<String, Integer> channels) {
        if (channels == null || videoRequests.isEmpty()) {
            return;
        }
        final int[] qualities = chooseVideoQualities();
        for (int i = 0; i < videoRequests.size(); i++) {
            final VideoChannelRequest request = videoRequests.get(i);
            final Integer channel = channels.get(request.endpointId);
            VideoLoad v = load.video.get(request.endpointId);
            if (channel == null) {
                if (v != null) {
                    cancelVideo(v);
                    load.video.remove(request.endpointId);
                }
                continue;
            }
            if (v == null) {
                v = new VideoLoad(request.endpointId, channel, qualities[i]);
                load.video.put(request.endpointId, v);
                issueVideo(load, v);
            } else if (v.channel != channel) {
                cancelVideo(v);
                v.channel = channel;
                v.data = null;
                issueVideo(load, v);
            }
        }
    }

    private void issueVideo(Load load, VideoLoad v) {
        v.retry = null;
        v.requestStartMs = host.nowMs();
        v.startedOnIdleLink = inFlightCount == 0;
        inFlightCount++;
        final int requestGeneration = generation;
        final int issueId = ++v.issueId;
        v.request = () -> {};
        final Cancellable handle = host.loadPart(new PartRequest(load.timestampMs, v.channel, v.quality), answer -> host.schedule(0, () -> {
            if (requestGeneration != generation || v.issueId != issueId || loads.get(load.timestampMs) != load || load.video.get(v.endpointId) != v || !v.isInFlight()) {
                return;
            }
            onVideoAnswer(load, v, answer);
        }));
        if (handle != null && v.issueId == issueId && v.isInFlight()) {
            v.request = handle;
        }
    }

    private void cancelVideo(VideoLoad v) {
        if (v.isInFlight()) {
            v.request.cancel();
            v.request = null;
            inFlightCount--;
        }
        v.issueId++;
        cancel(v.retry);
        v.retry = null;
    }

    private void onVideoAnswer(Load load, VideoLoad v, PartAnswer answer) {
        final long now = host.nowMs();
        v.request = null;
        inFlightCount--;
        switch (answer.type) {
            case PartAnswer.DATA: {
                v.data = answer.data;
                v.length = answer.length;
                load.segmentBytes += answer.length;
                recordBitrate(v.quality, answer.length);
                lastVideoQuality.put(v.endpointId, v.quality);
                completeIfLoaded(load, now);
                break;
            }
            case PartAnswer.NOT_READY: {
                sampleTTFBIfAlone(v.startedOnIdleLink, v.requestStartMs, now);
                v.retry = host.schedule(NOT_READY_RETRY_MS, () -> {
                    if (loads.get(load.timestampMs) == load && load.video.get(v.endpointId) == v && v.data == null && state == STATE_RUNNING) {
                        issueVideo(load, v);
                    }
                });
                break;
            }
            case PartAnswer.RESYNC: {
                host.log("resync at video " + load.timestampMs + " ch " + v.channel);
                resyncListener(answer.responseTimestampMs);
                break;
            }
            case PartAnswer.REJOIN: {
                host.log("rejoin needed at video " + load.timestampMs);
                cancelLoads(false);
                state = STATE_REJOINING;
                rejoinStartedAtMs = now;
                host.requestRejoin();
                break;
            }
        }
    }

    private final class Refetch {
        final Segment segment;
        final String endpointId;
        final int channel;
        final int quality;
        Cancellable request;
        Cancellable retry;
        int issueId;
        long requestStartMs;
        boolean startedOnIdleLink;

        Refetch(Segment segment, String endpointId, int channel, int quality) {
            this.segment = segment;
            this.endpointId = endpointId;
            this.channel = channel;
            this.quality = quality;
        }
    }

    private final ArrayList<Refetch> refetches = new ArrayList<>();

    /**
     * A raised ceiling (a tile enlarged) re-fetches the endpoint's buffered parts
     * after the playing segment at the new choice, each by that segment's own
     * channel id, and re-delivers those segments. A lowered ceiling keeps what is
     * buffered.
     */
    private void refetchRaised(String endpointId) {
        final int index = videoRequests.indexOf(findRequest(endpointId));
        if (index < 0) {
            return;
        }
        final int quality = chooseVideoQualities()[index];
        final ArrayList<Segment> buffered = new ArrayList<>();
        if (lastPlay != null && lastPlay.startMs > host.nowMs()) {
            buffered.add(lastPlay.segment);
        }
        buffered.addAll(unplayed);
        for (Segment segment : buffered) {
            for (VideoPart part : segment.videoParts) {
                if (part.endpointId.equals(endpointId) && part.quality < quality) {
                    final Refetch refetch = new Refetch(segment, endpointId, part.channel, quality);
                    refetches.add(refetch);
                    issueRefetch(refetch);
                }
            }
        }
        host.log("ceiling raised for " + endpointId + ": re-fetching " + refetches.size() + " parts at q" + quality);
    }

    private void issueRefetch(Refetch refetch) {
        refetch.retry = null;
        refetch.requestStartMs = host.nowMs();
        refetch.startedOnIdleLink = inFlightCount == 0;
        inFlightCount++;
        final int requestGeneration = generation;
        final int issueId = ++refetch.issueId;
        refetch.request = () -> {};
        final Cancellable handle = host.loadPart(new PartRequest(refetch.segment.timestampMs, refetch.channel, refetch.quality), answer -> host.schedule(0, () -> {
            if (requestGeneration != generation || refetch.issueId != issueId || refetch.request == null || !refetches.contains(refetch)) {
                return;
            }
            refetch.request = null;
            inFlightCount--;
            if (answer.type == PartAnswer.NOT_READY) {
                sampleTTFBIfAlone(refetch.startedOnIdleLink, refetch.requestStartMs, host.nowMs());
                refetch.retry = host.schedule(NOT_READY_RETRY_MS, () -> {
                    if (refetches.contains(refetch)) {
                        issueRefetch(refetch);
                    }
                });
                return;
            }
            refetches.remove(refetch);
            if (answer.type != PartAnswer.DATA) {
                return;
            }
            recordBitrate(refetch.quality, answer.length);
            final VideoPart part = new VideoPart(refetch.endpointId, refetch.channel, refetch.quality, answer.data, answer.length);
            final ArrayList<VideoPart> parts = refetch.segment.videoParts;
            for (int i = 0; i < parts.size(); i++) {
                if (parts.get(i).endpointId.equals(refetch.endpointId)) {
                    parts.set(i, part);
                }
            }
            // a segment delivered again replaces the earlier delivery, even after its play went out
            final Segment again = new Segment(refetch.segment.timestampMs, 0, null, 0, refetch.segment.durationMs);
            again.videoParts.add(part);
            host.deliver(again);
        }));
        if (handle != null && refetch.issueId == issueId && refetch.request != null) {
            refetch.request = handle;
        }
    }

    private void cancelRefetch(Refetch refetch) {
        if (refetch.request != null) {
            refetch.request.cancel();
            refetch.request = null;
            inFlightCount--;
        }
        refetch.issueId++;
        cancel(refetch.retry);
        refetch.retry = null;
    }

    private void cancelRefetches() {
        for (Refetch refetch : refetches) {
            cancelRefetch(refetch);
        }
        refetches.clear();
    }

    /** One bandwidth sample per segment, once all its parts have loaded. */
    private void completeIfLoaded(Load load, long now) {
        if (!load.isComplete()) {
            return;
        }
        if (load.video.isEmpty() && load.durationMs == 0) {
            // a part with nobody speaking and no video is a few hundred bytes:
            // nothing to measure a link by
            lastLoadCompletedAtMs = now;
            deliverReady();
            pump();
            return;
        }
        final EwmaBandwidthEstimator estimator = estimatorOrCreate();
        // the link was busy with the segment from the first of its answered requests:
        // not-ready retries before them are waiting, not loading
        long firstStart = load.requestStartMs;
        boolean startedOnIdleLink = load.startedOnIdleLink;
        for (VideoLoad v : load.video.values()) {
            if (v.requestStartMs < firstStart) {
                firstStart = v.requestStartMs;
                startedOnIdleLink = v.startedOnIdleLink;
            }
        }
        final long busyStart = Math.max(firstStart, lastLoadCompletedAtMs);
        double durationMs = now - busyStart;
        if (startedOnIdleLink) {
            durationMs -= estimator.getEstimateTTFB();
        }
        estimator.sample(durationMs, load.segmentBytes);
        lastLoadCompletedAtMs = now;
        deliverReady();
        pump();
    }

    /**
     * hls.js level choice extended to a segment of several channels: every channel
     * starts at its ceiling; while the segment's bitrate (audio plus every channel)
     * exceeds the estimate's share, or its fetch time the buffer (then the buffer
     * plus one second), the first channel still above its floor steps down, smallest
     * tiles first and the focused tile last. Nothing fits: the floors, if cheaper.
     */
    int[] chooseVideoQualities() {
        final int count = videoRequests.size();
        final int[] result = new int[count];
        for (int i = 0; i < count; i++) {
            result[i] = videoRequests.get(i).maxQuality;
        }
        final EwmaBandwidthEstimator estimator = estimator();
        if (!hasEstimate(estimator) || count == 0) {
            return result;
        }
        final Integer[] order = new Integer[count];
        for (int i = 0; i < count; i++) {
            order[i] = i;
        }
        java.util.Arrays.sort(order, (a, b) -> Integer.compare(videoRequests.get(a).maxQuality, videoRequests.get(b).maxQuality));
        final double bandwidth = estimator.getEstimate();
        final double ttfbSec = estimator.getEstimateTTFB() / 1000.0;
        final double buffer = (pendingStartMs >= 0 || deliveredEndMs < 0 ? 0 : listenerAheadMs()) / 1000.0;
        for (int pass = 0; pass < 2; pass++) {
            final double budget = pass == 0 ? buffer : buffer + 1;
            final int[] choice = result.clone();
            while (true) {
                if (segmentFits(choice, bandwidth, ttfbSec, budget)) {
                    return choice;
                }
                boolean stepped = false;
                for (int index : order) {
                    if (choice[index] > videoRequests.get(index).minQuality) {
                        choice[index]--;
                        stepped = true;
                        break;
                    }
                }
                if (!stepped) {
                    break;
                }
            }
        }
        final int[] floors = new int[count];
        long floorsBitrate = 0;
        long currentBitrate = 0;
        for (int i = 0; i < count; i++) {
            final VideoChannelRequest request = videoRequests.get(i);
            floors[i] = request.minQuality;
            floorsBitrate += levelBitrate(floors[i]);
            final Integer last = lastVideoQuality.get(request.endpointId);
            currentBitrate += levelBitrate(last != null ? last : request.maxQuality);
        }
        if (floorsBitrate < currentBitrate) {
            return floors;
        }
        for (int i = 0; i < count; i++) {
            final Integer last = lastVideoQuality.get(videoRequests.get(i).endpointId);
            result[i] = last != null ? last : videoRequests.get(i).maxQuality;
        }
        return result;
    }

    private boolean segmentFits(int[] qualities, double bandwidth, double ttfbSec, double budgetSec) {
        long bitrate = AUDIO_BITRATE;
        boolean upSwitch = false;
        for (int i = 0; i < qualities.length; i++) {
            bitrate += levelBitrate(qualities[i]);
            final Integer last = lastVideoQuality.get(videoRequests.get(i).endpointId);
            if (last != null && qualities[i] > last) {
                upSwitch = true;
            }
        }
        final double factor = upSwitch ? BW_UP_FACTOR : BW_FACTOR;
        if (bitrate > factor * bandwidth) {
            return false;
        }
        return ttfbSec + bitrate * (PART_MS / 1000.0) / bandwidth <= budgetSec;
    }

    // endregion

    // region Listener clock

    /**
     * Listener format: parts go to the client as soon as they load (it decodes
     * them ahead); plays are announced one segment ahead.
     */
    private void deliverListener() {
        if (pendingStartMs >= 0) {
            final long first = floorToPart(pendingStartMs);
            final Load load = loads.get(first);
            if (load == null || !load.isComplete()) {
                return;
            }
            listenerStartOffsetMs = (int) (pendingStartMs - first);
            deliveredEndMs = first;
            pendingStartMs = -1;
        }
        if (deliveredEndMs < 0) {
            return;
        }
        while (true) {
            final Load load = loads.get(deliveredEndMs);
            if (load == null || !load.isComplete()) {
                break;
            }
            loads.remove(deliveredEndMs);
            deliveredEndMs += PART_MS;
            // a segment with video lasts the part; without, it ends when its audio has played
            final int duration = load.video.isEmpty() ? load.durationMs : (int) PART_MS;
            final Segment segment = new Segment(load.timestampMs, 0, load.data, load.length, duration);
            for (VideoLoad v : load.video.values()) {
                segment.videoParts.add(new VideoPart(v.endpointId, v.channel, v.quality, v.data, v.length));
                final Integer delivered = deliveredVideoQuality.put(v.endpointId, v.quality);
                if (delivered == null || delivered != v.quality) {
                    host.log("video " + v.endpointId + " quality " + delivered + " -> " + v.quality + " at " + load.timestampMs);
                }
            }
            host.deliver(segment);
            unplayed.addLast(segment);
        }
        listenerTick();
    }

    /** Stream position of the playhead, for how far ahead to fetch. */
    private long listenerPositionMs() {
        if (pendingStartMs >= 0) {
            return pendingStartMs;
        }
        final long now = host.nowMs();
        if (lastPlay != null && listenerPlaying && lastPlay.startMs <= now) {
            return lastPlay.timestampMs + lastPlay.offsetMs + Math.min(now - lastPlay.startMs, PART_MS - lastPlay.offsetMs);
        }
        if (!unplayed.isEmpty()) {
            return unplayed.peekFirst().timestampMs;
        }
        return Math.max(deliveredEndMs, 0);
    }

    /** The delivered segments not yet announced (a resync's gap between them is not counted). */
    private long unplayedBufferMs() {
        if (unplayed.isEmpty()) {
            return 0;
        }
        final int offset = lastPlay == null ? listenerStartOffsetMs : 0;
        return unplayed.size() * PART_MS - offset;
    }

    /**
     * Delivered audio ahead of the playhead: the rest of the playing segment, the one
     * announced after it and the ones not yet announced. lastPlay is usually the
     * announced one, which starts when the playing one ends.
     */
    private long listenerAheadMs() {
        long ahead = unplayedBufferMs();
        if (lastPlay != null && listenerPlaying) {
            ahead += Math.max(0, lastPlay.latestEndMs() - host.nowMs());
        }
        return ahead;
    }

    private void listenerTick() {
        if (state == STATE_STOPPED) {
            return;
        }
        cancel(listenerTimer);
        listenerTimer = null;
        final long now = host.nowMs();
        if (!listenerPlaying) {
            // the first play needs 1 s buffered from its offset; after a stall 2 s
            final long needed = lastPlay == null ? LISTENER_START_BUFFER_MS : RESUME_BUFFER_MS;
            if (unplayed.isEmpty() || unplayedBufferMs() < needed) {
                return;
            }
            final int offset = lastPlay == null ? listenerStartOffsetMs : 0;
            announce(unplayed.pollFirst(), now, offset);
            listenerPlaying = true;
            if (!hasPlayed) {
                hasPlayed = true;
                scheduleAbandonCheck();
            }
        }
        if (lastPlay.startMs > now) {
            // the next segment is queued behind the playing one; the following waits for its start
            listenerTimer = host.schedule(lastPlay.startMs - now, () -> {
                listenerTimer = null;
                listenerTick();
            });
            return;
        }
        final long latestEnd = lastPlay.latestEndMs();
        if (!unplayed.isEmpty()) {
            // each segment starts where the previous one ended: when its audio has
            // played (parts carry a few ms over the second; it ends at the latest
            // one part in), or as soon as the next one is ready if that is later.
            // A part with less audio than that (0 ms when nobody speaks) ends early
            // only while the start buffer stays loaded past the next one: silence
            // takes back latency but never drains the buffer into a stall
            long end = Math.min(lastPlay.audioEndMs(), latestEnd);
            if (end < latestEnd && (unplayed.size() - 1) * PART_MS < LISTENER_START_BUFFER_MS) {
                end = latestEnd;
            }
            final long start = Math.max(end, now);
            if (start <= latestEnd) {
                announce(unplayed.pollFirst(), start, 0);
                listenerTimer = host.schedule(start - now, () -> {
                    listenerTimer = null;
                    listenerTick();
                });
                return;
            }
        }
        if (now >= latestEnd) {
            // an underrun is a stall: playback resumes when the resume buffer is loaded
            listenerPlaying = false;
            stallCount++;
            host.log("stall after " + lastPlay.timestampMs + ", buffered to " + deliveredEndMs);
            listenerTick();
            return;
        }
        listenerTimer = host.schedule(latestEnd - now, () -> {
            listenerTimer = null;
            listenerTick();
        });
    }

    private void announce(Segment segment, long startMs, int offsetMs) {
        lastPlay = new Play(segment, startMs, offsetMs);
        host.play(segment.timestampMs, startMs, offsetMs);
    }

    /**
     * Listener resync: re-anchor at the answer's server time; fetching continues at
     * max(new anchor, end of the delivered buffer), so the buffer keeps playing.
     */
    private void resyncListener(long responseTimestampMs) {
        cancelLoads(false);
        cancel(wakeTimer);
        wakeTimer = null;
        if (responseTimestampMs <= 0) {
            requestEdge();
            return;
        }
        liveEdgeMs = responseTimestampMs;
        liveEdgeAtMs = host.nowMs();
        final long anchor = liveSyncPosition(responseTimestampMs);
        if (deliveredEndMs < 0) {
            startAt(anchor);
        } else {
            final long anchorPart = floorToPart(anchor);
            final long bufferEnd = bufferEndMs();
            if (anchorPart > bufferEnd) {
                // a gap: the next segment plays after the buffered ones
                dropUndelivered();
                deliveredEndMs = anchorPart;
                nextFetchMs = anchorPart;
            } else {
                nextFetchMs = bufferEnd;
            }
        }
        host.log("listener resync at server time " + responseTimestampMs + ", fetching from " + nextFetchMs);
        pump();
    }

    // endregion

    private static void cancel(Cancellable cancellable) {
        if (cancellable != null) {
            cancellable.cancel();
        }
    }

    // Test access.
    int getStallCount() {
        return stallCount;
    }
}
