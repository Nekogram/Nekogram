package org.telegram.messenger.voip;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.SharedConfig;
import org.webrtc.ContextUtils;
import org.webrtc.VideoSink;

import java.util.concurrent.CountDownLatch;

public class NativeInstance {

    private Instance.OnStateUpdatedListener onStateUpdatedListener;
    private Instance.OnSignalBarsUpdatedListener onSignalBarsUpdatedListener;
    private Instance.OnSignalingDataListener onSignalDataListener;
    private Instance.OnRemoteMediaStateUpdatedListener onRemoteMediaStateUpdatedListener;
    private long nativePtr;
    private String persistentStateFilePath;

    private PayloadCallback payloadCallback;
    private AudioLevelsCallback audioLevelsCallback;
    private VideoSourcesCallback unknownParticipantsCallback;
    private float[] temp = new float[1];

    private boolean isGroup;

    public static class SsrcGroup {
        public String semantics;
        public int[] ssrcs;
    }

    public interface BroadcastStateCallback {
        /** Called on a native thread: whether the call's broadcast plays (listener or unified format). */
        void onBroadcastStateChanged(boolean playing, boolean isUnified);
    }

    private BroadcastStateCallback broadcastStateCallback;

    public void setBroadcastStateCallback(BroadcastStateCallback callback) {
        broadcastStateCallback = callback;
    }

    private void onBroadcastStateChanged(boolean playing, boolean isUnified) {
        final BroadcastStateCallback callback = broadcastStateCallback;
        if (callback != null) {
            callback.onBroadcastStateChanged(playing, isUnified);
        }
    }

    /**
     * A listener-audio part read without decoding: its duration in ms, then one
     * "\n<endpointId>=<video channel>" per mapped endpoint; null when it is not one.
     */
    public static native String probeListenerAudio(byte[] data, int length);
    /** Opens a listener video part for its endpoint's tile. */
    public native void deliverListenerVideo(long timestampMs, byte[] data, int length);
    /** Decodes the part and queues it in the call's broadcast audio core. */
    public native boolean deliverListenerAudio(long timestampMs, byte[] data, int length);
    /** The playhead enters the segment at startUs (System.nanoTime() / 1000), offsetMs into it. */
    public native boolean playListenerAudio(long timestampMs, long startUs, int offsetMs);

    public interface PayloadCallback {
        void run(int ssrc, String value);
    }

    public interface AudioLevelsCallback {
        void run(int[] uids, float[] levels, boolean[] voice);
    }

    public interface VideoSourcesCallback {
        void run(long taskPtr, int[] ssrcs);
    }

    public static NativeInstance make(String version, Instance.Config config, String path, Instance.Endpoint[] endpoints, Instance.Proxy proxy, int networkType, Instance.EncryptionKey encryptionKey, VideoSink remoteSink, long videoCapturer, AudioLevelsCallback audioLevelsCallback, int audioDeviceMode, String opusDnnWeightsPath) {
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("create new tgvoip instance, version " + version);
        }
        NativeInstance instance = new NativeInstance();
        instance.persistentStateFilePath = path;
        instance.audioLevelsCallback = audioLevelsCallback;
        float aspectRatio = Math.min(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y) / (float) Math.max(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y);
        instance.nativePtr = makeNativeInstance(version, instance, config, path, endpoints, proxy, networkType, encryptionKey, remoteSink, videoCapturer, aspectRatio, audioDeviceMode, opusDnnWeightsPath);
        return instance;
    }

    public static NativeInstance makeGroup(String logPath, long videoCapturer, boolean screencast, boolean noiseSupression, PayloadCallback payloadCallback, AudioLevelsCallback audioLevelsCallback, VideoSourcesCallback unknownParticipantsCallback, boolean isConference, int audioDeviceMode, boolean referenceEngine, OpusDred.GroupSettings dred) {
        ContextUtils.initialize(ApplicationLoader.applicationContext);
        NativeInstance instance = new NativeInstance();
        instance.payloadCallback = payloadCallback;
        instance.audioLevelsCallback = audioLevelsCallback;
        instance.unknownParticipantsCallback = unknownParticipantsCallback;
        instance.isGroup = true;
        instance.nativePtr = makeGroupNativeInstance(instance, logPath, SharedConfig.disableVoiceAudioEffects, videoCapturer, screencast, noiseSupression, isConference, audioDeviceMode, referenceEngine, dred.weightsPath, dred.fixedPacketLossPercent, dred.receiveEnabled);
        return instance;
    }

    public int getPeerCapabilities() {
        return 0;
    }

    public boolean isGroup() {
        return isGroup;
    }

    public void setOnStateUpdatedListener(Instance.OnStateUpdatedListener listener) {
        onStateUpdatedListener = listener;
    }

    public void setOnSignalBarsUpdatedListener(Instance.OnSignalBarsUpdatedListener listener) {
        onSignalBarsUpdatedListener = listener;
    }

    public void setOnSignalDataListener(Instance.OnSignalingDataListener listener) {
        onSignalDataListener = listener;
    }

    public void setOnRemoteMediaStateUpdatedListener(Instance.OnRemoteMediaStateUpdatedListener listener) {
        onRemoteMediaStateUpdatedListener = listener;
    }

    private void onStateUpdated(int state/*, boolean */) {
        if (onStateUpdatedListener != null) {
            onStateUpdatedListener.onStateUpdated(state, false);
        }
    }

    private void onSignalBarsUpdated(int signalBars) {
        if (onSignalBarsUpdatedListener != null) {
            onSignalBarsUpdatedListener.onSignalBarsUpdated(signalBars);
        }
    }

    private void onSignalingData(byte[] data) {
        if (onSignalDataListener != null) {
            onSignalDataListener.onSignalingData(data);
        }
    }

    private void onRemoteMediaStateUpdated(int audioState, int videoState) {
        if (onRemoteMediaStateUpdatedListener != null) {
            onRemoteMediaStateUpdatedListener.onMediaStateUpdated(audioState, videoState);
        }
    }

    //group calls
    private void onNetworkStateUpdated(boolean connected, boolean inTransition) {
        if (onStateUpdatedListener != null) {
            AndroidUtilities.runOnUIThread(() -> onStateUpdatedListener.onStateUpdated(connected ? 1 : 0, inTransition));
        }
    }

    private void onAudioLevelsUpdated(int[] uids, float[] levels, boolean[] voice) {
        if (isGroup && uids != null && uids.length == 0) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> audioLevelsCallback.run(uids, levels, voice));
    }

    private void onParticipantDescriptionsRequired(long taskPtr, int[] ssrcs) {
        if (unknownParticipantsCallback == null) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> unknownParticipantsCallback.run(taskPtr, ssrcs));
    }

    private void onEmitJoinPayload(String json, int ssrc) {
        try {
            AndroidUtilities.runOnUIThread(() -> payloadCallback.run(ssrc, json));
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public native void setJoinResponsePayload(String payload);
    public native void prepareForStream(boolean isRtpStream);
    public native void resetGroupInstance(boolean set, boolean disconnect);

    private Instance.FinalState finalState;
    private CountDownLatch stopBarrier;
    private void onStop(Instance.FinalState state) {
        finalState = state;
        if (stopBarrier != null) {
            stopBarrier.countDown();
        }
    }

    public Instance.FinalState stop() {
        stopBarrier = new CountDownLatch(1);
        stopNative();
        try {
            stopBarrier.await();
        } catch (Exception e) {
            FileLog.e(e);
        }
        return finalState;
    }

    public void stopGroup() {
        stopGroupNative();
    }

    private static native long makeGroupNativeInstance(NativeInstance instance, String persistentStateFilePath, boolean highQuality, long videoCapturer, boolean screencast, boolean noiseSupression, boolean conference, int audioDeviceMode, boolean referenceEngine, String opusDnnWeightsPath, int dredFixedPacketLossPercent, boolean dredReceiveEnabled);
    private static native long makeNativeInstance(String version, NativeInstance instance, Instance.Config config, String persistentStateFilePath, Instance.Endpoint[] endpoints, Instance.Proxy proxy, int networkType, Instance.EncryptionKey encryptionKey, VideoSink remoteSink, long videoCapturer, float aspectRatio, int audioDeviceMode, String opusDnnWeightsPath);
    public static native long createVideoCapturer(VideoSink localSink, int type);
    public static native void setVideoStateCapturer(long videoCapturer, int videoState);
    public static native void switchCameraCapturer(long videoCapturer, boolean front);
    public static native void destroyVideoCapturer(long videoCapturer);

    public native void onMediaDescriptionAvailable(long taskPtr, VoIPService.RequestedParticipant[] ssrcs);
    public native void setNoiseSuppressionEnabled(boolean value);
    /** Live captions: keep the incoming audio of group call participants, and the own microphone's (as recorded, under
     *  ssrc 0), 16 kHz mono, for {@link #readIncomingAudio}. */
    public static void setIncomingAudioCapture(boolean enabled) {
        // the own microphone comes from the recorder itself, so tgcalls stays untouched
        ownAudioCapture = enabled;
        updateRecordedSamplesCallback();
        setIncomingAudioCaptureNative(enabled);
    }

    /*
     * The own microphone's level in a private call. tgcalls reports only the peer's level there
     * (InstanceV2 has no own one), so it is measured on the recorded samples, as tgcalls's
     * AudioCapturePostProcessor did: the peak of every 1200 samples, over 8000.
     */
    private static volatile boolean ownAudioCapture;
    private static volatile boolean ownAudioLevelMeter;
    private static volatile float ownAudioLevel;
    private static int ownPeak, ownPeakCount;

    /** Measure the own microphone's level from the recorder (a private call); off clears it. */
    public static void setOwnAudioLevelMeter(boolean enabled) {
        ownAudioLevelMeter = enabled;
        if (!enabled) {
            ownAudioLevel = 0;
        }
        updateRecordedSamplesCallback();
    }

    /** The own microphone's latest level, 0 without the meter or without samples from the recorder. */
    public static float getOwnAudioLevel() {
        return ownAudioLevelMeter ? ownAudioLevel : 0;
    }

    private static synchronized void updateRecordedSamplesCallback() {
        CallAudioDevice.setOnRecordedSamples(ownAudioCapture || ownAudioLevelMeter ? NativeInstance::onRecordedSamples : null);
    }

    // the recorder's thread
    private static void onRecordedSamples(byte[] data, int sampleRate, int channels) {
        if (ownAudioLevelMeter) {
            measureOwnLevel(data, Math.max(1, channels));
        }
        if (ownAudioCapture) {
            pushOwnAudio(data, sampleRate, channels);
        }
    }

    private static void measureOwnLevel(byte[] data, int channels) {
        // little-endian PCM16; the first channel
        final int step = 2 * channels;
        for (int i = 0; i + 1 < data.length; i += step) {
            final int sample = Math.abs((short) ((data[i] & 0xff) | (data[i + 1] << 8)));
            if (sample > ownPeak) {
                ownPeak = sample;
            }
            if (++ownPeakCount >= 1200) {
                ownAudioLevel = ownPeak / 8000f;
                ownPeak = 0;
                ownPeakCount = 0;
            }
        }
    }
    private static native void setIncomingAudioCaptureNative(boolean enabled);
    private static native void pushOwnAudio(byte[] data, int sampleRate, int channels);
    /** The incoming audio since the last call: [ssrc int32, samples int32, PCM16 × samples] per participant, little-endian; null if none. */
    public static native byte[] readIncomingAudio();
    public native void activateVideoCapturer(long videoCapturer);
    public native void clearVideoCapturer();
    private native long addIncomingVideoOutputNative(int quality, String endpointId, SsrcGroup[] ssrcGroups, VideoSink remoteSink, long userId);
    private native void removeIncomingVideoOutputNative(long nativeRemoteSink);

    // The UI's sink per endpoint, for broadcast tiles decoded in Java.
    private final java.util.HashMap<String, VideoSink> incomingSinks = new java.util.HashMap<>();
    private final java.util.HashMap<Long, String> incomingSinkEndpoints = new java.util.HashMap<>();

    public long addIncomingVideoOutput(int quality, String endpointId, SsrcGroup[] ssrcGroups, VideoSink remoteSink, long userId) {
        final long handle = addIncomingVideoOutputNative(quality, endpointId, ssrcGroups, remoteSink, userId);
        synchronized (incomingSinks) {
            if (endpointId != null && remoteSink != null) {
                incomingSinks.put(endpointId, remoteSink);
                incomingSinkEndpoints.put(handle, endpointId);
            }
        }
        return handle;
    }

    public void removeIncomingVideoOutput(long nativeRemoteSink) {
        synchronized (incomingSinks) {
            if (nativeRemoteSink == 0) {
                incomingSinks.clear();
                incomingSinkEndpoints.clear();
            } else {
                final String endpointId = incomingSinkEndpoints.remove(nativeRemoteSink);
                if (endpointId != null) {
                    incomingSinks.remove(endpointId);
                }
            }
        }
        removeIncomingVideoOutputNative(nativeRemoteSink);
    }

    /** The sink the UI registered for the endpoint, or null. Any thread. */
    public VideoSink getIncomingVideoSink(String endpointId) {
        synchronized (incomingSinks) {
            return incomingSinks.get(endpointId);
        }
    }
    public native void setVideoEndpointQuality(String endpointId, int quality);
    public native void setGlobalServerConfig(String serverConfigJson);
    public native void setBufferSize(int size);
    public native void setNetworkType(int networkType);
    public native void setMuteMicrophone(boolean muteMicrophone);
    public native void setVolume(int ssrc, double volume);
    public native void setAudioOutputGainControlEnabled(boolean enabled);
    public native void setEchoCancellationStrength(int strength);
    public native String getLastError();
    public native String getDebugInfo();
    public native long getPreferredRelayId();
    public native Instance.TrafficStats getTrafficStats();
    public native byte[] getPersistentState();
    private native void stopNative();
    private native void stopGroupNative();
    public native void setupOutgoingVideo(VideoSink localSink, int type);
    public native void setupOutgoingVideoCreated(long videoCapturer);
    public native void switchCamera(boolean front);
    public native void setVideoState(int videoState);
    public native void onSignalingDataReceive(byte[] data);
    public native boolean hasVideoCapturer();
    public native void setConferenceCallId(long call_id);
    public static native String[] getAllVersions();
}
