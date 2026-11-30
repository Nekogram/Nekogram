// [VOICE-LIVE] A read-only tap on the voice recorder's PCM (both recorder paths: MediaController's AudioRecord loop and
// AudioRecorderV2's AudioCapture). The live transcript (org.telegram.ui.VoiceLive) listens here instead of opening a second
// microphone. No sink = one volatile read per chunk, nothing else.
package org.telegram.messenger;

import java.nio.ByteBuffer;

public final class VoiceLiveTap {

    public static final int SOURCE_LEGACY = 1;
    public static final int SOURCE_V2 = 2;

    public interface Sink {
        /** Recorder thread. {@code buf} holds {@code len} bytes of mono PCM16 (little-endian) from index 0; read it with
         *  absolute gets only — the recorder keeps using the buffer's position / limit. */
        void onPcm(ByteBuffer buf, int len, int sampleRate, int source);
    }

    private static volatile Sink sink;

    private VoiceLiveTap() {}

    public static void setSink(Sink s) {
        sink = s;
    }

    public static void clearSink(Sink s) {
        if (sink == s) sink = null;
    }

    public static void feed(ByteBuffer buf, int len, int sampleRate, int source) {
        final Sink s = sink;
        if (s == null || buf == null || len <= 0) return;
        try {
            s.onPcm(buf, len, sampleRate, source);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
