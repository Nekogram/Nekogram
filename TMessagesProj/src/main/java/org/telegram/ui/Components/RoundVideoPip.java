package org.telegram.ui.Components;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.utils.pip.PipContent;
import org.telegram.utils.pip.PipCoordinator;
import org.telegram.utils.pip.PipSession;
import org.telegram.utils.pip.PipTextureView;
import org.telegram.utils.roundvideo.RoundVideoRenderer;
import org.telegram.utils.roundvideo.RoundVideoTimebase;
import org.telegram.utils.roundvideo.RoundVideoTimeline;

/**
 * The round video played by {@link MediaController} while its message is not on screen:
 * a circle inside the app, never an overlay and never system PiP. MediaController moves the
 * player between the chat and {@link #getTarget()}.
 */
public final class RoundVideoPip implements PipContent {

    private final PipSession session;
    private @Nullable PipTextureView target;
    private @Nullable RoundVideoRenderer shapeRenderer;

    public RoundVideoPip() {
        session = PipCoordinator.getInstance().register(this);
    }

    /** Shows the window; {@code placeholder} stays until the player draws into the target. */
    public @Nullable PipTextureView show(@NonNull Activity activity, @Nullable Bitmap placeholder) {
        target = session.startFloating(activity, placeholder, true);
        return target;
    }

    public @Nullable PipTextureView getTarget() {
        return target;
    }

    /** What the window shows now, for the chat to keep until the player draws there. */
    public @Nullable Bitmap getCurrentFrame() {
        return session.getFloatingFrame();
    }

    /** Closed by MediaController: the player is already elsewhere or released. */
    public void close() {
        session.dismiss();
    }

    public void setHidden(boolean hidden) {
        session.setFloatingHidden(hidden);
    }

    /** Another message is played or its chat settings changed. */
    public void invalidate() {
        session.invalidate();
    }

    private static @Nullable MessageObject getMessage() {
        return MediaController.getInstance().getPlayingMessageObject();
    }

    /* PipContent */

    @Override
    public int getFloatingShape() {
        return SHAPE_ROUND;
    }

    @Override
    public boolean isMaskedByContent() {
        final MessageObject message = getMessage();
        return message != null && message.hasRoundVideoDisplay();
    }

    @Override
    public @Nullable RoundVideoRenderer getRoundShape() {
        final MessageObject message = getMessage();
        final RoundVideoTimeline timeline = getTimeline(message);
        if (timeline == null) {
            return null;
        }
        if (shapeRenderer == null) {
            shapeRenderer = new RoundVideoRenderer();
        }
        shapeRenderer.setTime(timeline, Math.max(0, MediaController.getInstance().getShownFrameMs(message)));
        return shapeRenderer;
    }

    @Override
    public boolean isRoundShapeChanging() {
        final MessageObject message = getMessage();
        final RoundVideoTimeline timeline = getTimeline(message);
        // A frame past the end of the last transition, so its final state gets drawn.
        return timeline != null && MediaController.getInstance().getShownFrameMs(message) <= timeline.getLastEventMs() + 100;
    }

    private static @Nullable RoundVideoTimeline getTimeline(@Nullable MessageObject message) {
        if (message == null || !message.isRoundVideo() || message.getDocument() == null) {
            return null;
        }
        return message.getRoundVideoTimeline(RoundVideoTimebase.get(message.getDocument().id));
    }

    @Override
    public boolean isOverlayAllowed() {
        return false;
    }

    @Override
    public boolean isSecure() {
        final MessageObject message = getMessage();
        if (message == null) {
            return false;
        }
        if (message.isRoundOnce() || message.messageOwner != null && message.messageOwner.noforwards) {
            return true;
        }
        final long dialogId = message.getDialogId();
        return DialogObject.isEncryptedDialog(dialogId) || MessagesController.getInstance(message.currentAccount).isPeerNoForwards(dialogId);
    }

    @Override
    public boolean pausesWhenAppHidden() {
        return false;
    }

    @Override
    public int getContentWidth() {
        return 1;
    }

    @Override
    public int getContentHeight() {
        return 1;
    }

    @Override
    public boolean hasPlaybackControls() {
        return false;
    }

    @Override
    public boolean isPlaying() {
        return getMessage() != null && !MediaController.getInstance().isMessagePaused();
    }

    @Override
    public boolean isCompleted() {
        return false;
    }

    @Override
    public void play() {
        final MessageObject message = getMessage();
        if (message != null) {
            MediaController.getInstance().playMessage(message);
        }
    }

    @Override
    public void pause() {
        final MessageObject message = getMessage();
        if (message != null) {
            MediaController.getInstance().pauseMessage(message);
        }
    }

    @Override
    public long getDuration() {
        final MessageObject message = getMessage();
        return message != null ? (long) (message.getDuration() * 1000) : 0;
    }

    @Override
    public long getCurrentPosition() {
        final MessageObject message = getMessage();
        return message != null ? (long) (message.audioProgress * message.getDuration() * 1000) : 0;
    }

    @Override
    public float getBufferedProgress() {
        return 0;
    }

    @Override
    public void seekTo(long positionMs) {
        final MessageObject message = getMessage();
        final long duration = getDuration();
        if (message != null && duration > 0) {
            MediaController.getInstance().seekToProgress(message, positionMs / (float) duration);
        }
    }

    @Override
    public boolean needsPipOutsideApp() {
        return false;
    }

    @Override
    public boolean isPrimaryVisible() {
        return false;
    }

    @Override
    public void getPrimaryVideoRect(@NonNull Rect outScreenRect) {
        outScreenRect.setEmpty();
    }

    @Override
    public void releasePrimary(@NonNull PipTextureView target) {
        // never in system PiP
    }

    @Override
    public void restorePrimary(@NonNull SurfaceTexture surfaceTexture) {
        // never in system PiP
        surfaceTexture.release();
    }

    @Override
    public void onExpandRequested() {
        // no expand button
    }

    @Override
    public void onDismissed() {
        target = null;
        MediaController.getInstance().onRoundPipDismissed(this, session.isDismissedByUser());
    }
}
