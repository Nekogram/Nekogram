package org.telegram.ui.Gifts;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.ilerp;
import static org.telegram.messenger.LocaleController.formatPluralStringComma;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.messenger.Utilities.clamp01;
import static org.telegram.ui.Stars.StarsController.findAttributes;

import org.telegram.messenger.FileLog;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLitePreparedStatement;
import org.telegram.messenger.MessagesStorage;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.Vector;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.graphics.RectF;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.AppGlobalConfig;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.SimpleActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BottomSheetWithRecyclerListView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.CheckBox2;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.EditTextCaption;
import org.telegram.ui.Components.FireworksOverlay;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.LoadingSpan;
import org.telegram.ui.Components.RLottieDrawable;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.TypefaceSpan;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stars.StarGiftSheet;
import org.telegram.ui.Wallet.GramWallet;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.Stars.StarsIntroActivity;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import android.graphics.Rect;
import android.net.Uri;
import java.util.Locale;


public class ResaleGiftsFragment extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    private final long dialogId;
    private final long gift_id;
    private final String gift_name;
    private final ResaleGiftsList list;

    public ResaleGiftsFragment(long dialogId, String gift_name, long gift_id, Theme.ResourcesProvider resourcesProvider) {
        this.dialogId = dialogId;
        this.gift_name = gift_name;
        this.gift_id = gift_id;
        this.resourceProvider = resourcesProvider;
        list = new ResaleGiftsList(currentAccount, gift_id, this::updateList);
        list.load();
    }

    /** The market on its own: every collection, no collection picked. */
    private ResaleGiftsFragment(int account, long dialogId) {
        setCurrentAccount(account);
        this.dialogId = dialogId;
        this.gift_name = null;
        this.gift_id = 0;
        this.resourceProvider = null;
        list = new ResaleGiftsList(currentAccount, 0, this::updateList);
        list.giftIds.clear();
        // all the collections are the merged search: the sources picked by default must suit it
        list.keepSourceForMerged();
        list.load();
    }

    /** The collections the catalog opened with: none (all of them) for the market, else its one collection. */
    private ArrayList<Long> openedCollections() {
        final ArrayList<Long> ids = new ArrayList<>();
        if (gift_id != 0) ids.add(gift_id);
        return ids;
    }

    private boolean atOpenedCollections() {
        return new HashSet<>(list.getCollections()).equals(new HashSet<>(openedCollections()));
    }



    /**
     * The market opened on its own, not from a gift: the purchase is for yourself, every collection is listed. It never
     * waits for the gifts catalog: the collections of the filters fill in once it loads.
     */
    public static ResaleGiftsFragment createMarket(int account) {
        StarsController.getInstance(account).loadStarGifts();
        final ResaleGiftsFragment market = new ResaleGiftsFragment(account, UserConfig.getInstance(account).getClientUserId());
        market.standalone = true;
        return market;
    }

    /** Opened on its own, not from "Send a Gift": a lot's sheet offers "Send as a Gift" besides Buy. */
    private boolean standalone;

    private Utilities.Callback<Boolean> closeParentSheet;
    public ResaleGiftsFragment setCloseParentSheet(Utilities.Callback<Boolean>  closeParentSheet) {
        this.closeParentSheet = closeParentSheet;
        return this;
    }

    private UniversalRecyclerView listView;
    private View listTopOverlay;
    private FrameLayout onlyStarsContainer;
    private CheckBox2 onlyStarsCheckbox;
    private LargeEmptyView emptyView;
    private boolean emptyViewVisible;

    private GiftMarketHeader header;
    /** How far the header has gone up with the list scrolled: the action bar fades, the search island docks at its top. */
    private float collapse;

    private FireworksOverlay fireworksOverlay;

    private int insetTop;
    private int insetBottom;

    /** The search island's glass: the field's row (4 + 40) over the chips' row (4 + 28), 7 under it. */
    private static final int ISLAND_HEIGHT_DP = 4 + 40 + 4 + 28 + 7;
    /** The height of the bottom pill ("Stars only"). */
    private static final int BOTTOM_PILL_HEIGHT_DP = 40;
    /** The market's grid: the cards 12 from the screen's sides and 9 apart, the first row 14 under the island. The
     *  cells draw their card inset by the card's padding, the list's margins and gaps take it off. */
    private static final float GRID_SIDE_DP = 12, GRID_GAP_DP = 9, GRID_TOP_DP = 14;
    private static final float LIST_SIDE_DP = GRID_SIDE_DP - GiftSheet.CardBackground.PADDING_HORIZONTAL_DP;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public boolean onFragmentCreate() {
        getNotificationCenter().addObserver(this, NotificationCenter.starBalanceUpdated);
        getNotificationCenter().addObserver(this, NotificationCenter.starGiftsLoaded);
        StarsController.getInstance(currentAccount).getBalance();
        StarsController.getTonInstance(currentAccount).getBalance();
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        // a page arriving later must not touch the gone views
        list.cancel();
        refillOpenSheet = null;
        pendingAttributeFilter = null;
        pendingLinkFilter = null;
        destroyed = true;
        getNotificationCenter().removeObserver(this, NotificationCenter.starBalanceUpdated);
        getNotificationCenter().removeObserver(this, NotificationCenter.starGiftsLoaded);
        if (header != null) header.onDestroy();
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.starGiftsLoaded && pendingLink != null && !StarsController.getInstance(currentAccount).gifts.isEmpty()) {
            final Uri link = pendingLink;
            pendingLink = null;
            applyLink(link);
        }
        if (header == null) return;
        if (id == NotificationCenter.starBalanceUpdated) {
            header.updateBalance();
        } else if (id == NotificationCenter.starGiftsLoaded) {
            updateHeader();
        }
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (header != null && header.isSearchFocused()) {
            if (invoked) header.closeSearch();
            return false;
        }
        return super.onBackPressed(invoked);
    }

    @Override
    public View createView(Context context) {
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });
        simpleActionBar.setTitle(getString(R.string.WalletOnchainGiftTitle));
        StarsController.getInstance(currentAccount).loadStarGifts();

        final FrameLayout fragmentView = new FrameLayout(context);
        ThemeBind.backgroundColor(fragmentView, Theme.key_windowBackgroundGray, getResourceProvider());
        this.fragmentView = fragmentView;

        final BaseFragmentSimpleGlass glass = getBaseSimpleGlass();

        listView = new UniversalRecyclerView(this, this::fillItems, this::onItemClick, this::onItemLongClick) {
            @Override
            public Integer getSelectorColor(int position) {
                return 0;
            }

            @Override
            protected void onLayout(boolean changed, int l, int t, int r, int b) {
                super.onLayout(changed, l, t, r, b);
                // the items change without a scroll too (a new query, an empty result): the header follows them
                updateCollapse();
            }
        };
        listView.adapter.setApplyBackground(false);
        listView.setSpanCount(3);
        listView.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override
            public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
                if (!(view.getLayoutParams() instanceof GridLayoutManager.LayoutParams)) return;
                final GridLayoutManager.LayoutParams lp = (GridLayoutManager.LayoutParams) view.getLayoutParams();
                if (lp.getSpanSize() != 1) return;
                // the gap past the cards' own insets, split so every column keeps the same width
                final int gap = dp(GRID_GAP_DP - 2 * GiftSheet.CardBackground.PADDING_HORIZONTAL_DP);
                final int col = lp.getSpanIndex();
                outRect.left = col * gap / 3;
                outRect.right = gap - (col + 1) * gap / 3;
            }
        });
        listView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (isLoadingVisible()) {
                    list.load();
                }
                updateCollapse();
            }

            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    snapCollapse();
                }
            }
        });
        fragmentView.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));

        emptyView = new LargeEmptyView(context, v -> {
            final boolean nothingToReset = !hasFilters() && TextUtils.isEmpty(list.getQuery());
            if (nothingToReset) {
                // the sources picked when the catalog opens are what is empty: all the shown ones instead, or a source
                // that is shown but not picked by default ("For Grams" next to the default Stars) can't be reached
                list.pickAllListingFilters();
            } else {
                list.clearListingFilters();
            }
            clearFilters();
        }, resourceProvider);
        emptyViewVisible = false;
        emptyView.setAlpha(0.0f);
        emptyView.setScaleX(0.95f);
        emptyView.setScaleY(0.95f);
        emptyView.setVisibility(View.GONE);
        fragmentView.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
        // a catalog with no source to ask is empty before this view is there: the list has filled its items without it
        if (list.gifts.isEmpty() && !list.loading && list.endReached) {
            updateEmptyView(true);
        }

        listTopOverlay = new View(context);
        fragmentView.addView(listTopOverlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 0, Gravity.TOP));

        glass.setViews(fragmentView, listView, simpleActionBar, resourceProvider);
        // the top row: the list never passes under the back button, its glass is the background color, no lens
        simpleActionBar.setButtonsGlass(glass.factoryColor);
        listTopOverlay.setBackground(glass.createActionBarFadeDrawable(listTopOverlay));
        simpleActionBar.setBackground(null);

        header = new GiftMarketHeader(this, glass, resourceProvider, headerDelegate);
        simpleActionBar.addView(header.balanceIsland, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, GiftMarketHeader.BALANCE_ISLAND_H, Gravity.TOP | Gravity.RIGHT));

        final LinearLayout checkboxLayout = new LinearLayout(context);
        checkboxLayout.setPadding(dp(4), 0, dp(15), 0);
        checkboxLayout.setOrientation(LinearLayout.HORIZONTAL);

        final CheckBox2 checkbox = onlyStarsCheckbox = new CheckBox2(context, 24, resourceProvider);
        checkbox.setColor(Theme.key_radioBackgroundChecked, Theme.key_checkboxDisabled, Theme.key_checkboxCheck);
        checkbox.setDrawUnchecked(true);
        checkbox.setChecked(list.isStarsOnly(), false);
        checkbox.setDrawBackgroundAsArc(10);
        checkbox.setTranslationX(dp(4));
        checkbox.setScaleX(0.8f);
        checkbox.setScaleY(0.8f);
        checkboxLayout.addView(checkbox, LayoutHelper.createLinear(26, 26, Gravity.CENTER_VERTICAL));

        final TextView checkboxTextView = new TextView(context);
        ThemeBind.textColor(checkboxTextView, Theme.key_windowBackgroundWhiteBlackText, resourceProvider);
        checkboxTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        checkboxTextView.setText(getString(R.string.GiftResaleStarsOnly));
        checkboxLayout.addView(checkboxTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 9, 0, 0, 0));

        onlyStarsContainer = new FrameLayout(context);
        onlyStarsContainer.setPadding(dp(8), dp(8), dp(8), dp(8));
        onlyStarsContainer.setBackground(glass.factory.create(onlyStarsContainer)
            .setColorProvider(BlurredBackgroundProviderImpl.simpleActionBar(resourceProvider))
            .setPadding(dp(8))
            .setRadius(dp(BOTTOM_PILL_HEIGHT_DP / 2f)));
        onlyStarsContainer.setOnClickListener(v -> {
            if (list.isStarsOnly()) {
                // all the shown sources: those picked when the catalog opens may be Stars alone again
                list.setListingFilters(true, true, true);
            } else {
                list.setListingFilters(true, false, false);
            }
            updateHeader();
        });
        onlyStarsContainer.addView(checkboxLayout, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT));
        ScaleStateListAnimator.apply(onlyStarsContainer, 0.04f, 1.5f);
        fragmentView.addView(onlyStarsContainer, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, BOTTOM_PILL_HEIGHT_DP + 8 + 8, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM));
        // "Stars only" means something only next to another shown source
        if (!list.canFilterStars() || !list.canFilterTon() && !list.canFilterFragment()) {
            onlyStarsContainer.setVisibility(View.GONE);
        }

        // larger than their glass by the room for its shadow on every side
        final int shadow = header.shadowPadding, side = dp(BaseFragmentSimpleGlass.PILLS_GAP_DP) - shadow;
        final FrameLayout.LayoutParams islandParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ISLAND_HEIGHT_DP) + 2 * shadow, Gravity.TOP);
        islandParams.leftMargin = islandParams.rightMargin = side;
        fragmentView.addView(header.island, islandParams);
        final FrameLayout.LayoutParams suggestParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        suggestParams.leftMargin = suggestParams.rightMargin = side;
        fragmentView.addView(header.suggestPanel, suggestParams);

        fireworksOverlay = new FireworksOverlay(getContext());
        fragmentView.addView(fireworksOverlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        onInsets(0, 0, 0, 0);
        updateHeader();

        return fragmentView;
    }

    private final GiftMarketHeader.Delegate headerDelegate = new GiftMarketHeader.Delegate() {
        @Override
        public void onQueryChanged(String query) {
            pendingAttributeFilter = null;
            pendingLinkFilter = null;
            list.setQuery(query);
            updateHeader();
        }

        @Override
        public void onFillSortMenu(ItemOptions options) {
            fillSortMenu(options);
        }

        @Override
        public void onChipClick(int chip) {
            switch (chip) {
                case GiftMarketHeader.CHIP_COLLECTIONS: openCollectionsSheet(); break;
                case GiftMarketHeader.CHIP_MODELS: openModelsSheet(); break;
                case GiftMarketHeader.CHIP_BACKDROPS: openAttributeSheet(GiftMarketFilterSheet.TYPE_BACKDROPS); break;
                case GiftMarketHeader.CHIP_SYMBOLS: openAttributeSheet(GiftMarketFilterSheet.TYPE_SYMBOLS); break;
            }
        }

        @Override
        public void onClearAll() {
            clearFilters();
        }

        @Override
        public void onCollectionPicked(long giftId) {
            final ArrayList<Long> ids = new ArrayList<>();
            ids.add(giftId);
            pendingAttributeFilter = null;
            pendingLinkFilter = null;
            list.setQuery(null);
            list.setCollections(ids);
            updateHeader();
        }

        @Override
        public void onSuggestLayoutChanged() {
            updateCollapse();
        }
    };

    /** The collections, the attributes and the query off: the catalog as it opened, with its listing sources kept. */
    private void clearFilters() {
        pendingAttributeFilter = null;
        pendingLinkFilter = null;
        if (header != null) header.setQuery("");
        list.notSelectedModelAttributes.clear();
        list.notSelectedBackdropAttributes.clear();
        list.notSelectedPatternAttributes.clear();
        final boolean otherCollections = !atOpenedCollections();
        final boolean hadQuery = !TextUtils.isEmpty(list.getQuery());
        list.setQuery(null);
        if (otherCollections) {
            list.setCollections(openedCollections());
        } else if (!hadQuery) {
            list.reload();
        }
        updateHeader();
    }

    /** Some filter of the chips is on: other collections than the one the catalog opened with, or attributes. */
    private boolean hasFilters() {
        return !atOpenedCollections()
            || !list.notSelectedModelAttributes.isEmpty() || !list.notSelectedBackdropAttributes.isEmpty() || !list.notSelectedPatternAttributes.isEmpty();
    }

    private void updateHeader() {
        updateSubtitle();
        if (onlyStarsCheckbox != null) onlyStarsCheckbox.setChecked(list.isStarsOnly(), true);
        if (header == null) return;
        final ResaleGiftsList.Sorting sorting = list.getSorting();
        final int sortIcon = sorting == ResaleGiftsList.Sorting.BY_PRICE || sorting == ResaleGiftsList.Sorting.BY_PRICE_DESC ? R.drawable.mini_gift_sorting_price
            : sorting == ResaleGiftsList.Sorting.BY_NUMBER ? R.drawable.mini_gift_sorting_num : R.drawable.mini_gift_sorting_date;
        header.setSort(sortIcon, getString(sorting.shortResId));

        final ArrayList<Long> ids = list.getCollections();
        final String collection = GiftMarketHeader.chipLabel(getString(R.string.Gift2ResaleFilterCollection), ids.size(),
            ids.size() == 1 ? getCollectionTitle(ids.get(0)) : null, "Gift2ResaleFilterCollections");

        final HashSet<Long> models = selectedModels();
        String single = null;
        if (models.size() == 1) {
            final long id = models.iterator().next();
            for (TLGen_StarGiftAttribute_starGiftAttributeModel m : list.modelAttributes) if (m.document != null && m.document.id == id) single = m.name;
        }
        final String model = GiftMarketHeader.chipLabel(getString(R.string.Gift2ResaleFilterModel), models.size(), single, "Gift2ResaleFilterModels");

        final HashSet<Long> backdrops = selectedBackdrops();
        single = null;
        if (backdrops.size() == 1) {
            final long id = backdrops.iterator().next();
            for (TLGen_StarGiftAttribute_starGiftAttributeBackdrop b : list.backdropAttributes) if (b.backdrop_id == id) single = b.name;
        }
        final String backdrop = GiftMarketHeader.chipLabel(getString(R.string.Gift2ResaleFilterBackdrop), backdrops.size(), single, "Gift2ResaleFilterBackdrops");

        final HashSet<Long> patterns = selectedPatterns();
        single = null;
        if (patterns.size() == 1) {
            final long id = patterns.iterator().next();
            for (TLGen_StarGiftAttribute_starGiftAttributePattern p : list.patternAttributes) if (p.document != null && p.document.id == id) single = p.name;
        }
        final String symbol = GiftMarketHeader.chipLabel(getString(R.string.Gift2ResaleFilterSymbol), patterns.size(), single, "Gift2ResaleFilterSymbols");

        header.setChipLabels(collection, model, backdrop, symbol);
        // across several collections the server doesn't filter by model
        header.setModelChipShown(!list.hasSeveralCollections());
        header.setHasFilters(hasFilters());
    }

    /** "915 of 39.5K listed": the lots found of those listed in the picked collections, all of them when none is picked. */
    private void updateSubtitle() {
        if (simpleActionBar == null) return;
        final int count = list.getTotalCount();
        if (count <= 0) {
            simpleActionBar.setSubtitle(list.loading ? null : getString(R.string.Gift2ResaleNoCount));
            return;
        }
        final ArrayList<Long> ids = list.getCollections();
        long listed = 0;
        for (TL_stars.StarGift gift : StarsController.getInstance(currentAccount).gifts) {
            if (ids.isEmpty() || ids.contains(gift.id)) listed += gift.availability_resale;
        }
        simpleActionBar.setSubtitle(listed > count
            ? formatString(R.string.GiftMarketListedOf, LocaleController.formatNumber(count, ','), LocaleController.formatShortNumber((int) Math.min(listed, Integer.MAX_VALUE), null))
            : formatString(R.string.GiftMarketListed, LocaleController.formatNumber(count, ',')));
    }

    private String getCollectionTitle(long giftId) {
        for (TL_stars.StarGift gift : StarsController.getInstance(currentAccount).gifts) {
            if (gift.id == giftId && !TextUtils.isEmpty(gift.title)) {
                return gift.title;
            }
        }
        return giftId == gift_id ? gift_name : null;
    }

    // the list keeps the values NOT picked, with nothing picked meaning all of them; the sheets work with the picked ones

    private HashSet<Long> selectedModels() {
        final HashSet<Long> out = new HashSet<>();
        if (list.notSelectedModelAttributes.isEmpty()) return out;
        for (TLGen_StarGiftAttribute_starGiftAttributeModel m : list.modelAttributes) {
            if (m.document != null && !list.notSelectedModelAttributes.contains(m.document.id)) out.add(m.document.id);
        }
        return out;
    }

    private HashSet<Long> selectedBackdrops() {
        final HashSet<Long> out = new HashSet<>();
        if (list.notSelectedBackdropAttributes.isEmpty()) return out;
        for (TLGen_StarGiftAttribute_starGiftAttributeBackdrop b : list.backdropAttributes) {
            if (!list.notSelectedBackdropAttributes.contains(b.backdrop_id)) out.add((long) b.backdrop_id);
        }
        return out;
    }

    private HashSet<Long> selectedPatterns() {
        final HashSet<Long> out = new HashSet<>();
        if (list.notSelectedPatternAttributes.isEmpty()) return out;
        for (TLGen_StarGiftAttribute_starGiftAttributePattern p : list.patternAttributes) {
            if (p.document != null && !list.notSelectedPatternAttributes.contains(p.document.id)) out.add(p.document.id);
        }
        return out;
    }

    private void fillSortMenu(ItemOptions options) {
        final ResaleGiftsList.Sorting sorting = list.getSorting();
        final ResaleGiftsList.Sorting[] order = { ResaleGiftsList.Sorting.BY_DATE, ResaleGiftsList.Sorting.BY_PRICE, ResaleGiftsList.Sorting.BY_NUMBER };
        for (final ResaleGiftsList.Sorting s : order) {
            // the price high to low comes only from a link: it is the price's row too
            final boolean checked = sorting == s || s == ResaleGiftsList.Sorting.BY_PRICE && sorting == ResaleGiftsList.Sorting.BY_PRICE_DESC;
            options.addChecked(checked, getString(s.shortResId), () -> {
                list.setSorting(s);
                updateHeader();
            });
        }
        // a single shown source can't be unpicked: nothing to choose then
        final int sources = (list.canFilterTon() ? 1 : 0) + (list.canFilterStars() ? 1 : 0) + (list.canFilterFragment() ? 1 : 0);
        if (sources <= 1) return;
        options.addGap();
        final ActionBarMenuSubItem[] checks = new ActionBarMenuSubItem[4];
        // several sources are often picked at once: a source toggles in place, the menu stays open
        final Runnable updateChecks = () -> {
            options.dontDismiss();
            if (onlyStarsCheckbox != null) onlyStarsCheckbox.setChecked(list.isStarsOnly(), true);
            if (checks[1] != null) checks[1].setChecked(list.starsOnly);
            if (checks[2] != null) checks[2].setChecked(list.tonOnly);
            if (checks[3] != null) checks[3].setChecked(list.fragmentOnly);
        };
        // the sources in this order: For Grams, For Stars, From Fragment, each shown by appConfig; one always stays picked
        if (list.canFilterTon()) {
            options.addChecked(list.tonOnly, getString(R.string.GiftResaleFilterForTon), () -> {
                list.setListingFilters(list.starsOnly, !list.tonOnly, list.fragmentOnly);
                updateChecks.run();
            });
            checks[2] = options.getLast();
        }
        if (list.canFilterStars()) {
            options.addChecked(list.starsOnly, getString(R.string.GiftResaleFilterForStars), () -> {
                list.setListingFilters(!list.starsOnly, list.tonOnly, list.fragmentOnly);
                updateChecks.run();
            });
            checks[1] = options.getLast();
        }
        if (list.canFilterFragment()) {
            options.addChecked(list.fragmentOnly, getString(R.string.GiftResaleFilterFromFragment), () -> {
                list.setListingFilters(list.starsOnly, list.tonOnly, !list.fragmentOnly);
                updateChecks.run();
            });
            checks[3] = options.getLast();
        }
    }

    /** The open sheet's rows again, when the list brings other attributes. */
    private Runnable refillOpenSheet;
    private int attributesSignature;

    private void showSheet(GiftMarketFilterSheet sheet, Runnable refill) {
        attributesSignature = getAttributesSignature();
        final Runnable refillThis = () -> {
            if (sheet.isShowing()) refill.run();
        };
        refillOpenSheet = refillThis;
        final boolean shown = header.showChipSheet(sheet, () -> {
            if (refillOpenSheet == refillThis) refillOpenSheet = null;
        });
        if (!shown && refillOpenSheet == refillThis) refillOpenSheet = null;
    }

    private int getAttributesSignature() {
        int h = list.modelAttributes.size();
        h = h * 31 + list.backdropAttributes.size();
        h = h * 31 + list.patternAttributes.size();
        h = h * 31 + list.modelAttributesCounter.hashCode();
        h = h * 31 + list.backdropAttributesCounter.hashCode();
        h = h * 31 + list.patternAttributesCounter.hashCode();
        return h;
    }

    /** The store's collections that have listings: new ones first, then the newest (gift ids grow with each release). */
    private ArrayList<TL_stars.StarGift> getResaleCollections() {
        final ArrayList<TL_stars.StarGift> out = new ArrayList<>();
        for (TL_stars.StarGift gift : StarsController.getInstance(currentAccount).gifts) {
            if (gift instanceof TL_stars.TL_starGift && (gift.availability_resale > 0 || list.containsCollection(gift.id))) {
                out.add(gift);
            }
        }
        Collections.sort(out, (a, b) -> a.is_new != b.is_new ? (a.is_new ? -1 : 1) : Long.compare(b.id, a.id));
        return out;
    }

    private static double starsToTon(long stars) {
        if (stars <= 0) return GiftMarketFilterSheet.FLOOR_UNKNOWN;
        final double ton = AmountUtils.Amount.fromDecimal(stars, AmountUtils.Currency.STARS).convertTo(AmountUtils.Currency.TON).asDouble();
        return ton > 0 ? ton : GiftMarketFilterSheet.FLOOR_UNKNOWN;
    }

    private ArrayList<GiftMarketFilterSheet.Row> collectionRows() {
        final ArrayList<GiftMarketFilterSheet.Row> rows = new ArrayList<>();
        for (TL_stars.StarGift g : getResaleCollections()) {
            final GiftMarketFilterSheet.Row r = new GiftMarketFilterSheet.Row();
            r.key = g.id;
            r.name = g.title;
            r.gift = g;
            r.document = g.getDocument();
            r.count = (int) g.availability_resale;
            r.floorTon = starsToTon(g.resell_min_stars);
            r.isNew = g.is_new;
            rows.add(r);
        }
        return rows;
    }

    private void openCollectionsSheet() {
        final GiftMarketFilterSheet sheet = new GiftMarketFilterSheet(getContext(), GiftMarketFilterSheet.TYPE_COLLECTIONS, getString(R.string.GiftMarketCollections), getString(R.string.Search), new HashSet<>(list.getCollections()), result -> {
            if (result.equals(new HashSet<>(list.getCollections()))) return;
            pendingAttributeFilter = null;
            pendingLinkFilter = null;
            final ArrayList<TL_stars.StarGift> all = getResaleCollections();
            final ArrayList<Long> ordered = new ArrayList<>();
            for (TL_stars.StarGift g : all) if (result.contains(g.id)) ordered.add(g.id);
            // none picked and every one picked are the same: all collections (one collection alone stays itself)
            if (all.size() > 1 && ordered.size() == all.size()) ordered.clear();
            final int limit = MessagesController.getInstance(currentAccount).config.stargiftsMergedResaleCollectionsLimit.get();
            if (ordered.size() > limit) {
                while (ordered.size() > limit) ordered.remove(ordered.size() - 1);
                BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, formatPluralStringComma("Gift2ResaleCollectionsLimit", limit)).show();
            }
            for (long id : ordered) if (!list.containsCollection(id)) header.bumpCollection(id);
            list.setCollections(ordered);
            updateHeader();
        }, resourceProvider);
        final int limit = MessagesController.getInstance(currentAccount).config.stargiftsMergedResaleCollectionsLimit.get();
        sheet.setMaxSelected(limit, formatPluralStringComma("Gift2ResaleCollectionsLimit", limit));
        sheet.setRows(collectionRows());
        showSheet(sheet, () -> sheet.setRows(collectionRows()));
    }

    private void openModelsSheet() {
        if (list.hasSeveralCollections()) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.GiftMarketModelNeedsSingleCollection)).show();
            return;
        }
        final long giftId = list.getCollections().get(0);
        final GiftMarketFilterSheet sheet = new GiftMarketFilterSheet(getContext(), GiftMarketFilterSheet.TYPE_MODELS, getString(R.string.GiftPreviewModels), getString(R.string.GiftMarketSearchModels), selectedModels(), result -> {
            if (result.equals(selectedModels())) return;
            pendingAttributeFilter = null;
            pendingLinkFilter = null;
            list.notSelectedModelAttributes.clear();
            if (!result.isEmpty()) {
                for (TLGen_StarGiftAttribute_starGiftAttributeModel m : list.modelAttributes) {
                    if (m.document != null && !result.contains(m.document.id)) list.notSelectedModelAttributes.add(m.document.id);
                }
            }
            list.reload();
            updateHeader();
        }, resourceProvider);
        final Runnable fill = () -> {
            final ArrayList<GiftMarketFilterSheet.Row> rows = new ArrayList<>();
            for (TLGen_StarGiftAttribute_starGiftAttributeModel m : list.modelAttributes) {
                if (m.document == null) continue;
                final GiftMarketFilterSheet.Row r = new GiftMarketFilterSheet.Row();
                r.key = m.document.id;
                r.name = m.name;
                r.document = m.document;
                final Integer c = list.modelAttributesCounter.get(m.document.id);
                r.count = c == null ? -1 : c;
                final Integer[] rc = new Integer[1];
                r.rarity = StarGiftSheet.getRarityName(m.rarity, rc);
                r.rarityColor = rc[0];
                rows.add(r);
            }
            sheet.setRows(rows);
        };
        fill.run();
        showSheet(sheet, fill);
    }

    private void openAttributeSheet(int type) {
        final boolean backdrops = type == GiftMarketFilterSheet.TYPE_BACKDROPS;
        final GiftMarketFilterSheet sheet = new GiftMarketFilterSheet(getContext(), type,
            getString(backdrops ? R.string.GiftPreviewBackdrops : R.string.GiftPreviewSymbols), getString(backdrops ? R.string.GiftMarketSearchBackdrops : R.string.GiftMarketSearchSymbols),
            backdrops ? selectedBackdrops() : selectedPatterns(), result -> {
                if (result.equals(backdrops ? selectedBackdrops() : selectedPatterns())) return;
                pendingAttributeFilter = null;
                pendingLinkFilter = null;
                if (backdrops) {
                    list.notSelectedBackdropAttributes.clear();
                    if (!result.isEmpty()) {
                        for (TLGen_StarGiftAttribute_starGiftAttributeBackdrop b : list.backdropAttributes) {
                            if (!result.contains((long) b.backdrop_id)) list.notSelectedBackdropAttributes.add(b.backdrop_id);
                        }
                    }
                } else {
                    list.notSelectedPatternAttributes.clear();
                    if (!result.isEmpty()) {
                        for (TLGen_StarGiftAttribute_starGiftAttributePattern p : list.patternAttributes) {
                            if (p.document != null && !result.contains(p.document.id)) list.notSelectedPatternAttributes.add(p.document.id);
                        }
                    }
                }
                list.reload();
                updateHeader();
            }, resourceProvider);
        final Runnable fill = () -> {
            final ArrayList<GiftMarketFilterSheet.Row> rows = new ArrayList<>();
            if (backdrops) {
                for (TLGen_StarGiftAttribute_starGiftAttributeBackdrop b : list.backdropAttributes) {
                    final GiftMarketFilterSheet.Row r = new GiftMarketFilterSheet.Row();
                    r.key = b.backdrop_id;
                    r.name = b.name;
                    r.backdrop = b;
                    final Integer c = list.backdropAttributesCounter.get(b.backdrop_id);
                    r.count = c == null ? -1 : c;
                    rows.add(r);
                }
            } else {
                for (TLGen_StarGiftAttribute_starGiftAttributePattern p : list.patternAttributes) {
                    if (p.document == null) continue;
                    final GiftMarketFilterSheet.Row r = new GiftMarketFilterSheet.Row();
                    r.key = p.document.id;
                    r.name = p.name;
                    r.document = p.document;
                    final Integer c = list.patternAttributesCounter.get(p.document.id);
                    r.count = c == null ? -1 : c;
                    rows.add(r);
                }
            }
            sheet.setRows(rows);
        };
        fill.run();
        showSheet(sheet, fill);
    }

    /** The search island's top at rest: under the header's buttons. */
    private int getIslandRestTop() {
        return BaseFragmentSimpleGlass.getPillGlassTop(insetTop);
    }

    /** How far the island goes: from under the header's buttons to where their top is, the header gone. */
    private int getCollapseRange() {
        return getIslandRestTop() - insetTop - (ActionBar.getCurrentActionBarHeight() - dp(46)) / 2;
    }

    /** The header follows the list's top: it goes up with the first row, the action bar fading, and stays docked. */
    private void updateCollapse() {
        if (listView == null || header == null) return;
        final int range = getCollapseRange();
        final RecyclerView.LayoutManager lm = listView.getLayoutManager();
        final View first = lm == null ? null : lm.findViewByPosition(0);
        float c;
        if (listView.adapter.getItemCount() == 0) {
            c = 0;
        } else if (first == null) {
            c = listView.getChildCount() > 0 ? range : 0;
        } else {
            c = listView.getPaddingTop() - first.getTop();
        }
        c = Math.max(0, Math.min(range, c));
        collapse = c;
        simpleActionBar.setTranslationY(-c);
        final float a = 1f - Math.min(1f, c / (range * .7f));
        simpleActionBar.setAlpha(a);
        simpleActionBar.setVisibility(a <= 0 ? View.INVISIBLE : View.VISIBLE);

        final int shadow = header.shadowPadding;
        final int islandTop = Math.round(getIslandRestTop() - c);
        header.island.setTranslationY(islandTop - shadow);
        final int islandBottom = islandTop + dp(ISLAND_HEIGHT_DP);
        header.suggestPanel.setTranslationY(islandBottom + dp(BaseFragmentSimpleGlass.PILLS_GAP_DP) - shadow);
        // the top fade reaches the island's bottom, and the suggestions' while they are shown
        final int fade = islandBottom + header.getSuggestExtent(dp(BaseFragmentSimpleGlass.PILLS_GAP_DP));
        final ViewGroup.LayoutParams lp = listTopOverlay.getLayoutParams();
        if (lp.height != fade) {
            lp.height = fade;
            listTopOverlay.setBottom(listTopOverlay.getTop() + fade);
            listTopOverlay.requestLayout();
        }
    }

    /** A scroll stopped between the header's states finishes into the nearer one. */
    private void snapCollapse() {
        if (listView == null) return;
        final int range = getCollapseRange();
        if (collapse <= 0 || collapse >= range) return;
        final int dy = collapse > range / 2f ? Math.round(range - collapse) : -Math.round(collapse);
        if (dy != 0) listView.smoothScrollBy(0, dy, 200, CubicBezierInterpolator.EASE_OUT_QUINT);
    }

    /** The list fills the screen under the glass header and the search island, beyond its edges for the glass near them. */
    private void updateInsets() {
        if (listView == null) return;
        final int islandBottom = getIslandRestTop() + dp(ISLAND_HEIGHT_DP);

        final int marginTop = -BaseFragmentSimpleGlass.getOverscan(insetTop);
        final int marginBottom = -BaseFragmentSimpleGlass.getOverscan(insetBottom);
        AndroidUtilities.setViewLayoutMargins(listView, dp(LIST_SIDE_DP), marginTop, dp(LIST_SIDE_DP), marginBottom);
        listView.setPadding(0, islandBottom + dp(GRID_TOP_DP - GiftSheet.CardBackground.PADDING_VERTICAL_DP) - marginTop, 0, insetBottom + dp(BOTTOM_PILL_HEIGHT_DP + 16) - marginBottom);

        // centred between the search island and the bottom pill
        final boolean pill = onlyStarsContainer != null && onlyStarsContainer.getVisibility() == View.VISIBLE;
        AndroidUtilities.setViewLayoutMargins(emptyView, 0, islandBottom, 0, insetBottom + (pill ? dp(BOTTOM_PILL_HEIGHT_DP + 8) : 0));
        AndroidUtilities.setViewLayoutMargins(onlyStarsContainer, 0, 0, 0, insetBottom);

        updateCollapse();
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        // in a sheet the insets come empty: the header occupies the status bar itself, the sheet goes under the navigation bar
        insetTop = simpleActionBar != null && simpleActionBar.getOccupyStatusBar() ? Math.max(top, AndroidUtilities.statusBarHeight) : top;
        insetBottom = Math.max(bottom, AndroidUtilities.navigationBarHeight);
        updateInsets();
    }

    /**
     * An attribute picked in a gift's sheet, waiting for the attributes of its collection ({@link #pendingAttributeGiftId})
     * to come with the list's first page. Any filter the user changes meanwhile drops it.
     */
    private TLGen_StarGiftAttribute pendingAttributeFilter;
    private long pendingAttributeGiftId;

    /** One tap from a gift's sheet: its collection and that one attribute, every other filter and the query off. */
    private void filterByAttribute(TL_stars.TL_starGiftUnique gift, TLGen_StarGiftAttribute attribute) {
        if (gift == null || attribute == null) return;
        if (header != null) {
            header.bumpCollection(gift.gift_id);
            header.setQuery("");
        }
        list.notSelectedModelAttributes.clear();
        list.notSelectedBackdropAttributes.clear();
        list.notSelectedPatternAttributes.clear();
        list.setQuery(null);
        pendingAttributeFilter = null;
        pendingLinkFilter = null;
        if (list.hasSeveralCollections() || !list.containsCollection(gift.gift_id)) {
            // the collection's attributes come with its first page: the filter waits for them
            pendingAttributeFilter = attribute;
            pendingAttributeGiftId = gift.gift_id;
            final ArrayList<Long> ids = new ArrayList<>();
            ids.add(gift.gift_id);
            list.setCollections(ids);
        } else if (hasAttributesOfKind(attribute)) {
            if (!applyOnlyAttribute(attribute)) list.reload();
        } else {
            pendingAttributeFilter = attribute;
            pendingAttributeGiftId = gift.gift_id;
            list.reload();
        }
        updateHeader();
    }

    /** Whether the list has the attributes of this attribute's kind: they come with its first page. */
    private boolean hasAttributesOfKind(TLGen_StarGiftAttribute attribute) {
        if (attribute instanceof TLGen_StarGiftAttribute_starGiftAttributeModel) return !list.modelAttributes.isEmpty();
        if (attribute instanceof TLGen_StarGiftAttribute_starGiftAttributeBackdrop) return !list.backdropAttributes.isEmpty();
        if (attribute instanceof TLGen_StarGiftAttribute_starGiftAttributePattern) return !list.patternAttributes.isEmpty();
        return false;
    }

    /**
     * Picks this attribute alone among its kind and reloads the list; false, with nothing changed, when the list's
     * attributes of that kind don't have it.
     */
    private boolean applyOnlyAttribute(TLGen_StarGiftAttribute attribute) {
        if (attribute instanceof TLGen_StarGiftAttribute_starGiftAttributeModel) {
            final TLRPC.Document picked = ((TLGen_StarGiftAttribute_starGiftAttributeModel) attribute).document;
            boolean found = false;
            if (picked != null) for (TLGen_StarGiftAttribute_starGiftAttributeModel m : list.modelAttributes) found |= m.document != null && m.document.id == picked.id;
            if (!found) return false;
            for (TLGen_StarGiftAttribute_starGiftAttributeModel m : list.modelAttributes) {
                if (m.document != null && m.document.id != picked.id) list.notSelectedModelAttributes.add(m.document.id);
            }
        } else if (attribute instanceof TLGen_StarGiftAttribute_starGiftAttributeBackdrop) {
            final int picked = ((TLGen_StarGiftAttribute_starGiftAttributeBackdrop) attribute).backdrop_id;
            boolean found = false;
            for (TLGen_StarGiftAttribute_starGiftAttributeBackdrop b : list.backdropAttributes) found |= b.backdrop_id == picked;
            if (!found) return false;
            for (TLGen_StarGiftAttribute_starGiftAttributeBackdrop b : list.backdropAttributes) {
                if (b.backdrop_id != picked) list.notSelectedBackdropAttributes.add(b.backdrop_id);
            }
        } else if (attribute instanceof TLGen_StarGiftAttribute_starGiftAttributePattern) {
            final TLRPC.Document picked = ((TLGen_StarGiftAttribute_starGiftAttributePattern) attribute).document;
            boolean found = false;
            if (picked != null) for (TLGen_StarGiftAttribute_starGiftAttributePattern p : list.patternAttributes) found |= p.document != null && p.document.id == picked.id;
            if (!found) return false;
            for (TLGen_StarGiftAttribute_starGiftAttributePattern p : list.patternAttributes) {
                if (p.document != null && p.document.id != picked.id) list.notSelectedPatternAttributes.add(p.document.id);
            }
        } else {
            return false;
        }
        list.reload();
        return true;
    }

    /** The attribute names of a tg://gifts link, waiting for the attributes to come with the list's first page. */
    private static class LinkFilter {
        final HashSet<String> models, backdrops, symbols;

        LinkFilter(HashSet<String> models, HashSet<String> backdrops, HashSet<String> symbols) {
            this.models = models;
            this.backdrops = backdrops;
            this.symbols = symbols;
        }
    }
    private LinkFilter pendingLinkFilter;
    /** A link opened before the gifts catalog is known, see {@link #applyLink}. */
    private Uri pendingLink;

    /** A link writes names with "_" for spaces, in any case. */
    private static String linkName(String name) {
        return name.replace('_', ' ').trim().toLowerCase(Locale.ROOT);
    }

    private static HashSet<String> linkNames(@Nullable String param) {
        final HashSet<String> out = new HashSet<>();
        if (TextUtils.isEmpty(param)) return out;
        for (String part : param.split(",")) {
            final String name = linkName(part);
            if (!name.isEmpty()) out.add(name);
        }
        return out;
    }

    /**
     * The filters of a tg://gifts link: collection, sort and currency at once, models / backdrops / symbols by name once
     * the list's first page brings the attributes. Names the market doesn't have are skipped.
     */
    public ResaleGiftsFragment applyLink(Uri link) {
        final HashSet<String> collections = linkNames(link.getQueryParameter("collection"));
        if (!collections.isEmpty() && StarsController.getInstance(currentAccount).gifts.isEmpty()) {
            // the collections are named by the gifts catalog: the link waits for it, the market is open meanwhile
            pendingLink = link;
            return this;
        }
        list.holdReload = true;
        if (!collections.isEmpty()) {
            final ArrayList<Long> ids = new ArrayList<>();
            for (TL_stars.StarGift g : getResaleCollections()) {
                if (g.title != null && collections.contains(linkName(g.title))) ids.add(g.id);
            }
            final int limit = MessagesController.getInstance(currentAccount).config.stargiftsMergedResaleCollectionsLimit.get();
            while (ids.size() > limit) ids.remove(ids.size() - 1);
            if (!ids.isEmpty()) list.setCollections(ids);
        }
        final String sort = link.getQueryParameter("sort");
        if ("date".equals(sort)) list.setSorting(ResaleGiftsList.Sorting.BY_DATE);
        else if ("price_asc".equals(sort)) list.setSorting(ResaleGiftsList.Sorting.BY_PRICE);
        else if ("price_desc".equals(sort)) list.setSorting(ResaleGiftsList.Sorting.BY_PRICE_DESC);
        else if ("number".equals(sort)) list.setSorting(ResaleGiftsList.Sorting.BY_NUMBER);
        final String currency = link.getQueryParameter("currency");
        if ("stars".equals(currency)) list.setListingFilters(true, false, false);
        else if ("all".equals(currency)) list.setListingFilters(true, true, true);
        final LinkFilter filter = new LinkFilter(linkNames(link.getQueryParameter("model")), linkNames(link.getQueryParameter("backdrop")), linkNames(link.getQueryParameter("symbol")));
        if (!filter.models.isEmpty() || !filter.backdrops.isEmpty() || !filter.symbols.isEmpty()) pendingLinkFilter = filter;
        list.holdReload = false;
        if (list.reloadHeld) list.reload();
        return this;
    }

    /** Leaves picked only the attributes named; false, with nothing changed, when none of them is there. */
    private static <A, K> boolean pickByName(ArrayList<A> all, HashSet<String> names, Utilities.CallbackReturn<A, String> name, Utilities.CallbackReturn<A, K> key, HashSet<K> notSelected) {
        if (names.isEmpty()) return false;
        final ArrayList<K> rest = new ArrayList<>();
        boolean found = false;
        for (A a : all) {
            final K k = key.run(a);
            if (k == null) continue;
            final String n = name.run(a);
            if (n != null && names.contains(linkName(n))) found = true;
            else rest.add(k);
        }
        if (!found) return false;
        notSelected.clear();
        notSelected.addAll(rest);
        return true;
    }

    private boolean applyPendingLinkFilter() {
        final LinkFilter f = pendingLinkFilter;
        if (f == null || list.loading || list.modelAttributes.isEmpty() && list.backdropAttributes.isEmpty() && list.patternAttributes.isEmpty()) return false;
        pendingLinkFilter = null;
        boolean changed = false;
        // across several collections the server doesn't filter by model
        if (!list.hasSeveralCollections()) {
            changed |= pickByName(list.modelAttributes, f.models, m -> m.name, m -> m.document == null ? null : m.document.id, list.notSelectedModelAttributes);
        }
        changed |= pickByName(list.backdropAttributes, f.backdrops, b -> b.name, b -> b.backdrop_id, list.notSelectedBackdropAttributes);
        changed |= pickByName(list.patternAttributes, f.symbols, p -> p.name, p -> p.document == null ? null : p.document.id, list.notSelectedPatternAttributes);
        if (changed) list.reload();
        return changed;
    }

    private boolean destroyed;

    private boolean lotsShown;

    private void updateList(boolean first) {
        if (destroyed) return;
        if (applyPendingLinkFilter()) {
            updateHeader();
            return;
        }
        if (pendingAttributeFilter != null && !list.loading) {
            final TLGen_StarGiftAttribute attribute = pendingAttributeFilter;
            pendingAttributeFilter = null;
            final boolean sameCollection = !list.hasSeveralCollections() && list.containsCollection(pendingAttributeGiftId);
            if (sameCollection && applyOnlyAttribute(attribute)) {
                updateHeader();
                return;
            }
        }
        if (listView != null && listView.adapter != null) {
            // the first lots may come after empty pages: they go in above the placeholders the list stands on
            final boolean firstLots = !lotsShown && !list.gifts.isEmpty();
            lotsShown = !list.gifts.isEmpty();
            listView.adapter.update(true);
            if (first || firstLots) {
                listView.scrollToPosition(0);
            }
        }
        updateHeader();
        if (refillOpenSheet != null) {
            final int signature = getAttributesSignature();
            if (signature != attributesSignature) {
                attributesSignature = signature;
                refillOpenSheet.run();
            }
        }
        if (listView != null && isLoadingVisible()) {
            list.load();
        }
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        for (TL_stars.TL_starGiftUnique gift : list.gifts) {
            items.add(GiftSheet.GiftCell.Factory.asStarGift(0, gift, false, false, false, true, false));
        }
        if (list.loading || !list.endReached) {
            items.add(UItem.asFlicker(-1, FlickerLoadingView.STAR_GIFT).setSpanCount(1));
            items.add(UItem.asFlicker(-2, FlickerLoadingView.STAR_GIFT).setSpanCount(1));
            items.add(UItem.asFlicker(-3, FlickerLoadingView.STAR_GIFT).setSpanCount(1));

            if (list.gifts.isEmpty()) {
                items.add(UItem.asFlicker(-4, FlickerLoadingView.STAR_GIFT).setSpanCount(1));
                items.add(UItem.asFlicker(-5, FlickerLoadingView.STAR_GIFT).setSpanCount(1));
                items.add(UItem.asFlicker(-6, FlickerLoadingView.STAR_GIFT).setSpanCount(1));

                items.add(UItem.asFlicker(-7, FlickerLoadingView.STAR_GIFT).setSpanCount(1));
                items.add(UItem.asFlicker(-8, FlickerLoadingView.STAR_GIFT).setSpanCount(1));
                items.add(UItem.asFlicker(-9, FlickerLoadingView.STAR_GIFT).setSpanCount(1));

                items.add(UItem.asFlicker(-10, FlickerLoadingView.STAR_GIFT).setSpanCount(1));
                items.add(UItem.asFlicker(-11, FlickerLoadingView.STAR_GIFT).setSpanCount(1));
                items.add(UItem.asFlicker(-12, FlickerLoadingView.STAR_GIFT).setSpanCount(1));

                items.add(UItem.asFlicker(-13, FlickerLoadingView.STAR_GIFT).setSpanCount(1));
                items.add(UItem.asFlicker(-14, FlickerLoadingView.STAR_GIFT).setSpanCount(1));
                items.add(UItem.asFlicker(-15, FlickerLoadingView.STAR_GIFT).setSpanCount(1));
            }
        } else if (list.getUnlistedCount() > 0 && !list.gifts.isEmpty()) {
            if (unlistedFooterView == null) {
                unlistedFooterView = new LinkSpanDrawable.LinksTextView(getContext());
                ThemeBind.textColor(unlistedFooterView, Theme.key_windowBackgroundWhiteGrayText3, resourceProvider);
                ThemeBind.linkTextColor(unlistedFooterView, Theme.key_chat_messageLinkIn, resourceProvider);
                unlistedFooterView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                unlistedFooterView.setGravity(Gravity.CENTER);
                unlistedFooterView.setPadding(dp(48), dp(20), dp(48), dp(20));
            }
            unlistedFooterView.setText(unlistedText(false));
            items.add(UItem.asCustom(-16, unlistedFooterView));
        }
        if (emptyView != null) {
            emptyView.setUnlisted(list.getUnlistedCount() > 0 ? unlistedText(true) : null);
        }
        updateEmptyView(items.isEmpty() && !list.loading);
    }

    private LinkSpanDrawable.LinksTextView unlistedFooterView;

    /** "5 more such gifts exist, but they're not for sale. View Anyway >": after the lots, or alone without them. */
    private CharSequence unlistedText(boolean noLots) {
        final int count = list.getUnlistedCount();
        return TextUtils.concat(
            formatPluralStringComma(noLots ? "GiftUnlistedOnly" : "GiftUnlistedMore", count),
            " ",
            AndroidUtilities.replaceArrows(AndroidUtilities.makeClickable(getString(R.string.GiftUnlistedViewAnyway), this::openUnlisted), true)
        );
    }

    private void openUnlisted() {
        if (getContext() == null) return;
        if (header != null) header.recordSearch(header.getQuery());
        new UnlistedGiftsSheet(getContext(), currentAccount, dialogId, list, resourceProvider).show();
    }

    private void updateEmptyView(boolean visible) {
        // the list fills its items once before the empty view is created
        if (emptyView == null) return;
        if (emptyViewVisible == visible) return;
        emptyViewVisible = visible;
        emptyView.setVisibility(View.VISIBLE);
        emptyView.animate()
            .alpha(visible ? 1.0f : 0.0f)
            .scaleX(visible ? 1.0f : 0.95f)
            .scaleY(visible ? 1.0f : 0.95f)
            .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
            .setDuration(320)
            .setListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    // by the current state: a hiding that the next showing cancels ends here too
                    if (!emptyViewVisible) {
                        emptyView.setVisibility(View.GONE);
                    }
                }
            })
            .start();
    }

    /**
     * The end of the loaded lots is on the screen. By the laid out positions, not by the placeholder views among the
     * children: after an update the old placeholders stay children until the next layout and while they animate off the
     * screen, so every page that came would ask for the next one at once until the animation ends.
     */
    private boolean isLoadingVisible() {
        if (list.loading || list.endReached || !(listView.getLayoutManager() instanceof LinearLayoutManager)) return false;
        final int last = ((LinearLayoutManager) listView.getLayoutManager()).findLastVisibleItemPosition();
        return last != RecyclerView.NO_POSITION && last >= list.gifts.size() - 1;
    }


    private void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.object instanceof TL_stars.TL_starGiftUnique) {
            final TL_stars.TL_starGiftUnique gift = (TL_stars.TL_starGiftUnique) item.object;

            final StarGiftSheet sheet = new StarGiftSheet(getContext(), currentAccount, dialogId, resourceProvider);
            sheet.setMarketHeader(true);
            sheet.setSendAsGift(standalone);
            sheet.setMarketAttributeFilter(this::filterByAttribute);
            if (header != null) header.recordSearch(header.getQuery());
            sheet.set(gift.slug, gift, list);
            sheet.setOnBoughtGift((boughtGift, dialogId, fragmentsImmediately) -> {
                if (dialogId == UserConfig.getInstance(currentAccount).getClientUserId()) {
                    // with the total count, for the "N listings" subtitle; it updates the list itself
                    list.removeGift(boughtGift);
                    BulletinFactory.of(this)
                        .createSimpleBulletin(boughtGift.getDocument(), getString(R.string.BoughtResoldGiftTitle), formatString(R.string.BoughtResoldGiftText, boughtGift.title + " #" + LocaleController.formatNumber(boughtGift.num, ',')))
                        .hideAfterBottomSheet(false)
                        .show();
                    fireworksOverlay.start(true);
                } else {
                    Bundle args = new Bundle();
                    if (dialogId >= 0) {
                        args.putLong("user_id", dialogId);
                    } else {
                        args.putLong("chat_id", -dialogId);
                    }
                    ChatActivity chatActivity = new ChatActivity(args) {
                        private boolean shownToast = false;
                        @Override
                        public void onBecomeFullyVisible() {
                            super.onBecomeFullyVisible();
                            if (!shownToast) {
                                shownToast = true;

                                BulletinFactory.of(this)
                                    .createSimpleBulletin(boughtGift.getDocument(), getString(R.string.BoughtResoldGiftToTitle), formatString(R.string.BoughtResoldGiftToText, DialogObject.getShortName(currentAccount, dialogId)))
                                    .hideAfterBottomSheet(false)
                                    .show();
                                if (super.fireworksOverlay != null) {
                                    super.fireworksOverlay.start(true);
                                }
                            }
                        }
                    };
                    if (parentLayout != null && parentLayout.isSheet()) {
                        if (parentDialog instanceof BottomSheet && fragmentsImmediately) {
                            ((BottomSheet) parentDialog).skipDismissAnimation();
                        }
                        finishFragment();
                        BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                        if (lastFragment != null) {
                            lastFragment.presentFragment(chatActivity, false, fragmentsImmediately);
                        }
                    } else {
                        presentFragment(chatActivity, true, fragmentsImmediately);
                    }

                    if (closeParentSheet != null) {
                        closeParentSheet.run(fragmentsImmediately);
                    }
                }
            });
            showDialog(sheet);
        }
    }

    private boolean onItemLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    /** The lists that are alive, for {@link #onLotSynced}: held weakly, a list goes with its screen. UI thread only. */
    private static final ArrayList<WeakReference<ResaleGiftsList>> liveLists = new ArrayList<>();

    /**
     * The server shows the new state of an on-chain lot that was unlisted or repriced (OnchainGiftSale.syncGiftState).
     * An open catalog still holds the old object: its cell keeps the old price, and a second Unlist of a lot that is
     * gone fails. A gift that is no longer a lot leaves the list, a lot is replaced with the fresh gift in place.
     * UI thread only.
     */
    public static void onLotSynced(int account, TL_stars.TL_starGiftUnique fresh) {
        if (fresh == null || TextUtils.isEmpty(fresh.slug)) return;
        final boolean lot = OnchainGiftSale.isOnchainLot(fresh);
        // over a copy: a list's listener is called from here, and a new list registers itself
        for (final WeakReference<ResaleGiftsList> ref : new ArrayList<>(liveLists)) {
            final ResaleGiftsList list = ref.get();
            if (list == null) {
                liveLists.remove(ref);
                continue;
            }
            // an empty set of collections is all of them
            if (list.account != account || !list.getCollections().isEmpty() && !list.containsCollection(fresh.gift_id)) continue;
            for (int i = 0; i < list.gifts.size(); i++) {
                final TL_stars.TL_starGiftUnique gift = list.gifts.get(i);
                if (!fresh.slug.equals(gift.slug)) continue;
                // only an on-chain lot is synced: a listing made off-chain is not touched
                if (!OnchainGiftSale.isOnchainLot(gift)) break;
                if (!lot) {
                    list.removeGift(gift);
                } else {
                    list.gifts.set(i, fresh);
                    if (list.onUpdate != null) list.onUpdate.run(false);
                }
                break;
            }
        }
    }

    public static class ResaleGiftsList implements StarsController.IGiftsList {
        private final int account;
        /**
         * The collections searched, the one the catalog opened with first; empty for all of them. Several, all, or a
         * text query go through getResaleStarGiftsMerged: no Fragment source there, no model filter across collections.
         */
        private final ArrayList<Long> giftIds = new ArrayList<>();
        private String query;
        private final Utilities.Callback<Boolean> onUpdate;

        public final ArrayList<TL_stars.TL_starGiftUnique> gifts = new ArrayList<>();
        private int totalCount;
        /** Gifts under the same filters that are not on the market; the server sends it with the last page only. */
        private int unlistedCount;

        public final ArrayList<TLGen_StarGiftAttribute_starGiftAttributeModel> modelAttributes = new ArrayList<>();
        public final ArrayList<TLGen_StarGiftAttribute_starGiftAttributeBackdrop> backdropAttributes = new ArrayList<>();
        public final ArrayList<TLGen_StarGiftAttribute_starGiftAttributePattern> patternAttributes = new ArrayList<>();
        private long attributes_hash;
        private static final int EMPTY_RUN_PAGE = 60;

        /**
         * The attributes of all the collections at once, with their hash: the market opened again sends the hash and gets
         * no list. Kept in memory and in the database (star_gift_attributes, the row 0).
         */
        private static class AllAttributes {
            long hash;
            final ArrayList<TLGen_StarGiftAttribute_starGiftAttributeModel> models = new ArrayList<>();
            final ArrayList<TLGen_StarGiftAttribute_starGiftAttributeBackdrop> backdrops = new ArrayList<>();
            final ArrayList<TLGen_StarGiftAttribute_starGiftAttributePattern> patterns = new ArrayList<>();
        }
        private static final AllAttributes[] allAttributes = new AllAttributes[UserConfig.MAX_ACCOUNT_COUNT];
        /** The database has been asked for them: before that the market's first request waits for its answer. */
        private static final boolean[] allAttributesRead = new boolean[UserConfig.MAX_ACCOUNT_COUNT];

        private void restoreAllAttributes() {
            final AllAttributes all = allAttributes[account];
            if (all == null || !giftIds.isEmpty() || attributes_hash != 0) return;
            if (!modelAttributes.isEmpty() || !backdropAttributes.isEmpty() || !patternAttributes.isEmpty()) return;
            modelAttributes.addAll(all.models);
            backdropAttributes.addAll(all.backdrops);
            patternAttributes.addAll(all.patterns);
            attributes_hash = all.hash;
        }

        private void saveAllAttributes() {
            if (!giftIds.isEmpty() || attributes_hash == 0) return;
            final AllAttributes all = new AllAttributes();
            all.hash = attributes_hash;
            all.models.addAll(modelAttributes);
            all.backdrops.addAll(backdropAttributes);
            all.patterns.addAll(patternAttributes);
            allAttributes[account] = all;
            allAttributesRead[account] = true;

            final ArrayList<TLGen_StarGiftAttribute> attributes = new ArrayList<>();
            attributes.addAll(all.models);
            attributes.addAll(all.backdrops);
            attributes.addAll(all.patterns);
            final MessagesStorage storage = MessagesStorage.getInstance(account);
            storage.getStorageQueue().postRunnable(() -> {
                SQLitePreparedStatement state = null;
                NativeByteBuffer data = null;
                try {
                    int size = 8;
                    for (TLGen_StarGiftAttribute a : attributes) size += a.getObjectSize();
                    data = new NativeByteBuffer(size);
                    Vector.serialize(data, attributes);
                    state = storage.getDatabase().executeFast("REPLACE INTO star_gift_attributes VALUES(0, ?, ?)");
                    state.bindByteBuffer(1, data);
                    state.bindLong(2, all.hash);
                    state.step();
                } catch (Exception e) {
                    FileLog.e(e);
                } finally {
                    if (state != null) state.dispose();
                    if (data != null) data.reuse();
                }
            });
        }

        private void readAllAttributes(Runnable whenDone) {
            final int account = this.account;
            final MessagesStorage storage = MessagesStorage.getInstance(account);
            storage.getStorageQueue().postRunnable(() -> {
                AllAttributes read = null;
                SQLiteCursor cursor = null;
                try {
                    cursor = storage.getDatabase().queryFinalized("SELECT data, hash FROM star_gift_attributes WHERE id = 0");
                    if (cursor.next()) {
                        final NativeByteBuffer data = cursor.byteBufferValue(0);
                        if (data != null) {
                            final ArrayList<TLGen_StarGiftAttribute> attributes = Vector.deserialize(data, TLGen_StarGiftAttribute::TLdeserialize, false);
                            data.reuse();
                            final AllAttributes all = new AllAttributes();
                            all.hash = cursor.longValue(1);
                            all.models.addAll(findAttributes(attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class));
                            all.backdrops.addAll(findAttributes(attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class));
                            all.patterns.addAll(findAttributes(attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class));
                            if (all.hash != 0 && !attributes.isEmpty()) read = all;
                        }
                    }
                } catch (Exception e) {
                    FileLog.e(e);
                } finally {
                    if (cursor != null) cursor.dispose();
                }
                final AllAttributes result = read;
                AndroidUtilities.runOnUIThread(() -> {
                    if (!allAttributesRead[account]) {
                        allAttributesRead[account] = true;
                        allAttributes[account] = result;
                    }
                    whenDone.run();
                });
            });
        }

        public final HashSet<Long> notSelectedModelAttributes       = new HashSet<>();
        public final HashSet<Integer> notSelectedBackdropAttributes = new HashSet<>();
        public final HashSet<Long> notSelectedPatternAttributes     = new HashSet<>();

        public final HashMap<Long, Integer> modelAttributesCounter = new HashMap<>();
        public final HashMap<Integer, Integer> backdropAttributesCounter = new HashMap<>();
        public final HashMap<Long, Integer> patternAttributesCounter = new HashMap<>();

        public enum Sorting {
            BY_PRICE (R.string.ResellGiftFilterSortPriceShort,  R.string.ResellGiftFilterSortPrice),
            /** only getResaleStarGiftsMerged has sort_desc: a list sorted so is always asked with it */
            BY_PRICE_DESC(R.string.ResellGiftFilterSortPriceShort, R.string.ResellGiftFilterSortPrice),
            BY_DATE  (R.string.ResellGiftFilterSortDateShort,   R.string.ResellGiftFilterSortDate),
            BY_NUMBER(R.string.ResellGiftFilterSortNumberShort, R.string.ResellGiftFilterSortNumber);

            public int shortResId;
            public int buttonStringResId;

            Sorting(int shortResId, int buttonStringResId) {
                this.shortResId = shortResId;
                this.buttonStringResId = buttonStringResId;
            }
        }
        private Sorting sorting = Sorting.BY_PRICE;

        public Sorting getSorting() {
            return sorting;
        }
        public void setSorting(Sorting newSorting) {
            if (sorting != newSorting) {
                sorting = newSorting;
                keepSourceForMerged();
                reload();
            }
        }

        @Override
        public void notifyUpdate() {

        }

        /** A lot that was bought (an on-chain purchase that went through): out of the loaded list, by its slug. */
        public void removeGift(TL_stars.TL_starGiftUnique gift) {
            if (gift == null) return;
            for (int i = 0; i < gifts.size(); i++) {
                final TL_stars.TL_starGiftUnique g = gifts.get(i);
                if (g == gift || g.slug != null && g.slug.equals(gift.slug)) {
                    gifts.remove(i);
                    if (totalCount > 0) totalCount--;
                    if (onUpdate != null) onUpdate.run(false);
                    return;
                }
            }
        }

        private String last_offset;

        public ResaleGiftsList(int account, long gift_id, Utilities.Callback<Boolean> onUpdate) {
            this.account = account;
            this.giftIds.add(gift_id);
            this.onUpdate = onUpdate;
            clearListingFilters();
            // for onLotSynced; the lists that are gone leave on the way
            for (int i = liveLists.size() - 1; i >= 0; --i) {
                if (liveLists.get(i).get() == null) liveLists.remove(i);
            }
            liveLists.add(new WeakReference<>(this));
        }

        @Override
        public int findGiftToUpgrade(int from) {
            return -1;
        }

        public boolean containsCollection(long giftId) {
            return giftIds.contains(giftId);
        }

        public ArrayList<Long> getCollections() {
            return giftIds;
        }

        /** Several collections at once, or all of them (none picked): no model filter, the attributes come without rarity. */
        public boolean hasSeveralCollections() {
            return giftIds.size() != 1;
        }

        /** Asked with getResaleStarGiftsMerged: several collections, all of them, a text query or the price high to low. */
        public boolean isMerged() {
            return hasSeveralCollections() || !TextUtils.isEmpty(query) || sorting == Sorting.BY_PRICE_DESC;
        }

        public String getQuery() {
            return query;
        }

        /**
         * The collections to search, empty for all of them: the attributes and their filters belong to the old set, so
         * they are dropped, and the list is reloaded.
         */
        public void setCollections(ArrayList<Long> ids) {
            if (ids == null || ids.equals(giftIds)) return;
            giftIds.clear();
            giftIds.addAll(ids);
            modelAttributes.clear();
            backdropAttributes.clear();
            patternAttributes.clear();
            notSelectedModelAttributes.clear();
            notSelectedBackdropAttributes.clear();
            notSelectedPatternAttributes.clear();
            attributes_hash = 0;
            keepSourceForMerged();
            reload();
        }

        /** Searches the collections' and the attributes' names; empty or null for no query. */
        public void setQuery(String query) {
            query = query == null ? null : query.trim();
            if (TextUtils.isEmpty(query)) query = null;
            if (TextUtils.equals(this.query, query)) return;
            this.query = query;
            keepSourceForMerged();
            reload();
        }

        /** The merged search has no Fragment source: with it alone picked, Stars and TON are asked instead. */
        private void keepSourceForMerged() {
            if (isMerged() && !(starsOnly && canFilterStars()) && !(tonOnly && canFilterTon())) {
                starsOnly = canFilterStars();
                tonOnly = canFilterTon();
            }
        }

        @Override
        public void set(int index, Object obj) {

        }

        /**
         * The picked listing sources ("For Stars", "For TON", "From Fragment"): the server returns their union. Stars and
         * TON are picked when the catalog opens by appConfig (stargifts_stars_resale / stargifts_ton_resale "default"),
         * From Fragment whenever it is on. At least one shown source stays picked.
         */
        private boolean starsOnly;
        private boolean tonOnly;
        private boolean fragmentOnly;

        public void setListingFilters(boolean starsOnly, boolean tonOnly, boolean fragmentOnly) {
            starsOnly = starsOnly && canFilterStars();
            tonOnly = tonOnly && canFilterTon();
            if (!starsOnly && !tonOnly && !(fragmentOnly && canFilterFragment())) return;
            // From Fragment isn't offered in the merged search: the user's choice stays for when it is again
            if (!canFilterFragment()) fragmentOnly = this.fragmentOnly;
            if (this.starsOnly == starsOnly && this.tonOnly == tonOnly && this.fragmentOnly == fragmentOnly) return;
            this.starsOnly = starsOnly;
            this.tonOnly = tonOnly;
            this.fragmentOnly = fragmentOnly;
            reload();
        }

        /** Back to the sources picked when the catalog opens, without reloading. */
        public void clearListingFilters() {
            final AppGlobalConfig config = MessagesController.getInstance(account).config;
            starsOnly = AppGlobalConfig.RESALE_FILTER_DEFAULT.equals(AppGlobalConfig.resaleFilterMode(config.stargiftsStarsResale));
            tonOnly = AppGlobalConfig.RESALE_FILTER_DEFAULT.equals(AppGlobalConfig.resaleFilterMode(config.stargiftsTonResale)) && canFilterTon();
            fragmentOnly = canFilterFragment();
            if (!starsOnly && !tonOnly && !fragmentOnly) {
                // nothing picked by default: the shown sources, so that the catalog isn't empty
                starsOnly = canFilterStars();
                tonOnly = canFilterTon();
            }
        }

        /** All the shown sources, those not picked when the catalog opens too, without reloading. */
        public void pickAllListingFilters() {
            starsOnly = canFilterStars();
            tonOnly = canFilterTon();
            // asked only where it is offered, see canFilterFragment()
            fragmentOnly = true;
        }

        private int hiddenOnchainCount;

        /** Stars alone among the sources offered now: a source not offered here (Fragment in the merged search) keeps its pick for later. */
        public boolean isStarsOnly() {
            return starsOnly && !(tonOnly && canFilterTon()) && !(fragmentOnly && canFilterFragment());
        }

        public boolean canFilterStars() {
            return !AppGlobalConfig.RESALE_FILTER_HIDDEN.equals(AppGlobalConfig.resaleFilterMode(MessagesController.getInstance(account).config.stargiftsStarsResale));
        }

        /** "For TON": the TON listings, fixed price sales among them; shown with or without the built-in wallet. */
        public boolean canFilterTon() {
            final AppGlobalConfig config = MessagesController.getInstance(account).config;
            return !AppGlobalConfig.RESALE_FILTER_HIDDEN.equals(AppGlobalConfig.resaleFilterMode(config.stargiftsTonResale));
        }

        /**
         * "From Fragment": the legacy Fragment listings, by stargifts_fragment_resale_enabled, whoever the gift is for.
         */
        public boolean canFilterFragment() {
            // nor without the built-in wallet: a Fragment lot is paid for from it; nor in the merged search
            return !for_craft && !isMerged() && fragmentListingsEnabled() && MessagesController.getInstance(account).config.walletAvailable.get();
        }

        private boolean offchainOnly;
        /**
         * Only the lots bought through Telegram's invoice flow (Stars and off-chain TON): for a screen that buys with
         * getResellingGiftForm (the profile color picker). Sends no source flags, so the server keeps its old catalog
         * without on-chain lots, and drops any on-chain lot that comes anyway.
         */
        public ResaleGiftsList offchainOnly() {
            offchainOnly = true;
            return this;
        }

        private boolean fragmentListingsEnabled() {
            return MessagesController.getInstance(account).config.stargiftsFragmentResaleEnabled.get();
        }

        private boolean for_craft;
        public ResaleGiftsList forCraft() {
            this.for_craft = true;
            return this;
        }

        public boolean loading;
        public boolean endReached = false;
        private int reqId = -1;
        /** Bumped by cancel(): a response that comes for an older request is dropped. */
        private int requestGeneration;
        public void load() {
            load(false);
        }
        public void load(boolean force) {
            if (loading || !force && endReached) return;
            if (!for_craft && !offchainOnly && !(starsOnly && canFilterStars()) && !(tonOnly && canFilterTon()) && !(fragmentOnly && canFilterFragment())) {
                // no source to ask for: appConfig hides them all, maybe while the catalog is open. A request without a
                // flag would bring the old catalog (Stars + TON), the very lots that are hidden: an empty list, loaded
                // to its end, instead
                final boolean changed = !endReached || !gifts.isEmpty() || totalCount != 0;
                endReached = true;
                last_offset = null;
                gifts.clear();
                totalCount = 0;
                unlistedCount = 0;
                hiddenOnchainCount = 0;
                modelAttributesCounter.clear();
                backdropAttributesCounter.clear();
                patternAttributesCounter.clear();
                if (changed && onUpdate != null) {
                    // as a response would: load() is also called from the list's scroll and from the constructor
                    AndroidUtilities.runOnUIThread(() -> onUpdate.run(true));
                }
                return;
            }
            if (giftIds.isEmpty() && !allAttributesRead[account]) {
                loading = true;
                final int generation = requestGeneration;
                readAllAttributes(() -> {
                    if (generation != requestGeneration) return;
                    loading = false;
                    load(force);
                });
                return;
            }
            loading = true;
            final String offset = last_offset == null ? "" : last_offset;
            restoreAllAttributes();
            final TLMethod<?> req = isMerged() && !for_craft && !offchainOnly ? buildMergedRequest(offset) : buildRequest(offset);
            final int generation = requestGeneration;
            reqId = ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                if (generation != requestGeneration) return;
                reqId = -1;

                if (!(res instanceof TL_stars.resaleStarGifts)) {
                    // an error ends the list here: the next filter change asks again
                    loading = false;
                    endReached = true;
                    if (onUpdate != null) onUpdate.run(TextUtils.isEmpty(offset));
                    return;
                }
                if (res instanceof TL_stars.resaleStarGifts) {
                    final TL_stars.resaleStarGifts r = (TL_stars.resaleStarGifts) res;
                    MessagesController.getInstance(account).putUsers(r.users, false);
                    MessagesController.getInstance(account).putChats(r.chats, false);

                    boolean first = false;
                    if (TextUtils.isEmpty(offset)) {
                        first = true;
                        gifts.clear();
                        unlistedCount = 0;
                        hiddenOnchainCount = 0;
                    }
                    for (TL_stars.StarGift starGift : r.gifts) {
                        if (starGift instanceof TL_stars.TL_starGiftUnique) {
                            final TL_stars.TL_starGiftUnique gift = (TL_stars.TL_starGiftUnique) starGift;
                            // without Fragment resale (appConfig) the user never sees Fragment lots, whatever comes
                            // the color picker buys through the invoice flow: no on-chain lots there
                            if (StarGiftSheet.isHiddenOnchainLot(account, gift) || offchainOnly && OnchainGiftSale.isOnchainLot(gift)) {
                                hiddenOnchainCount++;
                                continue;
                            }
                            gifts.add(gift);
                        }
                    }
                    totalCount = Math.max(gifts.size(), r.count - hiddenOnchainCount);
                    if (r.hasFlag(r.flags, TLObject.FLAG_3)) {
                        unlistedCount = r.unlisted_count;
                    }
                    endReached = gifts.size() >= totalCount || TextUtils.isEmpty(r.next_offset);
                    last_offset = r.next_offset;
                    loading = false;
                    if (r.attributes != null && !r.attributes.isEmpty()) {
                        modelAttributes.clear();
                        backdropAttributes.clear();
                        patternAttributes.clear();

                        modelAttributes.addAll(findAttributes(r.attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class));
                        backdropAttributes.addAll(findAttributes(r.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class));
                        patternAttributes.addAll(findAttributes(r.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class));
                        attributes_hash = r.attributes_hash;
                        saveAllAttributes();
                    }
                    // a first page replaces the counters even when empty: an explicitly picked source that is off
                    // comes with none, and the previous source's counts must not stay
                    if (!r.counters.isEmpty() || TextUtils.isEmpty(offset)) {
                        backdropAttributesCounter.clear();
                        patternAttributesCounter.clear();
                        modelAttributesCounter.clear();
                        for (final TLGen_StarGiftAttributeCounter counter : r.counters) {
                            if (counter.attribute instanceof TLGen_StarGiftAttributeId_starGiftAttributeIdBackdrop) {
                                backdropAttributesCounter.put(counter.attribute.backdrop_id, counter.count);
                            } else if (counter.attribute instanceof TLGen_StarGiftAttributeId_starGiftAttributeIdPattern) {
                                patternAttributesCounter.put(counter.attribute.document_id, counter.count);
                            } else if (counter.attribute instanceof TLGen_StarGiftAttributeId_starGiftAttributeIdModel) {
                                modelAttributesCounter.put(counter.attribute.document_id, counter.count);
                            }
                        }
                    }

                    if (onUpdate != null) {
                        onUpdate.run(first);
                    }
                }
            }));
        }

        /**
         * The picked sources explicitly: ton_only brings the fixed price sales too, fragment_only the legacy Fragment
         * lots. Without any flag the server keeps the old catalog (Stars + TON, no on-chain lots).
         */
        public void setSourceFlags(TLMethod_payments_getResaleStarGifts req) {
            if (for_craft || offchainOnly) return;
            req.stars_only = starsOnly && canFilterStars();
            req.ton_only = tonOnly && canFilterTon();
            req.fragment_only = fragmentOnly && canFilterFragment();
        }

        private TLMethod_payments_getResaleStarGifts buildRequest(String offset) {
            final TLMethod_payments_getResaleStarGifts req = new TLMethod_payments_getResaleStarGifts();
            req.gift_id = giftIds.get(0);
            req.offset = offset;
            req.limit = 15;
            req.for_craft = for_craft;
            setSourceFlags(req);
            req.sort_by_num = sorting == Sorting.BY_NUMBER;
            req.sort_by_price = sorting == Sorting.BY_PRICE || sorting == Sorting.BY_PRICE_DESC;
            if (attributes_hash != 0) {
                req.flags |= 1;
                req.attributes_hash = attributes_hash;
            } else if (modelAttributes.isEmpty() && backdropAttributes.isEmpty() && patternAttributes.isEmpty()) {
                req.flags |= 1;
                req.attributes_hash = 0;
            }
            if (!notSelectedModelAttributes.isEmpty() || !notSelectedBackdropAttributes.isEmpty() || !notSelectedPatternAttributes.isEmpty()) {
                req.flags |= 8;
                fillPickedAttributes(req.attributes, true);
            }
            return req;
        }

        private TLMethod_payments_getResaleStarGiftsMerged buildMergedRequest(String offset) {
            final TLMethod_payments_getResaleStarGiftsMerged req = new TLMethod_payments_getResaleStarGiftsMerged();
            req.gift_ids.addAll(giftIds);
            req.query = query;
            req.offset = offset;
            // pages can come empty with more to follow, the server passing over lots it doesn't show: a larger page
            // gets through them in fewer requests
            req.limit = gifts.isEmpty() && !TextUtils.isEmpty(offset) ? EMPTY_RUN_PAGE : 15;
            req.stars_only = starsOnly && canFilterStars();
            req.ton_only = tonOnly && canFilterTon();
            req.sort_by_num = sorting == Sorting.BY_NUMBER;
            req.sort_by_price = sorting == Sorting.BY_PRICE || sorting == Sorting.BY_PRICE_DESC;
            req.sort_desc = sorting == Sorting.BY_PRICE_DESC;
            if (attributes_hash != 0) {
                req.flags |= TLObject.FLAG_0;
                req.attributes_hash = attributes_hash;
            } else if (modelAttributes.isEmpty() && backdropAttributes.isEmpty() && patternAttributes.isEmpty()) {
                req.flags |= TLObject.FLAG_0;
                req.attributes_hash = 0;
            }
            // across several collections the server ignores the models
            fillPickedAttributes(req.attributes, !hasSeveralCollections());
            return req;
        }

        /** The picked values of each filter that isn't left at "all". */
        private void fillPickedAttributes(ArrayList<TLGen_StarGiftAttributeId> out, boolean models) {
            if (models && !notSelectedModelAttributes.isEmpty()) {
                for (TLGen_StarGiftAttribute_starGiftAttributeModel attr : modelAttributes) {
                    if (!notSelectedModelAttributes.contains(attr.document.id)) {
                        final TLGen_StarGiftAttributeId_starGiftAttributeIdModel attrId = new TLGen_StarGiftAttributeId_starGiftAttributeIdModel();
                        attrId.document_id = attr.document.id;
                        out.add(attrId);
                    }
                }
            }
            if (!notSelectedBackdropAttributes.isEmpty()) {
                for (TLGen_StarGiftAttribute_starGiftAttributeBackdrop attr : backdropAttributes) {
                    if (!notSelectedBackdropAttributes.contains(attr.backdrop_id)) {
                        final TLGen_StarGiftAttributeId_starGiftAttributeIdBackdrop attrId = new TLGen_StarGiftAttributeId_starGiftAttributeIdBackdrop();
                        attrId.backdrop_id = attr.backdrop_id;
                        out.add(attrId);
                    }
                }
            }
            if (!notSelectedPatternAttributes.isEmpty()) {
                for (TLGen_StarGiftAttribute_starGiftAttributePattern attr : patternAttributes) {
                    if (!notSelectedPatternAttributes.contains(attr.document.id)) {
                        final TLGen_StarGiftAttributeId_starGiftAttributeIdPattern attrId = new TLGen_StarGiftAttributeId_starGiftAttributeIdPattern();
                        attrId.document_id = attr.document.id;
                        out.add(attrId);
                    }
                }
            }
        }

        public void cancel() {
            requestGeneration++;
            if (reqId >= 0) {
                ConnectionsManager.getInstance(account).cancelRequest(reqId, true);
                reqId = -1;
            }
            loading = false;
        }

        /** While set, reload() only marks that it is due: several filters change, one request goes. */
        private boolean holdReload, reloadHeld;

        public void reload() {
            reloadHeld = holdReload;
            if (holdReload) return;
            cancel();
            last_offset = null;
            gifts.clear();
            load(true);
            if (onUpdate != null) {
                onUpdate.run(true);
            }
        }

        public int getTotalCount() {
            return totalCount;
        }
        public int getUnlistedCount() {
            return unlistedCount;
        }

        /**
         * The same filters for the gifts out of the market. That request has no text query: a number is the gift's
         * number, a text picks the attributes whose names have it, of the kinds no filter is picked for, and the
         * collections whose titles have it when none is picked.
         */
        public TLMethod_payments_getUnlistedStarGifts buildUnlistedRequest(boolean offerable, String offset, int limit) {
            final TLMethod_payments_getUnlistedStarGifts req = new TLMethod_payments_getUnlistedStarGifts();
            req.offerable = offerable;
            req.offset = offset;
            req.limit = limit;
            req.gift_ids.addAll(giftIds);
            final boolean models = !hasSeveralCollections();
            fillPickedAttributes(req.attributes, models);
            if (TextUtils.isEmpty(query)) return req;
            final String number = query.startsWith("#") ? query.substring(1).replace(",", "") : query.replace(",", "");
            if (number.matches("\\d{1,9}")) {
                req.gift_num = Integer.parseInt(number);
                return req;
            }
            final String q = query.toLowerCase();
            if (models && notSelectedModelAttributes.isEmpty()) {
                for (TLGen_StarGiftAttribute_starGiftAttributeModel attr : modelAttributes) {
                    if (attr.document != null && attr.name != null && attr.name.toLowerCase().contains(q)) {
                        final TLGen_StarGiftAttributeId_starGiftAttributeIdModel attrId = new TLGen_StarGiftAttributeId_starGiftAttributeIdModel();
                        attrId.document_id = attr.document.id;
                        req.attributes.add(attrId);
                    }
                }
            }
            if (notSelectedBackdropAttributes.isEmpty()) {
                for (TLGen_StarGiftAttribute_starGiftAttributeBackdrop attr : backdropAttributes) {
                    if (attr.name != null && attr.name.toLowerCase().contains(q)) {
                        final TLGen_StarGiftAttributeId_starGiftAttributeIdBackdrop attrId = new TLGen_StarGiftAttributeId_starGiftAttributeIdBackdrop();
                        attrId.backdrop_id = attr.backdrop_id;
                        req.attributes.add(attrId);
                    }
                }
            }
            if (notSelectedPatternAttributes.isEmpty()) {
                for (TLGen_StarGiftAttribute_starGiftAttributePattern attr : patternAttributes) {
                    if (attr.document != null && attr.name != null && attr.name.toLowerCase().contains(q)) {
                        final TLGen_StarGiftAttributeId_starGiftAttributeIdPattern attrId = new TLGen_StarGiftAttributeId_starGiftAttributeIdPattern();
                        attrId.document_id = attr.document.id;
                        req.attributes.add(attrId);
                    }
                }
            }
            if (giftIds.isEmpty()) {
                for (TL_stars.StarGift gift : StarsController.getInstance(account).gifts) {
                    if (gift.title != null && gift.title.toLowerCase().contains(q)) {
                        req.gift_ids.add(gift.id);
                    }
                }
            }
            return req;
        }
        public int getLoadedCount() {
            return gifts.size();
        }
        public Object get(int index) {
            return gifts.get(index);
        }
        public int indexOf(Object o) {
            return gifts.indexOf(o);
        }
    }

    @Override
    public boolean isLightStatusBar() {
        if (getLastStoryViewer() != null && getLastStoryViewer().isShown()) {
            return false;
        }
        return ColorUtils.calculateLuminance(getThemedColor(Theme.key_windowBackgroundGray)) > 0.7f;
    }

    public static class Filter extends TextView {
        private ColoredImageSpan span;

        public Filter(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            final int color = Theme.getColor(Theme.key_actionBarActionModeDefaultIcon, resourcesProvider);
            ThemeBind.textColor(this, Theme.key_actionBarActionModeDefaultIcon, resourcesProvider);
            ThemeBind.selectorBackground(this, Theme.createRadSelectorDrawable(Theme.multAlpha(color, 0.08f), Theme.multAlpha(color, 0.15f), dp(13), dp(13)), ThemeBind.multAlpha(Theme.key_actionBarActionModeDefaultIcon, 0.08f), ThemeBind.multAlpha(Theme.key_actionBarActionModeDefaultIcon, 0.15f), resourcesProvider);
            setPadding(dp(11), 0, dp(11), 0);
            setGravity(Gravity.CENTER);
            setTypeface(AndroidUtilities.bold());
            ScaleStateListAnimator.apply(this);

            span = new ColoredImageSpan(R.drawable.arrows_select);
            span.spaceScaleX = 0.8f;
            span.translate(0, dp(1));
        }

        public void setSorting(ResaleGiftsList.Sorting sorting) {
            final SpannableStringBuilder sb = new SpannableStringBuilder("v ");
            ColoredImageSpan imageSpan = null;
            if (sorting == ResaleGiftsList.Sorting.BY_DATE) {
                sb.setSpan(imageSpan = new ColoredImageSpan(R.drawable.mini_gift_sorting_date), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(getString(R.string.ResellGiftFilterSortDateShort));
            } else if (sorting == ResaleGiftsList.Sorting.BY_PRICE || sorting == ResaleGiftsList.Sorting.BY_PRICE_DESC) {
                sb.setSpan(imageSpan = new ColoredImageSpan(R.drawable.mini_gift_sorting_price), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(getString(sorting.shortResId));
            } else if (sorting == ResaleGiftsList.Sorting.BY_NUMBER) {
                sb.setSpan(imageSpan = new ColoredImageSpan(R.drawable.mini_gift_sorting_num), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(getString(R.string.ResellGiftFilterSortNumberShort));
            }
            if (imageSpan != null) {
                imageSpan.translate(0, dp(1));
            }
            setText(sb);
        }

        public void setValue(CharSequence text) {
            final SpannableStringBuilder sb = new SpannableStringBuilder(text).append(" v");
            sb.setSpan(span, sb.length() - 1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            setText(sb);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(26), MeasureSpec.EXACTLY));
        }
    }

    /**
     * The balance on a glass pill at the right of the header: the stars, the Grams under them when there are some.
     * With the built-in wallet the Grams are Gram Earnings plus the wallet: Fragment lots are paid from the wallet,
     * Earnings can be moved there when they cover the rest.
     */
    public static class BalancePill extends FrameLayout implements NotificationCenter.NotificationCenterDelegate, SimpleActionBar.SearchCloseAnchor {
        /** Around the glass, for its shadow and rim: the glass is as high as the header's buttons. */
        public static final int GLASS_PADDING_DP = 6;

        private final int currentAccount;
        /** The texts, apart from the glass (the pill's background): a menu growing out of the pill draws them alone. */
        private final LinearLayout content;
        private final AnimatedTextView starsTextView;
        private final AnimatedTextView tonTextView;
        private final ColoredImageSpan[] starRef = new ColoredImageSpan[1];
        private final ColoredImageSpan[] tonRef = new ColoredImageSpan[1];
        private SpannableString loadingString;
        public long lastBalance = -1;
        private long lastEarningsNano, lastWalletNano;
        private boolean glassHidden;

        public BalancePill(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            this.currentAccount = currentAccount;
            final int padding = dp(GLASS_PADDING_DP);
            setPadding(padding, padding, padding, padding);

            content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            content.setPadding(dp(13), 0, dp(14), 0);
            addView(content, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT));

            starsTextView = createText(context, resourcesProvider);
            content.addView(starsTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 18, Gravity.RIGHT));
            tonTextView = createText(context, resourcesProvider);
            content.addView(tonTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 18, Gravity.RIGHT));

            updateBalance(false);
        }

        public View getContent() {
            return content;
        }

        @Override
        public void getSearchCloseGlassRect(RectF out) {
            final int padding = dp(GLASS_PADDING_DP);
            out.set(padding, padding, getWidth() - padding, getHeight() - padding);
        }

        @Override
        public void setSearchCloseMorph(float progress) {
            // the header draws the glass shrinking into the search's close button; the texts are gone in the first half
            content.setAlpha(1f - Utilities.clamp01(progress * 2f));
            final boolean hide = progress > 0;
            if (glassHidden != hide && getBackground() != null) {
                glassHidden = hide;
                getBackground().setAlpha(hide ? 0 : 255);
                // the glass' rim is drawn in this view's display list (its fill in a render node of its own):
                // without a redraw the old rim stays on, apart from the glass
                invalidate();
            }
        }

        /**
         * Opens the screen of the only currency with a balance, the Stars without any; with several shows {@code options}
         * with a row for each: the stars, the wallet's Grams, the Gram Earnings.
         */
        public void open(ItemOptions options, Utilities.Callback<BaseFragment> present, Runnable showMenu) {
            final long gramsNano = lastEarningsNano + lastWalletNano;
            // the Grams open the wallet: Fragment lots are paid from it, the Earnings are moved there
            final Runnable openStars = () -> present.run(new StarsIntroActivity());
            final Runnable openGrams = () -> present.run(withWallet() ? new org.telegram.ui.Wallet.WalletActivity() : new org.telegram.ui.TON.TONIntroActivity());
            if (lastBalance > 0 && gramsNano > 0) {
                options.add(R.drawable.settings_stars, getString(R.string.Gift2BalanceStars), LocaleController.formatNumber(lastBalance, ' '), openStars);
                options.add(R.drawable.menu_gram_24, getString(R.string.Gift2BalanceGrams), formatGrams(gramsNano), openGrams);
                showMenu.run();
            } else if (gramsNano > 0) {
                openGrams.run();
            } else {
                // no balance at all: the Stars, where they are bought
                openStars.run();
            }
        }

        private static CharSequence formatGrams(long nano) {
            return AmountUtils.Amount.fromNano(nano, AmountUtils.Currency.TON).round(2).asFormatString();
        }

        private static AnimatedTextView createText(Context context, Theme.ResourcesProvider resourcesProvider) {
            final AnimatedTextView textView = new AnimatedTextView(context, false, true, false);
            textView.adaptWidth = true;
            // a shorter text doesn't relayout by itself: the pill (and its glass) would keep the old width, e.g. the loading's
            textView.setOnWidthUpdatedListener(textView::requestLayout);
            textView.setTypeface(AndroidUtilities.bold());
            textView.setTextSize(dp(14));
            textView.setGravity(Gravity.RIGHT);
            ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            return textView;
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            updateBalance(false);
            NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.starBalanceUpdated);
            NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.walletUpdate);
            if (withWallet() && org.telegram.ui.Wallet.GramWallet.getInstance(currentAccount).getAddress() == null) {
                org.telegram.ui.Wallet.GramWallet.getInstance(currentAccount).invalidateState();
            }
        }

        private boolean withWallet() {
            return org.telegram.ui.TON.GramEarningsWithdraw.isAvailable(currentAccount);
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.starBalanceUpdated);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.walletUpdate);
        }

        @Override
        public void didReceivedNotification(int id, int account, Object... args) {
            if (id == NotificationCenter.starBalanceUpdated || id == NotificationCenter.walletUpdate) {
                updateBalance(true);
            }
        }

        private void updateBalance(boolean animated) {
            final StarsController c = StarsController.getInstance(currentAccount);
            final StarsController tc = StarsController.getTonInstance(currentAccount);
            final long balance = c.getBalance().amount; // loads it when not yet
            final AmountUtils.Amount earnings = tc.getBalanceAmount();
            final AmountUtils.Amount ton = withWallet() ?
                AmountUtils.Amount.fromNano(earnings.asNano() + Math.max(0, org.telegram.ui.Wallet.GramWallet.getInstance(currentAccount).getBalance()), AmountUtils.Currency.TON) :
                earnings;
            if (!c.balanceAvailable() || !tc.balanceAvailable()) {
                if (loadingString == null) {
                    loadingString = new SpannableString("x");
                    loadingString.setSpan(new LoadingSpan(starsTextView, dp(48)), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                starsTextView.setText(loadingString, false);
                tonTextView.setVisibility(GONE);
                lastBalance = -1;
                lastEarningsNano = lastWalletNano = 0;
                return;
            }
            lastEarningsNano = Math.max(0, earnings.asNano());
            lastWalletNano = withWallet() ? Math.max(0, org.telegram.ui.Wallet.GramWallet.getInstance(currentAccount).getBalance()) : 0;
            starsTextView.setText(StarsIntroActivity.replaceStarsWithPlain("⭐️" + LocaleController.formatNumber(balance, ' '), 0.7f, starRef), animated);
            if (ton.isZero()) {
                tonTextView.setVisibility(GONE);
            } else {
                tonTextView.setVisibility(VISIBLE);
                tonTextView.setText(StarsIntroActivity.replaceStarsWithPlain(true, "⭐️" + ton.round(2).asFormatString(), 0.7f, tonRef), animated);
                if (tonRef[0] != null) {
                    tonRef[0].setColorKey(Theme.key_telegram_color_text);
                }
            }
            lastBalance = balance;
        }
    }

    public static class EmptyView extends LinearLayout {
        private final BackupImageView imageView;
        private final TextView textView;
        public EmptyView(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            setOrientation(VERTICAL);

            imageView = new BackupImageView(context);
            imageView.setImageDrawable(new RLottieDrawable(R.raw.utyan_empty, dp(130), dp(130)));
            addView(imageView, LayoutHelper.createLinear(64, 64, Gravity.CENTER, 0, 32, 0, 0));

            textView = new TextView(context);
            ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteGrayText3, resourcesProvider);
            textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            textView.setGravity(Gravity.CENTER);
            addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.FILL_HORIZONTAL, 12, 12, 12, 24));
        }

        public void set(CharSequence text) {
            textView.setText(text);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.AT_MOST) {
                width = dp(250);
            }
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                heightMeasureSpec
            );
        }

        public static class Factory extends UItem.UItemFactory<EmptyView> {
            static { setup(new Factory()); }

            @Override
            public EmptyView createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
                return new EmptyView(context, resourcesProvider);
            }

            @Override
            public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
                ((EmptyView) view).set(item.text);
            }

            public static UItem asEmptyView(CharSequence text) {
                UItem item = UItem.ofFactory(EmptyView.Factory.class);
                item.text = text;
                return item;
            }
        }
    }

    public static class LargeEmptyView extends FrameLayout {
        private final LinearLayout layout;
        private final BackupImageView imageView;
        private final TextView titleView;
        private final TextView subtitleView;
        private final TextView buttonView;
        public LargeEmptyView(Context context, View.OnClickListener onClearFiltersButton, Theme.ResourcesProvider resourcesProvider) {
            super(context);

            layout = new LinearLayout(context);
            layout.setOrientation(LinearLayout.VERTICAL);
            addView(layout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL));

            imageView = new BackupImageView(context);
            imageView.setImageDrawable(new RLottieDrawable(R.raw.utyan_empty, dp(130), dp(130)));
            layout.addView(imageView, LayoutHelper.createLinear(130, 130, Gravity.CENTER));

            titleView = new TextView(context);
            ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            titleView.setGravity(Gravity.CENTER);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setText(getString(R.string.Gift2ResaleFiltersEmptyTitle));
            layout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 32, 12, 32, 9));

            subtitleView = new LinkSpanDrawable.LinksTextView(context);
            ThemeBind.textColor(subtitleView, Theme.key_windowBackgroundWhiteGrayText3, resourcesProvider);
            ThemeBind.linkTextColor(subtitleView, Theme.key_chat_messageLinkIn, resourcesProvider);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            subtitleView.setGravity(Gravity.CENTER);
            subtitleView.setText(getString(R.string.Gift2ResaleFiltersEmptySubtitle));
            subtitleView.setMaxWidth(dp(200));
            layout.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 32, 0, 32, 12));

            buttonView = new TextView(context);
            ThemeBind.textColor(buttonView, Theme.key_featuredStickers_addButton, resourcesProvider);
            ThemeBind.selectorBackground(buttonView, Theme.createRadSelectorDrawable(Theme.multAlpha(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider), .10f), 6, 6), null, ThemeBind.multAlpha(Theme.key_featuredStickers_addButton, .10f), resourcesProvider);
            buttonView.setGravity(Gravity.CENTER);
            buttonView.setText(getString(R.string.Gift2ResaleFiltersEmptyClear));
            buttonView.setPadding(dp(13), 0, dp(13), 0);
            ScaleStateListAnimator.apply(buttonView);
            layout.addView(buttonView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 27, Gravity.CENTER, 32, 0, 32, 12));
            buttonView.setOnClickListener(onClearFiltersButton);
        }

        /** The gifts under the filters that exist out of the market, in place of the hint to clear the filters; null for that hint. */
        public void setUnlisted(CharSequence text) {
            titleView.setText(getString(text != null ? R.string.GiftUnlistedEmptyTitle : R.string.Gift2ResaleFiltersEmptyTitle));
            subtitleView.setText(text != null ? text : getString(R.string.Gift2ResaleFiltersEmptySubtitle));
            subtitleView.setMaxWidth(dp(text != null ? 220 : 200));
            buttonView.setVisibility(text != null ? View.GONE : View.VISIBLE);
        }
    }

    public static class ModelItem extends ActionBarMenuSubItem {
        private final int currentAccount;
        public ModelItem(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
            super(context, false, false, resourcesProvider);
            this.currentAccount = currentAccount;

            setPadding(dp(18), 0, dp(18), 0);
            setColorKeys(Theme.key_actionBarDefaultSubmenuItem, Theme.key_actionBarDefaultSubmenuItemIcon);
            setIconColor(0xFFFFFFFF);
            imageView.setTranslationX(dp(2));
            imageView.setScaleX(1.2f);
            imageView.setScaleY(1.2f);
            makeCheckView(2);
            setBackground(null);
            imageView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View v) {
                    if (emojiDrawable != null) {
                        emojiDrawable.addView(imageView);
                    }
                }
                @Override
                public void onViewDetachedFromWindow(@NonNull View v) {
                    if (emojiDrawable != null) {
                        emojiDrawable.removeView(imageView);
                    }
                }
            });
        }

        private long emojiDrawableId;
        private AnimatedEmojiDrawable emojiDrawable;
        public void set(TLGen_StarGiftAttribute_starGiftAttributeModel pattern, int counter, String query, boolean checked) {
            if (emojiDrawable == null || emojiDrawableId != pattern.document.id) {
                emojiDrawableId = pattern.document.id;
                if (emojiDrawable != null) {
                    emojiDrawable.removeView(imageView);
                }
                emojiDrawable = new AnimatedEmojiDrawable(AnimatedEmojiDrawable.CACHE_TYPE_ALERT_PREVIEW, currentAccount, pattern.document) {
                    @Override
                    public int getIntrinsicHeight() {
                        return dp(24);
                    }
                    @Override
                    public int getIntrinsicWidth() {
                        return dp(24);
                    }
                };
            }
            if (imageView.isAttachedToWindow()) {
                emojiDrawable.addView(imageView);
            }

            CharSequence name = pattern.name;//new SpannableStringBuilder(/*" ").append(*/);
            if (!TextUtils.isEmpty(query)) {
                name = AndroidUtilities.highlightText(name, query, resourcesProvider);
            }
            if (counter > 0) {
                SpannableStringBuilder sb = new SpannableStringBuilder(name);
                sb.append("  ");
                final int fromIndex = sb.length();
                sb.append(Integer.toString(counter));
                sb.setSpan(new TypefaceSpan(AndroidUtilities.bold()), fromIndex, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                name = sb;
            }
            setTextAndIcon(name, 0, emojiDrawable);
            setChecked(checked);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.AT_MOST) {
                width = dp(250);
            }
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                heightMeasureSpec
            );
        }

        public static class Factory extends UItem.UItemFactory<ModelItem> {
            static { setup(new Factory()); }

            @Override
            public ModelItem createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
                return new ModelItem(context, currentAccount, resourcesProvider);
            }

            @Override
            public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
                ((ModelItem) view).set((TLGen_StarGiftAttribute_starGiftAttributeModel) item.object, item.intValue, (String) item.text, item.checked);
            }

            public static UItem asModel(TLGen_StarGiftAttribute_starGiftAttributeModel model, int counter, String query) {
                UItem item = UItem.ofFactory(Factory.class);
                item.object = model;
                item.text = query;
                item.intValue = counter;
                return item;
            }
        }
    }

    public static class PatternItem extends ActionBarMenuSubItem {
        private final int currentAccount;
        public PatternItem(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
            super(context, false, false, resourcesProvider);
            this.currentAccount = currentAccount;

            setPadding(dp(18), 0, dp(18), 0);
            setColorKeys(Theme.key_actionBarDefaultSubmenuItem, Theme.key_actionBarDefaultSubmenuItemIcon);
            setIconColor(Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, resourcesProvider), PorterDuff.Mode.SRC_IN);
            imageView.setTranslationX(dp(2));
            makeCheckView(2);
            setBackground(null);
            imageView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View v) {
                    if (emojiDrawable != null) {
                        emojiDrawable.addView(imageView);
                    }
                }
                @Override
                public void onViewDetachedFromWindow(@NonNull View v) {
                    if (emojiDrawable != null) {
                        emojiDrawable.removeView(imageView);
                    }
                }
            });
        }

        private long emojiDrawableId;
        private AnimatedEmojiDrawable emojiDrawable;
        public void set(TLGen_StarGiftAttribute_starGiftAttributePattern pattern, int counter, String query, boolean checked) {
            if (emojiDrawable == null || emojiDrawableId != pattern.document.id) {
                emojiDrawableId = pattern.document.id;
                if (emojiDrawable != null) {
                    emojiDrawable.removeView(imageView);
                }
                emojiDrawable = new AnimatedEmojiDrawable(AnimatedEmojiDrawable.CACHE_TYPE_ALERT_PREVIEW, currentAccount, pattern.document) {
                    @Override
                    public int getIntrinsicHeight() {
                        return dp(24);
                    }
                    @Override
                    public int getIntrinsicWidth() {
                        return dp(24);
                    }
                };
                ThemeBind.drawableColorFilter(this, emojiDrawable, Theme.key_actionBarDefaultSubmenuItem, resourcesProvider, PorterDuff.Mode.SRC_IN);
            }
            if (imageView.isAttachedToWindow()) {
                emojiDrawable.addView(imageView);
            }

            CharSequence name = pattern.name;//new SpannableStringBuilder(/*" ").append(*/);
            if (!TextUtils.isEmpty(query)) {
                name = AndroidUtilities.highlightText(name, query, resourcesProvider);
            }
            if (counter > 0) {
                SpannableStringBuilder sb = new SpannableStringBuilder(name);
                sb.append("  ");
                final int fromIndex = sb.length();
                sb.append(Integer.toString(counter));
                sb.setSpan(new TypefaceSpan(AndroidUtilities.bold()), fromIndex, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                name = sb;
            }
            setTextAndIcon(name, 0, emojiDrawable);
            setChecked(checked);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.AT_MOST) {
                width = dp(250);
            }
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                heightMeasureSpec
            );
        }

        public static class Factory extends UItem.UItemFactory<PatternItem> {
            static { setup(new Factory()); }

            @Override
            public PatternItem createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
                return new PatternItem(context, currentAccount, resourcesProvider);
            }

            @Override
            public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
                ((PatternItem) view).set((TLGen_StarGiftAttribute_starGiftAttributePattern) item.object, item.intValue, (String) item.text, item.checked);
            }

            public static UItem asPattern(TLGen_StarGiftAttribute_starGiftAttributePattern backdrop, int counter, String query) {
                UItem item = UItem.ofFactory(Factory.class);
                item.object = backdrop;
                item.text = query;
                item.intValue = counter;
                return item;
            }
        }
    }

    public static class BackdropItem extends ActionBarMenuSubItem {
        public BackdropItem(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context, false, false, resourcesProvider);
            setPadding(dp(18), 0, dp(18), 0);
            setColorKeys(Theme.key_actionBarDefaultSubmenuItem, Theme.key_actionBarDefaultSubmenuItemIcon);
            setIconColor(0xFFFFFFFF, PorterDuff.Mode.MULTIPLY);
            imageView.setTranslationX(dp(2));
            makeCheckView(2);
            setBackground(null);
        }

        public void set(TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop, int counter, String query, boolean checked) {
            final Drawable circle = Theme.createCircleDrawable(dp(20), backdrop.center_color | 0xFF000000);
            CharSequence name = backdrop.name;//new SpannableStringBuilder(/*" ").append(*/);
            if (!TextUtils.isEmpty(query)) {
                name = AndroidUtilities.highlightText(name, query, resourcesProvider);
            }
            if (counter > 0) {
                SpannableStringBuilder sb = new SpannableStringBuilder(name);
                sb.append("  ");
                final int fromIndex = sb.length();
                sb.append(Integer.toString(counter));
                sb.setSpan(new TypefaceSpan(AndroidUtilities.bold()), fromIndex, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                name = sb;
            }
            setTextAndIcon(name, 0, circle);
            setChecked(checked);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.AT_MOST) {
                width = dp(250);
            }
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                heightMeasureSpec
            );
        }

        public static class Factory extends UItem.UItemFactory<BackdropItem> {
            static { setup(new Factory()); }

            @Override
            public BackdropItem createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
                return new BackdropItem(context, resourcesProvider);
            }

            @Override
            public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
                ((BackdropItem) view).set((TLGen_StarGiftAttribute_starGiftAttributeBackdrop) item.object, item.intValue, (String) item.text, item.checked);
            }

            public static UItem asBackdrop(TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop, int counter, String query) {
                UItem item = UItem.ofFactory(Factory.class);
                item.object = backdrop;
                item.text = query;
                item.intValue = counter;
                return item;
            }
        }
    }

    public static class SelectGiftSheet extends BottomSheetWithRecyclerListView {

        private final String collectionName;
        private final State state;

        private HorizontalScrollView filterScrollView;
        private LinearLayout filtersContainer;
        private Filter sortButton;
        private Filter modelButton;
        private Filter backdropButton;
        private Filter patternButton;

        public static class State implements NotificationCenter.NotificationCenterDelegate {
            public final int currentAccount;
            public final long giftId;
            private final StarsController.GiftsList list;
            private final ResaleGiftsList resaleList;
            /** the own wallet's NFTs: crafting moves one of them to the profile first */
            private GramWallet.CollectiblesList walletList;
            private final Runnable walletListener = () -> {
                if (walletList != null && !walletList.isEndReached() && !walletList.isLoading()) walletList.load();
                update(true);
            };
            public State(int currentAccount, long gift_id) {
                this.currentAccount = currentAccount;
                this.giftId = gift_id;
                list = new StarsController.GiftsList(currentAccount, 0, false);
                list.forCrafting(gift_id);
                resaleList = new ResaleGiftsList(currentAccount, gift_id, this::update).forCraft();
            }
            private void update(boolean first) {
                if (currentListener != null) {
                    currentListener.run();
                }
            }
            private Runnable currentListener;
            public void listen(Runnable listener) {
                currentListener = listener;
            }
            private boolean attached;
            public void attach() {
                if (attached) return;
                NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.starUserGiftsLoaded);
                list.load();
                resaleList.load();
                if (MessagesController.getInstance(currentAccount).config.walletAvailable.get()) {
                    walletList = GramWallet.getInstance(currentAccount).getCollectibles();
                    walletList.subscribe(walletListener);
                    walletList.load();
                }
                attached = true;
            }
            public void detach() {
                if (!attached) return;
                NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.starUserGiftsLoaded);
                list.cancel();
                resaleList.cancel();
                if (walletList != null) {
                    walletList.unsubscribe(walletListener);
                    walletList = null;
                }
                attached = false;
            }

            /** Gifts of this collection in the own wallet that the profile's list doesn't have already. */
            private ArrayList<TL_stars.TL_starGiftUnique> walletGifts() {
                final ArrayList<TL_stars.TL_starGiftUnique> result = new ArrayList<>();
                if (walletList == null) return result;
                for (TL_wallet.nftItem nft : walletList.collectibles) {
                    if (!GramWallet.isCraftable(nft)) continue;
                    final TL_stars.TL_starGiftUnique gift = (TL_stars.TL_starGiftUnique) nft.gift;
                    if (gift.gift_id != giftId || OnchainGiftSale.isOnchainLot(gift) || walletList.isSending(nft.address)) continue;
                    boolean listed = false;
                    for (TLGen_SavedStarGift saved : list.gifts) {
                        if (saved.gift != null && TextUtils.equals(saved.gift.slug, gift.slug)) {
                            listed = true;
                            break;
                        }
                    }
                    if (!listed) result.add(gift);
                }
                return result;
            }

            @Override
            public void didReceivedNotification(int id, int account, Object... args) {
                if (id == NotificationCenter.starUserGiftsLoaded) {
                    if (args[1] == list) {
                        update(true);
                    }
                }
            }
        }

        private StarGiftSheet.ActionView actionView;

        public SelectGiftSheet(Context context, String collectionName, State state) {
            super(context, null, false, false, false, ActionBarType.SLIDING, null);

            headerMoveTop = dp(12);
            fixNavigationBar();

            this.collectionName = collectionName;
            this.state = state;

            actionBar.setTitle(getTitle());

            filtersContainer = new LinearLayout(context);
            filtersContainer.setPadding(dp(11), dp(6), dp(11), dp(6));
            filtersContainer.setOrientation(LinearLayout.HORIZONTAL);
            filtersContainer.setClipChildren(false);
            filtersContainer.setClipToPadding(false);

            filterScrollView = new HorizontalScrollView(context);
            filterScrollView.setHorizontalScrollBarEnabled(false);
            filterScrollView.setClipChildren(false);
            filterScrollView.setClipToPadding(false);
            filterScrollView.addView(filtersContainer);

            sortButton = new Filter(context, resourcesProvider);
            sortButton.setSorting(state.resaleList.getSorting());
            filtersContainer.addView(sortButton, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
            sortButton.setOnClickListener(v -> {
                ItemOptions.makeOptions(container, resourcesProvider, sortButton)
                    .add(R.drawable.menu_sort_value, getString(ResaleGiftsList.Sorting.BY_PRICE.buttonStringResId), () -> {
                        state.resaleList.setSorting(ResaleGiftsList.Sorting.BY_PRICE);
                    })
                    .add(R.drawable.menu_sort_date, getString(ResaleGiftsList.Sorting.BY_DATE.buttonStringResId), () -> {
                        state.resaleList.setSorting(ResaleGiftsList.Sorting.BY_DATE);
                    })
                    .add(R.drawable.menu_sort_number, getString(ResaleGiftsList.Sorting.BY_NUMBER.buttonStringResId), () -> {
                        state.resaleList.setSorting(ResaleGiftsList.Sorting.BY_NUMBER);
                    })
                    .setDrawScrim(false)
                    .setOnTopOfScrim()
                    .translate(0, dp(-8))
                    .show();
            });

            modelButton = new Filter(context, resourcesProvider);
            modelButton.setValue(getString(R.string.Gift2AttributeModel));
            filtersContainer.addView(modelButton, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
            modelButton.setOnClickListener(v -> {
                if (state.resaleList.modelAttributes.isEmpty()) return;
                final ItemOptions ie = ItemOptions.makeOptions(container, resourcesProvider, modelButton, false, true)
                        .setDrawScrim(false)
                        .setOnTopOfScrim()
                        .translate(0, dp(-8))
                        .needsFocus();
                ie.setOnDismiss(() -> {
                    if (ie.actionBarPopupWindow != null) {
                        AndroidUtilities.hideKeyboard(ie.actionBarPopupWindow.getContentView());
                    }
                });

                final String[] query = new String[] { "" };
                final ArrayList<TLGen_StarGiftAttribute_starGiftAttributeModel> attributes = new ArrayList<>(state.resaleList.modelAttributes);
                Collections.sort(attributes, (a, b) -> {
                    final Integer aCount = state.resaleList.modelAttributesCounter.get(a.document.id);
                    final Integer bCount = state.resaleList.modelAttributesCounter.get(b.document.id);
                    if (aCount == null) return 1;
                    if (bCount == null) return -1;
                    return bCount - aCount;
                });
                final UniversalRecyclerView listView = new UniversalRecyclerView(context, currentAccount, 0, (items, adapter) -> {
                    final String q = query[0].toLowerCase(), tq = AndroidUtilities.translitSafe(q);
                    final boolean allSelected = state.resaleList.notSelectedModelAttributes.isEmpty();
                    for (TLGen_StarGiftAttribute_starGiftAttributeModel attr : attributes) {
                        final boolean checked = !state.resaleList.notSelectedModelAttributes.contains(attr.document.id);
                        if (TextUtils.isEmpty(q) || attr.name.toLowerCase().startsWith(q) || attr.name.toLowerCase().startsWith(tq) || attr.name.toLowerCase().contains(" " + q) || attr.name.toLowerCase().contains(" " + tq)) {
                            final Integer counter = state.resaleList.modelAttributesCounter.get(attr.document.id);
                            items.add(ModelItem.Factory.asModel(attr, counter == null ? 0 : counter, q).setChecked(!TextUtils.isEmpty(q) ? !allSelected && checked : checked));
                        }
                    }
                    if (items.isEmpty()) {
                        items.add(EmptyView.Factory.asEmptyView(getString(R.string.Gift2ResaleFiltersModelEmpty)));
                    }
                }, (item, view, position, x, y) -> {
                    final TLGen_StarGiftAttribute_starGiftAttributeModel pattern = (TLGen_StarGiftAttribute_starGiftAttributeModel) item.object;
                    final long document_id = pattern.document.id;
                    final boolean checked = !state.resaleList.notSelectedModelAttributes.contains(document_id);
                    if (checked) {
                        if (state.resaleList.notSelectedModelAttributes.isEmpty()) {
                            for (TLGen_StarGiftAttribute_starGiftAttributeModel attr1 : state.resaleList.modelAttributes) {
                                if (attr1.document.id != document_id) {
                                    state.resaleList.notSelectedModelAttributes.add(attr1.document.id);
                                }
                            }
                        } else {
                            state.resaleList.notSelectedModelAttributes.add(document_id);
                        }
                    } else {
                        state.resaleList.notSelectedModelAttributes.remove(document_id);
                    }
                    state.resaleList.reload();
                    ie.dismiss();
                }, null, resourcesProvider) {
                    @Override
                    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                                Math.min((int) (AndroidUtilities.displaySize.y * 0.35f), MeasureSpec.getSize(heightMeasureSpec)),
                                MeasureSpec.getMode(heightMeasureSpec)
                        ));
                    }
                };
                listView.adapter.setApplyBackground(false);

                FrameLayout searchLayout = new FrameLayout(context);
                ImageView searchIcon = new ImageView(context);
                searchIcon.setScaleType(ImageView.ScaleType.CENTER);
                searchIcon.setImageResource(R.drawable.smiles_inputsearch);
                ThemeBind.colorFilter(searchIcon, Theme.key_actionBarDefaultSubmenuItemIcon, resourcesProvider, PorterDuff.Mode.SRC_IN);
                searchLayout.addView(searchIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER_VERTICAL | Gravity.LEFT, 10, 0, 0, 0));
                EditTextCaption editText = new EditTextCaption(context, resourcesProvider);
                editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                editText.setInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                editText.setRawInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                ThemeBind.hintTextColor(editText, Theme.key_windowBackgroundWhiteGrayText3, resourcesProvider);
                ThemeBind.cursorColor(editText, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
                editText.setCursorSize(dp(19));
                editText.setCursorWidth(1.5f);
                editText.setHint(getString(R.string.Gift2ResaleFiltersSearch));
                ThemeBind.textColor(editText, Theme.key_actionBarDefaultSubmenuItem, resourcesProvider);
                editText.setBackground(null);
                searchLayout.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.LEFT, 43, 0, 8, 0));
                editText.addTextChangedListener(new TextWatcher() {
                    @Override
                    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override
                    public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    @Override
                    public void afterTextChanged(Editable s) {
                        query[0] = s.toString();
                        listView.adapter.update(true);
                    }
                });
                if (attributes.size() > 8) {
                    ie.addView(searchLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44));
                    ie.addGap();
                }
                if (!state.resaleList.notSelectedModelAttributes.isEmpty()) {
                    ie.add(R.drawable.msg_select, getString(R.string.SelectAll), () -> {
                        if (state.resaleList.notSelectedModelAttributes.isEmpty()) return;
                        state.resaleList.notSelectedModelAttributes.clear();
                        state.resaleList.reload();
                    });
                }
                ie.addView(listView);
                ie.show();
            });

            backdropButton = new Filter(context, resourcesProvider);
            backdropButton.setValue(getString(R.string.Gift2AttributeBackdrop));
            filtersContainer.addView(backdropButton, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
            backdropButton.setOnClickListener(v -> {
                if (state.resaleList.backdropAttributes.isEmpty()) return;
                final ItemOptions ie = ItemOptions.makeOptions(container, resourcesProvider, backdropButton, false, true)
                        .setDrawScrim(false)
                        .setOnTopOfScrim()
                        .translate(0, dp(-8))
                        .needsFocus();
                ie.setOnDismiss(() -> {
                    if (ie.actionBarPopupWindow != null) {
                        AndroidUtilities.hideKeyboard(ie.actionBarPopupWindow.getContentView());
                    }
                });

                final String[] query = new String[] { "" };
                final ArrayList<TLGen_StarGiftAttribute_starGiftAttributeBackdrop> attributes = new ArrayList<>(state.resaleList.backdropAttributes);
                Collections.sort(attributes, (a, b) -> {
                    final Integer aCount = state.resaleList.backdropAttributesCounter.get(a.backdrop_id);
                    final Integer bCount = state.resaleList.backdropAttributesCounter.get(b.backdrop_id);
                    if (aCount == null) return 1;
                    if (bCount == null) return -1;
                    return bCount - aCount;
                });
                final UniversalRecyclerView listView = new UniversalRecyclerView(context, currentAccount, 0, (items, adapter) -> {
                    final String q = query[0].toLowerCase(), tq = AndroidUtilities.translitSafe(q);
                    final boolean allSelected = state.resaleList.notSelectedBackdropAttributes.isEmpty();
                    for (TLGen_StarGiftAttribute_starGiftAttributeBackdrop attr : attributes) {
                        final boolean checked = !state.resaleList.notSelectedBackdropAttributes.contains(attr.backdrop_id);
                        if (TextUtils.isEmpty(q) || attr.name.toLowerCase().startsWith(q) || attr.name.toLowerCase().startsWith(tq) || attr.name.toLowerCase().contains(" " + q) || attr.name.toLowerCase().contains(" " + tq)) {
                            final Integer counter = state.resaleList.backdropAttributesCounter.get(attr.backdrop_id);
                            items.add(BackdropItem.Factory.asBackdrop(attr, counter == null ? 0 : counter, q).setChecked(!TextUtils.isEmpty(q) ? !allSelected && checked : checked));
                        }
                    }
                    if (items.isEmpty()) {
                        items.add(EmptyView.Factory.asEmptyView(getString(R.string.Gift2ResaleFiltersBackdropEmpty)));
                    }
                }, (item, view, position, x, y) -> {
                    final TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop = (TLGen_StarGiftAttribute_starGiftAttributeBackdrop) item.object;
                    final int backdrop_id = backdrop.backdrop_id;
                    final boolean checked = !state.resaleList.notSelectedBackdropAttributes.contains(backdrop_id);
                    if (checked) {
                        if (state.resaleList.notSelectedBackdropAttributes.isEmpty()) {
                            for (TLGen_StarGiftAttribute_starGiftAttributeBackdrop attr1 : state.resaleList.backdropAttributes) {
                                if (attr1.backdrop_id != backdrop_id) {
                                    state.resaleList.notSelectedBackdropAttributes.add(attr1.backdrop_id);
                                }
                            }
                        } else {
                            state.resaleList.notSelectedBackdropAttributes.add(backdrop_id);
                        }
                    } else {
                        state.resaleList.notSelectedBackdropAttributes.remove(backdrop_id);
                    }
                    state.resaleList.reload();
                    ie.dismiss();
                }, null, resourcesProvider) {
                    @Override
                    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                                Math.min((int) (AndroidUtilities.displaySize.y * 0.35f), MeasureSpec.getSize(heightMeasureSpec)),
                                MeasureSpec.getMode(heightMeasureSpec)
                        ));
                    }
                };
                listView.adapter.setApplyBackground(false);

                FrameLayout searchLayout = new FrameLayout(context);
                ImageView searchIcon = new ImageView(context);
                searchIcon.setScaleType(ImageView.ScaleType.CENTER);
                searchIcon.setImageResource(R.drawable.smiles_inputsearch);
                ThemeBind.colorFilter(searchIcon, Theme.key_actionBarDefaultSubmenuItemIcon, resourcesProvider, PorterDuff.Mode.SRC_IN);
                searchLayout.addView(searchIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER_VERTICAL | Gravity.LEFT, 10, 0, 0, 0));
                EditTextCaption editText = new EditTextCaption(context, resourcesProvider);
                editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                editText.setInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                editText.setRawInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                ThemeBind.hintTextColor(editText, Theme.key_windowBackgroundWhiteGrayText3, resourcesProvider);
                ThemeBind.cursorColor(editText, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
                editText.setCursorSize(dp(19));
                editText.setCursorWidth(1.5f);
                editText.setHint(getString(R.string.Gift2ResaleFiltersSearch));
                ThemeBind.textColor(editText, Theme.key_actionBarDefaultSubmenuItem, resourcesProvider);
                editText.setBackground(null);
                searchLayout.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.LEFT, 43, 0, 8, 0));
                editText.addTextChangedListener(new TextWatcher() {
                    @Override
                    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override
                    public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    @Override
                    public void afterTextChanged(Editable s) {
                        query[0] = s.toString();
                        listView.adapter.update(true);
                    }
                });
                if (attributes.size() > 8) {
                    ie.addView(searchLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44));
                    ie.addGap();
                }
                if (!state.resaleList.notSelectedBackdropAttributes.isEmpty()) {
                    ie.add(R.drawable.msg_select, getString(R.string.SelectAll), () -> {
                        if (state.resaleList.notSelectedBackdropAttributes.isEmpty()) return;
                        state.resaleList.notSelectedBackdropAttributes.clear();
                        state.resaleList.reload();
                    });
                }
                ie.addView(listView);
                ie.show();
            });

            patternButton = new Filter(context, resourcesProvider);
            patternButton.setValue(getString(R.string.Gift2AttributeSymbol));
            filtersContainer.addView(patternButton, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            patternButton.setOnClickListener(v -> {
                if (state.resaleList.patternAttributes.isEmpty()) return;
                final ItemOptions ie = ItemOptions.makeOptions(container, resourcesProvider, patternButton, false, true)
                        .setDrawScrim(false)
                        .setOnTopOfScrim()
                        .translate(0, dp(-8))
                        .needsFocus();
                ie.setOnDismiss(() -> {
                    if (ie.actionBarPopupWindow != null) {
                        AndroidUtilities.hideKeyboard(ie.actionBarPopupWindow.getContentView());
                    }
                });

                final String[] query = new String[] { "" };
                final ArrayList<TLGen_StarGiftAttribute_starGiftAttributePattern> attributes = new ArrayList<>(state.resaleList.patternAttributes);
                Collections.sort(attributes, (a, b) -> {
                    final Integer aCount = state.resaleList.patternAttributesCounter.get(a.document.id);
                    final Integer bCount = state.resaleList.patternAttributesCounter.get(b.document.id);
                    if (aCount == null) return 1;
                    if (bCount == null) return -1;
                    return bCount - aCount;
                });
                final UniversalRecyclerView listView = new UniversalRecyclerView(context, currentAccount, 0, (items, adapter) -> {
                    final String q = query[0].toLowerCase(), tq = AndroidUtilities.translitSafe(q);
                    final boolean allSelected = state.resaleList.notSelectedPatternAttributes.isEmpty();
                    for (TLGen_StarGiftAttribute_starGiftAttributePattern attr : attributes) {
                        final boolean checked = !state.resaleList.notSelectedPatternAttributes.contains(attr.document.id);
                        if (TextUtils.isEmpty(q) || attr.name.toLowerCase().startsWith(q) || attr.name.toLowerCase().startsWith(tq) || attr.name.toLowerCase().contains(" " + q) || attr.name.toLowerCase().contains(" " + tq)) {
                            final Integer counter = state.resaleList.patternAttributesCounter.get(attr.document.id);
                            items.add(PatternItem.Factory.asPattern(attr, counter == null ? 0 : counter, q).setChecked(!TextUtils.isEmpty(q) ? !allSelected && checked : checked));
                        }
                    }
                    if (items.isEmpty()) {
                        items.add(EmptyView.Factory.asEmptyView(getString(R.string.Gift2ResaleFiltersSymbolEmpty)));
                    }
                }, (item, view, position, x, y) -> {
                    final TLGen_StarGiftAttribute_starGiftAttributePattern pattern = (TLGen_StarGiftAttribute_starGiftAttributePattern) item.object;
                    final long document_id = pattern.document.id;
                    final boolean checked = !state.resaleList.notSelectedPatternAttributes.contains(document_id);
                    if (checked) {
                        if (state.resaleList.notSelectedPatternAttributes.isEmpty()) {
                            for (TLGen_StarGiftAttribute_starGiftAttributePattern attr1 : state.resaleList.patternAttributes) {
                                if (attr1.document.id != document_id) {
                                    state.resaleList.notSelectedPatternAttributes.add(attr1.document.id);
                                }
                            }
                        } else {
                            state.resaleList.notSelectedPatternAttributes.add(document_id);
                        }
                    } else {
                        state.resaleList.notSelectedPatternAttributes.remove(document_id);
                    }
                    state.resaleList.reload();
                    ie.dismiss();
                }, null, resourcesProvider) {
                    @Override
                    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                                Math.min((int) (AndroidUtilities.displaySize.y * 0.35f), MeasureSpec.getSize(heightMeasureSpec)),
                                MeasureSpec.getMode(heightMeasureSpec)
                        ));
                    }
                };
                listView.adapter.setApplyBackground(false);

                FrameLayout searchLayout = new FrameLayout(context);
                ImageView searchIcon = new ImageView(context);
                searchIcon.setScaleType(ImageView.ScaleType.CENTER);
                searchIcon.setImageResource(R.drawable.smiles_inputsearch);
                ThemeBind.colorFilter(searchIcon, Theme.key_actionBarDefaultSubmenuItemIcon, resourcesProvider, PorterDuff.Mode.SRC_IN);
                searchLayout.addView(searchIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER_VERTICAL | Gravity.LEFT, 10, 0, 0, 0));
                EditTextCaption editText = new EditTextCaption(context, resourcesProvider);
                editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                editText.setInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                editText.setRawInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                ThemeBind.hintTextColor(editText, Theme.key_windowBackgroundWhiteGrayText3, resourcesProvider);
                ThemeBind.cursorColor(editText, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
                editText.setCursorSize(dp(19));
                editText.setCursorWidth(1.5f);
                editText.setHint(getString(R.string.Gift2ResaleFiltersSearch));
                ThemeBind.textColor(editText, Theme.key_actionBarDefaultSubmenuItem, resourcesProvider);
                editText.setBackground(null);
                searchLayout.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.LEFT, 43, 0, 8, 0));
                editText.addTextChangedListener(new TextWatcher() {
                    @Override
                    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override
                    public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    @Override
                    public void afterTextChanged(Editable s) {
                        query[0] = s.toString();
                        listView.adapter.update(true);
                    }
                });
                if (attributes.size() > 8) {
                    ie.addView(searchLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44));
                    ie.addGap();
                }
                if (!state.resaleList.notSelectedPatternAttributes.isEmpty()) {
                    ie.add(R.drawable.msg_select, getString(R.string.SelectAll), () -> {
                        if (state.resaleList.notSelectedPatternAttributes.isEmpty()) return;
                        state.resaleList.notSelectedPatternAttributes.clear();
                        state.resaleList.reload();
                    });
                }
                ie.addView(listView);
                ie.show();
            });

            final GridLayoutManager layoutManager = new GridLayoutManager(getContext(), 3);
            layoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
                @Override
                public int getSpanSize(int position) {
                    final UItem item = adapter.getItem(position - 1);
                    if (item == null || item.spanCount == UItem.MAX_SPAN_COUNT) return 3;
                    return item.spanCount;
                }
            });
            recyclerListView.setLayoutManager(layoutManager);
            recyclerListView.setOnItemClickListener((view, position, x, y) -> {
                final UItem item = adapter.getItem(position - 1);
                if (item == null) return;
                if (item.object instanceof TL_stars.StarGift) {
                    final TL_stars.StarGift gift = (TL_stars.StarGift) item.object;
                    final boolean resale = item.red;

                    if (!TextUtils.isEmpty(gift.gift_address) && willBeFirst && !MessagesController.getInstance(currentAccount).config.stargiftsCraftMintedFirstSource.get()) {
                        new AlertDialog.Builder(getContext(), resourcesProvider)
                            .setTitle(getString(R.string.GiftCraftCantChooseFirstTitle))
                            .setMessage(getString(R.string.GiftCraftCantChooseFirst))
                            .setPositiveButton(getString(R.string.OK), null)
                            .show();
                        return;
                    }

                    if (resale && gift instanceof TL_stars.TL_starGiftUnique) {
                        buyGift((TL_stars.TL_starGiftUnique) item.object);
                        return;
                    } else if (!resale) {
                        TLGen_SavedStarGift savedStarGift = null;
                        for (final TLGen_SavedStarGift savedGift : state.list.gifts) {
                            if (savedGift.gift == gift) {
                                savedStarGift = savedGift;
                                break;
                            }
                        }
                        if (savedStarGift != null && savedStarGift.can_craft_at > 0) {
                            final int now = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
                            if (savedStarGift.can_craft_at > now) {
                                new AlertDialog.Builder(getContext())
                                    .setTitle(getString(R.string.GiftCraftUnavailableTitle))
                                    .setMessage(AndroidUtilities.replaceTags(formatString(R.string.GiftCraftUnavailableTextTime, LocaleController.formatDateTime(savedStarGift.can_craft_at, true))))
                                    .setPositiveButton(getString(R.string.OK), null)
                                    .show();
                                return;
                            }
                        }
                    }
                    onSelect.run(gift);
                    dismiss();
                }
            });
            recyclerListView.setPadding(backgroundPaddingLeft + dp(8), 0, backgroundPaddingLeft + dp(8), 0);
            recyclerListView.setOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    onScroll();
                }
            });

            DefaultItemAnimator itemAnimator = new DefaultItemAnimator();
            itemAnimator.setSupportsChangeAnimations(false);
            itemAnimator.setDelayAnimations(false);
            itemAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            itemAnimator.setDurations(350);
            recyclerListView.setItemAnimator(itemAnimator);
            recyclerListView.setItemSelectorColorProvider(position -> 0);

            actionView = new StarGiftSheet.ActionView(context);
            actionView.setPadding(dp(20), dp(9));
            actionView.setRoundRadius(dp(22));
            actionView.setFullRect(true);
            actionView.prepareBlur(null);
            actionView.setPivotY(0);
            container.addView(actionView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.FILL_HORIZONTAL));

            adapter.update(false);

            state.listen(() -> {
                adapter.update(true);
                AndroidUtilities.runOnUIThread(this::onScroll, 150);
            });
        }

        private void onScroll() {
            boolean visibleListLoading = false, visibleResaleLoading = false;
            for (int i = 0; i < recyclerListView.getChildCount(); ++i) {
                final View child = recyclerListView.getChildAt(i);
                if (child instanceof FlickerLoadingView) {
                    final int position = recyclerListView.getChildAdapterPosition(child) - 1;
                    if (position < 0) continue;
                    final UItem item = adapter.getItem(position);
                    if (item != null) {
                        if (item.id < 10) {
                            visibleListLoading = true;
                        } else {
                            visibleResaleLoading = true;
                        }
                    }
                }
            }
            if (visibleListLoading) {
                state.list.load();
            }
            if (visibleResaleLoading) {
                state.resaleList.load();
            }
        }

        private void buyGift(TL_stars.TL_starGiftUnique gift) {
            if (OnchainGiftSale.isOnchainLot(gift)) {
                buyOnchain(gift);
                return;
            }
            final AlertDialog progressDialog = new AlertDialog(getContext(), AlertDialog.ALERT_TYPE_SPINNER);
            progressDialog.showDelayed(400);
            final long to = UserConfig.getInstance(currentAccount).getClientUserId();
            final AmountUtils.Currency currency = gift.resale_ton_only ? AmountUtils.Currency.TON : AmountUtils.Currency.STARS;
            StarsController.getInstance(currentAccount, currency).getResellingGiftForm(gift, to, form -> {
                progressDialog.dismiss();
                if (form == null) return;
                final StarGiftSheet.PaymentFormState initial = new StarGiftSheet.PaymentFormState(currency, form);

                new StarGiftSheet.ResaleBuyTransferAlert(getContext(), resourcesProvider, gift, initial, currentAccount, to, gift.title + " #" + LocaleController.formatNumber(gift.num, ','), true, (state, progress) -> {
                    progress.init();
                    StarsController.getInstance(currentAccount, state.currency).buyResellingGift(state.form, gift, to, (status, err) -> {
                        progress.end();
                        if (status) {
                            // bought: no longer a lot on sale
                            SelectGiftSheet.this.state.resaleList.removeGift(gift);
                            if (onSelect != null) {
                                onSelect.run(gift);
                            }
                            dismiss();
                        }
                    });
                }).show();
            });
        }

        @Override
        public void onSheetTop(float top) {
            final float ty = top + containerView.getY() - actionView.getMeasuredHeight();
            float s = 1.0f - clamp01(Math.max(0, -ty + dp(8)) / actionView.getMeasuredHeight());
            final float halfHeight = container.getHeight() / 2.0f;
            if (ty > halfHeight) {
                s = Math.min(s, Utilities.clamp01(1.0f - (ty - halfHeight) / dpf2(128)));
            }

            actionView.setScaleX(s);
            actionView.setScaleY(s);
            actionView.setAlpha(ilerp(s, 0.5f, 1.0f));
            actionView.setTranslationY(ty);
        }

        /**
         * An on-chain lot is paid from the wallet and goes through on chain later: it is picked once the purchase is
         * sent ({@link #setOnSelectPending}), whose returned callback is told whether it went through.
         */
        private void buyOnchain(TL_stars.TL_starGiftUnique gift) {
            if (buyingOnchain) return;
            if (!MessagesController.getInstance(currentAccount).config.walletAvailable.get()) {
                // paid for only from the built-in wallet: the screen about it, over the sheets that opened the picker
                dismiss();
                if (onNoWallet != null) onNoWallet.run();
                return;
            }
            final AlertDialog progressDialog = new AlertDialog(getContext(), AlertDialog.ALERT_TYPE_SPINNER);
            final Utilities.Callback<Boolean>[] outcome = new Utilities.Callback[1];
            OnchainGiftSale.buy(getContext(), currentAccount, gift, 0, null, true, resourcesProvider, loading -> {
                buyingOnchain = loading;
                if (loading) progressDialog.showDelayed(400);
                else progressDialog.dismiss();
            }, BulletinFactory.of(container, resourcesProvider), () -> {
                if (onSelectPending != null) outcome[0] = onSelectPending.run(gift);
                dismiss();
            }, () -> {
                state.resaleList.removeGift(gift);
                if (outcome[0] != null) outcome[0].run(true);
            }, () -> {
                if (outcome[0] != null) outcome[0].run(false);
            }, resultBulletins);
        }

        private boolean buyingOnchain;
        private Utilities.Callback0Return<BulletinFactory> resultBulletins;
        /** Where the toasts about an on-chain purchase go once the picker has closed: see {@link OnchainGiftSale#buy}. */
        public SelectGiftSheet setResultBulletins(Utilities.Callback0Return<BulletinFactory> resultBulletins) {
            this.resultBulletins = resultBulletins;
            return this;
        }

        private Runnable onNoWallet;
        public SelectGiftSheet setOnNoWallet(Runnable onNoWallet) {
            this.onNoWallet = onNoWallet;
            return this;
        }

        private Utilities.Callback<TL_stars.StarGift> onSelect;
        public SelectGiftSheet setOnSelect(Utilities.Callback<TL_stars.StarGift> onSelect) {
            this.onSelect = onSelect;
            return this;
        }

        private Utilities.CallbackReturn<TL_stars.StarGift, Utilities.Callback<Boolean>> onSelectPending;
        public SelectGiftSheet setOnSelectPending(Utilities.CallbackReturn<TL_stars.StarGift, Utilities.Callback<Boolean>> onSelectPending) {
            this.onSelectPending = onSelectPending;
            return this;
        }

        private HashSet<Long> without = new HashSet<>();
        public SelectGiftSheet without(HashSet<Long> ids) {
            without.addAll(ids);
            updateList(false);
            return this;
        }

        private boolean willBeFirst;
        public SelectGiftSheet setWillBeFirst(boolean willBeFirst) {
            this.willBeFirst = willBeFirst;
            return this;
        }

        public SelectGiftSheet setActionText(CharSequence text) {
            actionView.set(text);
            return this;
        }

        private void updateList(boolean first) {
            adapter.update(true);
        }

        @Override
        protected CharSequence getTitle() {
            if (collectionName != null) {
                return collectionName;
            }
            return getString(R.string.GiftCraftSelectTitle);
        }

        private UniversalAdapter adapter;
        @Override
        protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
            return adapter = new UniversalAdapter(listView, getContext(), currentAccount, 0, this::fillItems, resourcesProvider) {
                @NonNull
                @Override
                public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                    if (viewType == UniversalAdapter.VIEW_TYPE_HEADER) {
                        final HeaderCell cell = new HeaderCell(getContext(), Theme.key_windowBackgroundWhiteBlueHeader, 21 - 8, 12, 4, false, resourcesProvider);
                        return new RecyclerListView.Holder(cell);
                    } else if (viewType == UniversalAdapter.VIEW_TYPE_ANIMATED_HEADER) {
                        final HeaderCell cell = new HeaderCell(getContext(), Theme.key_windowBackgroundWhiteBlueHeader, 21 - 8, 12, 4, false, true, resourcesProvider);
                        return new RecyclerListView.Holder(cell);
                    }
                    return super.onCreateViewHolder(parent, viewType);
                }
            };
        }

        private boolean hadResaleGifts;
        private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            if (state == null || state.list == null || state.resaleList == null) return;

            final int now = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
            items.add(UItem.asHeader(-1, getString(R.string.GiftCraftSelectYour)));
            boolean giftsEmpty = true;
            int count = 0;
            for (final TL_stars.TL_starGiftUnique gift : state.walletGifts()) {
                if (without.contains(gift.id)) continue;
                items.add(GiftSheet.GiftCell.Factory.asStarGift(0, gift, false, true, false, false, true));
                giftsEmpty = false;
                count++;
            }
            for (final TLGen_SavedStarGift gift : state.list.gifts) {
                if (without.contains(gift.gift.id)) continue;
                // an on-chain lot's NFT is in the sale contract: the server refuses to craft from it
                if (OnchainGiftSale.isOnchainLot(gift.gift)) continue;
                final boolean canCraft = gift.can_craft_at <= now;
                items.add(GiftSheet.GiftCell.Factory.asStarGift(0, gift.gift, false, true, false, false, true).setEnabled(canCraft));
                giftsEmpty = false;
                count++;
            }
            if (state.list.loading || !state.list.endReached) {
                int rowOffset = 3 - (count % 3);
                int loadCount = rowOffset + 3;

                for (int i = 0; i < loadCount; ++i) {
                    items.add(UItem.asFlicker(1 + (i - (count % 3)), FlickerLoadingView.STAR_GIFT_SELECT).setSpanCount(1));
                }
            } else if (giftsEmpty) {
                items.add(UItem.asCenterShadow(getString(R.string.GiftCraftSelectYourEmpty)));
            }
            if (state.resaleList.getTotalCount() > 0 || hadResaleGifts) {
                hadResaleGifts = true;
                items.add(UItem.asAnimatedHeader(-2, getString(R.string.GiftCraftSelectResale)));
                if (filterScrollView != null) {
                    items.add(UItem.asCustom(-3, filterScrollView));
                }
                for (final TL_stars.TL_starGiftUnique gift : state.resaleList.gifts) {
                    // the user's own lot isn't bought from oneself
                    if (gift.my_sale) continue;
                    items.add(GiftSheet.GiftCell.Factory.asStarGift(0, gift, false, true, false, true, true));
                }
                if (state.resaleList.loading || !state.resaleList.endReached) {
                    items.add(UItem.asFlicker(10 + 0, FlickerLoadingView.STAR_GIFT_SELECT).setSpanCount(1));
                    items.add(UItem.asFlicker(10 + 1, FlickerLoadingView.STAR_GIFT_SELECT).setSpanCount(1));
                    items.add(UItem.asFlicker(10 + 2, FlickerLoadingView.STAR_GIFT_SELECT).setSpanCount(1));

                    items.add(UItem.asFlicker(10 + 3, FlickerLoadingView.STAR_GIFT_SELECT).setSpanCount(1));
                    items.add(UItem.asFlicker(10 + 4, FlickerLoadingView.STAR_GIFT_SELECT).setSpanCount(1));
                    items.add(UItem.asFlicker(10 + 5, FlickerLoadingView.STAR_GIFT_SELECT).setSpanCount(1));
                }
            }
        }
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }
}
