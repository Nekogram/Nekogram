package org.telegram.utils.roundvideo;

import org.telegram.tlgen.*;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * Compiled display metadata of a video message: the state as a pure function of the playback
 * time, so seeking and looping need nothing extra. Each property keeps its own keyframes, and a
 * transition starts from wherever the property is at that moment, also in the middle of an
 * earlier transition.
 */
public final class RoundVideoTimeline {

    public static final int MAX_EVENTS = 1024;
    /** Duration of a non-instant event, the swap's aside; it starts at the event's pts. */
    public static final long TRANSITION_MS = 300;
    /** Timebase assumed when the video has not told its own yet. */
    public static final int DEFAULT_TIMEBASE = 30;

    private static final int SHAPE = 0;
    private static final int PRIMARY = 1;
    private static final int SECONDARY = 2;
    private static final int HAS_SECONDARY = 3;
    private static final int SWAPPED = 4;
    private static final int PIP = 5;
    private static final int PIP_POSITION = 6;
    private static final int CHANNELS = 7;

    public final int frameWidth, frameHeight, timebase;
    private final Channel[] channels = new Channel[CHANNELS];
    private final long lastEventMs;
    private final float trackScale;
    /** Constructor scratch: side of the largest mapped track in frame pixels. */
    private float largestTrack;

    /** Scratch of the constructor only: after it the timeline is immutable and may be evaluated from any thread. */
    private final float[] scalar = new float[1];

    /**
     * Returns null when the metadata is absent, empty, or larger than the server allows;
     * the message is then a plain round. Events of an unknown or broken structure are skipped.
     */
    public static RoundVideoTimeline compile(TLGen_VideoMessageDisplayMetadata metadata, int frameWidth, int frameHeight, int timebase) {
        if (metadata == null || metadata.events == null || metadata.events.isEmpty() || metadata.events.size() > MAX_EVENTS) {
            return null;
        }
        return new RoundVideoTimeline(metadata.events, frameWidth, frameHeight, timebase);
    }

    private RoundVideoTimeline(ArrayList<TLGen_VideoMessageTrackEvent> source, int frameWidth, int frameHeight, int timebase) {
        this.frameWidth = frameWidth;
        this.frameHeight = frameHeight;
        this.timebase = timebase > 0 ? timebase : DEFAULT_TIMEBASE;

        final float[] defaultShape = new float[RoundVideoShapes.COUNT];
        defaultShape[RoundVideoShapes.CIRCLE] = 1;
        final RoundVideoState.Layer square = new RoundVideoState.Layer();
        centredSquare(frameWidth, frameHeight, square);
        channels[SHAPE] = new Channel(defaultShape, false);
        channels[PRIMARY] = new Channel(new float[]{square.srcLeft, square.srcTop, square.srcRight, square.srcBottom}, false);
        channels[SECONDARY] = new Channel(new float[4], false);
        channels[HAS_SECONDARY] = new Channel(new float[1], false);
        channels[SWAPPED] = new Channel(new float[1], true);
        channels[PIP] = new Channel(new float[1], false);
        channels[PIP_POSITION] = new Channel(cornerPosition(false, false, new float[2]), false);

        final TLGen_VideoMessageTrackEvent[] events = new TLGen_VideoMessageTrackEvent[source.size()];
        int count = 0;
        for (TLGen_VideoMessageTrackEvent event : source) {
            if (event != null && event.data != null) {
                events[count++] = event;
            }
        }
        // Stable, so events sharing a pts keep their order and the later one wins.
        Arrays.sort(events, 0, count, (a, b) -> Long.compare(a.pts, b.pts));

        long last = 0;
        final float[] value = new float[4];
        for (int i = 0; i < count; i++) {
            final TLGen_VideoMessageTrackEvent event = events[i];
            final long time = ptsToMs(Math.max(0, event.pts));
            final long duration = event.instant ? 0 : TRANSITION_MS;
            if (apply(event.data, time, duration, value)) {
                last = Math.max(last, time + (duration > 0 ? Math.max(duration, RoundVideoDualLayout.SWAP_DURATION_MS) : 0));
            }
        }
        lastEventMs = last;
        final int frameSide = Math.min(frameWidth, frameHeight);
        trackScale = largestTrack > 0 && frameSide > 0 ? Math.min(1, largestTrack / frameSide) : 1;
    }

    private boolean apply(TLGen_VideoMessageTrackEventData data, long time, long duration, float[] value) {
        if (data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap) {
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap map = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap) data;
            if (!normalise(map.primary, value)) {
                return false;
            }
            measureTrack(value);
            channels[PRIMARY].add(time, duration, value);
            final boolean hadSecondary = channels[HAS_SECONDARY].valueAt(time, scalar)[0] > 0;
            if (normalise(map.secondary, value)) {
                measureTrack(value);
                // A window that is not shown yet has no place to move from.
                channels[SECONDARY].add(time, hadSecondary ? duration : 0, value);
                value[0] = 1;
            } else {
                value[0] = 0;
            }
            channels[HAS_SECONDARY].add(time, duration, value);
            return true;
        } else if (data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout) {
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout layout = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout) data;
            value[0] = layout.swapped ? 1 : 0;
            channels[SWAPPED].add(time, duration > 0 ? RoundVideoDualLayout.SWAP_DURATION_MS : 0, value);
            value[0] = layout.pip ? 1 : 0;
            channels[PIP].add(time, duration, value);
            return true;
        } else if (data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape) {
            final int shape = shapeOf(((TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape) data).shape);
            if (shape < 0) {
                return false;
            }
            final float[] weights = new float[RoundVideoShapes.COUNT];
            weights[shape] = 1;
            channels[SHAPE].add(time, duration, weights);
            return true;
        } else if (data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove) {
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove move = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove) data;
            // The window centre in the message, whose pixels are those of the track shown over the whole
            // message at that moment: the secondary one while the layout is swapped.
            final boolean swapped = channels[SWAPPED].target(scalar)[0] > 0.5f && channels[HAS_SECONDARY].target(scalar)[0] > 0;
            final float[] rect = channels[swapped ? SECONDARY : PRIMARY].target(value);
            final float side = Math.min((rect[2] - rect[0]) * frameWidth, (rect[3] - rect[1]) * frameHeight);
            if (!(side > 0)) {
                return false;
            }
            final float[] position = {move.x / 10f / side, move.y / 10f / side};
            channels[PIP_POSITION].add(time, duration, position);
            return true;
        } else if (data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner) {
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner corner = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner) data;
            channels[PIP_POSITION].add(time, duration, cornerPosition(corner.left, corner.bottom, new float[2]));
            return true;
        }
        return false;
    }

    private static int shapeOf(TLGen_VideoMessageShape shape) {
        if (shape == TLGen_VideoMessageShape.videoMessageShapeCircle) {
            return RoundVideoShapes.CIRCLE;
        } else if (shape == TLGen_VideoMessageShape.videoMessageShapeHeart) {
            return RoundVideoShapes.HEART;
        } else if (shape == TLGen_VideoMessageShape.videoMessageShapeHexagon) {
            return RoundVideoShapes.HEXAGON;
        } else if (shape == TLGen_VideoMessageShape.videoMessageShapeSquircle) {
            return RoundVideoShapes.SQUIRCLE;
        }
        return -1;
    }

    /** Track rect (tenths of a frame pixel) to left, top, right, bottom in 0..1 of the frame, clipped to it. */
    private boolean normalise(TLGen_VideoMessageMappedTrack track, float[] out) {
        if (track == null || track.rect == null || track.rect.w <= 0 || track.rect.h <= 0 || frameWidth <= 0 || frameHeight <= 0) {
            return false;
        }
        final float w = frameWidth * 10f, h = frameHeight * 10f;
        out[0] = clamp(track.rect.x / w);
        out[1] = clamp(track.rect.y / h);
        out[2] = clamp(((long) track.rect.x + track.rect.w) / w);
        out[3] = clamp(((long) track.rect.y + track.rect.h) / h);
        return out[2] > out[0] && out[3] > out[1];
    }

    /** A layer shows the centred square of its rect, so a track carries as many pixels as the rect's shorter side. */
    private void measureTrack(float[] rect) {
        largestTrack = Math.max(largestTrack, Math.min((rect[2] - rect[0]) * frameWidth, (rect[3] - rect[1]) * frameHeight));
    }

    private static float[] cornerPosition(boolean left, boolean bottom, float[] out) {
        final int corner = RoundVideoDualLayout.corner(left, bottom);
        out[0] = RoundVideoDualLayout.cornerX(corner, RoundVideoDualLayout.PIP_DISTANCE);
        out[1] = RoundVideoDualLayout.cornerY(corner, RoundVideoDualLayout.PIP_DISTANCE);
        return out;
    }

    static void centredSquare(int frameWidth, int frameHeight, RoundVideoState.Layer out) {
        if (frameWidth <= 0 || frameHeight <= 0) {
            out.srcLeft = out.srcTop = 0;
            out.srcRight = out.srcBottom = 1;
            return;
        }
        final float side = Math.min(frameWidth, frameHeight);
        final float x = (frameWidth - side) / 2f / frameWidth, y = (frameHeight - side) / 2f / frameHeight;
        out.srcLeft = x;
        out.srcTop = y;
        out.srcRight = 1 - x;
        out.srcBottom = 1 - y;
    }

    /** Pts in ticks of the video track to milliseconds; pts past what milliseconds can hold are clamped. */
    public long ptsToMs(long pts) {
        return Math.min(pts, Long.MAX_VALUE / 1000) * 1000 / timebase;
    }

    /**
     * The largest track's side over the frame's shorter side, at most 1: tracks packed into one frame
     * carry fewer pixels than the frame, and an output bigger than the largest of them only upscales.
     * 1 when no track is mapped.
     */
    public float getTrackScale() {
        return trackScale;
    }

    /** Time after which the state no longer changes. */
    public long getLastEventMs() {
        return lastEventMs;
    }

    /** State at {@code timeMs} of the video. Allocates nothing; safe on any thread with its own {@code out}. */
    public void evaluate(long timeMs, RoundVideoState out) {
        final float[] shape = out.shape;
        final float[] primary = out.scratchPrimary, secondary = out.scratchSecondary, scalar = out.scratchScalar;
        final float[] pipPosition = out.scratchPip, window = out.scratchWindow;
        channels[SHAPE].valueAt(timeMs, shape);
        channels[PRIMARY].valueAt(timeMs, primary);
        channels[SECONDARY].valueAt(timeMs, secondary);
        final float has = channels[HAS_SECONDARY].valueAt(timeMs, scalar)[0];
        final float swap = channels[SWAPPED].valueAt(timeMs, scalar)[0];
        final float pip = channels[PIP].valueAt(timeMs, scalar)[0];
        channels[PIP_POSITION].valueAt(timeMs, pipPosition);

        final RoundVideoState.Layer first = out.layers[RoundVideoState.PRIMARY], second = out.layers[RoundVideoState.SECONDARY];
        setSource(first, primary);
        setSource(second, secondary);
        out.clearDraws();
        if (has <= 0) {
            fill(first, shape);
            second.size = 0;
            out.addDraw(RoundVideoState.PRIMARY, 1);
            return;
        }
        RoundVideoDualLayout.window(pipPosition[0], pipPosition[1], pip, window);
        if (swap <= SWAP_EPSILON) {
            fill(first, shape);
            place(second, window, shape, 0);
            out.addDraw(RoundVideoState.PRIMARY, 1);
            if (pip > SWAP_EPSILON) {
                out.addDraw(RoundVideoState.SECONDARY, has);
            }
        } else if (swap >= 1 - SWAP_EPSILON) {
            fill(second, shape);
            place(first, window, shape, 0);
            out.addDraw(RoundVideoState.SECONDARY, 1);
            if (pip > SWAP_EPSILON) {
                out.addDraw(RoundVideoState.PRIMARY, 1);
            }
        } else {
            final float[] grower = out.scratchGrower, shrinker = out.scratchShrinker;
            RoundVideoDualLayout.swap(swap, window[0], window[1], window[2], grower, shrinker);
            place(second, grower, shape, swap);
            place(first, shrinker, shape, 1 - swap);
            final float fade = RoundVideoDualLayout.swapLayerFade(swap);
            if (fade > 0) {
                out.addDraw(RoundVideoState.SECONDARY, 1);
            }
            out.addDraw(RoundVideoState.PRIMARY, 1);
            if (fade < 1) {
                out.addDraw(RoundVideoState.SECONDARY, 1 - fade);
            }
        }
    }

    private static final float SWAP_EPSILON = 0.001f;

    private static void setSource(RoundVideoState.Layer layer, float[] src) {
        layer.srcLeft = src[0];
        layer.srcTop = src[1];
        layer.srcRight = src[2];
        layer.srcBottom = src[3];
    }

    /** The picture over the whole message, in the main shape. */
    private static void fill(RoundVideoState.Layer layer, float[] shape) {
        layer.cx = layer.cy = 0.5f;
        layer.size = 1;
        layer.setShape(shape, 1);
        layer.window = 0;
    }

    /** A circle at {@code circle} (centre, radius) turned {@code morph} of the way into the main shape. */
    private static void place(RoundVideoState.Layer layer, float[] circle, float[] shape, float morph) {
        layer.cx = circle[0];
        layer.cy = circle[1];
        layer.size = circle[2] * 2;
        layer.setShape(shape, morph);
        layer.window = 1 - morph;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    /** cubic-bezier(0.25, 0.1, 0.25, 1), the app's default curve. */
    static float ease(float t) {
        return cubicBezier(t, 0.25f, 0.1f, 0.25f, 1f);
    }

    /** The CSS cubic-bezier(x1, y1, x2, y2) timing curve at {@code t}. */
    static float cubicBezier(float t, float x1, float y1, float x2, float y2) {
        if (t <= 0) {
            return 0;
        } else if (t >= 1) {
            return 1;
        }
        float u = t;
        for (int i = 0; i < 8; i++) {
            final float x = bezier(u, x1, x2) - t;
            final float dx = bezierSlope(u, x1, x2);
            if (Math.abs(x) < 1e-5f || dx == 0) {
                break;
            }
            u = Math.max(0, Math.min(1, u - x / dx));
        }
        return bezier(u, y1, y2);
    }

    private static float bezier(float u, float p1, float p2) {
        final float v = 1 - u;
        return 3 * v * v * u * p1 + 3 * v * u * u * p2 + u * u * u;
    }

    private static float bezierSlope(float u, float p1, float p2) {
        final float v = 1 - u;
        return 3 * v * v * p1 + 6 * v * u * (p2 - p1) + 3 * u * u * (1 - p2);
    }

    /** Keyframes of one property with {@code dims} components. */
    private static final class Channel {
        final int dims;
        final float[] initial;
        /** Whether transitions follow the swap's curve rather than the default one. */
        final boolean swapCurve;
        long[] start = new long[4];
        long[] duration = new long[4];
        float[] from, to;
        int count;

        Channel(float[] initial, boolean swapCurve) {
            this.dims = initial.length;
            this.initial = initial;
            this.swapCurve = swapCurve;
            from = new float[4 * dims];
            to = new float[4 * dims];
        }

        void add(long time, long dur, float[] target) {
            if (count == start.length) {
                final int capacity = count * 2;
                start = Arrays.copyOf(start, capacity);
                duration = Arrays.copyOf(duration, capacity);
                from = Arrays.copyOf(from, capacity * dims);
                to = Arrays.copyOf(to, capacity * dims);
            }
            final float[] current = new float[Math.max(dims, 1)];
            valueAt(time, current);
            System.arraycopy(current, 0, from, count * dims, dims);
            System.arraycopy(target, 0, to, count * dims, dims);
            start[count] = time;
            duration[count] = dur;
            count++;
        }

        /** The value the latest keyframe heads to, or the initial one. */
        float[] target(float[] out) {
            if (count == 0) {
                System.arraycopy(initial, 0, out, 0, dims);
            } else {
                System.arraycopy(to, (count - 1) * dims, out, 0, dims);
            }
            return out;
        }

        float[] valueAt(long time, float[] out) {
            int lo = 0, hi = count - 1, k = -1;
            while (lo <= hi) {
                final int mid = (lo + hi) >>> 1;
                if (start[mid] <= time) {
                    k = mid;
                    lo = mid + 1;
                } else {
                    hi = mid - 1;
                }
            }
            if (k < 0) {
                System.arraycopy(initial, 0, out, 0, dims);
                return out;
            }
            final float t = duration[k] <= 0 ? 1 : (float) (time - start[k]) / duration[k];
            final float p = swapCurve ? RoundVideoDualLayout.swapEase(t) : ease(t);
            final int o = k * dims;
            for (int i = 0; i < dims; i++) {
                out[i] = from[o + i] + (to[o + i] - from[o + i]) * p;
            }
            return out;
        }
    }
}
