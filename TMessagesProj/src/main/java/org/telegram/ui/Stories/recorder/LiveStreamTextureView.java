package org.telegram.ui.Stories.recorder;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.broadcast.RtmpStreamPlayer;
import org.telegram.ui.Stories.RtmpLivePlayer;

/**
 * A plain TextureView an {@link RtmpLivePlayer} renders into. It measures itself to the
 * picture fitted into the given size (letterboxed, never stretched; the whole size before the
 * picture's size is known), and counts as watched only while it is on screen.
 * Its Surface is released only once no stream player can draw into it.
 */
@SuppressLint("ViewConstructor")
public class LiveStreamTextureView extends TextureView implements RtmpStreamPlayer.VideoOutput, TextureView.SurfaceTextureListener {

    public interface Listener {
        /** A new picture is in the texture. */
        void onFrame();

        /** {@link #getVideoWidth()}/{@link #getVideoHeight()} changed. */
        void onVideoSizeChanged();
    }

    private final Listener listener;
    private volatile Surface surface;
    private volatile boolean watched;
    private int videoWidth, videoHeight;

    public LiveStreamTextureView(@NonNull Context context, @NonNull Listener listener) {
        super(context);
        this.listener = listener;
        setOpaque(false);
        setSurfaceTextureListener(this);
    }

    /* Size of the picture */

    /** With the rotation applied; 0 while unknown. */
    public int getVideoWidth() {
        return videoWidth;
    }

    public int getVideoHeight() {
        return videoHeight;
    }

    /** Forgets the picture's size (another stream comes). */
    public void resetVideoSize() {
        if (videoWidth == 0 && videoHeight == 0) return;
        videoWidth = videoHeight = 0;
        requestLayout();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int maxWidth = getDefaultSize(Integer.MAX_VALUE, widthMeasureSpec);
        final int maxHeight = getDefaultSize(Integer.MAX_VALUE, heightMeasureSpec);
        if (videoWidth <= 0 || videoHeight <= 0 || maxWidth <= 0 || maxHeight <= 0) {
            setMeasuredDimension(maxWidth, maxHeight);
            return;
        }
        final float aspect = videoWidth / (float) videoHeight;
        final int width = Math.min(maxWidth, Math.round(maxHeight * aspect));
        final int height = Math.min(maxHeight, Math.round(maxWidth / aspect));
        setMeasuredDimension(width, height);
    }

    /* RtmpStreamPlayer.VideoOutput, on the player's thread */

    @Override
    public Surface getSurface() {
        return surface;
    }

    @Override
    public boolean isWatched() {
        return watched;
    }

    @Override
    public void onVideoSizeChanged(int width, int height, int unappliedRotationDegrees) {
        final boolean turned = unappliedRotationDegrees == 90 || unappliedRotationDegrees == 270;
        final int w = turned ? height : width, h = turned ? width : height;
        AndroidUtilities.runOnUIThread(() -> {
            if (videoWidth != w || videoHeight != h) {
                videoWidth = w;
                videoHeight = h;
                requestLayout();
                listener.onVideoSizeChanged();
            }
        });
    }

    /* Surface */

    @Override
    public void onSurfaceTextureAvailable(@NonNull SurfaceTexture surfaceTexture, int width, int height) {
        surface = new Surface(surfaceTexture);
        RtmpLivePlayer.onOutputSurfaceChanged(this, null);
    }

    @Override
    public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture surfaceTexture, int width, int height) {
    }

    @Override
    public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture surfaceTexture) {
        // the texture goes once no player draws into it
        final Surface old = surface;
        surface = null;
        RtmpLivePlayer.onOutputSurfaceChanged(this, () -> {
            if (old != null) {
                old.release();
            }
            surfaceTexture.release();
        });
        return false;
    }

    @Override
    public void onSurfaceTextureUpdated(@NonNull SurfaceTexture surfaceTexture) {
        listener.onFrame();
    }

    /* Watched: attached, in a visible window, and shown */

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateWatched();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        updateWatched();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateWatched();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        watched = isAttachedToWindow() && visibility == View.VISIBLE && isShown();
    }

    private void updateWatched() {
        watched = isAttachedToWindow() && getWindowVisibility() == View.VISIBLE && isShown();
    }
}
