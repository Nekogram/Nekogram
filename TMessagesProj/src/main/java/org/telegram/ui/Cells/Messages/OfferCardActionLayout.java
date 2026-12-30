package org.telegram.ui.Cells.Messages;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.replaceTags;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.ui.Stars.StarsController.findAttribute;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.os.Build;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.AlignmentSpan;
import android.text.style.LineHeightSpan;
import android.util.StateSet;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BotInlineKeyboard;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.utils.tlutils.TlUtils;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.ServiceType;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.BotButton;
import org.telegram.ui.Cells.ChatActionCell;
import org.telegram.ui.Cells.DialogCell;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.Text;
import org.telegram.ui.Gifts.GiftSheet;
import org.telegram.ui.Gifts.OnchainGiftOffers;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stars.GiftOfferSheet;
import org.telegram.ui.Stars.StarGiftSheet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

import me.vkryl.core.BitwiseUtils;

/**
 * The card of an offer: to buy a gift for Stars or on the TON blockchain, its rejection, and an offer to turn the
 * chat's sharing restriction on or off. A pending incoming offer has its answer buttons under the card.
 */
class OfferCardActionLayout extends ButtonCardActionLayout {

    private static final float ONCHAIN_RIBBON_SCALE = 0.85f;

    static boolean has(@NonNull MessageObject messageObject) {
        return messageObject.type == MessageObject.TYPE_GIFT_OFFER
            || messageObject.type == MessageObject.TYPE_SHARING_OFFER
            || messageObject.type == MessageObject.TYPE_GIFT_OFFER_REJECTED;
    }

    private TLGen_MessageAction_messageActionStarGiftOnchainOffer onchainOffer;
    private boolean onchainOfferPending;
    private int onchainOfferShownRemaining = -1;
    // the button laid out as "Loading…": a confirmed withdrawal, acceptance or decline on its way
    private boolean onchainOfferShownBusy;
    private GiftSheet.RibbonDrawable onchainOfferRibbon;

    private final ArrayList<BotButton> botButtons = new ArrayList<>();
    private BotInlineKeyboard.Source botInlineButtons;
    private int pressedBotButton;
    private final int[] pressedState = new int[]{android.R.attr.state_enabled, android.R.attr.state_pressed};
    private final float[] botButtonRadii = new float[8];
    private final Path botButtonPath = new Path();
    private final Path backgroundPath = new Path();
    private final float[] radii = new float[8];
    private final RectF rect = new RectF();

    OfferCardActionLayout(@NonNull ChatButtonCardActionCell cell, int currentAccount, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(cell, currentAccount, resourcesProvider);
    }

    @Override
    protected boolean isNewStyle(@NonNull MessageObject messageObject) {
        return true;
    }

    private boolean isGiftOffer() {
        return currentMessageObject != null && currentMessageObject.type == MessageObject.TYPE_GIFT_OFFER;
    }

    @Override
    protected boolean hasBackdropStyle() {
        return isGiftOffer();
    }

    @Override
    protected boolean insetsPicture() {
        return true;
    }

    @Override
    protected boolean hasButtonStars() {
        return onchainOffer != null && !onchainOffer.buyer || !isGiftOffer();
    }

    @Override
    protected boolean reservesButtonSpace() {
        return false;
    }

    @Override
    protected void setImage(@NonNull MessageObject messageObject, boolean messageIdChanged) {
        botButtons.clear();
        botInlineButtons = null;
        onchainOffer = null;

        final TLGen_MessageAction action = messageObject.messageOwner.action;
        TLRPC.Document document = null;
        if (messageObject.type == MessageObject.TYPE_GIFT_OFFER_REJECTED) {
            imageReceiver.setAllowStartLottieAnimation(true);
            imageReceiver.setDelegate(null);
            imageReceiver.setImageBitmap((Bitmap) null);
            return;
        } else if (action instanceof TLGen_MessageAction_messageActionNoForwardsRequest) {
            final TLGen_MessageAction_messageActionNoForwardsRequest request = (TLGen_MessageAction_messageActionNoForwardsRequest) action;
            final long requestTtl = MessagesController.getInstance(currentAccount).config.noForwardsRequestExpirePeriod.get(TimeUnit.SECONDS);
            final boolean expired = request.expired || messageObject.messageOwner.date + requestTtl < ConnectionsManager.getInstance(currentAccount).getCurrentTime();
            if (!messageObject.isOut() && !expired) {
                final BotInlineKeyboard.Builder b = new BotInlineKeyboard.Builder();
                b.addSharingOfferKeyboard();
                botInlineButtons = b.build();
            }
        } else if (action instanceof TLGen_MessageAction_messageActionStarGiftPurchaseOffer) {
            final TLGen_MessageAction_messageActionStarGiftPurchaseOffer offer = (TLGen_MessageAction_messageActionStarGiftPurchaseOffer) action;
            if (offer.gift != null) {
                document = TlUtils.getGiftDocument(offer.gift);
                setCardBackground(offer.gift);
            }
            final boolean expired = offer.expires_at < ConnectionsManager.getInstance(currentAccount).getCurrentTime();
            if (!messageObject.isOut() && !offer.accepted && !offer.declined && !expired) {
                final BotInlineKeyboard.Builder b = new BotInlineKeyboard.Builder();
                b.addGiftOfferKeyboard();
                botInlineButtons = b.build();
            }
        } else if (action instanceof TLGen_MessageAction_messageActionStarGiftOnchainOffer) {
            final TLGen_MessageAction_messageActionStarGiftOnchainOffer offer = (TLGen_MessageAction_messageActionStarGiftOnchainOffer) action;
            final TL_stars.StarGift gift = offer.gift;
            if (gift != null) {
                document = TlUtils.getGiftDocument(gift);
                setCardBackground(gift);
            }
            onchainOffer = offer;
            // the buyer's Withdraw stays after expires_at, until the server's expiry gave the card its outcome
            onchainOfferPending = OnchainGiftOffers.hasAction(currentAccount, offer);
            onchainOfferShownRemaining = -1;
            if (gift instanceof TL_stars.TL_starGiftUnique) {
                if (onchainOfferRibbon == null) {
                    onchainOfferRibbon = new GiftSheet.RibbonDrawable(cell, ONCHAIN_RIBBON_SCALE);
                }
                if (OnchainGiftOffers.isSold(offer)) {
                    onchainOfferRibbon.setColor(0xFFF55951);
                    onchainOfferRibbon.setText(10, getString(R.string.GiftOnchainOfferRibbonSold), false);
                } else {
                    onchainOfferRibbon.setBackdrop(findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class), false, false);
                    onchainOfferRibbon.setText(9, "#" + LocaleController.formatNumber(((TL_stars.TL_starGiftUnique) gift).num, ','), true);
                }
            }
        }

        if (botInlineButtons != null) {
            for (int row = 0, rows = botInlineButtons.getRowsCount(); row < rows; row++) {
                for (int column = 0, columns = botInlineButtons.getColumnsCount(row); column < columns; column++) {
                    BotInlineKeyboard.Button inlineButton = botInlineButtons.getButton(row, column);
                    BotButton botButton = new BotButton(cell::invalidateOutbounds);
                    botButton.buttonCustom = (BotInlineKeyboard.ButtonCustom) inlineButton;

                    final int iconRes = inlineButton.getIconRes();
                    if (iconRes != 0) {
                        botButton.iconDrawable = cell.getResources().getDrawable(iconRes);
                        botButton.iconDrawable.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
                    }

                    botButton.height = dp(40);
                    botButton.positionFlags |= MessageObject.POSITION_FLAG_BOTTOM;
                    botButton.positionFlags = BitwiseUtils.setFlag(botButton.positionFlags, MessageObject.POSITION_FLAG_LEFT, column == 0);
                    botButton.positionFlags = BitwiseUtils.setFlag(botButton.positionFlags, MessageObject.POSITION_FLAG_RIGHT, column == 1);

                    TextPaint botButtonPaint = (TextPaint) cell.getThemedPaint(Theme.key_paint_chatBotButton);
                    botButton.title = new Text(inlineButton.getText(), botButtonPaint);
                    botButtons.add(botButton);
                }
            }
        }

        imageReceiver.setRoundRadius(0);
        imageReceiver.setDelegate(null);
        if (document != null) {
            setGiftDocument(messageObject, document, null);
        }
    }

    @Override
    protected float getRectScale(@NonNull MessageObject messageObject) {
        return messageObject.type == MessageObject.TYPE_SHARING_OFFER ? 1.2f : 1f;
    }

    @Override
    protected void sizeCard(@NonNull MessageObject messageObject) {
        if (messageObject.type == MessageObject.TYPE_GIFT_OFFER) {
            giftRectSize = Math.min(giftRectSize, dp(220));
            stickerSize = dp(78);
        }
    }

    @Override
    protected int getImageSize(@NonNull MessageObject messageObject) {
        return messageObject.type == MessageObject.TYPE_GIFT_OFFER ? dp(78) : 0;
    }

    @Override
    protected float getTextSizePx() {
        if (onchainOffer != null) {
            // The designs set the on-chain offer card in the size of the service lines around it.
            return cell.getThemedPaint(Theme.key_paint_chatActionText).getTextSize();
        } else if (currentMessageObject != null && currentMessageObject.type == MessageObject.TYPE_SHARING_OFFER) {
            return dp(14.3f);
        }
        return super.getTextSizePx();
    }

    @Override
    void build(CharSequence text) {
        final MessageObject messageObject = currentMessageObject;
        if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftOnchainOffer) {
            final TLGen_MessageAction_messageActionStarGiftOnchainOffer action = (TLGen_MessageAction_messageActionStarGiftOnchainOffer) messageObject.messageOwner.action;
            onchainOfferShownRemaining = OnchainGiftOffers.remainingSeconds(currentAccount, action);
            onchainOfferShownBusy = onchainOfferSent();
            final CharSequence button = !onchainOfferPending ? null : onchainOfferShownBusy ? getString(R.string.Loading) :
                getString(action.buyer ? R.string.GiftOnchainOfferWithdraw : R.string.GiftOnchainOfferReview);
            // a pending incoming offer opens Review from anywhere on the card; Withdraw stays on its button only
            createGiftPremiumLayouts(null, null, null,
                onchainOfferText(OnchainGiftOffers.cardText(action), action), false,
                button, 11, null,
                giftRectSize, onchainOfferPending && !action.buyer, false);
        } else if (messageObject.type == MessageObject.TYPE_GIFT_OFFER) {
            final TLGen_MessageAction_messageActionStarGiftPurchaseOffer action = (TLGen_MessageAction_messageActionStarGiftPurchaseOffer) messageObject.messageOwner.action;

            SpannableStringBuilder ssb = new SpannableStringBuilder(text);
            ssb.append("\n\n");
            if (action.accepted) {
                ssb.append(replaceTags(getString(R.string.GiftOfferStatusAccepted)));
            } else if (action.declined) {
                ssb.append(replaceTags(getString(R.string.GiftOfferStatusRejected)));
            } else {
                final int remainingTime = Math.max(0, action.expires_at - ConnectionsManager.getInstance(currentAccount).getCurrentTime());
                if (remainingTime == 0) {
                    ssb.append(replaceTags(getString(R.string.GiftOfferStatusExpired)));
                } else {
                    String fmt = LocaleController.formatShortDuration2(remainingTime);
                    if (fmt.endsWith(".")) {
                        fmt = fmt.substring(0, fmt.length() - 1);
                    }
                    ssb.append(replaceTags(formatString(R.string.GiftOfferStatusPending, fmt)));
                }
            }

            createGiftPremiumLayouts(null, null, null,
                ssb, false,
                null, 11, null,
                giftRectSize, false, false);
        } else if (messageObject.type == MessageObject.TYPE_GIFT_OFFER_REJECTED) {
            createGiftPremiumLayouts(null, null, null,
                text, false,
                null, 11, null,
                giftRectSize, false, true);
        } else if (messageObject.type == MessageObject.TYPE_SHARING_OFFER) {
            buildSharingOffer(messageObject);
        }
    }

    private void buildSharingOffer(@NonNull MessageObject messageObject) {
        final TLGen_MessageAction_messageActionNoForwardsRequest action = (TLGen_MessageAction_messageActionNoForwardsRequest) messageObject.messageOwner.action;

        final SpannableStringBuilder ssb = new SpannableStringBuilder();
        final String userName = DialogObject.getShortName(MessagesController.getInstance(currentAccount).getUser(messageObject.getDialogId()));
        if (action.new_value) {
            ssb.append(messageObject.isOut() ?
                getString(R.string.SharingOfferDisableHeaderYou) :
                replaceTags(formatString(R.string.SharingOfferDisableHeaderOther, userName)));
        } else {
            ssb.append(messageObject.isOut() ?
                getString(R.string.SharingOfferEnableHeaderYou) :
                replaceTags(formatString(R.string.SharingOfferEnableHeaderOther, userName)));
        }

        if (action.new_value) {
            ssb.append("\n\n");
            ssb.append(createOption(getString(R.string.SharingOfferDisable1), R.drawable.floating_check));
            ssb.append("\n\n");
            ssb.append(createOption(getString(R.string.SharingOfferDisable2), R.drawable.floating_check));
            ssb.append("\n\n");
            ssb.append(createOption(getString(R.string.SharingOfferDisable3), R.drawable.floating_check));
            ssb.append("\n\n");
            ssb.append(createOption(getString(R.string.SharingOfferDisable4), R.drawable.floating_check));
        } else {
            ssb.append("\n\n");
            ssb.append(createOption(getString(R.string.SharingOfferEnable1), R.drawable.floating_check));
            ssb.append("\n\n");
            ssb.append(createOption(getString(R.string.SharingOfferEnable2), R.drawable.floating_check));
            ssb.append("\n\n");
            ssb.append(createOption(getString(R.string.SharingOfferEnable3), R.drawable.floating_check));
            ssb.append("\n\n");
            ssb.append(createOption(getString(R.string.SharingOfferEnable4), R.drawable.floating_check));
        }

        createGiftPremiumLayouts(null, null, null,
            ssb, false,
            null, 11, null,
            giftRectSize, false, true);
    }

    private CharSequence createOption(String text, @DrawableRes int iconRes) {
        SpannableStringBuilder ssb = new SpannableStringBuilder(AndroidUtilities.replaceArrows(text, false, dp(6), -dp(1.3f), 0.8f, iconRes));
        ssb.insert(0, "*");
        ssb.setSpan(new DialogCell.FixedWidthSpan(dp(18)), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ssb.setSpan(new LineHeightSpan.Standard(dp(12)), 0, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        ssb.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_NORMAL), 0, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return ssb;
    }

    @Override
    public int getBottomPadding() {
        return super.getBottomPadding() + (botInlineButtons != null ? dp(44) : 0);
    }

    @Override
    public void drawBackground(@NonNull Canvas canvas, @NonNull RectF rect, @NonNull Paint background, @Nullable Paint dim) {
        if (botInlineButtons == null) {
            super.drawBackground(canvas, rect, background, dim);
            return;
        }
        Arrays.fill(radii, dp(16));
        radii[4] = radii[5] = radii[6] = radii[7] = dp(6);
        backgroundPath.rewind();
        backgroundPath.addRoundRect(rect, radii, Path.Direction.CW);
        canvas.drawPath(backgroundPath, background);
    }

    @Override
    protected void drawPictureOverlay(@NonNull Canvas canvas, @NonNull MessageObject messageObject) {
        drawOnchainOfferRibbon(canvas);
        updateOnchainOfferCountdown();
    }

    private CharSequence onchainOfferText(CharSequence text, TLGen_MessageAction_messageActionStarGiftOnchainOffer action) {
        final CharSequence status = OnchainGiftOffers.cardStatus(currentAccount, action);
        if (status == null) {
            return text;
        }
        final SpannableStringBuilder ssb = new SpannableStringBuilder(text);
        ssb.append("\n\n");
        ssb.append(status);
        return ssb;
    }

    /** Ticks the "expires in 23:59:59" line once a second; when the offer runs out the card is laid out again without its button. */
    private void updateOnchainOfferCountdown() {
        if (onchainOffer != null && onchainOfferPending && currentMessageObject != null && onchainOfferSent() != onchainOfferShownBusy) {
            // the button's text follows the operation: "Loading…" while it is on its way
            onchainOfferShownBusy = !onchainOfferShownBusy;
            relayout();
        }
        if (onchainOffer == null || !onchainOfferPending || currentMessageObject == null || giftPremiumText == null) {
            return;
        }
        final int remaining = OnchainGiftOffers.remainingSeconds(currentAccount, onchainOffer);
        if (remaining <= 0) {
            if (onchainOfferShownRemaining == 0) {
                // already laid out as run out: the buyer's card keeps Withdraw under "The offer is expiring…"
                return;
            }
            onchainOfferShownRemaining = 0;
            onchainOfferPending = OnchainGiftOffers.hasAction(currentAccount, onchainOffer);
            relayout();
            return;
        }
        if (remaining != onchainOfferShownRemaining) {
            onchainOfferShownRemaining = remaining;
            giftPremiumText.setText(onchainOfferText(OnchainGiftOffers.cardText(onchainOffer), onchainOffer), giftTextPaint, giftPremiumText.width);
        }
        cell.postInvalidateDelayed(1000 - System.currentTimeMillis() % 1000 + 16);
    }

    private void relayout() {
        final MessageObject messageObject = currentMessageObject;
        cell.post(() -> {
            if (cell.getMessageObject() == messageObject) {
                cell.setMessageObject(messageObject, true);
                cell.requestLayout();
            }
        });
    }

    private void drawOnchainOfferRibbon(Canvas canvas) {
        if (onchainOffer == null || onchainOfferRibbon == null || !(onchainOffer.gift instanceof TL_stars.TL_starGiftUnique)) {
            return;
        }
        // The gift preview is the image with 10dp of backdrop around it; the ribbon hangs over its top right corner
        // like on GiftSheet.GiftCell. RibbonDrawable draws its path from (right - 48dp, top) and puts the text's centre
        // at (width / 2 + 6dp, height / 2 - 6dp) from there: (30, 18) dp, the middle of the band, for 48x48 bounds.
        // The bounds are sized so it lands at (30 s, 18 s), the middle of the scaled band.
        final float s = ONCHAIN_RIBBON_SCALE;
        final float right = imageX + imageWidth + dp(10) + dp(2.33f * s);
        final float top = imageY - dp(10) - dp(2 * s);
        final int boundsRight = (int) (right + dp(48) - dp(48 * s));
        onchainOfferRibbon.setBounds(boundsRight - dp(60 * s - 12), (int) top, boundsRight, (int) top + dp(36 * s + 12));
        onchainOfferRibbon.draw(canvas);
    }

    /** Review or Withdraw is under way: the button takes no taps and its border shimmers, as a bot button's does. */
    @Override
    protected boolean isButtonBusy() {
        return onchainOffer != null && onchainOfferPending && OnchainGiftOffers.isBusy(currentAccount, onchainOffer.offer_id);
    }

    /** A confirmed operation on the offer is on its way: the button reads "Loading…". */
    private boolean onchainOfferSent() {
        return onchainOffer != null && onchainOfferPending && OnchainGiftOffers.isSent(currentAccount, onchainOffer.offer_id);
    }

    @Override
    protected boolean isCardPressable(float x, float y) {
        // the whole card of an offer opens its gift, all but its button
        return isGiftOffer() && backgroundRect.contains(x, y) && !(giftPremiumButtonLayout != null && giftButtonRect.contains(x, y));
    }

    @Override
    protected void onButtonClick(@NonNull MessageObject messageObject, @Nullable ChatActionCell.ChatActionCellDelegate delegate) {
        if (onchainOffer == null) {
            return;
        }
        cell.playSoundEffect(SoundEffectConstants.CLICK);
        final BaseFragment fragment = delegate != null ? delegate.getBaseFragment() : LaunchActivity.getSafeLastFragment();
        if (fragment != null) {
            final BulletinFactory bulletins = BulletinFactory.of(fragment);
            if (onchainOffer.buyer) {
                OnchainGiftOffers.withdraw(cell.getContext(), currentAccount, messageObject.getId(), onchainOffer, resourcesProvider, bulletins);
            } else {
                OnchainGiftOffers.accept(cell.getContext(), currentAccount, messageObject.getId(), onchainOffer, resourcesProvider, bulletins);
            }
        }
        cell.invalidate();
    }

    @Override
    protected void onImageClick(@NonNull MessageObject messageObject, @Nullable ChatActionCell.ChatActionCellDelegate delegate) {
        if (messageObject.type == MessageObject.TYPE_GIFT_OFFER) {
            // the picture of an offer's card opens the gift (the action has no photo for didClickImage)
            openOfferGift();
        } else if (delegate != null) {
            delegate.didClickImage(cell);
            cell.playSoundEffect(SoundEffectConstants.CLICK);
        }
    }

    private void openOfferGift() {
        if (currentMessageObject == null || currentMessageObject.messageOwner == null) return;
        final TLGen_MessageAction action = currentMessageObject.messageOwner.action;
        final TL_stars.StarGift gift;
        if (action instanceof TLGen_MessageAction_messageActionStarGiftOnchainOffer) {
            gift = ((TLGen_MessageAction_messageActionStarGiftOnchainOffer) action).gift;
        } else if (action instanceof TLGen_MessageAction_messageActionStarGiftPurchaseOffer) {
            gift = ((TLGen_MessageAction_messageActionStarGiftPurchaseOffer) action).gift;
        } else {
            return;
        }
        if (!(gift instanceof TL_stars.TL_starGiftUnique) || TextUtils.isEmpty(gift.slug)) return;
        cell.playSoundEffect(SoundEffectConstants.CLICK);
        // no dialog: a lot opened here is bought for oneself, not for the chat's other side
        new StarGiftSheet(cell.getContext(), currentAccount, 0, resourcesProvider)
            .set(gift.slug, (TL_stars.TL_starGiftUnique) gift, null)
            .show();
    }

    @Override
    void drawBotButtons(@NonNull Canvas canvas) {
        if (botButtons.isEmpty()) {
            return;
        }

        cell.setServiceFillOrigin(originX, originY);

        float y = backgroundRectHeight + dp(4);
        float buttonWidth = (giftRectSize - dp(4)) / 2f;

        for (int a = 0; a < botButtons.size(); a++) {
            BotButton button = botButtons.get(a);
            float s = button.getPressScale();

            float left = (buttonWidth + dp(4)) * a;
            float right = left + buttonWidth;

            rect.set(left, y, right, y + button.height);
            canvas.save();
            if (s != 1) {
                canvas.scale(s, s, rect.centerX(), rect.centerY());
            }
            Arrays.fill(botButtonRadii, dp(Math.min(6.75f, SharedConfig.bubbleRadius)));
            if (button.hasPositionFlag(MessageObject.POSITION_FLAG_LEFT | MessageObject.POSITION_FLAG_BOTTOM)) {
                botButtonRadii[6] = botButtonRadii[7] = dp(SharedConfig.bubbleRadius);
            }
            if (button.hasPositionFlag(MessageObject.POSITION_FLAG_RIGHT | MessageObject.POSITION_FLAG_BOTTOM)) {
                botButtonRadii[4] = botButtonRadii[5] = dp(SharedConfig.bubbleRadius);
            }

            botButtonPath.rewind();
            botButtonPath.addRoundRect(rect, botButtonRadii, Path.Direction.CW);

            canvas.drawPath(botButtonPath, cell.getServicePaint(ServiceType.ACTION, 1f));

            canvas.save();
            canvas.clipPath(botButtonPath);

            if (button.selectorDrawable != null) {
                button.selectorDrawable.setBounds((int) left, (int) y, (int) right, (int) y + button.height);
                button.selectorDrawable.setAlpha(0xFF);
                button.selectorDrawable.draw(canvas);
            }
            canvas.restore();

            canvas.save();

            int iconWithMarginPx = button.iconDrawable != null ? dp(24 + 2) : 0;
            float titleX = left + (buttonWidth - (button.title.getWidth() + (button.iconDrawable != null ? dp(4) : 0)) - iconWithMarginPx) / 2f;
            if (button.iconDrawable != null) {
                button.iconDrawable.setBounds(
                    (int) titleX,
                    (int) (y + (button.height - dp(24)) / 2f),
                    (int) (titleX) + dp(24),
                    (int) (y + (button.height - dp(24)) / 2f) + dp(24)
                );
                button.iconDrawable.setAlpha(button.isLocked ? 128 : 255);
                button.iconDrawable.draw(canvas);
                titleX += iconWithMarginPx;
            }
            button.title.ellipsize(Math.max(1, (int) (buttonWidth) - dp(15) - iconWithMarginPx));
            button.title.draw(canvas, titleX, y + dp(40) / 2f, button.isLocked ? 0.5f : 1f);
            canvas.restore();
            canvas.restore();
        }
    }

    @Override
    protected boolean onExtraTouch(float x, float y, @NonNull MotionEvent event) {
        if (botButtons.isEmpty()) {
            return false;
        }

        float y1 = backgroundRectHeight + dp(4);
        float buttonWidth = (giftRectSize - dp(4)) / 2f;

        boolean result = false;
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            pressedBotButton = -1;

            for (int a = 0; a < botButtons.size(); a++) {
                BotButton button = botButtons.get(a);

                float left = (buttonWidth + dp(4)) * a;
                float right = left + buttonWidth;
                AndroidUtilities.rectTmp.set(left, y1, right, y1 + button.height);
                if (AndroidUtilities.rectTmp.contains(x, y)) {
                    pressedBotButton = a;
                    cell.invalidateOutbounds();
                    result = true;
                    if (button.selectorDrawable == null) {
                        button.selectorDrawable = Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_chat_serviceBackgroundSelector, resourcesProvider), 6, 6);
                        button.selectorDrawable.setCallback(cell);
                    }
                    button.selectorDrawable.setHotspot(x, y);
                    button.selectorDrawable.setState(pressedState);
                    button.setPressed(!button.isLocked);
                    break;
                }
            }
        } else if (event.getAction() == MotionEvent.ACTION_UP) {
            if (pressedBotButton != -1) {
                cell.playSoundEffect(SoundEffectConstants.CLICK);
                BotButton button = botButtons.get(pressedBotButton);
                if (button.selectorDrawable != null) {
                    button.selectorDrawable.setState(StateSet.NOTHING);
                }
                button.setPressed(false);
                if (cell.getDelegate() != null && !button.isLocked) {
                    if (button.buttonCustom != null) {
                        didPressCustomBotButton(button.buttonCustom);
                    }
                }
                pressedBotButton = -1;
                cell.invalidateOutbounds();
            }
        } else if (event.getAction() == MotionEvent.ACTION_CANCEL) {
            if (pressedBotButton != -1) {
                BotButton button = botButtons.get(pressedBotButton);
                if (button.selectorDrawable != null) {
                    button.selectorDrawable.setState(StateSet.NOTHING);
                }
                button.setPressed(false);
                pressedBotButton = -1;
                cell.invalidateOutbounds();
            }
        }
        return result;
    }

    private void didPressCustomBotButton(BotInlineKeyboard.ButtonCustom button) {
        final MessageObject messageObject = currentMessageObject;
        if (messageObject == null) {
            return;
        }
        final ChatActionCell.ChatActionCellDelegate delegate = cell.getDelegate();

        if (button.id == BotInlineKeyboard.ButtonCustom.GIFT_OFFER_DECLINE) {
            final BaseFragment fragment = delegate != null ? delegate.getBaseFragment() : null;
            if (fragment != null) {
                AlertsCreator.showSimpleConfirmAlert(fragment, getString(R.string.GiftOfferRejectConfirmTitle),
                    replaceTags(formatString(R.string.GiftOfferRejectConfirmText, DialogObject.getShortName(messageObject.getDialogId()))),
                    getString(R.string.GiftOfferRejectConfirmConfirm), true,
                    () -> {
                        TLMethod_payments_resolveStarGiftOffer req = new TLMethod_payments_resolveStarGiftOffer();
                        req.offer_msg_id = messageObject.getId();
                        req.decline = true;

                        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, (res, err) -> {
                            if (res != null) {
                                MessagesController.getInstance(currentAccount).processUpdates(res, false);
                            }
                            if (err != null) {
                                AndroidUtilities.runOnUIThread(() -> {
                                    BulletinFactory.of(fragment).showForError(err);
                                });
                            }
                        });
                    });
            }
        } else if (button.id == BotInlineKeyboard.ButtonCustom.GIFT_OFFER_ACCEPT) {
            if (messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftPurchaseOffer) {
                TLGen_MessageAction_messageActionStarGiftPurchaseOffer offer = (TLGen_MessageAction_messageActionStarGiftPurchaseOffer) messageObject.messageOwner.action;
                GiftOfferSheet.openOfferAcceptAlert(LaunchActivity.getLastFragment(), cell.getContext(), resourcesProvider, currentAccount, messageObject.getDialogId(), messageObject.getId(), offer);
            }
        } else if (button.id == BotInlineKeyboard.ButtonCustom.SHARING_OFFER_DECLINE) {
            final BaseFragment fragment = delegate != null ? delegate.getBaseFragment() : null;
            if (fragment != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionNoForwardsRequest) {
                final TLGen_MessageAction_messageActionNoForwardsRequest action = (TLGen_MessageAction_messageActionNoForwardsRequest) messageObject.messageOwner.action;
                AlertsCreator.showSimpleConfirmAlert(fragment, getString(action.prev_value ? R.string.SharingOfferDisableCancelTitle : R.string.SharingOfferEnableCancelTitle),
                    getString(action.prev_value ? R.string.SharingOfferDisableCancelText : R.string.SharingOfferEnableCancelText),
                    getString(R.string.SharingOfferCancelYes), false,
                    () -> MessagesController.getInstance(currentAccount).toggleChatNoForwards(messageObject.getDialogId(), messageObject.getId(), action.prev_value, null));
            }
        } else if (button.id == BotInlineKeyboard.ButtonCustom.SHARING_OFFER_ACCEPT) {
            final BaseFragment fragment = delegate != null ? delegate.getBaseFragment() : null;
            if (fragment != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionNoForwardsRequest) {
                final TLGen_MessageAction_messageActionNoForwardsRequest action = (TLGen_MessageAction_messageActionNoForwardsRequest) messageObject.messageOwner.action;
                AlertsCreator.showSimpleConfirmAlert(fragment, getString(action.new_value ? R.string.SharingOfferDisableCancelTitle : R.string.SharingOfferEnableCancelTitle),
                    getString(action.new_value ? R.string.SharingOfferDisableConfirmText : R.string.SharingOfferEnableConfirmText),
                    getString(R.string.SharingOfferCancelYes), false,
                    () -> MessagesController.getInstance(currentAccount).toggleChatNoForwards(messageObject.getDialogId(), messageObject.getId(), action.new_value, null));
            }
        }
    }
}
