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
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.annotation.SuppressLint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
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
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.GlassPillMenuHost;
import org.telegram.ui.ActionBar.SimpleActionBar;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.SimpleActionBarMenuItem;
import org.telegram.ui.ActionBar.SimpleActionBarMenuOverlay;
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
import org.telegram.ui.Components.FragmentFloatingButton;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.LoadingSpan;
import org.telegram.ui.Components.RLottieDrawable;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.SizeNotifierFrameLayout;
import org.telegram.ui.Components.TypefaceSpan;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.utils.glass.source.GlassSourceCrossfade;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stars.StarGiftSheet;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.Stars.StarsIntroActivity;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;

import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;

public class ResaleGiftsFragment extends BaseFragment implements FactorAnimator.Target {
    private static final int ANIMATOR_ID_CLEAR_FILTERS_BUTTON_VISIBLE = 0;

            private final BoolAnimator animatorClearFiltersButtonVisible = new BoolAnimator(
        ANIMATOR_ID_CLEAR_FILTERS_BUTTON_VISIBLE, this, CubicBezierInterpolator.EASE_OUT_QUINT, 380);

    private final long dialogId;
    private final long gift_id;
    private final String gift_name;
    private final ResaleGiftsList list;

    public ResaleGiftsFragment(long dialogId, String gift_name, long gift_id, Theme.ResourcesProvider resourcesProvider) {
        this.dialogId = dialogId;
        this.gift_name = gift_name;
        this.gift_id = gift_id;
        this.resourceProvider = resourcesProvider;
        list = new ResaleGiftsList(currentAccount, gift_id, this::updateList).forRecipient(dialogId);
        list.load();
    }



    private Utilities.Callback<Boolean> closeParentSheet;
    public ResaleGiftsFragment setCloseParentSheet(Utilities.Callback<Boolean>  closeParentSheet) {
        this.closeParentSheet = closeParentSheet;
        return this;
    }

    private UniversalRecyclerView listView;
    private View listTopOverlay;
    private FrameLayout clearFiltersContainer;
    private FrameLayout onlyStarsContainer;
    private TextView clearFiltersButton;
    private LargeEmptyView emptyView;
    private boolean emptyViewVisible;

    private HorizontalScrollView filterScrollView;
    private LinearLayout filtersContainer;
    private Filter collectionsButton;
    private Filter sortButton;
    private Filter modelButton;
    private SimpleActionBarMenuItem searchItem;
    private String pendingQuery;
    private final Runnable applyQuery = () -> {
        if (ResaleGiftsFragment.this.list != null) ResaleGiftsFragment.this.list.setQuery(pendingQuery);
    };
    private Filter backdropButton;
    private Filter patternButton;

    private FireworksOverlay fireworksOverlay;

    private int insetTop;
    private int insetBottom;
    /** How far the filters go up out of sight while hidden, with the list under them. */
    private float filtersHiddenFactor;

    /** The filters' row on glass pills under the header, like its buttons. */
    private static final int FILTER_HEIGHT_DP = 40;
    /** The list's side margins around the gift cards. */
    private static final float LIST_SIDE_DP = 7.33f;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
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
        updateTitle();
        updateSubtitle();
        StarsController.getInstance(currentAccount).loadStarGifts();

        // the search goes over the picked collections: the names of the collections and of the attributes. It opens
        // from a pill of the filters' row: a header button would squeeze the title next to the balance
        final SimpleActionBarMenu menu = simpleActionBar.createMenu();
        searchItem = menu.addItem(0, R.drawable.outline_header_search);
        searchItem.setVisibility(View.GONE);
        searchItem.setIsSearchField(true).setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
            @Override
            public void onSearchExpand() {
                setSearchPillShown(false);
            }

            @Override
            public void onSearchCollapse() {
                setSearchPillShown(true);
                AndroidUtilities.cancelRunOnUIThread(applyQuery);
                pendingQuery = null;
                list.setQuery(null);
            }

            @Override
            public void onTextChanged(android.widget.EditText editText) {
                pendingQuery = editText.getText().toString();
                AndroidUtilities.cancelRunOnUIThread(applyQuery);
                AndroidUtilities.runOnUIThread(applyQuery, 350);
            }
        });
        searchItem.setSearchFieldHint(getString(R.string.Gift2ResaleSearchHint));

        final SizeNotifierFrameLayout fragmentView = new SizeNotifierFrameLayout(context);
        ThemeBind.backgroundColor(fragmentView, Theme.key_windowBackgroundGray, getResourceProvider());
        this.fragmentView = fragmentView;

        final BaseFragmentSimpleGlass glass = getBaseSimpleGlass();

        listView = new UniversalRecyclerView(this, this::fillItems, this::onItemClick, this::onItemLongClick) {
            @Override
            public Integer getSelectorColor(int position) {
                return 0;
            }
        };
        listView.adapter.setApplyBackground(false);
        listView.setSpanCount(3);
        listView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (isLoadingVisible()) {
                    list.load();
                }
            }
        });
        fragmentView.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));

        emptyView = new LargeEmptyView(context, v -> {
            final boolean nothingToReset = list.notSelectedBackdropAttributes.isEmpty() && list.notSelectedModelAttributes.isEmpty() && list.notSelectedPatternAttributes.isEmpty() && !list.hasListingFilters()
                && TextUtils.isEmpty(list.getQuery());
            if (simpleActionBar.isSearchFieldVisible()) {
                // the query is a filter too; closing the search drops it
                AndroidUtilities.cancelRunOnUIThread(applyQuery);
                pendingQuery = null;
                simpleActionBar.closeSearchField();
            }
            list.setQuery(null);
            list.notSelectedBackdropAttributes.clear();
            list.notSelectedModelAttributes.clear();
            list.notSelectedPatternAttributes.clear();
            if (nothingToReset) {
                // the sources picked when the catalog opens are what is empty: all the shown ones instead, or a source
                // that is shown but not picked by default ("For Grams" next to the default Stars) can't be reached
                list.pickAllListingFilters();
            } else {
                list.clearListingFilters();
            }
            if (onlyStarsCheckbox != null) {
                onlyStarsCheckbox.setChecked(list.isStarsOnly(), true);
            }
            list.reload();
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
        listTopOverlay.setBackground(glass.createActionBarFadeDrawable(listTopOverlay));
        simpleActionBar.setBackground(null);

        final BalancePill balanceView = new BalancePill(context, currentAccount, resourceProvider);
        balanceView.setBackground(glass.factory.create(balanceView)
            .setColorProvider(BlurredBackgroundProviderImpl.simpleActionBar(resourceProvider))
            .setRadius(dp(23))
            .setPadding(dp(BalancePill.GLASS_PADDING_DP)));
        ScaleStateListAnimator.apply(balanceView);
        balanceView.setOnClickListener(v -> {
            if (simpleActionBar.isSearchFieldVisible()) return;
            final ItemOptions options = ItemOptions.makeOptions(this, balanceView);
            balanceView.open(options, this::presentFragment, () -> showPillMenu(balanceView, balanceView.getContent(), false, options));
        });
        balanceView.setOnWidthChanged(width -> simpleActionBar.setTitleMinSideInset(width + dp(6)));
        simpleActionBar.addView(balanceView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 46 + BalancePill.GLASS_PADDING_DP * 2, Gravity.RIGHT));
        // the search's close button grows out of the balance
        simpleActionBar.setSearchCloseAnchor(balanceView);

        filterGlassColors = BlurredBackgroundProviderImpl.simpleActionBar(resourceProvider);
        filtersContainer = new LinearLayout(context);
        filtersContainer.setOrientation(LinearLayout.HORIZONTAL);
        filtersContainer.setClipChildren(false);

        filterScrollView = new HorizontalScrollView(context);
        filterScrollView.setHorizontalScrollBarEnabled(false);
        filterScrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        filterScrollView.addView(filtersContainer);
        filterScrollView.setClipChildren(false);
        fragmentView.addView(filterScrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, FILTER_HEIGHT_DP + Filter.GLASS_PADDING_DP * 2, Gravity.TOP | Gravity.FILL_HORIZONTAL));


        final LinearLayout checkboxLayout = new LinearLayout(context);
        checkboxLayout.setPadding(dp(4), 0, dp(15), 0);
        checkboxLayout.setOrientation(LinearLayout.HORIZONTAL);

        final CheckBox2 checkbox = new CheckBox2(context, 24, resourceProvider);
        onlyStarsCheckbox = checkbox;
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
        checkboxTextView.setText(LocaleController.getString(R.string.GiftResaleStarsOnly));
        checkboxLayout.addView(checkboxTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 9, 0, 0, 0));
        checkboxLayout.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(FILTER_HEIGHT_DP / 2f), 0, Theme.multAlpha(getThemedColor(Theme.key_featuredStickers_addButton), 0.10f)));
        onlyStarsCheckboxLayout = checkboxLayout;


        onlyStarsContainer = new FrameLayout(context);
        onlyStarsContainer.setPadding(dp(8), dp(8), dp(8), dp(8));
        onlyStarsContainer.setBackground(glass.factory.create(onlyStarsContainer)
            .setColorProvider(BlurredBackgroundProviderImpl.simpleActionBar(resourceProvider))
            .setPadding(dp(8))
            .setRadius(dp(FILTER_HEIGHT_DP / 2f)));
        onlyStarsContainer.setOnClickListener(v -> {
            if (list != null) {
                if (list.isStarsOnly()) {
                    // all the shown sources: those picked when the catalog opens may be Stars alone again
                    list.setListingFilters(true, true, true);
                } else {
                    list.setListingFilters(true, false, false);
                }
                checkbox.setChecked(list.isStarsOnly(), true);
            }
        });
        onlyStarsContainer.addView(checkboxLayout, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT));
        ScaleStateListAnimator.apply(onlyStarsContainer, 0.04f, 1.5f);
        fragmentView.addView(onlyStarsContainer, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, FILTER_HEIGHT_DP + 8 + 8, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM));
        // "Stars only" means something only next to another shown source
        if (!list.canFilterStars() || !list.canFilterTon() && !list.canFilterFragment()) {
            onlyStarsContainer.setVisibility(View.GONE);
        }



        clearFiltersContainer = new FrameLayout(context);
        clearFiltersContainer.setPadding(dp(8), dp(8), dp(8), dp(8));
        clearFiltersContainer.setBackground(glass.factory.create(clearFiltersContainer)
            .setColorProvider(BlurredBackgroundProviderImpl.simpleActionBar(resourceProvider))
            .setPadding(dp(8))
            .setRadius(dp(22)));
        fragmentView.addView(clearFiltersContainer, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 44 + 8 + 8, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM));

        clearFiltersButton = new TextView(context);
        SpannableStringBuilder sb = new SpannableStringBuilder("x");
        sb.setSpan(new ColoredImageSpan(R.drawable.msg_clearcache), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(" ").append(getString(R.string.Gift2ResaleFiltersClear));
        clearFiltersButton.setText(sb);
        ThemeBind.textColor(clearFiltersButton, Theme.key_featuredStickers_addButton, getResourceProvider());
        clearFiltersButton.setTypeface(AndroidUtilities.bold());
        clearFiltersButton.setPadding(dp(20), 0, dp(20), 0);
        clearFiltersButton.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(22), 0, Theme.multAlpha(getThemedColor(Theme.key_featuredStickers_addButton), 0.10f)));
        clearFiltersButton.setGravity(Gravity.CENTER);
        clearFiltersContainer.setOnClickListener(v -> {
            list.notSelectedBackdropAttributes.clear();
            list.notSelectedModelAttributes.clear();
            list.notSelectedPatternAttributes.clear();
            list.reload();
        });
        clearFiltersContainer.addView(clearFiltersButton, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT));
        clearFiltersContainer.setVisibility(View.GONE);
        ScaleStateListAnimator.apply(clearFiltersContainer, 0.05f, 1.5f);

        onInsets(0, 0, 0, 0);


        addSearchPill(context);

        collectionsButton = new Filter(context, resourceProvider, true);
        addFilterPill(collectionsButton, false);
        collectionsButton.setOnClickListener(v -> {
            if (!filtersShown) return;
            showCollectionsMenu();
        });
        updateCollectionsButton();

        sortButton = new Filter(context, resourceProvider, true);
        sortButton.setSorting(list.getSorting());
        addFilterPill(sortButton, false);
        sortButton.setOnClickListener(v -> {
            if (!filtersShown) return;
            final ItemOptions options = ItemOptions.makeOptions(this, sortButton)
                .add(R.drawable.menu_sort_value, getString(ResaleGiftsList.Sorting.BY_PRICE.buttonStringResId), () -> {
                    list.setSorting(ResaleGiftsList.Sorting.BY_PRICE);
                })
                .add(R.drawable.menu_sort_date, getString(ResaleGiftsList.Sorting.BY_DATE.buttonStringResId), () -> {
                    list.setSorting(ResaleGiftsList.Sorting.BY_DATE);
                })
                .add(R.drawable.menu_sort_number, getString(ResaleGiftsList.Sorting.BY_NUMBER.buttonStringResId), () -> {
                    list.setSorting(ResaleGiftsList.Sorting.BY_NUMBER);
                });
            // a single shown source can't be unpicked: nothing to choose then
            final int sources = (list.canFilterTon() ? 1 : 0) + (list.canFilterStars() ? 1 : 0) + (list.canFilterFragment() ? 1 : 0);
            if (sources > 1) {
                options.addGap();
            }
            final ActionBarMenuSubItem[] checks = new ActionBarMenuSubItem[4];
            // several filters are often picked at once: a filter toggles in place, the menu stays open
            final Runnable updateChecks = () -> {
                options.dontDismiss();
                checkbox.setChecked(list.isStarsOnly(), true);
                if (checks[1] != null) checks[1].setChecked(list.starsOnly);
                if (checks[2] != null) checks[2].setChecked(list.tonOnly);
                if (checks[3] != null) checks[3].setChecked(list.fragmentOnly);
            };
            // the sources in this order: For Grams, For Stars, From Fragment, each shown by appConfig; one always stays picked
            if (sources > 1 && list.canFilterTon()) {
                options.addChecked(list.tonOnly, getString(R.string.GiftResaleFilterForTon), () -> {
                    list.setListingFilters(list.starsOnly, !list.tonOnly, list.fragmentOnly);
                    updateChecks.run();
                });
                checks[2] = options.getLast();
            }
            if (sources > 1 && list.canFilterStars()) {
                options.addChecked(list.starsOnly, getString(R.string.GiftResaleFilterForStars), () -> {
                    list.setListingFilters(!list.starsOnly, list.tonOnly, list.fragmentOnly);
                    updateChecks.run();
                });
                checks[1] = options.getLast();
            }
            if (sources > 1 && list.canFilterFragment()) {
                options.addChecked(list.fragmentOnly, getString(R.string.GiftResaleFilterFromFragment), () -> {
                    list.setListingFilters(list.starsOnly, list.tonOnly, !list.fragmentOnly);
                    updateChecks.run();
                });
                checks[3] = options.getLast();
            }
            options
                .setDrawScrim(false)
                .setOnTopOfScrim()
                .translate(0, dp(-8));
            showFilterMenu(sortButton, options);
        });

        modelButton = new Filter(context, resourceProvider, true);
        modelButton.setValue(getString(R.string.Gift2AttributeModel));
        addFilterPill(modelButton, false);
        modelButton.setOnClickListener(v -> {
            if (!filtersShown) return;
            if (list.modelAttributes.isEmpty()) return;
            final ItemOptions ie = ItemOptions.makeOptions(this, modelButton, false, true)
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
            final ArrayList<TL_stars.starGiftAttributeModel> attributes = new ArrayList<>(list.modelAttributes);
            Collections.sort(attributes, (a, b) -> {
                final Integer aCount = list.modelAttributesCounter.get(a.document.id);
                final Integer bCount = list.modelAttributesCounter.get(b.document.id);
                if (aCount == null) return 1;
                if (bCount == null) return -1;
                return bCount - aCount;
            });
            // several values are often picked at once: a click toggles in place, the menu stays open
            final UniversalRecyclerView[] listViewRef = new UniversalRecyclerView[1];
            final UniversalRecyclerView listView = new UniversalRecyclerView(this, (items, adapter) -> {
                final String q = query[0].toLowerCase(), tq = AndroidUtilities.translitSafe(q);
                final boolean allSelected = list.notSelectedModelAttributes.isEmpty();
                for (TL_stars.starGiftAttributeModel attr : attributes) {
                    final boolean checked = !list.notSelectedModelAttributes.contains(attr.document.id);
                    if (TextUtils.isEmpty(q) || attr.name.toLowerCase().startsWith(q) || attr.name.toLowerCase().startsWith(tq) || attr.name.toLowerCase().contains(" " + q) || attr.name.toLowerCase().contains(" " + tq)) {
                        final Integer counter = list.modelAttributesCounter.get(attr.document.id);
                        items.add(ModelItem.Factory.asModel(attr, counter == null ? 0 : counter, q).setChecked(!TextUtils.isEmpty(q) ? !allSelected && checked : checked));
                    }
                }
                if (items.isEmpty()) {
                    items.add(EmptyView.Factory.asEmptyView(getString(R.string.Gift2ResaleFiltersModelEmpty)));
                }
            }, (item, view, position, x, y) -> {
                final TL_stars.starGiftAttributeModel pattern = (TL_stars.starGiftAttributeModel) item.object;
                final long document_id = pattern.document.id;
                final boolean checked = !list.notSelectedModelAttributes.contains(document_id);
                if (checked) {
                    if (list.notSelectedModelAttributes.isEmpty()) {
                        for (TL_stars.starGiftAttributeModel attr1 : list.modelAttributes) {
                            if (attr1.document.id != document_id) {
                                list.notSelectedModelAttributes.add(attr1.document.id);
                            }
                        }
                    } else {
                        list.notSelectedModelAttributes.add(document_id);
                    }
                } else {
                    list.notSelectedModelAttributes.remove(document_id);
                }
                list.reload();
                if (listViewRef[0] != null) listViewRef[0].adapter.update(true);
            }, null) {
                @Override
                protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                        Math.min((int) (AndroidUtilities.displaySize.y * 0.35f), MeasureSpec.getSize(heightMeasureSpec)),
                        MeasureSpec.getMode(heightMeasureSpec)
                    ));
                }
            };
            listView.adapter.setApplyBackground(false);
            listViewRef[0] = listView;
            setMenuListFading(listView);

            FrameLayout searchLayout = new FrameLayout(context);
            ImageView searchIcon = new ImageView(context);
            searchIcon.setScaleType(ImageView.ScaleType.CENTER);
            searchIcon.setImageResource(R.drawable.smiles_inputsearch);
            ThemeBind.colorFilter(searchIcon, Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider(), PorterDuff.Mode.SRC_IN);
            searchLayout.addView(searchIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER_VERTICAL | Gravity.LEFT, 10, 0, 0, 0));
            EditTextCaption editText = new EditTextCaption(context, resourceProvider);
            editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            editText.setInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            editText.setRawInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            ThemeBind.hintTextColor(editText, Theme.key_windowBackgroundWhiteGrayText3, resourceProvider);
            ThemeBind.cursorColor(editText, Theme.key_windowBackgroundWhiteBlackText, resourceProvider);
            editText.setCursorSize(dp(19));
            editText.setCursorWidth(1.5f);
            editText.setHint(getString(R.string.Gift2ResaleFiltersSearch));
            ThemeBind.textColor(editText, Theme.key_actionBarDefaultSubmenuItem, resourceProvider);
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
            if (!list.notSelectedModelAttributes.isEmpty()) {
                ie.add(R.drawable.msg_select, getString(R.string.SelectAll), () -> {
                    if (list.notSelectedModelAttributes.isEmpty()) return;
                    list.notSelectedModelAttributes.clear();
                    list.reload();
                    if (listViewRef[0] != null) listViewRef[0].adapter.update(true);
                    ie.dontDismiss();
                });
            }
            ie.addView(listView);
            showFilterMenu(modelButton, ie);
        });

        backdropButton = new Filter(context, resourceProvider, true);
        backdropButton.setValue(getString(R.string.Gift2AttributeBackdrop));
        addFilterPill(backdropButton, false);
        backdropButton.setOnClickListener(v -> {
            if (!filtersShown) return;
            if (list.backdropAttributes.isEmpty()) return;
            final ItemOptions ie = ItemOptions.makeOptions(this, backdropButton, false, true)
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
            final ArrayList<TL_stars.starGiftAttributeBackdrop> attributes = new ArrayList<>(list.backdropAttributes);
            Collections.sort(attributes, (a, b) -> {
                final Integer aCount = list.backdropAttributesCounter.get(a.backdrop_id);
                final Integer bCount = list.backdropAttributesCounter.get(b.backdrop_id);
                if (aCount == null) return 1;
                if (bCount == null) return -1;
                return bCount - aCount;
            });
            // several values are often picked at once: a click toggles in place, the menu stays open
            final UniversalRecyclerView[] listViewRef = new UniversalRecyclerView[1];
            final UniversalRecyclerView listView = new UniversalRecyclerView(this, (items, adapter) -> {
                final String q = query[0].toLowerCase(), tq = AndroidUtilities.translitSafe(q);
                final boolean allSelected = list.notSelectedBackdropAttributes.isEmpty();
                for (TL_stars.starGiftAttributeBackdrop attr : attributes) {
                    final boolean checked = !list.notSelectedBackdropAttributes.contains(attr.backdrop_id);
                    if (TextUtils.isEmpty(q) || attr.name.toLowerCase().startsWith(q) || attr.name.toLowerCase().startsWith(tq) || attr.name.toLowerCase().contains(" " + q) || attr.name.toLowerCase().contains(" " + tq)) {
                        final Integer counter = list.backdropAttributesCounter.get(attr.backdrop_id);
                        items.add(BackdropItem.Factory.asBackdrop(attr, counter == null ? 0 : counter, q).setChecked(!TextUtils.isEmpty(q) ? !allSelected && checked : checked));
                    }
                }
                if (items.isEmpty()) {
                    items.add(EmptyView.Factory.asEmptyView(getString(R.string.Gift2ResaleFiltersBackdropEmpty)));
                }
            }, (item, view, position, x, y) -> {
                final TL_stars.starGiftAttributeBackdrop backdrop = (TL_stars.starGiftAttributeBackdrop) item.object;
                final int backdrop_id = backdrop.backdrop_id;
                final boolean checked = !list.notSelectedBackdropAttributes.contains(backdrop_id);
                if (checked) {
                    if (list.notSelectedBackdropAttributes.isEmpty()) {
                        for (TL_stars.starGiftAttributeBackdrop attr1 : list.backdropAttributes) {
                            if (attr1.backdrop_id != backdrop_id) {
                                list.notSelectedBackdropAttributes.add(attr1.backdrop_id);
                            }
                        }
                    } else {
                        list.notSelectedBackdropAttributes.add(backdrop_id);
                    }
                } else {
                    list.notSelectedBackdropAttributes.remove(backdrop_id);
                }
                list.reload();
                if (listViewRef[0] != null) listViewRef[0].adapter.update(true);
            }, null) {
                @Override
                protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                        Math.min((int) (AndroidUtilities.displaySize.y * 0.35f), MeasureSpec.getSize(heightMeasureSpec)),
                        MeasureSpec.getMode(heightMeasureSpec)
                    ));
                }
            };
            listView.adapter.setApplyBackground(false);
            listViewRef[0] = listView;
            setMenuListFading(listView);

            FrameLayout searchLayout = new FrameLayout(context);
            ImageView searchIcon = new ImageView(context);
            searchIcon.setScaleType(ImageView.ScaleType.CENTER);
            searchIcon.setImageResource(R.drawable.smiles_inputsearch);
            ThemeBind.colorFilter(searchIcon, Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider(), PorterDuff.Mode.SRC_IN);
            searchLayout.addView(searchIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER_VERTICAL | Gravity.LEFT, 10, 0, 0, 0));
            EditTextCaption editText = new EditTextCaption(context, resourceProvider);
            editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            editText.setInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            editText.setRawInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            ThemeBind.hintTextColor(editText, Theme.key_windowBackgroundWhiteGrayText3, resourceProvider);
            ThemeBind.cursorColor(editText, Theme.key_windowBackgroundWhiteBlackText, resourceProvider);
            editText.setCursorSize(dp(19));
            editText.setCursorWidth(1.5f);
            editText.setHint(getString(R.string.Gift2ResaleFiltersSearch));
            ThemeBind.textColor(editText, Theme.key_actionBarDefaultSubmenuItem, resourceProvider);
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
            if (!list.notSelectedBackdropAttributes.isEmpty()) {
                ie.add(R.drawable.msg_select, getString(R.string.SelectAll), () -> {
                    if (list.notSelectedBackdropAttributes.isEmpty()) return;
                    list.notSelectedBackdropAttributes.clear();
                    list.reload();
                    if (listViewRef[0] != null) listViewRef[0].adapter.update(true);
                    ie.dontDismiss();
                });
            }
            ie.addView(listView);
            showFilterMenu(backdropButton, ie);
        });

        patternButton = new Filter(context, resourceProvider, true);
        patternButton.setValue(getString(R.string.Gift2AttributeSymbol));
        addFilterPill(patternButton, true);
        patternButton.setOnClickListener(v -> {
            if (!filtersShown) return;
            if (list.patternAttributes.isEmpty()) return;
            final ItemOptions ie = ItemOptions.makeOptions(this, patternButton, false, true)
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
            final ArrayList<TL_stars.starGiftAttributePattern> attributes = new ArrayList<>(list.patternAttributes);
            Collections.sort(attributes, (a, b) -> {
                final Integer aCount = list.patternAttributesCounter.get(a.document.id);
                final Integer bCount = list.patternAttributesCounter.get(b.document.id);
                if (aCount == null) return 1;
                if (bCount == null) return -1;
                return bCount - aCount;
            });
            // several values are often picked at once: a click toggles in place, the menu stays open
            final UniversalRecyclerView[] listViewRef = new UniversalRecyclerView[1];
            final UniversalRecyclerView listView = new UniversalRecyclerView(this, (items, adapter) -> {
                final String q = query[0].toLowerCase(), tq = AndroidUtilities.translitSafe(q);
                final boolean allSelected = list.notSelectedPatternAttributes.isEmpty();
                for (TL_stars.starGiftAttributePattern attr : attributes) {
                    final boolean checked = !list.notSelectedPatternAttributes.contains(attr.document.id);
                    if (TextUtils.isEmpty(q) || attr.name.toLowerCase().startsWith(q) || attr.name.toLowerCase().startsWith(tq) || attr.name.toLowerCase().contains(" " + q) || attr.name.toLowerCase().contains(" " + tq)) {
                        final Integer counter = list.patternAttributesCounter.get(attr.document.id);
                        items.add(PatternItem.Factory.asPattern(attr, counter == null ? 0 : counter, q).setChecked(!TextUtils.isEmpty(q) ? !allSelected && checked : checked));
                    }
                }
                if (items.isEmpty()) {
                    items.add(EmptyView.Factory.asEmptyView(getString(R.string.Gift2ResaleFiltersSymbolEmpty)));
                }
            }, (item, view, position, x, y) -> {
                final TL_stars.starGiftAttributePattern pattern = (TL_stars.starGiftAttributePattern) item.object;
                final long document_id = pattern.document.id;
                final boolean checked = !list.notSelectedPatternAttributes.contains(document_id);
                if (checked) {
                    if (list.notSelectedPatternAttributes.isEmpty()) {
                        for (TL_stars.starGiftAttributePattern attr1 : list.patternAttributes) {
                            if (attr1.document.id != document_id) {
                                list.notSelectedPatternAttributes.add(attr1.document.id);
                            }
                        }
                    } else {
                        list.notSelectedPatternAttributes.add(document_id);
                    }
                } else {
                    list.notSelectedPatternAttributes.remove(document_id);
                }
                list.reload();
                if (listViewRef[0] != null) listViewRef[0].adapter.update(true);
            }, null) {
                @Override
                protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                        Math.min((int) (AndroidUtilities.displaySize.y * 0.35f), MeasureSpec.getSize(heightMeasureSpec)),
                        MeasureSpec.getMode(heightMeasureSpec)
                    ));
                }
            };
            listView.adapter.setApplyBackground(false);
            listViewRef[0] = listView;
            setMenuListFading(listView);

            FrameLayout searchLayout = new FrameLayout(context);
            ImageView searchIcon = new ImageView(context);
            searchIcon.setScaleType(ImageView.ScaleType.CENTER);
            searchIcon.setImageResource(R.drawable.smiles_inputsearch);
            ThemeBind.colorFilter(searchIcon, Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider(), PorterDuff.Mode.SRC_IN);
            searchLayout.addView(searchIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER_VERTICAL | Gravity.LEFT, 10, 0, 0, 0));
            EditTextCaption editText = new EditTextCaption(context, resourceProvider);
            editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            editText.setInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            editText.setRawInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            ThemeBind.hintTextColor(editText, Theme.key_windowBackgroundWhiteGrayText3, resourceProvider);
            ThemeBind.cursorColor(editText, Theme.key_windowBackgroundWhiteBlackText, resourceProvider);
            editText.setCursorSize(dp(19));
            editText.setCursorWidth(1.5f);
            editText.setHint(getString(R.string.Gift2ResaleFiltersSearch));
            ThemeBind.textColor(editText, Theme.key_actionBarDefaultSubmenuItem, resourceProvider);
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
            if (!list.notSelectedPatternAttributes.isEmpty()) {
                ie.add(R.drawable.msg_select, getString(R.string.SelectAll), () -> {
                    if (list.notSelectedPatternAttributes.isEmpty()) return;
                    list.notSelectedPatternAttributes.clear();
                    list.reload();
                    if (listViewRef[0] != null) listViewRef[0].adapter.update(true);
                    ie.dontDismiss();
                });
            }
            ie.addView(listView);
            showFilterMenu(patternButton, ie);
        });

        fireworksOverlay = new FireworksOverlay(getContext());
        fragmentView.addView(fireworksOverlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        setFiltersShown(false, false);

        return fragmentView;
    }

    /** A filter on a pill of glass under the header, like the header's buttons; its menu grows out of the pill. */
    private void addFilterPill(Filter filter, boolean last) {
        final int padding = dp(Filter.GLASS_PADDING_DP);
        final FrameLayout pill = new FrameLayout(getContext());
        pill.setPadding(padding, padding, padding, padding);
        pill.setBackground(getBaseSimpleGlass().factory.create(pill)
            .setColorProvider(filterGlassColors)
            .setRadius(dp(FILTER_HEIGHT_DP / 2f))
            .setPadding(padding));
        pill.addView(filter, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, FILTER_HEIGHT_DP));
        pill.setOnClickListener(v -> filter.performClick());
        ScaleStateListAnimator.apply(pill);
        filtersContainer.addView(pill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, last ? 0 : Filter.GAP_MARGIN_DP, 0));
    }

    private String getCollectionTitle(long giftId) {
        for (TL_stars.StarGift gift : StarsController.getInstance(currentAccount).gifts) {
            if (gift.id == giftId && !TextUtils.isEmpty(gift.title)) {
                return gift.title;
            }
        }
        return giftId == gift_id ? gift_name : null;
    }

    private void updateTitle() {
        if (simpleActionBar == null) return;
        final ArrayList<Long> ids = list.getCollections();
        String title = ids.size() == 1 ? getCollectionTitle(ids.get(0)) : null;
        if (title == null) {
            title = ids.size() == 1 ? gift_name : formatPluralStringComma("Gift2ResaleCollectionsTitle", ids.size());
        }
        simpleActionBar.setTitle(title);
    }

    private void updateCollectionsButton() {
        if (collectionsButton == null) return;
        final int count = list.getCollections().size();
        collectionsButton.setValue(count <= 1 ? getString(R.string.Gift2ResaleFilterCollection) : formatPluralStringComma("Gift2ResaleFilterCollections", count));
    }

    /** The store's collections that have listings, the picked ones first (as the menu opens). */
    private ArrayList<TL_stars.StarGift> getResaleCollections() {
        final ArrayList<TL_stars.StarGift> picked = new ArrayList<>();
        final ArrayList<TL_stars.StarGift> others = new ArrayList<>();
        for (TL_stars.StarGift gift : StarsController.getInstance(currentAccount).gifts) {
            if (!(gift instanceof TL_stars.TL_starGift)) continue;
            if (list.containsCollection(gift.id)) {
                picked.add(gift);
            } else if (gift.availability_resale > 0) {
                others.add(gift);
            }
        }
        picked.addAll(others);
        return picked;
    }

    /**
     * Several collections at once (appConfig stargifts_merged_resale_collections_limit at most). A click toggles a
     * collection in place and the menu stays open, as the other filters do; the last picked one stays.
     */
    private void showCollectionsMenu() {
        final ArrayList<TL_stars.StarGift> collections = getResaleCollections();
        if (collections.size() <= 1 && list.getCollections().size() <= 1) {
            return;
        }
        final Context context = getContext();
        final ItemOptions ie = ItemOptions.makeOptions(this, collectionsButton, false, true)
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
        final UniversalRecyclerView[] listViewRef = new UniversalRecyclerView[1];
        final UniversalRecyclerView listView = new UniversalRecyclerView(this, (items, adapter) -> {
            final String q = query[0].toLowerCase(), tq = AndroidUtilities.translitSafe(q);
            for (TL_stars.StarGift gift : collections) {
                final String title = gift.title == null ? "" : gift.title.toLowerCase();
                if (TextUtils.isEmpty(q) || title.startsWith(q) || title.startsWith(tq) || title.contains(" " + q) || title.contains(" " + tq)) {
                    items.add(CollectionItem.Factory.asCollection(gift, q).setChecked(list.containsCollection(gift.id)));
                }
            }
            if (items.isEmpty()) {
                items.add(EmptyView.Factory.asEmptyView(getString(R.string.Gift2ResaleFiltersCollectionEmpty)));
            }
        }, (item, view, position, x, y) -> {
            if (!(item.object instanceof TL_stars.StarGift)) return;
            final long id = ((TL_stars.StarGift) item.object).id;
            final ArrayList<Long> ids = new ArrayList<>(list.getCollections());
            if (ids.contains(id)) {
                if (ids.size() <= 1) {
                    AndroidUtilities.shakeViewSpring(view, -3);
                    return;
                }
                ids.remove((Long) id);
            } else {
                final int limit = MessagesController.getInstance(currentAccount).config.stargiftsMergedResaleCollectionsLimit.get();
                if (ids.size() >= limit) {
                    AndroidUtilities.shakeViewSpring(view, -3);
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, formatPluralStringComma("Gift2ResaleCollectionsLimit", limit)).show();
                    return;
                }
                ids.add(id);
            }
            list.setCollections(ids);
            updateTitle();
            updateCollectionsButton();
            if (listViewRef[0] != null) listViewRef[0].adapter.update(true);
        }, null) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                    Math.min((int) (AndroidUtilities.displaySize.y * 0.35f), MeasureSpec.getSize(heightMeasureSpec)),
                    MeasureSpec.getMode(heightMeasureSpec)
                ));
            }
        };
        listView.adapter.setApplyBackground(false);
        listViewRef[0] = listView;
        setMenuListFading(listView);

        if (collections.size() > 8) {
            final FrameLayout searchLayout = new FrameLayout(context);
            final ImageView searchIcon = new ImageView(context);
            searchIcon.setScaleType(ImageView.ScaleType.CENTER);
            searchIcon.setImageResource(R.drawable.smiles_inputsearch);
            ThemeBind.colorFilter(searchIcon, Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider(), PorterDuff.Mode.SRC_IN);
            searchLayout.addView(searchIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER_VERTICAL | Gravity.LEFT, 10, 0, 0, 0));
            final EditTextCaption editText = new EditTextCaption(context, resourceProvider);
            editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            editText.setInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            editText.setRawInputType(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            ThemeBind.hintTextColor(editText, Theme.key_windowBackgroundWhiteGrayText3, resourceProvider);
            ThemeBind.cursorColor(editText, Theme.key_windowBackgroundWhiteBlackText, resourceProvider);
            editText.setCursorSize(dp(19));
            editText.setCursorWidth(1.5f);
            editText.setHint(getString(R.string.Gift2ResaleFiltersSearch));
            ThemeBind.textColor(editText, Theme.key_actionBarDefaultSubmenuItem, resourceProvider);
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
            ie.addView(searchLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44));
            ie.addGap();
        }
        ie.addView(listView);
        showFilterMenu(collectionsButton, ie);
    }

    /** A filter menu's list scrolling under the glass: its rows fade out at the edges it can scroll past, not cut. */
    private static void setMenuListFading(RecyclerView listView) {
        listView.setVerticalFadingEdgeEnabled(true);
        listView.setFadingEdgeLength(dp(24));
    }

    /** A round pill with the search icon at the start of the filters' row: opens the header's search field. */
    private void addSearchPill(Context context) {
        final int padding = dp(Filter.GLASS_PADDING_DP);
        final FrameLayout pill = new FrameLayout(context);
        pill.setPadding(padding, padding, padding, padding);
        pill.setBackground(getBaseSimpleGlass().factory.create(pill)
            .setColorProvider(filterGlassColors)
            .setRadius(dp(FILTER_HEIGHT_DP / 2f))
            .setPadding(padding));
        final ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        icon.setImageResource(R.drawable.outline_header_search);
        ThemeBind.colorFilter(icon, Theme.key_windowBackgroundWhiteBlackText, resourceProvider, PorterDuff.Mode.SRC_IN);
        pill.addView(icon, LayoutHelper.createFrame(FILTER_HEIGHT_DP, FILTER_HEIGHT_DP));
        pill.setContentDescription(getString(R.string.Search));
        pill.setOnClickListener(v -> {
            if (!filtersShown) return;
            simpleActionBar.openSearchField(true);
        });
        ScaleStateListAnimator.apply(pill);
        filtersContainer.addView(pill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, Filter.GAP_MARGIN_DP, 0));
        searchPill = pill;
    }

    private View searchPill;
    private ValueAnimator searchPillAnimator;
    private float searchPillShown = 1f;

    /** The search pill hides while the search is open: it fades and shrinks, the next pills move over its place. */
    private void setSearchPillShown(boolean shown) {
        if (searchPill == null) return;
        if (searchPillAnimator != null) {
            searchPillAnimator.cancel();
        }
        searchPillAnimator = ValueAnimator.ofFloat(searchPillShown, shown ? 1f : 0f);
        searchPillAnimator.addUpdateListener(a -> {
            searchPillShown = (float) a.getAnimatedValue();
            applySearchPill();
        });
        searchPillAnimator.setDuration(220);
        searchPillAnimator.setInterpolator(CubicBezierInterpolator.DEFAULT);
        searchPillAnimator.start();
    }

    private void applySearchPill() {
        final float v = searchPillShown;
        searchPill.setAlpha(v);
        searchPill.setScaleX(AndroidUtilities.lerp(0.6f, 1f, v));
        searchPill.setScaleY(AndroidUtilities.lerp(0.6f, 1f, v));
        searchPill.setVisibility(v > 0 ? View.VISIBLE : View.INVISIBLE);
        final LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) searchPill.getLayoutParams();
        lp.rightMargin = (int) AndroidUtilities.lerp(-searchPill.getMeasuredWidth(), dp(Filter.GAP_MARGIN_DP), v);
        searchPill.setLayoutParams(lp);
    }

    /** Opens the filter's menu in the screen's menu overlay, growing out of its pill; the rows dismissing it pour it back. */
    private void showFilterMenu(Filter filter, ItemOptions options) {
        if (!(filter.getParent() instanceof FrameLayout)) {
            options.show();
            return;
        }
        showPillMenu((FrameLayout) filter.getParent(), filter, true, options);
    }

    /** Opens a menu growing out of a glass pill of the screen (a filter's, the balance's); {@code content}: its texts. */
    private void showPillMenu(FrameLayout pill, View content, boolean centered, ItemOptions options) {
        final SimpleActionBarMenuOverlay overlay = getSimpleMenuOverlay();
        if (pillMenuHost == null) {
            pillMenuHost = new GlassPillMenuHost(getBaseSimpleGlass(), filterGlassColors, resourceProvider, dp(Filter.GLASS_PADDING_DP));
        }
        if (!pillMenuHost.show(pill, content, centered, overlay, options)) {
            options.show();
            return;
        }
        final View layout = options.getLayout();
        overlay.setOnClosed(() -> AndroidUtilities.hideKeyboard(layout));
    }

    private BlurredBackgroundColorProvider filterGlassColors;
    private GlassPillMenuHost pillMenuHost;


    private CheckBox2 onlyStarsCheckbox;
    private boolean filtersShown = true;
    private ValueAnimator filtersAnimator;

    private void setFiltersShown(boolean show, boolean animated) {
        if (filtersShown == show) return;
        filtersShown = show;
        if (filtersAnimator != null) {
            filtersAnimator.cancel();
            filtersAnimator = null;
        }
        final float to = show ? 0.0f : 1.0f;
        if (animated) {
            filtersAnimator = ValueAnimator.ofFloat(filtersHiddenFactor, to);
            filtersAnimator.addUpdateListener(a -> {
                filtersHiddenFactor = (float) a.getAnimatedValue();
                updateFiltersPosition();
            });
            filtersAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            filtersAnimator.setDuration(420);
            filtersAnimator.start();
        } else {
            filtersHiddenFactor = to;
            updateFiltersPosition();
        }
    }

    /** How far the list goes up without the filters: their glass with the gap under it. */
    private int getFiltersShift() {
        return dp(FILTER_HEIGHT_DP + BaseFragmentSimpleGlass.PILLS_GAP_DP);
    }

    private void updateFiltersPosition() {
        if (filterScrollView == null) return;
        final float f = filtersHiddenFactor;
        final float shift = getFiltersShift() * f;
        filterScrollView.setTranslationY(BaseFragmentSimpleGlass.getPillGlassTop(insetTop) - dp(Filter.GLASS_PADDING_DP) - shift);
        filterScrollView.setAlpha(1.0f - f);
        filterScrollView.setVisibility(f >= 1.0f ? View.GONE : View.VISIBLE);
        listView.setTranslationY(-shift);
        listTopOverlay.setTranslationY(-shift);
    }

    /** The list fills the screen under the glass header and the filters, beyond its edges for the glass near them. */
    private void updateInsets() {
        if (listView == null) return;
        final int filtersBottom = BaseFragmentSimpleGlass.getPillGlassTop(insetTop) + dp(FILTER_HEIGHT_DP);
        final int shift = getFiltersShift();

        final int marginTop = -BaseFragmentSimpleGlass.getOverscan(insetTop);
        // longer by the shift: the list goes up with the filters hidden
        final int marginBottom = -BaseFragmentSimpleGlass.getOverscan(insetBottom) - shift;
        AndroidUtilities.setViewLayoutMargins(listView, dp(LIST_SIDE_DP), marginTop, dp(LIST_SIDE_DP), marginBottom);
        listView.setPadding(0, filtersBottom + dp(4) - marginTop, 0, insetBottom + dp(56) - marginBottom);

        listTopOverlay.getLayoutParams().height = filtersBottom + dp(6);
        listTopOverlay.requestLayout();

        AndroidUtilities.setViewLayoutMargins(emptyView, 0, insetTop + ActionBar.getCurrentActionBarHeight(), 0, 0);
        ((FrameLayout.LayoutParams) onlyStarsContainer.getLayoutParams()).bottomMargin = insetBottom;
        ((FrameLayout.LayoutParams) clearFiltersContainer.getLayoutParams()).bottomMargin = insetBottom;
        onlyStarsContainer.requestLayout();
        clearFiltersContainer.requestLayout();

        updateFiltersPosition();
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        // in a sheet the insets come empty: the header occupies the status bar itself, the sheet goes under the navigation bar
        insetTop = simpleActionBar != null && simpleActionBar.getOccupyStatusBar() ? Math.max(top, AndroidUtilities.statusBarHeight) : top;
        insetBottom = Math.max(bottom, AndroidUtilities.navigationBarHeight);
        updateInsets();
    }

    private void updateSubtitle() {
        if (simpleActionBar == null) return;
        simpleActionBar.setSubtitle(list.getTotalCount() <= 0 ? getString(R.string.Gift2ResaleNoCount) : LocaleController.formatPluralStringComma("Gift2ListingsCount", list.getTotalCount()));
    }

    private void updateList(boolean first) {
        // With Fragment listings available the filters stay reachable: those lots are only shown by the "From Fragment" filter.
        // So do they while a shown source isn't picked when the catalog opens ("visible"): the filters are its only way in
        // nor while there are other collections to add
        if (list.getTotalCount() > 12 || list.canFilterFragment() || list.hasSourceOffByDefault() || list.hasSeveralCollections() || getResaleCollections().size() > 1) {
            setFiltersShown(true, true);
        }
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
            if (first) {
                listView.scrollToPosition(0);
            }
        }
        updateSubtitle();
        if (sortButton != null) {
            sortButton.setSorting(list.getSorting());
        }
        updateCollectionsButton();
        if (modelButton != null && modelButton.getParent() instanceof View) {
            // across several collections the server doesn't filter by model
            ((View) modelButton.getParent()).setVisibility(list.hasSeveralCollections() ? View.GONE : View.VISIBLE);
        }
        if (modelButton != null) {
            final int selectedCount = list.modelAttributes.size() - list.notSelectedModelAttributes.size();
            modelButton.setValue(selectedCount <= 0 || selectedCount == list.modelAttributes.size() ? getString(R.string.Gift2ResaleFilterModel) : formatPluralStringComma("Gift2ResaleFilterModels", selectedCount));
        }
        if (backdropButton != null) {
            final int selectedCount = list.backdropAttributes.size() - list.notSelectedBackdropAttributes.size();
            backdropButton.setValue(selectedCount <= 0 || selectedCount == list.backdropAttributes.size() ? getString(R.string.Gift2ResaleFilterBackdrop) : formatPluralStringComma("Gift2ResaleFilterBackdrops", selectedCount));
        }
        if (patternButton != null) {
            final int selectedCount = list.patternAttributes.size() - list.notSelectedPatternAttributes.size();
            patternButton.setValue(selectedCount <= 0 || selectedCount == list.patternAttributes.size() ? getString(R.string.Gift2ResaleFilterSymbol) : formatPluralStringComma("Gift2ResaleFilterSymbols", selectedCount));
        }
        if (listView != null && isLoadingVisible()) {
            list.load();
        }
        boolean show = (list.loading || list.getTotalCount() > 0) && (!list.notSelectedModelAttributes.isEmpty() || !list.notSelectedBackdropAttributes.isEmpty() || !list.notSelectedPatternAttributes.isEmpty());
        animatorClearFiltersButtonVisible.setValue(show, true);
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
        }
        updateEmptyView(items.isEmpty() && !list.loading);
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
                    if (!visible) {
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
            sheet.set(gift.slug, gift, list);
            sheet.setOnBoughtGift((boughtGift, dialogId, fragmentsImmediately) -> {
                if (dialogId == UserConfig.getInstance(currentAccount).getClientUserId()) {
                    // with the total count, for the "N listings" subtitle; it updates the list itself
                    list.removeGift(boughtGift);
                    if (dialogId == UserConfig.getInstance(currentAccount).getClientUserId()) {
                        BulletinFactory.of(this)
                            .createSimpleBulletin(boughtGift.getDocument(), getString(R.string.BoughtResoldGiftTitle), formatString(R.string.BoughtResoldGiftText, boughtGift.title + " #" + LocaleController.formatNumber(boughtGift.num, ',')))
                            .hideAfterBottomSheet(false)
                            .show();
                    } else {
                        BulletinFactory.of(this)
                            .createSimpleBulletin(boughtGift.getDocument(), getString(R.string.BoughtResoldGiftToTitle), formatString(R.string.BoughtResoldGiftToText, DialogObject.getShortName(currentAccount, dialogId)))
                            .hideAfterBottomSheet(false)
                            .show();
                    }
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

    @Override
    public void onFactorChanged(int id, float factor, float fraction, FactorAnimator callee) {
        if (id == ANIMATOR_ID_CLEAR_FILTERS_BUTTON_VISIBLE) {
            onlyStarsContainer.setTranslationY(-dp(44 + 8) * factor);
            FragmentFloatingButton.setAnimatedVisibility(clearFiltersContainer, factor);
        }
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
            if (list.account != account || !list.containsCollection(fresh.gift_id)) continue;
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
         * The collections searched, the one the catalog opened with first. Several of them, or a text query, go
         * through getResaleStarGiftsMerged: no Fragment source there, no model filter across several collections.
         */
        private final ArrayList<Long> giftIds = new ArrayList<>();
        private String query;
        private final Utilities.Callback<Boolean> onUpdate;

        public final ArrayList<TL_stars.TL_starGiftUnique> gifts = new ArrayList<>();
        private int totalCount;

        public final ArrayList<TL_stars.starGiftAttributeModel> modelAttributes = new ArrayList<>();
        public final ArrayList<TL_stars.starGiftAttributeBackdrop> backdropAttributes = new ArrayList<>();
        public final ArrayList<TL_stars.starGiftAttributePattern> patternAttributes = new ArrayList<>();
        private long attributes_hash;

        public final HashSet<Long> notSelectedModelAttributes       = new HashSet<>();
        public final HashSet<Integer> notSelectedBackdropAttributes = new HashSet<>();
        public final HashSet<Long> notSelectedPatternAttributes     = new HashSet<>();

        public final HashMap<Long, Integer> modelAttributesCounter = new HashMap<>();
        public final HashMap<Integer, Integer> backdropAttributesCounter = new HashMap<>();
        public final HashMap<Long, Integer> patternAttributesCounter = new HashMap<>();

        public enum Sorting {
            BY_PRICE (R.string.ResellGiftFilterSortPriceShort,  R.string.ResellGiftFilterSortPrice),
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

        /** Several collections at once: no model filter, the attributes come without rarity. */
        public boolean hasSeveralCollections() {
            return giftIds.size() > 1;
        }

        /** Asked with getResaleStarGiftsMerged: several collections or a text query. */
        public boolean isMerged() {
            return hasSeveralCollections() || !TextUtils.isEmpty(query);
        }

        public String getQuery() {
            return query;
        }

        /**
         * The collections to search (at least one): the attributes and their filters belong to the old set, so they
         * are dropped, and the list is reloaded.
         */
        public void setCollections(ArrayList<Long> ids) {
            if (ids == null || ids.isEmpty() || ids.equals(giftIds)) return;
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
            fragmentOnly = fragmentOnly && canFilterFragment();
            if (!starsOnly && !tonOnly && !fragmentOnly) return;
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
            fragmentOnly = canFilterFragment();
        }

        /** A shown source that isn't picked when the catalog opens (appConfig "visible"). */
        public boolean hasSourceOffByDefault() {
            final boolean stars = starsOnly, ton = tonOnly, fragment = fragmentOnly;
            clearListingFilters();
            final boolean off = canFilterStars() && !starsOnly || canFilterTon() && !tonOnly;
            starsOnly = stars;
            tonOnly = ton;
            fragmentOnly = fragment;
            return off;
        }

        /** Whether the picked sources differ from those picked when the catalog opens. */
        public boolean hasListingFilters() {
            final boolean stars = starsOnly, ton = tonOnly, fragment = fragmentOnly;
            clearListingFilters();
            final boolean changed = stars != starsOnly || ton != tonOnly || fragment != fragmentOnly;
            starsOnly = stars;
            tonOnly = ton;
            fragmentOnly = fragment;
            return changed;
        }

        public boolean isStarsOnly() {
            return starsOnly && !tonOnly && !fragmentOnly;
        }

        public boolean isStarsPicked() {
            return starsOnly;
        }

        public boolean isTonPicked() {
            return tonOnly;
        }

        public boolean isFragmentPicked() {
            return fragmentOnly;
        }

        private int hiddenOnchainCount;

        public boolean canFilterStars() {
            return !AppGlobalConfig.RESALE_FILTER_HIDDEN.equals(AppGlobalConfig.resaleFilterMode(MessagesController.getInstance(account).config.stargiftsStarsResale));
        }

        /**
         * "For TON": the TON listings, fixed price sales among them. Not without the built-in wallet: a TON lot is paid for
         * only from it (Gram earnings don't pay for gifts), and those lots, mostly on-chain, would come only to be dropped,
         * page after page, while the catalog asks for the next one to fill the screen.
         */
        public boolean canFilterTon() {
            final AppGlobalConfig config = MessagesController.getInstance(account).config;
            return config.walletAvailable.get() && !AppGlobalConfig.RESALE_FILTER_HIDDEN.equals(AppGlobalConfig.resaleFilterMode(config.stargiftsTonResale));
        }

        /**
         * "From Fragment": the legacy Fragment listings, by stargifts_fragment_resale_enabled. Fragment can't send a gift
         * to someone else, so the item is gone when the catalog is opened from "Send a Gift" to another peer.
         */
        public boolean canFilterFragment() {
            // nor without the built-in wallet: a Fragment lot is paid for from it; nor in the merged search
            return !for_craft && !forOther && !isMerged() && fragmentListingsEnabled() && MessagesController.getInstance(account).config.walletAvailable.get();
        }

        private boolean forOther;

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
        /** The peer the bought gift goes to: anyone but oneself (0 or the own id) takes the Fragment listings out. */
        public ResaleGiftsList forRecipient(long dialogId) {
            forOther = dialogId != 0 && dialogId != UserConfig.getInstance(account).getClientUserId();
            if (forOther) clearListingFilters();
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
            loading = true;
            final String offset = last_offset == null ? "" : last_offset;
            final TLObject req = isMerged() && !for_craft && !offchainOnly ? buildMergedRequest(offset) : buildRequest(offset);
            reqId = ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                reqId = -1;

                if (res instanceof TL_stars.resaleStarGifts) {
                    final TL_stars.resaleStarGifts r = (TL_stars.resaleStarGifts) res;
                    MessagesController.getInstance(account).putUsers(r.users, false);
                    MessagesController.getInstance(account).putChats(r.chats, false);

                    boolean first = false;
                    if (TextUtils.isEmpty(offset)) {
                        first = true;
                        gifts.clear();
                        hiddenOnchainCount = 0;
                    }
                    for (TL_stars.StarGift starGift : r.gifts) {
                        if (starGift instanceof TL_stars.TL_starGiftUnique) {
                            final TL_stars.TL_starGiftUnique gift = (TL_stars.TL_starGiftUnique) starGift;
                            // without Fragment resale (appConfig) the user never sees Fragment lots, whatever comes
                            // the color picker and crafting buy through the invoice flow: no on-chain lots there
                            if (StarGiftSheet.isHiddenOnchainLot(account, gift) || (offchainOnly || for_craft) && OnchainGiftSale.isOnchainLot(gift)) {
                                hiddenOnchainCount++;
                                continue;
                            }
                            gifts.add(gift);
                        }
                    }
                    totalCount = Math.max(gifts.size(), r.count - hiddenOnchainCount);
                    endReached = gifts.size() >= totalCount || TextUtils.isEmpty(r.next_offset);
                    last_offset = r.next_offset;
                    loading = false;
                    if (r.attributes != null && !r.attributes.isEmpty()) {
                        modelAttributes.clear();
                        backdropAttributes.clear();
                        patternAttributes.clear();

                        modelAttributes.addAll(findAttributes(r.attributes, TL_stars.starGiftAttributeModel.class));
                        backdropAttributes.addAll(findAttributes(r.attributes, TL_stars.starGiftAttributeBackdrop.class));
                        patternAttributes.addAll(findAttributes(r.attributes, TL_stars.starGiftAttributePattern.class));
                        attributes_hash = r.attributes_hash;
                    }
                    // a first page replaces the counters even when empty: an explicitly picked source that is off
                    // comes with none, and the previous source's counts must not stay
                    if (!r.counters.isEmpty() || TextUtils.isEmpty(offset)) {
                        backdropAttributesCounter.clear();
                        patternAttributesCounter.clear();
                        modelAttributesCounter.clear();
                        for (final TL_stars.starGiftAttributeCounter counter : r.counters) {
                            if (counter.attribute instanceof TL_stars.starGiftAttributeIdBackdrop) {
                                backdropAttributesCounter.put(counter.attribute.backdrop_id, counter.count);
                            } else if (counter.attribute instanceof TL_stars.starGiftAttributeIdPattern) {
                                patternAttributesCounter.put(counter.attribute.document_id, counter.count);
                            } else if (counter.attribute instanceof TL_stars.starGiftAttributeIdModel) {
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

        private TL_stars.getResaleStarGifts buildRequest(String offset) {
            final TL_stars.getResaleStarGifts req = new TL_stars.getResaleStarGifts();
            req.gift_id = giftIds.get(0);
            req.offset = offset;
            req.limit = 15;
            req.for_craft = for_craft;
            if (!for_craft && !offchainOnly) {
                // the picked sources explicitly: ton_only brings the fixed price sales too, fragment_only the legacy
                // Fragment lots. Without any flag the server keeps the old catalog (Stars + TON, no on-chain lots).
                req.stars_only = starsOnly && canFilterStars();
                req.ton_only = tonOnly && canFilterTon();
                req.fragment_only = fragmentOnly && canFilterFragment();
            }
            req.sort_by_num = sorting == Sorting.BY_NUMBER;
            req.sort_by_price = sorting == Sorting.BY_PRICE;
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

        private TL_stars.getResaleStarGiftsMerged buildMergedRequest(String offset) {
            final TL_stars.getResaleStarGiftsMerged req = new TL_stars.getResaleStarGiftsMerged();
            req.gift_ids.addAll(giftIds);
            req.query = query;
            req.offset = offset;
            req.limit = 15;
            req.stars_only = starsOnly && canFilterStars();
            req.ton_only = tonOnly && canFilterTon();
            req.sort_by_num = sorting == Sorting.BY_NUMBER;
            req.sort_by_price = sorting == Sorting.BY_PRICE;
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
        private void fillPickedAttributes(ArrayList<TL_stars.StarGiftAttributeId> out, boolean models) {
            if (models && !notSelectedModelAttributes.isEmpty()) {
                for (TL_stars.starGiftAttributeModel attr : modelAttributes) {
                    if (!notSelectedModelAttributes.contains(attr.document.id)) {
                        final TL_stars.starGiftAttributeIdModel attrId = new TL_stars.starGiftAttributeIdModel();
                        attrId.document_id = attr.document.id;
                        out.add(attrId);
                    }
                }
            }
            if (!notSelectedBackdropAttributes.isEmpty()) {
                for (TL_stars.starGiftAttributeBackdrop attr : backdropAttributes) {
                    if (!notSelectedBackdropAttributes.contains(attr.backdrop_id)) {
                        final TL_stars.starGiftAttributeIdBackdrop attrId = new TL_stars.starGiftAttributeIdBackdrop();
                        attrId.backdrop_id = attr.backdrop_id;
                        out.add(attrId);
                    }
                }
            }
            if (!notSelectedPatternAttributes.isEmpty()) {
                for (TL_stars.starGiftAttributePattern attr : patternAttributes) {
                    if (!notSelectedPatternAttributes.contains(attr.document.id)) {
                        final TL_stars.starGiftAttributeIdPattern attrId = new TL_stars.starGiftAttributeIdPattern();
                        attrId.document_id = attr.document.id;
                        out.add(attrId);
                    }
                }
            }
        }

        public void cancel() {
            if (reqId >= 0) {
                ConnectionsManager.getInstance(account).cancelRequest(reqId, true);
                reqId = -1;
            }
            loading = false;
        }

        public void reload() {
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

    private int lastPressedColor;
    private View onlyStarsCheckboxLayout;

    private static void setSelectorRippleColor(View view, int color) {
        if (view != null) {
            Theme.setSelectorDrawableColor(view.getBackground(), color, true);
        }
    }

    public static class Filter extends TextView {
        /** Around the glass of a pill, for its shadow and rim. */
        public static final int GLASS_PADDING_DP = 6;
        /** Between two pills in a row: 8dp between their glass. */
        public static final int GAP_MARGIN_DP = 8 - GLASS_PADDING_DP * 2;

        private ColoredImageSpan span;
        private final int fixedHeight;
        private final boolean onGlass;

        public Filter(Context context, Theme.ResourcesProvider resourcesProvider) {
            this(context, resourcesProvider, false);
        }

        /**
         * On glass: the text of a pill of a simple screen ({@link ResaleGiftsFragment#addFilterPill}), the pill takes the touches and has the
         * glass, the menu grows out of it and draws this text inside while growing.
         */
        public Filter(Context context, Theme.ResourcesProvider resourcesProvider, boolean onGlass) {
            super(context);
            this.onGlass = onGlass;

            if (onGlass) {
                ThemeBind.textColor(this, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
                setPadding(dp(14), 0, dp(14), 0);
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                fixedHeight = dp(FILTER_HEIGHT_DP);
            } else {
                final int color = Theme.getColor(Theme.key_actionBarActionModeDefaultIcon, resourcesProvider);
                ThemeBind.textColor(this, Theme.key_actionBarActionModeDefaultIcon, resourcesProvider);
                ThemeBind.selectorBackground(this, Theme.createRadSelectorDrawable(Theme.multAlpha(color, 0.08f), Theme.multAlpha(color, 0.15f), dp(13), dp(13)), ThemeBind.multAlpha(Theme.key_actionBarActionModeDefaultIcon, 0.08f), ThemeBind.multAlpha(Theme.key_actionBarActionModeDefaultIcon, 0.15f), resourcesProvider);
                setPadding(dp(11), 0, dp(11), 0);
                fixedHeight = dp(26);
            }
            setGravity(Gravity.CENTER);
            setTypeface(AndroidUtilities.bold());
            if (!onGlass) {
                ScaleStateListAnimator.apply(this);
            }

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
            } else if (sorting == ResaleGiftsList.Sorting.BY_PRICE) {
                sb.setSpan(imageSpan = new ColoredImageSpan(R.drawable.mini_gift_sorting_price), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(getString(R.string.ResellGiftFilterSortPriceShort));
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
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(fixedHeight, MeasureSpec.EXACTLY));
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            // on glass the pill takes the touches: it is pressed and scaled together with its glass
            return !onGlass && super.onTouchEvent(event);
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
        private Utilities.Callback<Integer> onWidthChanged;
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
            textView.setTypeface(AndroidUtilities.bold());
            textView.setTextSize(dp(14));
            textView.setGravity(Gravity.RIGHT);
            ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            return textView;
        }

        public void setOnWidthChanged(Utilities.Callback<Integer> onWidthChanged) {
            this.onWidthChanged = onWidthChanged;
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (onWidthChanged != null && w != oldw) {
                onWidthChanged.run(w);
            }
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
        public void set(TL_stars.starGiftAttributeModel pattern, int counter, String query, boolean checked) {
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
                ((ModelItem) view).set((TL_stars.starGiftAttributeModel) item.object, item.intValue, (String) item.text, item.checked);
            }

            public static UItem asModel(TL_stars.starGiftAttributeModel model, int counter, String query) {
                UItem item = UItem.ofFactory(Factory.class);
                item.object = model;
                item.text = query;
                item.intValue = counter;
                return item;
            }
        }
    }

    /** A collection in the Collections filter: its sticker, its title and how many of it are listed. */
    public static class CollectionItem extends ActionBarMenuSubItem {
        private final int currentAccount;
        private long emojiDrawableId;
        private AnimatedEmojiDrawable emojiDrawable;

        public CollectionItem(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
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

        public void set(TL_stars.StarGift gift, String query, boolean checked) {
            final TLRPC.Document document = gift.getDocument();
            if (document != null && (emojiDrawable == null || emojiDrawableId != document.id)) {
                emojiDrawableId = document.id;
                if (emojiDrawable != null) {
                    emojiDrawable.removeView(imageView);
                }
                emojiDrawable = new AnimatedEmojiDrawable(AnimatedEmojiDrawable.CACHE_TYPE_ALERT_PREVIEW, currentAccount, document) {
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
            if (emojiDrawable != null && imageView.isAttachedToWindow()) {
                emojiDrawable.addView(imageView);
            }

            CharSequence name = gift.title == null ? "" : gift.title;
            if (!TextUtils.isEmpty(query)) {
                name = AndroidUtilities.highlightText(name, query, resourcesProvider);
            }
            if (gift.availability_resale > 0) {
                final SpannableStringBuilder sb = new SpannableStringBuilder(name);
                sb.append("  ");
                final int fromIndex = sb.length();
                sb.append(LocaleController.formatNumber(gift.availability_resale, ','));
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

        public static class Factory extends UItem.UItemFactory<CollectionItem> {
            static { setup(new Factory()); }

            @Override
            public CollectionItem createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
                return new CollectionItem(context, currentAccount, resourcesProvider);
            }

            @Override
            public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
                ((CollectionItem) view).set((TL_stars.StarGift) item.object, (String) item.text, item.checked);
            }

            public static UItem asCollection(TL_stars.StarGift gift, String query) {
                final UItem item = UItem.ofFactory(Factory.class);
                item.object = gift;
                item.text = query;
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
        public void set(TL_stars.starGiftAttributePattern pattern, int counter, String query, boolean checked) {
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
                ((PatternItem) view).set((TL_stars.starGiftAttributePattern) item.object, item.intValue, (String) item.text, item.checked);
            }

            public static UItem asPattern(TL_stars.starGiftAttributePattern backdrop, int counter, String query) {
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

        public void set(TL_stars.starGiftAttributeBackdrop backdrop, int counter, String query, boolean checked) {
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
                ((BackdropItem) view).set((TL_stars.starGiftAttributeBackdrop) item.object, item.intValue, (String) item.text, item.checked);
            }

            public static UItem asBackdrop(TL_stars.starGiftAttributeBackdrop backdrop, int counter, String query) {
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
                attached = true;
            }
            public void detach() {
                if (!attached) return;
                NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.starUserGiftsLoaded);
                list.cancel();
                resaleList.cancel();
                attached = false;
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
                final ArrayList<TL_stars.starGiftAttributeModel> attributes = new ArrayList<>(state.resaleList.modelAttributes);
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
                    for (TL_stars.starGiftAttributeModel attr : attributes) {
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
                    final TL_stars.starGiftAttributeModel pattern = (TL_stars.starGiftAttributeModel) item.object;
                    final long document_id = pattern.document.id;
                    final boolean checked = !state.resaleList.notSelectedModelAttributes.contains(document_id);
                    if (checked) {
                        if (state.resaleList.notSelectedModelAttributes.isEmpty()) {
                            for (TL_stars.starGiftAttributeModel attr1 : state.resaleList.modelAttributes) {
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
                final ArrayList<TL_stars.starGiftAttributeBackdrop> attributes = new ArrayList<>(state.resaleList.backdropAttributes);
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
                    for (TL_stars.starGiftAttributeBackdrop attr : attributes) {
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
                    final TL_stars.starGiftAttributeBackdrop backdrop = (TL_stars.starGiftAttributeBackdrop) item.object;
                    final int backdrop_id = backdrop.backdrop_id;
                    final boolean checked = !state.resaleList.notSelectedBackdropAttributes.contains(backdrop_id);
                    if (checked) {
                        if (state.resaleList.notSelectedBackdropAttributes.isEmpty()) {
                            for (TL_stars.starGiftAttributeBackdrop attr1 : state.resaleList.backdropAttributes) {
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
                final ArrayList<TL_stars.starGiftAttributePattern> attributes = new ArrayList<>(state.resaleList.patternAttributes);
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
                    for (TL_stars.starGiftAttributePattern attr : attributes) {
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
                    final TL_stars.starGiftAttributePattern pattern = (TL_stars.starGiftAttributePattern) item.object;
                    final long document_id = pattern.document.id;
                    final boolean checked = !state.resaleList.notSelectedPatternAttributes.contains(document_id);
                    if (checked) {
                        if (state.resaleList.notSelectedPatternAttributes.isEmpty()) {
                            for (TL_stars.starGiftAttributePattern attr1 : state.resaleList.patternAttributes) {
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
                        TL_stars.SavedStarGift savedStarGift = null;
                        for (final TL_stars.SavedStarGift savedGift : state.list.gifts) {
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

        private Utilities.Callback<TL_stars.StarGift> onSelect;
        public SelectGiftSheet setOnSelect(Utilities.Callback<TL_stars.StarGift> onSelect) {
            this.onSelect = onSelect;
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
            for (final TL_stars.SavedStarGift gift : state.list.gifts) {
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

    @Override
    public void onThemeColorsChanged() {
        try {
            super.onThemeColorsChanged();
            // createSimpleSelectorRoundRectDrawable(r, 0, pressed): the content layer stays transparent over the glass, only the ripple is themed
            final int pressedColor = Theme.multAlpha(getThemedColor(Theme.key_featuredStickers_addButton), 0.10f);
            if (pressedColor != lastPressedColor) {
                lastPressedColor = pressedColor;
                setSelectorRippleColor(clearFiltersButton, pressedColor);
                setSelectorRippleColor(onlyStarsCheckboxLayout, pressedColor);
            }

        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}
