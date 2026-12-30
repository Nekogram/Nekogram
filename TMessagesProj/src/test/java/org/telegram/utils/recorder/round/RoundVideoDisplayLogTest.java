package org.telegram.utils.recorder.round;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.tlgen.*;

public class RoundVideoDisplayLogTest {

    private static final int SIDE = 480;
    private static final int FRAME_HEIGHT = 720;
    private static final int TIMESCALE = 90_000;

    private static TLGen_VideoMessageTrackEventData wholeFrame() {
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap map = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap();
        map.primary = RoundVideoFramePacking.track(0, 0, SIDE);
        return map;
    }

    private static TLGen_VideoMessageTrackEventData bigSlotOnly() {
        final int[] slot = new int[3];
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap map = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap();
        RoundVideoFramePacking.slot(RoundVideoFramePacking.BIG, SIDE, FRAME_HEIGHT, slot);
        map.primary = RoundVideoFramePacking.track(slot[0], slot[1], slot[2]);
        return map;
    }

    private static TLGen_VideoMessageTrackEventData packed() {
        final int[] slot = new int[3];
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap map = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap();
        RoundVideoFramePacking.slot(RoundVideoFramePacking.BIG, SIDE, FRAME_HEIGHT, slot);
        map.primary = RoundVideoFramePacking.track(slot[0], slot[1], slot[2]);
        RoundVideoFramePacking.slot(RoundVideoFramePacking.SMALL, SIDE, FRAME_HEIGHT, slot);
        map.secondary = RoundVideoFramePacking.track(slot[0], slot[1], slot[2]);
        return map;
    }

    private static TLGen_VideoMessageTrackEventData layout(boolean swapped, boolean pip) {
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout layout = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout();
        layout.swapped = swapped;
        layout.pip = pip;
        return layout;
    }

    private static TLGen_VideoMessageTrackEventData heart() {
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape shape = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape();
        shape.shape = TLGen_VideoMessageShape.videoMessageShapeHeart;
        return shape;
    }

    @Test
    public void packingStacksTheSlots() {
        assertEquals(720, RoundVideoFramePacking.frameHeight(480));
        assertEquals(0, RoundVideoFramePacking.frameHeight(360) % 16);
        final int[] slot = new int[3];
        RoundVideoFramePacking.slot(RoundVideoFramePacking.SMALL, SIDE, FRAME_HEIGHT, slot);
        assertEquals(0, slot[0]);
        assertEquals(0, slot[1]);
        assertEquals(224, slot[2]);
        RoundVideoFramePacking.slot(RoundVideoFramePacking.BIG, SIDE, FRAME_HEIGHT, slot);
        assertEquals(0, slot[0]);
        assertEquals(240, slot[1]);
        assertEquals(480, slot[2]);
    }

    @Test
    public void eventLandsJustBeforeItsFrame() {
        final RoundVideoDisplayLog log = new RoundVideoDisplayLog();
        log.add(0, true, wholeFrame());
        log.onVideoSample(0, 0);
        log.add(100_000, false, heart());
        log.onVideoSample(66_666, 66_666);
        log.onVideoSample(100_000, 100_000);
        final TLGen_VideoMessageDisplayMetadata metadata = log.build(TIMESCALE, SIDE, FRAME_HEIGHT);
        assertNotNull(metadata);
        assertEquals(2, metadata.events.size());
        assertEquals(0, metadata.events.get(0).pts);
        // 8 ms before the frame (under half the 33 ms interval): ticks of 92 ms
        assertEquals(92_000L * TIMESCALE / 1_000_000L, metadata.events.get(1).pts);
        assertTrue(metadata.events.get(1).pts < 100_000L * TIMESCALE / 1_000_000L);
    }

    @Test
    public void plainRecordingHasNoMetadata() {
        final RoundVideoDisplayLog log = new RoundVideoDisplayLog();
        log.add(0, true, wholeFrame());
        log.add(0, true, layout(false, false));
        log.onVideoSample(0, 0);
        log.onVideoSample(33_333, 33_333);
        assertNull(log.build(TIMESCALE, SIDE, SIDE));
    }

    @Test
    public void oneCameraInAPackedFrameKeepsItsMap() {
        final RoundVideoDisplayLog log = new RoundVideoDisplayLog();
        log.add(0, true, bigSlotOnly());
        log.add(0, true, layout(false, false));
        log.onVideoSample(0, 0);
        log.onVideoSample(33_333, 33_333);
        final TLGen_VideoMessageDisplayMetadata metadata = log.build(TIMESCALE, SIDE, FRAME_HEIGHT);
        assertNotNull(metadata);
        assertTrue(metadata.events.get(0).data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap);
    }

    @Test
    public void repeatedStateIsDropped() {
        final RoundVideoDisplayLog log = new RoundVideoDisplayLog();
        log.add(0, true, packed());
        log.add(0, true, layout(false, true));
        log.onVideoSample(0, 0);
        log.add(33_333, true, packed());
        log.add(33_333, true, layout(false, true));
        log.onVideoSample(33_333, 33_333);
        final TLGen_VideoMessageDisplayMetadata metadata = log.build(TIMESCALE, SIDE, FRAME_HEIGHT);
        assertNotNull(metadata);
        assertEquals(2, metadata.events.size());
    }

    @Test
    public void newSegmentDropsUnstoredEvents() {
        final RoundVideoDisplayLog log = new RoundVideoDisplayLog();
        log.add(0, true, packed());
        log.onVideoSample(0, 0);
        log.add(500_000, true, heart());
        log.startSegment();
        log.onVideoSample(0, 600_000);
        final TLGen_VideoMessageDisplayMetadata metadata = log.build(TIMESCALE, SIDE, FRAME_HEIGHT);
        assertNotNull(metadata);
        assertEquals(1, metadata.events.size());
    }

    @Test
    public void trimFoldsTheStateAtItsStart() {
        final RoundVideoDisplayLog log = new RoundVideoDisplayLog();
        log.add(0, true, packed());
        log.add(0, true, layout(false, true));
        log.onVideoSample(0, 0);
        log.add(200_000, false, layout(true, true));
        log.onVideoSample(200_000, 200_000);
        log.add(900_000, false, heart());
        log.onVideoSample(900_000, 900_000);
        log.add(1_900_000, false, layout(false, true));
        log.onVideoSample(1_900_000, 1_900_000);
        log.keepRange(500_000, 1_500_000);
        final TLGen_VideoMessageDisplayMetadata metadata = log.build(TIMESCALE, SIDE, FRAME_HEIGHT);
        assertNotNull(metadata);
        assertEquals(3, metadata.events.size());
        assertTrue(metadata.events.get(0).data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap);
        assertTrue(metadata.events.get(0).instant);
        assertEquals(0, metadata.events.get(0).pts);
        final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout folded = (TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout) metadata.events.get(1).data;
        assertTrue(folded.swapped);
        assertTrue(metadata.events.get(1).instant);
        assertEquals(0, metadata.events.get(1).pts);
        assertTrue(metadata.events.get(2).data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape);
        assertEquals(392_000L * TIMESCALE / 1_000_000L, metadata.events.get(2).pts);
    }

    @Test
    public void dragIsThinnedToTheLimit() {
        final RoundVideoDisplayLog log = new RoundVideoDisplayLog();
        log.add(0, true, packed());
        log.add(0, true, layout(false, true));
        log.onVideoSample(0, 0);
        for (int i = 1; i <= 1500; i++) {
            final TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove move = new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove();
            move.x = i;
            move.y = i;
            log.add(i * 33_333L, true, move);
            log.onVideoSample(i * 33_333L, i * 33_333L);
        }
        final TLGen_VideoMessageDisplayMetadata metadata = log.build(TIMESCALE, SIDE, FRAME_HEIGHT);
        assertNotNull(metadata);
        assertEquals(RoundVideoDisplayLog.MAX_EVENTS, metadata.events.size());
        assertTrue(metadata.events.get(0).data instanceof TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap);
        for (int i = 1; i < metadata.events.size(); i++) {
            assertTrue(metadata.events.get(i).pts >= metadata.events.get(i - 1).pts);
        }
    }
}
