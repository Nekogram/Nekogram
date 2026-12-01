package org.telegram.messenger.broadcast;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The tgcalls broadcast testbench (tools/cli, "The broadcast testbench") for the app's BroadcastController, on a
 * virtual clock. The emulated server is go_sfu's broadcast_server.go: 1 s parts available 300 ms after they end,
 * a 30 s window, its link profiles (a response starts one round trip after the request, or when the link is free,
 * and takes the profile's bandwidth) and scripted events; video and unified parts are its fixtures' sizes in its
 * slice order. The players are models: the listener plays what the controller announces as the audio core does
 * (the latest play whose host time was reached, its audio for the part's duration), the stream player as
 * RtmpStreamPlayer's ExoPlayer (starts and resumes with 200 ms loaded, stops when it runs out). Reports are schema 1,
 * as the old engine's were recorded, for broadcast_report.py compare. No speakers: tones, levels and the handoff are
 * not measured (the device tests and the coordinator's host test cover them).
 *
 *   java ... BroadcastTestbench <go_sfu testdata/broadcast dir> <out dir> [repetitions] [scenario,...]
 */
public final class BroadcastTestbench {

    static final long PART_MS = 1000;
    static final long AVAILABILITY_DELAY_MS = 300;
    static final long RETAIN_MS = 30_000;
    static final int ERROR_RESPONSE_BYTES = 100;
    static final long NOT_READY_BURST_MS = 2000;
    // a listener-audio part of the recorded runs: 3 speakers, ~12.8 KB a second (server.bytes.audio / success)
    static final int AUDIO_PART_BYTES = 12_800;
    static final int AUDIO_PART_DURATION_MS = 1006;
    static final String EVENTS = "notready-burst@8,resync@14,join-missing@18";
    static final int[] WIDTHS = {320, 640, 1280};
    static final double FRAME_MS = 1000.0 / 30.0;
    static final boolean LOG = System.getenv("BROADCAST_TESTBENCH_LOG") != null;

    // region Clock

    static final class Task implements Comparable<Task> {
        final long time;
        final long seq;
        final Runnable action;
        boolean cancelled;

        Task(long time, long seq, Runnable action) {
            this.time = time;
            this.seq = seq;
            this.action = action;
        }

        @Override
        public int compareTo(Task other) {
            return time != other.time ? Long.compare(time, other.time) : Long.compare(seq, other.seq);
        }
    }

    static final class Clock {
        long now;
        long seq;
        final PriorityQueue<Task> tasks = new PriorityQueue<>();

        Task post(long delay, Runnable action) {
            final Task task = new Task(now + Math.max(0, delay), seq++, action);
            tasks.add(task);
            return task;
        }

        void runUntil(long time) {
            while (!tasks.isEmpty() && tasks.peek().time <= time) {
                final Task task = tasks.poll();
                now = task.time;
                if (!task.cancelled) {
                    task.action.run();
                }
            }
            now = time;
        }
    }

    // endregion

    // region Server (go_sfu broadcast_server.go)

    static final class Profile {
        final long[] stepStartsMs;
        final double[] stepBps;
        final long roundTripMs;

        Profile(long[] stepStartsMs, double[] stepBps, long roundTripMs) {
            this.stepStartsMs = stepStartsMs;
            this.stepBps = stepBps;
            this.roundTripMs = roundTripMs;
        }

        static Profile named(String name) {
            switch (name) {
                case "wifi": return new Profile(new long[]{0}, new double[]{50e6}, 20);
                case "lte": return new Profile(new long[]{0}, new double[]{10e6}, 60);
                case "poor-lte": return new Profile(new long[]{0}, new double[]{3e6}, 150);
                case "3g": return new Profile(new long[]{0}, new double[]{1.5e6}, 300);
                case "step-down": return new Profile(new long[]{0, 30_000, 60_000}, new double[]{10e6, 1e6, 10e6}, 80);
            }
            throw new IllegalArgumentException(name);
        }

        double bpsAt(long elapsedMs) {
            double result = stepBps[0];
            for (int i = 0; i < stepStartsMs.length; i++) {
                if (stepStartsMs[i] <= elapsedMs) {
                    result = stepBps[i];
                }
            }
            return result;
        }
    }

    static final int STATUS_SUCCESS = 0, STATUS_NOT_READY = 1, STATUS_RESYNC = 2, STATUS_JOIN_MISSING = 3;

    static final class Fixtures {
        // [kind 0 video / 1 unified][quality][slice] -> bytes
        final int[][][] sizes = new int[2][3][10];

        Fixtures(File dir) {
            for (int q = 0; q < 3; q++) {
                for (int s = 0; s < 10; s++) {
                    sizes[0][q][s] = (int) new File(dir, String.format(Locale.US, "video_q%d_%02d.mp4", q, s)).length();
                    sizes[1][q][s] = (int) new File(dir, String.format(Locale.US, "unified_q%d_%02d.mp4", q, s)).length();
                    if (sizes[0][q][s] == 0 || sizes[1][q][s] == 0) {
                        throw new IllegalStateException("missing fixture q" + q + " slice " + s + " in " + dir);
                    }
                }
            }
        }

        // broadcast_fixtures.go: the slice order whose three consecutive parts locate a part modulo 162 s
        static final int[] SLICE_ORDER = sliceOrder();

        static int[] sliceOrder() {
            final List<Integer> differences = deBruijn(9, 2);
            final int[] order = new int[162];
            for (int n = 1; n < order.length; n++) {
                order[n] = (order[n - 1] + 1 + differences.get(n % 81)) % 10;
            }
            return order;
        }

        static List<Integer> deBruijn(int k, int n) {
            final int[] a = new int[k * n + 1];
            final List<Integer> sequence = new ArrayList<>();
            step(1, 1, k, n, a, sequence);
            return sequence;
        }

        static void step(int t, int p, int k, int n, int[] a, List<Integer> sequence) {
            if (t > n) {
                if (n % p == 0) {
                    for (int i = 1; i <= p; i++) {
                        sequence.add(a[i]);
                    }
                }
                return;
            }
            a[t] = a[t - p];
            step(t + 1, p, k, n, a, sequence);
            for (int j = a[t - p] + 1; j < k; j++) {
                a[t] = j;
                step(t + 1, t, k, n, a, sequence);
            }
        }

        static int slice(long tsMs) {
            return SLICE_ORDER[(int) Math.floorMod(Math.floorDiv(tsMs, 1000), 162L)];
        }

        int partBytes(boolean unified, int quality, long tsMs, String endpoint) {
            // the part header: signature, "mp4", mask, count, offset, endpoint, rotation, extra
            final int header = 4 + 4 + 4 + 4 + 4 + tlStringBytes(endpoint) + 4 + 4;
            return header + sizes[unified ? 1 : 0][Math.max(0, Math.min(2, quality))][slice(tsMs)];
        }

        static int tlStringBytes(String s) {
            final int length = s.length() + 1;
            return (length + 3) / 4 * 4;
        }
    }

    static final class Counts {
        int success, notReady, resync, joinMissing;
    }

    static final class Server {
        final Clock clock;
        final Fixtures fixtures;
        final Profile profile;
        final long addedAt;
        final boolean tiles;
        long linkFreeAt;
        // events: notready-burst start, resync and join-missing (fired once)
        long burstAt = -1, resyncAt = -1, joinMissingAt = -1;
        boolean resyncFired, joinMissingFired;
        final Map<String, Counts> requests = new TreeMap<>();
        final Map<String, Long> bytes = new TreeMap<>();

        Server(Clock clock, Fixtures fixtures, Profile profile, String events, boolean tiles) {
            this.clock = clock;
            this.fixtures = fixtures;
            this.profile = profile;
            this.addedAt = clock.now;
            this.tiles = tiles;
            if (!events.isEmpty()) {
                for (String item : events.split(",")) {
                    final String[] parts = item.split("@");
                    final long at = (long) (Double.parseDouble(parts[1]) * 1000);
                    switch (parts[0]) {
                        case "notready-burst": burstAt = at; break;
                        case "resync": resyncAt = at; break;
                        case "join-missing": joinMissingAt = at; break;
                    }
                }
            }
        }

        /** Holds a response of `size` sent now; returns when it has arrived. */
        long deliveryTime(int size) {
            final long sentAt = clock.now;
            long begin = sentAt + profile.roundTripMs;
            if (linkFreeAt > begin) {
                begin = linkFreeAt;
            }
            final long transfer = (long) Math.ceil(8.0 * size / profile.bpsAt(begin - addedAt) * 1000.0);
            linkFreeAt = begin + transfer;
            return linkFreeAt;
        }

        int scriptedStatus(long elapsed) {
            if (burstAt >= 0 && elapsed >= burstAt && elapsed < burstAt + NOT_READY_BURST_MS) {
                return STATUS_NOT_READY;
            }
            if (resyncAt >= 0 && !resyncFired && elapsed >= resyncAt) {
                resyncFired = true;
                return STATUS_RESYNC;
            }
            if (joinMissingAt >= 0 && !joinMissingFired && elapsed >= joinMissingAt) {
                joinMissingFired = true;
                return STATUS_JOIN_MISSING;
            }
            return -1;
        }

        static String key(boolean unified, int channel, int quality) {
            if (unified) {
                return "unified_q" + quality;
            }
            return channel == 0 ? "audio" : "video_q" + quality;
        }

        BroadcastController.Cancellable fetch(boolean unified, BroadcastController.PartRequest request, BroadcastController.PartCallback callback) {
            final long now = clock.now;
            final long ts = request.timestampMs;
            int status = scriptedStatus(now - addedAt);
            int size = 0;
            String endpoint = null;
            if (status < 0) {
                if (ts <= 0 || ts % PART_MS != 0) {
                    status = STATUS_RESYNC;
                } else if (now < ts + PART_MS + AVAILABILITY_DELAY_MS) {
                    status = STATUS_NOT_READY;
                } else if (ts < now - RETAIN_MS) {
                    status = STATUS_RESYNC;
                } else if (unified) {
                    status = STATUS_SUCCESS;
                    size = fixtures.partBytes(true, request.videoQuality, ts, "");
                } else if (request.videoChannel == 0) {
                    status = STATUS_SUCCESS;
                    size = AUDIO_PART_BYTES;
                } else if (!tiles || request.videoChannel < 1 || request.videoChannel > 3) {
                    status = STATUS_RESYNC;
                } else {
                    status = STATUS_SUCCESS;
                    endpoint = "ep-" + (request.videoChannel - 1);
                    size = fixtures.partBytes(false, request.videoQuality, ts, endpoint);
                }
            }
            final String key = key(unified, request.videoChannel, Math.max(0, Math.min(2, request.videoQuality)));
            final Counts counts = requests.computeIfAbsent(key, k -> new Counts());
            final BroadcastController.PartAnswer answer;
            switch (status) {
                case STATUS_SUCCESS:
                    counts.success++;
                    bytes.merge(key, (long) size, Long::sum);
                    if (!unified && request.videoChannel == 0) {
                        final Map<String, Integer> channels = new HashMap<>();
                        if (tiles) {
                            for (int i = 0; i < 3; i++) {
                                channels.put("ep-" + i, i + 1);
                            }
                        }
                        answer = BroadcastController.PartAnswer.data(new byte[0], size, now).withAudioInfo(AUDIO_PART_DURATION_MS, channels);
                    } else {
                        answer = BroadcastController.PartAnswer.data(new byte[0], size, now);
                    }
                    break;
                case STATUS_NOT_READY:
                    counts.notReady++;
                    answer = BroadcastController.PartAnswer.notReady(now);
                    break;
                case STATUS_JOIN_MISSING:
                    counts.joinMissing++;
                    answer = BroadcastController.PartAnswer.rejoin();
                    break;
                default:
                    counts.resync++;
                    answer = BroadcastController.PartAnswer.resync(now);
                    break;
            }
            final long arrival = deliveryTime(status == STATUS_SUCCESS ? size : ERROR_RESPONSE_BYTES);
            final Task task = clock.post(arrival - now, () -> callback.onAnswer(answer));
            return () -> task.cancelled = true;
        }

        long lastPartMs() {
            return Math.floorDiv(clock.now - PART_MS - AVAILABILITY_DELAY_MS, PART_MS) * PART_MS;
        }
    }

    // endregion

    // region One run

    static final class Run implements BroadcastController.Host {
        final String scenario;
        final String profileName;
        final String events;
        final int repetition;
        final long durationMs;
        final Clock clock = new Clock();
        final Server server;
        final Profile profile;
        final boolean unified;
        final boolean tiles;
        BroadcastController controller;
        final long t0;
        int rejoins;

        // listener
        final List<long[]> plays = new ArrayList<>();                          // {timestamp, host, offset, seq}
        final Map<Long, Integer> audioDurations = new HashMap<>();
        final Map<Long, Map<String, Integer>> tileParts = new HashMap<>();       // timestamp -> endpoint -> quality

        // stream player (RtmpStreamPlayer's ExoPlayer: starts and resumes with 200 ms loaded)
        final TreeMap<Long, Integer> streamSegments = new TreeMap<>();         // timestamp -> quality
        long position = -1;
        long bufferEnd = -1;
        boolean playing;
        int tick;
        final List<long[]> streamTicks = new ArrayList<>();                    // {host, playing, position}

        Run(Fixtures fixtures, String scenario, String profileName, String events, int repetition, int repetitions) {
            this.scenario = scenario;
            this.profileName = profileName;
            this.events = events;
            this.repetition = repetition;
            this.durationMs = "step-down".equals(profileName) ? 90_000 : 25_000;
            this.unified = "unified".equals(scenario);
            this.tiles = "tiles".equals(scenario);
            this.profile = Profile.named(profileName);
            // run i of R joins at its own phase of the server's parts
            clock.now = 1_800_000_000_000L + (long) repetition * 1000 / repetitions + 3;
            t0 = clock.now;
            server = new Server(clock, fixtures, profile, events, tiles);
        }

        void play() {
            controller = new BroadcastController(this, !unified);
            controller.setNetworkClass("wifi".equals(profileName) ? BroadcastController.NETWORK_WIFI : BroadcastController.NETWORK_CELLULAR);
            if (tiles) {
                // VoIPService: floor the smallest quality, ceiling the tile's
                controller.setRequestedVideoChannels(Arrays.asList(
                    new BroadcastController.VideoChannelRequest("ep-0", 0, 0),
                    new BroadcastController.VideoChannelRequest("ep-1", 0, 1),
                    new BroadcastController.VideoChannelRequest("ep-2", 0, 2)));
                clock.post(10_000, () -> controller.setRequestedVideoChannels(Arrays.asList(
                    new BroadcastController.VideoChannelRequest("ep-0", 0, 2),
                    new BroadcastController.VideoChannelRequest("ep-1", 0, 1),
                    new BroadcastController.VideoChannelRequest("ep-2", 0, 0))));
            }
            if (unified) {
                clock.post(10, this::streamTick);
            }
            controller.start();
            clock.runUntil(t0 + durationMs);
            controller.stop();
        }

        @Override
        public long nowMs() {
            return clock.now;
        }

        @Override
        public BroadcastController.Cancellable schedule(long delayMs, Runnable action) {
            final Task task = clock.post(delayMs, action);
            return () -> task.cancelled = true;
        }

        @Override
        public void requestLiveEdge(BroadcastController.LiveEdgeCallback callback) {
            if (!unified) {
                // listener format: the server's current time, known locally
                clock.post(0, () -> callback.onLiveEdge(clock.now));
                return;
            }
            // getGroupCallStreamChannels: a request over the same link
            final long arrival = server.deliveryTime(ERROR_RESPONSE_BYTES);
            final long last = server.lastPartMs();
            clock.post(arrival - clock.now, () -> callback.onLiveEdge(last + PART_MS));
        }

        @Override
        public BroadcastController.Cancellable loadPart(BroadcastController.PartRequest request, BroadcastController.PartCallback callback) {
            if (LOG) {
                System.out.println((clock.now - t0) + " request " + request);
            }
            return server.fetch(unified, request, callback);
        }

        @Override
        public void setUnifiedPosition(long positionMs) {
            streamSegments.clear();
            position = positionMs;
            bufferEnd = -1;
            playing = false;
        }

        @Override
        public void deliver(BroadcastController.Segment segment) {
            if (unified) {
                streamSegments.put(segment.timestampMs, segment.quality);
                bufferEnd = segment.timestampMs + PART_MS;
                return;
            }
            if (segment.length > 0) {
                audioDurations.put(segment.timestampMs, segment.durationMs);
            }
            final Map<String, Integer> parts = tileParts.computeIfAbsent(segment.timestampMs, k -> new HashMap<>());
            for (BroadcastController.VideoPart part : segment.videoParts) {
                parts.put(part.endpointId, part.quality);
            }
        }

        @Override
        public void play(long timestampMs, long hostTimeMs, int offsetMs) {
            if (LOG) {
                System.out.println((clock.now - t0) + " play " + timestampMs + " at " + (hostTimeMs - t0) + " offset " + offsetMs);
            }
            plays.add(new long[]{timestampMs, hostTimeMs, offsetMs, plays.size()});
        }

        @Override
        public void requestRejoin() {
            rejoins++;
            // PresentationGroupCall.requestCall: getCurrentGroupCall, then the join, two round trips
            clock.post(2 * profile.roundTripMs, () -> controller.rejoined());
        }

        @Override
        public void log(String message) {
            if (LOG) {
                System.out.println((clock.now - t0) + " " + message);
            }
        }

        void streamTick() {
            if (position >= 0 && bufferEnd >= 0) {
                if (playing) {
                    position = Math.min(position + 10, bufferEnd);
                    if (position >= bufferEnd) {
                        playing = false;
                    }
                } else if (bufferEnd - position >= 200) {
                    playing = true;
                }
            }
            streamTicks.add(new long[]{clock.now, playing ? 1 : 0, position});
            if (++tick % 10 == 0 && position >= 0) {
                controller.updatePlayback(position, playing);
            }
            clock.post(10, this::streamTick);
        }

        // region Measurements (broadcast_metrics.cpp)

        static final class VideoFrame {
            final long arrivalMs;
            final double mediaMs;
            final int width;

            VideoFrame(long arrivalMs, double mediaMs, int width) {
                this.arrivalMs = arrivalMs;
                this.mediaMs = mediaMs;
                this.width = width;
            }
        }

        /** The play the audio core is on at `time`: the latest whose host time has been reached. */
        long[] playAt(long time, List<long[]> byHost) {
            long[] result = null;
            for (long[] play : byHost) {
                if (play[1] > time) {
                    break;
                }
                result = play;
            }
            return result;
        }

        Map<String, Object> audioReport(List<Long> blockTimes, List<Boolean> audible, List<Long> latencies) {
            final Map<String, Object> report = new LinkedHashMap<>();
            Long start = null;
            int stallCount = 0;
            long stallMs = 0;
            int silentRun = 0;
            final List<Long> measured = new ArrayList<>();
            for (int i = 0; i < blockTimes.size(); i++) {
                final long time = blockTimes.get(i);
                if (time <= t0) {
                    continue;
                }
                if (start == null) {
                    if (audible.get(i)) {
                        start = time - t0;
                    } else {
                        continue;
                    }
                }
                if (latencies.get(i) != null) {
                    measured.add(latencies.get(i));
                }
                if (audible.get(i)) {
                    if (silentRun >= 3) {
                        stallCount++;
                        stallMs += silentRun * 10L;
                    }
                    silentRun = 0;
                } else {
                    silentRun++;
                }
            }
            if (silentRun >= 3) {
                stallCount++;
                stallMs += silentRun * 10L;
            }
            if (start != null) {
                report.put("startMs", start);
            }
            report.put("stallCount", stallCount);
            report.put("stallMs", stallMs);
            if (!measured.isEmpty() && !unified) {
                Collections.sort(measured);
                report.put("latencyMedianMs", measured.get(measured.size() / 2));
                report.put("latencyMaxMs", measured.get(measured.size() - 1));
            }
            return report;
        }

        Map<String, Object> videoReport(List<VideoFrame> frames) {
            final Map<String, Object> report = new LinkedHashMap<>();
            final Map<String, Integer> widths = new TreeMap<>();
            Long start = null;
            int stallCount = 0;
            long stallMs = 0;
            final List<Long> latencies = new ArrayList<>();
            final TreeSet<Long> shown = new TreeSet<>();
            Long latestShown = null;
            int count = 0, repeated = 0, outOfOrder = 0, dropped = 0;
            for (int i = 0; i < frames.size(); i++) {
                final VideoFrame frame = frames.get(i);
                widths.merge(String.valueOf(frame.width), 1, Integer::sum);
                if (start == null) {
                    start = frame.arrivalMs - t0;
                }
                if (i > 0) {
                    final long gap = frame.arrivalMs - frames.get(i - 1).arrivalMs;
                    if (gap > 100) {
                        stallCount++;
                        stallMs += gap - 33;
                    }
                }
                latencies.add(Math.round(frame.arrivalMs - frame.mediaMs));
                final long mediaFrame = Math.round(frame.mediaMs * 30.0 / 1000.0);
                if (!shown.add(mediaFrame)) {
                    repeated++;
                    continue;
                }
                count++;
                if (latestShown != null && mediaFrame < latestShown) {
                    outOfOrder++;
                    continue;
                }
                if (latestShown != null && mediaFrame > latestShown + 1) {
                    dropped += (int) (mediaFrame - latestShown - 1);
                }
                latestShown = mediaFrame;
            }
            report.put("droppedFrames", dropped);
            report.put("frames", count);
            if (!latencies.isEmpty()) {
                Collections.sort(latencies);
                report.put("latencyMaxMs", latencies.get(latencies.size() - 1));
                report.put("latencyMedianMs", latencies.get(latencies.size() / 2));
            }
            report.put("outOfOrderFrames", outOfOrder);
            report.put("repeatedFrames", repeated);
            report.put("stallCount", stallCount);
            report.put("stallMs", stallMs);
            if (start != null) {
                report.put("startMs", start);
            }
            report.put("unplacedFrames", 0);
            report.put("widths", widths);
            return report;
        }

        Map<String, Object> report() {
            final long end = t0 + durationMs;
            final Map<String, Object> report = new LinkedHashMap<>();
            final List<Long> blockTimes = new ArrayList<>();
            final List<Boolean> audible = new ArrayList<>();
            final List<Long> latencies = new ArrayList<>();
            final Map<String, Object> video = new LinkedHashMap<>();
            if (unified) {
                final List<VideoFrame> frames = new ArrayList<>();
                long previousPosition = -1;
                for (long[] tickState : streamTicks) {
                    final boolean isPlaying = tickState[1] != 0;
                    blockTimes.add(tickState[0]);
                    audible.add(isPlaying);
                    latencies.add(isPlaying ? tickState[0] - tickState[2] : null);
                    if (isPlaying && previousPosition >= 0 && tickState[0] >= t0) {
                        // frames whose media time the playhead crossed in this tick
                        for (long frame = (long) Math.floor(previousPosition / FRAME_MS) + 1; frame * FRAME_MS <= tickState[2]; frame++) {
                            frames.add(new VideoFrame(tickState[0], frame * FRAME_MS, WIDTHS[2]));
                        }
                    }
                    previousPosition = tickState[2];
                }
                video.put("unified", videoReport(frames));
                report.put("audio", audioReport(blockTimes, audible, latencies));
            } else {
                final List<long[]> byHost = new ArrayList<>(plays);
                byHost.sort((a, b) -> a[1] != b[1] ? Long.compare(a[1], b[1]) : Long.compare(a[3], b[3]));
                for (long time = t0; time < end; time += 10) {
                    final long[] play = playAt(time, byHost);
                    boolean heard = false;
                    Long latency = null;
                    if (play != null) {
                        final int duration = audioDurations.getOrDefault(play[0], 0);
                        heard = time - play[1] < duration - play[2];
                        if (heard) {
                            latency = play[1] - play[0] - play[2];
                        }
                    }
                    blockTimes.add(time);
                    audible.add(heard);
                    latencies.add(latency);
                }
                report.put("audio", audioReport(blockTimes, audible, latencies));
                if (tiles) {
                    for (int e = 0; e < 3; e++) {
                        final String endpoint = "ep-" + e;
                        final List<VideoFrame> frames = new ArrayList<>();
                        for (int i = 0; i < byHost.size(); i++) {
                            final long[] play = byHost.get(i);
                            final long until = Math.min(i + 1 < byHost.size() ? byHost.get(i + 1)[1] : Long.MAX_VALUE, end);
                            final Map<String, Integer> parts = tileParts.get(play[0]);
                            final Integer quality = parts != null ? parts.get(endpoint) : null;
                            if (quality == null) {
                                continue;
                            }
                            for (int k = 0; k < 30; k++) {
                                final double offset = k * FRAME_MS;
                                if (offset + FRAME_MS <= play[2]) {
                                    continue;
                                }
                                final long arrival = play[1] + Math.round(Math.max(0, offset - play[2]));
                                if (arrival >= until || arrival < t0) {
                                    continue;
                                }
                                frames.add(new VideoFrame(arrival, play[0] + offset, WIDTHS[quality]));
                            }
                        }
                        frames.sort((a, b) -> Long.compare(a.arrivalMs, b.arrivalMs));
                        video.put(endpoint, videoReport(frames));
                    }
                }
            }
            report.put("availabilityDelayMs", AVAILABILITY_DELAY_MS);
            report.put("durationS", durationMs / 1000);
            report.put("events", events);
            report.put("handoff", null);
            report.put("implementation", "player");
            report.put("levels", null);
            report.put("profile", profileName);
            report.put("rejoins", rejoins);
            report.put("repetition", repetition);
            report.put("scenario", scenario);
            report.put("schema", 1);
            final Map<String, Object> requests = new TreeMap<>();
            for (Map.Entry<String, Counts> entry : server.requests.entrySet()) {
                final Map<String, Object> counts = new LinkedHashMap<>();
                counts.put("joinMissing", entry.getValue().joinMissing);
                counts.put("notReady", entry.getValue().notReady);
                counts.put("resync", entry.getValue().resync);
                counts.put("success", entry.getValue().success);
                requests.put(entry.getKey(), counts);
            }
            final Map<String, Object> serverReport = new LinkedHashMap<>();
            serverReport.put("bytes", new TreeMap<>(server.bytes));
            serverReport.put("requests", requests);
            report.put("server", serverReport);
            report.put("video", video.isEmpty() ? null : video);
            return report;
        }

        // endregion
    }

    // endregion

    // region JSON

    static void json(StringBuilder out, Object value, String indent) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof Map) {
            final Map<?, ?> map = (Map<?, ?>) value;
            if (map.isEmpty()) {
                out.append("{}");
                return;
            }
            out.append("{\n");
            int i = 0;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                out.append(indent).append(" \"").append(entry.getKey()).append("\": ");
                json(out, entry.getValue(), indent + " ");
                out.append(++i < map.size() ? ",\n" : "\n");
            }
            out.append(indent).append("}");
        } else if (value instanceof String) {
            out.append('"').append(value).append('"');
        } else {
            out.append(value);
        }
    }

    // endregion

    public static void main(String[] args) throws IOException {
        final Fixtures fixtures = new Fixtures(new File(args[0]));
        final File out = new File(args[1]);
        final int repetitions = args.length > 2 ? Integer.parseInt(args[2]) : 5;
        final List<String> scenarios = args.length > 3 ? Arrays.asList(args[3].split(",")) : Arrays.asList("audio", "tiles", "unified");
        out.mkdirs();
        for (String scenario : scenarios) {
            for (String profile : new String[]{"wifi", "lte", "poor-lte", "3g", "step-down"}) {
                for (String events : new String[]{"", EVENTS}) {
                    for (int r = 0; r < repetitions; r++) {
                        final Run run = new Run(fixtures, scenario, profile, events, r, repetitions);
                        run.play();
                        final StringBuilder text = new StringBuilder();
                        json(text, run.report(), "");
                        final String name = scenario + "-" + profile + "-" + (events.isEmpty() ? "none" : "events") + "-" + r + ".json";
                        try (FileWriter writer = new FileWriter(new File(out, name))) {
                            writer.write(text.append('\n').toString());
                        }
                    }
                }
            }
        }
    }
}
