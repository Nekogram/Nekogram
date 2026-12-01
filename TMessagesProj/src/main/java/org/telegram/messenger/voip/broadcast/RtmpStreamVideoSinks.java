package org.telegram.messenger.voip.broadcast;

import android.view.Surface;

import org.telegram.messenger.broadcast.RtmpStreamPlayer;
import org.telegram.messenger.voip.VideoCapturerDevice;
import org.telegram.messenger.voip.VoIPService;
import org.webrtc.EglBase;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.VideoFrame;
import org.webrtc.VideoSink;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Hands an RTMP stream's picture to VideoSinks, for the views that take WebRTC frames
 * (the call's tiles, PiP, a live story): the player renders into a SurfaceTexture on
 * the calls' EGL context and every frame goes to each sink.
 */
public final class RtmpStreamVideoSinks implements RtmpStreamPlayer.VideoOutput {

    private final CopyOnWriteArrayList<VideoSink> sinks = new CopyOnWriteArrayList<>();
    private SurfaceTextureHelper textureHelper;
    private Surface surface;

    public RtmpStreamVideoSinks() {
        final EglBase eglBase = VideoCapturerDevice.getEglBase();
        textureHelper = SurfaceTextureHelper.create("RtmpStreamTexture", eglBase != null ? eglBase.getEglBaseContext() : null);
        if (textureHelper != null) {
            surface = new Surface(textureHelper.getSurfaceTexture());
            textureHelper.startListening(this::onFrame);
        }
    }

    public void addSink(VideoSink sink) {
        if (sink != null && !sinks.contains(sink)) {
            sinks.add(sink);
        }
    }

    public void removeSink(VideoSink sink) {
        sinks.remove(sink);
    }

    /** Call once the player no longer draws into the surface (RtmpStreamPlayer.release's callback). */
    public void release() {
        sinks.clear();
        if (textureHelper != null) {
            textureHelper.stopListening();
            textureHelper.dispose();
            textureHelper = null;
        }
        if (surface != null) {
            surface.release();
            surface = null;
        }
    }

    private void onFrame(VideoFrame frame) {
        for (VideoSink sink : sinks) {
            sink.onFrame(frame);
        }
    }

    @Override
    public Surface getSurface() {
        return surface;
    }

    /** A sink watches unless it is a proxy that hands its frames to nobody. */
    @Override
    public boolean isWatched() {
        for (VideoSink sink : sinks) {
            if (!(sink instanceof VoIPService.ProxyVideoSink) || !((VoIPService.ProxyVideoSink) sink).isUnused()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onVideoSizeChanged(int width, int height, int unappliedRotationDegrees) {
        if (textureHelper != null) {
            textureHelper.setTextureSize(width, height);
            textureHelper.setFrameRotation(unappliedRotationDegrees);
        }
    }
}
