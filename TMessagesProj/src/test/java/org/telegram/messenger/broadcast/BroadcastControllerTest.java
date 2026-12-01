package org.telegram.messenger.broadcast;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.PriorityQueue;

/**
 * The controller on a manual clock against an emulated server with the tgcalls
 * testbench's rules: a part [T, T+1000) is available 300 ms after it ends,
 * earlier is not ready, older than the 30 s window is a resync. The player plays
 * from 0.2 s of buffer, as a live ExoPlayer source does.
 */
public class BroadcastControllerTest {

    static final long AVAILABLE_AFTER_END_MS = 300;
    static final int MEDIUM_BYTES = 125_000;   // 1 Mbit/s
    static final int FULL_BYTES = 400_000;     // 3.2 Mbit/s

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
        public int compareTo(Task o) {
            return time != o.time ? Long.compare(time, o.time) : Long.compare(seq, o.seq);
        }
    }

    static final class Sim implements BroadcastController.Host {
        long now = 100_000;
        long seq;
        final PriorityQueue<Task> tasks = new PriorityQueue<>();

        // link
        long bandwidthBps = 20_000_000;
        long rttMs = 60;
        long linkBusyUntil;

        // scripted events
        long notReadyFrom = -1, notReadyUntil = -1;
        long videoNotReadyUntil = -1;   // the first video part asked for answers not-ready until then
        long videoNotReadyTimestamp = -1;
        long videoRttMs;                // the round trip of video requests when set
        long resyncAt = -1;
        long resyncJumpMs;     // the server's clock moves this far at the scripted resync
        long serverOffsetMs;
        long rejoinAt = -1;
        boolean rejoinRequested;

        // player
        final ArrayList<BroadcastController.Segment> segments = new ArrayList<>();
        long position = -1;
        double positionFraction;
        boolean playing;
        float rate = 1f;
        float maxRate = 1f;
        int rateChanges;
        long fastMs;   // played faster than 1x
        int edgeRequests;
        long bufferEnd = -1;
        long startedAt = -1;
        int stalls;
        long stallMs;
        long stallStartedAt = -1;
        long lastPosition = -1;
        final ArrayList<Long> jumps = new ArrayList<>();
        final ArrayList<Integer> qualities = new ArrayList<>();
        int requests;

        BroadcastController controller;

        // listener format
        boolean listener;
        int audioDurationMs = 1000;
        int videoPartBytes;   // every video part this size when set (a screen share's parts are a few KB)
        boolean videoNeverAnswers;
        static final int AUDIO_BYTES = 12_000;
        final ArrayList<long[]> plays = new ArrayList<>();   // {timestamp, start, offset}
        int delivered;
        java.util.Map<String, Integer> videoChannels;   // the audio parts' map
        int videoPartsDelivered;
        int redeliveries;
        int abandons;
        final ArrayList<Integer> redeliveredQualities = new ArrayList<>();
        final ArrayList<Integer> videoQualities = new ArrayList<>();
        final ArrayList<Integer> requestsAfterAbandon = new ArrayList<>();   // video qualities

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

        @Override
        public long nowMs() {
            return now;
        }

        @Override
        public BroadcastController.Cancellable schedule(long delayMs, Runnable action) {
            final Task task = post(delayMs, action);
            return () -> task.cancelled = true;
        }

        long newestAvailablePart(long serverNow) {
            return Math.floorDiv(serverNow - BroadcastController.PART_MS - AVAILABLE_AFTER_END_MS, BroadcastController.PART_MS) * BroadcastController.PART_MS;
        }

        @Override
        public void requestLiveEdge(BroadcastController.LiveEdgeCallback callback) {
            if (listener) {
                // listener format: the server's current time
                post(0, () -> callback.onLiveEdge(now + serverOffsetMs));
                return;
            }
            edgeRequests++;
            post(rttMs, () -> callback.onLiveEdge(newestAvailablePart(now + serverOffsetMs) + BroadcastController.PART_MS));
        }

        @Override
        public void play(long timestampMs, long hostTimeMs, int offsetMs) {
            plays.add(new long[]{timestampMs, hostTimeMs, offsetMs});
            if (startedAt < 0) {
                startedAt = hostTimeMs;
            }
        }

        @Override
        public BroadcastController.Cancellable loadPart(BroadcastController.PartRequest request, BroadcastController.PartCallback callback) {
            requests++;
            if (abandons > 0 && request.videoChannel != 0) {
                requestsAfterAbandon.add(request.videoQuality);
            }
            if (videoNeverAnswers && request.videoChannel != 0) {
                return () -> {};
            }
            final long rttMs = videoRttMs > 0 && request.videoChannel != 0 ? videoRttMs : this.rttMs;
            final long arrivalTime = now + rttMs / 2;
            final boolean resyncNow = resyncAt >= 0 && arrivalTime >= resyncAt;
            if (resyncNow) {
                serverOffsetMs += resyncJumpMs;
            }
            final long arrival = arrivalTime + serverOffsetMs;   // server time
            final BroadcastController.PartAnswer answer;
            int bytes = 0;
            if (rejoinAt >= 0 && arrival >= rejoinAt) {
                rejoinAt = -1;
                answer = BroadcastController.PartAnswer.rejoin();
            } else if (resyncNow) {
                resyncAt = -1;
                answer = BroadcastController.PartAnswer.resync(arrival);
            } else if (request.timestampMs < arrival - 30_000) {
                answer = BroadcastController.PartAnswer.resync(arrival);
            } else if (request.timestampMs + BroadcastController.PART_MS + AVAILABLE_AFTER_END_MS > arrival
                || (arrival >= notReadyFrom && arrival < notReadyUntil)
                || (request.videoChannel != 0 && arrival < videoNotReadyUntil && isHeldVideoPart(request.timestampMs))) {
                answer = BroadcastController.PartAnswer.notReady(arrival);
            } else {
                if (listener && request.videoChannel != 0) {
                    bytes = videoPartBytes > 0 ? videoPartBytes : request.videoQuality == BroadcastController.QUALITY_FULL ? FULL_BYTES : request.videoQuality == BroadcastController.QUALITY_MEDIUM ? MEDIUM_BYTES : 37_500;
                    answer = BroadcastController.PartAnswer.data(new byte[0], bytes, arrival);
                } else if (listener) {
                    bytes = AUDIO_BYTES;
                    answer = BroadcastController.PartAnswer.data(new byte[0], bytes, arrival).withAudioInfo(audioDurationMs, videoChannels);
                } else {
                    bytes = request.videoQuality == BroadcastController.QUALITY_FULL ? FULL_BYTES : MEDIUM_BYTES;
                    answer = BroadcastController.PartAnswer.data(new byte[0], bytes, arrival);
                }
            }
            final long start = Math.max(arrivalTime, linkBusyUntil);
            final long done = start + bytes * 8L * 1000 / bandwidthBps;
            if (bytes > 0) {
                linkBusyUntil = done;
            }
            final Task task = post(done + rttMs / 2 - now, () -> callback.onAnswer(answer));
            return () -> task.cancelled = true;
        }

        private boolean isHeldVideoPart(long timestampMs) {
            if (videoNotReadyTimestamp < 0) {
                videoNotReadyTimestamp = timestampMs;
            }
            return videoNotReadyTimestamp == timestampMs;
        }

        @Override
        public void setUnifiedPosition(long positionMs) {
            if (startedAt >= 0) {
                jumps.add(positionMs);
            }
            segments.clear();
            position = positionMs;
            bufferEnd = -1;
            playing = false;
        }

        @Override
        public void deliver(BroadcastController.Segment segment) {
            if (listener && segment.length == 0) {
                redeliveries++;
                for (BroadcastController.VideoPart part : segment.videoParts) {
                    redeliveredQualities.add(part.quality);
                }
                return;
            }
            if (listener) {
                delivered++;
                videoPartsDelivered += segment.videoParts.size();
                for (BroadcastController.VideoPart part : segment.videoParts) {
                    videoQualities.add(part.quality);
                }
                return;
            }
            if (bufferEnd >= 0) {
                assertEquals("segments arrive back to back", bufferEnd, segment.timestampMs);
            }
            segments.add(segment);
            qualities.add(segment.quality);
            bufferEnd = segment.timestampMs + BroadcastController.PART_MS;
        }

        @Override
        public void setPlaybackRate(float rate) {
            this.rate = rate;
            maxRate = Math.max(maxRate, rate);
            rateChanges++;
        }

        @Override
        public void requestRejoin() {
            rejoinRequested = true;
            post(800, () -> controller.rejoined());
        }

        @Override
        public void log(String message) {
            if (message.startsWith("abandon")) {
                abandons++;
            }

        }

        void startPlayerClock() {
            post(10, this::tick);
        }

        private int tickCount;

        void tick() {
            if (position >= 0 && bufferEnd >= 0) {
                if (playing) {
                    if (rate > 1f) {
                        fastMs += 10;
                    }
                    positionFraction += 10 * rate;
                    final long step = (long) positionFraction;
                    positionFraction -= step;
                    position = Math.min(position + step, bufferEnd);
                    if (position >= bufferEnd) {
                        playing = false;
                        stalls++;
                        stallStartedAt = now;
                    }
                } else if (bufferEnd - position >= 200) {
                    playing = true;
                    if (startedAt < 0) {
                        startedAt = now;
                    } else if (stallStartedAt >= 0) {
                        stallMs += now - stallStartedAt;
                        stallStartedAt = -1;
                    }
                }
                if (lastPosition >= 0 && position < lastPosition && jumps.isEmpty()) {
                    throw new AssertionError("player went backwards: " + lastPosition + " -> " + position);
                }
                lastPosition = position;
            }
            if (++tickCount % 10 == 0 && position >= 0) {
                controller.updatePlayback(position, playing);
            }
            post(10, this::tick);
        }

        long latencyMs() {
            return now - position;
        }
    }

    private static Sim run(java.util.function.Consumer<Sim> setup, long durationMs) {
        final Sim sim = new Sim();
        setup.accept(sim);
        final long startTime = sim.now;
        sim.controller = new BroadcastController(sim, sim.listener);
        if (!sim.listener) {
            sim.startPlayerClock();
        }
        sim.controller.start();
        sim.runUntil(startTime + durationMs);
        sim.controller.stop();
        return sim;
    }

    @Test
    public void startsAboutTwoSecondsInAndPlaysWithoutStalls() {
        final long t0 = new Sim().now;
        final Sim sim = run(s -> {}, 25_000);
        assertTrue("started", sim.startedAt > 0);
        // the start buffer is 2 s ahead of a position 3 s behind the edge: the
        // second part is available about 1.3 s after the request
        assertTrue("start " + (sim.startedAt - t0), sim.startedAt - t0 < 2500);
        assertEquals("stalls", 0, sim.stalls);
        assertTrue("latency " + sim.latencyMs(), sim.latencyMs() >= 2900 && sim.latencyMs() <= 4500);
        assertEquals("on target, no catch-up", 1f, sim.maxRate, 0f);
        for (int quality : sim.qualities) {
            assertEquals(BroadcastController.QUALITY_FULL, quality);
        }
    }

    @Test
    public void neverRequestsThumbnails() {
        final Sim sim = run(s -> s.bandwidthBps = 600_000, 40_000);
        for (int quality : sim.qualities) {
            assertTrue(quality >= BroadcastController.QUALITY_MEDIUM);
        }
    }

    @Test
    public void slowLinkStepsDownToMedium() {
        final Sim sim = run(s -> s.bandwidthBps = 2_000_000, 40_000);
        int medium = 0;
        for (int i = sim.qualities.size() / 2; i < sim.qualities.size(); i++) {
            if (sim.qualities.get(i) == BroadcastController.QUALITY_MEDIUM) {
                medium++;
            }
        }
        assertTrue("medium in the second half: " + medium + " of " + sim.qualities.size() / 2, medium >= sim.qualities.size() / 2 - 2);
        assertTrue("stalls " + sim.stalls, sim.stalls <= 2);
    }

    @Test
    public void unwatchedVideoFetchesTheFloorAndGetsTheCeilingBack() {
        final int[] deliveredWhenWatched = new int[1];
        final Sim sim = run(s -> {
            s.post(10_000, () -> s.controller.setVideoWatched(false));
            s.post(25_000, () -> {
                deliveredWhenWatched[0] = s.qualities.size();
                s.controller.setVideoWatched(true);
            });
        }, 40_000);
        assertEquals("stalls", 0, sim.stalls);
        assertTrue("no jumps " + sim.jumps, sim.jumps.isEmpty());
        // fetched while unwatched: the floor
        for (int i = deliveredWhenWatched[0] - 5; i < deliveredWhenWatched[0]; i++) {
            assertEquals("part " + i, BroadcastController.QUALITY_MEDIUM, (int) sim.qualities.get(i));
        }
        // fetched after a viewer came back: the ceiling again
        for (int i = sim.qualities.size() - 5; i < sim.qualities.size(); i++) {
            assertEquals("part " + i, BroadcastController.QUALITY_FULL, (int) sim.qualities.get(i));
        }
    }

    @Test
    public void notReadyBurstRecovers() {
        final Sim sim = run(s -> {
            s.notReadyFrom = s.now + 8000;
            s.notReadyUntil = s.now + 10_000;
        }, 25_000);
        assertTrue("started", sim.startedAt > 0);
        assertTrue("playing at the end", sim.playing);
        assertTrue("stall time " + sim.stallMs, sim.stallMs < 1500);
    }

    @Test
    public void stallLatencyIsCaughtUpBySpeed() {
        final long[] afterStall = {-1};
        final Sim sim = run(s -> {
            s.notReadyFrom = s.now + 8000;
            s.notReadyUntil = s.now + 13_000;
            s.post(20_000, () -> afterStall[0] = s.latencyMs());
        }, 150_000);
        assertTrue("stalled " + sim.stallMs, sim.stallMs > 1000);
        assertEquals("sped up", BroadcastController.CATCH_UP_RATE, sim.maxRate, 0f);
        assertEquals("back to normal speed", 1f, sim.rate, 0f);
        // the stall's length left the latency; a stall raises the target by one part
        assertTrue("latency " + afterStall[0] + " -> " + sim.latencyMs(), afterStall[0] - sim.latencyMs() > sim.stallMs - 1000 - 300);
        assertTrue("latency " + sim.latencyMs(), sim.latencyMs() <= 5500);
        assertTrue("rate changes " + sim.rateChanges, sim.rateChanges <= 4);
        assertTrue("playing at the end", sim.playing);
    }

    @Test
    public void publisherPauseDoesNotKeepTheStreamFast() {
        final long[] fastAtPause = {0};
        final Sim sim = run(s -> {
            // the publisher stops for 10 s: the server's edge falls 10 s behind the clock for good
            s.post(30_000, () -> {
                s.serverOffsetMs -= 10_000;
                fastAtPause[0] = s.fastMs;
            });
        }, 150_000);
        assertTrue("stalled " + sim.stallMs, sim.stallMs > 3000);
        assertTrue("played fast " + (sim.fastMs - fastAtPause[0]) + " ms after the pause", sim.fastMs - fastAtPause[0] < 5_000);
        assertEquals("back to normal speed", 1f, sim.rate, 0f);
        assertTrue("playing at the end", sim.playing);
    }

    @Test
    public void listenerNeverChangesSpeed() {
        final Sim sim = run(s -> {
            s.listener = true;
            s.notReadyFrom = s.now + 8000;
            s.notReadyUntil = s.now + 13_000;
        }, 60_000);
        assertEquals(0, sim.rateChanges);
    }

    @Test
    public void resyncKeepsPlayingForward() {
        final Sim sim = run(s -> s.resyncAt = s.now + 12_000, 25_000);
        assertTrue("playing at the end", sim.playing);
        for (long jump : sim.jumps) {
            assertTrue("jumps only forward", jump > 0);
        }
    }

    @Test
    public void restartedStreamTimelinePlaysAgain() {
        final Sim sim = run(s -> {
            s.resyncAt = s.now + 12_000;
            // the stream's timeline begins again near 0
            s.resyncJumpMs = -(s.now + 12_000) + 5_000;
        }, 30_000);
        assertTrue("jumped " + sim.jumps, !sim.jumps.isEmpty());
        assertTrue("on the new timeline " + sim.position, sim.position < 30_000);
        assertTrue("playing at the end", sim.playing);
        assertTrue("latency " + sim.latencyMs(), sim.now + sim.serverOffsetMs - sim.position < 6_000);
    }

    @Test
    public void rejoinResumesAfterRejoined() {
        final Sim sim = run(s -> s.rejoinAt = s.now + 10_000, 25_000);
        assertTrue("rejoin requested", sim.rejoinRequested);
        assertTrue("playing at the end", sim.playing);
        assertTrue("stall time " + sim.stallMs, sim.stallMs < 1500);
    }

    /** Gaps between consecutive plays (each must start where the previous one's audio ended). */
    private static long totalPlayGapsMs(Sim sim) {
        long gaps = 0;
        for (int i = 1; i < sim.plays.size(); i++) {
            final long[] previous = sim.plays.get(i - 1);
            final long[] current = sim.plays.get(i);
            final long previousEnd = previous[1] + 1000 - previous[2];
            gaps += Math.max(0, current[1] - previousEnd);
            assertTrue("plays never overlap", current[1] >= previousEnd);
        }
        return gaps;
    }

    @Test
    public void listenerStartsWithinASecondAndPlaysBackToBack() {
        final long t0 = new Sim().now;
        final Sim sim = run(s -> s.listener = true, 25_000);
        assertTrue("started", sim.startedAt > 0);
        assertTrue("start " + (sim.startedAt - t0), sim.startedAt - t0 < 1500);
        assertEquals("gaps", 0, totalPlayGapsMs(sim));
        assertEquals("stalls", 0, sim.controller.getStallCount());
        assertTrue("plays " + sim.plays.size(), sim.plays.size() >= 22);
        for (int i = 1; i < sim.plays.size(); i++) {
            assertEquals("segments in order", sim.plays.get(i - 1)[0] + 1000, sim.plays.get(i)[0]);
            assertEquals("only the first play has an offset", 0, sim.plays.get(i)[2]);
        }
    }

    @Test
    public void listenerPartsLongerThanASecondStillPlayBackToBack() {
        // real Opus parts read 1006 ms: the segment still ends one part in
        final Sim sim = run(s -> {
            s.listener = true;
            s.audioDurationMs = 1006;
        }, 20_000);
        assertEquals("stalls", 0, sim.controller.getStallCount());
        assertEquals("gaps", 0, totalPlayGapsMs(sim));
        assertTrue("plays " + sim.plays.size(), sim.plays.size() >= 17);
    }

    @Test
    public void listenerSilentPartsDoNotStallWhileBuffered() {
        // a part without speakers has no audio: it ends as soon as the next one is ready
        final Sim sim = run(s -> {
            s.listener = true;
            s.audioDurationMs = 0;
        }, 20_000);
        assertTrue("plays " + sim.plays.size(), sim.plays.size() >= 10);
        assertEquals("stalls", 0, sim.controller.getStallCount());
        // silence ends parts early only while 1 s stays buffered past the next one
        for (int i = 3; i < sim.plays.size(); i++) {
            final long[] play = sim.plays.get(i);
            final long latency = play[1] - play[0];
            assertTrue("latency " + latency + " at play " + i, latency >= 2000 + AVAILABLE_AFTER_END_MS);
        }
    }

    @Test
    public void listenerSpeechAfterSilencePlaysWithoutStalls() {
        final Sim sim = run(s -> {
            s.listener = true;
            s.audioDurationMs = 0;
            s.post(15_000, () -> s.audioDurationMs = 1006);
        }, 40_000);
        assertEquals("stalls", 0, sim.controller.getStallCount());
        // the speech parts play back to back
        int speech = 0;
        for (int i = sim.plays.size() - 15; i < sim.plays.size(); i++) {
            final long[] previous = sim.plays.get(i - 1);
            final long[] current = sim.plays.get(i);
            assertEquals("speech back to back", previous[1] + 1000, current[1]);
            speech++;
        }
        assertEquals(15, speech);
    }

    private static Sim runWithVideo(long bandwidthBps, int maxQuality) {
        return run(s -> {
            s.listener = true;
            s.bandwidthBps = bandwidthBps;
            s.videoChannels = new java.util.HashMap<>();
            s.videoChannels.put("tile", 1);
            s.post(0, () -> s.controller.setRequestedVideoChannels(java.util.Collections.singletonList(
                new BroadcastController.VideoChannelRequest("tile", BroadcastController.QUALITY_THUMBNAIL, maxQuality))));
        }, 30_000);
    }

    @Test
    public void listenerSegmentsCarryTheWatchedTile() {
        final Sim sim = runWithVideo(20_000_000, BroadcastController.QUALITY_FULL);
        // the first segment goes out before any map: start never waits for video
        assertTrue("video parts " + sim.videoPartsDelivered + " of " + sim.delivered, sim.videoPartsDelivered >= sim.delivered - 2);
        assertEquals("gaps", 0, totalPlayGapsMs(sim));
        assertEquals("stalls", 0, sim.controller.getStallCount());
        for (int quality : sim.videoQualities) {
            assertEquals(BroadcastController.QUALITY_FULL, quality);
        }
    }

    @Test
    public void listenerKeepsFetchingWhenAWaitedTileGoes() {
        // both loading segments wait for the tile's video, which never comes; the tile goes away
        final Sim sim = run(s -> {
            s.listener = true;
            s.videoNeverAnswers = true;
            s.videoChannels = new java.util.HashMap<>();
            s.videoChannels.put("tile", 1);
            s.post(0, () -> s.controller.setRequestedVideoChannels(java.util.Collections.singletonList(
                new BroadcastController.VideoChannelRequest("tile", BroadcastController.QUALITY_FULL, BroadcastController.QUALITY_FULL))));
            s.post(8_000, () -> s.controller.setRequestedVideoChannels(java.util.Collections.emptyList()));
        }, 30_000);
        final long t0 = new Sim().now;
        final long[] last = sim.plays.get(sim.plays.size() - 1);
        assertTrue("last play at " + (last[1] - t0) + " ms of 30 s", last[1] - t0 > 28_000);
    }

    @Test
    public void listenerSmallVideoPartsKeepTheirCeiling() {
        // parts of a few KB never show more bandwidth than a round trip allows: the ceiling's real
        // bitrate is only learned by fetching it, so a tile that started below would stay there
        final Sim sim = run(s -> {
            s.listener = true;
            s.videoPartBytes = 8_000;
            s.videoChannels = new java.util.HashMap<>();
            s.videoChannels.put("tile", 1);
            s.post(0, () -> s.controller.setRequestedVideoChannels(java.util.Collections.singletonList(
                new BroadcastController.VideoChannelRequest("tile", BroadcastController.QUALITY_THUMBNAIL, BroadcastController.QUALITY_MEDIUM))));
        }, 30_000);
        assertTrue("video parts " + sim.videoQualities.size(), sim.videoQualities.size() >= 20);
        for (int quality : sim.videoQualities) {
            assertEquals(BroadcastController.QUALITY_MEDIUM, quality);
        }
    }

    @Test
    public void listenerVideoNotReadyAnswersMeasureTheRoundTrip() {
        // one segment waits for its video part, asked for again between the audio's requests; the
        // video requests take a shorter round trip than the audio's here, so the estimate can
        // only come down to it through the video's own not-ready answers
        final double[] ttfb = new double[1];
        run(s -> {
            s.listener = true;
            s.videoRttMs = 20;
            s.videoNotReadyUntil = s.now + 15_000;
            s.videoChannels = new java.util.HashMap<>();
            s.videoChannels.put("tile", 1);
            s.post(0, () -> s.controller.setRequestedVideoChannels(java.util.Collections.singletonList(
                new BroadcastController.VideoChannelRequest("tile", BroadcastController.QUALITY_THUMBNAIL, BroadcastController.QUALITY_MEDIUM))));
            s.post(14_000, () -> ttfb[0] = s.controller.ttfbEstimateMs());
        }, 16_000);
        assertTrue("ttfb estimate " + ttfb[0], ttfb[0] < 50);
    }

    @Test
    public void listenerVideoStepsDownOnASlowLink() {
        final Sim sim = runWithVideo(1_500_000, BroadcastController.QUALITY_FULL);
        int below = 0;
        for (int i = sim.videoQualities.size() / 2; i < sim.videoQualities.size(); i++) {
            if (sim.videoQualities.get(i) < BroadcastController.QUALITY_FULL) {
                below++;
            }
        }
        assertTrue("below full in the second half: " + below + " of " + sim.videoQualities.size() / 2, below >= sim.videoQualities.size() / 2 - 2);
    }

    @Test
    public void listenerRaisedCeilingRefetchesTheBuffer() {
        final Sim sim = run(s -> {
            s.listener = true;
            s.videoChannels = new java.util.HashMap<>();
            s.videoChannels.put("tile", 1);
            s.post(0, () -> s.controller.setRequestedVideoChannels(java.util.Collections.singletonList(
                new BroadcastController.VideoChannelRequest("tile", BroadcastController.QUALITY_THUMBNAIL, BroadcastController.QUALITY_MEDIUM))));
            s.post(15_000, () -> s.controller.setRequestedVideoChannels(java.util.Collections.singletonList(
                new BroadcastController.VideoChannelRequest("tile", BroadcastController.QUALITY_THUMBNAIL, BroadcastController.QUALITY_FULL))));
        }, 25_000);
        assertTrue("re-delivered " + sim.redeliveries, sim.redeliveries >= 1);
        for (int quality : sim.redeliveredQualities) {
            assertEquals(BroadcastController.QUALITY_FULL, quality);
        }
        assertEquals("gaps", 0, totalPlayGapsMs(sim));
    }

    @Test
    public void listenerAbandonsSlowVideoParts() {
        final Sim sim = run(s -> {
            s.listener = true;
            s.videoChannels = new java.util.HashMap<>();
            s.videoChannels.put("tile", 1);
            s.post(0, () -> s.controller.setRequestedVideoChannels(java.util.Collections.singletonList(
                new BroadcastController.VideoChannelRequest("tile", BroadcastController.QUALITY_THUMBNAIL, BroadcastController.QUALITY_FULL))));
            s.post(12_000, () -> s.bandwidthBps = 900_000);
        }, 30_000);
        assertTrue("abandons " + sim.abandons, sim.abandons >= 1);
    }

    @Test
    public void listenerAfterAnAbandonStaysBelowTheCeiling() {
        // an abandon resets the estimate to what the slow part showed: the next segments go by
        // it, not back to the ceiling the first segments take before any measurement
        final Sim sim = run(s -> {
            s.listener = true;
            s.videoChannels = new java.util.HashMap<>();
            s.videoChannels.put("tile", 1);
            s.post(0, () -> s.controller.setRequestedVideoChannels(java.util.Collections.singletonList(
                new BroadcastController.VideoChannelRequest("tile", BroadcastController.QUALITY_THUMBNAIL, BroadcastController.QUALITY_FULL))));
            s.post(12_000, () -> s.bandwidthBps = 900_000);
        }, 30_000);
        assertTrue("abandons " + sim.abandons, sim.abandons >= 1);
        assertTrue("requests after the abandon " + sim.requestsAfterAbandon.size(), sim.requestsAfterAbandon.size() >= 5);
        for (int quality : sim.requestsAfterAbandon) {
            assertTrue("requested after the abandon: " + sim.requestsAfterAbandon, quality < BroadcastController.QUALITY_FULL);
        }
    }

    @Test
    public void listenerResyncWithAGapKeepsFetching() {
        // the server's clock jumps 40 s ahead: the gap is not buffer, fetching goes on after it
        final Sim sim = run(s -> {
            s.listener = true;
            s.resyncAt = s.now + 12_000;
            s.resyncJumpMs = 40_000;
        }, 30_000);
        final long t0 = new Sim().now;
        final long[] last = sim.plays.get(sim.plays.size() - 1);
        assertTrue("last play at " + (last[1] - t0) + " ms of 30 s", last[1] - t0 > 27_000);
        assertTrue("plays after the gap", last[0] > t0 + 40_000);
    }

    private static Sim runFullTile(long bandwidthBps, long rttMs, long durationMs) {
        return run(s -> {
            s.listener = true;
            s.bandwidthBps = bandwidthBps;
            s.rttMs = rttMs;
            s.videoChannels = new java.util.HashMap<>();
            s.videoChannels.put("tile", 1);
            s.post(0, () -> s.controller.setRequestedVideoChannels(java.util.Collections.singletonList(
                new BroadcastController.VideoChannelRequest("tile", BroadcastController.QUALITY_THUMBNAIL, BroadcastController.QUALITY_FULL))));
        }, durationMs);
    }

    @Test
    public void listenerBufferCountsThePlayingSegment() {
        // a link of twice the full tile's bitrate: the buffer ahead (the rest of the playing
        // segment, the announced one and the unannounced ones) leaves time to fetch it
        final Sim sim = runFullTile(6_000_000, 150, 30_000);
        assertEquals("abandons", 0, sim.abandons);
        int full = 0;
        for (int quality : sim.videoQualities) {
            if (quality == BroadcastController.QUALITY_FULL) {
                full++;
            }
        }
        assertTrue("full " + full + " of " + sim.videoQualities.size(), full >= sim.videoQualities.size() - 1);
    }

    @Test
    public void listenerAbandonDoesNotInflateTheEstimate() {
        // a link below the full tile's bitrate: after an abandon the estimate stays near the
        // link, the tile never goes back to full
        final Sim sim = runFullTile(2_000_000, 60, 60_000);
        int full = 0;
        for (int quality : sim.requestsAfterAbandon) {
            if (quality == BroadcastController.QUALITY_FULL) {
                full++;
            }
        }
        assertEquals("full requests after the abandon: " + sim.requestsAfterAbandon, 0, full);
        assertTrue("stalls " + sim.controller.getStallCount(), sim.controller.getStallCount() <= 1);
    }

    @Test
    public void listenerAnnouncesPlaysAhead() {
        final Sim sim = run(s -> s.listener = true, 15_000);
        // each play is announced before its host time: the core needs it in advance
        for (int i = 1; i < sim.plays.size(); i++) {
            assertTrue(sim.plays.get(i)[1] > sim.plays.get(i - 1)[1]);
        }
    }

    @Test
    public void listenerNotReadyBurstRecovers() {
        final Sim sim = run(s -> {
            s.listener = true;
            s.notReadyFrom = s.now + 8000;
            s.notReadyUntil = s.now + 10_000;
        }, 25_000);
        assertTrue("plays after the burst", sim.plays.get(sim.plays.size() - 1)[1] > sim.now - 2000);
        assertTrue("gaps " + totalPlayGapsMs(sim), totalPlayGapsMs(sim) < 2500);
    }

    @Test
    public void listenerResyncKeepsPlaying() {
        final Sim sim = run(s -> {
            s.listener = true;
            s.resyncAt = s.now + 12_000;
        }, 25_000);
        assertTrue("plays after the resync", sim.plays.get(sim.plays.size() - 1)[1] > sim.now - 2000);
    }

    @Test
    public void liveSyncPositionFollowsHls() {
        final Sim sim = new Sim();
        final BroadcastController controller = new BroadcastController(sim);
        assertEquals(97_000, controller.liveSyncPosition(100_000));
    }
}
