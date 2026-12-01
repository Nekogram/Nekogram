package org.telegram.messenger.broadcast;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.Surface;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.ByteArrayDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DecoderReuseEvaluation;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.Renderer;
import androidx.media3.exoplayer.audio.AudioRendererEventListener;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer;
import androidx.media3.exoplayer.video.VideoRendererEventListener;
import androidx.media3.common.Format;
import androidx.media3.extractor.Extractor;
import androidx.media3.extractor.ExtractorOutput;
import androidx.media3.extractor.ForwardingExtractor;
import androidx.media3.extractor.ForwardingExtractorOutput;
import androidx.media3.extractor.ForwardingTrackOutput;
import androidx.media3.extractor.TrackOutput;
import androidx.media3.extractor.mp4.Mp4Extractor;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_phone;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;

/**
 * Plays an RTMP stream (unified broadcast parts) without the tgcalls engine:
 * the controller decides what to fetch, ExoPlayer plays the parts as one
 * playlist, and the video is rendered into the Surface of its {@link VideoOutput}.
 * Everything except the public methods runs on one thread.
 */
public final class RtmpStreamPlayer implements BroadcastController.Host {

    public interface Listener {
        /** Every getGroupCallStreamChannels answer, on the player's thread. */
        void onStreamChannels(ArrayList<TL_phone.TL_groupCallStreamChannel> channels);

        /** The call must rejoin, then call rejoined(). Called on the player's thread. */
        void onRejoinRequested();
    }

    /** Where the picture goes. Its methods are called on the player's thread. */
    public interface VideoOutput {
        /** The Surface the video is rendered into; the player never releases it. */
        Surface getSurface();

        /** False while nobody looks at the picture: the video is then not decoded. Polled. */
        boolean isWatched();

        /** The size of the decoded picture and the rotation the output still has to apply. */
        void onVideoSizeChanged(int width, int height, int unappliedRotationDegrees);
    }

    private static final String TAG = "[RtmpStream] ";
    private static final int BUFFER_FOR_PLAYBACK_MS = 200;
    private static final int AUDIO_MAX_INPUT_SIZE = 8192;
    /** The video goes off only after nobody has watched it this long; it comes back at once. */
    private static final long VIDEO_OFF_DELAY_MS = 1500;
    /** Setting the video decoder up again may hold the player for a moment: not-playing is no stall this long after it. */
    private static final long VIDEO_TOGGLE_GRACE_MS = 500;

    private final HandlerThread thread;
    private final Handler handler;
    private final BroadcastNetwork network;
    private final Listener listener;
    private final boolean callAudio;
    private final BroadcastController controller;

    private ExoPlayer player;
    private VideoOutput videoOutput;
    private boolean released;
    private float volume = 1f;

    /** Stream timestamps of the playlist's items, in playlist order. */
    private final ArrayDeque<Long> itemTimestamps = new ArrayDeque<>();
    private long pendingSeekOffsetMs = -1;
    private boolean ended;
    private int lastDeliveredQuality = -1;
    private final Runnable playbackPoll = this::pollPlayback;
    private boolean videoEnabled = true;
    private long unwatchedSinceMs = -1;
    private long videoToggledAtMs = -1;

    /**
     * @param callAudio true inside a call (voice-communication audio, routed with
     *                  the call), false for a standalone viewer (media audio).
     */
    public RtmpStreamPlayer(int currentAccount, TLRPC.InputGroupCall inputCall, int datacenterId, boolean callAudio, Listener listener) {
        this.callAudio = callAudio;
        this.listener = listener;
        thread = new HandlerThread("RtmpStreamPlayer");
        thread.start();
        handler = new Handler(thread.getLooper());
        network = new BroadcastNetwork(currentAccount, inputCall, datacenterId, true, this::post, channels -> {
            if (this.listener != null) {
                this.listener.onStreamChannels(channels);
            }
        });
        controller = new BroadcastController(this);
    }

    // region Public interface, any thread

    public void start() {
        post(() -> {
            if (released) {
                return;
            }
            createPlayer();
            controller.start();
            handler.postDelayed(playbackPoll, BroadcastController.PLAYBACK_POLL_MS);
        });
    }

    public void rejoined() {
        post(controller::rejoined);
    }

    public void setNetworkClass(boolean wifi) {
        post(() -> controller.setNetworkClass(wifi ? BroadcastController.NETWORK_WIFI : BroadcastController.NETWORK_CELLULAR));
    }

    public void setVolume(float volume) {
        post(() -> {
            this.volume = volume;
            if (player != null) {
                player.setVolume(volume);
            }
        });
    }

    /**
     * Renders the video into the output's Surface, or nowhere for null. Without an
     * output the video counts as unwatched. The old output's Surface is no longer
     * drawn into once onDetached (may be null) runs: on the player's thread, or at
     * once on the caller's after release.
     */
    public void setVideoOutput(VideoOutput output, Runnable onDetached) {
        postOrRun(onDetached, () -> {
            if (videoOutput != output) {
                videoOutput = output;
                if (player != null) {
                    // blocks until the renderer has let go of the old surface
                    player.setVideoSurface(videoEnabled && output != null ? output.getSurface() : null);
                    if (output != null) {
                        final VideoSize size = player.getVideoSize();
                        if (size.width > 0 && size.height > 0) {
                            output.onVideoSizeChanged(size.width, size.height, size.unappliedRotationDegrees);
                        }
                    }
                }
            }
            if (onDetached != null) {
                onDetached.run();
            }
        });
    }

    /** Stops the stream; onReleased (may be null) runs once nothing draws into the output any more. */
    public void release(Runnable onReleased) {
        postOrRun(onReleased, () -> {
            if (!released) {
                released = true;
                controller.stop();
                handler.removeCallbacks(playbackPoll);
                if (player != null) {
                    player.release();
                    player = null;
                }
                videoOutput = null;
                thread.quitSafely();
            }
            if (onReleased != null) {
                onReleased.run();
            }
        });
    }

    // endregion

    private void post(Runnable runnable) {
        handler.post(runnable);
    }

    /** Runs fallback at once when the thread has already quit and the runnable will never run. */
    private void postOrRun(Runnable fallback, Runnable runnable) {
        if (!handler.post(runnable) && fallback != null) {
            fallback.run();
        }
    }

    private void createPlayer() {
        final DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
            .setBufferDurationsMs(1000, 30_000, BUFFER_FOR_PLAYBACK_MS, BUFFER_FOR_PLAYBACK_MS)
            .setBufferDurationsMsForLocalPlayback(1000, 30_000, BUFFER_FOR_PLAYBACK_MS, BUFFER_FOR_PLAYBACK_MS)
            .build();
        player = new ExoPlayer.Builder(ApplicationLoader.applicationContext, new StreamRenderersFactory(ApplicationLoader.applicationContext))
            .setLooper(thread.getLooper())
            .setLoadControl(loadControl)
            .build();
        player.setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(callAudio ? C.USAGE_VOICE_COMMUNICATION : C.USAGE_MEDIA)
            .setContentType(callAudio ? C.AUDIO_CONTENT_TYPE_SPEECH : C.AUDIO_CONTENT_TYPE_MOVIE)
            .build(), false);
        player.setVolume(volume);
        player.addListener(new Player.Listener() {
            @Override
            public void onVideoSizeChanged(VideoSize videoSize) {
                if (videoOutput != null && videoSize.width > 0 && videoSize.height > 0) {
                    videoOutput.onVideoSizeChanged(videoSize.width, videoSize.height, videoSize.unappliedRotationDegrees);
                }
            }

            @Override
            public void onPlaybackStateChanged(int playbackState) {
                ended = playbackState == Player.STATE_ENDED;
                if (player != null) {
                    log("player state " + stateName(playbackState) + " at item " + player.getCurrentMediaItemIndex() + "/" + itemTimestamps.size() + " +" + player.getCurrentPosition() + " ms");
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                FileLog.e(TAG + "player error", error);
                // drop the broken playlist; the controller re-anchors when it sees the stall
                itemTimestamps.clear();
                if (player != null) {
                    player.clearMediaItems();
                    player.prepare();
                }
            }
        });

        if (videoOutput != null && videoEnabled) {
            player.setVideoSurface(videoOutput.getSurface());
        }
        player.setPlayWhenReady(true);
    }

    private static String stateName(int state) {
        switch (state) {
            case Player.STATE_IDLE: return "idle";
            case Player.STATE_BUFFERING: return "buffering";
            case Player.STATE_READY: return "ready";
            case Player.STATE_ENDED: return "ended";
        }
        return String.valueOf(state);
    }

    /**
     * Unwatched video is not decoded and is fetched at the lowest level; the audio
     * of the same parts keeps playing. The video track stays selected and loses its
     * surface instead: a change of the tracks would reset the audio of the playlist
     * too, while a video renderer without a surface lets its decoder go and skips
     * its samples. With the surface back it decodes from the part's key frame.
     */
    private void updateVideoEnabled(long now) {
        final boolean watched = videoOutput != null && videoOutput.isWatched();
        if (watched) {
            unwatchedSinceMs = -1;
        } else if (unwatchedSinceMs < 0) {
            unwatchedSinceMs = now;
        }
        final boolean enable = watched || now - unwatchedSinceMs < VIDEO_OFF_DELAY_MS;
        if (enable == videoEnabled) {
            return;
        }
        videoEnabled = enable;
        videoToggledAtMs = now;
        log("video " + (enable ? "on" : "off"));
        player.setVideoSurface(enable && videoOutput != null ? videoOutput.getSurface() : null);
        controller.setVideoWatched(enable);
    }

    private void pollPlayback() {
        if (released || player == null) {
            return;
        }
        final long now = SystemClock.elapsedRealtime();
        updateVideoEnabled(now);
        final int index = player.getCurrentMediaItemIndex();
        if (index > 1) {
            // keep one played item behind the current one
            player.removeMediaItems(0, index - 1);
            for (int i = 0; i < index - 1 && !itemTimestamps.isEmpty(); i++) {
                itemTimestamps.pollFirst();
            }
        }
        final int currentIndex = player.getCurrentMediaItemIndex();
        long position = -1;
        int i = 0;
        for (Long timestamp : itemTimestamps) {
            if (i++ == currentIndex) {
                position = timestamp + Math.max(0, player.getCurrentPosition());
                break;
            }
        }
        final boolean isPlaying = player.getPlaybackState() == Player.STATE_READY && player.getPlayWhenReady();
        final boolean toggling = videoToggledAtMs >= 0 && now - videoToggledAtMs < VIDEO_TOGGLE_GRACE_MS;
        if (position >= 0 && (isPlaying || !toggling)) {
            controller.updatePlayback(position, isPlaying);
        }
        handler.postDelayed(playbackPoll, BroadcastController.PLAYBACK_POLL_MS);
    }

    /**
     * The audio decoder decodes the parts as the one stream they are cut from. The
     * player flushes it at every new item of the same format, and a flushed AAC decoder
     * has nothing to overlap the first frame with: a click at every part.
     */
    private static final class StreamRenderersFactory extends DefaultRenderersFactory {
        StreamRenderersFactory(Context context) {
            super(context);
        }

        @Override
        protected void buildAudioRenderers(Context context, int extensionRendererMode, MediaCodecSelector mediaCodecSelector, boolean enableDecoderFallback, AudioSink audioSink, Handler eventHandler, AudioRendererEventListener eventListener, ArrayList<Renderer> out) {
            out.add(new MediaCodecAudioRenderer(context, getCodecAdapterFactory(), mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, audioSink) {
                @Override
                protected DecoderReuseEvaluation canReuseCodec(MediaCodecInfo codecInfo, Format oldFormat, Format newFormat, boolean isAdaptiveFormatChange) {
                    final DecoderReuseEvaluation evaluation = super.canReuseCodec(codecInfo, oldFormat, newFormat, isAdaptiveFormatChange);
                    if (evaluation.result == DecoderReuseEvaluation.REUSE_RESULT_YES_WITH_FLUSH) {
                        return new DecoderReuseEvaluation(codecInfo.name, oldFormat, newFormat, DecoderReuseEvaluation.REUSE_RESULT_YES_WITHOUT_RECONFIGURATION, 0);
                    }
                    return evaluation;
                }
            });
        }

        @Override
        protected void buildVideoRenderers(Context context, int extensionRendererMode, MediaCodecSelector mediaCodecSelector, boolean enableDecoderFallback, Handler eventHandler, VideoRendererEventListener eventListener, long allowedVideoJoiningTimeMs, ArrayList<Renderer> out) {
            out.add(new StreamVideoRenderer(new MediaCodecVideoRenderer.Builder(context)
                .setCodecAdapterFactory(getCodecAdapterFactory())
                .setMediaCodecSelector(mediaCodecSelector)
                .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
                .setEnableDecoderFallback(enableDecoderFallback)
                .setEventHandler(eventHandler)
                .setEventListener(eventListener)
                .setMaxDroppedFramesToNotify(MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY)));
        }
    }

    /**
     * Without a surface this renderer has no decoder at all: it neither decodes into
     * a placeholder nor keeps the decoder detached, so unwatched video costs nothing.
     */
    private static final class StreamVideoRenderer extends MediaCodecVideoRenderer {
        StreamVideoRenderer(Builder builder) {
            super(builder);
        }

        @Override
        protected boolean shouldUsePlaceholderSurface(MediaCodecInfo codecInfo) {
            return false;
        }

        @Override
        protected boolean shouldUseDetachedSurface(MediaCodecInfo codecInfo) {
            return false;
        }
    }

    /**
     * A part's audio continues the previous part's: every sample plays. A part's edit
     * list is in ms, so it can end a few samples before its audio does, which the
     * player would take for encoder padding and cut at each boundary.
     */
    private static final class PartExtractor extends ForwardingExtractor {
        PartExtractor() {
            super(new Mp4Extractor());
        }

        @Override
        public void init(ExtractorOutput output) {
            super.init(new ForwardingExtractorOutput(output) {
                @Override
                public TrackOutput track(int id, int type) {
                    final TrackOutput track = super.track(id, type);
                    if (type != C.TRACK_TYPE_AUDIO) {
                        return track;
                    }
                    return new ForwardingTrackOutput(track) {
                        @Override
                        public void format(Format format) {
                            // one input size for every part: a larger one would set the decoder up again
                            super.format(format.buildUpon()
                                .setEncoderDelay(0)
                                .setEncoderPadding(0)
                                .setMaxInputSize(AUDIO_MAX_INPUT_SIZE)
                                .build());
                        }
                    };
                }
            });
        }
    }

    // region BroadcastController.Host

    @Override
    public long nowMs() {
        return SystemClock.elapsedRealtime();
    }

    @Override
    public BroadcastController.Cancellable schedule(long delayMs, Runnable action) {
        final Runnable guarded = () -> {
            if (!released) {
                action.run();
            }
        };
        handler.postDelayed(guarded, Math.max(0, delayMs));
        return () -> handler.removeCallbacks(guarded);
    }

    @Override
    public void requestLiveEdge(BroadcastController.LiveEdgeCallback callback) {
        network.requestLiveEdge(callback);
    }

    @Override
    public BroadcastController.Cancellable loadPart(BroadcastController.PartRequest request, BroadcastController.PartCallback callback) {
        return network.loadPart(request, callback);
    }

    @Override
    public void setUnifiedPosition(long positionMs) {
        if (player == null) {
            return;
        }
        itemTimestamps.clear();
        player.clearMediaItems();
        pendingSeekOffsetMs = positionMs;
    }

    @Override
    public void deliver(BroadcastController.Segment segment) {
        if (player == null) {
            return;
        }
        final BroadcastPartHeader header = BroadcastPartHeader.parse(segment.data, segment.length);
        if (header == null || header.sliceLength <= 0) {
            log("bad part " + segment.timestampMs);
            return;
        }
        final byte[] slice = Arrays.copyOfRange(segment.data, header.sliceOffset, header.sliceOffset + header.sliceLength);
        final MediaSource source = new ProgressiveMediaSource.Factory(() -> new ByteArrayDataSource(slice), () -> new Extractor[]{new PartExtractor()})
            .createMediaSource(MediaItem.fromUri(Uri.parse("tgstream://part/" + segment.timestampMs)));
        if (segment.quality != lastDeliveredQuality) {
            log("quality " + lastDeliveredQuality + " -> " + segment.quality + " at " + segment.timestampMs);
            lastDeliveredQuality = segment.quality;
        }
        final boolean wasEmpty = itemTimestamps.isEmpty();
        player.addMediaSource(source);
        itemTimestamps.addLast(segment.timestampMs);
        if (wasEmpty) {
            final long offset = pendingSeekOffsetMs >= 0 ? Math.max(0, pendingSeekOffsetMs - segment.timestampMs) : 0;
            pendingSeekOffsetMs = -1;
            player.seekTo(0, offset);
            player.prepare();
        } else if (ended) {
            // the player ran out of parts: continue with the first new one
            ended = false;
            player.seekTo(itemTimestamps.size() - 1, 0);
        }
    }

    @Override
    public void setPlaybackRate(float rate) {
        if (player != null) {
            // the audio keeps its pitch at another speed
            player.setPlaybackParameters(new PlaybackParameters(rate));
        }
    }

    @Override
    public void requestRejoin() {
        if (listener != null) {
            listener.onRejoinRequested();
        }
    }

    @Override
    public void log(String message) {
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d(TAG + message);
        }
    }

    // endregion
}
