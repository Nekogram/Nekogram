package org.telegram.utils.roundvideo;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * Reads the timescale and duration of the first video track (mdhd of the trak whose hdlr is 'vide')
 * of an mp4 file: display metadata pts are ticks of that track. Works on a partially downloaded file
 * as long as its moov is there.
 */
public final class Mp4Timescale {

    private static final int MAX_BOXES = 4096;

    private Mp4Timescale() {
    }

    /** The video track's timescale, or 0 when it cannot be read. */
    public static int read(File file) {
        final long[] track = readTrack(file);
        return track != null ? (int) track[0] : 0;
    }

    /** The video track's timescale and its duration in milliseconds (0 when unknown), or null when it cannot be read. */
    public static long[] readTrack(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            final long length = raf.length();
            final long[] moov = find(raf, 0, length, "moov");
            if (moov == null) {
                return null;
            }
            long offset = moov[0];
            final long end = moov[1];
            int guard = 0;
            while (offset + 8 <= end && guard++ < MAX_BOXES) {
                final long[] box = header(raf, offset, end);
                if (box == null) {
                    return null;
                }
                if (box[2] == fourcc("trak")) {
                    final long[] track = videoTrack(raf, box[0], box[1]);
                    if (track != null) {
                        return track;
                    }
                }
                offset = box[1];
            }
        } catch (IOException ignore) {
        }
        return null;
    }

    private static long[] videoTrack(RandomAccessFile raf, long start, long end) throws IOException {
        final long[] mdia = find(raf, start, end, "mdia");
        if (mdia == null) {
            return null;
        }
        final long[] hdlr = find(raf, mdia[0], mdia[1], "hdlr");
        final long[] mdhd = find(raf, mdia[0], mdia[1], "mdhd");
        if (hdlr == null || mdhd == null || hdlr[1] - hdlr[0] < 12 || mdhd[1] - mdhd[0] < 24) {
            return null;
        }
        // hdlr: version and flags, pre_defined, handler_type.
        raf.seek(hdlr[0] + 8);
        if (raf.readInt() != fourcc("vide")) {
            return null;
        }
        // mdhd: version and flags, creation and modification times, timescale, duration; times and duration take 4 bytes in version 0, 8 in version 1.
        raf.seek(mdhd[0]);
        final int version = raf.readInt() >>> 24;
        if (version == 1 && mdhd[1] - mdhd[0] < 32) {
            return null;
        }
        raf.seek(mdhd[0] + (version == 1 ? 20 : 12));
        final int timescale = raf.readInt();
        if (timescale <= 0) {
            return null;
        }
        final long duration = version == 1 ? raf.readLong() : raf.readInt() & 0xFFFFFFFFL;
        final long durationMs = duration > 0 && duration < Long.MAX_VALUE / 1000 ? duration * 1000 / timescale : 0;
        return new long[]{timescale, durationMs};
    }

    /** First box of {@code type} directly inside [start, end): its payload start and end, or null. */
    private static long[] find(RandomAccessFile raf, long start, long end, String type) throws IOException {
        final int wanted = fourcc(type);
        long offset = start;
        int guard = 0;
        while (offset + 8 <= end && guard++ < MAX_BOXES) {
            final long[] box = header(raf, offset, end);
            if (box == null) {
                return null;
            }
            if (box[2] == wanted) {
                return box;
            }
            offset = box[1];
        }
        return null;
    }

    /** Box at {@code offset}: payload start, box end, type; null when broken or past {@code limit}. */
    private static long[] header(RandomAccessFile raf, long offset, long limit) throws IOException {
        raf.seek(offset);
        long size = raf.readInt() & 0xFFFFFFFFL;
        final int type = raf.readInt();
        long payload = offset + 8;
        if (size == 1) {
            if (offset + 16 > limit) {
                return null;
            }
            size = raf.readLong();
            payload = offset + 16;
        } else if (size == 0) {
            size = limit - offset;
        }
        if (size < payload - offset || offset + size > limit) {
            return null;
        }
        return new long[]{payload, offset + size, type};
    }

    private static int fourcc(String s) {
        return (s.charAt(0) << 24) | (s.charAt(1) << 16) | (s.charAt(2) << 8) | s.charAt(3);
    }
}
