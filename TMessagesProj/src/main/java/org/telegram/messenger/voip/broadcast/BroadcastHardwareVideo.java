package org.telegram.messenger.voip.broadcast;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaDataSource;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Surface;

import org.telegram.messenger.broadcast.BroadcastController;
import org.telegram.messenger.broadcast.BroadcastPartHeader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.voip.NativeInstance;
import org.telegram.messenger.voip.VideoCapturerDevice;
import org.webrtc.EglBase;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.VideoSink;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Listener-format broadcast tiles decoded by the platform's hardware decoder:
 * each tile's MediaCodec renders into a SurfaceTexture, and the frames reach the
 * sink the call UI registered for the endpoint as textures, with no copy. The
 * tiles follow the controller's plays, the same ones the audio core gets, on the
 * same clock (System.nanoTime()). At most MAX_TILES tiles with a ceiling of
 * medium or more decode here; the rest, and any endpoint whose codec fails, go
 * to the native software decoder.
 */
final class BroadcastHardwareVideo {

    private static final String TAG = "[BroadcastHwVideo] ";
    private static final int MAX_TILES = 4;
    private static final int TICK_MS = 16;
    private static final long TIMEOUT_US = 0;

    private final NativeInstance instance;
    private final Map<String, Tile> tiles = new ConcurrentHashMap<>();
    /** Endpoints whose hardware decoding failed: software for the rest of the session. */
    private final Set<String> softwareEndpoints = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private volatile Set<String> hardwareEndpoints = Collections.emptySet();
    /** The controller's plays: {timestampMs, startMs, offsetMs}. */
    private final CopyOnWriteArrayList<long[]> plays = new CopyOnWriteArrayList<>();
    private volatile boolean released;

    // A tile changes decoder at a segment boundary (session thread): the parts already handed to
    // one decoder play out there, so the two never draw the same segment and nothing is dropped.
    /** The newest segment each endpoint had decoded in software. */
    private final Map<String, Long> lastSoftwareTimestamp = new HashMap<>();
    /** The newest segment each tile has. */
    private final Map<String, Long> lastHardwareTimestamp = new HashMap<>();
    /** The first segment a tile takes: the one after what software already has. */
    private final Map<String, Long> hardwareFrom = new HashMap<>();
    /** Tiles moved to software while still requested: they play out their parts, then go. */
    private final Set<String> retiring = new HashSet<>();

    BroadcastHardwareVideo(NativeInstance instance) {
        this.instance = instance;
    }

    private static long nowMs() {
        return System.nanoTime() / 1_000_000L;
    }

    // region Session thread

    /** The tiles the UI shows: the largest ones with a ceiling of medium or more decode in hardware. */
    void setRequests(List<BroadcastController.VideoChannelRequest> requests) {
        final ArrayList<BroadcastController.VideoChannelRequest> sorted = new ArrayList<>(requests);
        Collections.sort(sorted, (a, b) -> Integer.compare(b.maxQuality, a.maxQuality));
        final HashSet<String> chosen = new HashSet<>();
        for (BroadcastController.VideoChannelRequest request : sorted) {
            if (chosen.size() >= MAX_TILES) {
                break;
            }
            if (request.maxQuality >= BroadcastController.QUALITY_MEDIUM && !softwareEndpoints.contains(request.endpointId)) {
                chosen.add(request.endpointId);
            }
        }
        final HashSet<String> requested = new HashSet<>();
        for (BroadcastController.VideoChannelRequest request : requests) {
            requested.add(request.endpointId);
        }
        for (String endpointId : chosen) {
            if (!hardwareEndpoints.contains(endpointId)) {
                final Long software = lastSoftwareTimestamp.get(endpointId);
                hardwareFrom.put(endpointId, software != null ? software + 1 : Long.MIN_VALUE);
                retiring.remove(endpointId);
            }
        }
        hardwareEndpoints = chosen;
        for (String endpointId : new ArrayList<>(tiles.keySet())) {
            if (chosen.contains(endpointId)) {
                continue;
            }
            if (requested.contains(endpointId)) {
                retiring.add(endpointId);
            } else {
                // no longer shown: nothing to play out
                retire(endpointId);
            }
        }
        for (String endpointId : new ArrayList<>(lastSoftwareTimestamp.keySet())) {
            if (!requested.contains(endpointId)) {
                lastSoftwareTimestamp.remove(endpointId);
            }
        }
    }

    private void retire(String endpointId) {
        retiring.remove(endpointId);
        lastHardwareTimestamp.remove(endpointId);
        hardwareFrom.remove(endpointId);
        releaseTile(endpointId);
    }

    private boolean takesHere(long timestampMs, String endpointId) {
        if (hardwareEndpoints.contains(endpointId) && !softwareEndpoints.contains(endpointId)) {
            final Long from = hardwareFrom.get(endpointId);
            return from == null || timestampMs >= from;
        }
        // a retiring tile still takes a segment it has (delivered again at another quality)
        final Long last = lastHardwareTimestamp.get(endpointId);
        return retiring.contains(endpointId) && tiles.containsKey(endpointId) && last != null && timestampMs <= last;
    }

    /** True when the part is taken here; false when it goes to the native software decoder. */
    boolean deliver(long timestampMs, BroadcastController.VideoPart part) {
        if (released || !takesHere(timestampMs, part.endpointId)) {
            lastSoftwareTimestamp.merge(part.endpointId, timestampMs, Math::max);
            return false;
        }
        final BroadcastPartHeader header = BroadcastPartHeader.parse(part.data, part.length);
        if (header == null || header.sliceLength <= 0) {
            lastSoftwareTimestamp.merge(part.endpointId, timestampMs, Math::max);
            return false;
        }
        lastHardwareTimestamp.merge(part.endpointId, timestampMs, Math::max);
        Tile tile = tiles.get(part.endpointId);
        if (tile == null) {
            tile = new Tile(part.endpointId);
            tiles.put(part.endpointId, tile);
        }
        final byte[] slice = Arrays.copyOfRange(part.data, header.sliceOffset, header.sliceOffset + header.sliceLength);
        tile.deliver(timestampMs, slice, header.rotation);
        return true;
    }

    void play(long timestampMs, long hostTimeMs, int offsetMs) {
        plays.add(new long[]{timestampMs, hostTimeMs, offsetMs});
        // keep the play in effect and the ones after it
        final long now = nowMs();
        while (plays.size() > 2 && plays.get(1)[1] <= now) {
            plays.remove(0);
        }
        // a retiring tile goes once the playhead is past its last segment
        final long[] current = currentPlay(now);
        if (current != null) {
            for (String endpointId : new ArrayList<>(retiring)) {
                final Long last = lastHardwareTimestamp.get(endpointId);
                if (last == null || current[0] > last) {
                    retire(endpointId);
                }
            }
        }
    }

    void release() {
        released = true;
        for (String endpointId : new ArrayList<>(tiles.keySet())) {
            releaseTile(endpointId);
        }
        plays.clear();
    }

    // endregion

    private void releaseTile(String endpointId) {
        final Tile tile = tiles.remove(endpointId);
        if (tile != null) {
            tile.release();
        }
    }

    private void fallBack(String endpointId, Throwable error) {
        if (BuildVars.LOGS_ENABLED) {
            FileLog.e(TAG + endpointId + " falls back to software", error);
        }
        softwareEndpoints.add(endpointId);
        final HashSet<String> chosen = new HashSet<>(hardwareEndpoints);
        chosen.remove(endpointId);
        hardwareEndpoints = chosen;
        releaseTile(endpointId);
    }

    /** The play in effect now, or null before the first one starts. */
    private long[] currentPlay(long now) {
        long[] current = null;
        for (long[] play : plays) {
            if (play[1] <= now) {
                current = play;
            } else {
                break;
            }
        }
        return current;
    }

    private static String findHardwareDecoder(String mime) {
        final MediaCodecInfo[] infos = new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
        for (MediaCodecInfo info : infos) {
            if (info.isEncoder()) {
                continue;
            }
            boolean supports = false;
            for (String type : info.getSupportedTypes()) {
                if (type.equalsIgnoreCase(mime)) {
                    supports = true;
                    break;
                }
            }
            if (!supports) {
                continue;
            }
            final boolean hardware;
            if (Build.VERSION.SDK_INT >= 29) {
                hardware = info.isHardwareAccelerated();
            } else {
                final String name = info.getName().toLowerCase();
                hardware = !name.startsWith("omx.google.") && !name.startsWith("c2.android.") && !name.contains(".sw.");
            }
            if (hardware) {
                return info.getName();
            }
        }
        return null;
    }

    private static final class ByteDataSource extends MediaDataSource {
        private final byte[] data;

        ByteDataSource(byte[] data) {
            this.data = data;
        }

        @Override
        public int readAt(long position, byte[] buffer, int offset, int size) {
            if (position >= data.length) {
                return -1;
            }
            final int count = (int) Math.min(size, data.length - position);
            System.arraycopy(data, (int) position, buffer, offset, count);
            return count;
        }

        @Override
        public long getSize() {
            return data.length;
        }

        @Override
        public void close() {
        }
    }

    private static final class Part {
        final byte[] data;
        final int rotation;

        Part(byte[] data, int rotation) {
            this.data = data;
            this.rotation = rotation;
        }
    }

    /** One endpoint's decoder; everything but deliver() and release() runs on its own thread. */
    private final class Tile {
        final String endpointId;
        final HandlerThread thread;
        final Handler handler;
        SurfaceTextureHelper textureHelper;
        Surface surface;

        final TreeMap<Long, Part> parts = new TreeMap<>();
        MediaCodec codec;
        String codecMime;
        int codecWidth;
        int codecHeight;
        ByteBuffer codecCsd0;
        ByteBuffer codecCsd1;

        long currentTimestampMs = -1;
        MediaExtractor extractor;
        boolean inputDone;
        long firstPtsUs = -1;
        boolean renderedInPart;
        final ArrayDeque<long[]> pendingOutputs = new ArrayDeque<>();   // {index, ptsUs}
        final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean ticking;
        boolean closed;

        Tile(String endpointId) {
            this.endpointId = endpointId;
            thread = new HandlerThread("BroadcastTile");
            thread.start();
            handler = new Handler(thread.getLooper());
            handler.post(this::setUp);
        }

        private void setUp() {
            try {
                final EglBase eglBase = VideoCapturerDevice.getEglBase();
                textureHelper = SurfaceTextureHelper.create("BroadcastTileTexture", eglBase != null ? eglBase.getEglBaseContext() : null);
                if (textureHelper == null) {
                    throw new IllegalStateException("no SurfaceTextureHelper");
                }
                surface = new Surface(textureHelper.getSurfaceTexture());
                textureHelper.startListening(frame -> {
                    final VideoSink sink = instance.getIncomingVideoSink(endpointId);
                    if (sink != null) {
                        sink.onFrame(frame);
                    }
                });
            } catch (Throwable e) {
                fallBack(endpointId, e);
            }
        }

        void deliver(long timestampMs, byte[] slice, int rotation) {
            handler.post(() -> {
                if (closed) {
                    return;
                }
                parts.put(timestampMs, new Part(slice, rotation));
                if (timestampMs == currentTimestampMs) {
                    // re-delivered at another quality: start it over from the current time
                    currentTimestampMs = -1;
                }
                ensureTicking();
            });
        }

        void release() {
            handler.post(() -> {
                closed = true;
                handler.removeCallbacksAndMessages(null);
                closePart();
                releaseCodec();
                if (textureHelper != null) {
                    textureHelper.stopListening();
                    textureHelper.dispose();
                    textureHelper = null;
                }
                if (surface != null) {
                    surface.release();
                    surface = null;
                }
                thread.quitSafely();
            });
        }

        private void ensureTicking() {
            if (!ticking && !closed) {
                ticking = true;
                handler.postDelayed(this::tick, TICK_MS);
            }
        }

        private void tick() {
            ticking = false;
            if (closed || surface == null) {
                return;
            }
            try {
                step();
            } catch (Throwable e) {
                fallBack(endpointId, e);
                return;
            }
            if (!parts.isEmpty()) {
                ensureTicking();
            }
        }

        private void step() throws Exception {
            final long now = nowMs();
            final long[] play = currentPlay(now);
            if (play == null) {
                return;
            }
            final long playTimestamp = play[0];
            // played-out parts go
            while (!parts.isEmpty() && parts.firstKey() < playTimestamp) {
                parts.pollFirstEntry();
            }
            final Part part = parts.get(playTimestamp);
            if (part == null) {
                return;
            }
            if (currentTimestampMs != playTimestamp) {
                openPart(playTimestamp, part);
            }
            final double seconds = (now - play[1]) / 1000.0 + play[2] / 1000.0;
            feedInput();
            drainOutput(seconds);
        }

        private void openPart(long timestampMs, Part part) throws Exception {
            closePart();
            extractor = new MediaExtractor();
            extractor.setDataSource(new ByteDataSource(part.data));
            int track = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                final MediaFormat candidate = extractor.getTrackFormat(i);
                final String mime = candidate.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    track = i;
                    format = candidate;
                    break;
                }
            }
            if (track < 0) {
                // a part without video yields no frames and leaves the tile alone
                currentTimestampMs = timestampMs;
                inputDone = true;
                return;
            }
            extractor.selectTrack(track);
            final String mime = format.getString(MediaFormat.KEY_MIME);
            final int width = format.getInteger(MediaFormat.KEY_WIDTH);
            final int height = format.getInteger(MediaFormat.KEY_HEIGHT);
            final ByteBuffer csd0 = format.containsKey("csd-0") ? format.getByteBuffer("csd-0") : null;
            final ByteBuffer csd1 = format.containsKey("csd-1") ? format.getByteBuffer("csd-1") : null;
            // the codec stays while consecutive parts have the same parameters; flushed between them
            if (codec != null && mime.equals(codecMime) && width == codecWidth && height == codecHeight && sameBuffer(csd0, codecCsd0) && sameBuffer(csd1, codecCsd1)) {
                codec.flush();
            } else {
                releaseCodec();
                final String name = findHardwareDecoder(mime);
                if (name == null) {
                    throw new IllegalStateException("no hardware decoder for " + mime);
                }
                codec = MediaCodec.createByCodecName(name);
                codec.configure(format, surface, null, 0);
                codec.start();
                codecMime = mime;
                codecWidth = width;
                codecHeight = height;
                codecCsd0 = csd0;
                codecCsd1 = csd1;
                textureHelper.setTextureSize(width, height);
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.d(TAG + endpointId + ": " + name + " " + width + "x" + height);
                }
            }
            textureHelper.setFrameRotation(part.rotation);
            pendingOutputs.clear();
            inputDone = false;
            renderedInPart = false;
            firstPtsUs = extractor.getSampleTime();
            currentTimestampMs = timestampMs;
        }

        private void feedInput() {
            if (codec == null || extractor == null) {
                return;
            }
            while (!inputDone) {
                final int index = codec.dequeueInputBuffer(TIMEOUT_US);
                if (index < 0) {
                    return;
                }
                final ByteBuffer buffer = codec.getInputBuffer(index);
                final int size = buffer != null ? extractor.readSampleData(buffer, 0) : -1;
                if (size < 0) {
                    codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    inputDone = true;
                } else {
                    codec.queueInputBuffer(index, 0, size, extractor.getSampleTime(), 0);
                    extractor.advance();
                }
            }
        }

        /**
         * The frame for `seconds` into the part, as the old engine picked it: the
         * latest whose pts is at or before it; the first before its pts.
         */
        private void drainOutput(double seconds) {
            if (codec == null) {
                return;
            }
            while (true) {
                final int index = codec.dequeueOutputBuffer(info, TIMEOUT_US);
                if (index >= 0) {
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 && info.size == 0) {
                        codec.releaseOutputBuffer(index, false);
                    } else {
                        pendingOutputs.addLast(new long[]{index, info.presentationTimeUs});
                    }
                } else if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    final MediaFormat output = codec.getOutputFormat();
                    int width = output.getInteger(MediaFormat.KEY_WIDTH);
                    int height = output.getInteger(MediaFormat.KEY_HEIGHT);
                    if (output.containsKey("crop-right") && output.containsKey("crop-left")) {
                        width = output.getInteger("crop-right") - output.getInteger("crop-left") + 1;
                    }
                    if (output.containsKey("crop-bottom") && output.containsKey("crop-top")) {
                        height = output.getInteger("crop-bottom") - output.getInteger("crop-top") + 1;
                    }
                    textureHelper.setTextureSize(width, height);
                } else if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    break;
                }
            }
            if (pendingOutputs.isEmpty()) {
                return;
            }
            final long targetUs = (firstPtsUs >= 0 ? firstPtsUs : pendingOutputs.peekFirst()[1]) + (long) (seconds * 1_000_000);
            long[] chosen = null;
            while (!pendingOutputs.isEmpty() && pendingOutputs.peekFirst()[1] <= targetUs) {
                if (chosen != null) {
                    codec.releaseOutputBuffer((int) chosen[0], false);
                }
                chosen = pendingOutputs.pollFirst();
            }
            if (chosen == null && !renderedInPart) {
                // before the first pts: the first frame
                chosen = pendingOutputs.pollFirst();
            }
            if (chosen != null) {
                codec.releaseOutputBuffer((int) chosen[0], true);
                renderedInPart = true;
            }
        }

        private void closePart() {
            if (extractor != null) {
                extractor.release();
                extractor = null;
            }
            currentTimestampMs = -1;
        }

        private void releaseCodec() {
            pendingOutputs.clear();
            if (codec != null) {
                try {
                    codec.stop();
                } catch (Throwable ignore) {
                }
                codec.release();
                codec = null;
            }
            codecMime = null;
        }

        private boolean sameBuffer(ByteBuffer a, ByteBuffer b) {
            if (a == null || b == null) {
                return a == b;
            }
            return a.equals(b);
        }
    }
}
