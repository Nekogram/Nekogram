package org.telegram.utils.roundvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.tlgen.*;

public class RoundVideoTimelineTest {

    private static final float EPS = 1e-4f;

    private static TLGen_VideoMessageMappedTrack track(int x, int y, int w, int h) {
        final TLGen_VideoMessageMappedTrack track = new TLGen_VideoMessageMappedTrack();
        track.rect = new TLGen_Rect();
        track.rect.x = x;
        track.rect.y = y;
        track.rect.w = w;
        track.rect.h = h;
        return track;
    }

    private static TLGen_VideoMessageTrackEvent event(long pts, boolean instant, TLGen_VideoMessageTrackEventData data) {
        final TLGen_VideoMessageTrackEvent event = new TLGen_VideoMessageTrackEvent();
        event.pts = pts;
        event.instant = instant;
        event.data = data;
        return event;
    }

    private static TLGen_VideoMessageTrackEventData map(TLGen_VideoMessageMappedTrack primary, TLGen_VideoMessageMappedTrack secondary) {
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap map = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap();
        map.primary = primary;
        map.secondary = secondary;
        return map;
    }

    private static TLGen_VideoMessageTrackEventData shape(TLGen_VideoMessageShape shape) {
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape data = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape();
        data.shape = shape;
        return data;
    }

    private static TLGen_VideoMessageTrackEventData layout(boolean swapped, boolean pip) {
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout data = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout();
        data.swapped = swapped;
        data.pip = pip;
        return data;
    }

    private static TLGen_VideoMessageTrackEventData corner(boolean left, boolean bottom) {
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner data = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner();
        data.left = left;
        data.bottom = bottom;
        return data;
    }

    private static TLGen_VideoMessageDisplayMetadata metadata(TLGen_VideoMessageTrackEvent... events) {
        final TLGen_VideoMessageDisplayMetadata metadata = new TLGen_VideoMessageDisplayMetadata();
        for (TLGen_VideoMessageTrackEvent e : events) {
            metadata.events.add(e);
        }
        return metadata;
    }

    private static RoundVideoState at(RoundVideoTimeline timeline, long ms) {
        final RoundVideoState state = new RoundVideoState();
        timeline.evaluate(ms, state);
        return state;
    }

    @Test
    public void absentOrEmptyOrTooLargeIsPlainRound() {
        assertNull(RoundVideoTimeline.compile(null, 640, 640, 30));
        assertNull(RoundVideoTimeline.compile(metadata(), 640, 640, 30));
        final TLGen_VideoMessageDisplayMetadata big = metadata();
        for (int i = 0; i <= RoundVideoTimeline.MAX_EVENTS; i++) {
            big.events.add(event(i, true, layout(false, false)));
        }
        assertNull(RoundVideoTimeline.compile(big, 640, 640, 30));
    }

    /** The example of the specification: frame 640x640, heart at 1 s, pip at 2 s, bottom-left at 3 s. */
    @Test
    public void specificationExample() {
        final RoundVideoTimeline timeline = RoundVideoTimeline.compile(metadata(
                event(0, true, map(track(0, 0, 6400, 6400), null)),
                event(30, false, shape(TLGen_VideoMessageShape.videoMessageShapeHeart)),
                event(60, false, layout(false, true)),
                event(90, false, corner(true, true))
        ), 640, 640, 30);
        assertNotNull(timeline);

        RoundVideoState s = at(timeline, 0);
        assertEquals(1, s.shape[RoundVideoShapes.CIRCLE], EPS);
        final RoundVideoState.Layer main = s.layers[RoundVideoState.PRIMARY];
        assertEquals(0, main.srcLeft, EPS);
        assertEquals(1, main.srcRight, EPS);
        assertEquals(1, main.size, EPS);
        assertEquals(1, s.drawCount);
        assertEquals(RoundVideoState.PRIMARY, s.drawLayer[0]);

        s = at(timeline, 1000 + RoundVideoTimeline.TRANSITION_MS / 2);
        assertTrue(s.shape[RoundVideoShapes.HEART] > 0 && s.shape[RoundVideoShapes.HEART] < 1);
        assertEquals(1, s.shape[RoundVideoShapes.HEART] + s.shape[RoundVideoShapes.CIRCLE], EPS);

        s = at(timeline, 1000 + RoundVideoTimeline.TRANSITION_MS);
        assertEquals(1, s.shape[RoundVideoShapes.HEART], EPS);

        // Without a second track a pip layout shows nothing more.
        s = at(timeline, 5000);
        assertEquals(1, s.layers[RoundVideoState.PRIMARY].size, EPS);
        assertTrue(!s.isDrawn(RoundVideoState.SECONDARY));
    }

    @Test
    public void ptsUsesTimebase() {
        final RoundVideoTimeline timeline = RoundVideoTimeline.compile(metadata(
                event(90000, true, shape(TLGen_VideoMessageShape.videoMessageShapeHexagon))
        ), 640, 640, 90000);
        assertEquals(0, at(timeline, 999).shape[RoundVideoShapes.HEXAGON], EPS);
        assertEquals(1, at(timeline, 1000).shape[RoundVideoShapes.HEXAGON], EPS);
    }

    @Test
    public void eventsAreSortedAndLaterOneWinsAtSamePts() {
        final RoundVideoTimeline timeline = RoundVideoTimeline.compile(metadata(
                event(60, true, shape(TLGen_VideoMessageShape.videoMessageShapeSquircle)),
                event(30, true, shape(TLGen_VideoMessageShape.videoMessageShapeHeart)),
                event(30, true, shape(TLGen_VideoMessageShape.videoMessageShapeHexagon))
        ), 640, 640, 30);
        assertEquals(1, at(timeline, 1500).shape[RoundVideoShapes.HEXAGON], EPS);
        assertEquals(1, at(timeline, 2000).shape[RoundVideoShapes.SQUIRCLE], EPS);
    }

    @Test
    public void interruptedTransitionStartsWhereItIs() {
        final RoundVideoTimeline timeline = RoundVideoTimeline.compile(metadata(
                event(0, false, shape(TLGen_VideoMessageShape.videoMessageShapeHeart)),
                event(3, false, shape(TLGen_VideoMessageShape.videoMessageShapeSquircle))
        ), 640, 640, 30);
        final RoundVideoState before = at(timeline, 99);
        final RoundVideoState after = at(timeline, 100);
        for (int i = 0; i < RoundVideoShapes.COUNT; i++) {
            assertEquals(before.shape[i], after.shape[i], 0.02f);
        }
        assertTrue(after.shape[RoundVideoShapes.HEART] > 0);
        assertEquals(1, at(timeline, 400).shape[RoundVideoShapes.SQUIRCLE], EPS);
    }

    @Test
    public void dualTrackPipAndSwap() {
        // 848x576: primary 576 square on the left, secondary 272 square at its right.
        final RoundVideoTimeline timeline = RoundVideoTimeline.compile(metadata(
                event(0, true, map(track(0, 0, 5760, 5760), track(5760, 0, 2720, 2720))),
                event(0, true, layout(false, true)),
                event(30, true, layout(true, true)),
                event(60, true, corner(true, true))
        ), 848, 576, 30);

        RoundVideoState s = at(timeline, 0);
        RoundVideoState.Layer primary = s.layers[RoundVideoState.PRIMARY];
        RoundVideoState.Layer secondary = s.layers[RoundVideoState.SECONDARY];
        assertEquals(576f / 848, primary.srcRight, EPS);
        assertEquals(272f / 576, secondary.srcBottom, EPS);
        assertEquals(1, primary.size, EPS);
        assertEquals(RoundVideoDualLayout.PIP_RADIUS * 2, secondary.size, EPS);
        assertEquals(1, secondary.window, EPS);
        assertEquals(2, s.drawCount);
        assertEquals(RoundVideoState.PRIMARY, s.drawLayer[0]);
        assertTrue("default corner is top right", secondary.cx > 0.5f && secondary.cy < 0.5f);
        assertEquals(1, secondary.shape[RoundVideoShapes.CIRCLE], EPS);

        s = at(timeline, 1000);
        primary = s.layers[RoundVideoState.PRIMARY];
        secondary = s.layers[RoundVideoState.SECONDARY];
        assertEquals(1, secondary.size, EPS);
        assertEquals(RoundVideoDualLayout.PIP_RADIUS * 2, primary.size, EPS);
        assertEquals(RoundVideoState.SECONDARY, s.drawLayer[0]);

        s = at(timeline, 2000);
        primary = s.layers[RoundVideoState.PRIMARY];
        assertTrue("bottom left", primary.cx < 0.5f && primary.cy > 0.5f);
    }

    @Test
    public void swapMovesBothAlongArcs() {
        final RoundVideoTimeline timeline = RoundVideoTimeline.compile(metadata(
                event(0, true, map(track(0, 0, 4800, 4800), track(4800, 0, 4800, 4800))),
                event(0, true, layout(false, true)),
                event(30, false, layout(true, true))
        ), 960, 480, 30);
        RoundVideoState s = at(timeline, 500);
        assertEquals(RoundVideoState.PRIMARY, s.drawLayer[0]);
        s = at(timeline, 1000 + RoundVideoDualLayout.SWAP_DURATION_MS / 2);
        final RoundVideoState.Layer grower = s.layers[RoundVideoState.SECONDARY];
        final RoundVideoState.Layer shrinker = s.layers[RoundVideoState.PRIMARY];
        assertTrue(grower.size > RoundVideoDualLayout.PIP_RADIUS * 2 && grower.size < 1);
        assertTrue(shrinker.size > RoundVideoDualLayout.PIP_RADIUS * 2 && shrinker.size < 1);
        assertTrue(grower.window > 0 && grower.window < 1);
        assertTrue(s.drawCount >= 2);
        s = at(timeline, 1000 + RoundVideoDualLayout.SWAP_DURATION_MS);
        assertEquals(RoundVideoState.SECONDARY, s.drawLayer[0]);
        assertEquals(1, s.layers[RoundVideoState.SECONDARY].size, EPS);
        assertEquals(RoundVideoDualLayout.PIP_RADIUS * 2, s.layers[RoundVideoState.PRIMARY].size, EPS);
    }

    @Test
    public void brokenEventsAreSkipped() {
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape unknown = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape();
        final RoundVideoTimeline timeline = RoundVideoTimeline.compile(metadata(
                event(0, true, map(track(0, 0, 0, 6400), null)),
                event(0, true, unknown),
                event(0, true, null)
        ), 640, 480, 30);
        final RoundVideoState s = at(timeline, 0);
        assertEquals(1, s.shape[RoundVideoShapes.CIRCLE], EPS);
        // Centred square of a 640x480 frame.
        assertEquals(80f / 640, s.layers[RoundVideoState.PRIMARY].srcLeft, EPS);
        assertEquals(560f / 640, s.layers[RoundVideoState.PRIMARY].srcRight, EPS);
    }

    @Test
    public void shapesFitTheCircle() {
        for (int shape = 0; shape < RoundVideoShapes.COUNT; shape++) {
            float max = 0;
            for (int i = 0; i < RoundVideoShapes.SAMPLES; i++) {
                final float r = RoundVideoShapes.radius(shape, i);
                assertTrue(r > 0.05f);
                max = Math.max(max, r);
            }
            assertEquals("shape " + shape, shape == RoundVideoShapes.HEART ? 0.48f : 0.5f, max, 1e-4f);
        }
        // The heart's notch is on top (y down: the ray at 270°), its tip at the bottom.
        final int up = RoundVideoShapes.SAMPLES * 3 / 4, down = RoundVideoShapes.SAMPLES / 4;
        assertTrue(RoundVideoShapes.radius(RoundVideoShapes.HEART, up) < RoundVideoShapes.radius(RoundVideoShapes.HEART, down));
        // The hexagon has a vertex on top.
        assertTrue(RoundVideoShapes.radius(RoundVideoShapes.HEXAGON, up) > RoundVideoShapes.radius(RoundVideoShapes.HEXAGON, 0));
    }
    @Test
    public void trackScaleFollowsTheLargestPackedTrack() {
        final TLGen_VideoMessageMappedTrack big = track(480, 480, 4800, 4800);
        final TLGen_VideoMessageMappedTrack small = track(5987, 227, 2267, 2267);
        final RoundVideoTimeline timeline = RoundVideoTimeline.compile(metadata(
                event(0, true, map(big, small)),
                event(3540, true, map(small, big))
        ), 848, 848, 600);
        assertNotNull(timeline);
        assertEquals(480f / 848, timeline.getTrackScale(), EPS);
        assertEquals(480, RoundVideoEffect.outputSide(848, 848, timeline.getTrackScale()));
    }

    @Test
    public void trackScaleIsOneWithoutTrackMap() {
        final RoundVideoTimeline timeline = RoundVideoTimeline.compile(metadata(
                event(0, true, shape(TLGen_VideoMessageShape.videoMessageShapeHeart))
        ), 480, 480, 90000);
        assertNotNull(timeline);
        assertEquals(1f, timeline.getTrackScale(), EPS);
        assertEquals(480, RoundVideoEffect.outputSide(480, 480, timeline.getTrackScale()));
        assertEquals(1280, RoundVideoEffect.outputSide(1920, 1920, 1));
        assertEquals(304, RoundVideoEffect.outputSide(848, 848, 0.35f));
    }
    @Test
    public void pipMoveIsInPixelsOfTheTrackShownOverTheMessage() {
        final TLGen_VideoMessageMappedTrack big = track(480, 480, 4800, 4800);
        final TLGen_VideoMessageMappedTrack small = track(5987, 227, 2267, 2267);
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove move = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove();
        move.x = 2400;
        move.y = 1200;
        final RoundVideoTimeline timeline = RoundVideoTimeline.compile(metadata(
                event(0, true, map(big, small)),
                event(0, true, layout(false, true)),
                event(60, true, layout(true, true)),
                event(60, true, map(small, big)),
                event(90, true, move)
        ), 848, 848, 30);
        assertNotNull(timeline);
        final RoundVideoState state = at(timeline, 3500);
        final RoundVideoState.Layer pip = state.layers[RoundVideoState.PRIMARY];
        assertEquals(0.5f, pip.cx, EPS);
        assertEquals(0.25f, pip.cy, EPS);
    }
}
