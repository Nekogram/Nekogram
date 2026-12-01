package org.telegram.ui.Stories;

import android.content.Context;
import android.media.AudioManager;
import android.os.SystemClock;
import android.view.Surface;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.broadcast.RtmpStreamPlayer;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_phone;
import org.telegram.tgnet.tl.TL_stories;

import java.util.ArrayList;

/**
 * Watching an RTMP live story: no call engine. We join with an empty payload (the shape other
 * clients send) and the stream plays in {@link RtmpStreamPlayer}, which renders the picture
 * straight into the Surface of the current {@link RtmpStreamPlayer.VideoOutput}.
 * <p>
 * A lost join is joined again while the player plays its buffer on; such rejoins are spaced out
 * by a growing gap, so two clients of one account that keep replacing each other's join do not
 * run into a flood wait.
 * <p>
 * UI thread only, except where noted.
 */
public class RtmpLivePlayer extends LivePlayer {

    /** The gap after the first rejoin; it doubles with every further one up to the maximum. */
    private static final long REJOIN_MIN_GAP_MS = 4_000;
    private static final long REJOIN_MAX_GAP_MS = 60_000;
    /** The gap starts over once a check confirms a join that has held this long. */
    private static final long REJOIN_RESET_AFTER_MS = 60_000;

    /** Players with a stream player that may draw into an output. */
    private static final ArrayList<RtmpLivePlayer> active = new ArrayList<>();
    /** Stream players released and not yet confirmed to have let their output go. */
    private static final ArrayList<RtmpStreamPlayer> releasing = new ArrayList<>();

    private RtmpStreamPlayer streamPlayer;
    /** A join was asked for while the stream plays on: its answer resumes the stream. */
    private boolean rejoining;
    private @Nullable Runnable deferredRejoin;
    private long rejoinGapMs;
    private long nextRejoinAtMs;
    private long lastRejoinAtMs;

    private @Nullable RtmpStreamPlayer.VideoOutput videoOutput;
    /** What the stream player holds for {@link #videoOutput}; replaced to make it read the Surface again. */
    private @Nullable OutputTap outputTap;
    private volatile int videoWidth, videoHeight;
    private @Nullable Runnable onVideoSizeChanged;

    RtmpLivePlayer(
        Context context,
        int currentAccount,
        TL_stories.StoryItem storyItem,
        long dialogId,
        int storyId,
        TLRPC.InputGroupCall inputCall
    ) {
        super(context, currentAccount, storyItem, dialogId, storyId, true, inputCall, false);
        active.add(this);

        final AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        am.setMode(AudioManager.MODE_NORMAL);
        am.setBluetoothScoOn(false);
    }

    /* Joining */

    @Override
    protected void init() {
        if (destroyed) return;
        final int ssrc = (Utilities.random.nextInt() & 0x7fffffff) | 1;
        joinCall(ssrc, "{\"fingerprints\": [], \"ufrag\": \"\", \"pwd\": \"\", \"ssrc\": " + ssrc + ", \"ssrc-groups\": []}");
    }

    @Override
    protected boolean isEngineFree() {
        return true;
    }

    @Override
    protected boolean canUseJoin() {
        return true;
    }

    @Override
    protected void onJoined(TLRPC.TL_dataJSON params, boolean isRtmpStream) {
        AndroidUtilities.runOnUIThread(this::onJoinAnswered);
    }

    private void onJoinAnswered() {
        if (destroyed) return;
        if (streamPlayer != null) {
            if (rejoining) {
                rejoining = false;
                // a no-op unless the player itself waits for the rejoin
                streamPlayer.rejoined();
            }
            return;
        }
        rejoining = false;
        startStreamPlayer();
    }

    @Override
    protected void onJoinFailed(TLRPC.TL_error err) {
        AndroidUtilities.runOnUIThread(() -> {
            // a lost rejoin is asked for again: the player may wait for it
            if (!destroyed && rejoining) {
                FileLog.d("[LivePlayer] rejoin failed: " + (err != null ? err.text : null));
                requestRejoin();
            }
        });
    }

    /** The check found the join lost: join again while the stream plays its buffer. */
    @Override
    protected void onJoinMissing() {
        requestRejoin();
    }

    @Override
    protected void onJoinConfirmed() {
        if (rejoinGapMs != 0 && SystemClock.elapsedRealtime() - lastRejoinAtMs >= REJOIN_RESET_AFTER_MS) {
            rejoinGapMs = 0;
            nextRejoinAtMs = 0;
        }
    }

    /**
     * Joins again, at once or after the current gap. Never more than one rejoin is deferred or
     * in flight; whoever asks meanwhile is served by it.
     */
    private void requestRejoin() {
        if (destroyed) return;
        rejoining = true;
        if (deferredRejoin != null || joinInFlight) return;
        final long wait = nextRejoinAtMs - SystemClock.elapsedRealtime();
        if (wait > 0) {
            FileLog.d("[LivePlayer] rejoin in " + wait + " ms");
            AndroidUtilities.runOnUIThread(deferredRejoin = () -> {
                deferredRejoin = null;
                rejoinNow();
            }, wait);
            return;
        }
        rejoinNow();
    }

    private void rejoinNow() {
        if (destroyed) return;
        final long now = SystemClock.elapsedRealtime();
        rejoinGapMs = rejoinGapMs == 0 ? REJOIN_MIN_GAP_MS : Math.min(rejoinGapMs * 2, REJOIN_MAX_GAP_MS);
        nextRejoinAtMs = now + rejoinGapMs;
        lastRejoinAtMs = now;
        init();
    }

    /* Stream */

    private void startStreamPlayer() {
        if (destroyed || streamPlayer != null) return;
        // nothing else reports the connection of an engine-free stream
        setConnected(true);
        streamPlayer = new RtmpStreamPlayer(currentAccount, inputCall, getCallStreamDatacenterId(), false, new RtmpStreamPlayer.Listener() {
            @Override
            public void onStreamChannels(ArrayList<TL_phone.TL_groupCallStreamChannel> channels) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed) return;
                    if (channels.isEmpty()) {
                        setEmptyStream(true);
                    } else {
                        setEmptyStream(false);
                        if (participant == null) {
                            participant = new TLRPC.TL_groupCallParticipant();
                            participant.peer = MessagesController.getInstance(currentAccount).getPeer(dialogId);
                            participant.video = new TLRPC.TL_groupCallParticipantVideo();
                            final TLRPC.TL_groupCallParticipantVideoSourceGroup sourceGroup = new TLRPC.TL_groupCallParticipantVideoSourceGroup();
                            sourceGroup.semantics = "SIM";
                            for (TL_phone.TL_groupCallStreamChannel channel : channels) {
                                sourceGroup.sources.add(channel.channel);
                            }
                            participant.video.source_groups.add(sourceGroup);
                            participant.video.endpoint = "unified";
                            participant.videoEndpoint = "unified";
                        }
                    }
                });
            }

            @Override
            public void onRejoinRequested() {
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed || streamPlayer == null) return;
                    FileLog.d("[LivePlayer] stream asks to rejoin");
                    requestRejoin();
                });
            }
        });
        outputTap = videoOutput != null ? new OutputTap(this, videoOutput) : null;
        streamPlayer.setVideoOutput(outputTap, null);
        streamPlayer.setVolume(volume);
        streamPlayer.setNetworkClass(ApplicationLoader.isConnectedToWiFi());
        streamPlayer.start();
    }

    private void stopStreamPlayer() {
        if (streamPlayer == null) return;
        final RtmpStreamPlayer player = streamPlayer;
        streamPlayer = null;
        outputTap = null;
        releasing.add(player);
        player.release(() -> AndroidUtilities.runOnUIThread(() -> releasing.remove(player)));
    }

    @Override
    protected void applyVolume() {
        if (streamPlayer != null) {
            streamPlayer.setVolume(volume);
        }
    }

    @Override
    protected void onNetworkClass(boolean wifi) {
        if (streamPlayer != null) {
            streamPlayer.setNetworkClass(wifi);
        }
    }

    @Override
    protected void onDestroy() {
        if (deferredRejoin != null) {
            AndroidUtilities.cancelRunOnUIThread(deferredRejoin);
            deferredRejoin = null;
        }
        rejoining = false;
        stopStreamPlayer();
        active.remove(this);
    }

    /* Picture */

    public @Nullable RtmpStreamPlayer.VideoOutput getVideoOutput() {
        return videoOutput;
    }

    /**
     * The picture goes into this output's Surface from now on, or nowhere for null. The previous
     * output's Surface may be released only through {@link #onOutputSurfaceChanged}.
     */
    public void setVideoOutput(@Nullable RtmpStreamPlayer.VideoOutput output) {
        if (videoOutput == output) return;
        videoOutput = output;
        outputTap = output != null ? new OutputTap(this, output) : null;
        if (streamPlayer != null) {
            streamPlayer.setVideoOutput(outputTap, null);
        }
    }

    @Override
    public void clearDisplay() {
        setVideoOutput(null);
    }

    /** The size of the picture as shown (rotation applied); 0 before the first one. Any thread. */
    public int getVideoWidth() {
        return videoWidth;
    }

    public int getVideoHeight() {
        return videoHeight;
    }

    /** Runs on the UI thread when {@link #getVideoWidth}/{@link #getVideoHeight} change. */
    public void setOnVideoSizeChanged(@Nullable Runnable listener) {
        onVideoSizeChanged = listener;
    }

    /**
     * An output's Surface came or is going: every player that shows it reads it again, and
     * {@code onOldSurfaceUnused} (may be null) runs on the UI thread once no stream player can
     * draw into the Surface the output had before. A Surface is released only from there.
     */
    public static void onOutputSurfaceChanged(@NonNull RtmpStreamPlayer.VideoOutput output, @Nullable Runnable onOldSurfaceUnused) {
        final ArrayList<RtmpStreamPlayer> livePlayers = new ArrayList<>();
        final ArrayList<OutputTap> taps = new ArrayList<>();
        for (int i = 0; i < active.size(); i++) {
            final RtmpLivePlayer p = active.get(i);
            if (p.videoOutput == output) {
                p.outputTap = new OutputTap(p, output);
            }
            if (p.streamPlayer != null) {
                livePlayers.add(p.streamPlayer);
                taps.add(p.outputTap);
            }
        }
        final ArrayList<RtmpStreamPlayer> releasedPlayers = new ArrayList<>(releasing);
        final int count = livePlayers.size() + releasedPlayers.size();
        if (count == 0) {
            if (onOldSurfaceUnused != null) {
                onOldSurfaceUnused.run();
            }
            return;
        }
        final int[] left = { count };
        // each stream player calls back once everything posted to it before is done
        final Runnable done = () -> AndroidUtilities.runOnUIThread(() -> {
            if (--left[0] == 0 && onOldSurfaceUnused != null) {
                onOldSurfaceUnused.run();
            }
        });
        for (int i = 0; i < livePlayers.size(); i++) {
            livePlayers.get(i).setVideoOutput(taps.get(i), done);
        }
        for (int i = 0; i < releasedPlayers.size(); i++) {
            releasedPlayers.get(i).release(done);
        }
    }

    /** The stream player's view of an output: notes the picture's size for the player's owners. */
    private static final class OutputTap implements RtmpStreamPlayer.VideoOutput {
        private final RtmpLivePlayer owner;
        private final RtmpStreamPlayer.VideoOutput target;

        OutputTap(RtmpLivePlayer owner, RtmpStreamPlayer.VideoOutput target) {
            this.owner = owner;
            this.target = target;
        }

        @Override
        public Surface getSurface() {
            return target.getSurface();
        }

        @Override
        public boolean isWatched() {
            return target.isWatched();
        }

        @Override
        public void onVideoSizeChanged(int width, int height, int unappliedRotationDegrees) {
            final boolean turned = unappliedRotationDegrees == 90 || unappliedRotationDegrees == 270;
            final int w = turned ? height : width, h = turned ? width : height;
            if (owner.videoWidth != w || owner.videoHeight != h) {
                owner.videoWidth = w;
                owner.videoHeight = h;
                AndroidUtilities.runOnUIThread(() -> {
                    if (owner.onVideoSizeChanged != null) {
                        owner.onVideoSizeChanged.run();
                    }
                });
            }
            target.onVideoSizeChanged(width, height, unappliedRotationDegrees);
        }
    }
}
