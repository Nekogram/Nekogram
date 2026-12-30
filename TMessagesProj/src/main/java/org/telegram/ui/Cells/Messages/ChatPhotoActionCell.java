package org.telegram.ui.Cells.Messages;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DownloadController;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatActionCell;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.PhotoViewer;

/**
 * A new photo of the chat or the user: {@link ChatItemType#ACTION_PHOTO}. The round photo under the text opens the
 * photo viewer; a video photo plays once, after its file is loaded when autoload doesn't take it.
 */
public class ChatPhotoActionCell extends ChatActionCell implements DownloadController.FileDownloadProgressListener {

    private final ImageReceiver imageReceiver = new ImageReceiver(this);
    private final AvatarDrawable avatarDrawable = new AvatarDrawable();
    private final int observerTag;
    @Nullable
    private ImageLocation videoLocation;
    private boolean hasPhoto;
    private boolean imagePressed;

    public ChatPhotoActionCell(Context context, boolean canDrawInParent, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context, canDrawInParent, resourcesProvider);
        observerTag = DownloadController.getInstance(getCurrentAccount()).generateObserverTag();
    }

    @NonNull
    @Override
    public ChatItemType getItemType() {
        return ChatItemType.ACTION_PHOTO;
    }

    @Override
    public ImageReceiver getPhotoImage() {
        return imageReceiver;
    }

    @Override
    protected void bindCard(@NonNull MessageObject messageObject, boolean ownKind, boolean messageIdChanged) {
        final DownloadController downloadController = DownloadController.getInstance(getCurrentAccount());
        downloadController.removeLoadingFileObserver(this);
        videoLocation = null;
        imagePressed = false;
        hasPhoto = ownKind;
        imageReceiver.clearDecorators();
        imageReceiver.setAllowStartLottieAnimation(true);
        imageReceiver.setDelegate(null);
        if (!ownKind) {
            imageReceiver.setAutoRepeatCount(0);
            imageReceiver.setImageBitmap((Bitmap) null);
            return;
        }
        // the size follows the screen, which may change between binds
        imageReceiver.setRoundRadius(AndroidUtilities.roundMessageSize / 2);
        imageReceiver.setAutoRepeatCount(1);
        avatarDrawable.setInfo(messageObject.getDialogId(), null, null);
        if (messageObject.messageOwner.action instanceof TLRPC.TL_messageActionUserUpdatedPhoto) {
            imageReceiver.setImage(null, null, avatarDrawable, null, messageObject, 0);
        } else {
            final TLRPC.PhotoSize strippedPhotoSize = messageObject.strippedThumb == null ? findStrippedSize(messageObject) : null;
            final TLRPC.PhotoSize photoSize = FileLoader.getClosestPhotoSizeWithSize(messageObject.photoThumbs, 640);
            if (photoSize != null) {
                final TLRPC.Photo photo = messageObject.messageOwner.action.photo;
                TLRPC.VideoSize videoSize = null;
                if (!photo.video_sizes.isEmpty() && SharedConfig.isAutoplayGifs()) {
                    videoSize = FileLoader.getClosestVideoSizeWithSize(photo.video_sizes, 1000);
                    if (!messageObject.mediaExists && !downloadController.canDownloadMedia(DownloadController.AUTODOWNLOAD_TYPE_VIDEO, videoSize.size)) {
                        videoLocation = ImageLocation.getForPhoto(videoSize, photo);
                        downloadController.addLoadingFileObserver(FileLoader.getAttachFileName(videoSize), messageObject, this);
                        videoSize = null;
                    }
                }
                if (videoSize != null) {
                    imageReceiver.setImage(ImageLocation.getForPhoto(videoSize, photo), ImageLoader.AUTOPLAY_FILTER, ImageLocation.getForObject(strippedPhotoSize, messageObject.photoThumbsObject), "50_50_b", messageObject.strippedThumb, 0, null, messageObject, 1);
                } else {
                    imageReceiver.setImage(ImageLocation.getForObject(photoSize, messageObject.photoThumbsObject), "150_150", ImageLocation.getForObject(strippedPhotoSize, messageObject.photoThumbsObject), "50_50_b", messageObject.strippedThumb, 0, null, messageObject, 1);
                }
            } else {
                imageReceiver.setImageBitmap(avatarDrawable);
            }
        }
        imageReceiver.setVisible(!PhotoViewer.isShowingImage(messageObject), false);
    }

    @Nullable
    private static TLRPC.PhotoSize findStrippedSize(@NonNull MessageObject messageObject) {
        for (int a = 0, N = messageObject.photoThumbs.size(); a < N; a++) {
            final TLRPC.PhotoSize photoSize = messageObject.photoThumbs.get(a);
            if (photoSize instanceof TLRPC.TL_photoStrippedSize) {
                return photoSize;
            }
        }
        return null;
    }

    @Override
    protected int getCardExtraHeight() {
        return hasPhoto ? AndroidUtilities.roundMessageSize + dp(10) : 0;
    }

    @Override
    protected void buildCard(@Nullable CharSequence text) {
        if (hasPhoto) {
            final int size = AndroidUtilities.roundMessageSize;
            imageReceiver.setImageCoords((getLayoutWidth() - size) / 2f, getTextHeight() + dp(19), size, size);
        }
    }

    @Override
    protected void drawCard(@NonNull Canvas canvas) {
        if (hasPhoto) {
            imageReceiver.draw(canvas);
        }
    }

    @Override
    protected boolean onCardTouchEvent(@NonNull MotionEvent event, boolean afterReactions) {
        if (!afterReactions || !hasPhoto) {
            return false;
        }
        final float x = event.getX() - sideMenuWidth / 2f;
        final float y = event.getY() - getPaddingTop();
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            if (getDelegate() == null || !imageReceiver.isInsideImage(x, y)) {
                return false;
            }
            imagePressed = true;
            startCheckLongPress();
            return true;
        }
        if (!imagePressed) {
            return false;
        }
        switch (event.getAction()) {
            case MotionEvent.ACTION_UP:
                cancelCheckLongPress();
                imagePressed = false;
                if (getDelegate() != null) {
                    getDelegate().didClickImage(this);
                    playSoundEffect(SoundEffectConstants.CLICK);
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                cancelCheckLongPress();
                imagePressed = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (!imageReceiver.isInsideImage(x, y)) {
                    imagePressed = false;
                }
                break;
        }
        return true;
    }

    @Override
    public int getBoundsLeft() {
        final int left = super.getBoundsLeft();
        return hasPhoto && imageReceiver.getVisible() ? Math.min(sideMenuWidth / 2 + (int) imageReceiver.getImageX(), left) : left;
    }

    @Override
    public int getBoundsRight() {
        final int right = super.getBoundsRight();
        return hasPhoto && imageReceiver.getVisible() ? Math.max(sideMenuWidth / 2 + (int) imageReceiver.getImageX2(), right) : right;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        imageReceiver.onAttachedToWindow();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        DownloadController.getInstance(getCurrentAccount()).removeLoadingFileObserver(this);
        imageReceiver.onDetachedFromWindow();
    }

    @Override
    public void onSuccessDownload(String fileName) {
        final MessageObject messageObject = getMessageObject();
        if (messageObject == null || !hasPhoto || videoLocation == null) {
            return;
        }
        final TLRPC.PhotoSize strippedPhotoSize = findStrippedSize(messageObject);
        imageReceiver.setImage(videoLocation, ImageLoader.AUTOPLAY_FILTER, ImageLocation.getForObject(strippedPhotoSize, messageObject.photoThumbsObject), "50_50_b", avatarDrawable, 0, null, messageObject, 1);
        DownloadController.getInstance(getCurrentAccount()).removeLoadingFileObserver(this);
    }

    @Override
    public void onFailedDownload(String fileName, boolean canceled) {
    }

    @Override
    public void onProgressDownload(String fileName, long downloadSize, long totalSize) {
    }

    @Override
    public void onProgressUpload(String fileName, long downloadSize, long totalSize, boolean isEncrypted) {
    }

    @Override
    public int getObserverTag() {
        return observerTag;
    }
}
