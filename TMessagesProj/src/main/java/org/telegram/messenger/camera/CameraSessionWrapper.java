package org.telegram.messenger.camera;

import androidx.annotation.Nullable;

import java.util.concurrent.CountDownLatch;

public class CameraSessionWrapper {
    public CameraSession camera1Session;

    public boolean isInitiated() {
        return camera1Session != null && camera1Session.isInitied();
    }

    public int getWorldAngle() {
        return camera1Session != null ? camera1Session.getWorldAngle() : 0;
    }

    public int getCurrentOrientation() {
        return camera1Session != null ? camera1Session.getCurrentOrientation() : 0;
    }

    public int getDisplayOrientation() {
        return camera1Session != null ? camera1Session.getDisplayOrientation() : 0;
    }

    @Deprecated
    public int getCameraId() {
        return camera1Session != null ? camera1Session.cameraInfo.cameraId : 0;
    }

    public void stopVideoRecording() {
        if (camera1Session != null) {
            camera1Session.stopVideoRecording();
        }
    }

    public void setOptimizeForBarcode(boolean optimize) {
        if (camera1Session != null) {
            camera1Session.setOptimizeForBarcode(optimize);
        }
    }

    public void setCurrentFlashMode(String flashMode) {
        if (camera1Session != null) {
            camera1Session.setCurrentFlashMode(flashMode);
        }
    }

    public String getCurrentFlashMode() {
        return camera1Session != null ? camera1Session.getCurrentFlashMode() : null;
    }

    public String getNextFlashMode() {
        return camera1Session != null ? camera1Session.getNextFlashMode() : null;
    }

    public boolean hasFlashModes() {
        return camera1Session != null && !camera1Session.availableFlashModes.isEmpty();
    }

    public void setFlipFront(boolean flip) {
        if (camera1Session != null) {
            camera1Session.setFlipFront(flip);
        }
    }

    public boolean isSameTakePictureOrientation() {
        return camera1Session == null || camera1Session.isSameTakePictureOrientation();
    }

    public void updateRotation() {
        if (camera1Session != null) {
            camera1Session.updateRotation();
        }
    }

    public void setZoom(float zoom) {
        if (camera1Session != null) {
            camera1Session.setZoom(zoom);
        }
    }

    public void focusToRect(android.graphics.Rect focusRect, android.graphics.Rect meteringRect) {
        if (camera1Session != null) {
            camera1Session.focusToRect(focusRect, meteringRect);
        }
    }

    public void destroy(boolean async, Runnable before, Runnable after) {
        if (camera1Session != null) {
            CameraController.getInstance().close(camera1Session, !async ? new CountDownLatch(1) : null, before, after);
        }
    }

    public Object getObject() {
        return camera1Session;
    }

    public static CameraSessionWrapper of(CameraSession session) {
        CameraSessionWrapper wrapper = new CameraSessionWrapper();
        wrapper.camera1Session = session;
        return wrapper;
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        if (obj instanceof CameraSession) {
            return obj == camera1Session;
        } else if (obj instanceof CameraSessionWrapper) {
            CameraSessionWrapper wrapper = (CameraSessionWrapper) obj;
            return wrapper == this || wrapper.camera1Session == camera1Session;
        }
        return false;
    }
}
