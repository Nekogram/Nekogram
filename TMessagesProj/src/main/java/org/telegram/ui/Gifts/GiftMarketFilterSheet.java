package org.telegram.ui.Gifts;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListUpdateCallback;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.TypefaceSpan;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.ColorFilter;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import androidx.core.graphics.ColorUtils;
import org.telegram.ui.ActionBar.AdjustPanLayoutHelper;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.FragmentSpansContainer;
import org.telegram.ui.Components.GroupCreateSpan;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

public class GiftMarketFilterSheet extends BottomSheet {
    public static final int TYPE_COLLECTIONS = 0;
    public static final int TYPE_MODELS = 1;
    public static final int TYPE_BACKDROPS = 2;
    public static final int TYPE_SYMBOLS = 3;

    public static final int GRAM_BLUE = 0xFF229AF0;
    public static final double FLOOR_UNKNOWN = -1;

    public static class Row {
        public long key;
        public String name;
        public int count = -1;
        public TL_stars.StarGift gift;
        public TLRPC.Document document;
        public TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop;
        public CharSequence rarity;
        public Integer rarityColor;
        public double floorTon = -1;
        public int order;
        public boolean isNew;
    }

    private final int type;
    private final ArrayList<Row> allRows = new ArrayList<>();
    private final ArrayList<Row> rows = new ArrayList<>();
    private final HashSet<Long> selected = new HashSet<>();
    private final Utilities.Callback<HashSet<Long>> onApply;
    private int maxSelected = Integer.MAX_VALUE;
    private CharSequence limitText;

    private final RecyclerListView listView;
    private final Adapter adapter;
    private final TextView resetView;
    private final TextView emptyView;
    private String query = "";
    private boolean priceDesc = false;
    private int priceMode = 0;

    private final int textColor, grayColor, whiteColor;

    private View floatingButton, floatingFade;

    private static final int REST_OFFSET_DP = 72;
    private static final int HEADER_DP = 56 + 40 + 3;
    private static final int TOP_FADE_DP = 14;
    private final int restOffset = dp(REST_OFFSET_DP);
    /** The pinned part without the picked collections' spans, see {@link #headerHeight()}. */
    private final int headerBaseHeight = dp(HEADER_DP);
    private static final int SPANS_TOP_DP = 56 + 40;
    private static final int SPANS_MAX_HEIGHT_DP = 144;
    /** The picked collections under the search field; null for the other filters. */
    private FragmentSpansContainer spansContainer;
    private final HashMap<Long, GroupCreateSpan> spans = new HashMap<>();
    private GroupCreateSpan deletingSpan;
    private int spansHeight, spansTargetHeight;
    private ValueAnimator spansAnimator;
    private FrameLayout sheetContainer;
    private LinearLayout headerColumn;
    private LinearLayoutManager layoutManager;
    private GradientDrawable topFade;
    private int sheetTop = dp(REST_OFFSET_DP);
    private float topFadeAlpha;
    private boolean downInHeader;
    private boolean wasKeyboardVisible;
    private ValueAnimator expandAnimator;

    public GiftMarketFilterSheet(Context context, int type, CharSequence title, CharSequence searchHint, Set<Long> initialSelection, Utilities.Callback<HashSet<Long>> onApply, Theme.ResourcesProvider resourcesProvider) {
        super(context, true, resourcesProvider);
        this.type = type;
        this.onApply = onApply;
        if (initialSelection != null) selected.addAll(initialSelection);

        textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        grayColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
        whiteColor = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);

        setApplyTopPadding(false);
        setApplyBottomPadding(false);
        smoothKeyboardAnimationEnabled = true;
        fixNavigationBar(whiteColor);

        final FrameLayout container = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int h = keyboardVisible
                    ? AndroidUtilities.displaySize.y - AndroidUtilities.statusBarHeight - keyboardHeight
                    : AndroidUtilities.displaySize.y - AndroidUtilities.statusBarHeight;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED && MeasureSpec.getSize(heightMeasureSpec) > 0) {
                    h = Math.min(h, MeasureSpec.getSize(heightMeasureSpec));
                }
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
                if (keyboardVisible && !wasKeyboardVisible) {
                    AndroidUtilities.runOnUIThread(GiftMarketFilterSheet.this::expandForKeyboard);
                }
                wasKeyboardVisible = keyboardVisible;
            }

            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && ev.getY() < sheetTop) {
                    dismiss();
                    return true;
                }
                return super.dispatchTouchEvent(ev);
            }

            @Override
            protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
                if (child == listView) {
                    final int edge = sheetTop + headerHeight();
                    canvas.save();
                    canvas.clipRect(0, edge, getWidth(), getHeight());
                    final boolean r = super.drawChild(canvas, child, drawingTime);
                    canvas.restore();
                    if (topFadeAlpha > 0f && topFade != null) {
                        topFade.setBounds(0, edge, getWidth(), edge + dp(TOP_FADE_DP));
                        topFade.setAlpha((int) (0xFF * topFadeAlpha));
                        topFade.draw(canvas);
                    }
                    return r;
                }
                if (child == spansContainer) {
                    if (spansHeight <= 0) return false;
                    final int top = sheetTop + dp(SPANS_TOP_DP);
                    canvas.save();
                    canvas.clipRect(0, top, getWidth(), top + spansHeight);
                    final boolean r = super.drawChild(canvas, child, drawingTime);
                    canvas.restore();
                    return r;
                }
                return super.drawChild(canvas, child, drawingTime);
            }

            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                final int oldTop = floatingButton != null ? floatingButton.getTop() : 0;
                super.onLayout(changed, left, top, right, bottom);
                if (floatingButton != null && oldTop != 0 && oldTop != floatingButton.getTop()) {
                    final float from = oldTop - floatingButton.getTop() + floatingButton.getTranslationY();
                    for (View v : new View[] { floatingButton, floatingFade }) {
                        v.animate().cancel();
                        v.setTranslationY(from);
                        v.animate().translationY(0).setStartDelay(0).setDuration(AdjustPanLayoutHelper.keyboardDuration)
                            .setInterpolator(AdjustPanLayoutHelper.keyboardInterpolator).start();
                    }
                }
            }
        };

        sheetContainer = container;
        final LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        headerColumn = column;
        topFade = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { getThemedColor(Theme.key_dialogBackground), getThemedColor(Theme.key_dialogBackground) & 0x00FFFFFF });

        final FrameLayout header = new FrameLayout(context);
        final TextView titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(textColor);
        titleView.setText(title);
        header.addView(titleView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 20, 0, 0, 0));
        resetView = new TextView(context);
        resetView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        resetView.setTypeface(AndroidUtilities.bold());
        resetView.setTextColor(textColor);
        resetView.setGravity(Gravity.CENTER);
        resetView.setPadding(dp(12), 0, dp(12), 0);
        resetView.setText(LocaleController.getString(R.string.Reset));
        resetView.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(14), Theme.multAlpha(textColor, 0.06f), Theme.multAlpha(textColor, 0.12f)));
        ScaleStateListAnimator.apply(resetView);
        resetView.setOnClickListener(v -> {
            allUnchecked = false;
            selected.clear();
            onSelectionChanged();
            if (onApply != null) onApply.run(new HashSet<>());
            dismiss();
        });
        header.addView(resetView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 28, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 14, 0));
        column.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 56));

        final FrameLayout search = new FrameLayout(context);
        search.setBackground(Theme.createRoundRectDrawable(dp(20), Theme.multAlpha(textColor, 0.06f)));
        final ImageView searchIcon = new ImageView(context);
        searchIcon.setImageResource(R.drawable.outline_search_1_24);
        searchIcon.setScaleType(ImageView.ScaleType.CENTER);
        searchIcon.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider), PorterDuff.Mode.SRC_IN));
        search.addView(searchIcon, LayoutHelper.createFrame(24, 24, Gravity.LEFT | Gravity.CENTER_VERTICAL, 12, 0, 0, 0));
        final EditTextBoldCursor editText = new EditTextBoldCursor(context);
        editText.setBackground(null);
        editText.setPadding(0, 0, 0, 0);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        editText.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        editText.setTextColor(textColor);
        editText.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider));
        editText.setHint(searchHint);
        editText.setSingleLine();
        editText.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        editText.setCursorColor(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider));
        editText.setCursorSize(dp(18));
        editText.setCursorWidth(1.5f);
        editText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                final String q = s.toString().trim().toLowerCase();
                if (q.equals(query)) return;
                final boolean expanded = sheetTop <= 0;
                query = q;
                applyRows();
                if (layoutManager != null) layoutManager.scrollToPositionWithOffset(0, expanded ? -restOffset : -(restOffset - sheetTop));
            }
        });
        search.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 48, 0, 12, 0));
        column.addView(search, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 14, 0, 14, 3));

        listView = new RecyclerListView(context, resourcesProvider) {
            @Override
            protected void onSizeChanged(int w, int h, int oldw, int oldh) {
                super.onSizeChanged(w, h, oldw, oldh);
                for (int i = 0; i < getChildCount(); ++i) {
                    if (getChildAt(i) instanceof FooterView) getChildAt(i).forceLayout();
                }
            }

            @Override
            protected void onLayout(boolean changed, int l, int t, int r, int b) {
                super.onLayout(changed, l, t, r, b);
                // the rows moved without a scroll: the pressed one's highlight goes along
                if (spansAnimator != null && spansAnimator.isRunning()) updateSelector();
                updateSheetTop();
            }

            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downInHeader = ev.getY() < sheetTop + headerHeight();
                    if (expandAnimator != null) expandAnimator.cancel();
                }
                return super.dispatchTouchEvent(ev);
            }
        };
        listView.setLayoutManager(layoutManager = new LinearLayoutManager(context));
        listView.setClipToPadding(false);
        listView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listView.setPadding(0, restOffset + headerHeight(), 0, dp(76));
        listView.setAdapter(adapter = new Adapter());
        listView.setItemAnimator(new DefaultItemAnimator() {
            private final ColorDrawable movingBackground = new ColorDrawable(whiteColor);

            @Override
            public boolean animateMove(RecyclerView.ViewHolder holder, ItemHolderInfo info, int fromX, int fromY, int toX, int toY) {
                // rows have no background: a moving one is opaque, and the farther it goes the higher it draws, so the
                // row going to its new place passes over the ones stepping aside instead of through them
                final View v = holder.itemView;
                if (v instanceof RowView) {
                    v.setBackground(movingBackground);
                    v.setTranslationZ(Math.abs(toY - fromY) / (float) dp(44));
                }
                return super.animateMove(holder, info, fromX, fromY, toX, toY);
            }

            @Override
            public void onMoveFinished(RecyclerView.ViewHolder item) {
                super.onMoveFinished(item);
                item.itemView.setTranslationZ(0);
                item.itemView.setBackground(null);
            }
        });
        listView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                updateSheetTop();
            }
        });
        listView.setOnItemClickListener((view, position) -> {
            if (downInHeader || view instanceof FooterView) return;
            if (position == 0) {
                if (!hasSelectAll()) return;
                if (emptyIsAll()) {
                    allUnchecked = selected.isEmpty() && !allUnchecked;
                    selected.clear();
                } else {
                    final boolean all = allVisibleSelected();
                    for (Row r : rows) {
                        if (all) selected.remove(r.key); else selected.add(r.key);
                    }
                }
            } else {
                allUnchecked = false;
                final Row r = rows.get(position - 1);
                if (!selected.remove(r.key)) {
                    if (selected.size() >= maxSelected) {
                        showLimit(view);
                        return;
                    }
                    selected.add(r.key);
                    // every one picked by hand is the same "all"
                    if (emptyIsAll() && allRows.size() > 1 && selected.size() == allRows.size()) selected.clear();
                }
            }
            onSelectionChanged();
        });
        container.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        container.addView(column, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        column.setTranslationY(sheetTop);
        if (type == TYPE_COLLECTIONS) {
            spansContainer = new FragmentSpansContainer(context, currentAccount);
            spansContainer.setOverScrollMode(View.OVER_SCROLL_NEVER);
            spansContainer.setVerticalFadingEdgeEnabled(true);
            spansContainer.setFadingEdgeLength(dp(12));
            spansContainer.setDelegate(this::onSpansMeasured);
            spansContainer.setTranslationY(sheetTop + dp(SPANS_TOP_DP));
            container.addView(spansContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, SPANS_MAX_HEIGHT_DP, Gravity.TOP, 1, 0, 1, 0));
        }

        emptyView = new TextView(context);
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        emptyView.setTextColor(grayColor);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setText(LocaleController.getString(R.string.NoResult));
        emptyView.setVisibility(View.GONE);
        container.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 24, 180, 24, 0));
        emptyView.setTranslationY(sheetTop);

        final View fade = new View(context);
        floatingFade = fade;
        fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { whiteColor & 0x00FFFFFF, whiteColor, whiteColor }));
        container.addView(fade, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 84, Gravity.BOTTOM));
        final ButtonWithCounterView button = new ButtonWithCounterView(context, resourcesProvider).setRound();
        floatingButton = button;
        button.setText(LocaleController.getString(R.string.GiftMarketShowResults), false);
        button.setOnClickListener(v -> {
            if (onApply != null) onApply.run(new HashSet<>(selected));
            dismiss();
        });
        container.addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.BOTTOM, 14, 0, 14, 14));
        Bulletin.addDelegate(container, new Bulletin.Delegate() {
            @Override
            public int getBottomOffset(int tag) {
                return button.getVisibility() == View.VISIBLE ? button.getHeight() + dp(14) : 0;
            }
        });

        setCustomView(container);
        updateReset(false);
    }

    @Override
    public void dismiss() {
        if (sheetContainer != null) Bulletin.removeDelegate(sheetContainer);
        super.dismiss();
    }

    @Override
    protected boolean canDismissWithSwipe() {
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (containerView == null) return;
        containerView.setBackground(new Drawable() {
            @Override
            public void draw(@NonNull Canvas canvas) {
                final Rect b = getBounds();
                shadowDrawable.setBounds(b.left, b.top + sheetTop, b.right, b.bottom);
                shadowDrawable.draw(canvas);
            }
            @Override public void setAlpha(int alpha) {}
            @Override public void setColorFilter(ColorFilter colorFilter) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        });
    }

    /** sheetTop = how far the first item sits below the pinned header, clamped to [0, restOffset]. */
    private void updateSheetTop() {
        int top = restOffset;
        int scrolled = 0;
        final int childCount = listView.getChildCount();
        if (childCount > 0) {
            View first = null;
            for (int i = 0; i < childCount; ++i) {
                final View c = listView.getChildAt(i);
                if (listView.getChildAdapterPosition(c) == 0) { first = c; break; }
            }
            if (first != null) {
                top = Math.max(0, Math.min(restOffset, first.getTop() - headerHeight()));
                scrolled = listView.getPaddingTop() - first.getTop();
            } else {
                top = 0;
                scrolled = Integer.MAX_VALUE / 2;
            }
        }
        final float fade = Math.max(0f, Math.min(1f, (scrolled - restOffset) / (float) dp(TOP_FADE_DP)));
        if (top == sheetTop && fade == topFadeAlpha) return;
        sheetTop = top;
        topFadeAlpha = fade;
        headerColumn.setTranslationY(top);
        emptyView.setTranslationY(top + spansHeight);
        if (spansContainer != null) spansContainer.setTranslationY(top + dp(SPANS_TOP_DP));
        sheetContainer.invalidate();
        if (containerView != null) containerView.invalidate();
    }

    private int headerHeight() {
        return headerBaseHeight + spansHeight;
    }

    /** The spans follow {@code selected}: one is added or removed at a time, or all of them removed. */
    private void updateSpans() {
        if (spansContainer == null) return;
        if (selected.isEmpty()) {
            if (!spans.isEmpty()) {
                spans.clear();
                deletingSpan = null;
                spansContainer.removeAllSpans(true);
            }
            return;
        }
        for (Long key : new ArrayList<>(spans.keySet())) {
            if (selected.contains(key)) continue;
            final GroupCreateSpan span = spans.remove(key);
            if (deletingSpan == span) deletingSpan = null;
            spansContainer.removeSpan(span);
        }
        for (Row r : allRows) {
            if (r.gift == null || !selected.contains(r.key) || spans.containsKey(r.key)) continue;
            final GroupCreateSpan span = new GroupCreateSpan(getContext(), r.gift, null, resourcesProvider);
            span.setOnClickListener(this::onSpanClick);
            spans.put(r.key, span);
            spansContainer.addSpan(span);
        }
    }

    /** The first tap shows the span's cross, the second one removes it. */
    private void onSpanClick(View v) {
        final GroupCreateSpan span = (GroupCreateSpan) v;
        if (span.isDeleting()) {
            selected.remove(span.getUid());
            onSelectionChanged();
            return;
        }
        if (deletingSpan != null) deletingSpan.cancelDeleteAnimation();
        deletingSpan = span;
        span.startDeleteAnimation();
    }

    private void onSpansMeasured(int height) {
        // the measured height ends 8 dp below the last line
        final int max = dp(SPANS_MAX_HEIGHT_DP);
        final int target = height <= 0 ? 0 : height > max ? max : height - dp(8);
        if (target == spansTargetHeight) return;
        spansTargetHeight = target;
        if (spansAnimator != null) spansAnimator.cancel();
        if (!listView.isLaidOut()) {
            setSpansHeight(target);
            return;
        }
        spansAnimator = ValueAnimator.ofInt(spansHeight, target);
        spansAnimator.addUpdateListener(a -> setSpansHeight((int) a.getAnimatedValue()));
        spansAnimator.setDuration(350);
        spansAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        spansAnimator.start();
    }

    /**
     * The rows go along with the header's bottom while they start right under it. Rows scrolled under the header stay in
     * place, and a shorter header never leaves a gap above them.
     */
    private void setSpansHeight(int height) {
        final int d = height - spansHeight;
        if (d == 0) return;
        final int oldEdge = sheetTop + headerHeight();
        spansHeight = height;
        final int paddingTop = restOffset + headerHeight();
        final View child = listView.getChildAt(0);
        final int position = child == null ? RecyclerView.NO_POSITION : listView.getChildAdapterPosition(child);
        final int childTop = child == null ? 0 : child.getTop();
        listView.setPadding(0, paddingTop, 0, listView.getPaddingBottom());
        if (position != RecyclerView.NO_POSITION) {
            final int under = position == 0 ? oldEdge - childTop : Integer.MAX_VALUE / 2;
            final int move = under <= 0 ? d : Math.min(0, under + d);
            layoutManager.scrollToPositionWithOffset(position, childTop + move - paddingTop);
        }
        for (int i = 0; i < listView.getChildCount(); ++i) {
            if (listView.getChildAt(i) instanceof FooterView) listView.getChildAt(i).forceLayout();
        }
        emptyView.setTranslationY(sheetTop + spansHeight);
        sheetContainer.invalidate();
    }

    /** keyboard opened: glide the sheet to full height on the IME's duration + curve (a plain list scroll). */
    private void expandForKeyboard() {
        if (isDismissed() || sheetTop <= 0) return;
        if (expandAnimator != null) expandAnimator.cancel();
        final int distance = sheetTop;
        final int[] done = new int[1];
        expandAnimator = ValueAnimator.ofFloat(0f, 1f);
        expandAnimator.addUpdateListener(a -> {
            final int target = Math.round(distance * (float) a.getAnimatedValue());
            if (target != done[0]) {
                listView.scrollBy(0, target - done[0]);
                done[0] = target;
            }
        });
        expandAnimator.setDuration(AdjustPanLayoutHelper.keyboardDuration);
        expandAnimator.setInterpolator(AdjustPanLayoutHelper.keyboardInterpolator);
        expandAnimator.start();
    }

    /** the list can always scroll at least restOffset, so the sheet can expand (and stays expanded while filtering). */
    private int footerHeight() {
        final int listH = listView.getMeasuredHeight();
        if (listH <= 0) return 0;
        final int items = rows.isEmpty() ? 0 : (1 + rows.size()) * dp(44);
        return Math.max(0, listH + restOffset - listView.getPaddingTop() - items - listView.getPaddingBottom());
    }

    private class FooterView extends View {
        FooterView(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), footerHeight());
        }
    }

    /** "Select all" only without a limit on how many can be picked, or where all of them are the empty selection. */
    private boolean hasSelectAll() {
        return emptyIsAll() || maxSelected == Integer.MAX_VALUE;
    }

    /**
     * The collections: with none picked all of them are on and shown checked, the limit doesn't count them. The first
     * one tapped stays alone, the last one unpicked turns all of them on again.
     */
    private boolean emptyIsAll() {
        return type == TYPE_COLLECTIONS;
    }

    /** "Select all" tapped with all of them on: the empty selection is shown unchecked. It still means all. */
    private boolean allUnchecked;

    private boolean isAllShown() {
        return emptyIsAll() && selected.isEmpty() && !allUnchecked;
    }

    private boolean isRowChecked(Row row) {
        return selected.contains(row.key) || isAllShown();
    }

    /** At most {@code max} picked: a tap past it picks nothing and shows {@code limitText}. */
    public void setMaxSelected(int max, CharSequence limitText) {
        maxSelected = Math.max(1, max);
        this.limitText = limitText;
    }

    private void showLimit(View row) {
        AndroidUtilities.shakeViewSpring(row, -3);
        try { row.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); } catch (Throwable ignore) {}
        if (limitText != null && sheetContainer != null) {
            BulletinFactory.of(sheetContainer, resourcesProvider).createSimpleBulletin(R.raw.chats_infotip, limitText).show();
        }
    }

    public void setRows(ArrayList<Row> newRows) {
        allRows.clear();
        if (newRows != null) allRows.addAll(newRows);
        for (int i = 0; i < allRows.size(); ++i) allRows.get(i).order = i;
        applyRows();
        updateSpans();
        if (spansContainer != null && !listView.isLaidOut()) {
            // the sheet opens with the picked ones in place: their height is known before its first layout
            spansContainer.measure(
                View.MeasureSpec.makeMeasureSpec(AndroidUtilities.displaySize.x - dp(2), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dp(SPANS_MAX_HEIGHT_DP), View.MeasureSpec.EXACTLY));
        }
    }

    private boolean hasPrice() {
        return type == TYPE_COLLECTIONS;
    }

    private void applyRows() {
        buildRows();
        // nothing loaded yet is not "no results": only a query that matches none of the rows
        emptyView.setVisibility(rows.isEmpty() && !allRows.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void buildRows() {
        rows.clear();
        for (Row r : allRows) {
            if (TextUtils.isEmpty(query) || r.name != null && r.name.toLowerCase().contains(query)) rows.add(r);
        }
        if (hasPrice() && priceMode != 0) {
            priceDesc = priceMode == 1;
            Collections.sort(rows, (a, b) -> {
                final boolean ak = a.floorTon >= 0, bk = b.floorTon >= 0;
                if (ak != bk) return ak ? -1 : 1;
                if (!ak) return Integer.compare(a.order, b.order);
                return priceDesc ? Double.compare(b.floorTon, a.floorTon) : Double.compare(a.floorTon, b.floorTon);
            });
        }
    }

    /**
     * Rebuilds the rows and moves the shown ones to their new places in the price order instead of
     * rebinding the list: rows that only move keep their views, so a checkbox's animation plays on.
     */
    private void updateRowsAnimated() {
        final ArrayList<Long> oldKeys = new ArrayList<>(rows.size());
        for (Row r : rows) oldKeys.add(r.key);
        buildRows();
        if (oldKeys.isEmpty() != rows.isEmpty()) {
            adapter.notifyDataSetChanged();
            return;
        }
        DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override public int getOldListSize() { return oldKeys.size(); }
            @Override public int getNewListSize() { return rows.size(); }
            @Override public boolean areItemsTheSame(int o, int n) { return oldKeys.get(o) == rows.get(n).key; }
            @Override public boolean areContentsTheSame(int o, int n) { return true; }
        }).dispatchUpdatesTo(new ListUpdateCallback() {
            // the rows start after the "Select all" row
            @Override public void onInserted(int position, int count) { adapter.notifyItemRangeInserted(1 + position, count); }
            @Override public void onRemoved(int position, int count) { adapter.notifyItemRangeRemoved(1 + position, count); }
            @Override public void onMoved(int from, int to) { adapter.notifyItemMoved(1 + from, 1 + to); }
            @Override public void onChanged(int position, int count, Object payload) { adapter.notifyItemRangeChanged(1 + position, count, payload); }
        });
    }

    private boolean allVisibleSelected() {
        if (emptyIsAll()) return isAllShown();
        if (rows.isEmpty()) return false;
        for (Row r : rows) if (!selected.contains(r.key)) return false;
        return true;
    }

    private void onSelectionChanged() {
        updateReset(true);
        updateSpans();
        for (int i = 0; i < listView.getChildCount(); ++i) {
            final View child = listView.getChildAt(i);
            final int pos = listView.getChildAdapterPosition(child);
            if (child instanceof RowView && pos > 0 && pos - 1 < rows.size()) {
                ((RowView) child).check.setChecked(isRowChecked(rows.get(pos - 1)), true);
            }
        }
        for (int i = 0; i < listView.getChildCount(); ++i) {
            final View child = listView.getChildAt(i);
            if (child instanceof SelectAllView) {
                ((SelectAllView) child).check.setChecked(allVisibleSelected(), true);
            }
        }
    }

    private void updateReset(boolean animated) {
        final boolean show = !selected.isEmpty();
        resetView.setEnabled(show);
        resetView.animate().cancel();
        if (animated) {
            resetView.animate().alpha(show ? 1f : 0f).scaleX(show ? 1f : .6f).scaleY(show ? 1f : .6f)
                .setDuration(320).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
        } else {
            resetView.setAlpha(show ? 1f : 0f);
            resetView.setScaleX(show ? 1f : .6f);
            resetView.setScaleY(show ? 1f : .6f);
        }
    }

    public static String formatTon(double ton) {
        if (ton >= 100) return LocaleController.formatNumber(Math.round(ton), ',');
        final double r = Math.round(ton * 10) / 10.0;
        if (r == Math.floor(r)) return Long.toString((long) r);
        return Double.toString(r);
    }

    private class Adapter extends RecyclerListView.SelectionAdapter {
        @Override public boolean isEnabled(RecyclerView.ViewHolder holder) { return holder.getItemViewType() == 1 || holder.getItemViewType() == 0 && hasSelectAll(); }
        @Override public int getItemCount() { return (rows.isEmpty() ? 0 : 1 + rows.size()) + 1; }
        @Override public int getItemViewType(int position) { return position == getItemCount() - 1 ? 2 : position == 0 ? 0 : 1; }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == 2) {
                final View f = new FooterView(parent.getContext());
                f.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(f);
            }
            final View v = viewType == 0 ? new SelectAllView(parent.getContext()) : new RowView(parent.getContext());
            v.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
            return new RecyclerListView.Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder.getItemViewType() == 2) {
                holder.itemView.requestLayout();
                return;
            }
            if (position == 0) {
                ((SelectAllView) holder.itemView).bind();
            } else {
                final Row r = rows.get(position - 1);
                ((RowView) holder.itemView).bind(r);
            }
        }
    }

    private class SelectAllView extends FrameLayout {
        final CheckSquare check;
        final TextView priceToggle;

        SelectAllView(Context context) {
            super(context);
            check = new CheckSquare(context, resourcesProvider);
            addView(check, LayoutHelper.createFrame(18, 18, Gravity.LEFT | Gravity.CENTER_VERTICAL, 20, 0, 0, 0));
            final TextView text = new TextView(context);
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            text.setTextColor(textColor);
            text.setText(LocaleController.getString(R.string.SelectAll));
            addView(text, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 54, 0, 0, 0));
            if (!hasSelectAll()) {
                // with a limit "all" can't be picked: the row keeps only the price sort
                check.setVisibility(View.GONE);
                text.setVisibility(View.GONE);
            }
            priceToggle = new TextView(context);
            priceToggle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            priceToggle.setTextColor(grayColor);
            priceToggle.setGravity(Gravity.CENTER_VERTICAL);
            priceToggle.setPadding(dp(8), 0, dp(14), 0);
            priceToggle.setText(LocaleController.getString(R.string.ResellGiftFilterSortPriceShort));
            priceToggle.setOnClickListener(v -> {
                priceMode = (priceMode + 1) % 3;
                if (priceChevron != null) priceChevron.setMode(priceMode, true);
                applyRows();
            });
            addView(priceToggle, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.RIGHT, 0, 0, 6, 0));
            priceToggle.setVisibility(hasPrice() ? View.VISIBLE : View.GONE);
            updateToggle();
        }

        private ChevronDrawable priceChevron;

        void updateToggle() {
            if (priceChevron == null) {
                priceChevron = new ChevronDrawable(grayColor, false);
                priceChevron.setMode(priceMode, false);
                priceChevron.setBounds(0, 0, dp(18), dp(18));
                priceToggle.setCompoundDrawables(null, null, priceChevron, null);
                priceToggle.setCompoundDrawablePadding(dp(2));
            } else {
                priceChevron.setMode(priceMode, false);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY), heightMeasureSpec);
        }

        void bind() {
            check.setChecked(allVisibleSelected());
        }
    }

    private class RowView extends LinearLayout {
        final CheckSquare check;
        final FrameLayout previewFrame;
        final BackupImageView imageView;
        final SwatchView swatch;
        final TextView titleView;
        final TextView rarityView;
        private Row boundRow;

        void bindPreview(Row r) {
            boundRow = r;
            final TLRPC.Document d = r.document;
            if (d != null) {
                final TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(d.thumbs, dp(56));
                imageView.setImage(
                    ImageLocation.getForDocument(d), "56_56_firstframe",
                    ImageLocation.getForDocument(thumb, d), "56_56",
                    DocumentObject.getSvgThumb(d, Theme.key_windowBackgroundGray, 0.3f),
                    d
                );
            } else {
                imageView.clearImage();
            }
        }

        final TextView priceView;

        RowView(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);

            // raised while it moves (see the list's item animator), without an elevation shadow
            setOutlineProvider(null);
            check = new CheckSquare(context, resourcesProvider);
            addView(check, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL, 20, 0, 0, 0));

            previewFrame = new FrameLayout(context);
            imageView = new BackupImageView(context);
            previewFrame.addView(imageView, LayoutHelper.createFrame(type == TYPE_SYMBOLS ? 24 : 28, type == TYPE_SYMBOLS ? 24 : 28, Gravity.CENTER));
            swatch = new SwatchView(context);
            previewFrame.addView(swatch, LayoutHelper.createFrame(24, 24, Gravity.CENTER));
            if (type == TYPE_SYMBOLS) {
                imageView.setColorFilter(new PorterDuffColorFilter(textColor, PorterDuff.Mode.SRC_IN));
            }
            addView(previewFrame, LayoutHelper.createLinear(28, 28, Gravity.CENTER_VERTICAL, 14, 0, 0, 0));

            titleView = new TextView(context);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            titleView.setTextColor(textColor);
            titleView.setSingleLine();
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            if (type == TYPE_COLLECTIONS) titleView.setTypeface(AndroidUtilities.bold());
            addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0f, Gravity.CENTER_VERTICAL, 10, 0, 0, 0));

            rarityView = new TextView(context);
            rarityView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
            rarityView.setTextColor(GRAM_BLUE);
            rarityView.setGravity(Gravity.CENTER);
            rarityView.setPadding(dp(5), 0, dp(5), 0);
            rarityView.setBackground(Theme.createRoundRectDrawable(dp(7), Theme.multAlpha(GRAM_BLUE, 0.10f)));
            addView(rarityView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 15, 0f, Gravity.CENTER_VERTICAL, 6, 0, 0, 0));

            addView(new View(context), LayoutHelper.createLinear(0, 1, 1f));

            priceView = new TextView(context);
            priceView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            priceView.setTypeface(AndroidUtilities.bold());
            priceView.setTextColor(textColor);
            priceView.setSingleLine();
            final Drawable gem = context.getResources().getDrawable(R.drawable.mini_gram_14_color).mutate();
            gem.setBounds(0, 0, dp(13), dp(13));
            priceView.setCompoundDrawables(gem, null, null, null);
            priceView.setCompoundDrawablePadding(dp(3));
            addView(priceView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0f, Gravity.CENTER_VERTICAL, 8, 0, 20, 0));
        }

        void bind(Row r) {
            check.setChecked(isRowChecked(r));
            if (r.backdrop != null) {
                swatch.setVisibility(View.VISIBLE);
                imageView.setVisibility(View.GONE);
                swatch.set(r.backdrop);
            } else {
                swatch.setVisibility(View.GONE);
                imageView.setVisibility(View.VISIBLE);
                bindPreview(r);
            }
            final SpannableStringBuilder sb = new SpannableStringBuilder(r.name == null ? "" : r.name);
            if (r.count >= 0 && type != TYPE_COLLECTIONS && type != TYPE_BACKDROPS) {
                sb.append(" ");
                final int from = sb.length();
                sb.append(Integer.toString(r.count));
                sb.setSpan(new TypefaceSpan(AndroidUtilities.bold()), from, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            titleView.setText(sb);
            if (type == TYPE_COLLECTIONS && r.isNew) {
                rarityView.setVisibility(View.VISIBLE);
                rarityView.setText(LocaleController.getString(R.string.Gift2NewRibbon).toUpperCase());
                rarityView.setTypeface(AndroidUtilities.bold());
                rarityView.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider));
                rarityView.setBackground(Theme.createRoundRectDrawable(dp(4.4f), Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)));
                rarityView.setTranslationY(dp(1));
            } else if (type == TYPE_MODELS && !TextUtils.isEmpty(r.rarity)) {
                rarityView.setTypeface(null);
                rarityView.setTranslationY(0);
                rarityView.setVisibility(View.VISIBLE);
                rarityView.setText(r.rarity);
                final int rc = r.rarityColor != null ? r.rarityColor : Theme.getColor(Theme.key_windowBackgroundWhiteValueText, resourcesProvider);
                rarityView.setTextColor(rc);
                rarityView.setBackground(Theme.createRoundRectDrawable(dp(7), Theme.multAlpha(rc, r.rarityColor != null ? .15f : .13f)));
            } else {
                rarityView.setVisibility(View.GONE);
            }
            if (hasPrice()) {
                priceView.setVisibility(View.VISIBLE);
                if (r.floorTon >= 0) {
                    priceView.setText(formatTon(r.floorTon));
                    priceView.setAlpha(1f);
                } else {
                    priceView.setText("—");
                    priceView.setAlpha(0.5f);
                }
            } else {
                priceView.setVisibility(View.GONE);
            }
        }
    }

    /** A square 18 dp checkbox with 5 dp corners: a 1.4 dp gray stroke when off; filled with the accent and a 1.6 dp check when on. The toggle animates. */
    public static class CheckSquare extends View {
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path path = new Path();
        private final Path segment = new Path();
        private final PathMeasure measure = new PathMeasure();
        private float pathW = -1;
        private boolean checked;
        private float progress;
        private ValueAnimator animator;

        public CheckSquare(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(1.4f));
            stroke.setColor(ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText3, resourcesProvider),
                Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider), .15f));
            fill.setColor(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider));
            checkPaint.setStyle(Paint.Style.STROKE);
            checkPaint.setStrokeWidth(dp(1.6f));
            checkPaint.setStrokeCap(Paint.Cap.ROUND);
            checkPaint.setStrokeJoin(Paint.Join.ROUND);
            checkPaint.setColor(Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider));
        }

        public void setChecked(boolean checked) {
            setChecked(checked, false);
        }

        public void setChecked(boolean checked, boolean animated) {
            if (this.checked == checked && (animated || animator == null)) return;
            this.checked = checked;
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
            if (!animated || !isAttachedToWindow()) {
                progress = checked ? 1f : 0f;
                invalidate();
                return;
            }
            animator = ValueAnimator.ofFloat(progress, checked ? 1f : 0f);
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (animator == animation) animator = null;
                }
            });
            animator.setDuration(200);
            animator.setInterpolator(CubicBezierInterpolator.EASE_OUT);
            animator.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight();
            final float fillP = Math.min(1f, progress / .6f);
            final float checkP = Math.max(0f, Math.min(1f, (progress - .3f) / .7f));
            if (fillP < 1f) {
                final float sw = stroke.getStrokeWidth() / 2f;
                rect.set(sw, sw, w - sw, h - sw);
                stroke.setAlpha((int) (0xFF * (1f - fillP)));
                canvas.drawRoundRect(rect, dp(5) - sw, dp(5) - sw, stroke);
            }
            if (fillP > 0f) {
                final float scale = .6f + .4f * CubicBezierInterpolator.EASE_OUT_BACK.getInterpolation(fillP);
                canvas.save();
                canvas.scale(scale, scale, w / 2f, h / 2f);
                fill.setAlpha((int) (0xFF * fillP));
                rect.set(0, 0, w, h);
                canvas.drawRoundRect(rect, dp(5), dp(5), fill);
                canvas.restore();
            }
            if (checkP > 0f) {
                if (pathW != w) {
                    pathW = w;
                    final float k = w / 18f;
                    path.rewind();
                    path.moveTo(4.5f * k, 9.3f * k);
                    path.lineTo(7.6f * k, 12.3f * k);
                    path.lineTo(13.6f * k, 6.2f * k);
                    measure.setPath(path, false);
                }
                segment.rewind();
                measure.getSegment(0, measure.getLength() * checkP, segment, true);
                canvas.drawPath(segment, checkPaint);
            }
        }
    }

    /** Backdrop colour swatch 24, r6: radial centre → edge colour. */
    private static class SwatchView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop;

        SwatchView(Context context) {
            super(context);
        }

        void set(TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop) {
            this.backdrop = backdrop;
            paint.setShader(null);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (backdrop == null) return;
            if (paint.getShader() == null && getWidth() > 0) {
                paint.setShader(new RadialGradient(getWidth() / 2f, getHeight() / 2f, getWidth() * 0.7f,
                    new int[] { backdrop.center_color | 0xFF000000, backdrop.edge_color | 0xFF000000 }, null, Shader.TileMode.CLAMP));
            }
            rect.set(0, 0, getWidth(), getHeight());
            canvas.drawRoundRect(rect, dp(6), dp(6), paint);
        }
    }

    /** Small chevron (down by default, up when {@code up}), stroke 1.33. */
    private static class ChevronDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private boolean up;
        private float t;
        private float n;
        private ValueAnimator nAnimator;
        private ValueAnimator animator;

        ChevronDrawable(int color, boolean up) {
            this.up = up;
            this.t = up ? 1f : 0f;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.33f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            final Rect bb = getBounds();
            final float u = bb.width() / 54f;
            final float upVis = n + (1f - n) * t, downVis = n + (1f - n) * (1f - t);
            final float single = 1f - n;
            final int a0 = paint.getAlpha();
            canvas.save();
            canvas.translate(bb.left, bb.top);
            if (upVis > 0f) {
                paint.setAlpha(Math.round(a0 * upVis));
                chipChevron(canvas, u, AndroidUtilities.lerp(15.5f, 27f, single), -1f);
            }
            if (downVis > 0f) {
                paint.setAlpha(Math.round(a0 * downVis));
                chipChevron(canvas, u, AndroidUtilities.lerp(38.5f, 27f, single), 1f);
            }
            paint.setAlpha(a0);
            canvas.restore();
        }

        private void chipChevron(Canvas canvas, float u, float midY, float dir) {
            path.rewind();
            path.moveTo((27 - 8.75f) * u, (midY - dir * 4f) * u);
            path.lineTo(27 * u, (midY + dir * 4f) * u);
            path.lineTo((27 + 8.75f) * u, (midY - dir * 4f) * u);
            canvas.drawPath(path, paint);
        }

        /** 0 = neutral ⇅, 1 = down (price ↓), 2 = up (price ↑) */
        void setMode(int mode, boolean animated) {
            final float target = mode == 0 ? 1f : 0f;
            if (mode != 0) setUp(mode == 2, animated && n < .5f);
            if (nAnimator != null) nAnimator.cancel();
            if (!animated) { n = target; invalidateSelf(); return; }
            nAnimator = ValueAnimator.ofFloat(n, target);
            nAnimator.addUpdateListener(a -> { n = (float) a.getAnimatedValue(); invalidateSelf(); });
            nAnimator.setDuration(220);
            nAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            nAnimator.start();
        }

        /** flips the chevron; animated = 260 ms ease-out-quint through a flat line */
        void setUp(boolean up, boolean animated) {
            if (this.up == up && (animator == null || !animator.isRunning())) return;
            this.up = up;
            if (animator != null) animator.cancel();
            if (!animated) {
                t = up ? 1f : 0f;
                invalidateSelf();
                return;
            }
            animator = ValueAnimator.ofFloat(t, up ? 1f : 0f);
            animator.addUpdateListener(a -> {
                t = (float) a.getAnimatedValue();
                invalidateSelf();
            });
            animator.setDuration(260);
            animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            animator.start();
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return dp(14); }
        @Override public int getIntrinsicHeight() { return dp(14); }
    }
}
