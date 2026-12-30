package org.telegram.ui.Cells.Messages;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.ui.Stars.StarsController.findAttribute;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.CornerPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathEffect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.MotionEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ServiceType;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatActionCell;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.AnimatedEmojiSpan;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LoadingDrawable;
import org.telegram.ui.Components.Premium.StarParticlesView;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.Text;
import org.telegram.ui.Components.TypefaceSpan;
import org.telegram.ui.Components.spoilers.SpoilerEffect;
import org.telegram.ui.Gifts.GiftSheet;
import org.telegram.ui.GradientClip;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A card with a picture, texts and a button on a service background, under the service text of a {@link ChatActionCell}:
 * {@link GiftCardActionLayout} for gifts, {@link OfferCardActionLayout} for offers and {@link NoticeCardActionLayout}
 * for the rest. This class lays the card out, draws it and takes its touches; a subclass sets its picture and texts
 * and answers the taps.
 * <p>
 * Premium and Stars gifts keep the older layout, where the sticker stands over the card's top. The picture goes
 * through the cell's {@link ChatActionCell#getPhotoImage()}, so its coordinates stay the cell's content ones: the
 * photo viewer opens from them.
 */
abstract class ButtonCardActionLayout implements ActionCardLayout {

    final ChatButtonCardActionCell cell;
    private final Paint backdropTintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final int currentAccount;
    final Theme.ResourcesProvider resourcesProvider;
    final ImageReceiver imageReceiver;

    final TextPaint giftTitlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    final TextPaint giftTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint giftSubtitlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    MessageObject currentMessageObject;
    boolean newStyle;
    float originX, originY;
    private int textY;

    int giftRectSize;
    int stickerSize;
    int backgroundRectHeight;
    private int backgroundButtonTop;
    private int giftPremiumAdditionalHeight;
    final RectF backgroundRect = new RectF();
    final RectF giftButtonRect = new RectF();
    float imageX, imageY, imageWidth, imageHeight;

    StaticLayout giftPremiumTitleLayout;
    private Paint giftReleasedBackgroundPaint;
    Text giftPremiumReleasedText;
    StaticLayout giftPremiumSubtitleLayout;
    private boolean giftPremiumTextUncollapsed = false;
    boolean giftPremiumTextCollapsed = false;
    int giftPremiumTextCollapsedHeight;
    private final AnimatedFloat giftPremiumTextExpandedAnimated;
    private GradientClip giftPremiumTextClip;
    TextLayout giftPremiumText;
    private int giftPremiumTextMoreX, giftPremiumTextMoreY, giftPremiumTextMoreH;
    Text giftPremiumTextMore;

    StaticLayout giftPremiumButtonLayout;
    float giftPremiumButtonWidth;
    boolean buttonClickableAsImage = true;

    private GiftSheet.CardBackground cardBackground;

    private boolean giftRibbonPaintFilterDark;
    private ColorMatrixColorFilter giftRibbonPaintFilter;
    private CornerPathEffect giftRibbonPaintEffect;
    private Path giftRibbonPath;
    private Text giftRibbonText;

    private final Path starsPath = new Path();
    @Nullable
    private StarParticlesView.Drawable starParticlesDrawable;
    private int starsSize;

    private RadialProgressView progressView;
    private float progressToProgress;
    private LoadingDrawable loadingDrawable;

    private boolean imagePressed;
    private boolean textPressed;
    private boolean giftButtonPressed;
    private SpoilerEffect spoilerPressed;
    private boolean isSpoilerRevealing;

    ButtonCardActionLayout(@NonNull ChatButtonCardActionCell cell, int currentAccount, @Nullable Theme.ResourcesProvider resourcesProvider) {
        this.cell = cell;
        this.currentAccount = currentAccount;
        this.resourcesProvider = resourcesProvider;
        this.imageReceiver = cell.getPhotoImage();
        this.giftPremiumTextExpandedAnimated = new AnimatedFloat(cell, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);

        giftTitlePaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16, cell.getResources().getDisplayMetrics()));
        giftSubtitlePaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 15, cell.getResources().getDisplayMetrics()));
        giftTextPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 15, cell.getResources().getDisplayMetrics()));
    }

    /** The sparkles on the button, made with the first card that shows them. */
    @NonNull
    private StarParticlesView.Drawable getStarParticles() {
        if (starParticlesDrawable == null) {
            starParticlesDrawable = new StarParticlesView.Drawable(10);
            starParticlesDrawable.type = 100;
            starParticlesDrawable.isCircle = false;
            starParticlesDrawable.roundEffect = true;
            starParticlesDrawable.useRotate = false;
            starParticlesDrawable.useBlur = true;
            starParticlesDrawable.checkBounds = true;
            starParticlesDrawable.size1 = 1;
            starParticlesDrawable.k1 = starParticlesDrawable.k2 = starParticlesDrawable.k3 = 0.98f;
            starParticlesDrawable.paused = false;
            starParticlesDrawable.speedScale = 0f;
            starParticlesDrawable.minLifeTime = 750;
            starParticlesDrawable.randLifeTime = 750;
            starParticlesDrawable.init();
            starParticlesDrawable.rect.set(giftButtonRect);
            starParticlesDrawable.rect2.set(giftButtonRect);
            starParticlesDrawable.resetPositions();
        }
        return starParticlesDrawable;
    }

    class TextLayout {
        public float x, y;
        public int width;
        public StaticLayout layout;
        public TextPaint paint;
        public List<SpoilerEffect> spoilers = new ArrayList<>();
        public final AtomicReference<Layout> patchedLayout = new AtomicReference<>();
        public AnimatedEmojiSpan.EmojiGroupedSpans emoji;

        public void setText(CharSequence text, TextPaint textPaint, int width) {
            this.paint = textPaint;
            this.width = width;
            layout = new StaticLayout(text, textPaint, width, Layout.Alignment.ALIGN_CENTER, 1.1f, 0.0f, false);
            if (currentMessageObject == null || !currentMessageObject.isSpoilersRevealed) {
                SpoilerEffect.addSpoilers(cell, layout, -1, width, null, spoilers);
            } else if (spoilers != null) {
                spoilers.clear();
            }
            attach();
        }

        public void attach() {
            emoji = AnimatedEmojiSpan.update(AnimatedEmojiDrawable.CACHE_TYPE_MESSAGES, cell, false, emoji, layout);
        }

        public void detach() {
            AnimatedEmojiSpan.release(cell, emoji);
        }
    }

    /** The card's origin in the cell's content, where the cell draws it: the picture's coordinates are the content's. */
    void setOrigin(float x, float y) {
        originX = x;
        originY = y;
    }

    boolean hasButton() {
        return giftPremiumButtonLayout != null;
    }

    boolean showingCancelButton() {
        return false;
    }

    /** The button in the card's coordinates, where the cell lays its ripple out. */
    RectF getButtonRect() {
        return giftButtonRect;
    }

    boolean verifyDrawable(@NonNull Drawable who) {
        return who == loadingDrawable;
    }

    void set(@NonNull MessageObject messageObject, boolean messageIdChanged) {
        if (currentMessageObject != messageObject) {
            // a recycled cell doesn't carry the previous message's loading border over to this one
            loadingDrawable = null;
        }
        currentMessageObject = messageObject;
        newStyle = isNewStyle(messageObject);
        isSpoilerRevealing = false;
        if (giftPremiumText != null && messageIdChanged) {
            giftPremiumText.detach();
            giftPremiumText = null;
            giftPremiumTextUncollapsed = false;
        }
        setImage(messageObject, messageIdChanged);
    }

    /** Whether the card is in the newer layout, with the picture inside the card and the button at its bottom. */
    protected abstract boolean isNewStyle(@NonNull MessageObject messageObject);

    /** Puts the message's picture into the cell's image receiver. */
    protected abstract void setImage(@NonNull MessageObject messageObject, boolean messageIdChanged);

    /** Lays the card's texts and button out with {@link #createGiftPremiumLayouts}; text is the service text the cell laid out above the card. */
    abstract void build(CharSequence text);

    /** The tap on the card's button. */
    protected abstract void onButtonClick(@NonNull MessageObject messageObject, @Nullable ChatActionCell.ChatActionCellDelegate delegate);

    /** The tap on the card's picture, or on the whole card where {@link #isCardPressable} says so. */
    protected abstract void onImageClick(@NonNull MessageObject messageObject, @Nullable ChatActionCell.ChatActionCellDelegate delegate);

    /** A collectible gift's backdrop behind the picture, a tinted button and the text a little higher. */
    protected boolean hasBackdropStyle() {
        return false;
    }

    /** The picture of the newer layout sits 10dp inside its square, where the gift's backdrop shows around it. */
    protected boolean insetsPicture() {
        return false;
    }

    protected float getPictureShiftX() {
        return 0;
    }

    protected boolean hasButtonStars() {
        return false;
    }

    /** Whether a card of the newer layout without a button keeps the button's height. */
    protected boolean reservesButtonSpace() {
        return true;
    }

    /** The texts and the button take the card's whole width instead of an 8dp inset. */
    protected boolean isTextFullWidth() {
        return false;
    }

    /** The button takes no taps and its border shimmers. */
    protected boolean isButtonBusy() {
        return false;
    }

    /** Whether a tap at (x, y), in the card's coordinates, presses the card as its picture. */
    protected boolean isCardPressable(float x, float y) {
        return false;
    }

    /** The card takes every touch on the cell; a tap opens the message it replies to. */
    protected boolean catchesAllTouches() {
        return false;
    }

    /** Touches on what the subclass draws beyond the card, after the card's own. */
    protected boolean onExtraTouch(float x, float y, @NonNull MotionEvent event) {
        return false;
    }

    /** Draws the subclass's marks over the picture. */
    protected void drawPictureOverlay(@NonNull Canvas canvas, @NonNull MessageObject messageObject) {
    }

    /** Draws the card's main text in its own way and returns true, or returns false for the plain text. */
    protected boolean drawMainText(@NonNull Canvas canvas, @NonNull MessageObject messageObject, float x, float y) {
        return false;
    }

    /** The answer buttons under the card, drawn by the list with the cell's other outbound content. */
    void drawBotButtons(@NonNull Canvas canvas) {
    }

    protected float getRectScale(@NonNull MessageObject messageObject) {
        return 1f;
    }

    /** Adjusts giftRectSize and stickerSize after the card was sized by the screen. */
    protected void sizeCard(@NonNull MessageObject messageObject) {
    }

    protected int getPictureRadius() {
        return newStyle ? stickerSize / 2 : 0;
    }

    protected int getImageSize(@NonNull MessageObject messageObject) {
        return newStyle ? dp(78) : stickerSize;
    }

    protected int getTextInset() {
        return 0;
    }

    protected int getTitleSizeDp() {
        return 16;
    }

    protected float getTextSizePx() {
        return dp(13);
    }

    protected int adjustTextWidth(CharSequence text, int textWidth) {
        return textWidth;
    }

    void setCardBackground(@NonNull TL_stars.StarGift gift) {
        if (cardBackground == null) {
            cardBackground = new GiftSheet.CardBackground(cell, resourcesProvider, false);
        }
        cardBackground.setBackdrop(findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class));
        cardBackground.setPattern(findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class));
    }

    /** Loads a gift's sticker into the picture. */
    void setGiftDocument(@NonNull MessageObject messageObject, @NonNull TLRPC.Document document, @Nullable Object parentObject) {
        imageReceiver.setAllowStartLottieAnimation(true);
        SvgHelper.SvgDrawable svgThumb = DocumentObject.getSvgThumb(document, Theme.key_windowBackgroundGray, 0.3f);
        imageReceiver.setAutoRepeat(0);
        imageReceiver.setImage(ImageLocation.getForDocument(document), String.format(Locale.US, "%d_%d_nr_messageId=%d", 160, 160, messageObject.stableId), svgThumb, "tgs", parentObject, 1);
    }

    /** Sizes the card by the screen, before the cell lays its text and the card out. */
    void prepareMeasure() {
        final MessageObject messageObject = currentMessageObject;
        giftRectSize = Math.min((int) (AndroidUtilities.isTablet() ? AndroidUtilities.getMinTabletSide() * 0.6f : AndroidUtilities.displaySize.x * 0.62f - dp(34)), AndroidUtilities.displaySize.y - ActionBar.getCurrentActionBarHeight() - AndroidUtilities.statusBarHeight - dp(64));
        giftRectSize = (int) (giftRectSize * getRectScale(messageObject));
        stickerSize = giftRectSize - dp(106);
        sizeCard(messageObject);
        imageReceiver.setRoundRadius(getPictureRadius());
    }

    @Override
    public boolean replacesText() {
        return true;
    }

    void createGiftPremiumLayouts(CharSequence title, CharSequence subtitle, CharSequence releasedBy, CharSequence text, boolean allowCollapsing, CharSequence button, int ribbonTextDp, CharSequence ribbon, int width, boolean buttonClickableAsImage, boolean hideImage) {
        width -= dp(16) + getTextInset();
        if (title != null) {
            giftTitlePaint.setTextSize(dp(getTitleSizeDp()));
            SpannableStringBuilder titleBuilder = SpannableStringBuilder.valueOf(title);
            titleBuilder.setSpan(new TypefaceSpan(AndroidUtilities.bold()), 0, titleBuilder.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            giftPremiumTitleLayout = new StaticLayout(titleBuilder, giftTitlePaint, width, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
        } else {
            giftPremiumTitleLayout = null;
        }
        if (subtitle != null) {
            giftSubtitlePaint.setTextSize(dp(13));
            giftPremiumSubtitleLayout = new StaticLayout(subtitle, giftSubtitlePaint, width, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
        } else {
            giftPremiumSubtitleLayout = null;
        }
        if (releasedBy != null) {
            giftPremiumReleasedText = new Text(releasedBy, 10);
            giftPremiumReleasedText.paint.linkColor = 0xFFFFFFFF;
        } else {
            giftPremiumReleasedText = null;
        }
        giftTextPaint.setTextSize(getTextSizePx());
        final int textWidth = adjustTextWidth(text, width - dp(12));
        if (text == null) {
            if (giftPremiumText != null) {
                giftPremiumText.detach();
                giftPremiumText = null;
            }
            giftPremiumTextCollapsed = false;
        } else {
            if (giftPremiumText == null) {
                giftPremiumText = new TextLayout();
            }
            try {
                text = Emoji.replaceEmoji(text, giftTextPaint.getFontMetricsInt(), false);
            } catch (Exception ignore) {
            }
            giftPremiumText.setText(text, giftTextPaint, textWidth);
            if (allowCollapsing && giftPremiumText.layout.getLineCount() > 3) {
                giftPremiumTextCollapsed = !giftPremiumTextUncollapsed;
                giftPremiumTextCollapsedHeight = giftPremiumText.layout.getLineBottom(2);
                giftPremiumTextMore = new Text(LocaleController.getString(R.string.Gift2CaptionMore), giftTextPaint.getTextSize() / AndroidUtilities.density, AndroidUtilities.bold());
                giftPremiumTextMoreY = giftPremiumText.layout.getLineBottom(2);
                giftPremiumTextMoreH = giftPremiumTextMoreY - giftPremiumText.layout.getLineTop(2);
                giftPremiumTextMoreX = (int) giftPremiumText.layout.getLineRight(2);
            } else {
                giftPremiumTextCollapsed = false;
                giftPremiumTextExpandedAnimated.set(true, true);
                giftPremiumTextCollapsedHeight = 0;
            }
            if (giftPremiumTextCollapsed) {
                int index = giftPremiumText.layout.getLineEnd(2) - 1;
                giftPremiumText.setText(index >= 0 ? text.subSequence(0, index) : text, giftTextPaint, textWidth);
            }
        }
        if (button != null) {
            SpannableStringBuilder buttonBuilder = SpannableStringBuilder.valueOf(button);
            buttonBuilder.setSpan(new TypefaceSpan(AndroidUtilities.bold()), 0, buttonBuilder.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            giftPremiumButtonLayout = new StaticLayout(buttonBuilder, (TextPaint) cell.getThemedPaint(Theme.key_paint_chatActionText), width, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
            this.buttonClickableAsImage = buttonClickableAsImage && !giftPremiumTextCollapsed;
            giftPremiumButtonWidth = measureLayoutWidth(giftPremiumButtonLayout);
        } else {
            giftPremiumButtonLayout = null;
            this.buttonClickableAsImage = false;
            giftPremiumButtonWidth = 0;
        }
        if (ribbon != null) {
            if (giftRibbonPaintEffect == null) {
                giftRibbonPaintEffect = new CornerPathEffect(dp(5));
            }
            if (giftRibbonPath == null) {
                giftRibbonPath = new Path();
                GiftSheet.RibbonDrawable.fillRibbonPath(giftRibbonPath, 1.35f, false);
            }
            giftRibbonText = new Text(ribbon, ribbonTextDp, AndroidUtilities.bold());
            giftRibbonText.ellipsize(dp(62));
        } else {
            giftRibbonPath = null;
            giftRibbonText = null;
        }
    }

    float measureLayoutWidth(Layout layout) {
        float maxWidth = 0;
        for (int i = 0; i < layout.getLineCount(); i++) {
            int lineWidth = (int) Math.ceil(layout.getLineWidth(i));
            if (lineWidth > maxWidth) {
                maxWidth = lineWidth;
            }
        }
        return maxWidth;
    }

    /** Measures the card under a text laid out at textY with textHeight, in the cell's content. */
    void measure(int textY, int textHeight) {
        this.textY = textY;
        final MessageObject messageObject = currentMessageObject;
        final boolean isGiftChannel = messageObject.type == MessageObject.TYPE_GIFT_PREMIUM_CHANNEL;
        final int imageSize = getImageSize(messageObject);
        final float top = getTop(textY + textHeight);
        float y;
        if (newStyle) {
            y = textY + textHeight + dp(4) + (imageSize > 0 ? (dp(16) * 2 + imageSize) : dp(16)) + (giftPremiumText == null ? 0 : giftPremiumText.layout.getHeight() + dp(4));
        } else {
            y = textY + textHeight + giftRectSize * 0.075f + imageSize + dp(4) + (giftPremiumText == null ? 0 : giftPremiumText.layout.getHeight() + dp(4));
        }
        giftPremiumAdditionalHeight = 0;
        if (giftPremiumTitleLayout != null) {
            y += giftPremiumTitleLayout.getHeight();
            if (giftPremiumTitleLayout.getLineCount() > 1) {
                giftPremiumAdditionalHeight += giftPremiumTitleLayout.getHeight() - giftPremiumTitleLayout.getLineTop(1);
            }
            y += dp(isGiftChannel ? 6 : 0);
            if (giftPremiumSubtitleLayout != null) {
                y += giftPremiumSubtitleLayout.getHeight() + dp(9);
            }
            if (giftPremiumReleasedText != null) {
                y += dp(16 + 8);
            }
        } else {
            y -= dp(12);
            giftPremiumAdditionalHeight -= dp(30);
        }

        int giftTextHeight = giftPremiumText == null ? 0 : giftPremiumText.layout.getHeight();
        if (giftPremiumText == null) {
            giftPremiumAdditionalHeight = 0;
        } else if (giftPremiumSubtitleLayout != null) {
            giftPremiumAdditionalHeight += giftTextHeight + dp(10);
        } else if (messageObject.type == MessageObject.TYPE_GIFT_PREMIUM || messageObject.isStarGiftAction()) {
            giftPremiumAdditionalHeight += giftTextHeight - dp(giftPremiumButtonLayout == null ? 0 : 10);
        } else if (messageObject.type == MessageObject.TYPE_GIFT_STARS) {
            giftPremiumAdditionalHeight += giftTextHeight - dp(20);
        } else if (giftPremiumTextCollapsed) {
            giftPremiumAdditionalHeight += giftTextHeight;
        } else if (giftPremiumText.layout.getLineCount() > 2) {
            giftPremiumAdditionalHeight += (giftPremiumText.layout.getLineBottom(0) - giftPremiumText.layout.getLineTop(0)) * giftPremiumText.layout.getLineCount() - 2;
        }
        if (giftPremiumReleasedText != null) {
            giftPremiumAdditionalHeight += dp(16 + 8);
        }

        giftPremiumAdditionalHeight -= dp(isGiftChannel ? 14 : 0);

        // the older layout centres its button between the texts and the cell's bottom
        final int h = textHeight + giftRectSize + dp(12) + giftPremiumAdditionalHeight + dp(14);

        if (giftPremiumButtonLayout != null) {
            y += (h - y - giftPremiumButtonLayout.getHeight() - dp(8)) / 2f;
            if (messageObject.isStarGiftAction()) {
                y += dp(4);
            }
            float rectX = (giftRectSize - giftPremiumButtonWidth) / 2f;
            giftButtonRect.set(rectX - dp(18), y - dp(8) - top, rectX + giftPremiumButtonWidth + dp(18), y + giftPremiumButtonLayout.getHeight() + dp(8) - top);
        } else {
            giftPremiumAdditionalHeight -= dp(40);
            if (messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                giftPremiumAdditionalHeight -= dp(8);
            }
        }
        if (starParticlesDrawable != null) {
            int sizeInternal = cell.getMeasuredWidth() << 16 + cell.getMeasuredHeight();
            starParticlesDrawable.rect.set(giftButtonRect);
            starParticlesDrawable.rect2.set(giftButtonRect);
            if (starsSize != sizeInternal) {
                starsSize = sizeInternal;
                starParticlesDrawable.resetPositions();
            }
        }

        if (newStyle) {
            backgroundRectHeight = 0;
            backgroundRectHeight += (imageSize > 0 ? (dp(16) * 2 + imageSize) : dp(16));
            if (giftPremiumSubtitleLayout != null) {
                backgroundRectHeight += giftPremiumSubtitleLayout.getHeight() + dp(10);
            }
            if (giftPremiumReleasedText != null) {
                backgroundRectHeight += dp(15);
            }
            backgroundRectHeight += giftTextHeight;
            float rectX = (giftRectSize - giftPremiumButtonWidth) / 2f;
            if (giftPremiumButtonLayout != null) {
                backgroundButtonTop = backgroundRectHeight + dp(7);
                giftButtonRect.set(rectX - dp(18), backgroundButtonTop, rectX + giftPremiumButtonWidth + dp(18), backgroundButtonTop + giftPremiumButtonLayout.getHeight() + dp(8) * 2);
                backgroundRectHeight += dp(4) + giftButtonRect.height();
            } else if (reservesButtonSpace()) {
                giftButtonRect.set(rectX - dp(18), backgroundButtonTop, rectX + giftPremiumButtonWidth + dp(18), backgroundButtonTop + dp(17) + dp(8) * 2);
                backgroundRectHeight += dp(17);
            }
            backgroundRectHeight += dp(15);
        }
        giftButtonRect.inset(dp(5), dp(1));
    }

    @Override
    public float getWidth() {
        return giftRectSize;
    }

    @Override
    public float getHeight() {
        return newStyle ? backgroundRectHeight : giftRectSize + giftPremiumAdditionalHeight;
    }

    @Override
    public float getTop(int textBottom) {
        return textBottom + (newStyle ? dp(4) : dp(12));
    }

    @Override
    public int getBottomPadding() {
        if (newStyle) {
            return dp(6);
        }
        return dp(14) - textY;
    }

    private float expanded() {
        return giftPremiumTextExpandedAnimated.set(!giftPremiumTextCollapsed);
    }

    @Override
    public void getBackgroundRect(@NonNull RectF rect) {
        rect.set(0, 0, giftRectSize, getHeight());
        final MessageObject messageObject = currentMessageObject;
        if (messageObject != null && messageObject.type == MessageObject.TYPE_GIFT_PREMIUM && !giftPremiumTextCollapsed && giftPremiumText != null && giftPremiumTextCollapsedHeight > 0) {
            rect.bottom -= (giftPremiumText.layout.getHeight() - giftPremiumTextCollapsedHeight) * (1f - expanded());
        }
        backgroundRect.set(rect);
    }

    @Override
    public void drawBackground(@NonNull Canvas canvas, @NonNull RectF rect, @NonNull Paint background, @Nullable Paint dim) {
        canvas.drawRoundRect(rect, dp(20), dp(20), background);
    }

    private void setImageCoords(float x, float y, float size) {
        imageX = x;
        imageY = y;
        imageWidth = imageHeight = size;
        imageReceiver.setImageCoords(originX + x, originY + y, size, size);
    }

    private boolean isInsideImage(float x, float y) {
        return imageReceiver.isInsideImage(originX + x, originY + y);
    }

    @Override
    public void attach() {
        if (giftPremiumText != null) {
            giftPremiumText.attach();
        }
        setStarsPaused(false);
    }

    @Override
    public void detach() {
        if (giftPremiumText != null) {
            giftPremiumText.detach();
        }
        setStarsPaused(true);
    }

    private void setStarsPaused(boolean paused) {
        if (starParticlesDrawable == null || paused == starParticlesDrawable.paused) {
            return;
        }
        starParticlesDrawable.paused = paused;
        if (paused) {
            starParticlesDrawable.pausedTime = System.currentTimeMillis();
        } else {
            for (int i = 0; i < starParticlesDrawable.particles.size(); i++) {
                starParticlesDrawable.particles.get(i).lifeTime += System.currentTimeMillis() - starParticlesDrawable.pausedTime;
            }
            cell.invalidate();
        }
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        final MessageObject messageObject = currentMessageObject;
        if (messageObject == null) {
            return;
        }
        final float expanded = expanded();
        getBackgroundRect(backgroundRect);
        // where the cell's text ends, in the card's coordinates: the older layout measures from there
        final float textBottom = -(newStyle ? dp(4) : dp(12));
        int imageSize = stickerSize;
        stickerSize = giftRectSize - dp(106);
        if (newStyle) {
            imageSize = getImageSize(messageObject);
            float x = (giftRectSize - imageSize) / 2f;
            float y = dp(16);
            cell.avatarStoryParams.originalAvatarRect.set(originX + x, originY + y, originX + x + imageSize, originY + y + imageSize);
            if (insetsPicture()) {
                x += dp(10);
                y += dp(10);
                imageSize -= dp(20);
            }
            x += getPictureShiftX();

            setImageCoords(x, y, Math.max(0, imageSize));
            if (insetsPicture()) {
                imageSize += dp(20);
            }
        } else if (messageObject.type == MessageObject.TYPE_GIFT_PREMIUM_CHANNEL) {
            imageSize = (int) (stickerSize * (AndroidUtilities.isTablet() ? 1.0f : 1.2f));
            setImageCoords((giftRectSize - imageSize) / 2f, textBottom + giftRectSize * 0.075f - dp(22), imageSize);
        } else if (messageObject.isStarGiftAction()) {
            setImageCoords((giftRectSize - imageSize) / 2f, textBottom + giftRectSize * 0.075f + dp(2), imageSize);
        } else if (messageObject.type == MessageObject.TYPE_GIFT_STARS) {
            imageSize = (int) (stickerSize * 1.1f);
            if (messageObject.messageOwner != null && !(messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift)) {
                setImageCoords((giftRectSize - imageSize) / 2f, textBottom + giftRectSize * 0.075f - dp(22), imageSize);
            } else {
                setImageCoords((giftRectSize - imageSize) / 2f, textBottom + giftRectSize * 0.075f - dp(12), imageSize);
            }
        } else {
            imageSize = stickerSize;
            setImageCoords((giftRectSize - imageSize) / 2f, textBottom + giftRectSize * 0.075f - dp(4), imageSize);
        }
        final TextPaint textPaint = (TextPaint) cell.getThemedPaint(Theme.key_paint_chatActionText);
        if (textPaint != null) {
            if (giftTitlePaint.getColor() != textPaint.getColor()) {
                giftTitlePaint.setColor(textPaint.getColor());
            }
            if (giftSubtitlePaint.getColor() != textPaint.getColor()) {
                giftSubtitlePaint.setColor(textPaint.getColor());
                giftSubtitlePaint.linkColor = textPaint.getColor();
            }
            if (giftTextPaint.getColor() != textPaint.getColor()) {
                giftTextPaint.setColor(textPaint.getColor());
                giftTextPaint.linkColor = textPaint.getColor();
            }
        }

        drawPicture(canvas, messageObject);
        drawTexts(canvas, messageObject, imageSize, textBottom, expanded);
        drawButton(canvas, messageObject);
        drawRibbon(canvas);
    }

    private void drawPicture(@NonNull Canvas canvas, @NonNull MessageObject messageObject) {
        if (cardBackground != null && hasBackdropStyle()) {
            cardBackground.setBounds(
                (int) (imageX - dp(10 + GiftSheet.CardBackground.PADDING_HORIZONTAL_DP)),
                (int) (imageY - dp(10 + GiftSheet.CardBackground.PADDING_VERTICAL_DP)),
                (int) (imageX + imageWidth + dp(10 + GiftSheet.CardBackground.PADDING_HORIZONTAL_DP)),
                (int) (imageY + imageHeight + dp(10 + GiftSheet.CardBackground.PADDING_VERTICAL_DP))
            );
            cardBackground.draw(canvas);
        }
        drawPictureImage(canvas, messageObject);
        drawPictureOverlay(canvas, messageObject);
    }

    /** Draws the picture; the image receiver keeps the cell's content coordinates. */
    protected void drawPictureImage(@NonNull Canvas canvas, @NonNull MessageObject messageObject) {
        canvas.save();
        canvas.translate(-originX, -originY);
        imageReceiver.draw(canvas);
        canvas.restore();
    }

    private void drawTexts(@NonNull Canvas canvas, @NonNull MessageObject messageObject, int imageSize, float textBottom, float expanded) {
        final float x = isTextFullWidth() ? 0 : dp(8);
        float y;
        if (newStyle) {
            y = imageSize > 0 ? (dp(16) * 2 + imageSize) : dp(16);
        } else {
            y = textBottom + giftRectSize * 0.075f + stickerSize + dp(4);
            if (messageObject.isStarGiftAction()) {
                y += dp(12);
            } else if (messageObject.type == MessageObject.TYPE_GIFT_STARS) {
                y -= dp(3.66f);
            }
        }
        if (hasBackdropStyle()) {
            y -= dp(3.66f);
        }

        final float sy = y;
        canvas.save();
        canvas.translate(x, y);
        if (giftPremiumTitleLayout != null) {
            canvas.save();
            canvas.translate((giftRectSize - dp(16) - giftPremiumTitleLayout.getWidth()) / 2f, 0);
            giftPremiumTitleLayout.draw(canvas);
            canvas.restore();
            y += giftPremiumTitleLayout.getHeight();
            if (giftPremiumSubtitleLayout != null) {
                canvas.save();
                canvas.translate((giftRectSize - dp(16) - giftPremiumSubtitleLayout.getWidth()) / 2f, giftPremiumTitleLayout.getHeight() + dp(4));
                giftPremiumSubtitleLayout.draw(canvas);
                canvas.restore();
                y += giftPremiumSubtitleLayout.getHeight() + dp(10);
            }
            y += dp(messageObject.type == MessageObject.TYPE_GIFT_PREMIUM_CHANNEL ? 6 : 0);
        } else {
            y -= dp(4);
        }
        canvas.restore();

        if (giftPremiumTitleLayout != null && giftPremiumReleasedText != null) {
            final float _w = giftPremiumReleasedText.getWidth() + dp(12);
            final float _x = x + (giftRectSize - dp(16) - _w) / 2f;
            final float _cy = sy + giftPremiumTitleLayout.getHeight() + dp(2 + 4 + 8);
            if (giftReleasedBackgroundPaint == null) {
                giftReleasedBackgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            }
            giftReleasedBackgroundPaint.setColor(Theme.isCurrentThemeDark() ? 0x10FFFFFF : 0x10000000);
            AndroidUtilities.rectTmp.set(_x, _cy - dp(8), _x + _w, _cy + dp(8));
            canvas.drawRoundRect(AndroidUtilities.rectTmp, dp(8), dp(8), giftReleasedBackgroundPaint);
            giftPremiumReleasedText
                .draw(canvas, _x + dp(6), _cy, 0xCCFFFFFF, 1.0f);
            y += dp(16 + 8);
        }

        y += dp(4);
        if (messageObject.type == MessageObject.TYPE_GIFT_PREMIUM) {
            y += dp(2);
        }
        canvas.save();
        canvas.translate(x, y);
        if (!drawMainText(canvas, messageObject, x, y) && giftPremiumText != null) {
            float h = giftPremiumText.layout.getHeight();
            if (expanded < 1) {
                h = AndroidUtilities.lerp(giftPremiumTextCollapsedHeight, h, expanded);
                AndroidUtilities.rectTmp.set(0, -dp(20), cell.getWidth(), h);
                canvas.saveLayerAlpha(AndroidUtilities.rectTmp, 0xFF, Canvas.ALL_SAVE_FLAG);
            } else {
                canvas.save();
            }
            canvas.translate((giftRectSize - dp(16) - giftPremiumText.layout.getWidth()) / 2f, 0);
            giftPremiumText.x = x + (giftRectSize - dp(16) - giftPremiumText.layout.getWidth()) / 2f;
            giftPremiumText.y = y;
            SpoilerEffect.renderWithRipple(cell, false, giftPremiumText.paint.getColor(), 0, giftPremiumText.patchedLayout, 1, giftPremiumText.layout, giftPremiumText.spoilers, canvas, false);
            AnimatedEmojiSpan.drawAnimatedEmojis(canvas, giftPremiumText.layout, giftPremiumText.emoji, 0, null, 0, 0, 0, 1f, cell.getAdaptiveEmojiColorFilter(giftTextPaint.getColor()));
            if (expanded < 1 && giftPremiumTextMore != null) {
                canvas.save();

                if (giftPremiumTextClip == null) {
                    giftPremiumTextClip = new GradientClip();
                }
                canvas.translate(-(giftRectSize - dp(16) - giftPremiumText.layout.getWidth()) / 2f, 0);
                AndroidUtilities.rectTmp.set(giftPremiumTextMoreX - giftPremiumTextMore.getCurrentWidth() + dp(8), giftPremiumTextMoreY - giftPremiumTextMoreH - dp(6), giftPremiumTextMoreX + dp(6), giftPremiumTextMoreY);
                giftPremiumTextClip.clipOut(canvas, AndroidUtilities.rectTmp, 1f - expanded);
                AndroidUtilities.rectTmp.set(giftPremiumTextMoreX - giftPremiumTextMore.getCurrentWidth() - dp(16), giftPremiumTextMoreY - giftPremiumTextMoreH - dp(6), giftPremiumTextMoreX - giftPremiumTextMore.getCurrentWidth() + dp(8), giftPremiumTextMoreY);
                giftPremiumTextClip.draw(canvas, AndroidUtilities.rectTmp, GradientClip.RIGHT, 1f - expanded);

                AndroidUtilities.rectTmp.set(0, h - dp(12), cell.getWidth(), h);
                float expX = 1f - expanded;
                giftPremiumTextClip.draw(canvas, AndroidUtilities.rectTmp, GradientClip.BOTTOM, 4 * expX * (1 - expX));

                canvas.restore();
            }
            canvas.restore();

            if (expanded < 1 && giftPremiumTextMore != null) {
                giftPremiumTextMore.draw(canvas, giftPremiumTextMoreX - giftPremiumTextMore.getCurrentWidth() + dp(5), giftPremiumTextMoreY - giftPremiumTextMoreH / 2f - dp(1), giftPremiumText.paint.getColor(), 1f - expanded);
            }
        }
        canvas.restore();
    }

    private void drawButton(@NonNull Canvas canvas, @NonNull MessageObject messageObject) {
        cell.setServiceFillOrigin(originX, originY);

        final float S = cell.getBounce().getScale(0.02f);
        canvas.save();
        canvas.scale(S, S, giftButtonRect.centerX(), giftButtonRect.centerY());

        if (giftPremiumButtonLayout != null) {
            canvas.drawRoundRect(giftButtonRect, dp(15), dp(15), cell.getServicePaint(ServiceType.ACTION_SELECTED, 1f));
            final Paint dimPaint = cell.getDimPaint();
            if (dimPaint != null) {
                canvas.drawRoundRect(giftButtonRect, dp(15), dp(15), dimPaint);
            }

            if (hasBackdropStyle()) {
                final boolean isDark = resourcesProvider != null ? resourcesProvider.isDark() : Theme.isCurrentThemeDark();
                backdropTintPaint.setColor(isDark ? 0x24FFFFFF : 0x10000000);
                canvas.drawRoundRect(giftButtonRect, dp(15), dp(15), backdropTintPaint);
            }

            if (hasButtonStars()) {
                starsPath.rewind();
                starsPath.addRoundRect(giftButtonRect, dp(16), dp(16), Path.Direction.CW);
                canvas.save();
                canvas.clipPath(starsPath);

                final StarParticlesView.Drawable stars = getStarParticles();
                stars.onDraw(canvas);
                if (!stars.paused) {
                    cell.invalidate();
                }
                canvas.restore();
            } else {
                cell.invalidate();
            }
        }

        if (messageObject.settingAvatar && progressToProgress != 1f) {
            progressToProgress += 16 / 150f;
        } else if (!messageObject.settingAvatar && progressToProgress != 0) {
            progressToProgress -= 16 / 150f;
        }
        progressToProgress = Utilities.clamp(progressToProgress, 1f, 0f);
        if (progressToProgress != 0) {
            if (progressView == null) {
                progressView = new RadialProgressView(cell.getContext());
            }
            int rad = dp(16);
            canvas.save();
            canvas.scale(progressToProgress, progressToProgress, giftButtonRect.centerX(), giftButtonRect.centerY());
            progressView.setSize(rad);
            progressView.setProgressColor(Theme.getColor(Theme.key_chat_serviceText));
            progressView.draw(canvas, giftButtonRect.centerX(), giftButtonRect.centerY());
            canvas.restore();
        }
        if (progressToProgress != 1f && giftPremiumButtonLayout != null) {
            canvas.save();
            float s = 1f - progressToProgress;
            canvas.scale(s, s, giftButtonRect.centerX(), giftButtonRect.centerY());
            canvas.translate(isTextFullWidth() ? 0 : dp(8), giftButtonRect.top + dp(7));
            canvas.translate((giftRectSize - dp(16) - giftPremiumButtonLayout.getWidth()) / 2f, 0);
            giftPremiumButtonLayout.draw(canvas);
            canvas.restore();
        }

        if (messageObject.flickerLoading || isButtonBusy()) {
            if (loadingDrawable == null) {
                loadingDrawable = new LoadingDrawable(resourcesProvider);
                loadingDrawable.setCallback(cell);
                loadingDrawable.setGradientScale(2f);
                loadingDrawable.setAppearByGradient(true);
                loadingDrawable.setColors(
                    Theme.multAlpha(Color.WHITE, .08f),
                    Theme.multAlpha(Color.WHITE, .2f),
                    Theme.multAlpha(Color.WHITE, .2f),
                    Theme.multAlpha(Color.WHITE, .7f)
                );
                loadingDrawable.strokePaint.setStrokeWidth(dp(1));
            }
            loadingDrawable.resetDisappear();
            loadingDrawable.setBounds(giftButtonRect);
            loadingDrawable.setRadiiDp(16);
            loadingDrawable.draw(canvas);
        } else if (loadingDrawable != null) {
            loadingDrawable.setBounds(giftButtonRect);
            loadingDrawable.setRadiiDp(16);
            loadingDrawable.disappear();
            loadingDrawable.draw(canvas);
            if (loadingDrawable.isDisappeared()) {
                loadingDrawable.reset();
            }
        }

        canvas.restore();
    }

    private void drawRibbon(@NonNull Canvas canvas) {
        if (giftRibbonPath == null || giftRibbonText == null) {
            return;
        }
        final float tx = giftRectSize - dp(65) + dp(2);
        final float ty = -dp(2);
        cell.setServiceFillOrigin(originX + tx, originY + ty);
        final Paint backgroundPaint = cell.getServicePaint(ServiceType.ACTION, 1f);
        canvas.save();
        canvas.translate(tx, ty);

        ColorFilter wasColorFilter = backgroundPaint.getColorFilter();
        PathEffect wasPathEffect = backgroundPaint.getPathEffect();
        final boolean isDark = resourcesProvider != null ? resourcesProvider.isDark() : Theme.isCurrentThemeDark();
        if (giftRibbonPaintFilter == null || giftRibbonPaintFilterDark != isDark) {
            ColorMatrix colorMatrix = new ColorMatrix();
            AndroidUtilities.adjustBrightnessColorMatrix(colorMatrix, isDark ? +.10f : -.08f);
            AndroidUtilities.adjustSaturationColorMatrix(colorMatrix, isDark ? +.15f : +.10f);
            giftRibbonPaintFilter = new ColorMatrixColorFilter(colorMatrix);
            giftRibbonPaintFilterDark = isDark;
        }
        backgroundPaint.setColorFilter(giftRibbonPaintFilter);
        backgroundPaint.setPathEffect(giftRibbonPaintEffect);
        canvas.drawPath(giftRibbonPath, backgroundPaint);
        backgroundPaint.setColorFilter(wasColorFilter);
        backgroundPaint.setPathEffect(wasPathEffect);
        canvas.rotate(45, dp(40.43f), dp(24.56f));
        giftRibbonText.draw(canvas, dp(40.43f) - giftRibbonText.getCurrentWidth() / 2f, dp(26f), 0xFFFFFFFF, 1f);
        canvas.restore();
    }

    private void expandText(int extraScroll) {
        final int dy = giftPremiumText.layout.getHeight() - giftPremiumTextCollapsedHeight;
        giftPremiumTextUncollapsed = true;
        final ChatActionCell.ChatActionCellDelegate delegate = cell.getDelegate();
        if (delegate != null) {
            delegate.forceUpdate(cell, false);
            if (cell.getParent() instanceof RecyclerListView) {
                ((RecyclerListView) cell.getParent()).smoothScrollBy(0, dy + extraScroll);
            }
        }
    }

    private void setButtonPressed(boolean pressed) {
        cell.rippleView.setPressed(giftButtonPressed = pressed);
        cell.getBounce().setPressed(pressed);
    }

    @Override
    public boolean onTouchEvent(float viewX, float viewY, @NonNull MotionEvent event) {
        final MessageObject messageObject = currentMessageObject;
        if (messageObject == null) {
            return false;
        }
        final float x = event.getX() - viewX;
        final float y = event.getY() - viewY;
        final ChatActionCell.ChatActionCellDelegate delegate = cell.getDelegate();
        boolean result = false;

        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            if (delegate != null) {
                if (isInsideImage(x, y)) {
                    imagePressed = true;
                    result = true;
                }
                if (isCardPressable(x, y)) {
                    imagePressed = true;
                    result = true;
                }
                if (giftPremiumText != null && giftPremiumTextCollapsed) {
                    AndroidUtilities.rectTmp.set(giftPremiumText.x, giftPremiumText.y, giftPremiumText.x + giftPremiumText.layout.getWidth(), giftPremiumText.y + giftPremiumText.layout.getHeight());
                    if (AndroidUtilities.rectTmp.contains(x, y)) {
                        textPressed = true;
                        result = true;
                    }
                }
                if (giftPremiumButtonLayout != null && !isButtonBusy() && (giftButtonRect.contains(x, y) || buttonClickableAsImage && backgroundRect.contains(x, y))) {
                    setButtonPressed(true);
                    result = true;
                }
                if (!result && catchesAllTouches()) {
                    textPressed = true;
                    result = true;
                }
                if (result) {
                    cell.startCardLongPress();
                }
            }
        } else {
            if (event.getAction() != MotionEvent.ACTION_MOVE) {
                cell.cancelCardLongPress();
            }
            if (textPressed) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_UP:
                        cell.rippleView.setPressed(textPressed = false);
                        cell.getBounce().setPressed(false);
                        if (delegate != null && messageObject.replyMessageObject != null && catchesAllTouches()) {
                            delegate.didPressReplyMessage(cell, messageObject.getReplyMsgId());
                        } else if (giftPremiumTextCollapsed && !giftPremiumTextUncollapsed && giftPremiumText != null) {
                            expandText(dp(24));
                            return true;
                        }
                        break;
                    case MotionEvent.ACTION_CANCEL:
                        textPressed = false;
                        cell.getBounce().setPressed(false);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (giftPremiumText == null || !giftPremiumTextCollapsed) {
                            textPressed = false;
                            result = true;
                        } else {
                            AndroidUtilities.rectTmp.set(giftPremiumText.x, giftPremiumText.y, giftPremiumText.x + giftPremiumText.layout.getWidth(), giftPremiumText.y + giftPremiumText.layout.getHeight());
                            if (!AndroidUtilities.rectTmp.contains(x, y)) {
                                textPressed = false;
                                result = true;
                            }
                        }
                        break;
                }
            } else if (giftButtonPressed) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_UP:
                        imagePressed = false;
                        setButtonPressed(false);
                        onButtonClick(messageObject, delegate);
                        break;
                    case MotionEvent.ACTION_CANCEL:
                        imagePressed = false;
                        setButtonPressed(false);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (!(giftButtonRect.contains(x, y) || backgroundRect.contains(x, y))) {
                            setButtonPressed(false);
                        }
                        break;
                }
            } else if (imagePressed) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_UP:
                        imagePressed = false;
                        if (giftPremiumTextCollapsed && !giftPremiumTextUncollapsed && giftPremiumText != null) {
                            expandText(dp(16));
                            return true;
                        }
                        onImageClick(messageObject, delegate);
                        break;
                    case MotionEvent.ACTION_CANCEL:
                        imagePressed = false;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (newStyle) {
                            if (!backgroundRect.contains(x, y)) {
                                imagePressed = false;
                            }
                        } else {
                            if (!isInsideImage(x, y)) {
                                imagePressed = false;
                            }
                        }
                        break;
                }
            }
        }
        if (!result && (event.getAction() == MotionEvent.ACTION_DOWN || spoilerPressed != null && event.getAction() == MotionEvent.ACTION_UP)) {
            result = checkSpoilers(x, y, event);
        }
        if (!result) {
            result = onExtraTouch(x, y, event);
        }
        return result;
    }

    private boolean checkSpoilers(float x, float y, @NonNull MotionEvent event) {
        if (giftPremiumText == null || giftPremiumText.spoilers == null || giftPremiumText.spoilers.isEmpty() || isSpoilerRevealing) {
            return false;
        }
        for (SpoilerEffect eff : giftPremiumText.spoilers) {
            if (eff.getBounds().contains((int) (x - giftPremiumText.x), (int) (y - giftPremiumText.y))) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    spoilerPressed = eff;
                } else if (eff == spoilerPressed) {
                    isSpoilerRevealing = true;
                    final TextLayout text = giftPremiumText;
                    spoilerPressed.setOnRippleEndCallback(() -> cell.post(() -> {
                        isSpoilerRevealing = false;
                        cell.getMessageObject().isSpoilersRevealed = true;
                        if (text.spoilers != null) {
                            text.spoilers.clear();
                        }
                        cell.invalidate();
                    }));
                    float width = text.layout.getWidth(), height = text.layout.getHeight();
                    float rad = (float) Math.sqrt(Math.pow(width, 2) + Math.pow(height, 2));
                    spoilerPressed.startRipple((int) (x - text.x), (int) (y - text.y), rad);
                    cell.invalidate();
                }
                return true;
            }
        }
        return false;
    }
}
