package org.telegram.utils.gallery;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

public class GalleryDiffTest {

    static GalleryItem item(int id, long date) {
        return new GalleryItem(id, 1, false, date, "/p/" + id, 0, 0, 10, 10, 100);
    }

    static GalleryItem withSize(GalleryItem i, long size) {
        return new GalleryItem(i.id, i.bucketId, i.video, i.date, i.path, i.orientation, i.duration, i.width, i.height, size);
    }

    static GalleryItem withDate(GalleryItem i, long date) {
        return new GalleryItem(i.id, i.bucketId, i.video, date, i.path, i.orientation, i.duration, i.width, i.height, i.size);
    }

    private static void check(GalleryItem[] from, GalleryItem[] to) {
        final GalleryDiff diff = GalleryDiff.compute(from, to);
        final List<GalleryItem> result = diff.applyTo(Arrays.asList(from), Arrays.asList(to));
        // rows equal in content are interchangeable: the diff leaves them alone
        assertEquals(diff.toString(), contents(Arrays.asList(to)), contents(result));
        // positions are always inside the list as it is at that step
        int size = from.length;
        for (int k = 0; k < diff.size(); k++) {
            final int p = diff.position(k), n = diff.count(k);
            assertTrue(p >= 0 && n > 0);
            switch (diff.type(k)) {
                case GalleryDiff.REMOVE: assertTrue(p + n <= size); size -= n; break;
                case GalleryDiff.INSERT: assertTrue(p <= size); size += n; break;
                case GalleryDiff.CHANGE: assertTrue(p + n <= size); break;
            }
        }
        assertEquals(to.length, size);
    }

    static List<String> contents(List<GalleryItem> items) {
        final ArrayList<String> out = new ArrayList<>();
        for (GalleryItem i : items) {
            out.add(i + ":" + i.size + ":" + i.bucketId + ":" + i.path);
        }
        return out;
    }

    @Test
    public void emptyAndIdentity() {
        final GalleryItem[] a = {item(3, 30), item(2, 20), item(1, 10)};
        assertTrue(GalleryDiff.compute(a, a).isEmpty());
        check(new GalleryItem[0], a);
        check(a, new GalleryItem[0]);
    }

    @Test
    public void insertAtTopIsOneOperation() {
        final GalleryItem[] a = {item(3, 30), item(2, 20), item(1, 10)};
        final GalleryItem[] b = {item(5, 50), item(4, 40), a[0], a[1], a[2]};
        final GalleryDiff diff = GalleryDiff.compute(a, b);
        assertEquals(1, diff.size());
        assertEquals(GalleryDiff.INSERT, diff.type(0));
        assertEquals(0, diff.position(0));
        assertEquals(2, diff.count(0));
        check(a, b);
    }

    @Test
    public void changedContentIsChange() {
        final GalleryItem[] a = {item(3, 30), item(2, 20), item(1, 10)};
        final GalleryItem[] b = {a[0], withSize(a[1], 5), a[2]};
        final GalleryDiff diff = GalleryDiff.compute(a, b);
        assertEquals(1, diff.size());
        assertEquals(GalleryDiff.CHANGE, diff.type(0));
        assertEquals(1, diff.position(0));
        check(a, b);
    }

    @Test
    public void movedRowIsRemoveAndInsert() {
        final GalleryItem[] a = {item(3, 30), item(2, 20), item(1, 10)};
        final GalleryItem[] b = {withDate(a[2], 40), a[0], a[1]};
        check(a, b);
        final GalleryDiff diff = GalleryDiff.compute(a, b);
        assertEquals(1, diff.removed);
        assertEquals(1, diff.inserted);
    }

    @Test
    public void randomLists() {
        final Random random = new Random(42);
        for (int iteration = 0; iteration < 3000; iteration++) {
            final int n = random.nextInt(60);
            final ArrayList<GalleryItem> from = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                from.add(item(i, random.nextInt(40)));
            }
            final ArrayList<GalleryItem> to = new ArrayList<>();
            for (GalleryItem i : from) {
                final int r = random.nextInt(10);
                if (r == 0) {
                    continue; // deleted
                } else if (r == 1) {
                    to.add(withDate(i, random.nextInt(40)));
                } else if (r == 2) {
                    to.add(withSize(i, random.nextInt(1000)));
                } else {
                    to.add(i);
                }
            }
            final int added = random.nextInt(8);
            for (int i = 0; i < added; i++) {
                to.add(item(1000 + i, random.nextInt(40)));
            }
            from.sort(GalleryItem.ORDER);
            to.sort(GalleryItem.ORDER);
            check(from.toArray(new GalleryItem[0]), to.toArray(new GalleryItem[0]));
        }
    }
}
