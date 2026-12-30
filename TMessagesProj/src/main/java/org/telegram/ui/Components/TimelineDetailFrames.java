package org.telegram.ui.Components;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.SparseArray;
import android.util.SparseBooleanArray;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;

import java.io.File;

/**
 * Exact frames for a zoomed timeline. Frames sit on a grid: index {@code n} is the frame at
 * {@code startMs + n * stepMs}. Loads one frame at a time on a shared background queue, with its own
 * retriever, so it does not wait for the regular thumbnail loader. Keeps at most {@link #MIN_CAPACITY} frames,
 * or more when more tiles are visible at once.
 */
public class TimelineDetailFrames {

    private static final int MIN_CAPACITY = 64;
    private static final long FADE_MS = 200;

    private static DispatchQueue queue;

    private static DispatchQueue getQueue() {
        if (queue == null) {
            queue = new DispatchQueue("timelineDetailFrames");
        }
        return queue;
    }

    private final View view;
    private final String path;
    private final long pathOffset;
    private final int width, height;
    private final boolean round;

    private final SparseArray<Frame> frames = new SparseArray<>();
    /** Frames the retriever gave nothing for: not asked again until the grid changes. */
    private final SparseBooleanArray failed = new SparseBooleanArray();
    private int capacity = MIN_CAPACITY;
    private volatile int generation;
    private int loadingIndex = -1;
    private long startMs = -1;
    private float stepMs;

    private MediaMetadataRetriever retriever;
    private ParcelFileDescriptor fd;
    private boolean retrieverFailed;

    private static class Frame {
        Bitmap bitmap;
        long loadedAt;
    }

    public TimelineDetailFrames(View view, String path, long pathOffset, int width, int height, boolean round) {
        this.view = view;
        this.path = path;
        this.pathOffset = pathOffset;
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        this.round = round;
    }

    /** Sets the time grid; a different grid drops the loaded frames. */
    public void setGrid(long startMs, float stepMs) {
        if (this.startMs == startMs && this.stepMs == stepMs) {
            return;
        }
        clear();
        this.startMs = startMs;
        this.stepMs = stepMs;
    }

    public boolean has(int index) {
        return frames.get(index) != null;
    }

    /** Whether a load of this frame makes sense: neither loaded nor failed before. */
    public boolean wants(int index) {
        return frames.get(index) == null && !failed.get(index);
    }

    /** Keeps room for at least this many tiles plus some around them, so loading never evicts a visible tile. */
    public void ensureCapacity(int visibleTiles) {
        capacity = Math.max(capacity, visibleTiles + visibleTiles / 2);
    }

    public boolean isLoading() {
        return loadingIndex >= 0;
    }

    public Bitmap get(int index) {
        final Frame frame = frames.get(index);
        return frame == null ? null : frame.bitmap;
    }

    /** Fade-in of a loaded frame, 0..1; keeps invalidating while it runs. */
    public float getAlpha(int index) {
        final Frame frame = frames.get(index);
        if (frame == null) {
            return 0;
        }
        final float t = Math.min(1f, (SystemClock.uptimeMillis() - frame.loadedAt) / (float) FADE_MS);
        if (t < 1f) {
            view.invalidate();
        }
        return CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(t);
    }

    public void load(int index) {
        if (index < 0 || isLoading() || !wants(index) || startMs < 0) {
            return;
        }
        loadingIndex = index;
        final int gen = generation;
        final long timeUs = (long) ((startMs + index * stepMs) * 1000L);
        getQueue().postRunnable(() -> {
            final Bitmap bitmap = gen == generation ? retrieve(timeUs) : null;
            AndroidUtilities.runOnUIThread(() -> receive(gen, index, bitmap));
        });
    }

    private void receive(int gen, int index, Bitmap bitmap) {
        if (gen != generation) {
            if (bitmap != null) {
                bitmap.recycle();
            }
            return;
        }
        loadingIndex = -1;
        if (bitmap == null) {
            failed.put(index, true);
            view.invalidate();
            return;
        }
        if (frames.size() >= capacity) {
            evictFarthestFrom(index);
        }
        final Frame frame = new Frame();
        frame.bitmap = bitmap;
        frame.loadedAt = SystemClock.uptimeMillis();
        frames.put(index, frame);
        view.invalidate();
    }

    private void evictFarthestFrom(int index) {
        int farthest = -1;
        for (int i = 0; i < frames.size(); ++i) {
            if (farthest < 0 || Math.abs(frames.keyAt(i) - index) > Math.abs(frames.keyAt(farthest) - index)) {
                farthest = i;
            }
        }
        if (farthest >= 0) {
            final Frame frame = frames.valueAt(farthest);
            frames.removeAt(farthest);
            if (frame.bitmap != null) {
                frame.bitmap.recycle();
            }
        }
    }

    /** Drops loaded frames and any frame in flight. */
    public void clear() {
        generation++;
        loadingIndex = -1;
        for (int i = 0; i < frames.size(); ++i) {
            final Frame frame = frames.valueAt(i);
            if (frame.bitmap != null) {
                frame.bitmap.recycle();
            }
        }
        frames.clear();
        failed.clear();
    }

    /** Drops the frames and closes the retriever. */
    public void release() {
        if (frames.size() == 0 && !isLoading() && startMs < 0) {
            return;
        }
        clear();
        startMs = -1;
        getQueue().postRunnable(this::closeRetriever);
    }

    private Bitmap retrieve(long timeUs) {
        if (retrieverFailed) {
            return null;
        }
        try {
            if (retriever == null) {
                retriever = new MediaMetadataRetriever();
                if (pathOffset > 0) {
                    final File file = new File(path);
                    fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                    retriever.setDataSource(fd.getFileDescriptor(), pathOffset, file.length() - pathOffset);
                } else {
                    retriever.setDataSource(path);
                }
            }
            final Bitmap frame;
            if (Build.VERSION.SDK_INT >= 27) {
                final int box = Math.max(width, height) * 4;
                frame = retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, box, box);
            } else {
                frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST);
            }
            if (frame == null) {
                return null;
            }
            final Bitmap thumb = coverCrop(frame, width, height, round);
            frame.recycle();
            return thumb;
        } catch (Exception e) {
            FileLog.e(e);
            retrieverFailed = true;
            closeRetriever();
            return null;
        }
    }

    private void closeRetriever() {
        if (retriever != null) {
            try {
                retriever.release();
            } catch (Exception e) {
                FileLog.e(e);
            }
            retriever = null;
        }
        if (fd != null) {
            try {
                fd.close();
            } catch (Exception e) {
                FileLog.e(e);
            }
            fd = null;
        }
    }

    /** Scales {@code src} to cover {@code width x height}, centred; optionally clipped to a circle. */
    public static Bitmap coverCrop(Bitmap src, int width, int height, boolean round) {
        final Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(result);
        final float scale = Math.max((float) width / src.getWidth(), (float) height / src.getHeight());
        final float w = src.getWidth() * scale, h = src.getHeight() * scale;
        final Rect dst = new Rect((int) ((width - w) / 2f), (int) ((height - h) / 2f), (int) ((width + w) / 2f), (int) ((height + h) / 2f));
        if (round) {
            final Path clip = new Path();
            clip.addCircle(width / 2f, height / 2f, Math.min(width, height) / 2f, Path.Direction.CW);
            canvas.clipPath(clip);
        }
        canvas.drawBitmap(src, null, dst, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        return result;
    }
}
