package org.telegram.ui.Cells;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.StaticLayoutEx;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.NewsAds;

import java.util.ArrayList;

/**
 * [NEWS-ADS] A sponsored post in the News feed. Three trial designs (Post, Card, Banner), each with a compact and an
 * expanded layout; {@link #setProgress} interpolates every element between the two, as FeedItemCell does, so the
 * feed's mode switch morphs the ad together with the posts around it. Expanded, the ad has its button (under the
 * picture, or laid on it over a frosted strip of it) and, for some ads, a set of choices.
 */
public class FeedAdCell extends View implements ItemOptions.ScrimView {

    public interface Host {
        /** 0 compact, 1 expanded, in between while the feed morphs. */
        float getAdProgress();
    }

    public static final int PART_ROW = 0, PART_LABEL = 1, PART_BUTTON = 2, PART_INLINE = 10;

    public static class Style {
        public int design = NewsAds.DESIGN_POST, button = NewsAds.BUTTON_BELOW;
        public String label = "Ad";
        public boolean labelBold = true, labelDots = true;

        @Override public boolean equals(Object o) {
            if (!(o instanceof Style)) return false;
            Style s = (Style) o;
            return design == s.design && button == s.button && labelBold == s.labelBold && labelDots == s.labelDots && TextUtils.equals(label, s.label);
        }

        @Override public int hashCode() {
            return design * 31 + button * 7 + (labelBold ? 1 : 0) + (labelDots ? 2 : 0) + label.hashCode();
        }
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final ImageReceiver avatar = new ImageReceiver(this), image = new ImageReceiver(this);
    private final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG),
        previewPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG),
        buttonPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), inlinePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), domainPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF(), imageRect = new RectF();
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    {
        rimPaint.setStyle(Paint.Style.STROKE);
    }
    private final Path clip = new Path();
    private final Drawable external;

    private Host host;
    private NewsAds.Ad ad;
    private Style style = new Style();
    private float imageAspect = 1.5f;
    private boolean hasImage, needDivider, drawingScrim, scrimHidden;
    private float progress;
    private Bitmap blurred;

    // Both layouts, from the last measure.
    private final Geo c = new Geo(), e = new Geo();
    private StaticLayout preview, body;
    private CharSequence name = "";
    private CharSequence[] inlineTexts = new CharSequence[0];
    private float labelWidth, buttonWidth;
    // The name's room in each layout (unscaled); the morph ellipsizes it at the room in between.
    private float nameMaxC, nameMaxE, nameDrawnMax = -1;

    private static class Geo {
        final RectF avatar = new RectF(), image = new RectF(), card = new RectF(), button = new RectF();
        RectF[] inline = new RectF[0];
        float nameX, nameCY, nameScale = 1f, labelX, labelCY, textX, textY, dividerX;
        float imageRadiusTop, imageRadiusBottom;
        int height;
    }

    public FeedAdCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        namePaint.setTypeface(AndroidUtilities.bold());
        namePaint.setTextSize(dp(15));
        labelPaint.setTextSize(dp(12));
        previewPaint.setTextSize(dp(15));
        bodyPaint.setTextSize(dp(16));
        buttonPaint.setTypeface(AndroidUtilities.bold());
        buttonPaint.setTextSize(dp(15));
        inlinePaint.setTypeface(AndroidUtilities.bold());
        inlinePaint.setTextSize(dp(14));
        domainPaint.setTextSize(dp(14));
        external = ContextCompat.getDrawable(context, R.drawable.mini_external_link).mutate();
        // Emoji drawn in the texts arrive after the first frame: redraw then.
        org.telegram.messenger.NotificationCenter.listenEmojiLoading(this);
    }

    public void setHost(Host host) {
        this.host = host;
    }

    public NewsAds.Ad getAd() {
        return ad;
    }

    public Style getStyle() {
        return style;
    }

    public void set(NewsAds.Ad ad, Style style) {
        boolean same = this.ad == ad;
        this.ad = ad;
        this.style = style;
        if (!same) {
            TLGen_SponsoredMessage message = ad.message;
            AvatarDrawable placeholder = new AvatarDrawable();
            placeholder.setInfo(ad.id, ad.name, null);
            // The ad's photo is its avatar; its media (a photo, or a video's poster) is the picture.
            TLRPC.PhotoSize avatarSize = message.photo != null ? FileLoader.getClosestPhotoSizeWithSize(message.photo.sizes, dp(48), true, null, true) : null;
            if (avatarSize != null) {
                TLRPC.PhotoSize small = FileLoader.getClosestPhotoSizeWithSize(message.photo.sizes, 40);
                avatar.setImage(ImageLocation.getForPhoto(avatarSize, message.photo), "48_48",
                    small != null && small != avatarSize ? ImageLocation.getForPhoto(small, message.photo) : null, "48_48_b",
                    placeholder, 0, null, message, 0);
            } else {
                avatar.setImageBitmap(placeholder);
            }
            hasImage = setPicture(message.media, message);
            blurred = null;
        }
        labelPaint.setTypeface(style.labelBold ? AndroidUtilities.bold() : Typeface.DEFAULT);
        int count = ad.inline != null ? ad.inline.length : 0;
        inlineTexts = new CharSequence[count];
        for (int i = 0; i < count; i++) inlineTexts[i] = Emoji.replaceEmoji(ad.inline[i], inlinePaint.getFontMetricsInt(), false);
        setContentDescription(style.label + ", " + ad.name + ", " + ad.text);
        syncProgress();
        requestLayout();
        invalidate();
    }

    /** The ad's picture: its photo, or a video's (or a file's) poster. False when it has none. */
    private boolean setPicture(TLRPC.MessageMedia media, Object parent) {
        TLRPC.Photo photo = media != null ? media.photo : null;
        TLRPC.Document document = media != null ? media.document : null;
        ArrayList<TLRPC.PhotoSize> sizes = photo != null ? photo.sizes : document != null ? document.thumbs : null;
        TLRPC.PhotoSize size = sizes != null ? FileLoader.getClosestPhotoSizeWithSize(sizes, AndroidUtilities.getPhotoSize()) : null;
        if (size == null || size instanceof TLRPC.TL_photoStrippedSize) {
            image.setImageBitmap((Bitmap) null);
            return false;
        }
        int w = size.w, h = size.h;
        if (document != null) {
            for (TLRPC.DocumentAttribute attribute : document.attributes) {
                if ((attribute instanceof TLRPC.TL_documentAttributeVideo || attribute instanceof TLRPC.TL_documentAttributeImageSize) && attribute.w > 0 && attribute.h > 0) {
                    w = attribute.w;
                    h = attribute.h;
                }
            }
        }
        imageAspect = w > 0 && h > 0 ? w / (float) h : 1.5f;
        Drawable placeholder = ImageLoader.createStripedBitmap(sizes);
        TLRPC.PhotoSize small = FileLoader.getClosestPhotoSizeWithSize(sizes, 40);
        ImageLocation location = photo != null ? ImageLocation.getForPhoto(size, photo) : ImageLocation.getForDocument(size, document);
        ImageLocation smallLocation = small == null || small == size ? null : photo != null ? ImageLocation.getForPhoto(small, photo) : ImageLocation.getForDocument(small, document);
        image.setImage(location, null, smallLocation, "b", placeholder, 0, null, parent, 0);
        return true;
    }

    private boolean buttonOnPhoto() {
        return hasImage && (style.button == NewsAds.BUTTON_PHOTO_PILL || style.button == NewsAds.BUTTON_PHOTO_BAR || style.button == NewsAds.BUTTON_PHOTO_ISLANDS);
    }

    /** No button at all: the whole ad is the link. */
    private boolean noButton() {
        return style.button == NewsAds.BUTTON_NONE;
    }

    public void syncProgress() {
        if (host != null) setProgress(host.getAdProgress());
    }

    public void setProgress(float value) {
        value = Math.max(0f, Math.min(1f, value));
        if (progress == value) return;
        progress = value;
        requestLayout();
        invalidate();
    }

    public int getMorphHeight() {
        return Math.round(lerp(c.height, e.height, progress) * (1f - collapse));
    }

    // [NEWS-ADS] A hidden ad closes its gap: its row shrinks to nothing before it leaves the list.
    private float collapse;

    public void setCollapse(float value) {
        if (collapse == value) return;
        collapse = value;
        requestLayout();
    }

    /** [NEWS-MORPH] The height at a progress, unrounded: the list places rows by it to the sub-pixel. */
    public float getHeightAt(float progress) {
        return lerp(c.height, e.height, Math.max(0f, Math.min(1f, progress))) * (1f - collapse);
    }

    public float getProgress() {
        return progress;
    }

    /** What a tap at a point of the cell hits: the label (what's this), the button, a choice, or the row. */
    public int getPartAt(float x, float y) {
        float p = progress;
        float lx = lerp(c.labelX, e.labelX, p), ly = lerp(c.labelCY, e.labelCY, p);
        rect.set(lx - dp(8), ly - dp(16), lx + labelWidth + dp(8), ly + dp(16));
        if (rect.contains(x, y)) return PART_LABEL;
        if (p > .5f && !noButton()) {
            currentButton(rect, p);
            if (rect.contains(x, y) || buttonOnPhoto() && style.button == NewsAds.BUTTON_PHOTO_ISLANDS && domainRect.contains(x, y)) return PART_BUTTON;
            for (int i = 0; i < e.inline.length; i++) {
                lerpRect(rect, c.inline[i], e.inline[i], p);
                if (rect.contains(x, y)) return PART_INLINE + i;
            }
        }
        return PART_ROW;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        avatar.onAttachedToWindow();
        image.onAttachedToWindow();
        syncProgress();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        avatar.onDetachedFromWindow();
        image.onDetachedFromWindow();
    }

    // MARK: layouts

    private StaticLayout layout(CharSequence text, TextPaint paint, int width, int maxLines, int line) {
        width = Math.max(1, width);
        float spacing = Math.max(0, dp(line) - paint.getFontSpacing());
        CharSequence emoji = Emoji.replaceEmoji(text, paint.getFontMetricsInt(), false);
        return StaticLayoutEx.createStaticLayout(emoji, paint, width, Layout.Alignment.ALIGN_NORMAL, 1f, spacing, false,
            TextUtils.TruncateAt.END, width, maxLines);
    }

    private float imageHeight(float width, float maxRatio, int maxDp) {
        return Math.min(width / imageAspect, Math.min(width * maxRatio, dp(maxDp)));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        if (ad == null) {
            setMeasuredDimension(w, 0);
            return;
        }
        // Three small dots inside the label on its right (as the search's ads): the ad's menu.
        labelWidth = labelPaint.measureText(style.label) + dp(14) + (style.labelDots ? dp(10) : 0);
        buttonWidth = buttonPaint.measureText(ad.button) + dp(4 + 16);
        nameDrawnMax = -1;
        int count = inlineTexts.length;
        if (e.inline.length != count) {
            e.inline = new RectF[count];
            c.inline = new RectF[count];
            for (int i = 0; i < count; i++) {
                e.inline[i] = new RectF();
                c.inline[i] = new RectF();
            }
        }
        if (style.design == NewsAds.DESIGN_CARD) measureCard(w);
        else if (style.design == NewsAds.DESIGN_BANNER) measureBanner(w);
        else measurePost(w);
        setMeasuredDimension(w, Math.round(lerp(c.height, e.height, progress) * (1f - collapse)));
    }

    /**
     * Under the expanded text (and a picture in the column): the choices, two per row, then the button unless it is
     * laid on the picture. Their compact places are flat lines at the bottom of the compact row. Returns the bottom.
     */
    private float stackActions(float left, float right, float y) {
        int count = e.inline.length;
        for (int i = 0; i < count; i++) {
            int row = i / 2;
            boolean alone = i == count - 1 && i % 2 == 0;
            float half = (right - left - dp(8)) / 2f;
            float l = alone ? left : left + (i % 2) * (half + dp(8));
            float r = alone ? right : l + half;
            float top = y + dp(10) + row * dp(40 + 8);
            e.inline[i].set(l, top, r, top + dp(40));
        }
        if (count > 0) y = e.inline[count - 1].bottom;
        if (!buttonOnPhoto() && !noButton()) {
            e.button.set(left, y + dp(10), right, y + dp(10 + 40));
            y = e.button.bottom;
        }
        return y;
    }

    private void flattenActions(float bottom) {
        for (int i = 0; i < e.inline.length; i++) c.inline[i].set(e.inline[i].left, bottom, e.inline[i].right, bottom);
        c.button.set(e.button.left, bottom, e.button.right, bottom);
    }

    /** Post: the feed post's own grammar. A 16dp avatar, name and label, three lines and a thumbnail; expanded, the post with its picture, choices and a button. */
    private void measurePost(int w) {
        int textW = w - (hasImage ? dp(40 + 72) : dp(25));
        preview = layout(ad.text, previewPaint, textW, 3, 19);
        int lines = Math.max(1, preview.getLineCount());
        c.height = Math.max(dp(42 + 19 * lines), hasImage ? dp(94) : 0);
        c.avatar.set(dp(14), dp(10), dp(14 + 16), dp(10 + 16));
        c.nameScale = 13f / 15f;
        c.nameX = dp(36);
        c.nameCY = dp(18);
        c.textX = dp(14);
        c.textY = dp(31);
        c.image.set(w - dp(11 + 72), dp(10), w - dp(11), dp(82));
        c.imageRadiusTop = c.imageRadiusBottom = dp(8);
        c.dividerX = dp(14);

        int column = w - dp(74);
        body = layout(ad.text, bodyPaint, column, 40, 21);
        e.avatar.set(dp(14), dp(12), dp(50), dp(48));
        e.nameScale = 1f;
        e.nameX = dp(60);
        e.nameCY = dp(22);
        e.textX = dp(60);
        e.textY = dp(36);
        float bottom = e.textY + body.getHeight();
        if (hasImage) {
            float ih = imageHeight(column, 1.25f, 420);
            e.image.set(dp(60), bottom + dp(10), dp(60) + column, bottom + dp(10) + ih);
            bottom = e.image.bottom;
        } else {
            e.image.set(c.image);
        }
        e.imageRadiusTop = e.imageRadiusBottom = dp(10);
        bottom = stackActions(dp(60), dp(60) + column, bottom);
        e.height = (int) bottom + dp(14);
        e.dividerX = dp(60);
        flattenActions(c.height - dp(4));

        // The label rides beside the name in both layouts.
        nameMaxC = (textW - dp(28) - labelWidth) / c.nameScale;
        nameMaxE = column - labelWidth - dp(8);
        c.labelX = c.nameX + nameWidth(nameMaxC) * c.nameScale + dp(6);
        e.labelX = e.nameX + nameWidth(nameMaxE) + dp(8);
        c.labelCY = c.nameCY;
        e.labelCY = e.nameCY;
    }

    /** Card: an island of its own among the posts, its avatar, label and text inside; expanded, the picture tops the card. */
    private void measureCard(int w) {
        int m = dp(12), pad = dp(14), top = dp(6);
        float cw = w - 2 * m;
        int imageSide = dp(56);
        int textW = (int) (cw - pad - dp(40 + 12) - pad - (hasImage ? imageSide + dp(12) : 0));
        preview = layout(ad.text, previewPaint, textW, 2, 19);
        float inner = Math.max(dp(40), dp(22) + preview.getHeight());
        if (hasImage) inner = Math.max(inner, imageSide);
        c.height = (int) (top + pad + inner + pad + top);
        c.card.set(m, top, w - m, c.height - top);
        c.avatar.set(m + pad, top + pad, m + pad + dp(40), top + pad + dp(40));
        c.nameScale = 1f;
        c.nameX = c.avatar.right + dp(12);
        c.nameCY = top + pad + dp(10);
        c.textX = c.nameX;
        c.textY = top + pad + dp(22);
        c.image.set(w - m - pad - imageSide, top + pad, w - m - pad, top + pad + imageSide);
        c.imageRadiusTop = c.imageRadiusBottom = dp(10);

        float y = top;
        if (hasImage) {
            float ih = imageHeight(cw, .75f, 300);
            e.image.set(m, top, w - m, top + ih);
            y += ih;
        } else {
            e.image.set(c.image);
        }
        e.imageRadiusTop = dp(16);
        e.imageRadiusBottom = 0;
        y += pad;
        e.avatar.set(m + pad, y, m + pad + dp(40), y + dp(40));
        e.nameScale = 1f;
        e.nameX = e.avatar.right + dp(12);
        e.nameCY = y + dp(20);
        body = layout(ad.text, bodyPaint, (int) (cw - 2 * pad), 40, 21);
        e.textX = m + pad;
        e.textY = y + dp(40 + 12);
        float bottom = stackActions(m + pad, w - m - pad, e.textY + body.getHeight());
        e.card.set(m, top, w - m, bottom + pad);
        e.height = (int) (e.card.bottom + top);
        flattenActions(c.card.bottom - pad);

        c.labelX = w - m - pad - labelWidth;
        if (hasImage) c.labelX = c.image.left - dp(10) - labelWidth;
        c.labelCY = c.avatar.top + dp(10);
        nameMaxC = c.labelX - dp(8) - c.nameX;
        nameMaxE = cw - pad - dp(40 + 12) - pad - labelWidth - dp(8);
        e.labelX = e.nameX + nameWidth(nameMaxE) + dp(8);
        e.labelCY = e.nameCY;
    }

    /** Banner: a slim two-line strip; expanded, the picture runs from edge to edge above the text and a filled button. */
    private void measureBanner(int w) {
        int thumb = dp(48);
        int textW = w - dp(66) - dp(14) - (hasImage ? thumb + dp(12) : 0);
        preview = layout(ad.text, previewPaint, textW, 1, 19);
        c.height = dp(64);
        c.avatar.set(dp(14), dp(12), dp(54), dp(52));
        c.nameScale = 1f;
        c.nameX = dp(66);
        c.nameCY = dp(22);
        c.textX = dp(66);
        c.textY = dp(33);
        c.image.set(w - dp(14) - thumb, dp(8), w - dp(14), dp(8) + thumb);
        c.imageRadiusTop = c.imageRadiusBottom = dp(8);
        c.dividerX = dp(66);

        float y = 0;
        if (hasImage) {
            float ih = imageHeight(w, .66f, 360);
            e.image.set(0, 0, w, ih);
            y = ih;
        } else {
            e.image.set(c.image);
        }
        e.imageRadiusTop = e.imageRadiusBottom = 0;
        y += dp(12);
        e.avatar.set(dp(14), y, dp(54), y + dp(40));
        e.nameScale = 1f;
        e.nameX = dp(66);
        e.nameCY = y + dp(10);
        body = layout(ad.text, bodyPaint, w - dp(66 + 14), 40, 21);
        e.textX = dp(66);
        e.textY = y + dp(22);
        float bottom = stackActions(dp(66), w - dp(14), e.textY + body.getHeight());
        e.height = (int) bottom + dp(14);
        e.dividerX = dp(14);
        flattenActions(c.height - dp(4));

        nameMaxC = textW + (hasImage ? thumb + dp(12) : 0) - labelWidth - dp(8);
        nameMaxE = w - dp(66 + 14) - labelWidth - dp(8);
        c.labelX = dp(66) + nameWidth(nameMaxC) + dp(6);
        e.labelX = dp(66) + nameWidth(nameMaxE) + dp(6);
        c.labelCY = c.nameCY;
        e.labelCY = e.nameCY;
    }

    private float nameWidth(float max) {
        CharSequence text = TextUtils.ellipsize(ad.name, namePaint, Math.max(0, max), TextUtils.TruncateAt.END);
        return namePaint.measureText(text, 0, text.length());
    }

    /** The button where it is now: laid on the picture it follows the picture through the morph. */
    private void currentButton(RectF out, float p) {
        if (buttonOnPhoto()) {
            lerpRect(imageRect, c.image, e.image, p);
            if (style.button == NewsAds.BUTTON_PHOTO_BAR) {
                out.set(imageRect.left, imageRect.bottom - dp(48), imageRect.right, imageRect.bottom);
            } else if (style.button == NewsAds.BUTTON_PHOTO_ISLANDS) {
                // The Open island in the picture's bottom-right corner, hugging its label.
                float w = buttonWidth + dp(16 * 2);
                out.set(imageRect.right - dp(10) - w, imageRect.bottom - dp(10 + 36), imageRect.right - dp(10), imageRect.bottom - dp(10));
            } else {
                out.set(imageRect.left + dp(10), imageRect.bottom - dp(10 + 40), imageRect.right - dp(10), imageRect.bottom - dp(10));
            }
        } else {
            lerpRect(out, c.button, e.button, p);
        }
    }

    // MARK: drawing

    private static void lerpRect(RectF out, RectF a, RectF b, float t) {
        out.set(lerp(a.left, b.left, t), lerp(a.top, b.top, t), lerp(a.right, b.right, t), lerp(a.bottom, b.bottom, t));
    }

    private static float range(float value, float from, float to) {
        return Math.max(0f, Math.min(1f, (value - from) / (to - from)));
    }

    private int color(int key) {
        return Theme.getColor(key, resourcesProvider);
    }

    private static float centreY(TextPaint paint, float cy) {
        Paint.FontMetrics fm = paint.getFontMetrics();
        return cy - (fm.ascent + fm.descent) / 2f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (ad == null) return;
        float p = progress;
        int accent = color(Theme.key_windowBackgroundWhiteBlueText);
        int white = color(Theme.key_windowBackgroundWhite);
        int black = color(Theme.key_windowBackgroundWhiteBlackText);

        boolean card = style.design == NewsAds.DESIGN_CARD;
        if (card) {
            lerpRect(rect, c.card, e.card, p);
            fill.setColor(ColorUtils.blendARGB(white, accent, Theme.isCurrentThemeDark() ? .10f : .06f));
            canvas.drawRoundRect(rect, dp(16), dp(16), fill);
            clip.rewind();
            clip.addRoundRect(rect, dp(16), dp(16), Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
        }

        // Picture: from its thumbnail into the expanded picture.
        int radiusTop = 0, radiusBottom = 0;
        if (hasImage) {
            lerpRect(imageRect, c.image, e.image, p);
            radiusTop = Math.round(lerp(c.imageRadiusTop, e.imageRadiusTop, p));
            radiusBottom = Math.round(lerp(c.imageRadiusBottom, e.imageRadiusBottom, p));
            image.setRoundRadius(radiusTop, radiusTop, radiusBottom, radiusBottom);
            image.setImageCoords(imageRect.left, imageRect.top, imageRect.width(), imageRect.height());
            image.draw(canvas);
            if (buttonOnPhoto()) drawPhotoButton(canvas, p, radiusTop, radiusBottom);
        }
        if (card) canvas.restore();

        // Avatar.
        lerpRect(rect, c.avatar, e.avatar, p);
        avatar.setRoundRadius((int) (rect.width() / 2));
        avatar.setImageCoords(rect.left, rect.top, rect.width(), rect.height());
        avatar.draw(canvas);

        // Name.
        float nameMax = Math.max(0, lerp(nameMaxC, nameMaxE, p));
        if (nameMax != nameDrawnMax) {
            nameDrawnMax = nameMax;
            name = TextUtils.ellipsize(ad.name, namePaint, nameMax, TextUtils.TruncateAt.END);
        }
        float scale = lerp(c.nameScale, e.nameScale, p);
        namePaint.setColor(black);
        canvas.save();
        canvas.translate(lerp(c.nameX, e.nameX, p), lerp(c.nameCY, e.nameCY, p));
        canvas.scale(scale, scale);
        canvas.drawText(name, 0, name.length(), 0, centreY(namePaint, 0), namePaint);
        canvas.restore();

        // Label: the small blue pill (what's this).
        float lx = lerp(c.labelX, e.labelX, p), lcy = lerp(c.labelCY, e.labelCY, p);
        rect.set(lx, lcy - dp(9), lx + labelWidth, lcy + dp(9));
        fill.setColor(ColorUtils.setAlphaComponent(accent, 0x22));
        canvas.drawRoundRect(rect, dp(9), dp(9), fill);
        labelPaint.setColor(accent);
        canvas.drawText(style.label, lx + dp(7), centreY(labelPaint, lcy), labelPaint);
        if (style.labelDots) {
            fill.setColor(accent);
            float dx = lx + labelWidth - dp(8.5f), r = dp(1.1f); // 1dp more room on the dots' right
            for (int i = -1; i <= 1; i++) canvas.drawCircle(dx, lcy + i * dp(3.4f), r, fill);
        }

        // Text: the preview grows into the full text while the full text arrives from the preview's place.
        float tx = lerp(c.textX, e.textX, p), ty = lerp(c.textY, e.textY, p);
        float leaving = range(p, 0f, .6f), arriving = range(p, .3f, 1f);
        if (preview != null && leaving < 1f) {
            previewPaint.setColor(color(Theme.key_chats_message));
            previewPaint.setAlpha((int) (255 * (1f - leaving)));
            float s = lerp(1f, 16f / 15f, p);
            canvas.save();
            canvas.translate(tx, ty);
            canvas.scale(s, s);
            preview.draw(canvas);
            canvas.restore();
        }
        if (body != null && arriving > 0f) {
            bodyPaint.setColor(black);
            bodyPaint.setAlpha((int) (255 * arriving));
            float s = lerp(14f / 16f, 1f, p);
            int visible = Math.round(lerp(preview != null ? preview.getHeight() : 0, body.getHeight(), p) / s);
            canvas.save();
            canvas.translate(tx, ty);
            canvas.scale(s, s);
            canvas.clipRect(0, 0, body.getWidth(), visible);
            body.draw(canvas);
            canvas.restore();
        }

        // Choices and the button grow from lines at the bottom of the compact row.
        float actionsAlpha = range(p, .35f, 1f);
        if (actionsAlpha > 0) {
            for (int i = 0; i < e.inline.length; i++) {
                lerpRect(rect, c.inline[i], e.inline[i], p);
                drawPill(canvas, rect, ColorUtils.setAlphaComponent(accent, card ? 0x26 : 0x1A), actionsAlpha);
                if (rect.height() > dp(20)) {
                    inlinePaint.setColor(accent);
                    inlinePaint.setAlpha((int) (255 * actionsAlpha));
                    CharSequence text = TextUtils.ellipsize(inlineTexts[i], inlinePaint, rect.width() - dp(16), TextUtils.TruncateAt.END);
                    float width = inlinePaint.measureText(text, 0, text.length());
                    canvas.drawText(text, 0, text.length(), rect.centerX() - width / 2f, centreY(inlinePaint, rect.centerY()), inlinePaint);
                }
            }
            if (!buttonOnPhoto() && !noButton()) {
                currentButton(rect, p);
                boolean filled = style.design == NewsAds.DESIGN_BANNER;
                drawPill(canvas, rect, filled ? color(Theme.key_featuredStickers_addButton) : ColorUtils.setAlphaComponent(accent, card ? 0x26 : 0x1A), actionsAlpha);
                if (rect.height() > dp(20)) {
                    drawButtonLabel(canvas, rect.centerX() - buttonWidth / 2f, rect.centerY(), filled ? color(Theme.key_featuredStickers_buttonText) : accent, actionsAlpha);
                }
            }
        }

        if (needDivider && !card && !drawingScrim) {
            float start = lerp(c.dividerX, e.dividerX, p);
            canvas.drawLine(start, getHeight() - 1, getWidth(), getHeight() - 1, Theme.dividerPaint);
        }
    }

    private void drawPill(Canvas canvas, RectF r, int color, float alpha) {
        fill.setColor(color);
        fill.setAlpha((int) ((color >>> 24) * alpha));
        canvas.drawRoundRect(r, r.height() / 2f, r.height() / 2f, fill);
    }

    /** The button's text with the external-link arrow on its right; x is where the pair starts. */
    private void drawButtonLabel(Canvas canvas, float x, float cy, int color, float alpha) {
        buttonPaint.setColor(color);
        buttonPaint.setAlpha((int) (255 * alpha));
        canvas.drawText(ad.button, x, centreY(buttonPaint, cy), buttonPaint);
        float iconX = x + buttonPaint.measureText(ad.button) + dp(4);
        external.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        external.setAlpha((int) (255 * alpha));
        external.setBounds((int) iconX, (int) (cy - dp(8)), (int) iconX + dp(16), (int) (cy + dp(8)));
        // The arrow's outline 0.1dp heavier than the asset, to sit with the bold text: drawn four times, 0.05dp apart.
        float d = AndroidUtilities.density * .05f;
        for (int i = 0; i < 4; i++) {
            canvas.save();
            canvas.translate(i == 0 ? -d : i == 1 ? d : 0, i == 2 ? -d : i == 3 ? d : 0);
            external.draw(canvas);
            canvas.restore();
        }
    }

    /**
     * The button laid on the picture as glass islands: the picture's own blurred copy behind them, darkened, a light rim,
     * white text. The pill floats over the whole bottom; the islands are two: the link's domain on the left, Open on
     * the right.
     */
    private final RectF domainRect = new RectF();

    private void drawPhotoButton(Canvas canvas, float p, int radiusTop, int radiusBottom) {
        float alpha = range(p, .45f, 1f);
        if (blurred == null && image.getBitmap() != null) blurred = NewsAds.blurred(image.getBitmap());
        if (alpha <= 0 || blurred == null) return;
        currentButton(rect, p);
        if (style.button == NewsAds.BUTTON_PHOTO_BAR) {
            // The picture's whole bottom strip, frosted, no line over it: the domain on the left, Open on the right.
            canvas.save();
            clip.rewind();
            float[] radii = {radiusTop, radiusTop, radiusTop, radiusTop, radiusBottom, radiusBottom, radiusBottom, radiusBottom};
            clip.addRoundRect(imageRect, radii, Path.Direction.CW);
            canvas.clipPath(clip);
            canvas.clipRect(rect);
            bitmapPaint.setAlpha((int) (255 * alpha));
            canvas.drawBitmap(blurred, null, imageRect, bitmapPaint);
            fill.setColor(0x000000);
            fill.setAlpha((int) (0x55 * alpha));
            canvas.drawRect(rect, fill);
            canvas.restore();
            domainPaint.setTextSize(dp(14));
            domainPaint.setColor(0xffffffff);
            domainPaint.setAlpha((int) (0xCC * alpha));
            CharSequence domain = TextUtils.ellipsize(ad.domain(), domainPaint, rect.width() - buttonWidth - dp(14 * 3), TextUtils.TruncateAt.END);
            canvas.drawText(domain, 0, domain.length(), rect.left + dp(14), centreY(domainPaint, rect.centerY()), domainPaint);
            drawButtonLabel(canvas, rect.right - dp(14) - buttonWidth, rect.centerY(), 0xffffffff, alpha);
        } else if (style.button == NewsAds.BUTTON_PHOTO_ISLANDS) {
            domainPaint.setTextSize(dp(13));
            float room = rect.left - dp(8) - (imageRect.left + dp(10)) - dp(12 * 2);
            CharSequence domain = TextUtils.ellipsize(ad.domain(), domainPaint, Math.max(0, room), TextUtils.TruncateAt.END);
            if (domain.length() > 0) {
                float w = domainPaint.measureText(domain, 0, domain.length()) + dp(12 * 2);
                domainRect.set(imageRect.left + dp(10), rect.top, imageRect.left + dp(10) + w, rect.bottom);
                drawIsland(canvas, domainRect, alpha);
                domainPaint.setColor(0xffffffff);
                domainPaint.setAlpha((int) (0xD9 * alpha));
                canvas.drawText(domain, 0, domain.length(), domainRect.left + dp(12), centreY(domainPaint, domainRect.centerY()), domainPaint);
            }
            drawIsland(canvas, rect, alpha);
            drawButtonLabel(canvas, rect.left + dp(16), rect.centerY(), 0xffffffff, alpha);
        } else {
            drawIsland(canvas, rect, alpha);
            drawButtonLabel(canvas, rect.centerX() - buttonWidth / 2f, rect.centerY(), 0xffffffff, alpha);
        }
    }

    /** One glass island on the picture: its blurred copy, a dark tint, a thin light rim inside the edge. */
    private void drawIsland(Canvas canvas, RectF r, float alpha) {
        float radius = r.height() / 2f;
        canvas.save();
        clip.rewind();
        clip.addRoundRect(r, radius, radius, Path.Direction.CW);
        canvas.clipPath(clip);
        bitmapPaint.setAlpha((int) (255 * alpha));
        canvas.drawBitmap(blurred, null, imageRect, bitmapPaint);
        fill.setColor(0x000000);
        fill.setAlpha((int) (0x40 * alpha));
        canvas.drawRect(r, fill);
        canvas.restore();
        rimPaint.setStrokeWidth(Math.max(1, dp(.66f)));
        rimPaint.setColor(0xffffff);
        rimPaint.setAlpha((int) (0x4D * alpha));
        float inset = rimPaint.getStrokeWidth() / 2f;
        r.inset(inset, inset);
        canvas.drawRoundRect(r, radius - inset, radius - inset, rimPaint);
        r.inset(-inset, -inset);
    }

    // MARK: lifted into the menu

    @Override
    public void setScrimHidden(boolean hidden) {
        if (scrimHidden == hidden) return;
        scrimHidden = hidden;
        if (getParent() instanceof View) ((View) getParent()).invalidate();
    }

    public boolean isScrimHidden() {
        return scrimHidden;
    }

    @Override
    public void drawScrim(Canvas canvas, float progress) {
        drawingScrim = true;
        draw(canvas);
        drawingScrim = false;
    }

    @Override
    public void getBounds(RectF bounds) {
        bounds.set(0, 0, getWidth(), getHeight());
    }

    public static class Factory extends UItem.UItemFactory<FeedAdCell> {
        static { setup(new Factory()); }

        @Override
        public FeedAdCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new FeedAdCell(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            FeedAdCell cell = (FeedAdCell) view;
            cell.needDivider = divider;
            cell.setHost(listView instanceof Host ? (Host) listView : null);
            cell.setScrimHidden(false);
            cell.setAlpha(1f);
            cell.setCollapse(0f);
            cell.set((NewsAds.Ad) item.object, (Style) item.object2);
        }

        public static UItem of(NewsAds.Ad ad, Style style) {
            UItem item = UItem.ofFactory(Factory.class);
            item.object = ad;
            item.object2 = style;
            item.id = (int) -(1000 + ad.id);
            return item;
        }

        @Override
        public boolean equals(UItem a, UItem b) { return a.id == b.id; }

        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            return a.object == b.object && java.util.Objects.equals(a.object2, b.object2) && a.hideDivider == b.hideDivider;
        }
    }
}
