package org.telegram.messenger;

import androidx.annotation.NonNull;

import org.telegram.ui.PhotoViewer;
import org.telegram.utils.gallery.GalleryItem;

import java.util.AbstractList;
import java.util.Arrays;
import java.util.List;

/**
 * Photos of a picker as the viewer swipes through them: some leading objects (photos just taken)
 * and then the rows of one album, whose entries come from a {@link GalleryPhotoPool} only when
 * reached. Fixed for its lifetime: the album rows are a snapshot array. UI thread only.
 */
public final class GalleryPhotoList extends AbstractList<Object> implements PhotoViewer.SharedLocalsList {

    private final Object[] head;
    private final GalleryItem[] items;
    private final GalleryPhotoPool pool;

    public GalleryPhotoList(List<Object> head, GalleryItem[] items, GalleryPhotoPool pool) {
        this.head = head.toArray();
        this.items = items;
        this.pool = pool;
    }

    @Override
    public Object get(int index) {
        if (index < head.length) {
            return head[index];
        }
        return pool.get(items[index - head.length]);
    }

    @Override
    public int size() {
        return head.length + items.length;
    }

    /** By identity, without creating entries for the rows before the one looked for. */
    @Override
    public int indexOf(Object o) {
        for (int i = 0; i < head.length; i++) {
            if (head[i] == o) {
                return i;
            }
        }
        if (o instanceof MediaController.PhotoEntry) {
            final GalleryItem item = pool.itemOf((MediaController.PhotoEntry) o);
            if (item != null) {
                final int index = Arrays.binarySearch(items, item, GalleryItem.ORDER);
                if (index >= 0 && items[index] == item) {
                    return head.length + index;
                }
            }
            if (item != null) {
                // the row changed after this list was made: ids are unique, find it by id
                for (int i = 0; i < items.length; i++) {
                    if (items[i].id == item.id) {
                        return head.length + i;
                    }
                }
            }
        }
        return -1;
    }

    @Override
    public int lastIndexOf(Object o) {
        return indexOf(o);
    }

    @Override
    public boolean contains(Object o) {
        return indexOf(o) >= 0;
    }

    @NonNull
    @Override
    public String toString() {
        return "GalleryPhotoList[" + head.length + " + " + items.length + "]";
    }
}
