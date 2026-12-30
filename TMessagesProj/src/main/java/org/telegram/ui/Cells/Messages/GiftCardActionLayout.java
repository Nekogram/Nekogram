package org.telegram.ui.Cells.Messages;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatNumber;
import static org.telegram.messenger.LocaleController.formatPluralStringComma;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.SoundEffectConstants;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.utils.tlutils.TlUtils;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.AvatarSpan;
import org.telegram.ui.Cells.ChatActionCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.RLottieDrawable;
import org.telegram.ui.Components.TypefaceSpan;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stars.StarGiftSheet;
import org.telegram.ui.Stars.StarsIntroActivity;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The card of a Stars, Premium or channel Premium gift, in the older layout with the sticker over the card's top,
 * and of a chat theme set from a collectible gift.
 */
class GiftCardActionLayout extends ButtonCardActionLayout {

    private static final Map<Integer, String> monthsToEmoticon = new HashMap<>();

    static {
        monthsToEmoticon.put(1, 1 + "⃣");
        monthsToEmoticon.put(3, 2 + "⃣");
        monthsToEmoticon.put(6, 3 + "⃣");
        monthsToEmoticon.put(12, 4 + "⃣");
        monthsToEmoticon.put(24, 5 + "⃣");
    }

    static boolean has(@NonNull MessageObject messageObject) {
        return messageObject.type == MessageObject.TYPE_GIFT_STARS
            || messageObject.type == MessageObject.TYPE_GIFT_PREMIUM
            || messageObject.type == MessageObject.TYPE_GIFT_PREMIUM_CHANNEL
            || messageObject.type == MessageObject.TYPE_GIFT_THEME_UPDATE;
    }

    private TLRPC.Document giftSticker;
    private TLRPC.VideoSize giftEffectAnimation;
    private boolean forceWasUnread;
    private final ImageReceiver.ImageReceiverDelegate giftStickerDelegate;

    GiftCardActionLayout(@NonNull ChatButtonCardActionCell cell, int currentAccount, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(cell, currentAccount, resourcesProvider);
        giftStickerDelegate = (imageReceiver1, set, thumb, memCache) -> {
            if (!set) {
                return;
            }
            final RLottieDrawable drawable = imageReceiver.getLottieAnimation();
            if (drawable == null) {
                return;
            }
            final MessageObject messageObject = currentMessageObject;
            if (messageObject != null && !messageObject.playedGiftAnimation) {
                messageObject.playedGiftAnimation = true;
                drawable.setCurrentFrame(0, false);
                AndroidUtilities.runOnUIThread(drawable::restart);

                if (messageObject.wasUnread || forceWasUnread) {
                    forceWasUnread = messageObject.wasUnread = false;

                    try {
                        cell.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                    } catch (Exception ignored) {}

                    if (cell.getContext() instanceof LaunchActivity) {
                        ((LaunchActivity) cell.getContext()).getFireworksOverlay().start();
                    }

                    final ChatActionCell.ChatActionCellDelegate delegate = cell.getDelegate();
                    if (giftEffectAnimation != null && delegate != null) {
                        delegate.needShowEffectOverlay(cell, giftSticker, giftEffectAnimation);
                    }
                }
            } else if (drawable.getCurrentFrame() < 1) {
                drawable.stop();
                drawable.setCurrentFrame(drawable.getFramesCount() - 1, false);
            }
        };
    }

    @Override
    protected boolean isNewStyle(@NonNull MessageObject messageObject) {
        return messageObject.type == MessageObject.TYPE_GIFT_THEME_UPDATE;
    }

    @Override
    protected boolean hasBackdropStyle() {
        return newStyle;
    }

    @Override
    protected boolean insetsPicture() {
        return newStyle;
    }

    @Override
    protected boolean hasButtonStars() {
        return !newStyle;
    }

    @Override
    protected void setImage(@NonNull MessageObject messageObject, boolean messageIdChanged) {
        imageReceiver.setRoundRadius(0);

        TLRPC.TL_messages_stickerSet set = null;
        TLRPC.Document document = null;
        String packName = null;
        Object parentObject = null;

        final TLGen_MessageAction action = messageObject.messageOwner.action;
        if (action instanceof TLGen_MessageAction_messageActionSetChatTheme) {
            final TLGen_ChatTheme_chatThemeUniqueGift chatThemeUniqueGift = (TLGen_ChatTheme_chatThemeUniqueGift) ((TLGen_MessageAction_messageActionSetChatTheme) action).theme;
            final TL_stars.StarGift gift = chatThemeUniqueGift.gift;
            if (gift != null) {
                document = TlUtils.getGiftDocument(gift);
                setCardBackground(gift);
            }
        } else if (action instanceof TLGen_MessageAction_messageActionStarGift) {
            parentObject = messageObject;
            final TLGen_MessageAction_messageActionStarGift starGift = (TLGen_MessageAction_messageActionStarGift) action;
            if (starGift.gift != null) {
                document = starGift.gift.sticker;
            }
        } else if (action instanceof TLGen_MessageAction_messageActionStarGiftUnique && ((TLGen_MessageAction_messageActionStarGiftUnique) action).refunded) {
            parentObject = messageObject;
            final TLGen_MessageAction_messageActionStarGiftUnique unique = (TLGen_MessageAction_messageActionStarGiftUnique) action;
            if (unique.gift != null) {
                document = unique.gift.getDocument();
            }
        } else {
            if (action instanceof TLGen_MessageAction_messageActionGiftTon) {
                packName = UserConfig.getInstance(currentAccount).premiumTonStickerPack;
                if (packName == null) {
                    MediaDataController.getInstance(currentAccount).checkTonGiftStickers();
                    return;
                }
            } else {
                packName = UserConfig.getInstance(currentAccount).premiumGiftsStickerPack;
                if (packName == null) {
                    MediaDataController.getInstance(currentAccount).checkPremiumGiftStickers();
                    return;
                }
            }

            set = MediaDataController.getInstance(currentAccount).getStickerSetByName(packName);
            if (set == null) {
                set = MediaDataController.getInstance(currentAccount).getStickerSetByEmojiOrName(packName);
            }
            if (set != null) {
                parentObject = set;
                document = findGiftSticker(messageObject, set);
            }
        }

        forceWasUnread = messageObject.wasUnread;
        giftSticker = document;
        if (document != null) {
            // a theme's card shows its gift still; the gifts play their sticker once, with the effect on an unread one
            imageReceiver.setDelegate(newStyle ? null : giftStickerDelegate);
            giftEffectAnimation = null;
            for (int i = 0; i < document.video_thumbs.size(); i++) {
                if ("f".equals(document.video_thumbs.get(i).type)) {
                    giftEffectAnimation = document.video_thumbs.get(i);
                    break;
                }
            }
            if (messageIdChanged || messageObject.type != MessageObject.TYPE_GIFT_PREMIUM) {
                setGiftDocument(messageObject, document, parentObject);
            } else {
                imageReceiver.setAllowStartLottieAnimation(true);
            }
        } else if (packName != null) {
            MediaDataController.getInstance(currentAccount).loadStickersByEmojiOrName(packName, false, set == null);
        }
    }

    @Nullable
    private static TLRPC.Document findGiftSticker(@NonNull MessageObject messageObject, @NonNull TLRPC.TL_messages_stickerSet set) {
        TLRPC.Document document = null;
        if (messageObject.type == MessageObject.TYPE_GIFT_STARS) {
            final String emoji;
            if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGiftTon) {
                emoji = StarsIntroActivity.getTonGiftEmoji(messageObject.messageOwner.action.cryptoAmount);
            } else {
                final long stars;
                if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGiftStars) {
                    stars = ((TLGen_MessageAction_messageActionGiftStars) messageObject.messageOwner.action).stars;
                } else {
                    stars = ((TLGen_MessageAction_messageActionPrizeStars) messageObject.messageOwner.action).stars;
                }
                if (stars <= 1000) {
                    emoji = "2⃣";
                } else if (stars < 2500) {
                    emoji = "3⃣";
                } else {
                    emoji = "4⃣";
                }
            }
            for (int i = 0; i < set.packs.size(); ++i) {
                TLGen_StickerPack pack = set.packs.get(i);
                if (TextUtils.equals(pack.emoticon, emoji) && !pack.documents.isEmpty()) {
                    long documentId = pack.documents.get(0);
                    for (int j = 0; j < set.documents.size(); ++j) {
                        TLRPC.Document d = set.documents.get(j);
                        if (d != null && d.id == documentId) {
                            document = d;
                            break;
                        }
                    }
                    break;
                }
            }
        } else {
            final String monthsEmoticon = monthsToEmoticon.get(MessageObject.getGiftPremiumMonths(messageObject.messageOwner.action));
            for (TLGen_StickerPack pack : set.packs) {
                if (Objects.equals(pack.emoticon, monthsEmoticon)) {
                    for (long id : pack.documents) {
                        for (TLRPC.Document doc : set.documents) {
                            if (doc.id == id) {
                                document = doc;
                                break;
                            }
                        }
                        if (document != null) {
                            break;
                        }
                    }
                }
                if (document != null) {
                    break;
                }
            }
        }
        if (document == null && !set.documents.isEmpty()) {
            document = set.documents.get(0);
        }
        return document;
    }

    @Override
    protected float getRectScale(@NonNull MessageObject messageObject) {
        return !AndroidUtilities.isTablet() && (messageObject.type == MessageObject.TYPE_GIFT_PREMIUM || messageObject.type == MessageObject.TYPE_GIFT_STARS) ? 1.2f : 1f;
    }

    @Override
    protected void sizeCard(@NonNull MessageObject messageObject) {
        if (messageObject.type == MessageObject.TYPE_GIFT_THEME_UPDATE) {
            giftRectSize = Math.min(giftRectSize, dp(192));
            stickerSize = dp(78);
        }
    }

    @Override
    public boolean replacesText() {
        final MessageObject messageObject = currentMessageObject;
        if (messageObject == null || messageObject.type == MessageObject.TYPE_GIFT_PREMIUM || messageObject.type == MessageObject.TYPE_GIFT_PREMIUM_CHANNEL) {
            return false;
        }
        if (messageObject.type == MessageObject.TYPE_GIFT_STARS) {
            final TLGen_MessageAction action = messageObject.messageOwner.action;
            return !(action instanceof TLGen_MessageAction_messageActionGiftStars || action instanceof TLGen_MessageAction_messageActionStarGift || action instanceof TLGen_MessageAction_messageActionStarGiftUnique);
        }
        return true;
    }

    @Override
    protected int getTextInset() {
        return currentMessageObject != null && currentMessageObject.type == MessageObject.TYPE_GIFT_STARS ? dp(16) : 0;
    }

    @Override
    protected int getTitleSizeDp() {
        return currentMessageObject != null && currentMessageObject.type == MessageObject.TYPE_GIFT_STARS ? 14 : 16;
    }

    @Override
    void build(CharSequence text) {
        final MessageObject messageObject = currentMessageObject;
        if (messageObject.type == MessageObject.TYPE_GIFT_PREMIUM_CHANNEL) {
            createGiftPremiumChannelLayouts();
        } else if (messageObject.type == MessageObject.TYPE_GIFT_STARS) {
            buildGiftStars(messageObject);
        } else if (messageObject.type == MessageObject.TYPE_GIFT_THEME_UPDATE) {
            final TLGen_MessageAction_messageActionSetChatTheme action = (TLGen_MessageAction_messageActionSetChatTheme) messageObject.messageOwner.action;
            final TLGen_ChatTheme_chatThemeUniqueGift chatThemeUniqueGift = (TLGen_ChatTheme_chatThemeUniqueGift) action.theme;
            final TL_stars.StarGift gift = chatThemeUniqueGift.gift;
            final String giftTitle = gift.title + " #" + LocaleController.formatNumber(gift.num, ',');

            final long fromDialogId = messageObject.getFromChatId();
            final boolean isUserSelf = UserConfig.getInstance(currentAccount).getClientUserId() == fromDialogId;

            final String t = isUserSelf ?
                LocaleController.formatString(R.string.GiftThemesSetByYou, giftTitle) :
                LocaleController.formatString(R.string.GiftThemesSetByOther,
                    DialogObject.getShortName(currentAccount, fromDialogId), giftTitle);

            createGiftPremiumLayouts(null, null, null,
                AndroidUtilities.replaceTags(t), false,
                getString(R.string.GiftThemesSetActionView), 11, null,
                giftRectSize, true, false);
        } else if (messageObject.type == MessageObject.TYPE_GIFT_PREMIUM) {
            TLRPC.TL_textWithEntities textWithEntities = null;
            if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGiftPremium) {
                textWithEntities = ((TLGen_MessageAction_messageActionGiftPremium) messageObject.messageOwner.action).message;
            } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGiftCode) {
                textWithEntities = ((TLGen_MessageAction_messageActionGiftCode) messageObject.messageOwner.action).message;
            }
            CharSequence messageText = null;
            if (textWithEntities != null && !TextUtils.isEmpty(textWithEntities.text)) {
                messageText = new SpannableStringBuilder(textWithEntities.text);
                giftTextPaint.setTextSize(dp(13));
                MessageObject.addEntitiesToText(messageText, textWithEntities.entities, false, false, true, true);
                messageText = Emoji.replaceEmoji(messageText, giftTextPaint.getFontMetricsInt(), false, null);
                messageText = MessageObject.replaceAnimatedEmoji(messageText, textWithEntities.entities, giftTextPaint.getFontMetricsInt());
            }
            if (messageText == null) {
                messageText = LocaleController.getString(R.string.ActionGiftPremiumText);
            }
            String actionName = getString(isGiftCode() && !isSelfGiftCode() ? R.string.GiftPremiumUseGiftBtn : R.string.ActionGiftPremiumView);
            final int months = MessageObject.getGiftPremiumMonths(messageObject.messageOwner.action);
            if (months >= 1) {
                createGiftPremiumLayouts(formatPluralStringComma("ActionGiftPremiumTitle2", months), null, null, messageText, true, actionName, 11, null, giftRectSize, false, false);
            } else {
                createGiftPremiumLayouts(formatPluralStringComma("ActionGiftPremiumTitle2Days", messageObject.messageOwner.action.days), null, null, messageText, true, actionName, 11, null, giftRectSize, false, false);
            }
        }
    }

    private void buildGiftStars(@NonNull MessageObject messageObject) {
        final TLGen_User user = MessagesController.getInstance(currentAccount).getUser(messageObject.getDialogId());
        final long stars;
        if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGiftStars) {
            stars = ((TLGen_MessageAction_messageActionGiftStars) messageObject.messageOwner.action).stars;
            createGiftPremiumLayouts(
                formatPluralStringComma("ActionGiftStarsTitle", (int) stars),
                null,
                null, AndroidUtilities.replaceTags(messageObject.isOutOwner() ? formatString(R.string.ActionGiftStarsSubtitle, UserObject.getForcedFirstName(user)) : getString(R.string.ActionGiftStarsSubtitleYou)),
                false, getString(R.string.ActionGiftStarsView),
                11, null, giftRectSize,
                true,
                false);
        } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique && ((TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action).refunded) {
            final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
            final TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
            final long fromId = messageObject.isOutOwner() == !action.upgrade ? selfId : messageObject.getDialogId();
            final TLGen_User fromUser = MessagesController.getInstance(currentAccount).getUser(fromId);
            final SpannableStringBuilder sb = new SpannableStringBuilder();
            sb.append(LocaleController.getString(action.prepaid_upgrade ? R.string.Gift2ActionUpgradeTitle : R.string.Gift2ActionTitle)).append(" ");
            if (fromUser != null && fromUser.photo != null) {
                sb.append("a ");
                final AvatarSpan avatarSpan = new AvatarSpan(cell, currentAccount, 18);
                avatarSpan.setUser(fromUser);
                sb.setSpan(avatarSpan, sb.length() - 2, sb.length() - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            sb.append(UserObject.getForcedFirstName(fromUser));
            createGiftPremiumLayouts(
                sb,
                null,
                null, getString(R.string.Gift2ActionUpgradeRefundedText),
                false,
                getString(R.string.ActionGiftStarsView),
                12, getString(R.string.Gift2UniqueRibbon),
                giftRectSize,
                true,
                false
            );
        } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
            final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
            stars = action.convert_stars;
            final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
            final boolean isForChannel = action.peer != null && (!action.prepaid_upgrade || action.peer instanceof TLGen_Peer_peerChannel);
            final boolean self = messageObject.getDialogId() == selfId && !isForChannel;
            long fromId = messageObject.getFromChatId();
            if (!action.prepaid_upgrade && action.from_id != null) {
                fromId = DialogObject.getPeerDialogId(action.from_id);
            }
            final SpannableStringBuilder sb = new SpannableStringBuilder();
            final TLObject sender = MessagesController.getInstance(currentAccount).getUserOrChat(fromId);
            long toId = DialogObject.getPeerDialogId(action.to_id);
            final TLObject recipient = MessagesController.getInstance(currentAccount).getUserOrChat(toId);
            final boolean freeUpgrade = action.can_upgrade && !action.converted && action.upgrade_stars > 0 && !action.upgraded;
            if (toId != 0 && action.auction_acquired && recipient != null) {
                sb.append(getString(R.string.Gift2ActionTitleTo)).append(" ");
                if (DialogObject.hasPhoto(recipient)) {
                    sb.append("a ");
                    final AvatarSpan avatarSpan = new AvatarSpan(cell, currentAccount, 18);
                    avatarSpan.setObject(recipient);
                    sb.setSpan(avatarSpan, sb.length() - 2, sb.length() - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                sb.append(DialogObject.getShortName(recipient));
            } else if (self) {
                if (action.gift_num > 0 && action.gift != null && action.gift.title != null) {
                    sb.append(action.gift.title).append(" #").append(formatNumber(action.gift_num, ','));
                } else {
                    sb.append(getString(R.string.Gift2ActionSelfTitle));
                }
            } else {
                sb.append(LocaleController.getString(action.prepaid_upgrade ? R.string.Gift2ActionUpgradeTitle : R.string.Gift2ActionTitle)).append(" ");
                if (DialogObject.hasPhoto(sender)) {
                    sb.append("a ");
                    final AvatarSpan avatarSpan = new AvatarSpan(cell, currentAccount, 18);
                    avatarSpan.setObject(sender);
                    sb.setSpan(avatarSpan, sb.length() - 2, sb.length() - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                sb.append(DialogObject.getShortName(sender));
            }
            final int within = (int) MessagesController.getInstance(currentAccount).config.stargiftsConvertPeriodMax.getSeconds() - (ConnectionsManager.getInstance(currentAccount).getCurrentTime() - messageObject.messageOwner.date);
            final boolean canConvert = (messageObject.isOutOwner() && !self || !action.converted) && action.convert_stars > 0 && within > 0 && !action.refunded;
            CharSequence title;
            if (action.refunded) {
                title = getString(R.string.Gift2ActionConvertRefundedText);
            } else if (action.message != null && !TextUtils.isEmpty(action.message.text)) {
                title = new SpannableStringBuilder(action.message.text);
                giftTextPaint.setTextSize(dp(13));
                MessageObject.addEntitiesToText(title, action.message.entities, false, false, true, true);
                title = Emoji.replaceEmoji(title, giftTextPaint.getFontMetricsInt(), false, null);
                title = MessageObject.replaceAnimatedEmoji(title, action.message.entities, giftTextPaint.getFontMetricsInt());
            } else if (action.auction_acquired) {
                title = formatString(R.string.Gift2ActionWonActionText, formatNumber(action.gift.stars + action.upgrade_stars, ','));
            } else if (isForChannel) {
                if (action.converted) {
                    title = formatPluralStringComma("Gift2ActionConvertedInfo", (int) stars);
                } else if (canConvert && stars > 0) {
                    title = AndroidUtilities.replaceTags(formatPluralStringComma("Gift2ActionInfoChannel", (int) stars));
                } else {
                    title = AndroidUtilities.replaceTags(getString(R.string.Gift2ActionInfoChannelNoConvert));
                }
            } else if (self) {
                if (action.converted && stars > 0) {
                    title = formatPluralStringComma("Gift2ActionConvertedInfo", (int) stars);
                } else if (action.can_upgrade) {
                    title = AndroidUtilities.replaceTags(getString(R.string.Gift2ActionSelfInfoUpgrade));
                } else {
                    title = AndroidUtilities.replaceTags(getString(R.string.Gift2ActionSelfInfoNoConvert));
                }
            } else if (freeUpgrade) {
                title = AndroidUtilities.replaceTags(messageObject.isOutOwner() ? formatString(R.string.Gift2ActionUpgradeOut, UserObject.getForcedFirstName(user)) : getString(R.string.Gift2ActionUpgrade));
            } else if (messageObject.isOutOwner()) {
                if (canConvert && stars > 0) {
                    title = AndroidUtilities.replaceTags(formatPluralStringComma("Gift2ActionOutInfo", (int) stars, UserObject.getForcedFirstName(user)));
                } else if (action.can_upgrade) {
                    title = AndroidUtilities.replaceTags(formatString(R.string.Gift2ActionOutInfoUpgrade, UserObject.getForcedFirstName(user)));
                } else {
                    title = AndroidUtilities.replaceTags(formatString(R.string.Gift2ActionOutInfoNoConvert, UserObject.getForcedFirstName(user)));
                }
            } else {
                if (action.converted) {
                    title = formatPluralStringComma("Gift2ActionConvertedInfo", (int) stars);
                } else if (action.saved) {
                    if (!canConvert) {
                        title = getString(R.string.Gift2ActionBotSavedInfo);
                    } else {
                        title = getString(R.string.Gift2ActionSavedInfo);
                    }
                } else if (!canConvert) {
                    title = getString(R.string.Gift2ActionBotInfo);
                } else {
                    title = AndroidUtilities.replaceTags(formatPluralStringComma("Gift2ActionInfo", (int) stars));
                }
            }
            CharSequence ribbon = null;
            if (action.gift != null && action.gift.limited) {
                ribbon = LocaleController.formatString(R.string.Gift2Limited1OfRibbon, action.gift.availability_total > 1500 ? AndroidUtilities.formatWholeNumber(action.gift.availability_total, 0) : action.gift.availability_total);
            }
            CharSequence buttonText = getString(R.string.ActionGiftStarsView);
            if (!messageObject.isOutOwner() && freeUpgrade) {
                SpannableStringBuilder ssb = new SpannableStringBuilder();
                ssb.append("^  ");
                ColoredImageSpan span = new ColoredImageSpan(R.drawable.gift_unpack);
                span.setScale(.8f, .8f);
                ssb.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.append(LocaleController.getString(R.string.Gift2Unpack));
                buttonText = ssb;
            }
            CharSequence releasedBy = null;
            if (action.gift != null && action.gift.released_by != null) {
                final String username = DialogObject.getPublicUsername(MessagesController.getInstance(currentAccount).getUserOrChat(DialogObject.getPeerDialogId(action.gift.released_by)));
                if (username != null) {
                    releasedBy = StarGiftSheet.replaceSingleTagToLink(LocaleController.formatString(R.string.Gift2ActionReleasedBy, "@" + username), null);
                }
            }
            createGiftPremiumLayouts(
                sb,
                null,
                releasedBy, title,
                false,
                buttonText,
                11, ribbon,
                giftRectSize,
                true,
                false);
        } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGiftTon) {
            createGiftPremiumLayouts(
                getString(R.string.ActionGiftTonTitle),
                null,
                null, messageObject.messageText,
                false, getString(R.string.ActionGiftStarsView),
                11, null,
                giftRectSize,
                true,
                false);
        } else {
            createGiftPremiumLayouts(
                getString(R.string.ActionStarGiveawayPrizeTitle),
                null,
                null, messageObject.messageText,
                false, getString(R.string.ActionGiftStarsView),
                11, null,
                giftRectSize,
                true,
                false);
        }
    }

    private void createGiftPremiumChannelLayouts() {
        int width = giftRectSize;
        width -= dp(16);
        giftTitlePaint.setTextSize(dp(14));
        giftTextPaint.setTextSize(dp(13));
        TLGen_MessageAction_messageActionGiftCode gifCodeAction = (TLGen_MessageAction_messageActionGiftCode) currentMessageObject.messageOwner.action;
        int months = MessageObject.getGiftPremiumMonths(gifCodeAction);
        TLGen_Chat chat = MessagesController.getInstance(currentAccount).getChat(-DialogObject.getPeerDialogId(gifCodeAction.boost_peer));
        String from = chat == null ? null : chat.title;
        boolean isPrize = gifCodeAction.via_giveaway;
        CharSequence title = gifCodeAction.unclaimed ?
            getString(R.string.BoostingUnclaimedPrize)
            : getString(R.string.BoostingCongratulations);
        SpannableStringBuilder subtitle;
        CharSequence monthsStr = months == 12 ? LocaleController.formatPluralString("BoldYears", 1) : LocaleController.formatPluralString("BoldMonths", months);
        if (isPrize) {
            if (gifCodeAction.unclaimed) {
                subtitle = new SpannableStringBuilder(AndroidUtilities.replaceTags(formatString(R.string.BoostingYouHaveUnclaimedPrize, from)));
                subtitle.append("\n\n");
                subtitle.append(AndroidUtilities.replaceTags(formatString(R.string.BoostingUnclaimedPrizeDuration, monthsStr)));
            } else {
                subtitle = new SpannableStringBuilder(AndroidUtilities.replaceTags(formatString(R.string.BoostingReceivedPrizeFrom, from)));
                subtitle.append("\n\n");
                subtitle.append(AndroidUtilities.replaceTags(formatString(R.string.BoostingReceivedPrizeDuration, monthsStr)));
            }
        } else {
            subtitle = new SpannableStringBuilder(AndroidUtilities.replaceTags(from == null ? getString(R.string.BoostingReceivedGiftNoName) : formatString(R.string.BoostingReceivedGiftFrom, from)));
            subtitle.append("\n\n");
            subtitle.append(AndroidUtilities.replaceTags(formatString(R.string.BoostingReceivedGiftDuration, monthsStr)));
        }

        String btnText = getString(R.string.BoostingReceivedGiftOpenBtn);

        SpannableStringBuilder titleBuilder = SpannableStringBuilder.valueOf(title);
        titleBuilder.setSpan(new TypefaceSpan(AndroidUtilities.bold()), 0, titleBuilder.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        giftPremiumTitleLayout = new StaticLayout(titleBuilder, giftTitlePaint, width, Layout.Alignment.ALIGN_CENTER, 1.1f, 0.0f, false);
        giftPremiumSubtitleLayout = null;
        giftPremiumReleasedText = null;

        if (giftPremiumText != null) {
            giftPremiumText.detach();
        }
        giftPremiumText = new TextLayout();
        giftPremiumText.setText(subtitle, giftTextPaint, width);
        SpannableStringBuilder buttonBuilder = SpannableStringBuilder.valueOf(btnText);
        buttonBuilder.setSpan(new TypefaceSpan(AndroidUtilities.bold()), 0, buttonBuilder.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        giftPremiumTextCollapsed = false;
        giftPremiumTextCollapsedHeight = 0;
        giftPremiumTextMore = null;

        giftPremiumButtonLayout = new StaticLayout(buttonBuilder, (TextPaint) cell.getThemedPaint(Theme.key_paint_chatActionText), width, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
        buttonClickableAsImage = true;
        giftPremiumButtonWidth = measureLayoutWidth(giftPremiumButtonLayout);
    }

    private boolean isGiftCode() {
        return currentMessageObject != null && currentMessageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGiftCode;
    }

    private boolean isSelfGiftCode() {
        if (currentMessageObject != null && (currentMessageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGiftCode || currentMessageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGiftStars)) {
            if (currentMessageObject.messageOwner.from_id instanceof TLGen_Peer_peerUser) {
                return UserObject.isUserSelf(MessagesController.getInstance(currentAccount).getUser(currentMessageObject.messageOwner.from_id.user_id));
            }
        }
        return false;
    }

    @Override
    protected void onButtonClick(@NonNull MessageObject messageObject, @Nullable ChatActionCell.ChatActionCellDelegate delegate) {
        if (delegate == null) {
            return;
        }
        cell.playSoundEffect(SoundEffectConstants.CLICK);
        onImageClick(messageObject, delegate);
    }

    @Override
    protected void onImageClick(@NonNull MessageObject messageObject, @Nullable ChatActionCell.ChatActionCellDelegate delegate) {
        if (messageObject.type == MessageObject.TYPE_GIFT_PREMIUM_CHANNEL) {
            openPremiumGiftChannel();
        } else if (messageObject.type == MessageObject.TYPE_GIFT_PREMIUM) {
            openPremiumGiftPreview();
        } else {
            openStarsGiftTransaction();
        }
    }

    private void openPremiumGiftChannel() {
        final ChatActionCell.ChatActionCellDelegate delegate = cell.getDelegate();
        if (delegate != null) {
            TLGen_MessageAction_messageActionGiftCode gifCodeAction = (TLGen_MessageAction_messageActionGiftCode) currentMessageObject.messageOwner.action;
            AndroidUtilities.runOnUIThread(() -> delegate.didOpenPremiumGiftChannel(cell, gifCodeAction.slug, false));
        }
    }

    private void openPremiumGiftPreview() {
        final TLRPC.TL_premiumGiftOption giftOption = new TLRPC.TL_premiumGiftOption();
        final TLGen_MessageAction action = currentMessageObject.messageOwner.action;
        giftOption.amount = action.amount;
        giftOption.months = MessageObject.getGiftPremiumMonths(action);
        giftOption.currency = action.currency;
        final String slug;
        if (isGiftCode()) {
            slug = isSelfGiftCode() ? null : ((TLGen_MessageAction_messageActionGiftCode) currentMessageObject.messageOwner.action).slug;
        } else {
            slug = null;
        }
        final ChatActionCell.ChatActionCellDelegate delegate = cell.getDelegate();
        if (delegate != null) {
            AndroidUtilities.runOnUIThread(() -> delegate.didOpenPremiumGift(cell, giftOption, slug, false));
        }
    }

    private void openStarsGiftTransaction() {
        final MessageObject messageObject = currentMessageObject;
        if (messageObject == null || messageObject.messageOwner == null) return;
        final Theme.ResourcesProvider sheetResourcesProvider = cell.avatarStoryParams.resourcesProvider;
        if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGiftStars) {
            StarsIntroActivity.showTransactionSheet(cell.getContext(), currentAccount, messageObject.messageOwner.date, messageObject.messageOwner.from_id, messageObject.messageOwner.peer_id, (TLGen_MessageAction_messageActionGiftStars) messageObject.messageOwner.action, sheetResourcesProvider);
        } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionPrizeStars) {
            StarsIntroActivity.showTransactionSheet(cell.getContext(), currentAccount, messageObject.messageOwner.date, messageObject.messageOwner.from_id, messageObject.messageOwner.peer_id, (TLGen_MessageAction_messageActionPrizeStars) messageObject.messageOwner.action, sheetResourcesProvider);
        } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionGiftTon) {
            StarsIntroActivity.showTransactionSheet(cell.getContext(), currentAccount, messageObject.messageOwner.date, messageObject.messageOwner.from_id, messageObject.messageOwner.peer_id, (TLGen_MessageAction_messageActionGiftTon) messageObject.messageOwner.action, sheetResourcesProvider);
        } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
            final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
            if (action.forceIn) return;
            new StarGiftSheet(cell.getContext(), currentAccount, messageObject.getDialogId(), resourcesProvider)
                .set(messageObject)
                .show();
        } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
            final TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
            if (action.gift.burned) {
                final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                if (lastFragment == null) return;
                BulletinFactory.of(lastFragment)
                    .createSimpleBulletin(R.raw.fire_on, getString(R.string.UniqueGiftNotFoundBurned))
                    .show();
                return;
            }
            new StarGiftSheet(cell.getContext(), currentAccount, messageObject.getDialogId(), resourcesProvider)
                .set(messageObject)
                .show();
        } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionSetChatTheme) {
            TLGen_MessageAction_messageActionSetChatTheme action = (TLGen_MessageAction_messageActionSetChatTheme) messageObject.messageOwner.action;
            if (action.theme instanceof TLGen_ChatTheme_chatThemeUniqueGift) {
                TL_stars.StarGift gift = ((TLGen_ChatTheme_chatThemeUniqueGift) action.theme).gift;
                if (gift instanceof TL_stars.TL_starGiftUnique) {
                    // no dialog: with the chat's id a gift that is on sale would be bought for the chat's other side
                    new StarGiftSheet(cell.getContext(), currentAccount, 0, resourcesProvider)
                        .set(gift.slug, (TL_stars.TL_starGiftUnique) gift, null)
                        .show();
                }
            }
        }
    }
}
