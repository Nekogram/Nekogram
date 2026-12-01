package org.telegram.ui.Stories;

import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.TextureView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.broadcast.RtmpStreamPlayer;
import org.telegram.utils.pip.PipTextureView;

/**
 * An RTMP stream rendered straight into a PiP window's texture. The window keeps the texture
 * while it moves between windows; it comes back to us for release ({@link #release}), which
 * happens only once no stream player draws into it.
 */
public final class LiveStreamPipOutput implements RtmpStreamPlayer.VideoOutput, TextureView.SurfaceTextureListener {

    private final PipTextureView view;
    private volatile Surface surface;
    private boolean released;

    public LiveStreamPipOutput(@NonNull PipTextureView view) {
        this.view = view;
        view.setSurfaceTextureListener(this);
        final SurfaceTexture texture = view.getSurfaceTexture();
        if (texture != null) {
            surface = new Surface(texture);
        }
    }

    public @NonNull PipTextureView getView() {
        return view;
    }

    /**
     * Stops drawing into the window: {@code texture} (the window's, handed back to us, may be
     * null) and our Surface of it are released once no stream player draws into them.
     */
    public void release(@Nullable SurfaceTexture texture) {
        if (released) {
            if (texture != null) {
                RtmpLivePlayer.onOutputSurfaceChanged(this, texture::release);
            }
            return;
        }
        released = true;
        final Surface old = surface;
        surface = null;
        RtmpLivePlayer.onOutputSurfaceChanged(this, () -> {
            if (old != null) {
                old.release();
            }
            if (texture != null) {
                texture.release();
            }
        });
    }

    /* RtmpStreamPlayer.VideoOutput, on the player's thread */

    @Override
    public Surface getSurface() {
        return surface;
    }

    /** The window shows the stream whenever it exists. */
    @Override
    public boolean isWatched() {
        return true;
    }

    @Override
    public void onVideoSizeChanged(int width, int height, int unappliedRotationDegrees) {
    }

    /* The window's texture */

    @Override
    public void onSurfaceTextureAvailable(@NonNull SurfaceTexture texture, int width, int height) {
        if (released) return;
        surface = new Surface(texture);
        RtmpLivePlayer.onOutputSurfaceChanged(this, null);
    }

    @Override
    public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture texture, int width, int height) {
    }

    /** Only for a texture the window has let go of: it is released once nobody draws into it. */
    @Override
    public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture texture) {
        if (released) {
            // handed back to release(), which frees it
            return false;
        }
        final Surface old = surface;
        surface = null;
        RtmpLivePlayer.onOutputSurfaceChanged(this, () -> {
            if (old != null) {
                old.release();
            }
            texture.release();
        });
        return false;
    }

    @Override
    public void onSurfaceTextureUpdated(@NonNull SurfaceTexture texture) {
    }
}
