package org.telegram.messenger.voip;

import android.content.Context;
import android.view.Surface;
import android.view.WindowManager;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.Stories.LivePlayer;
import org.webrtc.CapturerObserver;
import org.webrtc.VideoFrame;

/**
 * Gives camera frames the rotation calls need. WebRTC's camera sessions rotate a frame by the display rotation;
 * calls keep their screen in portrait and rotate the video by the device orientation instead (the accelerometer,
 * {@link OrientationHelper}), or not at all while a live story records or rotation is disabled. This observer swaps
 * the display part of each frame's rotation for the device part and publishes the latter in
 * {@link OrientationHelper#cameraOrientation} and {@link OrientationHelper#cameraRotation} for the UI.
 */
final class CameraRotationObserver implements CapturerObserver {

    private final CapturerObserver target;
    private volatile boolean frontFacing;
    private OrientationHelper orientationHelper;

    CameraRotationObserver(CapturerObserver target, boolean frontFacing) {
        this.target = target;
        this.frontFacing = frontFacing;
    }

    /** The camera the next frames come from (a switch changes it). */
    void setFrontFacing(boolean frontFacing) {
        this.frontFacing = frontFacing;
    }

    @Override
    public void onCapturerStarted(boolean success) {
        if (success) {
            synchronized (this) {
                if (orientationHelper == null) {
                    orientationHelper = new OrientationHelper();
                    orientationHelper.start();
                }
            }
        }
        target.onCapturerStarted(success);
    }

    @Override
    public void onCapturerStopped() {
        synchronized (this) {
            if (orientationHelper != null) {
                orientationHelper.stop();
                orientationHelper = null;
            }
        }
        target.onCapturerStopped();
    }

    @Override
    public void onFrameCaptured(VideoFrame frame) {
        final boolean front = frontFacing;
        final int display = getDisplayRotation();
        // what the session added (Camera1Session/Camera2Session.getFrameOrientation)
        final int sessionPart = front ? display : (360 - display) % 360;

        int devicePart;
        synchronized (this) {
            devicePart = LivePlayer.recording != null || orientationHelper == null ? 0 : orientationHelper.getOrientation();
        }
        OrientationHelper.cameraOrientation = devicePart;
        if (front) {
            devicePart = (360 - devicePart) % 360;
        }
        OrientationHelper.cameraRotation = devicePart;

        final int rotation = ((frame.getRotation() - sessionPart + devicePart) % 360 + 360) % 360;
        if (rotation == frame.getRotation()) {
            target.onFrameCaptured(frame);
        } else {
            // the same buffer: the session releases its frame (and the buffer) after this call
            target.onFrameCaptured(new VideoFrame(frame.getBuffer(), rotation, frame.getTimestampNs()));
        }
    }

    // CameraSession.getDeviceOrientation, which is package-private
    private static int getDisplayRotation() {
        final WindowManager wm = (WindowManager) ApplicationLoader.applicationContext.getSystemService(Context.WINDOW_SERVICE);
        switch (wm.getDefaultDisplay().getRotation()) {
            case Surface.ROTATION_90:
                return 90;
            case Surface.ROTATION_180:
                return 180;
            case Surface.ROTATION_270:
                return 270;
            case Surface.ROTATION_0:
            default:
                return 0;
        }
    }
}
