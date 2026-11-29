package org.telegram.ui.Components.voice;

import android.content.Context;
import android.content.Intent;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.TextUtils;
import android.util.Log;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Locale;

/**
 * On-device transcription of the recorded voice preview.
 *
 * The recorded .ogg (opus) is decoded with MediaExtractor/MediaCodec, downmixed and
 * resampled to 16 kHz mono PCM16 and streamed through a pipe into
 * the system's (network) {@link SpeechRecognizer} via {@link RecognizerIntent#EXTRA_AUDIO_SOURCE}
 * (API 33+), only with "Fallback to Google" on; never the on-device one. Falls back to a clearly
 * marked demo transcript when no recogniser can handle it.
 */
public class VoiceTranscriber {

    private static final String TAG = "NewVoice";
    public static final String DEMO_TEXT = "Running 5 min late — grab us two seats by the window, please!";

    public interface Callback {
        void onPartial(String text);
        void onDone(String text, boolean real);
    }

    private static String cacheKey;
    private static String cacheText;
    private static boolean cacheReal;

    public static String cached(String key) {
        return key != null && key.equals(cacheKey) ? cacheText : null;
    }

    public static String key(String path, long startMs, long endMs) {
        File f = path == null ? null : new File(path);
        return path + "|" + startMs + "|" + endMs + "|" + (f != null ? f.length() : 0);
    }

    private final Context context;
    private final String path;
    private final long startMs, endMs;
    private final String key;
    private Callback callback;
    private SpeechRecognizer recognizer;
    private Thread feeder;
    private ParcelFileDescriptor readEnd;
    private volatile boolean cancelled;
    private final StringBuilder committed = new StringBuilder();
    private boolean finished;
    private int attempt;
    private boolean triedAltLanguage;
    private long startedAt;

    public VoiceTranscriber(Context context, String path, long startMs, long endMs, Callback callback) {
        this.context = context.getApplicationContext();
        this.path = path;
        this.startMs = startMs;
        this.endMs = endMs;
        this.callback = callback;
        this.key = key(path, startMs, endMs);
    }

    public String getKey() {
        return key;
    }

    public boolean isFinished() {
        return finished;
    }

    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    public void start() {
        startedAt = System.currentTimeMillis();
        if (key.equals(cacheKey) && cacheText != null) {
            finish(cacheText, cacheReal);
            return;
        }
        if (Build.VERSION.SDK_INT < 33 || path == null || !new File(path).exists() || !org.telegram.ui.Dictation.DictationAsr.isGoogleFallback()) {
            Log.w(TAG, "no audio-source recognition support, demo text");
            finish(DEMO_TEXT, false);
            return;
        }
        startAttempt();
    }

    private void startAttempt() {
        if (cancelled) return;
        destroyRecognizer();
        committed.setLength(0);
        // one attempt on the default (network) service; NO_MATCH gets one more in the other language
        if (attempt >= 1 || !SpeechRecognizer.isRecognitionAvailable(context)) {
            Log.w(TAG, "all recognisers failed, demo text");
            finish(DEMO_TEXT, false);
            return;
        }
        final ParcelFileDescriptor[] pipe;
        try {
            pipe = ParcelFileDescriptor.createPipe();
        } catch (IOException e) {
            Log.e(TAG, "pipe", e);
            finish(DEMO_TEXT, false);
            return;
        }
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context);
        } catch (Throwable t) {
            Log.e(TAG, "create recogniser", t);
            closeQuietly(pipe[0]);
            closeQuietly(pipe[1]);
            attempt++;
            startAttempt();
            return;
        }
        final int thisAttempt = attempt;
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { Log.d(TAG, "ready (attempt " + thisAttempt + ")"); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {}

            @Override
            public void onError(int error) {
                Log.w(TAG, "error " + error + " attempt " + thisAttempt + " committed='" + committed + "'");
                if (cancelled || finished || thisAttempt != attempt) return;
                if (committed.length() > 0) {
                    finish(committed.toString(), true);
                    return;
                }
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    if (!triedAltLanguage) {
                        // user speaks Russian and English: give the other language a go
                        triedAltLanguage = true;
                        attempt = 0;
                        startAttempt();
                        return;
                    }
                    finish("", true);
                    return;
                }
                if (triedAltLanguage) {
                    finish("", true);
                    return;
                }
                attempt++;
                startAttempt();
            }

            @Override
            public void onResults(Bundle results) {
                appendResults(results);
                Log.d(TAG, "results '" + committed + "' in " + (System.currentTimeMillis() - startedAt) + "ms");
                if (thisAttempt == attempt) finish(committed.toString(), true);
            }

            @Override
            public void onPartialResults(Bundle partialResults) {
                ArrayList<String> r = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty() && callback != null && !finished) {
                    String partial = join(committed.toString(), r.get(0));
                    callback.onPartial(partial);
                }
            }

            @Override
            public void onSegmentResults(Bundle segmentResults) {
                appendResults(segmentResults);
                Log.d(TAG, "segment '" + committed + "'");
                if (callback != null && !finished) callback.onPartial(committed.toString());
            }

            @Override
            public void onEndOfSegmentedSession() {
                Log.d(TAG, "end of session '" + committed + "' in " + (System.currentTimeMillis() - startedAt) + "ms");
                if (thisAttempt == attempt) finish(committed.toString(), true);
            }

            @Override public void onEvent(int eventType, Bundle params) {}
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        String lang = languageTag();
        if (triedAltLanguage) {
            lang = lang.startsWith("ru") ? "en-US" : "ru-RU";
        }
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0]);
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1);
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16000);
        intent.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE);
        Log.d(TAG, "attempt " + attempt + " lang=" + lang);
        try {
            recognizer.startListening(intent);
        } catch (Throwable t) {
            Log.e(TAG, "startListening", t);
            closeQuietly(pipe[0]);
            closeQuietly(pipe[1]);
            attempt++;
            startAttempt();
            return;
        }
        readEnd = pipe[0];
        feeder = new Thread(() -> feed(pipe[1]), "NewVoiceFeeder");
        feeder.start();
    }

    private static String languageTag() {
        Locale l = null;
        try {
            l = LocaleController.getInstance().getCurrentLocale();
        } catch (Throwable ignore) {}
        if (l != null && "ru".equals(l.getLanguage())) return "ru-RU";
        Locale sys = null;
        try {
            sys = android.content.res.Resources.getSystem().getConfiguration().getLocales().get(0);
        } catch (Throwable ignore) {}
        if (sys != null && !TextUtils.isEmpty(sys.getCountry())) return sys.getLanguage() + "-" + sys.getCountry();
        return "en-US";
    }

    private void appendResults(Bundle b) {
        ArrayList<String> r = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (r != null && !r.isEmpty() && !TextUtils.isEmpty(r.get(0))) {
            String s = join(committed.toString(), r.get(0));
            committed.setLength(0);
            committed.append(s);
        }
    }

    private static String join(String a, String b) {
        if (TextUtils.isEmpty(a)) return b == null ? "" : b.trim();
        if (TextUtils.isEmpty(b)) return a;
        return a.trim() + " " + b.trim();
    }

    private void feed(ParcelFileDescriptor writeEnd) {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        FileOutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(writeEnd);
        long written = 0;
        try {
            extractor.setDataSource(path);
            int track = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    track = i;
                    format = f;
                    break;
                }
            }
            if (track < 0) throw new IOException("no audio track");
            extractor.selectTrack(track);
            if (startMs > 0) {
                extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            }
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            codec.configure(format, null, null, 0);
            codec.start();
            int inRate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 48000;
            int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false, outputDone = false;
            double resamplePos = 0;
            final double step = inRate / 16000.0;
            final long endUs = endMs > 0 ? endMs * 1000 : Long.MAX_VALUE;
            final long startUs = startMs * 1000;
            byte[] outBytes = new byte[0];
            while (!outputDone && !cancelled) {
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(5000);
                    if (inIndex >= 0) {
                        ByteBuffer in = codec.getInputBuffer(inIndex);
                        int size = extractor.readSampleData(in, 0);
                        long t = extractor.getSampleTime();
                        if (size < 0 || t > endUs) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, t, 0);
                            extractor.advance();
                        }
                    }
                }
                int outIndex = codec.dequeueOutputBuffer(info, 5000);
                if (outIndex >= 0) {
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                    if (info.size > 0 && info.presentationTimeUs >= startUs - 20_000 && info.presentationTimeUs <= endUs) {
                        ByteBuffer ob = codec.getOutputBuffer(outIndex);
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        java.nio.ShortBuffer sb = ob.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                        int frames = sb.remaining() / channels;
                        int outCount = 0;
                        int maxOut = (int) (frames / step) + 2;
                        if (outBytes.length < maxOut * 2) outBytes = new byte[maxOut * 2];
                        while (resamplePos < frames) {
                            int i0 = (int) resamplePos;
                            // box filter over the decimation window to avoid aliasing
                            int i1 = Math.min(frames, (int) (resamplePos + step));
                            int acc = 0, n = 0;
                            for (int i = i0; i < Math.max(i0 + 1, i1); i++) {
                                int base = i * channels;
                                int v = 0;
                                for (int c = 0; c < channels; c++) v += sb.get(base + c);
                                acc += v / channels;
                                n++;
                            }
                            short s = (short) (acc / Math.max(1, n));
                            outBytes[outCount * 2] = (byte) (s & 0xFF);
                            outBytes[outCount * 2 + 1] = (byte) ((s >> 8) & 0xFF);
                            outCount++;
                            resamplePos += step;
                        }
                        resamplePos -= frames;
                        if (outCount > 0) {
                            out.write(outBytes, 0, outCount * 2);
                            written += outCount * 2;
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                }
            }
            // a little trailing silence helps the recogniser close the last segment
            byte[] silence = new byte[16000 * 2 / 2];
            out.write(silence);
            out.flush();
            Log.d(TAG, "fed " + written + " bytes (" + (written / 32) + "ms) in " + (System.currentTimeMillis() - startedAt) + "ms");
        } catch (Throwable e) {
            Log.e(TAG, "feed", e);
        } finally {
            try {
                if (codec != null) {
                    codec.stop();
                    codec.release();
                }
            } catch (Throwable ignore) {}
            extractor.release();
            try {
                out.close();
            } catch (IOException ignore) {}
        }
    }

    private void finish(String text, boolean real) {
        AndroidUtilities.runOnUIThread(() -> {
            if (finished || cancelled) return;
            finished = true;
            String t = text == null ? "" : text.trim();
            if (t.length() > 0) {
                t = Character.toUpperCase(t.charAt(0)) + t.substring(1);
            }
            cacheKey = key;
            cacheText = t;
            cacheReal = real;
            destroyRecognizer();
            if (callback != null) callback.onDone(t, real);
        });
    }

    public void cancel() {
        cancelled = true;
        callback = null;
        AndroidUtilities.runOnUIThread(this::destroyRecognizer);
    }

    private void destroyRecognizer() {
        closeQuietly(readEnd);
        readEnd = null;
        if (recognizer != null) {
            try {
                recognizer.cancel();
                recognizer.destroy();
            } catch (Throwable ignore) {}
            recognizer = null;
        }
    }

    private static void closeQuietly(ParcelFileDescriptor fd) {
        try {
            if (fd != null) fd.close();
        } catch (IOException ignore) {}
    }
}
