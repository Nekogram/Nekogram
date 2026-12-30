package org.telegram.ui.Gifts;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.GlassPillMenuHost;
import org.telegram.ui.ActionBar.MenuOverlayHost;
import org.telegram.ui.ActionBar.SimpleActionBarMenuOverlay;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CloseProgressDrawable2;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.Stars.StarsIntroActivity;
import org.telegram.ui.TON.TONIntroActivity;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;

import java.util.ArrayList;
import android.graphics.ColorFilter;
import android.graphics.Rect;

/**
 * The Gift Market header: a two-line balance pill for the action bar, a glass search island (the search field over a
 * row of filter chips) and the search suggestions under it. The screen owns the data: it fills the chips' labels and
 * opens their sheets, the header reports what was typed and tapped.
 */
public class GiftMarketHeader {

    public interface Delegate {
        /** The typed query, settled after a short pause; empty for none. */
        void onQueryChanged(String query);
        /** The sort chip's menu, to fill with the screen's choices. */
        void onFillSortMenu(ItemOptions options);
        void onChipClick(int chip);
        /** The island's Clear: every filter and the query off. */
        void onClearAll();
        /** A collection picked from the suggestions: it alone, without the query. */
        void onCollectionPicked(long giftId);
        /** The suggestions moved or changed their height: the top fade follows them. */
        void onSuggestLayoutChanged();
    }

    public static final int CHIP_COLLECTIONS = 1;
    public static final int CHIP_MODELS = 2;
    public static final int CHIP_BACKDROPS = 3;
    public static final int CHIP_SYMBOLS = 4;

    private static final int BALANCE_GLASS_PAD = 6;
    public static final int BALANCE_ISLAND_H = 46 + 2 * BALANCE_GLASS_PAD;
    private static final int BALANCE_ISLAND_PAD = 15;
    private static final int TOP_COLLECTIONS = 3;
    /** Room around the island's and the suggestions' glass for its shadow, px: the views are larger by it on every side. */
    public final int shadowPadding;
    private static final long QUERY_DELAY = 250;

    private final BaseFragment fragment;
    private final BaseFragmentSimpleGlass glass;
    private final Theme.ResourcesProvider resourcesProvider;
    private final int currentAccount;
    private final Delegate delegate;

    public final FrameLayout balanceIsland;
    public final LinearLayout island;
    public final GiftMarketSearchSuggest.Panel suggestPanel;

    private LinearLayout balanceColumn;
    private TextView starsBalanceText, tonBalanceText;
    private EditTextBoldCursor searchEditText;
    private TextView clearButton;
    private ImageView searchCloseView;
    private ImageView searchIcon;
    /** The × of the search: drawn in this color, see {@link #applyColors}. */
    private int closeColor;
    private static final float CLOSE_SHIFT_DP = 18.66f;
    private Chip sortChip, collectionChip, modelChip, backdropChip, symbolChip;
    private ChipSlot modelSlot;

    private final GiftMarketSearchSuggest.History searchHistory;
    private String pendingQuery = "";
    private String lastRecorded;
    private boolean suggestShown;
    private boolean searchCloseShown;
    private boolean clearShown;
    private boolean hasFilters;
    private boolean modelChipShown = true;
    private ValueAnimator modelChipAnimator;
    private Chip openingChip;
    private ChipMenuHost sortMenuHost;
    private GlassPillMenuHost balanceMenuHost;

    private final Runnable queryRunnable = () -> delegateQuery();

    /**
     * The balance pill sits in the top row, where nothing of the list ever passes under it: its glass is of the screen's
     * background color ({@link BaseFragmentSimpleGlass#factoryColor}: no capture, no lens). The search island, the
     * suggestions and the menus keep the captured glass.
     */
    public GiftMarketHeader(BaseFragment fragment, BaseFragmentSimpleGlass glass, Theme.ResourcesProvider resourcesProvider, Delegate delegate) {
        this.fragment = fragment;
        this.glass = glass;
        this.resourcesProvider = resourcesProvider;
        this.currentAccount = fragment.getCurrentAccount();
        this.delegate = delegate;
        final Context context = fragment.getContext();
        // a shadow layer's blur fades out at about three of its radii, the offset moves it further on one side
        final BlurredBackgroundProvider shadowSource = BlurredBackgroundProviderImpl.simpleActionBar(resourcesProvider);
        shadowPadding = (int) Math.ceil(shadowSource.getShadowRadius() * 3.5f + Math.abs(shadowSource.getShadowDy()));
        balanceIsland = createBalanceIsland(context);
        island = createSearchIsland(context);
        searchHistory = new GiftMarketSearchSuggest.History(currentAccount);
        suggestPanel = new GiftMarketSearchSuggest.Panel(context, resourcesProvider, suggestDelegate, glass.factory, shadowPadding);
        suggestPanel.setVisibility(View.GONE);
        suggestPanel.setOnDrawnHeightChanged(delegate::onSuggestLayoutChanged);
        applyColors();
        updateBalance();
    }

    private int getThemedColor(int key) {
        return Theme.getColor(key, resourcesProvider);
    }

    public void onDestroy() {
        AndroidUtilities.cancelRunOnUIThread(queryRunnable);
    }

    /** Every color of the header from the current theme: at creation and on theme switches. */
    private void applyColors() {
        final int textColor = getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
        final int grayColor = getThemedColor(Theme.key_windowBackgroundWhiteGrayText);
        if (starsBalanceText != null) starsBalanceText.setTextColor(textColor);
        if (tonBalanceText != null) tonBalanceText.setTextColor(textColor);
        if (searchIcon != null) searchIcon.setColorFilter(new PorterDuffColorFilter(grayColor, PorterDuff.Mode.SRC_IN));
        if (searchEditText != null) {
            searchEditText.setTextColor(textColor);
            searchEditText.setHintTextColor(grayColor);
            searchEditText.setCursorColor(getThemedColor(Theme.key_featuredStickers_addButton));
        }
        if (clearButton != null) {
            clearButton.setTextColor(textColor);
            clearButton.setBackground(new LayerDrawable(new Drawable[] {
                Theme.createRoundRectDrawable(dp(12), Theme.multAlpha(textColor, 0.06f)),
                Theme.createRadSelectorDrawable(Theme.multAlpha(textColor, 0.10f), dp(12), dp(12))
            }));
        }
        if (searchCloseView != null) {
            closeColor = grayColor;
            // the ripple is unbounded (20dp around the icon): the button runs to the glass edge so the row doesn't clip it
            searchCloseView.setBackground(new InsetDrawable(Theme.createSelectorDrawable(Theme.multAlpha(textColor, .10f), Theme.RIPPLE_MASK_CIRCLE_20DP), dp(CLOSE_SHIFT_DP), 0, dp(ISLAND_END_DP), 0));
            searchCloseView.invalidate();
        }
        for (Chip c : new Chip[] { sortChip, collectionChip, modelChip, backdropChip, symbolChip }) {
            if (c == null) continue;
            c.root.setBackground(chipBackground(textColor));
            if (c.icon != null) c.icon.setColorFilter(new PorterDuffColorFilter(textColor, PorterDuff.Mode.SRC_IN));
            c.text.setTextColor(textColor);
            if (c.arrows != null) c.arrows.setColor(textColor);
        }
        if (suggestPanel != null) suggestPanel.updateColors();
    }

    private FrameLayout createBalanceIsland(Context context) {
        final FrameLayout island = new FrameLayout(context);
        final int glassPad = dp(BALANCE_GLASS_PAD);
        island.setPadding(glassPad, glassPad, glassPad, glassPad);
        island.setMinimumWidth(dp(BALANCE_ISLAND_H));
        island.setBackground(glass.factoryColor.create(island, BlurredBackgroundProviderImpl.simpleActionBar(resourcesProvider))
            .setRadius(dp(23)).setPadding(glassPad));

        // the texts apart from the glass: a menu growing out of the pill draws them alone
        final LinearLayout column = balanceColumn = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        column.setPadding(dp(BALANCE_ISLAND_PAD), 0, dp(BALANCE_ISLAND_PAD), 0);

        starsBalanceText = balanceLine(context, R.drawable.star_small_inner);
        tonBalanceText = balanceLine(context, R.drawable.mini_gram_14_color);
        column.addView(starsBalanceText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT));
        column.addView(tonBalanceText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT, 0, 1, 0, 0));
        island.addView(column, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT));

        ScaleStateListAnimator.apply(island, .04f, 1.5f);
        island.setOnClickListener(v -> showAccountMenu());
        return island;
    }

    private TextView balanceLine(Context context, int iconRes) {
        final TextView tv = new TextView(context);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        tv.setTypeface(AndroidUtilities.bold());
        tv.setIncludeFontPadding(false);
        tv.setSingleLine();
        tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        final Drawable d = context.getResources().getDrawable(iconRes).mutate();
        d.setBounds(0, 0, dp(13), dp(13));
        tv.setCompoundDrawables(d, null, null, null);
        tv.setCompoundDrawablePadding(dp(2));
        return tv;
    }

    public void updateBalance() {
        final StarsController sc = StarsController.getInstance(currentAccount);
        final StarsController tc = StarsController.getTonInstance(currentAccount);
        starsBalanceText.setText(sc.balanceAvailable() ? LocaleController.formatNumber(sc.getBalance().amount, ',') : "…");
        if (tc.balanceAvailable()) {
            final AmountUtils.Amount ton = tc.getBalanceAmount();
            tonBalanceText.setText(ton.round(2).asFormatString());
        } else {
            tonBalanceText.setText("…");
        }
    }

    private void showAccountMenu() {
        if (isSearchFocused()) return;
        final ItemOptions o = ItemOptions.makeOptions(fragment, balanceIsland);
        o.add(R.drawable.market_menu_stars, getString(R.string.GiftMarketMyStars), () -> fragment.presentFragment(new StarsIntroActivity()));
        o.add(R.drawable.outline_gram_24, getString(R.string.GiftMarketMyMoney), () -> fragment.presentFragment(new TONIntroActivity()));
        if (balanceMenuHost == null) {
            balanceMenuHost = new GlassPillMenuHost(glass, menuGlassColors(), resourcesProvider, dp(BALANCE_GLASS_PAD));
        }
        if (!balanceMenuHost.show(balanceIsland, balanceColumn, false, fragment.getSimpleMenuOverlay(), o)) {
            o.show();
        }
    }

    /** Between the island's content and the right edge of its glass. */
    private static final int ISLAND_END_DP = 6;

    private LinearLayout createSearchIsland(Context context) {
        final int shadow = shadowPadding;
        // Colorable: the theme switching while the screen is open recolors the whole header (ThemeBind.updateAll)
        class Island extends LinearLayout implements Theme.Colorable {
            Island(Context context) {
                super(context);
            }

            @Override
            public boolean dispatchTouchEvent(MotionEvent e) {
                // the room for the shadow isn't the island: a touch there goes to the list under it
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN && !GiftMarketSearchSuggest.insideGlass(this, e, shadow)) return false;
                return super.dispatchTouchEvent(e);
            }

            @Override
            public void updateColors() {
                applyColors();
            }
        }
        final LinearLayout island = new Island(context);
        island.setBackground(glass.factory.create(island, BlurredBackgroundProviderImpl.simpleActionBar(resourcesProvider)).setRadius(dp(18)).setPadding(shadow));
        island.setOrientation(LinearLayout.VERTICAL);
        // no right padding: the search row reaches the glass edge, so the close button's ripple fits inside the row;
        // the row and the chips keep ISLAND_END_DP from the edge themselves
        island.setPadding(dp(7) + shadow, dp(4) + shadow, shadow, dp(7) + shadow);
        // the island floats over the list: touches anywhere on its glass must not reach the gifts below
        island.setClickable(true);

        final FrameLayout searchRow = new FrameLayout(context);
        final ImageView searchIcon = this.searchIcon = new ImageView(context);
        searchIcon.setImageResource(R.drawable.outline_search_1_24);
        searchIcon.setScaleType(ImageView.ScaleType.CENTER);
        searchRow.addView(searchIcon, LayoutHelper.createFrame(24, 24, Gravity.LEFT | Gravity.CENTER_VERTICAL, 3, 0, 0, 0));

        final EditTextBoldCursor editText = searchEditText = new EditTextBoldCursor(context);
        editText.setBackground(null);
        editText.setPadding(0, 0, 0, 0);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        editText.setHint(getString(R.string.GiftMarketSearchHint));
        editText.setSingleLine();
        editText.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        editText.setCursorSize(dp(20));
        editText.setCursorWidth(1.5f);
        editText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                pendingQuery = s.toString();
                AndroidUtilities.cancelRunOnUIThread(queryRunnable);
                AndroidUtilities.runOnUIThread(queryRunnable, QUERY_DELAY);
                updateSuggest();
            }
        });
        editText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_SEARCH) return false;
            pendingQuery = v.getText().toString();
            delegateQuery();
            recordSearch(pendingQuery);
            AndroidUtilities.hideKeyboard(v);
            dropSearchFocus();
            return true;
        });
        editText.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) recordSearch(editText.getText().toString());
            updateSuggest();
            setSearchCloseVisible(hasFocus);
            updateClearPill();
        });
        searchRow.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 37, 0, 4 + ISLAND_END_DP, 0));

        clearButton = new TextView(context);
        clearButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        clearButton.setTypeface(AndroidUtilities.bold());
        clearButton.setGravity(Gravity.CENTER);
        clearButton.setPadding(dp(12), 0, dp(12), 0);
        clearButton.setText(getString(R.string.Clear));
        clearButton.setVisibility(View.GONE);
        ScaleStateListAnimator.apply(clearButton);
        clearButton.setOnClickListener(v -> clearAll());
        searchRow.addView(clearButton, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 24, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 4 + ISLAND_END_DP, 0));

        searchCloseView = new ImageView(context);
        searchCloseView.setScaleType(ImageView.ScaleType.CENTER);
        final CloseProgressDrawable2 closeDrawable = new CloseProgressDrawable2(1.5f) {
            @Override
            protected int getCurrentColor() {
                return closeColor;
            }
        };
        closeDrawable.setSide(dp(6f));
        searchCloseView.setImageDrawable(closeDrawable);
        searchCloseView.setPadding(dp(CLOSE_SHIFT_DP), 0, dp(ISLAND_END_DP), 0);
        searchCloseView.setContentDescription(getString(R.string.ClearButton));
        searchCloseView.setVisibility(View.GONE);
        searchCloseView.setOnClickListener(v -> {
            if (searchEditText.length() > 0) {
                searchEditText.setText("");
            } else {
                AndroidUtilities.hideKeyboard(searchEditText);
                dropSearchFocus();
            }
        });
        searchRow.addView(searchCloseView, LayoutHelper.createFrame(48 + ISLAND_END_DP, 40, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
        searchRow.setOnClickListener(v -> {
            editText.requestFocus();
            AndroidUtilities.showKeyboard(editText);
        });
        island.addView(searchRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40));

        final FrameLayout chipsFrame = new FrameLayout(context);
        final HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        final LinearLayout chips = new LinearLayout(context);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        sortChip = createChip(context, R.drawable.mini_gift_sorting_date, getString(R.string.ResellGiftFilterSortDateShort), false);
        collectionChip = createChip(context, 0, getString(R.string.Gift2ResaleFilterCollection), true);
        modelChip = createChip(context, 0, getString(R.string.Gift2ResaleFilterModel), true);
        backdropChip = createChip(context, 0, getString(R.string.Gift2ResaleFilterBackdrop), true);
        symbolChip = createChip(context, 0, getString(R.string.Gift2ResaleFilterSymbol), true);
        sortChip.root.setOnClickListener(v -> showSortMenu());
        collectionChip.root.setOnClickListener(v -> chipClick(collectionChip, CHIP_COLLECTIONS));
        modelChip.root.setOnClickListener(v -> chipClick(modelChip, CHIP_MODELS));
        backdropChip.root.setOnClickListener(v -> chipClick(backdropChip, CHIP_BACKDROPS));
        symbolChip.root.setOnClickListener(v -> chipClick(symbolChip, CHIP_SYMBOLS));
        chips.addView(sortChip.root, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 28));
        chips.addView(collectionChip.root, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 28, 4, 0, 0, 0));
        chips.addView(modelSlot = new ChipSlot(context, modelChip.root), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 28));
        chips.addView(backdropChip.root, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 28, 4, 0, 0, 0));
        chips.addView(symbolChip.root, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 28, 4, 0, 0, 0));
        scroll.addView(chips, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        chipsFrame.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 28));
        scroll.setHorizontalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(dp(32));
        island.addView(chipsFrame, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 28, 0, 4, ISLAND_END_DP, 0));

        return island;
    }

    private void delegateQuery() {
        AndroidUtilities.cancelRunOnUIThread(queryRunnable);
        delegate.onQueryChanged(pendingQuery == null ? "" : pendingQuery.trim());
    }

    public boolean isSearchFocused() {
        return searchEditText.hasFocus();
    }

    /** Takes the focus off the search field for good: plain clearFocus() in touch mode can hand it straight back to
     *  the field (the first focusable view), leaving the suggestions up. The page itself takes it instead. */
    public void dropSearchFocus() {
        final View page = fragment.getFragmentView();
        if (page != null) {
            page.setFocusableInTouchMode(true);
            page.requestFocus();
        }
        searchEditText.clearFocus();
    }

    /** Back with the search field focused: the keyboard and the suggestions go, the screen stays. */
    public boolean closeSearch() {
        if (!isSearchFocused()) return false;
        AndroidUtilities.hideKeyboard(searchEditText);
        dropSearchFocus();
        return true;
    }

    /** The query in the field, without waiting for the pause (empty for none). */
    public String getQuery() {
        return searchEditText.getText().toString().trim();
    }

    /** Puts a query into the field, without reporting it back. */
    public void setQuery(String query) {
        AndroidUtilities.cancelRunOnUIThread(queryRunnable);
        pendingQuery = query == null ? "" : query;
        if (!searchEditText.getText().toString().equals(pendingQuery)) {
            searchEditText.setText(pendingQuery);
            AndroidUtilities.cancelRunOnUIThread(queryRunnable);
        }
    }

    private void clearAll() {
        setQuery("");
        dropSearchFocus();
        AndroidUtilities.hideKeyboard(searchEditText);
        delegate.onClearAll();
    }

    /** the focused field's × fades / scales in and out; the input keeps clear of it. */
    private void setSearchCloseVisible(boolean show) {
        if (searchCloseShown == show) return;
        searchCloseShown = show;
        searchEditText.setPadding(0, 0, show ? dp(28) : 0, 0);
        searchCloseView.animate().cancel();
        if (show) {
            searchCloseView.setVisibility(View.VISIBLE);
            searchCloseView.setAlpha(0f);
            searchCloseView.setScaleX(.6f);
            searchCloseView.setScaleY(.6f);
            searchCloseView.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200)
                .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).withEndAction(null).start();
        } else {
            searchCloseView.animate().alpha(0f).scaleX(.6f).scaleY(.6f).setDuration(160)
                .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                .withEndAction(() -> { if (!searchCloseShown) searchCloseView.setVisibility(View.GONE); }).start();
        }
    }

    /** Whether any filter is on: the Clear pill shows for it while the field isn't focused. */
    public void setHasFilters(boolean hasFilters) {
        this.hasFilters = hasFilters;
        updateClearPill();
    }

    private void updateClearPill() {
        final boolean show = !isSearchFocused() && (hasFilters || getQuery().length() > 0);
        if (clearShown == show) return;
        clearShown = show;
        clearButton.animate().cancel();
        if (show) {
            clearButton.setVisibility(View.VISIBLE);
            clearButton.setAlpha(0f);
            clearButton.setScaleX(.7f);
            clearButton.setScaleY(.7f);
            clearButton.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).withEndAction(null).start();
        } else {
            clearButton.animate().alpha(0f).scaleX(.7f).scaleY(.7f).setDuration(200).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).withEndAction(() -> clearButton.setVisibility(View.GONE)).start();
        }
    }

    /** The collections with listings, by title. */
    @Nullable
    private TL_stars.StarGift findCollection(long giftId) {
        for (TL_stars.StarGift g : StarsController.getInstance(currentAccount).gifts) {
            if (g != null && g.id == giftId) return g;
        }
        return null;
    }

    @Nullable
    private TL_stars.StarGift findCollectionByTitle(String name) {
        final String n = name.trim();
        for (TL_stars.StarGift g : StarsController.getInstance(currentAccount).gifts) {
            if (g != null && g.availability_resale > 0 && g.title != null && g.title.trim().equalsIgnoreCase(n)) return g;
        }
        return null;
    }

    /** A searched text: a collection's exact title counts for that collection, any other text goes to Recent. */
    public void recordSearch(String text) {
        if (text == null) return;
        final String q = text.trim();
        if (q.isEmpty() || q.equalsIgnoreCase(lastRecorded)) return;
        lastRecorded = q;
        final TL_stars.StarGift exact = findCollectionByTitle(q);
        if (exact != null) {
            searchHistory.removeRecent(exact.title);
            searchHistory.bumpCollection(exact.id);
            return;
        }
        searchHistory.addRecent(q);
    }

    /** A collection the user picked: it goes up among the suggested ones. */
    public void bumpCollection(long giftId) {
        searchHistory.bumpCollection(giftId);
    }

    /** The chips for the typed text: all of them for an empty field, else those with a word starting with it. */
    private void bindSuggest(boolean animated) {
        final String typed = searchEditText.getText().toString();
        final ArrayList<GiftMarketSearchSuggest.Collection> top = new ArrayList<>();
        int topN = 0;
        for (long id : searchHistory.topCollections()) {
            final TL_stars.StarGift g = findCollection(id);
            if (g == null) continue;
            if (++topN > TOP_COLLECTIONS) break;
            if (!GiftMarketSearchSuggest.matchesPrefix(g.title, typed)) continue;
            final GiftMarketSearchSuggest.Collection c = new GiftMarketSearchSuggest.Collection();
            c.id = g.id;
            c.title = g.title;
            c.document = g.getDocument();
            top.add(c);
        }
        final ArrayList<String> recent = new ArrayList<>();
        for (String q : searchHistory.recent()) {
            if (findCollectionByTitle(q) == null && GiftMarketSearchSuggest.matchesPrefix(q, typed)) recent.add(q);
        }
        suggestPanel.bind(top, recent, animated);
    }

    /** Shown while the field is focused and some chip matches the typed text (all chips for an empty field); follows
     *  every keystroke, chips animating in / out. */
    private void updateSuggest() {
        boolean show = isSearchFocused();
        if (show) {
            bindSuggest(suggestShown);
            show = suggestPanel.hasContent();
        }
        if (show == suggestShown) return;
        suggestShown = show;
        suggestPanel.animate().cancel();
        if (show) {
            delegate.onSuggestLayoutChanged();
            suggestPanel.setVisibility(View.VISIBLE);
            suggestPanel.setAlpha(0f);
            suggestPanel.setPivotY(0);
            suggestPanel.setPivotX(suggestPanel.getWidth() / 2f);
            suggestPanel.setScaleX(.96f);
            suggestPanel.setScaleY(.96f);
            suggestPanel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220)
                .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                .setUpdateListener(a -> delegate.onSuggestLayoutChanged()).withEndAction(null).start();
        } else {
            suggestPanel.animate().alpha(0f).scaleX(.97f).scaleY(.97f).setDuration(150)
                .setInterpolator(CubicBezierInterpolator.EASE_OUT)
                .setUpdateListener(a -> delegate.onSuggestLayoutChanged())
                .withEndAction(() -> {
                    if (!suggestShown) suggestPanel.setVisibility(View.GONE);
                    delegate.onSuggestLayoutChanged();
                }).start();
        }
    }

    /** How much further the top fade goes for the suggestions' glass under the island, as far as they are shown. */
    public int getSuggestExtent(int gap) {
        if (suggestPanel.getVisibility() != View.VISIBLE) return 0;
        return Math.round(suggestPanel.getAlpha() * (gap + suggestPanel.getDrawnHeight() - 2 * shadowPadding));
    }

    private final GiftMarketSearchSuggest.Delegate suggestDelegate = new GiftMarketSearchSuggest.Delegate() {
        @Override
        public void onRecentPicked(String q) {
            searchEditText.setText(q);
            searchEditText.setSelection(searchEditText.length());
            pendingQuery = q;
            delegateQuery();
            lastRecorded = null;
            recordSearch(q);
            AndroidUtilities.hideKeyboard(searchEditText);
            dropSearchFocus();
        }

        @Override
        public void onRecentRemoved(String q) {
            searchHistory.removeRecent(q);
            // searched again, it is recorded again
            if (q.equalsIgnoreCase(lastRecorded)) lastRecorded = null;
            updateSuggest();
        }

        @Override
        public void onCollectionRemoved(long giftId) {
            searchHistory.removeCollection(giftId);
            updateSuggest();
        }

        @Override
        public void onCollectionPicked(long giftId) {
            bumpCollection(giftId);
            setQuery("");
            AndroidUtilities.hideKeyboard(searchEditText);
            dropSearchFocus();
            delegate.onCollectionPicked(giftId);
        }
    };

    private static class Chip {
        LinearLayout root;
        ImageView icon;
        TextView text;
        ArrowsDrawable arrows;
    }

    private void chipClick(Chip chip, int type) {
        if (fragment.getParentActivity() == null) return;
        openingChip = chip;
        delegate.onChipClick(type);
        openingChip = null;
    }

    /**
     * Shows a chip's sheet: its arrows point in while the sheet is up, {@code onClosed} runs as it goes. Call from
     * {@link Delegate#onChipClick}. False when the sheet can't be shown now (a screen transition or a swipe back).
     */
    public boolean showChipSheet(Dialog sheet, @Nullable Runnable onClosed) {
        final Chip chip = openingChip;
        openingChip = null;
        final Runnable closed = () -> {
            if (chip != null && chip.arrows != null) chip.arrows.setOpen(false);
            if (onClosed != null) onClosed.run();
        };
        if (sheet instanceof BottomSheet) {
            ((BottomSheet) sheet).setOpenNoDelay(true);
            ((BottomSheet) sheet).setOnHideListener(d -> closed.run());
        }
        if (fragment.showDialog(sheet, d -> closed.run()) == null) return false;
        if (chip != null && chip.arrows != null) chip.arrows.setOpen(true);
        return true;
    }

    /** Chip background: text/primary 6% fill + a 10% ripple clipped to the r14 pill (from the touch point). */
    private static Drawable chipBackground(int textColor) {
        return new LayerDrawable(new Drawable[] {
            Theme.createRoundRectDrawable(dp(14), Theme.multAlpha(textColor, 0.06f)),
            Theme.createRadSelectorDrawable(Theme.multAlpha(textColor, 0.10f), dp(14), dp(14))
        });
    }

    private Chip createChip(Context context, int leftIcon, CharSequence text, boolean arrows) {
        final Chip c = new Chip();
        final LinearLayout chip = new LinearLayout(context);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(leftIcon != 0 ? 9 : 11), 0, dp(arrows ? 5 : 10), 0);
        if (leftIcon != 0) {
            final ImageView iv = new ImageView(context);
            iv.setImageResource(leftIcon);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            chip.addView(iv, LayoutHelper.createLinear(16, 16, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
            c.icon = iv;
        }
        final TextView tv = c.text = new GiftMarketSearchSuggest.FadeTextView(context);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        tv.setTypeface(AndroidUtilities.bold());
        tv.setText(text);
        chip.addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        if (arrows) {
            final ImageView iv = new ImageView(context);
            iv.setImageDrawable(c.arrows = new ArrowsDrawable());
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            chip.addView(iv, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
        }
        c.root = chip;
        ScaleStateListAnimator.apply(chip, .03f, 1.2f);
        return c;
    }

    /** The label for a filter chip: its name with nothing picked, the picked value's name, or "N picked". */
    public static String chipLabel(String base, int count, String single, String pluralKey) {
        if (count <= 0) return base;
        if (count == 1 && single != null) return single;
        return LocaleController.formatPluralString(pluralKey, count);
    }

    public void setSort(int iconRes, CharSequence text) {
        sortChip.icon.setImageResource(iconRes);
        sortChip.text.setText(text);
    }

    public void setChipLabels(CharSequence collection, CharSequence model, CharSequence backdrop, CharSequence symbol) {
        collectionChip.text.setText(collection);
        modelChip.text.setText(model);
        backdropChip.text.setText(backdrop);
        symbolChip.text.setText(symbol);
    }

    /** The Model chip slides in and out: models filter only within one collection. */
    public void setModelChipShown(boolean show) {
        if (modelChipShown == show) return;
        modelChipShown = show;
        if (modelChipAnimator != null) modelChipAnimator.cancel();
        final float from = modelSlot.progress, to = show ? 1f : 0f;
        if (!island.isLaidOut() || !island.isAttachedToWindow()) {
            modelSlot.setProgress(to);
            modelSlot.setVisibility(show ? View.VISIBLE : View.GONE);
            return;
        }
        modelSlot.setVisibility(View.VISIBLE);
        final ValueAnimator a = modelChipAnimator = ValueAnimator.ofFloat(0f, 1f);
        a.addUpdateListener(v -> modelSlot.setProgress(AndroidUtilities.lerp(from, to, (float) v.getAnimatedValue())));
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (modelChipAnimator != animation) return;
                modelChipAnimator = null;
                if (!modelChipShown) modelSlot.setVisibility(View.GONE);
            }
        });
        a.setDuration(show ? 300 : 180);
        a.setInterpolator(show ? CubicBezierInterpolator.EASE_OUT_QUINT : CubicBezierInterpolator.EASE_OUT);
        a.start();
    }

    /**
     * Holds a chip; measures (chip + 4dp gap) × progress, so the chips after it slide with the width every frame.
     * The chip is drawn scaled by the progress from its left edge: scaled, it ends exactly at the slot's right edge, so
     * nothing draws past the slot's bounds.
     */
    private static class ChipSlot extends FrameLayout {
        final View chip;
        float progress = 1f;

        ChipSlot(Context context, View chip) {
            super(context);
            this.chip = chip;
            addView(chip);
        }

        void setProgress(float p) {
            progress = p;
            final float c = Math.max(0f, Math.min(1f, p));
            setAlpha(Math.max(0f, Math.min(1f, (c - .15f) / .7f)));
            requestLayout();
            invalidate();
        }

        @Override
        protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
            if (progress >= 1f) return super.drawChild(canvas, child, drawingTime);
            final float scale = Math.max(.01f, progress);
            canvas.save();
            canvas.scale(scale, scale, child.getLeft(), getHeight() / 2f);
            final boolean r = super.drawChild(canvas, child, drawingTime);
            canvas.restore();
            return r;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            chip.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(heightMeasureSpec), MeasureSpec.EXACTLY));
            setMeasuredDimension(Math.round((chip.getMeasuredWidth() + dp(4)) * progress), MeasureSpec.getSize(heightMeasureSpec));
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            final int l = Math.round(dp(4) * progress);
            chip.layout(l, 0, l + chip.getMeasuredWidth(), chip.getMeasuredHeight());
        }
    }

    /** arrows-select (two chevrons, 1.33dp round strokes, 18dp) that flip to "pointing in" while a sheet is open. */
    private static class ArrowsDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private float progress;
        private ValueAnimator animator;
        private boolean open;

        ArrowsDrawable() {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(dp(1.33f));
        }

        void setColor(int color) {
            if (paint.getColor() == color) return;
            paint.setColor(color);
            invalidateSelf();
        }

        void setOpen(boolean value) {
            if (open == value) return;
            open = value;
            if (animator != null) animator.cancel();
            animator = ValueAnimator.ofFloat(progress, value ? 1f : 0f);
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidateSelf();
            });
            animator.setDuration(200);
            animator.setInterpolator(CubicBezierInterpolator.EASE_OUT);
            animator.start();
        }

        private void chevron(Canvas canvas, float u, float cx, float midY, float dir, float halfW) {
            path.rewind();
            path.moveTo((cx - halfW) * u, (midY - dir * 4f) * u);
            path.lineTo(cx * u, (midY + dir * 4f) * u);
            path.lineTo((cx + halfW) * u, (midY - dir * 4f) * u);
            canvas.drawPath(path, paint);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            final Rect b = getBounds();
            canvas.save();
            canvas.translate(b.left, b.top);
            final float u = b.width() / 54f, p = progress;
            final float halfW = AndroidUtilities.lerp(8.75f, 7.75f, p);
            chevron(canvas, u, 27, AndroidUtilities.lerp(15.5f, 18.5f, p), AndroidUtilities.lerp(-1f, 1f, p), halfW);
            chevron(canvas, u, 27, AndroidUtilities.lerp(38.5f, 35.5f, p), AndroidUtilities.lerp(1f, -1f, p), halfW);
            canvas.restore();
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return dp(18); }
        @Override public int getIntrinsicHeight() { return dp(18); }
    }

    private void showSortMenu() {
        final SimpleActionBarMenuOverlay overlay = fragment.getSimpleMenuOverlay();
        if (overlay == null || overlay.isOpened() || !sortChip.root.isAttachedToWindow()) return;
        final ItemOptions o = ItemOptions.makeOptions(fragment, sortChip.root);
        delegate.onFillSortMenu(o);
        if (!(o.getLayout() instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout)) return;
        if (sortMenuHost == null) sortMenuHost = new ChipMenuHost(sortChip.root, overlay);
        o.setOnDismiss(() -> overlay.close(true));
        overlay.open(sortMenuHost, (ActionBarPopupWindow.ActionBarPopupWindowLayout) o.getLayout());
    }

    /** The glass colors of the header's pills for a menu growing out of them, with the pills' own soft shadow. */
    private PillShadowColors menuGlassColors() {
        return new PillShadowColors(BlurredBackgroundProviderImpl.simpleActionBar(resourcesProvider));
    }

    /**
     * The colors of a glass provider with its shadow as the override: the menu overlay's glass takes the shadow only
     * from the override, without it the menu had a tight shadow of its own and the pill's soft one came back at the end.
     */
    private static class PillShadowColors implements BlurredBackgroundColorProvider {
        private final BlurredBackgroundProvider base;
        /** For a menu out of a button without a shadow of its own: the share of the shadow shown. */
        float shadowAlpha = 1f;

        PillShadowColors(BlurredBackgroundProvider base) {
            this.base = base;
        }

        @Override
        public int getShadowColor() {
            final int c = base.getShadowColor();
            return shadowAlpha >= 1f ? c : ColorUtils.setAlphaComponent(c, Math.round(Color.alpha(c) * Math.max(0f, shadowAlpha)));
        }
        @Override public int getBackgroundColor() { return base.getBackgroundColor(); }
        @Override public int getStrokeColorTop() { return base.getStrokeColorTop(); }
        @Override public int getStrokeColorBottom() { return base.getStrokeColorBottom(); }
        @Override public int getOutlineShadowColor() { return base.getOutlineShadowColor(); }
        @Override public int getOutlineColor() { return base.getOutlineColor(); }
        @Override public float getOutlineWidth() { return base.getOutlineWidth(); }

        @Override
        public float getShadowRadiusOverride() {
            final float o = base.getShadowRadiusOverride();
            return o >= 0 ? o : base.getShadowRadius();
        }

        @Override
        public float getShadowDyOverride() {
            final float o = base.getShadowDyOverride();
            return o >= 0 ? o : base.getShadowDy();
        }
    }

    /**
     * A chip of the search island (its own fill, no glass) as a host of the screen's menu overlay: the menu's glass
     * appears over the chip and grows down out of it, the overlay paints the chip's fill on the growing shape.
     */
    private class ChipMenuHost implements MenuOverlayHost {
        private final View chip;
        private final SimpleActionBarMenuOverlay overlay;
        private final PillShadowColors colors = menuGlassColors();
        private boolean shown;

        ChipMenuHost(View chip, SimpleActionBarMenuOverlay overlay) {
            this.chip = chip;
            this.overlay = overlay;
        }

        @Nullable
        @Override
        public BlurredBackgroundDrawable createMenuGlass(View owner) {
            return glass.menuFactory.create(owner).setColorProvider(colors).setRadius(dp(14)).setPadding(dp(6));
        }

        @Nullable
        @Override
        public BlurredBackgroundColorProvider getMenuGlassColorProvider() {
            return colors;
        }

        @Override
        public int getButtonsGlassBackgroundColor() {
            return colors.getBackgroundColor();
        }

        @Nullable
        @Override
        public BlurredBackgroundColorProvider getButtonsGlassColorProvider() {
            return colors;
        }

        @Override
        public boolean hasMenuGlassStroke() {
            return true;
        }

        @Override
        public void setMenuGlassFrostedProgress(float progress) {
            if (glass.menuGlassSource != null) glass.menuGlassSource.setProgress(progress);
            // the chip has no glass and no shadow: the menu's shadow comes and goes with it
            colors.shadowAlpha = progress;
        }

        @Override
        public boolean getMenuItemGlassRect(@Nullable ActionBarMenuItem item, RectF out) {
            out.set(0, 0, chip.getWidth(), chip.getHeight());
            return true;
        }

        /** None: the chip stays in its row (clipped and faded by the row like the other chips), the glass grows over it. */
        @Override
        public View getMenuView() {
            return null;
        }

        @NonNull
        @Override
        public View getMenuHostView() {
            return chip;
        }

        @Override
        public void setMenuOverlay(@Nullable SimpleActionBarMenuOverlay overlay, @Nullable ActionBarMenuItem item) {
            shown = overlay != null;
        }

        @Nullable
        @Override
        public SimpleActionBarMenuOverlay getOpenMenuOverlay() {
            return shown ? overlay : null;
        }

        @Nullable
        @Override
        public Theme.ResourcesProvider getMenuResourcesProvider() {
            return resourcesProvider;
        }

        @Override
        public boolean isMenuCentered() {
            return true;
        }

        @Override
        public boolean hasButtonGlass() {
            return false;
        }

        @Override
        public boolean isMenuContentFadeByShape() {
            return true;
        }
    }
}
