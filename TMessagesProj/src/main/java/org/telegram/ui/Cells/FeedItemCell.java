package org.telegram.ui.Cells;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.Layout;
import android.text.Spannable;
import android.text.TextPaint;
import android.text.style.LineHeightSpan;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.SpannableStringBuilder;
import android.text.style.ClickableSpan;
import android.text.style.ParagraphStyle;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DownloadController;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.R;
import org.telegram.utils.code.highlight.CodeHighlighting;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.QuoteSpan;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ForegroundColorSpanThemable;
import org.telegram.ui.Components.TextStyleSpan;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.URLSpanMono;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

import java.util.ArrayList;

/**
 * News post row. The compact preview and the expanded post are two layouts of the same views:
 * {@link #setProgress} interpolates every frame between them (0 compact, 1 expanded), so a mode
 * switch morphs the row in place. All dimensions are in the design's logical pixels (dp).
 */
public class FeedItemCell extends FrameLayout implements ItemOptions.ScrimView {
    /** Leading of the compact preview: the chat list's 15sp message with its 1dp extra spacing, rounded. */
    private static final int PREVIEW_LINE = 19;
    public static final int HEIGHT = 42 + PREVIEW_LINE * 3;
    /** How far a row is swiped to switch its mode on release. */
    public static final int SWIPE_THRESHOLD = 88;
    /** An expanded post longer than this is cut, with Show more under it. */
    private static final int MAX_LINES = 10;

    /** The list the cell is bound in: tells it how far it is expanded. */
    public interface Host {
        /** 0 compact, 1 expanded, in between while the row morphs. */
        float getExpandProgress(MessageObject message);
        /** 0 while a long expanded post is cut, 1 once Show more revealed the rest. */
        float getShowMoreProgress(MessageObject message);
        /** A link in the post was tapped; it opens next, unless the host opened it (true). */
        boolean onLink(MessageObject message, ClickableSpan span);
        /** [NEWS-LINKS] Opens a tapped link as a chat does: the alert for a hidden or suspicious URL, the menu of a number or a date. */
        void openLink(LinkSpanDrawable.LinksTextView body, MessageObject message, ArrayList<MessageObject> album, ClickableSpan span);
        /** [NEWS-LINKS] A long press on a link: its menu over the blur, the link lifted out of the post, as in a chat. */
        void onLinkLongPress(LinkSpanDrawable.LinksTextView body, MessageObject message, ArrayList<MessageObject> album, ClickableSpan span);
        /** [NEWS-RICH] A tap on monospace text copies it, unless the channel forbids copying. */
        void copyMono(MessageObject message, URLSpanMono span);
    }

    private final int currentAccount;
    private final Theme.ResourcesProvider resourcesProvider;
    private final BackupImageView avatar;
    private final BackupImageView[] thumbnails = new BackupImageView[3];
    private final TextView[] durations = new TextView[2];
    private final TextView title, date, views, preview, more;
    private final Drawable viewsEye;
    private final FrameLayout bodyClip;
    private final TextView body;
    private final HorizontalScrollView gallery;
    private final FrameLayout strip;
    private final ArrayList<BackupImageView> galleryImages = new ArrayList<>();
    private final ArrayList<TextView> galleryDurations = new ArrayList<>();
    /** Album messages with a picture, in order; the gallery shows all of them, the compact row the first three. */
    private final ArrayList<MessageObject> media = new ArrayList<>();
    private Host host;
    private MessageObject message;
    /** The post's messages (an album's, or the message alone), for what its links act on (a reminder forwards them all). */
    private ArrayList<MessageObject> album;
    private boolean hasThumbnail, hasBody, galleryLoaded, radiiUniform;
    private int mediaCount;
    private boolean needDivider;
    private int nameColor;
    private float progress, moreProgress, previewAlpha = 1f;

    // Geometry of both layouts, from the last measure.
    private int compactHeight, expandedHeight, compactPreviewTop, expandedBodyTop;
    private int bodyFullHeight, bodyCutHeight, galleryHeight;
    private int appliedFontSize;
    private int[] itemX = new int[0], itemW = new int[0];
    private String[] galleryFilters = new String[0];
    private boolean thumbnailsUpgraded;

    private float swipeOffset;
    private boolean swipeExpands;
    private final Paint swipePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint swipeTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private Drawable swipeIcon;
    private boolean swipeIconExpands;

    public FeedItemCell(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.currentAccount = currentAccount;
        this.resourcesProvider = resourcesProvider;
        setWillNotDraw(false);
        avatar = new BackupImageView(context);
        avatar.setRoundRadius(dp(8));
        addView(avatar);
        // Drawn at the expanded size and scaled down in compact, so the morph only scales it (the source name keeps its
        // own size; preview 15 follows the chat list; name and time 13 in compact).
        title = text(context, 15, Theme.key_windowBackgroundWhiteBlackText);
        NotificationCenter.listenEmojiLoading(title);
        title.setTypeface(AndroidUtilities.bold());
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        addView(title);
        date = text(context, 13, Theme.key_chats_date);
        date.setSingleLine(true);
        addView(date);
        views = text(context, 13, Theme.key_chats_date);
        views.setSingleLine(true);
        views.setCompoundDrawablePadding(dp(3));
        viewsEye = ContextCompat.getDrawable(context, R.drawable.msg_views).mutate();
        viewsEye.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_chats_date, resourcesProvider), PorterDuff.Mode.SRC_IN));
        viewsEye.setBounds(0, 0, viewsEye.getIntrinsicWidth(), viewsEye.getIntrinsicHeight());
        views.setCompoundDrawables(viewsEye, null, null, null);
        addView(views);
        // [NEWS-EMOJI] The preview draws the post's custom emoji as the chat does (TextViewEmojis), not their fallbacks.
        // Compact rows keep them still (their first frame); only the expanded post plays them.
        org.telegram.ui.Components.AnimatedEmojiSpan.TextViewEmojis previewEmojis = new org.telegram.ui.Components.AnimatedEmojiSpan.TextViewEmojis(context);
        previewEmojis.setCacheType(org.telegram.ui.Components.AnimatedEmojiDrawable.CACHE_TYPE_NOANIMATE_FOLDER);
        preview = setupText(previewEmojis, 15, Theme.key_chats_message);
        NotificationCenter.listenEmojiLoading(preview);
        preview.setMaxLines(3);
        preview.setEllipsize(TextUtils.TruncateAt.END);
        preview.setGravity(Gravity.TOP | Gravity.START);
        addView(preview);
        // Clips the cut text; the cell measures and places the text itself.
        bodyClip = new FrameLayout(context) {
            @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec));
            }
            @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {}
        };
        // [NEWS-RICH] Quotes, code blocks, spoilers and monospace as a chat draws them; links as a chat opens them.
        final FeedPostTextView links = new FeedPostTextView(context, resourcesProvider);
        body = links;
        links.setMonoCopier(span -> {
            if (host != null && message != null) host.copyMono(message, span);
        });
        links.setOnLinkPressListener(span -> {
            if (host == null || message == null) span.onClick(body);
            else if (!host.onLink(message, span)) host.openLink(links, message, album, span);
        });
        links.setOnLinkLongPressListener(span -> {
            if (host == null || message == null) return;
            links.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            host.onLinkLongPress(links, message, album, span);
        });
        body.setTextSize(TypedValue.COMPLEX_UNIT_DIP, bodyTextSize());
        ThemeBind.textColor(body, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        body.setLinkTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteLinkText, resourcesProvider));
        body.setIncludeFontPadding(false);
        body.setGravity(Gravity.TOP | Gravity.START);
        NotificationCenter.listenEmojiLoading(body);
        bodyClip.addView(body);
        addView(bodyClip);
        more = text(context, 15, Theme.key_windowBackgroundWhiteBlueText);
        more.setText(LocaleController.getString(R.string.ShowMore));
        more.setSingleLine(true);
        addView(more);
        strip = new FrameLayout(context) {
            @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int width = galleryStart() + galleryEnd();
                for (int i = 0; i < itemW.length; i++) width += itemW[i] + (i > 0 ? dp(4) : 0);
                for (int i = 0; i < getChildCount(); i++) {
                    View child = getChildAt(i);
                    if (child.getVisibility() == GONE) continue;
                    int index = (int) child.getTag();
                    if (child instanceof BackupImageView) {
                        child.measure(MeasureSpec.makeMeasureSpec(itemW[index], MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(galleryHeight, MeasureSpec.EXACTLY));
                    } else {
                        child.measure(MeasureSpec.makeMeasureSpec(itemW[index], MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(dp(16), MeasureSpec.EXACTLY));
                    }
                }
                setMeasuredDimension(width, galleryHeight);
            }
            @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
                for (int i = 0; i < getChildCount(); i++) {
                    View child = getChildAt(i);
                    if (child.getVisibility() == GONE) continue;
                    int index = (int) child.getTag(), x = galleryStart() + itemX[index];
                    if (child instanceof BackupImageView) {
                        child.layout(x, 0, x + itemW[index], galleryHeight);
                    } else {
                        int right = x + itemW[index] - dp(6);
                        child.layout(right - child.getMeasuredWidth(), galleryHeight - dp(22), right, galleryHeight - dp(6));
                    }
                }
            }
        };
        // [NEWS-FIRST] A gallery with nothing to scroll (one picture, or all fit) leaves a horizontal swipe to the main
        // tabs (News <-> Chats) instead of swallowing it.
        gallery = new HorizontalScrollView(context) {
            private boolean scrollable() {
                return canScrollHorizontally(1) || canScrollHorizontally(-1);
            }
            @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
                return scrollable() && super.onInterceptTouchEvent(ev);
            }
            @Override public boolean onTouchEvent(MotionEvent ev) {
                return scrollable() && super.onTouchEvent(ev);
            }
        };
        gallery.setHorizontalScrollBarEnabled(false);
        gallery.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        gallery.addView(strip, new HorizontalScrollView.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        gallery.setVisibility(INVISIBLE);
        // A thumbnail still standing in for a loading picture follows the gallery's scroll.
        gallery.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            if (progress > 0f && progress < 1f || hasLoadingStandIn()) requestLayout();
        });
        addView(gallery);
        for (int i = 0; i < thumbnails.length; i++) {
            BackupImageView thumbnail = thumbnails[i] = new BackupImageView(context);
            thumbnail.setRoundRadius(dp(8));
            thumbnail.getImageReceiver().setCrossfadeAlpha((byte) 1);
            addView(thumbnail);
        }
        for (int i = 0; i < durations.length; i++) {
            TextView duration = durations[i] = durationLabel(context);
            addView(duration);
        }
        swipeTextPaint.setTextSize(dp(12));
        swipeTextPaint.setTypeface(AndroidUtilities.bold());
        swipeTextPaint.setColor(0xffffffff);
        applyFontSize();
    }

    // Children size themselves: a TextView under fixed-size params keeps its old measure when only its text changes.
    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }

    /**
     * Spacing over every line but the first. TextView's own spacing goes under the lines, where the chat's
     * bottom-aligned emoji would sink into it.
     */
    private static class LineSpacingSpan implements LineHeightSpan {
        private final int ascent, top;

        LineSpacingSpan(Paint.FontMetricsInt font, int extra) {
            ascent = font.ascent - extra;
            top = font.top - extra;
        }

        // The layout hands the same metrics on from line to line, so they are set, never adjusted.
        @Override
        public void chooseHeight(CharSequence text, int start, int end, int spanstartv, int lineTop, Paint.FontMetricsInt fm) {
            if (lineTop == spanstartv) return;
            fm.ascent = ascent;
            fm.top = Math.min(top, fm.ascent);
        }
    }

    private static CharSequence withLineSpacing(CharSequence text, TextPaint paint, int extra) {
        if (text == null || extra <= 0) return text;
        Spannable spannable = text instanceof Spannable ? (Spannable) text : new SpannableStringBuilder(text);
        spannable.setSpan(new LineSpacingSpan(paint.getFontMetricsInt(), extra), 0, spannable.length(), Spannable.SPAN_INCLUSIVE_INCLUSIVE);
        return spannable;
    }

    private TextView durationLabel(Context context) {
        TextView duration = setupText(new DurationLabel(context), 12, Theme.key_windowBackgroundWhiteBlackText);
        duration.setTextColor(0xffffffff);
        duration.setGravity(Gravity.CENTER);
        duration.setPadding(dp(4), 0, dp(4), 0);
        duration.setBackground(Theme.createRoundRectDrawable(dp(4), 0x80000000));
        return duration;
    }

    /** DialogCell's colour for a caption-less media label: attach for polls, checklists, games, invoices and music, action otherwise. */
    private static int mediaLabelColorKey(MessageObject message, ArrayList<MessageObject> album) {
        TLRPC.MessageMedia media = message.messageOwner.media;
        if (media instanceof TLRPC.TL_messageMediaPoll || media instanceof TLRPC.TL_messageMediaToDo || media instanceof TLRPC.TL_messageMediaGame
                || media instanceof TLRPC.TL_messageMediaInvoice) {
            return Theme.key_chats_attachMessage;
        }
        if (message.type == MessageObject.TYPE_MUSIC && !(media instanceof TLRPC.TL_messageMediaPaidMedia) && (album == null || album.size() <= 1)) {
            return Theme.key_chats_attachMessage;
        }
        return Theme.key_chats_actionMessage;
    }

    /** DialogCell's label for a caption-less media post: an album counts its items, music names its track. */
    private static CharSequence mediaLabel(MessageObject message, ArrayList<MessageObject> album) {
        if (album != null && album.size() > 1) {
            boolean video = false;
            for (MessageObject item : album) video |= item.isVideo() || item.isRoundVideo();
            return LocaleController.formatPluralString(video ? "Media" : "Photos", album.size());
        }
        if (message.type == MessageObject.TYPE_MUSIC) {
            return String.format("\uD83C\uDFA7 \u2068%s - %s\u2069", message.getMusicAuthor(), message.getMusicTitle());
        }
        return message.messageText;
    }

    private static boolean hasAnyPicture(MessageObject message, ArrayList<MessageObject> album) {
        if (album == null || album.isEmpty()) return hasPicture(message);
        for (MessageObject item : album) if (hasPicture(item)) return true;
        return false;
    }

    /** DialogCell's caption prefix for media without a thumbnail. */
    private static String captionEmoji(MessageObject message) {
        if (message.isVideo()) return "\uD83D\uDCF9 ";
        if (message.isVoice()) return "\uD83C\uDFA4 ";
        if (message.isMusic()) return "\uD83C\uDFA7 ";
        if (message.isPhoto()) return "\uD83D\uDDBC ";
        return "\uD83D\uDCCE ";
    }

    /**
     * The post's photo: its media's, its link preview's, or a rich message's (its blocks hold it, not the media: only
     * its stripped thumbnail was found, and the picture stayed blurred).
     */
    private static TLRPC.Photo postPhoto(MessageObject message) {
        if (message.messageOwner != null && message.messageOwner.rich_message != null) return MessageObject.getPhoto(message.messageOwner);
        TLRPC.MessageMedia media = MessageObject.getMedia(message.messageOwner);
        TLRPC.Photo photo = media != null ? media.photo : null;
        if (photo == null && media != null && media.webpage != null) photo = media.webpage.photo;
        return photo;
    }

    private static boolean hasPicture(MessageObject message) {
        if (message.strippedThumb != null) return true;
        TLRPC.Photo photo = postPhoto(message);
        if (photo != null) return !photo.sizes.isEmpty();
        TLRPC.Document document = message.getDocument();
        return document != null && !document.thumbs.isEmpty();
    }

    /** [NEWS-PREFETCH] A post's small picture: what its compact row shows, and its gallery picture's stand-in. */
    public static class Preview {
        public final ImageLocation location;
        public final TLRPC.PhotoSize size;

        Preview(ImageLocation location, TLRPC.PhotoSize size) {
            this.location = location;
            this.size = size;
        }
    }

    /**
     * The picture the feed fetches ahead of the scroll for a post: the compact row's thumbnail, or, expanded, the
     * gallery's picture itself (a thumbnail stretched over the gallery is what showed blurred). Null when it has none.
     */
    public static Preview preview(MessageObject message, boolean expanded) {
        final int side = expanded ? AndroidUtilities.getPhotoSize() : dp(72);
        final boolean byMinSide = !expanded;
        TLRPC.Photo photo = postPhoto(message);
        if (photo != null) {
            TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, side, byMinSide, null, true);
            return size != null && size.location != null ? new Preview(ImageLocation.getForPhoto(size, photo), size) : null;
        }
        TLRPC.Document document = message.getDocument();
        if (document != null) {
            TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, side, byMinSide, null, true);
            return size != null && size.location != null ? new Preview(ImageLocation.getForDocument(size, document), size) : null;
        }
        return null;
    }

    /** The decode size of the gallery's pictures: the screen's width, a third more in height. */
    private static String galleryFilter() {
        final int w = (int) (Math.min(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y) / AndroidUtilities.density);
        return w + "_" + (int) (w * 1.34f);
    }

    private static boolean setThumbnail(BackupImageView view, MessageObject message) {
        return setPicture(view, message, dp(72), true, "72_72", false);
    }

    private static boolean setPicture(BackupImageView view, MessageObject message, int side, boolean byMinSide, String filter) {
        return setPicture(view, message, side, byMinSide, filter, false);
    }

    /**
     * Loads the message's photo, or its document's thumbnail, aspect-filling the view.
     * @param overThumbnail the small picture the compact row shows stays up until this one has loaded.
     */
    private static boolean setPicture(BackupImageView view, MessageObject message, int side, boolean byMinSide, String filter, boolean overThumbnail) {
        ImageLocation location = null, smallLocation = null;
        boolean sharpSmall = false;
        Drawable placeholder = message.strippedThumb;
        TLRPC.Photo photo = postPhoto(message);
        TLRPC.Document document = message.getDocument();
        if (photo != null) {
            TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, side, byMinSide, null, true);
            if (size != null) location = ImageLocation.getForPhoto(size, photo);
            if (placeholder == null) placeholder = ImageLoader.createStripedBitmap(photo.sizes);
            // The gallery's stand-in is the compact row's picture (fetched ahead of the scroll), not a blurred 40px one.
            TLRPC.PhotoSize small = overThumbnail || side > dp(72) ? FileLoader.getClosestPhotoSizeWithSize(photo.sizes, dp(72), true, null, true) : FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 40);
            if (small != null && small != size) smallLocation = ImageLocation.getForPhoto(small, photo);
            sharpSmall = side > dp(72) && small != null && small.w >= 90;
        } else if (document != null) {
            TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, side, byMinSide, null, true);
            if (size != null) location = ImageLocation.getForDocument(size, document);
            if (placeholder == null) placeholder = ImageLoader.createStripedBitmap(document.thumbs);
            TLRPC.PhotoSize small = overThumbnail || side > dp(72) ? FileLoader.getClosestPhotoSizeWithSize(document.thumbs, dp(72), true, null, true) : FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 40);
            if (small != null && small != size) smallLocation = ImageLocation.getForDocument(small, document);
            sharpSmall = side > dp(72) && small != null && small.w >= 90;
        }
        if (location == null && placeholder == null && smallLocation == null) return false;
        view.setImage(location, filter, smallLocation, overThumbnail ? "72_72" : sharpSmall ? filter : filter + "_b", placeholder, null, 0, 1, message);
        return true;
    }

    /** Width to height of the message's picture; 1 when unknown. */
    private static float aspectRatio(MessageObject message) {
        int w = 0, h = 0;
        TLRPC.Document document = message.getDocument();
        if (document != null) {
            for (TLRPC.DocumentAttribute attribute : document.attributes) {
                if (attribute instanceof TLRPC.TL_documentAttributeVideo || attribute instanceof TLRPC.TL_documentAttributeImageSize) {
                    w = attribute.w;
                    h = attribute.h;
                }
            }
        }
        if (w <= 0 || h <= 0) {
            TLRPC.Photo photo = postPhoto(message);
            ArrayList<TLRPC.PhotoSize> sizes = photo != null ? photo.sizes : document != null ? document.thumbs : null;
            TLRPC.PhotoSize size = sizes != null ? FileLoader.getClosestPhotoSizeWithSize(sizes, AndroidUtilities.getPhotoSize()) : null;
            if (size != null) {
                w = size.w;
                h = size.h;
            }
        }
        return w > 0 && h > 0 ? (float) w / h : 1f;
    }

    private static String videoDuration(MessageObject message) {
        TLRPC.Document document = message.getDocument();
        if (!message.isVideo() || document == null) return null;
        for (TLRPC.DocumentAttribute attribute : document.attributes) {
            if (attribute instanceof TLRPC.TL_documentAttributeVideo) {
                return AndroidUtilities.formatShortDuration((int) attribute.duration);
            }
        }
        return null;
    }

    /** Width of one image in the two-image layout: 2/3 of the square. */
    private static final int PAIR_WIDTH = 48;

    /** Width of the media block on the side: one square, or two narrower images side by side. */
    private int mediaWidth() {
        return mediaCount == 2 ? dp(PAIR_WIDTH + 4 + PAIR_WIDTH) : dp(72);
    }

    private static int bodyTextSize() {
        return SharedConfig.fontSize;
    }

    private static int previewTextSize() {
        return Math.max(11, SharedConfig.fontSize - 1);
    }

    private static float titleTextSize() {
        return (2f * SharedConfig.fontSize + 13f) / 3f;
    }

    private static float metaTextSize() {
        return titleTextSize() * (13f / 15f);
    }

    private static int compactAvatarDp() {
        return Math.round(16f * titleTextSize() / 15f);
    }

    private static int expandedAvatarDp() {
        return 20 + SharedConfig.fontSize;
    }

    private static int expandedColumn() {
        return dp(14 + expandedAvatarDp() + 10);
    }

    private void applyFontSize() {
        if (appliedFontSize == SharedConfig.fontSize) return;
        appliedFontSize = SharedConfig.fontSize;
        float metaSize = metaTextSize();
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, titleTextSize());
        date.setTextSize(TypedValue.COMPLEX_UNIT_DIP, metaSize);
        views.setTextSize(TypedValue.COMPLEX_UNIT_DIP, metaSize);
        float eyeScale = metaSize / 13f;
        viewsEye.setBounds(0, 0, Math.round(viewsEye.getIntrinsicWidth() * eyeScale), Math.round(viewsEye.getIntrinsicHeight() * eyeScale));
        views.setCompoundDrawables(viewsEye, null, null, null);
        preview.setTextSize(TypedValue.COMPLEX_UNIT_DIP, previewTextSize());
        body.setTextSize(TypedValue.COMPLEX_UNIT_DIP, bodyTextSize());
        more.setTextSize(TypedValue.COMPLEX_UNIT_DIP, previewTextSize());
    }

    /** Rebuilds text spans and measurements when the in-app message text size setting changes. */
    public void checkFontSize() {
        if (appliedFontSize == SharedConfig.fontSize) return;
        if (message != null) setMessage(message, album);
        else applyFontSize();
    }

    private TextView text(Context context, int size, int color) {
        return setupText(new TextView(context), size, color);
    }

    private TextView setupText(TextView view, int size, int color) {
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        ThemeBind.textColor(view, color, resourcesProvider);
        view.setIncludeFontPadding(false);
        view.setElegantTextHeight(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) view.setFallbackLineSpacing(false);
        if (Build.VERSION.SDK_INT >= 35) view.setLocalePreferredLineHeightForMinimumUsed(false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    public MessageObject getMessage() {
        return message;
    }

    public void setHost(Host host) {
        this.host = host;
    }

    /** Takes the row's progress from its host, e.g. when a cached view comes back during a morph. */
    public void syncProgress() {
        if (host != null && message != null) setProgress(host.getExpandProgress(message), host.getShowMoreProgress(message));
    }

    public void setProgress(float progress, float moreProgress) {
        progress = Math.max(0f, Math.min(1f, progress));
        moreProgress = Math.max(0f, Math.min(1f, moreProgress));
        if (this.progress == progress && this.moreProgress == moreProgress) return;
        this.progress = progress;
        this.moreProgress = moreProgress;
        updateVideoPlayback();
        requestLayout();
        invalidate();
    }

    public float getProgress() {
        return progress;
    }

    /** The row's height at its current progress, from the last measured layouts. */
    public int getMorphHeight() {
        return Math.round(lerp(compactHeight, expandedHeight, progress));
    }

    /** [NEWS-MORPH] The height at a progress, unrounded: the list places rows by it to the sub-pixel. */
    public float getHeightAt(float progress) {
        return lerp(compactHeight, expandedHeight, Math.max(0f, Math.min(1f, progress)));
    }

    /** Whether the expanded post is cut and Show more would reveal the rest. */
    public boolean isCut() {
        return progress > .5f && canShowMore() && moreProgress < 1f;
    }

    /** Whether the post, expanded, is cut before a Show more (whatever its progress now). */
    public boolean canShowMore() {
        return hasBody && bodyFullHeight > bodyCutHeight;
    }

    public void setSwipe(float offset, boolean expands) {
        if (swipeOffset == offset && swipeExpands == expands) return;
        swipeOffset = offset;
        swipeExpands = expands;
        invalidate();
    }

    public void setMessage(MessageObject message) {
        setMessage(message, null);
    }

    /** @param album messages of the album sorted by id, or null for a single message. */
    public void setMessage(MessageObject message, ArrayList<MessageObject> album) {
        applyFontSize();
        this.message = message;
        TLRPC.Message owner = message.messageOwner;
        long dialogId = message.getDialogId();
        TLObject peer = dialogId < 0 ? MessagesController.getInstance(currentAccount).getChat(-dialogId)
                : MessagesController.getInstance(currentAccount).getUser(dialogId);
        AvatarDrawable drawable = new AvatarDrawable();
        String name = "";
        int colorId = 0;
        if (peer instanceof TLRPC.Chat) {
            drawable.setInfo((TLRPC.Chat) peer);
            name = ((TLRPC.Chat) peer).title;
            colorId = ChatObject.getColorId((TLRPC.Chat) peer);
        } else if (peer instanceof TLRPC.User) {
            drawable.setInfo((TLRPC.User) peer);
            name = UserObject.getUserName((TLRPC.User) peer);
            colorId = UserObject.getColorId((TLRPC.User) peer);
        }
        nameColor = nameColor(colorId);
        avatar.setForUserOrChat(peer, drawable);
        ArrayList<String> highlighted = message.highlightedWords;
        CharSequence titleText = name;
        if (highlighted != null && !highlighted.isEmpty()) {
            CharSequence highlightedTitle = AndroidUtilities.highlightText(name, highlighted, resourcesProvider);
            if (highlightedTitle != null) titleText = highlightedTitle;
        }
        title.setText(Emoji.replaceEmoji(titleText, title.getPaint().getFontMetricsInt(), false));
        date.setText(formatPostDate(owner.date));
        views.setText(owner.views > 0 ? LocaleController.formatShortNumber(owner.views, null) : null);
        views.setVisibility(owner.views > 0 ? VISIBLE : GONE);
        boolean serviceLabel = TextUtils.isEmpty(owner.message) && owner.rich_message == null;
        // Like DialogCell: a post without a caption shows its media type in the chat list's accent keys.
        int labelColorKey = serviceLabel && owner.media != null && !message.isMediaEmpty() ? mediaLabelColorKey(message, album) : -1;
        CharSequence source = TextUtils.isEmpty(owner.message) ? mediaLabel(message, album) : owner.message;
        SpannableStringBuilder previewText = new SpannableStringBuilder(source == null ? "" : source);
        // [NEWS-EMOJI] Custom emoji by the post's entities, set before anything shifts the text (the media prefix, a search's cut).
        if (!TextUtils.isEmpty(owner.message) && owner.entities != null && !owner.entities.isEmpty() && previewText.length() == owner.message.length()) {
            MessageObject.replaceAnimatedEmoji(previewText, owner.entities, preview.getPaint().getFontMetricsInt());
        }
        if (!serviceLabel && message.caption != null && !hasAnyPicture(message, album)) {
            // Like DialogCell's needEmoji: a caption with no thumbnail beside it starts with its media type's emoji.
            previewText.insert(0, captionEmoji(message));
        }
        // Rich messageText already contains emoji sized for the chat. Rebuild them
        // for this preview instead of retaining their larger line metrics.
        for (Emoji.EmojiSpan emoji : previewText.getSpans(0, previewText.length(), Emoji.EmojiSpan.class)) {
            previewText.removeSpan(emoji);
        }
        for (int i = 0; i < previewText.length(); i++) {
            if (previewText.charAt(i) == '\n') previewText.replace(i, i + 1, " ");
        }
        if (!TextUtils.isEmpty(owner.message)) {
            MessageObject.addEntitiesToText(previewText, owner.entities, false, true, false, false);
        }
        // Like DialogCell: drop links, hashtags, mentions, monospace/code and block styles.
        for (Object span : previewText.getSpans(0, previewText.length(), Object.class)) {
            if (span instanceof ClickableSpan || span instanceof URLSpanMono || span instanceof TypefaceSpan || span instanceof CodeHighlighting.Span || span instanceof CodeHighlighting.ColorSpan || span instanceof QuoteSpan.QuoteStyleSpan || span instanceof ParagraphStyle) {
                previewText.removeSpan(span);
            } else if (span instanceof org.telegram.ui.Components.TypefaceSpan || span instanceof StyleSpan && ((StyleSpan) span).getStyle() == Typeface.BOLD) {
                previewText.removeSpan(span);
            } else if (span instanceof TextStyleSpan && ((TextStyleSpan) span).isBold()) {
                // Run may be shared with the chat message, so replace instead of mutating it.
                final int start = previewText.getSpanStart(span), end = previewText.getSpanEnd(span), flags = previewText.getSpanFlags(span);
                final TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun(((TextStyleSpan) span).getTextStyleRun());
                run.flags &= ~TextStyleSpan.FLAG_STYLE_BOLD;
                previewText.removeSpan(span);
                if (run.flags != 0) {
                    previewText.setSpan(new TextStyleSpan(run), start, end, flags);
                }
            }
        }
        if (labelColorKey >= 0) {
            previewText.setSpan(new ForegroundColorSpanThemable(labelColorKey, resourcesProvider), 0, previewText.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        CharSequence previewHighlighted = previewText;
        if (highlighted != null && !highlighted.isEmpty()) {
            // Like DialogCell: start the preview near the first match so it isn't cut off by the line limit.
            int index = previewText.toString().toLowerCase().indexOf(highlighted.get(0));
            if (index > 40) {
                int start = index - 20;
                while (start < index && !Character.isWhitespace(previewText.charAt(start))) start++;
                if (start < index) {
                    previewText.delete(0, start + 1);
                    previewText.insert(0, "…");
                }
            }
            CharSequence result = AndroidUtilities.highlightText(previewText, highlighted, resourcesProvider);
            if (result != null) previewHighlighted = result;
        }
        int previewExtra = previewTextSize() == 15 ? Math.max(dp(1), (int) (dp(PREVIEW_LINE) - preview.getPaint().getFontSpacing())) : dp(1);
        preview.setText(withLineSpacing(Emoji.replaceEmoji(previewHighlighted, preview.getPaint().getFontMetricsInt(), false), preview.getPaint(), previewExtra));
        previewAlpha = 1f;
        if (album == null || album.size() <= 1) {
            album = new ArrayList<>(1);
            album.add(message);
        }
        this.album = album;
        media.clear();
        for (MessageObject item : album) if (hasPicture(item)) media.add(item);
        // The expanded post keeps the text's paragraphs, entities and links; its pictures are the gallery's.
        CharSequence bodyText = null;
        if (!TextUtils.isEmpty(owner.message)) {
            SpannableStringBuilder text = new SpannableStringBuilder(owner.message);
            MessageObject.addEntitiesToText(text, owner.entities, false, true, false, false);
            bodyText = text;
        } else if (!serviceLabel || media.isEmpty()) {
            bodyText = message.messageText;
            if (labelColorKey >= 0 && !TextUtils.isEmpty(bodyText)) {
                SpannableStringBuilder label = new SpannableStringBuilder(bodyText);
                label.setSpan(new ForegroundColorSpanThemable(labelColorKey, resourcesProvider), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                bodyText = label;
            }
        }
        hasBody = !TextUtils.isEmpty(bodyText);
        if (hasBody && highlighted != null && !highlighted.isEmpty()) {
            CharSequence result = AndroidUtilities.highlightText(bodyText, highlighted, resourcesProvider);
            if (result != null) bodyText = result;
        }
        CharSequence bodyEmoji = hasBody ? Emoji.replaceEmoji(bodyText, body.getPaint().getFontMetricsInt(), false) : null;
        // [NEWS-EMOJI] The expanded text's custom emoji, as in the chat (LinksTextView draws them).
        if (hasBody && !TextUtils.isEmpty(owner.message) && owner.entities != null && !owner.entities.isEmpty() && bodyEmoji.length() == owner.message.length()) {
            bodyEmoji = MessageObject.replaceAnimatedEmoji(bodyEmoji, owner.entities, body.getPaint().getFontMetricsInt());
        }
        final FeedPostTextView postText = (FeedPostTextView) body;
        postText.setAccentColor(nameColor);
        postText.setPostText(hasBody ? withLineSpacing(new SpannableStringBuilder(bodyEmoji), body.getPaint(), dp(1)) : null,
            owner.noforwards || MessagesController.getInstance(currentAccount).isPeerNoForwards(dialogId));
        body.setAlpha(1f);
        mediaCount = 0;
        for (int i = 0; i < album.size() && mediaCount < thumbnails.length; i++) {
            BackupImageView thumbnail = thumbnails[mediaCount];
            thumbnail.setImageDrawable(null);
            if (setThumbnail(thumbnail, album.get(i))) {
                if (mediaCount < durations.length) durations[mediaCount].setText(videoDuration(album.get(i)));
                mediaCount++;
            }
        }
        hasThumbnail = mediaCount > 0;
        for (int i = 0; i < thumbnails.length; i++) {
            thumbnails[i].setVisibility(i < mediaCount ? VISIBLE : GONE);
            if (i >= mediaCount) thumbnails[i].setImageDrawable(null);
        }
        radiiUniform = mediaCount < 3;
        applyThumbnailRadii(radiiUniform);
        for (int i = 0; i < durations.length; i++) {
            TextView duration = durations[i];
            duration.setVisibility(i < mediaCount && mediaCount <= 2 && !TextUtils.isEmpty(duration.getText()) ? VISIBLE : GONE);
        }
        bindGallery();
        setContentDescription(name + ", " + date.getText() + ", " + preview.getText());
        if (host != null) {
            progress = Math.max(0f, Math.min(1f, host.getExpandProgress(message)));
            moreProgress = Math.max(0f, Math.min(1f, host.getShowMoreProgress(message)));
        }
        // [NEWS-PREFETCH] An expanded row asks for its pictures as it is bound (ahead of the scroll), not at its first layout.
        if (progress > 0f) loadGallery();
        requestLayout();
    }

    /** A post's age: minutes, then hours through its first day; after that the usual short date. */
    private static String formatPostDate(int date) {
        long age = System.currentTimeMillis() / 1000 - date;
        if (age >= 60 * 60 && age < 24 * 60 * 60) {
            return LocaleController.formatPluralString("ShortHoursAgo", (int) (age / (60 * 60)));
        }
        return LocaleController.formatShortDate(date);
    }

    private int nameColor(int colorId) {
        if (colorId < 7) return Theme.getColor(Theme.keys_avatar_nameInMessage[colorId], resourcesProvider);
        MessagesController.PeerColors colors = MessagesController.getInstance(currentAccount).peerColors;
        MessagesController.PeerColor color = colors != null ? colors.getColor(colorId) : null;
        return color != null ? color.getColor(0, resourcesProvider) : Theme.getColor(Theme.keys_avatar_nameInMessage[0], resourcesProvider);
    }

    /** The compact square of three pictures rounds only its outer corners; anything else rounds every one. */
    private void applyThumbnailRadii(boolean uniform) {
        int r = dp(8);
        if (!uniform) {
            thumbnails[0].getImageReceiver().setRoundRadius(r, 0, 0, r);
            thumbnails[1].getImageReceiver().setRoundRadius(0, r, 0, 0);
            thumbnails[2].getImageReceiver().setRoundRadius(0, 0, r, 0);
        } else {
            for (BackupImageView thumbnail : thumbnails) thumbnail.setRoundRadius(r);
        }
    }

    private void bindGallery() {
        galleryLoaded = false;
        thumbnailsUpgraded = false;
        gallery.scrollTo(0, 0);
        while (galleryImages.size() < media.size()) {
            BackupImageView image = new GalleryImage(getContext());
            image.setRoundRadius(dp(10));
            // No fade of its own: a thumbnail covers the picture until it has loaded, then hands over in one frame.
            image.getImageReceiver().setCrossfadeAlpha((byte) 2);
            image.getImageReceiver().setDelegate((receiver, set, thumb, memCache) -> {
                if (set && !thumb && progress >= 1f) post(this::requestLayout);
            });
            image.setTag(galleryImages.size());
            galleryImages.add(image);
            strip.addView(image);
            TextView duration = durationLabel(getContext());
            duration.setTag(galleryDurations.size());
            galleryDurations.add(duration);
            strip.addView(duration);
        }
        for (int i = 0; i < galleryImages.size(); i++) {
            BackupImageView image = galleryImages.get(i);
            TextView duration = galleryDurations.get(i);
            image.setImageDrawable(null);
            boolean visible = i < media.size();
            image.setVisibility(visible ? VISIBLE : GONE);
            String text = visible ? videoDuration(media.get(i)) : null;
            ((DurationLabel) duration).reset();
            duration.setText(text);
            duration.setVisibility(TextUtils.isEmpty(text) ? GONE : VISIBLE);
            // A video that plays in the gallery wears no play button; one that doesn't (autoplay off, not loadable) does.
            ((GalleryImage) image).setVideo(visible && media.get(i).isVideo() && !canAutoplay(media.get(i)));
        }
        AndroidUtilities.cancelRunOnUIThread(videoTicker);
    }

    // MARK: [NEWS-VIDEO] playing videos, as a chat's

    /** A gallery picture; a video that doesn't play in place wears the chat's play button (it opens the viewer). */
    private static class GalleryImage extends BackupImageView {
        private boolean video;
        private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final org.telegram.ui.Components.MediaActionDrawable playIcon = new org.telegram.ui.Components.MediaActionDrawable();

        GalleryImage(Context context) {
            super(context);
            circlePaint.setColor(0x66000000);
            playIcon.setIcon(org.telegram.ui.Components.MediaActionDrawable.ICON_PLAY, false);
            playIcon.setColor(0xffffffff);
        }

        void setVideo(boolean video) {
            if (this.video != video) {
                this.video = video;
                invalidate();
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!video) return;
            final int cx = getWidth() / 2, cy = getHeight() / 2, r = dp(22);
            canvas.drawCircle(cx, cy, r, circlePaint);
            playIcon.setBounds(cx - r, cy - r, cx + r, cy + r);
            playIcon.draw(canvas);
        }
    }

    /**
     * A video's time: its length, or, while it plays in the gallery, what is left of it with the chat's muted sign
     * (ChatMessageCell.updatePlayingMessageProgress). A tick that keeps the width changes the text without a layout.
     */
    private static class DurationLabel extends TextView {
        private boolean live, suppressLayout;

        DurationLabel(Context context) {
            super(context);
        }

        void reset() {
            if (live) {
                live = false;
                setCompoundDrawables(null, null, null, null);
            }
        }

        void setRemaining(String text) {
            if (!live) {
                live = true;
                android.graphics.drawable.Drawable muted = getContext().getResources().getDrawable(R.drawable.video_muted).mutate();
                muted.setBounds(0, 0, dp(14), dp(14));
                setCompoundDrawablePadding(dp(2));
                setCompoundDrawables(muted, null, null, null);
            }
            if (TextUtils.equals(getText(), text)) return;
            final float width = getPaint().measureText(text) + getCompoundPaddingLeft() + getCompoundPaddingRight();
            suppressLayout = getWidth() > 0 && width <= getWidth();
            setText(text);
            suppressLayout = false;
        }

        @Override public void requestLayout() {
            if (suppressLayout) {
                invalidate();
                return;
            }
            super.requestLayout();
        }
    }

    private final Runnable videoTicker = this::tickVideos;

    /** While a gallery video plays, its time counts down; the tick stops once none is playing or the row is gone. */
    private void tickVideos() {
        AndroidUtilities.cancelRunOnUIThread(videoTicker);
        if (!isAttachedToWindow() || !galleryLoaded) return;
        boolean any = false;
        for (int i = 0; i < media.size() && i < galleryImages.size(); i++) {
            MessageObject item = media.get(i);
            if (!item.isVideo()) continue;
            any = true;
            org.telegram.ui.Components.AnimatedFileDrawable animation = galleryImages.get(i).getImageReceiver().getAnimation();
            if (animation == null || animation.getDurationMs() <= 0) continue;
            int remaining = Math.max(0, (int) ((animation.getDurationMs() - animation.getCurrentProgressMs()) / 1000));
            ((DurationLabel) galleryDurations.get(i)).setRemaining(AndroidUtilities.formatShortDuration(remaining));
        }
        if (any) AndroidUtilities.runOnUIThread(videoTicker, 250);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (galleryLoaded) tickVideos();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        AndroidUtilities.cancelRunOnUIThread(videoTicker);
    }

    /**
     * The gallery's pictures are big, so they load only once the row starts to expand. The thumbnails that travel
     * into the gallery take the very same pictures, so the hand-over at the end of the morph is invisible.
     */
    private void loadGallery() {
        if (galleryLoaded || media.isEmpty()) return;
        galleryLoaded = true;
        if (galleryFilters.length != media.size()) galleryFilters = new String[media.size()];
        for (int i = 0; i < media.size(); i++) {
            // [NEWS-PREFETCH] Decoded to the screen, not to the laid-out picture: an expanded row starts loading when it is
            // bound, a little before it scrolls in, instead of at its first layout (a frame of blur before every post).
            galleryFilters[i] = galleryFilter();
            MessageObject item = media.get(i);
            if (canAutoplay(item)) {
                setVideo(galleryImages.get(i), item, galleryFilters[i], progress >= 1f);
            } else {
                setPicture(galleryImages.get(i), item, AndroidUtilities.getPhotoSize(), false, galleryFilters[i]);
            }
        }
        for (int i = 0; i < mediaCount && i < media.size(); i++) {
            setPicture(thumbnails[i], media.get(i), AndroidUtilities.getPhotoSize(), false, galleryFilters[i], true);
        }
        thumbnailsUpgraded = true;
        videosPlaying = progress >= 1f;
        tickVideos();
    }

    /**
     * [NEWS-MORPH] The gallery's videos play only while the row rests expanded. Mid-morph they hold their frame: every
     * new frame of a playing video is a full-size texture upload, and with a few of them on screen the uploads took
     * most of each animation frame.
     */
    private boolean videosPlaying;

    private void updateVideoPlayback() {
        boolean play = progress >= 1f;
        if (!galleryLoaded || play == videosPlaying) return;
        videosPlaying = play;
        for (int i = 0; i < media.size() && i < galleryImages.size(); i++) {
            if (!media.get(i).isVideo()) continue;
            ImageReceiver receiver = galleryImages.get(i).getImageReceiver();
            receiver.setAllowStartAnimation(play);
            if (play) receiver.startAnimation();
            else receiver.stopAnimation();
        }
    }

    /** Videos play muted in the gallery under the chat's autoplay rule. */
    private boolean canAutoplay(MessageObject message) {
        return message.isVideo() && !message.isRoundVideo() && SharedConfig.isAutoplayVideo() && !message.isHiddenSensitive() && !message.hasMediaSpoilers() && (
            message.mediaExists || message.attachPathExists || message.canStreamVideo() && DownloadController.getInstance(currentAccount).canDownloadMedia(message)
        );
    }

    private static void setVideo(BackupImageView view, MessageObject message, String filter, boolean play) {
        TLRPC.Document document = message.getDocument();
        TLRPC.PhotoSize poster = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, AndroidUtilities.getPhotoSize(), false, null, true);
        TLRPC.PhotoSize small = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 40);
        ImageReceiver receiver = view.getImageReceiver();
        receiver.setAllowDecodeSingleFrame(true);
        receiver.setAllowStartAnimation(play);
        receiver.setAutoRepeat(1);
        receiver.setImage(ImageLocation.getForDocument(document), ImageLoader.AUTOPLAY_FILTER,
            ImageLocation.getForDocument(poster, document), filter,
            small != null && small != poster ? ImageLocation.getForDocument(small, document) : null, filter + "_b",
            message.strippedThumb, document.size, null, message, 0);
        if (play) receiver.startAnimation();
    }

    /** The gallery picture under a point of the cell, once expanded; -1 elsewhere. */
    public int getGalleryIndexAt(float x, float y) {
        if (progress < 1f || gallery.getVisibility() != VISIBLE || y < gallery.getTop() || y > gallery.getBottom()) return -1;
        float position = x + gallery.getScrollX() - galleryStart();
        for (int i = 0; i < itemX.length; i++) {
            if (position >= itemX[i] && position <= itemX[i] + itemW[i]) return i;
        }
        return -1;
    }

    public boolean isInGallery(float x, float y) {
        return progress > 0f && gallery.getVisibility() == VISIBLE && y >= gallery.getTop() && y <= gallery.getBottom();
    }

    public ArrayList<MessageObject> getMedia() {
        return media;
    }

    public BackupImageView getGalleryImage(int index) {
        return index >= 0 && index < galleryImages.size() ? galleryImages.get(index) : null;
    }

    private int galleryStart() {
        return LocaleController.isRTL ? dp(14) : expandedColumn();
    }

    private int galleryEnd() {
        return LocaleController.isRTL ? expandedColumn() : dp(14);
    }

    /** One picture keeps its aspect in the column; several share one height and scroll sideways. */
    private void measureGallery(int columnWidth) {
        int count = media.size();
        if (itemX.length != count) {
            itemX = new int[count];
            itemW = new int[count];
        }
        if (count == 0) {
            galleryHeight = 0;
            return;
        }
        if (count == 1) {
            float aspect = aspectRatio(media.get(0));
            float height = Math.min(columnWidth / aspect, Math.min(dp(420), columnWidth * 1.25f));
            itemW[0] = (int) Math.min(columnWidth, height * aspect);
            galleryHeight = (int) Math.max(height, dp(120));
            return;
        }
        galleryHeight = (int) Math.min(dp(220), columnWidth * .75f);
        int x = 0;
        for (int i = 0; i < count; i++) {
            float aspect = aspectRatio(media.get(i));
            itemX[i] = x;
            itemW[i] = (int) Math.min(columnWidth, Math.max(galleryHeight * .5f, Math.min(galleryHeight * 1.6f, galleryHeight * aspect)));
            x += itemW[i] + dp(4);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        float p = progress;
        int unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);

        // Compact: avatar, name and date on one line, up to three lines of preview, pictures on the side.
        int available = width - (hasThumbnail ? dp(40) + mediaWidth() : dp(25));
        int column = width - expandedColumn() - dp(14);
        int dateWidth = (int) Math.ceil(date.getPaint().measureText(date.getText().toString()));
        views.measure(unspecified, unspecified);
        date.measure(unspecified, unspecified);
        int viewsWidth = views.getVisibility() == GONE ? 0 : views.getMeasuredWidth() + dp(10);
        float scale = titleScale();
        int compactTitle = available - dp(compactAvatarDp() + 12) - dateWidth;
        int expandedTitle = column - dateWidth - viewsWidth - dp(8);
        int titleMax = Math.max(0, (int) (lerp(compactTitle, expandedTitle, p) / scale));
        title.measure(MeasureSpec.makeMeasureSpec(titleMax, MeasureSpec.AT_MOST), unspecified);

        int compactHeaderH = Math.max(dp(compactAvatarDp()), Math.max(date.getMeasuredHeight(), Math.round(title.getMeasuredHeight() * (13f / 15f))));
        compactPreviewTop = dp(10) + compactHeaderH + dp(5);
        int expandedHeaderH = Math.max(dp(20), Math.max(title.getMeasuredHeight(), Math.max(date.getMeasuredHeight(), views.getMeasuredHeight())));
        expandedBodyTop = dp(12) + expandedHeaderH + dp(4);

        preview.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.EXACTLY), unspecified);
        int half = (dp(72) - dp(2)) / 2;
        // Short text-only posts shrink; media rows retain enough room for the 72dp image.
        compactHeight = Math.max(compactPreviewTop + preview.getMeasuredHeight() + dp(11), hasThumbnail ? dp(94) : 0);

        // Expanded: avatar beside the column; name, views and date over the whole text and the gallery.
        body.measure(MeasureSpec.makeMeasureSpec(column, MeasureSpec.EXACTLY), unspecified);
        bodyFullHeight = hasBody ? body.getMeasuredHeight() : 0;
        Layout layout = body.getLayout();
        bodyCutHeight = layout != null && layout.getLineCount() > MAX_LINES ? layout.getLineBottom(MAX_LINES - 1) : bodyFullHeight;
        boolean cut = bodyCutHeight < bodyFullHeight;
        int bodyVisible = Math.round(lerp(bodyCutHeight, bodyFullHeight, moreProgress));
        bodyClip.measure(MeasureSpec.makeMeasureSpec(column, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bodyVisible, MeasureSpec.EXACTLY));
        more.measure(unspecified, unspecified);
        int moreRowHeight = Math.max(dp(20), more.getMeasuredHeight()) + dp(4);
        int moreHeight = cut ? Math.round(moreRowHeight * (1f - moreProgress)) : 0;
        measureGallery(column);
        gallery.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(galleryHeight, MeasureSpec.EXACTLY));
        int contentBottom = expandedBodyTop + (hasBody ? bodyVisible + moreHeight : 0);
        if (galleryHeight > 0) contentBottom = galleryTop(bodyVisible + moreHeight) + galleryHeight;
        expandedHeight = Math.max(dp(12 + expandedAvatarDp() + 12), contentBottom + dp(12));

        // [NEWS-MORPH] The avatar keeps its expanded box and only scales (compact size at p=0): a size measured in whole
        // pixels stepped visibly as the spring slowed into the end.
        int avatarSize = dp(expandedAvatarDp());
        avatar.measure(MeasureSpec.makeMeasureSpec(avatarSize, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(avatarSize, MeasureSpec.EXACTLY));
        for (int i = 0; i < thumbnails.length; i++) {
            int w = mediaCount >= 3 ? half : mediaCount == 2 ? dp(PAIR_WIDTH) : dp(72), h = mediaCount >= 3 && i > 0 ? half : dp(72);
            if (i < mediaCount && i < itemW.length && p > 0) {
                w = Math.round(lerp(w, itemW[i], p));
                h = Math.round(lerp(h, galleryHeight, p));
            }
            thumbnails[i].measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }
        for (TextView duration : durations) {
            duration.measure(MeasureSpec.makeMeasureSpec(mediaCount == 2 ? dp(PAIR_WIDTH - 8) : dp(64), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(dp(16), MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(width, Math.round(lerp(compactHeight, expandedHeight, p)));
    }

    private int galleryTop(int textHeight) {
        return hasBody ? expandedBodyTop + textHeight + dp(8) : expandedBodyTop + dp(4);
    }

    private float titleScale() {
        return lerp(13f / 15f, 1f, progress);
    }

    /** Places a view by its drawn (scaled) top-left corner in left-to-right coordinates, mirrored for RTL. */
    private void place(View view, float x, float y, float scale) {
        int w = view.getMeasuredWidth(), h = view.getMeasuredHeight();
        view.setPivotX(LocaleController.isRTL ? w : 0);
        view.setPivotY(0);
        view.setScaleX(scale);
        view.setScaleY(scale);
        // Whole pixels for the layout, the fraction as a translation: a slow end of the morph glides instead of stepping.
        float fx = LocaleController.isRTL ? getMeasuredWidth() - x - w : x;
        int left = (int) Math.floor(fx), top = (int) Math.floor(y);
        view.layout(left, top, left + w, top + h);
        view.setTranslationX(fx - left);
        view.setTranslationY(y - top);
    }

    private static float range(float value, float from, float to) {
        return Math.max(0f, Math.min(1f, (value - from) / (to - from)));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = getMeasuredWidth();
        float p = progress;
        boolean rtl = LocaleController.isRTL;

        int compactAvatar = compactAvatarDp(), expandedAvatar = expandedAvatarDp();
        int compactHeaderH = Math.max(dp(compactAvatar), Math.max(date.getMeasuredHeight(), Math.round(title.getMeasuredHeight() * (13f / 15f))));
        float compactHeaderCY = dp(10) + compactHeaderH / 2f;
        float expandedHeaderCY = dp(12) + Math.max(dp(20), Math.max(title.getMeasuredHeight(), Math.max(date.getMeasuredHeight(), views.getMeasuredHeight()))) / 2f;
        float headerCY = lerp(compactHeaderCY, expandedHeaderCY, p);

        avatar.setRoundRadius(dp(expandedAvatar) / 2);
        place(avatar, dp(14), lerp(compactHeaderCY - dp(compactAvatar) / 2f, dp(12), p), lerp((float) compactAvatar, (float) expandedAvatar, p) / expandedAvatar);

        float scale = titleScale();
        float titleWidth = title.getMeasuredWidth() * scale;
        int compactTitleX = dp(14 + compactAvatar + 6);
        int expColumn = expandedColumn();
        title.setTextColor(ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider), nameColor, p));
        place(title, lerp(compactTitleX, expColumn, p), headerCY - title.getMeasuredHeight() * scale / 2f, scale);
        float dateX = lerp(compactTitleX + titleWidth + dp(6), width - dp(14) - date.getMeasuredWidth(), p);
        float dateY = headerCY - date.getMeasuredHeight() / 2f;
        place(date, dateX, dateY, 1f);
        // The views ride beside the time, appearing on its left as it travels to the right edge.
        float viewsScale = lerp(.7f, 1f, p);
        place(views, dateX - dp(10) - views.getMeasuredWidth(), dateY + (date.getMeasuredHeight() - views.getMeasuredHeight()) / 2f, 1f);
        views.setPivotX(LocaleController.isRTL ? 0 : views.getMeasuredWidth());
        views.setPivotY(views.getMeasuredHeight() / 2f);
        views.setScaleX(viewsScale);
        views.setScaleY(viewsScale);
        views.setAlpha(p);

        // The preview grows into the post's text while the text arrives from the preview's place.
        float textX = lerp(dp(14), expColumn, p), textY = lerp(compactPreviewTop, expandedBodyTop, p);
        float previewLeaving = range(p, 0f, .6f), bodyAlpha = range(p, .3f, 1f);
        place(preview, textX, textY, lerp(1f, (float) bodyTextSize() / previewTextSize(), p));
        preview.setVisibility(previewLeaving < 1f ? VISIBLE : INVISIBLE);
        preview.setAlpha(previewAlpha * (1f - previewLeaving));
        float bodyScale = lerp((float) previewTextSize() / bodyTextSize(), 1f, p);
        place(bodyClip, textX, textY, bodyScale);
        body.layout(0, 0, body.getMeasuredWidth(), body.getMeasuredHeight());
        bodyClip.setAlpha(bodyAlpha);
        bodyClip.setVisibility(hasBody && bodyAlpha > 0 ? VISIBLE : INVISIBLE);
        boolean cut = bodyCutHeight < bodyFullHeight;
        place(more, textX, textY + (bodyClip.getMeasuredHeight() + dp(4)) * bodyScale, 1f);
        float moreAlpha = cut ? bodyAlpha * (1f - moreProgress) : 0f;
        more.setAlpha(moreAlpha);
        more.setVisibility(moreAlpha > 0 ? VISIBLE : INVISIBLE);

        int moreHeight = cut ? Math.round((Math.max(dp(20), more.getMeasuredHeight()) + dp(4)) * (1f - moreProgress)) : 0;
        int galleryTop = galleryTop(bodyClip.getMeasuredHeight() + moreHeight);
        gallery.layout(0, galleryTop, width, galleryTop + gallery.getMeasuredHeight());
        boolean galleryVisible = p > 0 && !media.isEmpty();
        gallery.setVisibility(galleryVisible ? VISIBLE : INVISIBLE);
        // Back in compact the thumbnails keep the gallery's pictures: reloading the small ones would flash a blur.
        if (galleryVisible) loadGallery();
        for (int i = 0; i < galleryImages.size(); i++) {
            // A thumbnail stands in for its picture until it has landed and the picture has loaded; the rest fade in.
            galleryImages.get(i).setAlpha(i < mediaCount ? (isLanded(i) ? 1f : 0f) : p);
            galleryDurations.get(i).setAlpha(i < mediaCount ? range(p, .6f, 1f) : p);
        }

        // Each thumbnail travels from the side into its picture in the gallery.
        boolean uniform = p > 0 || mediaCount < 3;
        if (uniform != radiiUniform) applyThumbnailRadii(radiiUniform = uniform);
        if (p > 0) for (int i = 0; i < mediaCount; i++) thumbnails[i].setRoundRadius(Math.round(lerp(dp(8), dp(10), p)));
        int imageLeft = rtl ? dp(11) : width - dp(11) - mediaWidth();
        int top = dp(10), size = dp(72), halfSize = (dp(72) - dp(2)) / 2;
        for (int i = 0; i < mediaCount; i++) {
            float x, y = top;
            if (mediaCount >= 3) {
                x = i == 0 ? imageLeft : imageLeft + size - halfSize;
                if (i == 2) y = top + size - halfSize;
            } else {
                x = imageLeft + i * dp(PAIR_WIDTH + 4);
            }
            if (p > 0 && i < itemX.length) {
                float galleryX = galleryStart() + itemX[i] - gallery.getScrollX();
                x = lerp(x, galleryX, p);
                y = lerp(y, galleryTop, p);
            }
            BackupImageView thumbnail = thumbnails[i];
            int left = Math.round(x), tt = Math.round(y);
            thumbnail.layout(left, tt, left + thumbnail.getMeasuredWidth(), tt + thumbnail.getMeasuredHeight());
            thumbnail.setAlpha(isLanded(i) ? 0f : 1f);
        }
        for (int i = 0; i < durations.length; i++) {
            TextView duration = durations[i];
            BackupImageView thumbnail = thumbnails[i];
            int right = thumbnail.getRight() - dp(4), bottom = thumbnail.getBottom() - dp(4);
            duration.layout(right - duration.getMeasuredWidth(), bottom - dp(16), right, bottom);
            duration.setAlpha(1f - range(p, 0f, .4f));
        }
    }

    private boolean hasLoadingStandIn() {
        if (progress < 1f) return false;
        for (int i = 0; i < mediaCount; i++) if (!isLanded(i)) return true;
        return false;
    }

    private boolean isLanded(int index) {
        return progress >= 1f && index < galleryImages.size() && galleryImages.get(index).getImageReceiver().hasImageLoaded();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        float offset = swipeOffset;
        if (offset == 0) {
            super.dispatchDraw(canvas);
            drawDivider(canvas);
            return;
        }
        boolean rtl = LocaleController.isRTL;
        int width = getWidth(), height = getHeight();
        float revealLeft = rtl ? width - offset : 0, revealRight = rtl ? width : offset;
        swipePaint.setColor(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider));
        canvas.drawRect(revealLeft, 0, revealRight, height, swipePaint);
        if (swipeIcon == null || swipeIconExpands != swipeExpands) {
            swipeIconExpands = swipeExpands;
            swipeIcon = ContextCompat.getDrawable(getContext(), swipeExpands ? R.drawable.news_expanded : R.drawable.news_compact).mutate();
            swipeIcon.setColorFilter(new PorterDuffColorFilter(0xffffffff, PorterDuff.Mode.SRC_IN));
        }
        String label = LocaleController.getString(swipeExpands ? R.string.NewsExpandPost : R.string.NewsCollapsePost);
        float reached = Math.min(1f, offset / dp(SWIPE_THRESHOLD));
        float cx = rtl ? width - dp(SWIPE_THRESHOLD) / 2f : dp(SWIPE_THRESHOLD) / 2f, cy = height / 2f;
        canvas.save();
        canvas.clipRect(revealLeft, 0, revealRight, height);
        float iconScale = lerp(.6f, 1f, reached) * (reached >= 1f ? 1.1f : 1f);
        int iconSize = dp(24);
        canvas.save();
        canvas.scale(iconScale, iconScale, cx, cy - dp(8));
        swipeIcon.setBounds((int) (cx - iconSize / 2f), (int) (cy - dp(8) - iconSize / 2f), (int) (cx + iconSize / 2f), (int) (cy - dp(8) + iconSize / 2f));
        swipeIcon.setAlpha((int) (255 * reached));
        swipeIcon.draw(canvas);
        canvas.restore();
        swipeTextPaint.setAlpha((int) (255 * reached));
        canvas.drawText(label, cx - swipeTextPaint.measureText(label) / 2f, cy + dp(18), swipeTextPaint);
        canvas.restore();
        canvas.save();
        canvas.translate(rtl ? -offset : offset, 0);
        swipePaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider));
        canvas.drawRect(0, 0, width, height, swipePaint);
        super.dispatchDraw(canvas);
        drawDivider(canvas);
        canvas.restore();
    }

    private boolean drawingScrim, scrimHidden;

    // Lifted into a menu: gone from the screen, still in the list for the glass over it (see the feed list's drawChild).
    @Override
    public void setScrimHidden(boolean hidden) {
        if (scrimHidden == hidden) return;
        scrimHidden = hidden;
        if (getParent() instanceof View) ((View) getParent()).invalidate();
    }

    public boolean isScrimHidden() {
        return scrimHidden;
    }

    // Lifted into a menu as a card: no divider.
    @Override
    public void drawScrim(Canvas canvas, float progress) {
        drawingScrim = true;
        draw(canvas);
        drawingScrim = false;
    }

    @Override
    public void getBounds(android.graphics.RectF bounds) {
        bounds.set(0, 0, getWidth(), getHeight());
    }

    private void drawDivider(Canvas canvas) {
        if (!needDivider || drawingScrim) return;
        float start = lerp(dp(14), expandedColumn(), progress);
        if (LocaleController.isRTL) canvas.drawLine(0, getHeight() - 1, getWidth() - start, getHeight() - 1, Theme.dividerPaint);
        else canvas.drawLine(start, getHeight() - 1, getWidth(), getHeight() - 1, Theme.dividerPaint);
    }

    public static class Factory extends UItem.UItemFactory<FeedItemCell> {
        static { setup(new Factory()); }
        @Override
        public FeedItemCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new FeedItemCell(context, currentAccount, resourcesProvider);
        }
        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            FeedItemCell cell = (FeedItemCell) view;
            cell.needDivider = divider;
            cell.setHost(listView instanceof Host ? (Host) listView : null);
            cell.setSwipe(0, false);
            cell.setScrimHidden(false);
            cell.setMessage((MessageObject) item.object, (ArrayList<MessageObject>) item.object2);
            cell.invalidate();
        }
        public static UItem of(MessageObject message) {
            return of(message, null);
        }
        public static UItem of(MessageObject message, ArrayList<MessageObject> album) {
            UItem item = UItem.ofFactory(Factory.class);
            item.object = message;
            item.object2 = album == null ? null : new ArrayList<>(album);
            item.id = message.getId();
            item.longValue = message.getDialogId();
            return item;
        }
        @Override
        public boolean equals(UItem a, UItem b) { return a.id == b.id && a.longValue == b.longValue; }
        @Override
        public boolean contentsEquals(UItem a, UItem b) { return a.object == b.object && java.util.Objects.equals(a.object2, b.object2) && a.hideDivider == b.hideDivider; }
    }
}
