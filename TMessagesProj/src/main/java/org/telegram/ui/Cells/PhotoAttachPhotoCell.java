/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui.Cells;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.core.math.MathUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.ChatAttachAlertPhotoLayout;
import org.telegram.ui.Components.CheckBox2;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.spoilers.SpoilerEffect;
import org.telegram.ui.Components.spoilers.SpoilerEffect2;
import org.telegram.ui.PhotoViewer;
import org.telegram.utils.grid.GridZoomCell;

public class PhotoAttachPhotoCell extends FrameLayout implements GridZoomCell {

    public BackupImageView imageView;
    private FrameLayout container;
    private FrameLayout checkFrame;
    private CheckBox2 checkBox;
    private ImageView videoPlayImageView;
    private TextView videoTextView;
    private FrameLayout videoInfoContainer;
    private AnimatorSet animatorSet;
    private boolean isLast;
    private boolean allowLivePhotos;
    private final Runnable onLivePhotoLoaded = () -> imageView.invalidate();
    private boolean pressed;
    private static Rect rect = new Rect();
    private PhotoAttachPhotoCellDelegate delegate;
    private boolean itemSizeChanged;
    private boolean needCheckShow;
    private int itemSize;
    /** The gap under the square, inside the cell (PhotoPickerActivity's grid); 0 where the grid's decoration makes it. */
    private int itemBottomGap;
    /** The size comes from the grid's layout (setGridSized), not from setItemSize. */
    private boolean gridSized;
    private boolean isVertical;
    private boolean zoomOnSelect = true;

    private MediaController.PhotoEntry photoEntry;
    private MediaController.SearchImage searchEntry;

    private Paint backgroundPaint = new Paint();
    private AnimatorSet animator;
    private final Theme.ResourcesProvider resourcesProvider;

    private SpoilerEffect spoilerEffect;
    private SpoilerEffect2 spoilerEffect2;
    private boolean hasSpoiler;
    private boolean highQuality;

    private long stars;
    private boolean starsSelectedMultiple;

    private Path path = new Path();
    private float spoilerRevealX;
    private float spoilerRevealY;
    private float spoilerMaxRadius;
    private float spoilerRevealProgress;

    private Bitmap imageViewCrossfadeSnapshot;
    private Float crossfadeDuration;

    private float zoomScale = 1f;
    private float markScale = 1f;
    private float markPulse = 1f;
    private final PlaceholderDrawable placeholder = new PlaceholderDrawable();
    private float imageViewCrossfadeProgress = 1f;

    public interface PhotoAttachPhotoCellDelegate {
        void onCheckClick(PhotoAttachPhotoCell v);
    }

    public PhotoAttachPhotoCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;

        setWillNotDraw(false);

        container = new FrameLayout(context) {
            @Override
            protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
                if (spoilerEffect2 != null && child == imageView) {
                    boolean r = super.drawChild(canvas, child, drawingTime);
                    if (hasSpoiler && spoilerRevealProgress != 1f && (photoEntry == null || !photoEntry.isAttachSpoilerRevealed)) {
                        if (spoilerRevealProgress != 0f) {
                            canvas.save();
                            path.rewind();
                            path.addCircle(spoilerRevealX, spoilerRevealY, spoilerMaxRadius * spoilerRevealProgress, Path.Direction.CW);
                            canvas.clipPath(path, Region.Op.DIFFERENCE);
                        }
//                        float alphaProgress = CubicBezierInterpolator.DEFAULT.getInterpolation(1f - imageViewCrossfadeProgress);
//                        float alpha = hasSpoiler ? alphaProgress : 1f - alphaProgress;
                        spoilerEffect2.draw(canvas, container, imageView.getMeasuredWidth(), imageView.getMeasuredHeight());
                        if (photoEntry != null && photoEntry.starsAmount > 0) {
                            imageView.drawBlurredText(canvas, 1f);
                        }
                        if (spoilerRevealProgress != 0f) {
                            canvas.restore();
                        }
                    }
                    return r;
                }
                return super.drawChild(canvas, child, drawingTime);
            }
        };
        addView(container, LayoutHelper.createFrame(80, 80));
        imageView = new BackupImageView(context) {
            private Paint crossfadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private long lastUpdate;
            private Drawable livePhotoIcon;
            private Drawable livePhotoIconOff;

            @Override
            protected void onDraw(Canvas canvas) {
                ImageReceiver imageReceiver = animatedEmojiDrawable != null ? animatedEmojiDrawable.getImageReceiver() : this.imageReceiver;
                if (imageReceiver == null) {
                    return;
                }
                if (width != -1 && height != -1) {
                    imageReceiver.setImageCoords((getWidth() - width) / 2, (getHeight() - height) / 2, width, height);
                    blurImageReceiver.setImageCoords((getWidth() - width) / 2, (getHeight() - height) / 2, width, height);
                } else {
                    imageReceiver.setImageCoords(0, 0, getWidth(), getHeight());
                    blurImageReceiver.setImageCoords(0, 0, getWidth(), getHeight());
                }
                // the view's square is covered: by what it draws (the gray while there is no picture, it fades in, it is
                // hidden or smaller than the square; the sheet's color under a picture with transparency), or by the
                // gallery's grid, which fills the square with that color itself (see setSquareFilledByGrid)
                if (!squareFilledByGrid) {
                    final int color = squareColor();
                    if (color != 0) {
                        backgroundPaint.setColor(color);
                        canvas.drawRect(0, 0, getWidth(), getHeight(), backgroundPaint);
                    }
                }
                imageReceiver.draw(canvas);

                if (hasSpoiler && spoilerRevealProgress != 1f && (photoEntry == null || !photoEntry.isAttachSpoilerRevealed)) {
                    if (spoilerRevealProgress != 0f) {
                        canvas.save();
                        path.rewind();
                        path.addCircle(spoilerRevealX, spoilerRevealY, spoilerMaxRadius * spoilerRevealProgress, Path.Direction.CW);
                        canvas.clipPath(path, Region.Op.DIFFERENCE);
                    }

                    blurImageReceiver.draw(canvas);
                    if (spoilerEffect2 == null) {
                        if (spoilerEffect == null) {
                            spoilerEffect = new SpoilerEffect();
                            spoilerEffect.setColor(ColorUtils.setAlphaComponent(Color.WHITE, (int) (Color.alpha(Color.WHITE) * 0.325f)));
                        }
                        spoilerEffect.setBounds(0, 0, getWidth(), getHeight());
                        spoilerEffect.draw(canvas);
                    }
                    invalidate();

                    if (spoilerRevealProgress != 0f) {
                        canvas.restore();
                    }
                }

                if (imageViewCrossfadeProgress != 1f && imageViewCrossfadeSnapshot != null) {
                    crossfadePaint.setAlpha((int) (CubicBezierInterpolator.DEFAULT.getInterpolation(1f - imageViewCrossfadeProgress) * 0xFF));
                    canvas.drawBitmap(imageViewCrossfadeSnapshot, 0, 0, crossfadePaint);
                    long dt = Math.min(16, System.currentTimeMillis() - lastUpdate);
                    float duration = crossfadeDuration == null ? 250f : crossfadeDuration;
                    imageViewCrossfadeProgress = Math.min(1f, imageViewCrossfadeProgress + dt / duration);
                    lastUpdate = System.currentTimeMillis();
                    invalidate();
                    if (spoilerEffect2 != null) {
                        container.invalidate();
                    }
                } else if (imageViewCrossfadeProgress == 1f && imageViewCrossfadeSnapshot != null) {
                    imageViewCrossfadeSnapshot.recycle();
                    imageViewCrossfadeSnapshot = null;
                    crossfadeDuration = null;
                    invalidate();
                }

                if (allowLivePhotos && !isParentDoFastScroll() && photoEntry != null && photoEntry.isLivePhotoLoaded() && photoEntry.isLivePhoto()) {
                    Drawable icon;
                    if (photoEntry.isUnalivePhoto()) {
                        if (livePhotoIconOff == null) {
                            livePhotoIconOff = getContext().getResources().getDrawable(R.drawable.media_live_off).mutate();
                        }
                        icon = livePhotoIconOff;
                    } else {
                        if (livePhotoIcon == null) {
                            livePhotoIcon = getContext().getResources().getDrawable(R.drawable.media_live_on).mutate();
                        }
                        icon = livePhotoIcon;
                    }
                    icon.setBounds(
                            (int) (imageReceiver.getImageX() + dp(8)),
                            (int) (imageReceiver.getImageY() + dp(8)),
                            (int) (imageReceiver.getImageX() + dp(8 + 22)),
                            (int) (imageReceiver.getImageY() + dp(8 + 18))
                    );
                    icon.draw(canvas);
                }
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                updateSpoilers2(photoEntry != null && photoEntry.hasSpoiler);
            }
        };
        imageView.setBlurAllowed(true);
        container.addView(imageView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        videoInfoContainer = new FrameLayout(context) {

            private RectF rect = new RectF();

            @Override
            protected void onDraw(Canvas canvas) {
                rect.set(0, 0, getMeasuredWidth(), getMeasuredHeight());
                canvas.drawRoundRect(rect, dp(4), dp(4), Theme.chat_timeBackgroundPaint);
            }
        };
        videoInfoContainer.setWillNotDraw(false);
        videoInfoContainer.setPadding(dp(5), 0, dp(5), 0);
        container.addView(videoInfoContainer, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 17, Gravity.BOTTOM | Gravity.LEFT, 4, 0, 0, 4));

        videoPlayImageView = new ImageView(context);
        videoPlayImageView.setImageResource(R.drawable.play_mini_video);
        videoInfoContainer.addView(videoPlayImageView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL));

        videoTextView = new TextView(context);
        videoTextView.setTextColor(0xffffffff);
        videoTextView.setTypeface(AndroidUtilities.bold());
        videoTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        videoTextView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        videoInfoContainer.addView(videoTextView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 13, -0.7f, 0, 0));

        checkBox = new CheckBox2(context, 24, resourcesProvider);
        checkBox.setDrawBackgroundAsArc(7);
        checkBox.setColor(Theme.key_chat_attachCheckBoxBackground, Theme.key_chat_attachPhotoBackground, Theme.key_chat_attachCheckBoxCheck);
        addView(checkBox, LayoutHelper.createFrame(26, 26, Gravity.LEFT | Gravity.TOP, 52, 4, 0, 0));
        checkBox.setVisibility(VISIBLE);
        setFocusable(true);

        checkFrame = new FrameLayout(context);
        addView(checkFrame, LayoutHelper.createFrame(42, 42, Gravity.LEFT | Gravity.TOP, 38, 0, 0, 0));

        itemSize = dp(80);
    }

    public interface ParentFastScrollDelegate {
        boolean isInFastScroll();
    }

    private ParentFastScrollDelegate fastScrollDelegate;

    public void setFastScrollDelegate(ParentFastScrollDelegate fastScrollDelegate) {
        this.fastScrollDelegate = fastScrollDelegate;
    }

    private boolean isParentDoFastScroll() {
        return fastScrollDelegate != null && fastScrollDelegate.isInFastScroll();
    }

    public void onParentFastScrollFinished() {
        if (allowLivePhotos && photoEntry != null) {
            photoEntry.loadLivePhoto(onLivePhotoLoaded);
        }
    }

    public boolean canRevealSpoiler() {
        return hasSpoiler && spoilerRevealProgress == 0f && (photoEntry == null || !photoEntry.isAttachSpoilerRevealed);
    }

    public void startRevealMedia(float x, float y) {
        spoilerRevealX = x;
        spoilerRevealY = y;

        spoilerMaxRadius = (float) Math.sqrt(Math.pow(getWidth(), 2) + Math.pow(getHeight(), 2));
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1).setDuration((long) MathUtils.clamp(spoilerMaxRadius * 0.3f, 250, 550));
        animator.setInterpolator(CubicBezierInterpolator.EASE_BOTH);
        animator.addUpdateListener(animation -> {
            spoilerRevealProgress = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                photoEntry.isAttachSpoilerRevealed = true;
                invalidate();
            }
        });
        animator.start();
    }

    public void setHighQuality(boolean highQuality) {
        highQuality = highQuality && isChecked();
        if (this.highQuality != highQuality) {
            this.highQuality = highQuality;

            if (photoEntry != null) {
                if (photoEntry.isVideo && !photoEntry.isLivePhoto()) {
                    imageView.setOrientation(0, true);
                    videoInfoContainer.setVisibility(VISIBLE);
                    videoPlayImageView.setVisibility(VISIBLE);
                    ((LayoutParams) videoTextView.getLayoutParams()).leftMargin = dp(13);
                    videoTextView.setText(AndroidUtilities.formatShortDuration(photoEntry.duration));
                } else if (!photoEntry.isHighQuality()) {
                    videoInfoContainer.setVisibility(VISIBLE);
                    videoPlayImageView.setVisibility(GONE);
                    ((LayoutParams) videoTextView.getLayoutParams()).leftMargin = dp(0);
                    videoTextView.setText(getString(R.string.ShortStandardQuality));
                } else {
                    videoPlayImageView.setVisibility(GONE);
                    videoInfoContainer.setVisibility(INVISIBLE);
                }
            }
        }
    }

    public void setHasSpoiler(boolean hasSpoiler) {
        setHasSpoiler(hasSpoiler, null);
    }

    public void setHasSpoiler(boolean hasSpoiler, Float crossfadeDuration) {
        if (this.hasSpoiler != hasSpoiler) {
            spoilerRevealProgress = 0f;
            if (isLaidOut()) {
                Bitmap prevSnapshot = imageViewCrossfadeSnapshot;
                imageViewCrossfadeSnapshot = AndroidUtilities.snapshotView(imageView);
                if (prevSnapshot != null) {
                    prevSnapshot.recycle();
                }
                imageViewCrossfadeProgress = 0f;
            } else {
                if (imageViewCrossfadeSnapshot != null) {
                    imageViewCrossfadeSnapshot.recycle();
                    imageViewCrossfadeSnapshot = null;
                }
                imageViewCrossfadeProgress = 1f;
            }

            this.hasSpoiler = hasSpoiler;
            this.crossfadeDuration = crossfadeDuration;
            imageView.setHasBlur(hasSpoiler);
            imageView.invalidate();
            if (hasSpoiler) {
                updateSpoilers2(hasSpoiler);
            }
        }
    }

    private SpannableString star, lock;
    public void setStarsPrice(long stars, boolean multiple) {
        if (multiple != starsSelectedMultiple || stars != this.stars) {
            this.stars = stars;
            this.starsSelectedMultiple = multiple;

            SpannableStringBuilder s = null;
            if (stars > 0) {
                s = new SpannableStringBuilder();
                if (star == null) {
                    star = new SpannableString("⭐");
                    ColoredImageSpan span = new ColoredImageSpan(R.drawable.star_small_inner);
                    span.setScale(.7f, .7f);
                    star.setSpan(span, 0, star.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                s.append(star);
                s.append(" ");
                if (multiple) {
                    if (lock == null) {
                        lock = new SpannableString("l");
                        ColoredImageSpan span = new ColoredImageSpan(R.drawable.msg_mini_lock2);
                        lock.setSpan(span, 0, lock.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    s.append(lock);
                } else {
                    s.append(Long.toString(stars));
                }
            }
            imageView.setBlurredText(s);
            imageView.invalidate();
            container.invalidate();
        }
    }

    private void updateSpoilers2(boolean hasSpoiler) {
        if (container == null || imageView == null || imageView.getMeasuredHeight() <= 0 || imageView.getMeasuredWidth() <= 0) {
            return;
        }
        if (hasSpoiler && SpoilerEffect2.supports()) {
            if (spoilerEffect2 == null) {
                spoilerEffect2 = SpoilerEffect2.getInstance(container);
            }
        } else {
            if (spoilerEffect2 != null) {
                spoilerEffect2.detach(this);
                spoilerEffect2 = null;
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (spoilerEffect2 != null) {
            spoilerEffect2.detach(this);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (spoilerEffect2 != null) {
            if (spoilerEffect2.destroyed) {
                spoilerEffect2 = SpoilerEffect2.getInstance(this);
            } else {
                spoilerEffect2.attach(this);
            }
        }
    }

    public void setIsVertical(boolean value) {
        isVertical = value;
    }

    public void setItemSize(int size) {
        itemSize = size;
        itemBottomGap = dp(ChatAttachAlertPhotoLayout.GAP);
        gridSized = false;
        setSquareLayout(itemSize);
    }

    /**
     * A square cell of a grid that makes its gaps itself (its decoration's insets): as wide as the grid lays it out,
     * so a new column count needs a layout, not a bind.
     */
    public void setGridSized() {
        if (gridSized) {
            return;
        }
        itemBottomGap = 0;
        gridSized = true;
        setSquareLayout(LayoutParams.MATCH_PARENT);
    }

    private void setSquareLayout(int containerSize) {
        LayoutParams layoutParams = (LayoutParams) container.getLayoutParams();
        layoutParams.width = layoutParams.height = containerSize;

        layoutParams = (LayoutParams) checkFrame.getLayoutParams();
        layoutParams.gravity = Gravity.RIGHT | Gravity.TOP;
        layoutParams.leftMargin = 0;

        layoutParams = (LayoutParams) checkBox.getLayoutParams();
        layoutParams.gravity = Gravity.RIGHT | Gravity.TOP;
        layoutParams.leftMargin = 0;
        layoutParams.rightMargin = layoutParams.topMargin = dp(5);
        checkBox.setDrawBackgroundAsArc(6);

        itemSizeChanged = true;
        requestLayout();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (itemSizeChanged) {
            if (gridSized) {
                itemSize = MeasureSpec.getSize(widthMeasureSpec);
            }
            super.onMeasure(MeasureSpec.makeMeasureSpec(itemSize, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(itemSize + itemBottomGap, MeasureSpec.EXACTLY));
        } else {
            if (isVertical) {
                super.onMeasure(MeasureSpec.makeMeasureSpec(dp(80), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(80 + (isLast ? 0 : 6)), MeasureSpec.EXACTLY));
            } else {
                super.onMeasure(MeasureSpec.makeMeasureSpec(dp(80 + (isLast ? 0 : 6)), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(80), MeasureSpec.EXACTLY));
            }
        }
    }

    public MediaController.PhotoEntry getPhotoEntry() {
        return photoEntry;
    }

    /**
     * The check box at the cell's top right (at {@code markScale}) and the video's label at the picture's bottom left
     * are scaled back from the cell's scale, each about its corner, and moved so that their margins stay as they are.
     */
    @Override
    public void setZoomScale(float scale, float markScale) {
        if (scale <= 0f || zoomScale == scale && this.markScale == markScale) {
            return;
        }
        zoomScale = scale;
        this.markScale = markScale;
        applyZoomScale();
        if (!imageView.getImageReceiver().hasImageLoaded()) {
            imageView.invalidate();
        }
    }

    /** The check box's pulse with the sheet's spring (1 at rest), on top of its scale for the column count and the zoom. */
    public void setMarkPulse(float pulse) {
        if (markPulse != pulse) {
            markPulse = pulse;
            applyZoomScale();
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        // the corners the marks are scaled about are known once they are laid out (a new cell gets its scale before)
        applyZoomScale();
    }

    private void applyZoomScale() {
        final float scale = zoomScale;
        final float back = 1f / scale;
        final float right = getWidth() - checkBox.getRight(), top = checkBox.getTop();
        checkBox.setPivotX(checkBox.getWidth());
        checkBox.setPivotY(0);
        checkBox.setScaleX(markScale * markPulse * back);
        checkBox.setScaleY(markScale * markPulse * back);
        checkBox.setTranslationX(right - right * back);
        checkBox.setTranslationY(top * back - top);

        final float left = videoInfoContainer.getLeft(), bottom = container.getHeight() - videoInfoContainer.getBottom();
        videoInfoContainer.setPivotX(0);
        videoInfoContainer.setPivotY(videoInfoContainer.getHeight());
        videoInfoContainer.setScaleX(back);
        videoInfoContainer.setScaleY(back);
        videoInfoContainer.setTranslationX(left * back - left);
        videoInfoContainer.setTranslationY(bottom - bottom * back);
    }

    /** The picture shown until the photo is loaded, sized for this cell (see {@link PlaceholderDrawable}). */
    public Drawable getPlaceholder() {
        return placeholder;
    }

    /**
     * {@link Theme#chat_attachEmptyDrawable} with its icon at most {@link #ICON_SHARE} of the cell as it is on screen
     * (the zoom's scale included), and never larger than the icon's own size.
     */
    private class PlaceholderDrawable extends Drawable {
        private static final float ICON_SHARE = 0.4f;
        private int alpha = 255;

        @Override
        public void draw(Canvas canvas) {
            final Drawable icon = Theme.chat_attachEmptyDrawable;
            final Rect bounds = getBounds();
            final int size = icon.getIntrinsicWidth();
            if (size <= 0 || bounds.isEmpty()) {
                return;
            }
            final float scale = Math.min(1f, ICON_SHARE * bounds.width() * zoomScale / size) / zoomScale;
            final int left = bounds.centerX() - size / 2, top = bounds.centerY() - size / 2;
            icon.setBounds(left, top, left + size, top + size);
            icon.setAlpha(alpha);
            canvas.save();
            canvas.scale(scale, scale, left + size / 2f, top + size / 2f);
            icon.draw(canvas);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    public BackupImageView getImageView() {
        return imageView;
    }

    public float getScale() {
        return container.getScaleX();
    }

    public CheckBox2 getCheckBox() {
        return checkBox;
    }

    public FrameLayout getCheckFrame() {
        return checkFrame;
    }

    public View getVideoInfoContainer() {
        return videoInfoContainer;
    }

    public void setPhotoEntry(MediaController.PhotoEntry entry, boolean selectedMultiple, boolean needCheckShow, boolean last, boolean allowLivePhotos) {
        pressed = false;
        if (photoEntry != null && photoEntry != entry) {
            photoEntry.cancelLoadLivePhoto(onLivePhotoLoaded);
        }
        photoEntry = entry;
        isLast = last;
        this.allowLivePhotos = allowLivePhotos;
        // during a fast-scroll drag the cell shows this photo for a frame or two: the parse waits for the drag to end
        if (allowLivePhotos && !isParentDoFastScroll()) {
            photoEntry.loadLivePhoto(onLivePhotoLoaded);
        }
        if (photoEntry.isVideo && !photoEntry.isLivePhoto()) {
            imageView.setOrientation(0, true);
            videoInfoContainer.setVisibility(VISIBLE);
            videoPlayImageView.setVisibility(VISIBLE);
            ((LayoutParams) videoTextView.getLayoutParams()).leftMargin = dp(13);
            videoTextView.setText(AndroidUtilities.formatShortDuration(photoEntry.duration));
        } else if (!photoEntry.isHighQuality() && isChecked()) {
            videoInfoContainer.setVisibility(VISIBLE);
            videoPlayImageView.setVisibility(GONE);
            ((LayoutParams) videoTextView.getLayoutParams()).leftMargin = dp(0);
            videoTextView.setText(getString(R.string.ShortStandardQuality));
        } else {
            videoPlayImageView.setVisibility(GONE);
            videoInfoContainer.setVisibility(INVISIBLE);
        }
        if (photoEntry.coverPath != null) {
            imageView.setImage(photoEntry.coverPath, null, placeholder);
        } else if (photoEntry.thumbPath != null) {
            imageView.setImage(photoEntry.thumbPath, null, placeholder);
        } else if (photoEntry.path != null) {
            if (photoEntry.isVideo && !photoEntry.isLivePhoto()) {
                imageView.setImage("vthumb://" + photoEntry.imageId + ":" + photoEntry.path, null, placeholder);
            } else {
                imageView.setOrientation(photoEntry.orientation, photoEntry.invert, true);
                imageView.setImage("thumb://" + photoEntry.imageId + ":" + photoEntry.path, null, placeholder);
            }
        } else {
            imageView.setImageDrawable(placeholder);
        }
        boolean showing = needCheckShow && PhotoViewer.isShowingImage(photoEntry.path);
        imageView.getImageReceiver().setVisible(!showing, true);
        checkBox.setAlpha(showing ? 0.0f : 1.0f);
        videoInfoContainer.setAlpha(showing ? 0.0f : 1.0f);
        requestLayout();
        setHasSpoiler(entry.hasSpoiler);
        setHighQuality(entry.isHighQuality() && isChecked());
        setStarsPrice(entry.starsAmount, selectedMultiple);
    }

    public void setPhotoEntry(MediaController.SearchImage searchImage, boolean needCheckShow, boolean last) {
        pressed = false;
        searchEntry = searchImage;
        isLast = last;

        Drawable thumb = zoomOnSelect ? placeholder : getResources().getDrawable(R.drawable.nophotos);
        if (searchImage.thumbPhotoSize != null) {
            imageView.setImage(ImageLocation.getForPhoto(searchImage.thumbPhotoSize, searchImage.photo), null, thumb, searchImage);
        } else if (searchImage.photoSize != null) {
            imageView.setImage(ImageLocation.getForPhoto(searchImage.photoSize, searchImage.photo), "80_80", thumb, searchImage);
        } else if (searchImage.thumbPath != null) {
            imageView.setImage(searchImage.thumbPath, null, thumb);
        } else if (!TextUtils.isEmpty(searchImage.thumbUrl)) {
            ImageLocation location = ImageLocation.getForPath(searchImage.thumbUrl);
            if (searchImage.type == 1 && searchImage.thumbUrl.endsWith("mp4")) {
                location.imageType = FileLoader.IMAGE_TYPE_ANIMATION;
            }
            imageView.setImage(location, null, thumb, searchImage);
        } else if (searchImage.document != null) {
            MessageObject.getDocumentVideoThumb(searchImage.document);
            TLRPC.VideoSize videoSize = MessageObject.getDocumentVideoThumb(searchImage.document);
            if (videoSize != null) {
                TLRPC.PhotoSize currentPhotoObject = FileLoader.getClosestPhotoSizeWithSize(searchImage.document.thumbs, 90);
                imageView.setImage(ImageLocation.getForDocument(videoSize, searchImage.document), null, ImageLocation.getForDocument(currentPhotoObject, searchImage.document), "52_52", null, -1, 1, searchImage);
            } else {
                TLRPC.PhotoSize photoSize = FileLoader.getClosestPhotoSizeWithSize(searchImage.document.thumbs, 320);
                imageView.setImage(ImageLocation.getForDocument(photoSize, searchImage.document), null, thumb, searchImage);
            }
        } else {
            imageView.setImageDrawable(thumb);
        }
        boolean showing = needCheckShow && PhotoViewer.isShowingImage(searchImage.getPathToAttach());
        imageView.getImageReceiver().setVisible(!showing, true);
        checkBox.setAlpha(showing ? 0.0f : 1.0f);
        videoInfoContainer.setAlpha(showing ? 0.0f : 1.0f);
        requestLayout();
        setHasSpoiler(false);
        setHighQuality(false);
        setStarsPrice(0, false);
    }

    private int underColor = 0xffffffff;

    /** The background the cell lies on (opaque): under a picture with transparency and under the frame of a scaled one. */
    public void setUnderColor(int color) {
        if (underColor != color) {
            underColor = color;
            imageView.invalidate();
            invalidate();
        }
    }

    public boolean isChecked() {
        return checkBox.isChecked();
    }

    /**
     * Its square (itemSize, from its top left) is covered opaquely by what it draws, whatever its picture's state: the
     * image view always fills its square (see squareColor) while it is shown whole, unscaled and without an alpha. A scale
     * of the picture redraws the grid (see invalidateGrid), which then fills the frame around it (getGridSquareColor).
     */
    public boolean coversOpaquely() {
        return itemSizeChanged && getVisibility() == VISIBLE && getAlpha() == 1f && getScaleX() == 1f && getScaleY() == 1f
            && container.getVisibility() == VISIBLE && container.getAlpha() == 1f && container.getScaleX() == 1f && container.getScaleY() == 1f
            && container.getTranslationX() == 0 && container.getTranslationY() == 0
            && imageView.getVisibility() == VISIBLE && imageView.getAlpha() == 1f && imageView.getLeft() == 0 && imageView.getTop() == 0
            && imageView.getWidth() >= getWidth() && imageView.getHeight() >= getWidth();
    }

    /**
     * The cell's background (a translucent shade in the themes, made for the sheet's background under it) over that
     * background: opaque, it covers the square where nothing is under the cell.
     */
    private int opaqueBackground() {
        return ColorUtils.compositeColors(getThemedColor(Theme.key_chat_attachPhotoBackground), underColor);
    }

    /** The color under the picture in the square, 0 for none: the picture covers it opaquely. */
    private int squareColor() {
        final ImageReceiver receiver = imageView.getImageReceiver();
        if (!receiver.hasNotThumb() || receiver.getCurrentAlpha() != 1.0f || !receiver.getVisible()) {
            return opaqueBackground();
        }
        final Bitmap bitmap = receiver.getBitmap();
        return bitmap == null || bitmap.hasAlpha() ? underColor : 0;
    }

    /** The grid fills the square with the cell's background (see setSquareFilledByGrid). */
    private boolean squareFilledByGrid;

    /**
     * The color the grid fills the square with when it does (see setSquareFilledByGrid), 0 when it does not: only the
     * frame around a scaled picture, of an opaque cell that does not clip its square to a rounded outline.
     */
    public int getGridSquareColor() {
        if (!itemSizeChanged || getVisibility() != VISIBLE || getAlpha() != 1f || getScaleX() != 1f || getScaleY() != 1f || getClipToOutline()) {
            return 0;
        }
        return container.getScaleX() != 1f || container.getScaleY() != 1f ? opaqueBackground() : 0;
    }

    /**
     * The grid draws the square's background this frame instead of the cell; set by the grid before it draws its cells,
     * so a change redraws the cell in the same frame.
     */
    public void setSquareFilledByGrid(boolean filled) {
        if (squareFilledByGrid != filled) {
            squareFilledByGrid = filled;
            invalidate();
            imageView.invalidate();
        }
    }

    private void invalidateGrid() {
        if (getParent() instanceof View) {
            ((View) getParent()).invalidate();
        }
    }

    public void setChecked(int num, boolean checked, boolean animated) {
        checkBox.setChecked(num, checked, animated);
        if (itemSizeChanged) {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
            if (animated) {
                animator = new AnimatorSet();
                final ObjectAnimator scaleX = ObjectAnimator.ofFloat(container, View.SCALE_X, checked ? 0.787f : 1.0f);
                // the grid fills the square while the picture is scaled (see coversOpaquely)
                scaleX.addUpdateListener(a -> invalidateGrid());
                animator.playTogether(
                        scaleX,
                        ObjectAnimator.ofFloat(container, View.SCALE_Y, checked ? 0.787f : 1.0f));
                animator.setDuration(200);
                animator.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (animator != null && animator.equals(animation)) {
                            animator = null;
                            if (!checked) {
                                setBackgroundColor(0);
                            }
                        }
                    }

                    @Override
                    public void onAnimationCancel(Animator animation) {
                        if (animator != null && animator.equals(animation)) {
                            animator = null;
                        }
                    }
                });
                animator.start();
            } else {
                container.setScaleX(checked ? 0.787f : 1.0f);
                container.setScaleY(checked ? 0.787f : 1.0f);
                invalidateGrid();
            }
        }
        setHighQuality(photoEntry != null && photoEntry.isHighQuality() && isChecked());
    }

    public void setNum(int num) {
        checkBox.setNum(num);
    }

    public void setOnCheckClickListener(OnClickListener onCheckClickListener) {
        checkFrame.setOnClickListener(onCheckClickListener);
    }

    public void setDelegate(PhotoAttachPhotoCellDelegate delegate) {
        this.delegate = delegate;
    }

    public void callDelegate() {
        delegate.onCheckClick(this);
    }

    public void showImage() {
        imageView.getImageReceiver().setVisible(true, true);
    }

    public void showCheck(boolean show) {
        if (show && checkBox.getAlpha() == 1 || !show && checkBox.getAlpha() == 0) {
            return;
        }
        if (animatorSet != null) {
            animatorSet.cancel();
            animatorSet = null;
        }
        animatorSet = new AnimatorSet();
        animatorSet.setInterpolator(new DecelerateInterpolator());
        animatorSet.setDuration(180);
        animatorSet.playTogether(
                ObjectAnimator.ofFloat(videoInfoContainer, View.ALPHA, show ? 1.0f : 0.0f),
                ObjectAnimator.ofFloat(checkBox, View.ALPHA, show ? 1.0f : 0.0f));
        animatorSet.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (animation.equals(animatorSet)) {
                    animatorSet = null;
                }
            }
        });
        animatorSet.start();
    }

    @Override
    public void clearAnimation() {
        super.clearAnimation();
        if (animator != null) {
            animator.cancel();
            animator = null;

            container.setScaleX(checkBox.isChecked() ? 0.787f : 1.0f);
            container.setScaleY(checkBox.isChecked() ? 0.787f : 1.0f);
            invalidateGrid();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        boolean result = false;

        checkFrame.getHitRect(rect);
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            if (rect.contains((int) event.getX(), (int) event.getY())) {
                pressed = true;
                invalidate();
                result = true;
            }
        } else if (pressed) {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                getParent().requestDisallowInterceptTouchEvent(true);
                pressed = false;
                playSoundEffect(SoundEffectConstants.CLICK);
                sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED);
                delegate.onCheckClick(this);
                invalidate();
            } else if (event.getAction() == MotionEvent.ACTION_CANCEL) {
                pressed = false;
                invalidate();
            } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
                if (!(rect.contains((int) event.getX(), (int) event.getY()))) {
                    pressed = false;
                    invalidate();
                }
            }
        }
        if (!result) {
            result = super.onTouchEvent(event);
        }

        return result;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // under a picture still loading or fading in: drawn by the image view itself (see its onDraw), which is redrawn
        // when the picture arrives; this one is recorded only when the cell itself is redrawn. Opaque: a zoom draws
        // another cell under this one where its square is covered (see GridZoomRenderer)
        if (!squareFilledByGrid && (checkBox.isChecked() || container.getScaleX() != 1.0f || photoEntry != null && PhotoViewer.isShowingImage(photoEntry.path) || searchEntry != null && PhotoViewer.isShowingImage(searchEntry.getPathToAttach()))) {
            backgroundPaint.setColor(opaqueBackground());
            canvas.drawRect(0, 0, imageView.getMeasuredWidth(), imageView.getMeasuredHeight(), backgroundPaint);
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setEnabled(true);
        StringBuilder sb = new StringBuilder();
        if (photoEntry != null && photoEntry.isLivePhotoLoaded() && photoEntry.isLivePhoto()) {
            sb.append(getString(R.string.AttachLivePhoto));
        } else if (photoEntry != null && photoEntry.isVideo) {
            sb.append(getString(R.string.AttachVideo) + ", " + LocaleController.formatDuration(photoEntry.duration));
        } else {
            sb.append(getString(R.string.AttachPhoto));
        }
        if (photoEntry != null) {
            sb.append(". ");
            sb.append(LocaleController.getInstance().getFormatterStats().format(photoEntry.dateTaken * 1000L));
        }
        info.setText(sb);
        if (checkBox.isChecked()) {
            info.setSelected(true);
        }
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.acc_action_open_photo, getString(R.string.Open)));
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (action == R.id.acc_action_open_photo) {
            View parent = (View) getParent();
            parent.dispatchTouchEvent(MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), MotionEvent.ACTION_DOWN, getLeft(), getTop() + getHeight() - 1, 0));
            parent.dispatchTouchEvent(MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, getLeft(), getTop() + getHeight() - 1, 0));
        }
        return super.performAccessibilityAction(action, arguments);
    }

    protected int getThemedColor(int key) {
        return Theme.getColor(key, resourcesProvider);
    }
}
