package org.telegram.utils.gallery;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GalleryChangeSchedulerTest {

    private final GalleryChangeScheduler scheduler = new GalleryChangeScheduler(300, 1000, 2000);

    @Test
    public void firstChangeRunsSoon() {
        assertEquals(10_300, scheduler.onChange(10_000, true));
    }

    @Test
    public void burstJoinsThePlannedUpdate() {
        assertEquals(10_300, scheduler.onChange(10_000, true));
        // pending, then published, then a column update: all in the one update
        assertEquals(10_300, scheduler.onChange(10_050, true));
        assertEquals(10_300, scheduler.onChange(10_250, true));
    }

    @Test
    public void streamGetsOneUpdatePerInterval() {
        // an import: a change every 50 ms for 10 seconds; the planned update runs when its time comes
        long runAt = -1;
        long lastRun = -1;
        int runs = 0;
        for (long now = 10_000; now < 20_000; now += 50) {
            if (runAt >= 0 && now >= runAt) {
                if (lastRun >= 0) {
                    assertTrue("runs " + lastRun + " and " + now, now - lastRun >= 1000);
                }
                scheduler.onRun(now);
                lastRun = now;
                runs++;
                runAt = -1;
            }
            runAt = scheduler.onChange(now, true);
        }
        // the first after 300 ms, then one a second: visible progress, bounded work
        assertEquals(10, runs);
    }

    @Test
    public void changeAfterAQuietPeriodRunsSoonAgain() {
        scheduler.onChange(10_000, true);
        scheduler.onRun(10_300);
        // right after a run: waits out the interval
        assertEquals(11_300, scheduler.onChange(10_400, true));
        scheduler.onRun(11_300);
        // long after: the short delay again
        assertEquals(20_300, scheduler.onChange(20_000, true));
    }

    @Test
    public void fullScansWaitForTheBurstToEnd() {
        assertEquals(12_000, scheduler.onChange(10_000, false));
        assertEquals(12_500, scheduler.onChange(10_500, false));
        assertEquals(13_900, scheduler.onChange(11_900, false));
    }

    @Test
    public void cancelForgetsThePlan() {
        scheduler.onChange(10_000, true);
        assertTrue(scheduler.isScheduled());
        scheduler.cancel();
        assertTrue(!scheduler.isScheduled());
        assertEquals(15_300, scheduler.onChange(15_000, true));
    }
}
