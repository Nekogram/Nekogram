package org.telegram.ui.Stories;

import static org.telegram.messenger.voip.VoIPService.QUALITY_FULL;

import android.Manifest;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.os.Build;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.broadcast.BroadcastController;
import org.telegram.messenger.broadcast.RtmpStreamPlayer;
import org.telegram.messenger.voip.CallAudioDevice;
import org.telegram.messenger.voip.GroupCallEngine;
import org.telegram.messenger.voip.Instance;
import org.telegram.messenger.voip.NativeInstance;
import org.telegram.messenger.voip.OpusDred;
import org.telegram.messenger.voip.VoIPService;
import org.telegram.messenger.voip.VoipAudioManager;
import org.telegram.messenger.voip.broadcast.BroadcastListenerSession;
import org.telegram.messenger.voip.broadcast.RtmpStreamVideoSinks;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_phone;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.ui.Components.PermissionRequest;
import org.telegram.ui.Components.voip.VoIPHelper;
import org.webrtc.VideoFrame;
import org.webrtc.VideoSink;

import java.util.ArrayList;
import java.util.HashSet;

/**
 * A live story through the call engine: our own broadcast (camera and microphone), or watching an
 * RTC live story. The picture goes to the display sink ({@link #setDisplaySink}).
 */
public class RtcLivePlayer extends LivePlayer implements AudioManager.OnAudioFocusChangeListener {

    public static final int QUALITY = QUALITY_FULL;

    private boolean isMuted = false;
    @Override
    public boolean isMuted() {
        return outgoing && isMuted;
    }
    @Override
    public void setMuted(boolean muted) {
        if (!outgoing || isMuted == muted)
            return;
        isMuted = muted;
        if (instance != null) {
            instance.setMuteMicrophone(isMuted);
        }
    }

    @Override
    public boolean canContinueEmptyStream() {
        return !(
            destroyed ||
            outgoing ||
            !emptyStream ||
            LivePlayer.recording != null ||
            call == null ||
            call.rtmp_stream ||
            !call.creator
        );
    }

    @Override
    public void continueStreaming() {
        if (outgoing) return;

        PermissionRequest.ensureAllPermissions(R.raw.permission_request_camera, R.string.PermissionNoCameraMicVideo, new String[] { Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO }, granted -> {
            if (!granted) return;

            if (destroyed) return;

            outgoing = true;
            isFront = true;
            setPolling(false);

            LivePlayer.recording = this;

            recordingVideoCapturer = NativeInstance.createVideoCapturer(instanceSink, isFront ? 1 : 0);
            stopGroupInstance();
            configureAudio();
            init();

            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.liveStoryUpdated, inputCall.id);
        });
    }

    private NativeInstance instance;

    private final VoIPService.ProxyVideoSink instanceSink;
    private boolean isFront;
    private long recordingVideoCapturer;

    RtcLivePlayer(
        Context context,
        int currentAccount,
        TL_stories.StoryItem storyItem,
        long dialogId,
        int storyId,
        boolean isRtmpStream,
        TLRPC.InputGroupCall inputCall,

        boolean outgoing,
        boolean isFront
    ) {
        super(context, currentAccount, storyItem, dialogId, storyId, isRtmpStream, inputCall, outgoing);
        this.isFront = isFront;

        instanceSink = new VoIPService.ProxyVideoSink() {
            @Override
            public synchronized void onFrame(VideoFrame frame) {
                super.onFrame(frame);
                if (emptyStream) {
                    AndroidUtilities.runOnUIThread(() -> setEmptyStream(false));
                }
            }
        };

        if (outgoing) {
            recordingVideoCapturer = NativeInstance.createVideoCapturer(instanceSink, isFront ? 1 : 0);
        }

        configureAudio();
    }

    private boolean listeningToAudioFocus;
    private boolean hasAudioFocus;

    private void configureAudio() {
        if (Build.VERSION.SDK_INT >= 21) {
            CallAudioDevice.setPlayoutUsage(AudioAttributes.USAGE_MEDIA);
            CallAudioDevice.setPlayoutStreamType(AudioManager.USE_DEFAULT_STREAM_TYPE);
        }

        final AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (isRtmpStream) {
            am.setMode(AudioManager.MODE_NORMAL);
            am.setBluetoothScoOn(false);
        } else if (outgoing) {
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);

            int focusResult = am.requestAudioFocus(this, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            listeningToAudioFocus = hasAudioFocus = focusResult == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;

            final VoipAudioManager vam = VoipAudioManager.get();
            am.setBluetoothScoOn(false);
            vam.setSpeakerphoneOn(true);
        }
    }

    @Override
    public void onAudioFocusChange(int focusChange) {
        hasAudioFocus = focusChange == AudioManager.AUDIOFOCUS_GAIN;
    }

    @Override
    protected boolean isEngineFree() {
        return false;
    }

    @Override
    protected boolean canUseJoin() {
        return instance != null;
    }

    @Override
    protected void onJoined(TLRPC.TL_dataJSON params, boolean isRtmpStream) {
        final boolean isChannelStreaming;
        if (params != null && !params.data.startsWith("{\"stream\":true")) {
            isChannelStreaming = false;
            if (instance != null) {
                instance.setJoinResponsePayload(params.data);
            }
        } else {
            isChannelStreaming = !isRtmpStream;
            if (instance != null) {
                instance.prepareForStream(isRtmpStream);
            }
        }
        if (outgoing) {
            instance.setMuteMicrophone(isMuted);
            instance.activateVideoCapturer(recordingVideoCapturer);
            instance.setupOutgoingVideoCreated(recordingVideoCapturer);
        } else if (isRtmpStream) {
            // the stream's player runs without the engine; after a rejoin it goes on
            AndroidUtilities.runOnUIThread(this::startRtmpStreamPlayer);
        } else if (!broadcastListenerRejoining) {
            // (a rejoin keeps the engine and the outputs it already has)
            if (participant == null) {
                final TL_phone.getGroupCall req3 = new TL_phone.getGroupCall();
                req3.call = inputCall;
                req3.limit = 10;
                ConnectionsManager.getInstance(currentAccount).sendRequest(req3, (response, error) -> {
                    if (response instanceof TL_phone.groupCall) {
                        final TL_phone.groupCall r = (TL_phone.groupCall) response;

                        MessagesController.getInstance(currentAccount).putUsers(r.users, false);
                        MessagesController.getInstance(currentAccount).putChats(r.chats, false);

                        if (instance == null || destroyed) {
                            return;
                        }
                        for (int i = 0; i < r.participants.size(); ++i) {
                            if (DialogObject.getPeerDialogId(r.participants.get(i).peer) == dialogId) {
                                participant = r.participants.get(i);
                                break;
                            }
                        }

                        if (participant != null && participant.video != null) {
                            instance.addIncomingVideoOutput(
                                QUALITY,
                                participant.video.endpoint,
                                pushSources(createSsrcGroups(participant.video)),
                                instanceSink,
                                DialogObject.getPeerDialogId(participant.peer)
                            );
                            setWatchedEndpoint(participant.video.endpoint);
                        } else {
                            AndroidUtilities.runOnUIThread(() -> {
                                setEmptyStream(true);
                            });
                        }
                    }
                });
            } else if (participant.video != null) {
                instance.addIncomingVideoOutput(
                    QUALITY,
                    participant.video.endpoint,
                    pushSources(createSsrcGroups(participant.video)),
                    instanceSink,
                    DialogObject.getPeerDialogId(participant.peer)
                );
                setWatchedEndpoint(participant.video.endpoint);
            } else {
                AndroidUtilities.runOnUIThread(() -> {
                    setEmptyStream(true);
                });
            }
        }
    }

    @Override
    protected void onJoinCompleted() {
        if (broadcastListenerRejoining) {
            broadcastListenerRejoining = false;
            if (broadcastListenerSession != null) {
                broadcastListenerSession.rejoined();
            }
        }
    }

    @Override
    protected void init() {
        if (destroyed) return;

        instance = NativeInstance.makeGroup(
                VoIPHelper.getLogFilePath("live_" + inputCall.id),
                0,
                false,
                SharedConfig.noiseSupression,
                this::joinCall,
                (uids, levels, voice) -> {

                },
                (taskPtr, unknown) -> {
                    if (instance == null) {
                        return;
                    }

                    final TL_phone.getGroupParticipants req = new TL_phone.getGroupParticipants();
                    req.call = inputCall;
                    req.offset = "";
                    for (int a = 0; a < unknown.length; a++) {
                        req.sources.add(unknown[a]);
                    }
                    ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> {
                        if (res instanceof TL_phone.groupParticipants) {
                            final TL_phone.groupParticipants r = (TL_phone.groupParticipants) res;
                            MessagesController.getInstance(currentAccount).putUsers(r.users, false);
                            MessagesController.getInstance(currentAccount).putChats(r.chats, false);

                            if (instance == null) {
                                return;
                            }
                            final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
                            final ArrayList<VoIPService.RequestedParticipant> loaded = new ArrayList<>();
                            for (int i = 0; i < unknown.length; ++i) {
                                final int src = unknown[i];

                                for (TLRPC.GroupCallParticipant p : r.participants) {
                                    if (p.source == src) {
                                        loaded.add(new VoIPService.RequestedParticipant(p, src));
                                        break;
                                    }
                                }
                            }

                            instance.onMediaDescriptionAvailable(taskPtr, loaded.toArray(new VoIPService.RequestedParticipant[0]));
                        }
                    });
                },
                false,
                CallAudioDevice.MODE_LEGACY,
                GroupCallEngine.isReference(currentAccount),
                OpusDred.GroupSettings.NONE
        );
        final NativeInstance createdInstance = instance;
        instance.setBroadcastStateCallback((playing, isUnified) -> AndroidUtilities.runOnUIThread(() -> {
            if (destroyed || instance != createdInstance || isUnified || isRtmpStream) return;
            if (playing) {
                startBroadcastListenerSession();
            } else {
                stopBroadcastListenerSession();
            }
        }));
        instance.setOnStateUpdatedListener(new Instance.OnStateUpdatedListener() {
            @Override
            public void onStateUpdated(int state, boolean inTransition) {
                FileLog.d("[LivePlayer] connectionState = " + state);
                setConnected(
                    state == Instance.STATE_ESTABLISHED ||
                    state == Instance.STATE_WAIT_INIT ||
                    state == Instance.STATE_WAIT_INIT_ACK
                );
            }
        });
        instance.resetGroupInstance(false, false);
    }

    private final HashSet<Integer> srcs = new HashSet<>();

    @Override
    protected void applyVolume() {
        if (rtmpStreamPlayer != null) {
            rtmpStreamPlayer.setVolume(volume);
        }
        if (instance == null) return;
        for (int src : srcs)
            instance.setVolume(src, volume);
    }

    // A call that turns out to be an RTMP stream only from the join's answer plays in the app's
    // own player too, its picture through WebRTC sinks.
    private RtmpStreamPlayer rtmpStreamPlayer;
    private RtmpStreamVideoSinks rtmpStreamVideoSinks;
    private boolean rtmpStreamRejoining;

    private void startRtmpStreamPlayer() {
        if (rtmpStreamPlayer != null && rtmpStreamRejoining) {
            rtmpStreamRejoining = false;
            rtmpStreamPlayer.rejoined();
            return;
        }
        if (destroyed || instance == null || rtmpStreamPlayer != null) return;
        rtmpStreamPlayer = new RtmpStreamPlayer(currentAccount, inputCall, getCallStreamDatacenterId(), false, new RtmpStreamPlayer.Listener() {
            @Override
            public void onStreamChannels(ArrayList<TL_phone.TL_groupCallStreamChannel> channels) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed) return;
                    if (channels.isEmpty()) {
                        setEmptyStream(true);
                    } else if (participant == null) {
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
                });
            }

            @Override
            public void onRejoinRequested() {
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed || rtmpStreamPlayer == null) return;
                    FileLog.d("[LivePlayer] stream asks to rejoin");
                    // join again and let the player play its buffer through the rejoin
                    rtmpStreamRejoining = true;
                    init();
                });
            }
        });
        // the story's view takes WebRTC frames
        rtmpStreamVideoSinks = new RtmpStreamVideoSinks();
        rtmpStreamVideoSinks.addSink(instanceSink);
        rtmpStreamPlayer.setVideoOutput(rtmpStreamVideoSinks, null);
        rtmpStreamPlayer.setVolume(volume);
        rtmpStreamPlayer.setNetworkClass(ApplicationLoader.isConnectedToWiFi());
        rtmpStreamPlayer.start();
    }

    // Listener-format broadcast (an RTC live story we watch) plays in a session of
    // the app's own; the call's native audio core outputs it.
    private BroadcastListenerSession broadcastListenerSession;
    private volatile boolean broadcastListenerRejoining;

    private void startBroadcastListenerSession() {
        if (destroyed || instance == null || broadcastListenerSession != null) return;
        final NativeInstance sessionInstance = instance;
        broadcastListenerSession = new BroadcastListenerSession(currentAccount, inputCall, getCallStreamDatacenterId(), instance, () -> AndroidUtilities.runOnUIThread(() -> {
            if (destroyed || instance != sessionInstance) return;
            FileLog.d("[LivePlayer] broadcast asks to rejoin");
            // the engine joins again (mode none keeps the broadcast), and the session
            // plays its buffer through the rejoin
            broadcastListenerRejoining = true;
            instance.resetGroupInstance(true, false);
        }));
        broadcastListenerSession.setNetworkClass(ApplicationLoader.isConnectedToWiFi());
        updateBroadcastVideoRequests();
        broadcastListenerSession.start();
    }

    // The streamer's tile, which the broadcast video follows too.
    private String watchedEndpoint;

    private void setWatchedEndpoint(String endpoint) {
        AndroidUtilities.runOnUIThread(() -> {
            watchedEndpoint = endpoint;
            updateBroadcastVideoRequests();
        });
    }

    private void updateBroadcastVideoRequests() {
        if (broadcastListenerSession == null) return;
        final java.util.ArrayList<BroadcastController.VideoChannelRequest> requests = new java.util.ArrayList<>();
        if (watchedEndpoint != null) {
            requests.add(new BroadcastController.VideoChannelRequest(watchedEndpoint, BroadcastController.QUALITY_THUMBNAIL, QUALITY));
        }
        broadcastListenerSession.setRequestedVideoChannels(requests);
    }

    private void stopBroadcastListenerSession() {
        if (broadcastListenerSession != null) {
            broadcastListenerSession.stop();
            broadcastListenerSession = null;
        }
        broadcastListenerRejoining = false;
    }

    private void stopGroupInstance() {
        // the listener session stops before the engine: its native calls need the call alive
        stopBroadcastListenerSession();
        if (instance != null) {
            Utilities.globalQueue.postRunnable(instance::stopGroup);
            srcs.clear();
            instance = null;
        }
        if (rtmpStreamPlayer != null) {
            final RtmpStreamVideoSinks videoSinks = rtmpStreamVideoSinks;
            rtmpStreamPlayer.release(videoSinks != null ? videoSinks::release : null);
            rtmpStreamPlayer = null;
            rtmpStreamVideoSinks = null;
        }
        rtmpStreamRejoining = false;
    }

    @Override
    protected void onJoinMissing() {
        stopGroupInstance();
        init();
    }

    @Override
    protected void onNetworkClass(boolean wifi) {
        if (rtmpStreamPlayer != null) {
            rtmpStreamPlayer.setNetworkClass(wifi);
        }
        if (broadcastListenerSession != null) {
            broadcastListenerSession.setNetworkClass(wifi);
        }
    }

    private NativeInstance.SsrcGroup[] pushSources(NativeInstance.SsrcGroup[] ssrc) {
        for (int i = 0; i < (ssrc == null ? 0 : ssrc.length); ++i) {
            for (int j = 0; j < ssrc[i].ssrcs.length; ++j) {
                srcs.add(ssrc[i].ssrcs[j]);
            }
        }
        if (!destroyed) {
            applyVolume();
        }
        return ssrc;
    }

    private VideoSink displaySink;
    public VideoSink getDisplaySink() {
        return displaySink;
    }
    public void setDisplaySink(VideoSink sink) {
        if (displaySink == sink) return;
        instanceSink.setTarget(displaySink = sink);
    }

    @Override
    public void clearDisplay() {
        setDisplaySink(null);
    }

    @Override
    protected void onDestroy() {
        if (outgoing) {
            instanceSink.setTarget(null);
            NativeInstance.destroyVideoCapturer(recordingVideoCapturer);
        }
        stopGroupInstance();

        if (listeningToAudioFocus) {
            final AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            am.abandonAudioFocus(this);
            hasAudioFocus = false;
            listeningToAudioFocus = false;
        }
        if (outgoing) {
            final VoipAudioManager vam = VoipAudioManager.get();
            vam.setSpeakerphoneOn(false);
        }
    }

    @Override
    public void switchCamera() {
        if (!outgoing) return;
        NativeInstance.switchCameraCapturer(recordingVideoCapturer, isFront = !isFront);
    }

    private NativeInstance.SsrcGroup[] createSsrcGroups(TLRPC.TL_groupCallParticipantVideo video) {
        if (video.source_groups.isEmpty()) {
            return null;
        }
        final NativeInstance.SsrcGroup[] result = new NativeInstance.SsrcGroup[video.source_groups.size()];
        for (int a = 0; a < result.length; a++) {
            result[a] = new NativeInstance.SsrcGroup();
            final TLRPC.TL_groupCallParticipantVideoSourceGroup group = video.source_groups.get(a);
            result[a].semantics = group.semantics;
            result[a].ssrcs = new int[group.sources.size()];
            for (int b = 0; b < result[a].ssrcs.length; b++) {
                result[a].ssrcs[b] = group.sources.get(b);
            }
        }
        return result;
    }
}
