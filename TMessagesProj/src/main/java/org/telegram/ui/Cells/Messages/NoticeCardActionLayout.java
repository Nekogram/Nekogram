package org.telegram.ui.Cells.Messages;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.SoundEffectConstants;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ChatThemeController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessageSuggestionParams;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.utils.DrawableUtils;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatActionCell;
import org.telegram.ui.ChatBackgroundDrawable;
import org.telegram.ui.Components.AnimatedEmojiSpan;
import org.telegram.ui.Components.CommunityAvatarDrawable;
import org.telegram.ui.Components.Forum.ForumUtilities;
import org.telegram.ui.Components.ImageUpdater;
import org.telegram.ui.Components.MediaActionDrawable;
import org.telegram.ui.Components.RadialProgress2;
import org.telegram.ui.Components.spoilers.SpoilerEffect;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stars.StarsIntroActivity;
import org.telegram.ui.Stories.StoriesUtilities;
import org.telegram.ui.Stories.UploadingDotsSpannable;
import org.telegram.ui.Stories.recorder.HintView2;
import org.telegram.ui.Stories.recorder.PreviewView;
import org.telegram.ui.community.CommunitySheet;
import org.telegram.ui.community.CommunityUtils;

/**
 * The card of a chat wallpaper, a suggested profile photo, a story mention, a community change, or a suggested post
 * declined or waiting for Stars.
 */
class NoticeCardActionLayout extends ButtonCardActionLayout {

    static boolean has(@NonNull MessageObject messageObject) {
        if (messageObject.type == MessageObject.TYPE_COMMUNITY_CHANGED
            || messageObject.type == MessageObject.TYPE_SUGGEST_PHOTO
            || messageObject.type == MessageObject.TYPE_ACTION_WALLPAPER
            || messageObject.isStoryMention()) {
            return true;
        }
        final TLGen_MessageAction action = messageObject.messageOwner != null ? messageObject.messageOwner.action : null;
        if (action instanceof TLGen_MessageAction_messageActionSuggestedPostApproval) {
            final TLGen_MessageAction_messageActionSuggestedPostApproval approval = (TLGen_MessageAction_messageActionSuggestedPostApproval) action;
            return approval.balance_too_low || approval.rejected;
        }
        return false;
    }

    private final RadialProgress2 radialProgress;

    private TextPaint settingWallpaperPaint;
    private StaticLayout settingWallpaperLayout;
    private float settingWallpaperProgress;
    private StaticLayout settingWallpaperProgressTextLayout;
    private Drawable wallpaperPreviewDrawable;
    private Path clipPath;

    NoticeCardActionLayout(@NonNull ChatButtonCardActionCell cell, int currentAccount, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(cell, currentAccount, resourcesProvider);
        radialProgress = new RadialProgress2(cell);
    }

    @Override
    protected boolean isNewStyle(@NonNull MessageObject messageObject) {
        return true;
    }

    private boolean is(int type) {
        return currentMessageObject != null && currentMessageObject.type == type;
    }

    private boolean isSuggestedPostApproval() {
        return currentMessageObject != null
            && currentMessageObject.messageOwner != null
            && currentMessageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionSuggestedPostApproval;
    }

    @Override
    boolean showingCancelButton() {
        return radialProgress.getIcon() == MediaActionDrawable.ICON_CANCEL;
    }

    @Override
    boolean verifyDrawable(@NonNull Drawable who) {
        return who == wallpaperPreviewDrawable || super.verifyDrawable(who);
    }

    @Override
    protected boolean hasBackdropStyle() {
        return is(MessageObject.TYPE_COMMUNITY_CHANGED);
    }

    @Override
    protected boolean hasButtonStars() {
        // the buttons of the photo, wallpaper, story and community cards stay plain
        return isSuggestedPostApproval();
    }

    @Override
    protected boolean reservesButtonSpace() {
        return !isSuggestedPostApproval();
    }

    @Override
    protected boolean isTextFullWidth() {
        return is(MessageObject.TYPE_ACTION_WALLPAPER);
    }

    @Override
    protected boolean catchesAllTouches() {
        return isSuggestedPostApproval();
    }

    @Override
    protected void setImage(@NonNull MessageObject messageObject, boolean messageIdChanged) {
        if (messageObject.type != MessageObject.TYPE_ACTION_WALLPAPER) {
            wallpaperPreviewDrawable = null;
        }
        if (messageObject.isStoryMention()) {
            TLGen_User user = MessagesController.getInstance(currentAccount).getUser(messageObject.messageOwner.media.user_id);
            cell.avatarDrawable.setInfo(currentAccount, user);
            TL_stories.StoryItem storyItem = messageObject.messageOwner.media.storyItem;
            if (storyItem != null && storyItem.noforwards) {
                imageReceiver.setForUserOrChat(user, cell.avatarDrawable, null, true, 0, true);
            } else {
                StoriesUtilities.setImage(imageReceiver, storyItem);
            }
            imageReceiver.setRoundRadius((int) (stickerSize / 2f));
        } else if (messageObject.type == MessageObject.TYPE_ACTION_WALLPAPER) {
            TLGen_WallPaper wallPaper = null;
            if (messageObject.currentEvent != null && messageObject.currentEvent.action instanceof TLGen_ChannelAdminLogEventAction_channelAdminLogEventActionChangeWallpaper) {
                wallPaper = ((TLGen_ChannelAdminLogEventAction_channelAdminLogEventActionChangeWallpaper) messageObject.currentEvent.action).new_value;
            } else if (messageObject.messageOwner != null && messageObject.messageOwner.action != null) {
                TLGen_MessageAction action = messageObject.messageOwner.action;
                wallPaper = action.wallpaper;
            }
            if (!TextUtils.isEmpty(ChatThemeController.getWallpaperEmoticon(wallPaper))) {
                final boolean isDark = resourcesProvider != null ? resourcesProvider.isDark() : Theme.isCurrentThemeDark();
                imageReceiver.clearImage();
                wallpaperPreviewDrawable = PreviewView.getBackgroundDrawableFromTheme(currentAccount, ChatThemeController.getWallpaperEmoticon(wallPaper), isDark, false);
                if (wallpaperPreviewDrawable != null) {
                    wallpaperPreviewDrawable.setCallback(cell);
                }
            } else if (wallPaper != null && wallPaper.uploadingImage != null) {
                imageReceiver.setImage(ImageLocation.getForPath(wallPaper.uploadingImage), "150_150_wallpaper" + wallPaper.id + ChatBackgroundDrawable.hash(wallPaper.settings), null, null, ChatBackgroundDrawable.createThumb(wallPaper), 0, null, wallPaper, 1);
                wallpaperPreviewDrawable = null;
            } else if (wallPaper != null) {
                TLRPC.Document document;
                if (messageObject.photoThumbsObject instanceof TLRPC.Document) {
                    document = (TLRPC.Document) messageObject.photoThumbsObject;
                } else {
                    document = wallPaper.document;
                }
                imageReceiver.setImage(ImageLocation.getForDocument(document), "150_150_wallpaper" + wallPaper.id + ChatBackgroundDrawable.hash(wallPaper.settings), null, null, ChatBackgroundDrawable.createThumb(wallPaper), 0, null, wallPaper, 1);
                wallpaperPreviewDrawable = null;
            } else {
                wallpaperPreviewDrawable = null;
            }
            imageReceiver.setRoundRadius((int) (stickerSize / 2f));

            float uploadingInfoProgress = getUploadingInfoProgress(messageObject);
            if (uploadingInfoProgress == 1f) {
                radialProgress.setProgress(1f, !messageIdChanged);
                radialProgress.setIcon(MediaActionDrawable.ICON_NONE, !messageIdChanged, !messageIdChanged);
            } else {
                radialProgress.setIcon(MediaActionDrawable.ICON_CANCEL, !messageIdChanged, !messageIdChanged);
            }
        } else if (messageObject.type == MessageObject.TYPE_SUGGEST_PHOTO) {
            imageReceiver.setRoundRadius((int) (stickerSize / 2f));
            imageReceiver.setAllowStartLottieAnimation(true);
            imageReceiver.setDelegate(null);
            TLGen_MessageAction_messageActionSuggestProfilePhoto action = (TLGen_MessageAction_messageActionSuggestProfilePhoto) messageObject.messageOwner.action;

            TLRPC.VideoSize videoSize = FileLoader.getClosestVideoSizeWithSize(action.photo.video_sizes, 1000);
            ImageLocation videoLocation;
            if (action.photo.video_sizes != null && !action.photo.video_sizes.isEmpty()) {
                videoLocation = ImageLocation.getForPhoto(videoSize, action.photo);
            } else {
                videoLocation = null;
            }
            TLRPC.Photo photo = messageObject.messageOwner.action.photo;
            TLRPC.PhotoSize strippedPhotoSize = null;
            if (messageObject.strippedThumb == null) {
                for (int a = 0, N = messageObject.photoThumbs.size(); a < N; a++) {
                    TLRPC.PhotoSize photoSize = messageObject.photoThumbs.get(a);
                    if (photoSize instanceof TLRPC.TL_photoStrippedSize) {
                        strippedPhotoSize = photoSize;
                        break;
                    }
                }
            }
            TLRPC.PhotoSize photoSize = FileLoader.getClosestPhotoSizeWithSize(messageObject.photoThumbs, 1000);
            if (photoSize != null) {
                if (videoSize != null) {
                    imageReceiver.setImage(videoLocation, ImageLoader.AUTOPLAY_FILTER, ImageLocation.getForPhoto(photoSize, photo), "150_150", ImageLocation.getForObject(strippedPhotoSize, messageObject.photoThumbsObject), "50_50_b", messageObject.strippedThumb, 0, null, messageObject, 0);
                } else {
                    imageReceiver.setImage(ImageLocation.getForPhoto(photoSize, photo), "150_150", ImageLocation.getForObject(strippedPhotoSize, messageObject.photoThumbsObject), "50_50_b", messageObject.strippedThumb, 0, null, messageObject, 0);
                }
            }

            imageReceiver.setAllowStartLottieAnimation(false);
            ImageUpdater imageUpdater = MessagesController.getInstance(currentAccount).photoSuggestion.get(messageObject.messageOwner.local_id);
            if (imageUpdater == null || imageUpdater.getCurrentImageProgress() == 1f) {
                radialProgress.setProgress(1f, !messageIdChanged);
                radialProgress.setIcon(MediaActionDrawable.ICON_NONE, !messageIdChanged, !messageIdChanged);
            } else {
                radialProgress.setIcon(MediaActionDrawable.ICON_CANCEL, !messageIdChanged, !messageIdChanged);
            }
        } else if (messageObject.type == MessageObject.TYPE_COMMUNITY_CHANGED) {
            final TLGen_MessageAction_messageActionChangeCommunity action = (TLGen_MessageAction_messageActionChangeCommunity) messageObject.messageOwner.action;
            final TLGen_Chat community = MessagesController.getInstance(currentAccount).getChat(action.community_id);

            imageReceiver.setAllowStartLottieAnimation(true);
            imageReceiver.setDelegate(null);
            imageReceiver.setRoundRadius(dp(14));
            imageReceiver.setAutoRepeatCount(1);

            cell.avatarDrawable.setInfo(community);
            imageReceiver.setForUserOrChat(community, new CommunityAvatarDrawable(cell.getContext(), dp(14)), community);
        } else {
            imageReceiver.setAllowStartLottieAnimation(true);
            imageReceiver.setDelegate(null);
            imageReceiver.setImageBitmap((Bitmap) null);
        }
    }

    private float getUploadingInfoProgress(MessageObject messageObject) {
        try {
            if (messageObject != null && messageObject.type == MessageObject.TYPE_ACTION_WALLPAPER) {
                MessagesController messagesController = MessagesController.getInstance(currentAccount);
                if (messagesController.uploadingWallpaper != null && TextUtils.equals(messageObject.messageOwner.action.wallpaper.uploadingImage, messagesController.uploadingWallpaper)) {
                    return messagesController.uploadingWallpaperInfo.uploadingProgress;
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        return 1;
    }

    @Override
    protected float getRectScale(@NonNull MessageObject messageObject) {
        return !AndroidUtilities.isTablet() && isSuggestedPostApproval() ? 1.2f : 1f;
    }

    @Override
    protected void sizeCard(@NonNull MessageObject messageObject) {
        if (messageObject.type == MessageObject.TYPE_COMMUNITY_CHANGED) {
            stickerSize = dp(52);
        }
    }

    @Override
    protected int getPictureRadius() {
        return is(MessageObject.TYPE_COMMUNITY_CHANGED) ? dp(14) : super.getPictureRadius();
    }

    @Override
    protected int getImageSize(@NonNull MessageObject messageObject) {
        if (isSuggestedPostApproval()) {
            return 0;
        }
        return messageObject.type == MessageObject.TYPE_COMMUNITY_CHANGED ? dp(52) : dp(78);
    }

    @Override
    protected float getPictureShiftX() {
        return is(MessageObject.TYPE_COMMUNITY_CHANGED) ? dp(2) : 0;
    }

    @Override
    protected int adjustTextWidth(CharSequence text, int textWidth) {
        final MessageObject messageObject = currentMessageObject;
        if (text != null && messageObject != null && messageObject.type == MessageObject.TYPE_ACTION_WALLPAPER && messageObject.getDialogId() >= 0) {
            final int recommendedWidthForTwoLines = HintView2.cutInFancyHalf(text, giftTextPaint);
            if (recommendedWidthForTwoLines < textWidth && recommendedWidthForTwoLines > textWidth / 5f) {
                return recommendedWidthForTwoLines;
            }
        }
        return textWidth;
    }

    @Override
    void build(CharSequence text) {
        final MessageObject messageObject = currentMessageObject;
        if (isSuggestedPostApproval()) {
            final TLGen_MessageAction_messageActionSuggestedPostApproval approval = (TLGen_MessageAction_messageActionSuggestedPostApproval) messageObject.messageOwner.action;
            final String action = approval.balance_too_low && !ChatObject.canManageMonoForum(currentAccount, messageObject.getDialogId()) ?
                getString(R.string.StarsBuy) : null;
            if (text instanceof Spannable) {
                text = ChatPostApprovalActionCell.replaceTermsEmoji(text, (TextPaint) cell.getThemedPaint(Theme.key_paint_chatActionText3));
            }
            createGiftPremiumLayouts(null, null, null, text, false, action, 11, null, giftRectSize, false, true);
        } else if (messageObject.type == MessageObject.TYPE_COMMUNITY_CHANGED) {
            final TLGen_MessageAction_messageActionChangeCommunity action = (TLGen_MessageAction_messageActionChangeCommunity) messageObject.messageOwner.action;
            final long peerId = DialogObject.getPeerDialogId(messageObject.messageOwner.peer_id);
            final boolean isChannel = ChatObject.isChannelAndNotMegaGroup(-peerId, currentAccount);
            final boolean isBot = peerId > 0;
            final String userName = DialogObject.getShortName(currentAccount, DialogObject.getPeerDialogId(messageObject.messageOwner.from_id));
            final String communityName = DialogObject.getShortName(currentAccount, -action.community_id);

            SpannableStringBuilder ssb = new SpannableStringBuilder();
            ssb.append(CommunityUtils.buildServiceMessageText(messageObject, communityName, userName, isChannel, isBot));

            createGiftPremiumLayouts(null, null, null,
                ssb, false,
                getString(R.string.GiftThemesSetActionView), 11, null,
                giftRectSize, true, false);
        } else if (messageObject.type == MessageObject.TYPE_SUGGEST_PHOTO) {
            TLGen_MessageAction_messageActionSuggestProfilePhoto actionSuggestProfilePhoto = (TLGen_MessageAction_messageActionSuggestProfilePhoto) messageObject.messageOwner.action;
            String description;
            TLGen_User user = MessagesController.getInstance(currentAccount).getUser(messageObject.isOutOwner() ? 0 : messageObject.getDialogId());
            boolean isVideo = actionSuggestProfilePhoto.video || (actionSuggestProfilePhoto.photo != null && actionSuggestProfilePhoto.photo.video_sizes != null && !actionSuggestProfilePhoto.photo.video_sizes.isEmpty());
            if (user.id == UserConfig.getInstance(currentAccount).clientUserId) {
                TLGen_User user2 = MessagesController.getInstance(currentAccount).getUser(messageObject.getDialogId());
                if (isVideo) {
                    description = formatString(R.string.ActionSuggestVideoFromYouDescription, user2.first_name);
                } else {
                    description = formatString(R.string.ActionSuggestPhotoFromYouDescription, user2.first_name);
                }
            } else {
                if (isVideo) {
                    description = formatString(R.string.ActionSuggestVideoToYouDescription, user.first_name);
                } else {
                    description = formatString(R.string.ActionSuggestPhotoToYouDescription, user.first_name);
                }
            }
            String action;
            if (actionSuggestProfilePhoto.video || (actionSuggestProfilePhoto.photo.video_sizes != null && !actionSuggestProfilePhoto.photo.video_sizes.isEmpty())) {
                action = getString(R.string.ViewVideoAction);
            } else {
                action = getString(R.string.ViewPhotoAction);
            }
            createGiftPremiumLayouts(null, null, null, description, false, action, 11, null, giftRectSize, true, false);
        } else if (messageObject.type == MessageObject.TYPE_ACTION_WALLPAPER) {
            TLGen_User user = MessagesController.getInstance(currentAccount).getUser(messageObject.isOutOwner() ? 0 : messageObject.getDialogId());
            CharSequence description;
            String action = null;
            boolean actionClickableAsImage = true;
            if (messageObject.getDialogId() < 0) {
                description = messageObject.messageText;
            } else if (!messageObject.isOutOwner() && messageObject.isWallpaperForBoth() && messageObject.isCurrentWallpaper()) {
                description = messageObject.messageText;
                action = getString(R.string.RemoveWallpaperAction);
                actionClickableAsImage = false;
            } else if (user != null && user.id == UserConfig.getInstance(currentAccount).clientUserId) {
                description = messageObject.messageText;
            } else {
                description = messageObject.messageText;
                action = getString(R.string.ViewWallpaperAction);
            }
            createGiftPremiumLayouts(null, null, null, description, false, action, 11, null, giftRectSize, actionClickableAsImage, false);
        } else if (messageObject.isStoryMention()) {
            TLGen_User user = MessagesController.getInstance(currentAccount).getUser(messageObject.messageOwner.media.user_id);
            CharSequence description;
            if (user.self) {
                TLGen_User user2 = MessagesController.getInstance(currentAccount).getUser(messageObject.getDialogId());
                description = AndroidUtilities.replaceTags(formatString(R.string.StoryYouMentionedTitle, user2.first_name));
            } else {
                description = AndroidUtilities.replaceTags(formatString(R.string.StoryMentionedTitle, user.first_name));
            }
            createGiftPremiumLayouts(null, null, null, description, false, getString(R.string.StoryMentionedAction), 11, null, giftRectSize, true, false);
        }
    }

    @Override
    protected void drawPictureImage(@NonNull Canvas canvas, @NonNull MessageObject messageObject) {
        if (wallpaperPreviewDrawable != null) {
            canvas.save();
            canvas.translate(imageX, imageY);
            if (clipPath == null) {
                clipPath = new Path();
            } else {
                clipPath.rewind();
            }
            clipPath.addCircle(imageWidth / 2f, imageHeight / 2f, imageWidth / 2f, Path.Direction.CW);
            canvas.clipPath(clipPath);
            wallpaperPreviewDrawable.setBounds(0, 0, (int) imageWidth, (int) imageHeight);
            wallpaperPreviewDrawable.draw(canvas);
            canvas.restore();
        } else if (messageObject.isStoryMention()) {
            canvas.save();
            canvas.translate(-originX, -originY);
            cell.avatarStoryParams.storyItem = messageObject.messageOwner.media.storyItem;
            cell.avatarStoryParams.storyId = messageObject.messageOwner.media.id;
            StoriesUtilities.drawAvatarWithStory(messageObject.messageOwner.media.user_id, canvas, imageReceiver, cell.avatarStoryParams);
            canvas.restore();
        } else {
            super.drawPictureImage(canvas, messageObject);
        }
    }

    @Override
    protected void drawPictureOverlay(@NonNull Canvas canvas, @NonNull MessageObject messageObject) {
        if (messageObject.type == MessageObject.TYPE_COMMUNITY_CHANGED) {
            DrawableUtils.drawCommunityCardDrawable(canvas, Theme.dialogs_communityCardsDrawable,
                imageX + dp(26), imageY + dp(26), dp(52));
        }

        radialProgress.setProgressRect(imageX, imageY, imageX + imageWidth, imageY + imageHeight);
        if (messageObject.type == MessageObject.TYPE_SUGGEST_PHOTO) {
            ImageUpdater imageUpdater = MessagesController.getInstance(currentAccount).photoSuggestion.get(messageObject.messageOwner.local_id);
            if (imageUpdater != null) {
                radialProgress.setProgress(imageUpdater.getCurrentImageProgress(), true);
                radialProgress.setCircleRadius((int) (imageWidth * 0.5f) + 1);
                radialProgress.setMaxIconSize(dp(24));
                radialProgress.setColorKeys(Theme.key_chat_mediaLoaderPhoto, Theme.key_chat_mediaLoaderPhotoSelected, Theme.key_chat_mediaLoaderPhotoIcon, Theme.key_chat_mediaLoaderPhotoIconSelected);
                if (imageUpdater.getCurrentImageProgress() == 1f) {
                    radialProgress.setIcon(MediaActionDrawable.ICON_NONE, true, true);
                } else {
                    radialProgress.setIcon(MediaActionDrawable.ICON_CANCEL, true, true);
                }
            }
            radialProgress.draw(canvas);
        } else if (messageObject.type == MessageObject.TYPE_ACTION_WALLPAPER) {
            float progress = getUploadingInfoProgress(messageObject);
            radialProgress.setProgress(progress, true);
            radialProgress.setCircleRadius(dp(26));
            radialProgress.setMaxIconSize(dp(24));
            radialProgress.setColorKeys(Theme.key_chat_mediaLoaderPhoto, Theme.key_chat_mediaLoaderPhotoSelected, Theme.key_chat_mediaLoaderPhotoIcon, Theme.key_chat_mediaLoaderPhotoIconSelected);
            if (progress == 1f) {
                radialProgress.setIcon(MediaActionDrawable.ICON_NONE, true, true);
            } else {
                radialProgress.setIcon(MediaActionDrawable.ICON_CANCEL, true, true);
            }
            radialProgress.draw(canvas);
        }
    }

    /** The wallpaper's card crossfades "Setting new wallpaper… 42%" into its text when the upload ends. */
    @Override
    protected boolean drawMainText(@NonNull Canvas canvas, @NonNull MessageObject messageObject, float x, float y) {
        if (messageObject.type != MessageObject.TYPE_ACTION_WALLPAPER) {
            return false;
        }
        if (radialProgress.getTransitionProgress() != 1f || radialProgress.getIcon() != MediaActionDrawable.ICON_NONE) {
            if (settingWallpaperLayout == null) {
                settingWallpaperPaint = new TextPaint();
                settingWallpaperPaint.setTextSize(dp(13));
                SpannableStringBuilder cs = new SpannableStringBuilder(getString(R.string.ActionSettingWallpaper));
                int index = cs.toString().indexOf("..."), len = 3;
                if (index < 0) {
                    index = cs.toString().indexOf("…");
                    len = 1;
                }
                if (index >= 0) {
                    SpannableString loading = new SpannableString("…");
                    UploadingDotsSpannable loadingDots = new UploadingDotsSpannable();
                    loadingDots.fixTop = true;
                    loadingDots.setParent(cell, false);
                    loading.setSpan(loadingDots, 0, loading.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    cs.replace(index, index + len, loading);
                }
                settingWallpaperLayout = new StaticLayout(cs, settingWallpaperPaint, giftPremiumText == null ? 1 : giftPremiumText.width, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
            }
            float progressLocal = getUploadingInfoProgress(messageObject);
            if (settingWallpaperProgressTextLayout == null || settingWallpaperProgress != progressLocal) {
                settingWallpaperProgress = progressLocal;
                settingWallpaperProgressTextLayout = new StaticLayout((int) (progressLocal * 100) + "%", giftTextPaint, giftPremiumText == null ? 1 : giftPremiumText.width, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
            }

            settingWallpaperPaint.setColor(giftTextPaint.getColor());
            if (radialProgress.getIcon() == MediaActionDrawable.ICON_NONE) {
                float p = radialProgress.getTransitionProgress();
                int oldColor = giftTextPaint.getColor();
                settingWallpaperPaint.setAlpha((int) (Color.alpha(oldColor) * (1f - p)));
                giftTextPaint.setAlpha((int) (Color.alpha(oldColor) * p));
                giftTextPaint.linkColor = giftTextPaint.getColor();

                float s;
                if (giftPremiumText != null) {
                    s = 0.8f + 0.2f * p;
                    canvas.save();
                    canvas.scale(s, s, giftRectSize / 2f, giftPremiumText.layout.getHeight() / 2f);
                    drawWallpaperText(canvas, x, y);
                    canvas.restore();
                }

                giftTextPaint.setAlpha((int) (Color.alpha(oldColor) * (1f - p)));
                giftTextPaint.linkColor = giftTextPaint.getColor();
                s = 0.8f + 0.2f * (1f - p);
                canvas.save();
                canvas.scale(s, s, giftRectSize / 2f, settingWallpaperLayout.getHeight() / 2f);
                canvas.translate((giftRectSize - settingWallpaperLayout.getWidth()) / 2f, 0);
                settingWallpaperLayout.draw(canvas);
                canvas.restore();

                canvas.save();
                canvas.translate(0, settingWallpaperLayout.getHeight() + dp(4));
                canvas.scale(s, s, giftRectSize / 2f, settingWallpaperProgressTextLayout.getHeight() / 2f);
                canvas.translate((giftRectSize - settingWallpaperProgressTextLayout.getWidth()) / 2f, 0);
                settingWallpaperProgressTextLayout.draw(canvas);
                canvas.restore();

                giftTextPaint.setColor(oldColor);
                giftTextPaint.linkColor = oldColor;
            } else {
                canvas.save();
                canvas.translate((giftRectSize - settingWallpaperLayout.getWidth()) / 2.f, 0.0f);
                settingWallpaperLayout.draw(canvas);
                canvas.restore();

                canvas.save();
                canvas.translate((giftRectSize - settingWallpaperProgressTextLayout.getWidth()) / 2.f, settingWallpaperLayout.getHeight() + dp(4));
                settingWallpaperProgressTextLayout.draw(canvas);
                canvas.restore();
            }
        } else if (giftPremiumText != null) {
            drawWallpaperText(canvas, x, y);
        }
        return true;
    }

    private void drawWallpaperText(@NonNull Canvas canvas, float x, float y) {
        canvas.save();
        canvas.translate((giftRectSize - giftPremiumText.layout.getWidth()) / 2f, 0);
        giftPremiumText.x = x + (giftRectSize - giftPremiumText.layout.getWidth()) / 2f;
        giftPremiumText.y = y;
        SpoilerEffect.renderWithRipple(cell, false, giftTextPaint.getColor(), 0, giftPremiumText.patchedLayout, 1, giftPremiumText.layout, giftPremiumText.spoilers, canvas, false);
        AnimatedEmojiSpan.drawAnimatedEmojis(canvas, giftPremiumText.layout, giftPremiumText.emoji, 0, null, 0, 0, 0, 1f, cell.getAdaptiveEmojiColorFilter(giftTextPaint.getColor()));
        canvas.restore();
    }

    @Override
    protected boolean isCardPressable(float x, float y) {
        // a finished photo or wallpaper opens from anywhere on its card
        return radialProgress.getIcon() == MediaActionDrawable.ICON_NONE
            && (is(MessageObject.TYPE_SUGGEST_PHOTO) || is(MessageObject.TYPE_ACTION_WALLPAPER))
            && backgroundRect.contains(x, y);
    }

    @Override
    protected void onButtonClick(@NonNull MessageObject messageObject, @Nullable ChatActionCell.ChatActionCellDelegate delegate) {
        if (delegate == null) {
            return;
        }
        if (messageObject.type == MessageObject.TYPE_COMMUNITY_CHANGED) {
            cell.playSoundEffect(SoundEffectConstants.CLICK);
            final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
            if (lastFragment != null) {
                new CommunitySheet(lastFragment, ((TLGen_MessageAction_messageActionChangeCommunity) messageObject.messageOwner.action).community_id)
                    .show();
            }
        } else if (isSuggestedPostApproval() && ((TLGen_MessageAction_messageActionSuggestedPostApproval) messageObject.messageOwner.action).balance_too_low) {
            cell.playSoundEffect(SoundEffectConstants.CLICK);
            openStarsNeedSheet();
        } else if (MessagesController.getInstance(currentAccount).photoSuggestion.get(messageObject.messageOwner.local_id) == null) {
            if (buttonClickableAsImage) {
                delegate.didClickImage(cell);
            } else {
                delegate.didClickButton(cell);
            }
        }
    }

    @Override
    protected void onImageClick(@NonNull MessageObject messageObject, @Nullable ChatActionCell.ChatActionCellDelegate delegate) {
        if (delegate == null) {
            return;
        }
        if (messageObject.type == MessageObject.TYPE_SUGGEST_PHOTO) {
            final ImageUpdater imageUpdater = MessagesController.getInstance(currentAccount).photoSuggestion.get(messageObject.messageOwner.local_id);
            // the updater stays in the map after the upload: only an upload in progress is cancelled
            if (imageUpdater != null && imageUpdater.getCurrentImageProgress() != 1f) {
                imageUpdater.cancel();
                return;
            }
        }
        delegate.didClickImage(cell);
        cell.playSoundEffect(SoundEffectConstants.CLICK);
    }

    private void openStarsNeedSheet() {
        final MessageSuggestionParams params = currentMessageObject.obtainSuggestionOffer();
        if (params.amount == null || params.amount.currency != AmountUtils.Currency.STARS) {
            return;
        }

        new StarsIntroActivity.StarsNeededSheet(cell.getContext(), resourcesProvider, params.amount.asDecimal(), StarsIntroActivity.StarsNeededSheet.TYPE_PRIVATE_MESSAGE, ForumUtilities.getMonoForumTitle(currentAccount, currentMessageObject.getDialogId(), true), null, currentMessageObject.getDialogId())
            .show();
    }
}
