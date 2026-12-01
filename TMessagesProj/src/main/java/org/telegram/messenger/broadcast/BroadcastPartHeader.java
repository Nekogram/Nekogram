package org.telegram.messenger.broadcast;

import java.nio.charset.StandardCharsets;

/**
 * The header in front of a video or unified (RTMP) broadcast part, as the old
 * engine read it (tgcalls 66a4591, VideoStreamingPart consumeVideoStreamInfo).
 * All integers little-endian: signature, TL string container, int32 (unused),
 * int32 event count (> 0), then the first event: int32 offset, TL string
 * endpointId, int32 rotation, int32 (unused). The media slice starts offset bytes
 * past the end of the first event and runs to the end of the part.
 */
public final class BroadcastPartHeader {

    public static final int SIGNATURE = 0xa12e810d;

    public final String container;
    public final String endpointId;
    public final int rotation;
    public final int sliceOffset;
    public final int sliceLength;

    private BroadcastPartHeader(String container, String endpointId, int rotation, int sliceOffset, int sliceLength) {
        this.container = container;
        this.endpointId = endpointId;
        this.rotation = rotation;
        this.sliceOffset = sliceOffset;
        this.sliceLength = sliceLength;
    }

    /** Returns null when the data is not a well-formed part. */
    public static BroadcastPartHeader parse(byte[] data, int length) {
        final Reader reader = new Reader(data, length);
        if (reader.readInt32() != SIGNATURE) {
            return null;
        }
        final String container = reader.readTLString();
        reader.readInt32();
        final int eventCount = reader.readInt32();
        if (reader.failed || eventCount <= 0) {
            return null;
        }
        final int offset = reader.readInt32();
        final String endpointId = reader.readTLString();
        final int rotation = reader.readInt32();
        reader.readInt32();
        if (reader.failed || offset < 0) {
            return null;
        }
        final long sliceStart = (long) reader.position + offset;
        if (sliceStart > length) {
            return null;
        }
        return new BroadcastPartHeader(container, endpointId, rotation, (int) sliceStart, length - (int) sliceStart);
    }

    private static final class Reader {
        private final byte[] data;
        private final int length;
        int position;
        boolean failed;

        Reader(byte[] data, int length) {
            this.data = data;
            this.length = Math.min(length, data.length);
        }

        int readInt32() {
            if (failed || position + 4 > length) {
                failed = true;
                return 0;
            }
            final int value = (data[position] & 0xff)
                | (data[position + 1] & 0xff) << 8
                | (data[position + 2] & 0xff) << 16
                | (data[position + 3] & 0xff) << 24;
            position += 4;
            return value;
        }

        // One length byte and the bytes, padded so length + 1 is a multiple of 4;
        // a first byte of 254 means a 3-byte length follows, padded to a multiple of 4.
        String readTLString() {
            if (failed || position >= length) {
                failed = true;
                return null;
            }
            int stringLength = data[position] & 0xff;
            int headerLength = 1;
            if (stringLength == 254) {
                if (position + 4 > length) {
                    failed = true;
                    return null;
                }
                stringLength = (data[position + 1] & 0xff) | (data[position + 2] & 0xff) << 8 | (data[position + 3] & 0xff) << 16;
                headerLength = 4;
            }
            final int total = headerLength + stringLength;
            final int padded = (total + 3) & ~3;
            if (position + padded > length) {
                failed = true;
                return null;
            }
            final String value = new String(data, position + headerLength, stringLength, StandardCharsets.UTF_8);
            position += padded;
            return value;
        }
    }
}
