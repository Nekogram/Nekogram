package org.telegram.ui.Gifts;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ReplacementSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BirthdayController;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleActionBar;
import org.telegram.ui.ActionBar.SimpleActionBarMenuItem;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.BottomSheetWithRecyclerListView;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ChatAttachAlertAudioLayout;
import org.telegram.ui.Components.CombinedDrawable;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Premium.boosts.BoostRepository;
import org.telegram.ui.Components.Premium.boosts.cells.selector.SelectorUserCell;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Components.chat.layouts.ChatActivityFadeView;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.PrivacyControlActivity;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.Stars.StarsIntroActivity;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.Wallet.GramWallet;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Who to send a gift to: Premium and gifts, or Stars. One tap opens the gift for that user.
 * With {@link MultiSelect} the same list picks several users for something else (inviting to a bot): checkboxes and a button
 * with the count at the bottom, no gifts, birthdays or yourself.
 * With {@link Transfer} it's where a collectible gift goes: the wallet, own gifts or Fragment first, channels in the search;
 * the sheet stays until the transfer is confirmed.
 * ({@link org.telegram.ui.Components.Premium.boosts.UserSelectorBottomSheet} is the one for the calls.)
 * The list is in sections. The simple glass header moves with the sheet's top and stays at the top of the screen once the
 * sheet gets there, the search is in the header.
 */
public class GiftRecipientSheet extends BottomSheetWithRecyclerListView implements NotificationCenter.NotificationCenterDelegate {

    private static GiftRecipientSheet instance;

    public static GiftRecipientSheet open() {
        return open(false, null);
    }

    /** Premium and gifts. */
    public static GiftRecipientSheet open(BirthdayController.BirthdayState birthdays) {
        return open(false, birthdays);
    }

    public static GiftRecipientSheet openStars(BirthdayController.BirthdayState birthdays) {
        return open(true, birthdays);
    }

    /** Several users, up to maxCount: onDone gets them when the button is pressed, the sheet closes. */
    public static GiftRecipientSheet openMultiSelect(BaseFragment fragment, CharSequence title, CharSequence subtitle, CharSequence button, int maxCount, Utilities.Callback<ArrayList<TLRPC.User>> onDone) {
        final MultiSelect multiSelect = new MultiSelect();
        multiSelect.title = title;
        multiSelect.subtitle = subtitle;
        multiSelect.button = button;
        multiSelect.maxCount = maxCount;
        multiSelect.onDone = onDone;
        return open(fragment, false, null, multiSelect);
    }

    /** Where a collectible gift goes, see {@link Transfer}; shown by the caller, which dismisses it after the transfer. */
    public static GiftRecipientSheet createTransfer(Context context, int currentAccount, BirthdayController.BirthdayState birthdays, Transfer transfer, Theme.ResourcesProvider resourcesProvider) {
        return new GiftRecipientSheet(context, currentAccount, false, birthdays, null, transfer, resourcesProvider);
    }

    private static GiftRecipientSheet open(boolean stars, BirthdayController.BirthdayState birthdays) {
        return open(LaunchActivity.getLastFragment(), stars, birthdays, null);
    }

    private static GiftRecipientSheet open(BaseFragment fragment, boolean stars, BirthdayController.BirthdayState birthdays, MultiSelect multiSelect) {
        if (fragment == null || fragment.getContext() == null) {
            return null;
        }
        if (instance != null) {
            return instance;
        }
        final GiftRecipientSheet sheet = new GiftRecipientSheet(fragment.getContext(), fragment.getCurrentAccount(), stars, birthdays, multiSelect, null, fragment.getResourceProvider());
        if (!AndroidUtilities.isTablet() && !AndroidUtilities.hasDialogOnTop(fragment)) {
            sheet.makeAttached(fragment);
        }
        fragment.showDialog(sheet);
        return instance = sheet;
    }

    public static boolean handleIntent(Intent intent, Browser.Progress progress) {
        final Uri data = intent.getData();
        if (data == null || data.getScheme() == null) {
            return false;
        }
        final String scheme = data.getScheme();
        if (scheme.equals("http") || scheme.equals("https")) {
            final String host = data.getHost() == null ? "" : data.getHost().toLowerCase();
            if (host.equals("telegram.me") || host.equals("t.me") || host.equals("telegram.dog")) {
                final String path = data.getPath();
                if (path != null && path.startsWith("/premium_multigift")) {
                    open();
                    return true;
                }
            }
        } else if (scheme.equals("tg")) {
            final String url = data.toString();
            if (url.startsWith("tg:premium_multigift") || url.startsWith("tg://premium_multigift")) {
                open();
                return true;
            }
        }
        return false;
    }

    /** The rows before the users when transferring a collectible gift; their ids go to {@link Transfer#onSelected}. */
    public static final long OPTION_FRAGMENT = -99L, OPTION_MY_WALLET = -98L, OPTION_MY_GIFTS = -97L;

    /** Transferring a collectible gift: the title, the rows before the users, and where the choice goes. */
    public static class Transfer {
        public CharSequence title;
        /** "Move to My Gifts", from the wallet. */
        public boolean myGiftsOption;
        /** "Move to My Wallet" (or "Send via Fragment" without the wallet), locked for that many days. */
        public boolean tonOption;
        public int tonDays;
        /** A user, a channel (negative) or an OPTION_*. */
        public Utilities.Callback<Long> onSelected;
    }

    /** The texts and the limit of the multiple choice. */
    public static class MultiSelect {
        public CharSequence title, subtitle, button;
        public int maxCount;
        public Utilities.Callback<ArrayList<TLRPC.User>> onDone;
    }

    private static final int ID_BIRTHDAY_SETUP = 1;
    // the ids of the sections: the same user is in several of them
    private static final int SECTION_SEARCH = 1, SECTION_BIRTHDAY_TODAY = 2, SECTION_BIRTHDAY_YESTERDAY = 3,
        SECTION_BIRTHDAY_TOMORROW = 4, SECTION_SELF = 5, SECTION_HINTS = 6, SECTION_SELECTED = 7, SECTION_CONTACTS = 8;

    private static final int ID_SEARCH = 2;
    /** The place of the header's row at the top of the list, before the sections. */
    private static final int TOP_ITEMS = 1;
    private static final int HEADER_GAP_DP = 8;
    private static final int BUTTON_HEIGHT_DP = 48, BUTTON_MARGIN_DP = 12;

    private final boolean stars;
    private final BirthdayController.BirthdayState birthdays;
    private final MultiSelect multiSelect;
    private final Transfer transfer;
    private Drawable myGiftsIcon, myWalletIcon, fragmentIcon;
    /** The chosen users in the order of the taps. */
    private final LinkedHashMap<Long, TLRPC.User> selected = new LinkedHashMap<>();
    private ButtonWithCounterView button;

    private final List<TLRPC.TL_contact> contacts = new ArrayList<>();
    private final Map<String, ArrayList<TLRPC.TL_contact>> contactsMap = new HashMap<>();
    private final List<String> contactsLetters = new ArrayList<>();
    private final List<TLRPC.TL_topPeer> hints = new ArrayList<>();
    private final ArrayList<TLRPC.User> searchResult = new ArrayList<>();
    /** Channels found, when transferring a gift. */
    private final ArrayList<TLRPC.Chat> searchChats = new ArrayList<>();
    private final List<TLRPC.TL_premiumGiftCodeOption> paymentOptions = new ArrayList<>();

    private UniversalAdapter adapter;
    private boolean created;
    private String query;
    private int searchRequestId = -1;
    private boolean ignoreScroll;
    private int paddingWidth, paddingContentHeight;

    private final SimpleActionBar simpleActionBar;
    private final Drawable headerFade;

    private final Runnable searchRunnable = () -> search(query);

    public GiftRecipientSheet(Context context, int currentAccount, boolean stars, BirthdayController.BirthdayState birthdays, Theme.ResourcesProvider resourcesProvider) {
        this(context, currentAccount, stars, birthdays, null, null, resourcesProvider);
    }

    private GiftRecipientSheet(Context context, int currentAccount, boolean stars, BirthdayController.BirthdayState birthdays, MultiSelect multiSelect, Transfer transfer, Theme.ResourcesProvider resourcesProvider) {
        super(context, null, true, false, false, resourcesProvider);
        this.currentAccount = currentAccount;
        this.stars = stars;
        this.birthdays = multiSelect != null ? null : birthdays;
        this.multiSelect = multiSelect;
        this.transfer = transfer;

        topPadding = 0.35f;
        setBackgroundColorKey(Theme.key_windowBackgroundGray); // BottomSheet recolors it on theme changes
        fixNavigationBarKey(Theme.key_windowBackgroundGray);

        // the simple header instead of the sheet's bar; the bar stays out of the views, its visibility still sets the status bar
        AndroidUtilities.removeFromParent(actionBar);
        showShadow = false;

        final BaseFragmentSimpleGlass glass = new BaseFragmentSimpleGlass(glassEngine, () -> getThemedColor(Theme.key_windowBackgroundGray));

        recyclerListView.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, 0);
        recyclerListView.setSections();
        final DefaultItemAnimator itemAnimator = new DefaultItemAnimator();
        itemAnimator.setSupportsChangeAnimations(false);
        itemAnimator.setDelayAnimations(false);
        itemAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        itemAnimator.setDurations(350);
        recyclerListView.setItemAnimator(itemAnimator);
        recyclerListView.setOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE && ignoreScroll) {
                    ignoreScroll = false;
                }
            }

            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                updateHeader();
                if (recyclerListView.scrollingByUser && !ignoreScroll) {
                    AndroidUtilities.hideKeyboard(containerView);
                }
            }
        });
        recyclerListView.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (b - t != oldB - oldT) {
                AndroidUtilities.runOnUIThread(() -> adapter.update(false)); // the space at the bottom
            }
        });
        recyclerListView.setOnItemClickListener((view, position) -> {
            final UItem item = adapter.getItem(position - 1);
            if (item == null) {
                return;
            }
            if (item.id == ID_BIRTHDAY_SETUP && item.viewType == UniversalAdapter.VIEW_TYPE_TEXT) {
                openBirthdaySetup();
            } else if (transfer != null) {
                if (item.instanceOf(OptionFactory.class)) {
                    selectForTransfer(item.id);
                } else if (item.object instanceof TLRPC.User) {
                    selectForTransfer(((TLRPC.User) item.object).id);
                } else if (item.object instanceof TLRPC.Chat) {
                    selectForTransfer(-((TLRPC.Chat) item.object).id);
                }
            } else if (item.object instanceof TLRPC.User) {
                if (multiSelect != null) {
                    toggle((TLRPC.User) item.object);
                } else {
                    onUserClick((TLRPC.User) item.object);
                }
            }
        });

        simpleActionBar = new SimpleActionBar(context, resourcesProvider);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(getTitle());
        if (multiSelect != null) {
            simpleActionBar.setSubtitle(multiSelect.subtitle);
        }
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    dismiss();
                }
            }
        });
        final SimpleActionBarMenuItem searchItem = simpleActionBar.createMenu().addItem(ID_SEARCH, R.drawable.outline_header_search);
        searchItem.setContentDescription(getString(R.string.Search));
        searchItem.setIsSearchField(true).setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
            @Override
            public void onSearchExpand() {
                scrollToTop();
            }

            @Override
            public void onSearchCollapse() {
                onQueryChanged(null);
            }

            @Override
            public void onTextChanged(EditText editText) {
                onQueryChanged(editText.getText().toString());
            }
        });
        simpleActionBar.setSearchFieldHint(getString(R.string.Search));
        glass.setViews((FrameLayout) containerView, recyclerListView, simpleActionBar, resourcesProvider);
        // the sheet is wider than the screen by its shadow
        AndroidUtilities.setViewLayoutMargins(simpleActionBar, backgroundPaddingLeft, 0, backgroundPaddingLeft, 0);
        headerFade = glass.createActionBarFadeDrawable(simpleActionBar);
        simpleActionBar.setBackground(headerFade);
        glassEngine.setRoot(containerView);

        if (multiSelect != null) {
            // the button over the end of the list, the rows fade out under it
            final int buttonZone = dp(BUTTON_HEIGHT_DP + 2 * BUTTON_MARGIN_DP);
            recyclerListView.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, buttonZone);
            recyclerListView.setClipToPadding(false);

            final ChatActivityFadeView fadeView = new ChatActivityFadeView(context);
            fadeView.setupColorKey(Theme.key_windowBackgroundGray);
            fadeView.setFadeZoneBottom(buttonZone);
            fadeView.setFadeHeightBottom(dp(24));
            containerView.addView(fadeView, LayoutHelper.createFrameMarginPx(LayoutHelper.MATCH_PARENT, BUTTON_HEIGHT_DP + 2 * BUTTON_MARGIN_DP, Gravity.BOTTOM, backgroundPaddingLeft, 0, backgroundPaddingLeft, 0));

            button = new ButtonWithCounterView(context, resourcesProvider).setRound();
            button.setShowZero(false);
            button.setText(multiSelect.button, false);
            button.setOnClickListener(v -> done());
            containerView.addView(button, LayoutHelper.createFrameMarginPx(LayoutHelper.MATCH_PARENT, BUTTON_HEIGHT_DP, Gravity.BOTTOM, backgroundPaddingLeft + dp(BUTTON_MARGIN_DP), 0, backgroundPaddingLeft + dp(BUTTON_MARGIN_DP), dp(BUTTON_MARGIN_DP)));
            updateButton(false);
        }

        contacts.addAll(ContactsController.getInstance(currentAccount).contacts);
        contactsMap.putAll(ContactsController.getInstance(currentAccount).usersSectionsDict);
        contactsLetters.addAll(ContactsController.getInstance(currentAccount).sortedUsersSectionsArray);
        hints.addAll(MediaDataController.getInstance(currentAccount).hints);
        if (!stars && multiSelect == null && transfer == null) {
            BoostRepository.loadGiftOptions(currentAccount, null, options -> {
                paymentOptions.clear();
                paymentOptions.addAll(options);
            });
            StarsController.getInstance(currentAccount).loadStarGifts();
        }
        created = true;
        adapter.update(false);
    }

    @Override
    protected CharSequence getTitle() {
        if (multiSelect != null) {
            return multiSelect.title;
        }
        if (transfer != null) {
            return transfer.title;
        }
        return getString(stars ? R.string.GiftStarsTitle : R.string.GiftTelegramPremiumOrStarsTitle);
    }

    @Override
    protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
        adapter = new UniversalAdapter(listView, getContext(), currentAccount, 0, this::fillItems, resourcesProvider);
        adapter.setApplyBackground(false);
        return adapter;
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        adapter.itemsOffset = 1;
        if (!created) {
            return; // called from the super constructor, before the fields
        }
        items.add(UItem.asSpace(getHeaderRowHeight()));
        int height = 0;
        if (isSearching()) {
            if (searchResult.isEmpty() && searchChats.isEmpty()) {
                if (searchRequestId >= 0) {
                    height += addLoading(items);
                } else {
                    items.add(ChatAttachAlertAudioLayout.EmptyView.Factory.as(getString(R.string.NoResult), getString(R.string.SearchEmptyViewFilteredSubtitle2)));
                    height += dp(200);
                }
            } else {
                height += addSection(items, SECTION_SEARCH, null, searchResult, null);
                height += addChats(items, searchResult.isEmpty());
            }
        } else {
            final TLRPC.UserFull userFull = MessagesController.getInstance(currentAccount).getUserFull(UserConfig.getInstance(currentAccount).getClientUserId());
            if (userFull == null) {
                MessagesController.getInstance(currentAccount).loadFullUser(UserConfig.getInstance(currentAccount).getCurrentUser(), 0, true);
            }
            if (transfer != null) {
                height += addTransferOptions(items);
            }
            if (!stars && multiSelect == null && transfer == null && userFull != null && userFull.birthday == null) {
                items.add(UItem.asButton(ID_BIRTHDAY_SETUP, R.drawable.menu_birthday, getString(R.string.GiftsBirthdaySetup)).accent());
                height += dp(50);
            }
            if (birthdays != null) {
                height += addSection(items, SECTION_BIRTHDAY_TODAY, getString(R.string.BirthdayToday), birthdays.today, null);
                height += addSection(items, SECTION_BIRTHDAY_YESTERDAY, getString(R.string.BirthdayYesterday), birthdays.yesterday, null);
                height += addSection(items, SECTION_BIRTHDAY_TOMORROW, getString(R.string.BirthdayTomorrow), birthdays.tomorrow, null);
            }
            final TLRPC.User self = UserConfig.getInstance(currentAccount).getCurrentUser();
            if (!stars && multiSelect == null && transfer == null && self != null) {
                final ArrayList<TLRPC.User> selfList = new ArrayList<>(1);
                selfList.add(self);
                height += addSection(items, SECTION_SELF, getString(R.string.Gift2MyselfSection), selfList, getString(R.string.Gift2Myself));
            }

            final MessagesController messagesController = MessagesController.getInstance(currentAccount);
            final ArrayList<TLRPC.User> users = new ArrayList<>();
            for (final TLRPC.TL_topPeer hint : hints) {
                final TLRPC.User user = messagesController.getUser(hint.peer.user_id);
                if (user == null || user.self || UserObject.isDeleted(user) || isBirthday(user.id)) {
                    continue;
                }
                users.add(user);
            }
            if (!selected.isEmpty()) {
                // the ones chosen in the search and not in the lists below: first, or they are nowhere to be seen
                final HashSet<Long> listed = new HashSet<>();
                for (final TLRPC.User user : users) {
                    listed.add(user.id);
                }
                for (final TLRPC.TL_contact contact : contacts) {
                    listed.add(contact.user_id);
                }
                final ArrayList<TLRPC.User> found = new ArrayList<>();
                for (final TLRPC.User user : selected.values()) {
                    if (!listed.contains(user.id)) {
                        found.add(user);
                    }
                }
                height += addSection(items, SECTION_SELECTED, null, found, null);
            }
            height += addSection(items, SECTION_HINTS, getString(R.string.GiftPremiumFrequentContacts), users, null);

            final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
            for (int i = 0; i < contactsLetters.size(); ++i) {
                final String letter = contactsLetters.get(i);
                final ArrayList<TLRPC.TL_contact> letterContacts = contactsMap.get(letter);
                if (letterContacts == null) {
                    continue;
                }
                users.clear();
                for (final TLRPC.TL_contact contact : letterContacts) {
                    if (contact.user_id == selfId || isBirthday(contact.user_id)) {
                        continue;
                    }
                    final TLRPC.User user = messagesController.getUser(contact.user_id);
                    if (user != null) {
                        users.add(user);
                    }
                }
                height += addSection(items, SECTION_CONTACTS + i, letter.toUpperCase(), users, null);
            }
        }
        items.add(UItem.asShadow(null));
        height += dp(12);
        // enough for the sheet to reach the top of the screen, where the header stops (see updateHeader); the heights above
        // are the smallest ones, a bit more scroll is fine
        items.add(UItem.asSpace(Math.max(0, getListHeight() - AndroidUtilities.statusBarHeight - getHeaderRowHeight() - height + dp(2))));
    }

    /** Not displaySize: on a folded Fold it can still be the inner screen's. */
    private int getListHeight() {
        final int height = recyclerListView.getMeasuredHeight();
        return height > 0 ? height : AndroidUtilities.displaySize.y;
    }

    private int addSection(ArrayList<UItem> items, int sectionId, CharSequence header, List<TLRPC.User> users, CharSequence subtitle) {
        int height = 0;
        boolean empty = true;
        for (final TLRPC.User user : users) {
            if (user == null || user.bot || UserObject.isService(user.id)) {
                continue;
            }
            if (multiSelect != null && (user.self || UserObject.isDeleted(user))) {
                continue;
            }
            if (empty) {
                empty = false;
                height += startSection(items, header);
            }
            if (multiSelect != null) {
                items.add(CheckUserFactory.as(sectionId, user, selected.containsKey(user.id)));
            } else {
                items.add(UserFactory.as(sectionId, user, subtitle, subtitle == null && transfer == null ? openOptions(user) : null));
            }
            height += dp(56);
        }
        return height;
    }

    /** The channels found, after the users in the same section (or as one of their own). */
    private int addChats(ArrayList<UItem> items, boolean newSection) {
        int height = 0;
        for (int i = 0; i < searchChats.size(); ++i) {
            if (i == 0 && newSection) {
                height += startSection(items, null);
            }
            items.add(ChatFactory.as(searchChats.get(i)));
            height += dp(56);
        }
        return height;
    }

    /** Where else the gift goes: the wallet (or Fragment), own gifts. */
    private int addTransferOptions(ArrayList<UItem> items) {
        final int start = items.size();
        if (transfer.myGiftsOption) {
            if (myGiftsIcon == null) {
                myGiftsIcon = createOptionIcon(R.drawable.filled_gift_send, getThemedColor(Theme.key_featuredStickers_addButton));
            }
            items.add(OptionFactory.as(OPTION_MY_GIFTS, myGiftsIcon, getString(R.string.Gift2MoveToMyGifts), null));
        }
        if (transfer.tonOption) {
            final CharSequence locked = transfer.tonDays > 0 ? LocaleController.formatPluralString("Gift2ExportTONUnlocksIn", transfer.tonDays) : null;
            if (MessagesController.getInstance(currentAccount).config.walletAvailable.get()) {
                if (myWalletIcon == null) {
                    myWalletIcon = createOptionIcon(R.drawable.filled_wallet_move, getThemedColor(Theme.key_featuredStickers_addButton));
                }
                final String address = GramWallet.getInstance(currentAccount).getAddress();
                CharSequence subtitle = locked;
                if (subtitle == null && address != null && address.length() >= 20) {
                    subtitle = formatAddressChips(address, getThemedColor(Theme.key_dialogTextGray3));
                }
                items.add(OptionFactory.as(OPTION_MY_WALLET, myWalletIcon, getString(R.string.Gift2MoveToMyWallet), subtitle));
            } else {
                if (fragmentIcon == null) {
                    fragmentIcon = createOptionIcon(R.drawable.fragment, 0xFF000000);
                }
                items.add(OptionFactory.as(OPTION_FRAGMENT, fragmentIcon, getString(R.string.Gift2SendViaFragment), locked));
            }
        }
        return (items.size() - start) * dp(56);
    }

    // "UQAl 1dVi v8··2d YKpL Jo3A": address chunks as chips, the middle one fading out in its center
    public static CharSequence formatAddressChips(String address, int textColor) {
        final int n = address.length();
        final String[] chunks = {
            address.substring(0, 4),
            address.substring(4, 8),
            address.substring(8, 10) + address.substring(n - 10, n - 8),
            address.substring(n - 8, n - 4),
            address.substring(n - 4, n)
        };
        final SpannableStringBuilder sb = new SpannableStringBuilder();
        for (int i = 0; i < chunks.length; ++i) {
            final int start = sb.length();
            sb.append(chunks[i]);
            sb.setSpan(new AddressChipSpan(textColor, i == 2), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    private static class AddressChipSpan extends ReplacementSpan {
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final boolean fade;

        AddressChipSpan(int textColor, boolean fade) {
            this.fade = fade;
            textPaint.setTypeface(AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_MONO));
            textPaint.setTextSize(dp(13));
            textPaint.setColor(textColor);
            backgroundPaint.setColor(Theme.multAlpha(textColor, 0.08f));
        }

        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, @Nullable Paint.FontMetricsInt fm) {
            if (fm != null) {
                paint.getFontMetricsInt(fm);
            }
            return (int) Math.ceil(textPaint.measureText(text, start, end)) + dp(8 + 3);
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, @NonNull Paint paint) {
            final float textWidth = textPaint.measureText(text, start, end);
            final float cy = (top + bottom) / 2f;
            rect.set(x, cy - dp(9.5f), x + textWidth + dp(8), cy + dp(9.5f));
            canvas.drawRoundRect(rect, dp(6), dp(6), backgroundPaint);
            if (fade) {
                final int color = textPaint.getColor(), clear = Theme.multAlpha(color, 0);
                final float l = x + dp(4);
                textPaint.setShader(new LinearGradient(l, 0, l + textWidth, 0, new int[] { color, clear, clear, color }, new float[] { .17f, .41f, .59f, .87f }, Shader.TileMode.CLAMP));
            }
            final Paint.FontMetrics fm = textPaint.getFontMetrics();
            canvas.drawText(text, start, end, x + dp(4), cy - (fm.ascent + fm.descent) / 2f, textPaint);
            textPaint.setShader(null);
        }
    }

    private Drawable createOptionIcon(int iconResId, int backgroundColor) {
        final Drawable drawable = getContext().getResources().getDrawable(iconResId).mutate();
        drawable.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
        final CombinedDrawable icon = new CombinedDrawable(Theme.createCircleDrawable(dp(40), backgroundColor), drawable);
        icon.setIconSize(dp(24), dp(24));
        return icon;
    }

    private void selectForTransfer(long dialogId) {
        AndroidUtilities.hideKeyboard(simpleActionBar);
        if (transfer.onSelected != null) {
            transfer.onSelected.run(dialogId);
        }
    }

    private int startSection(ArrayList<UItem> items, CharSequence header) {
        int height = 0;
        if (items.size() > TOP_ITEMS) {
            items.add(UItem.asShadow(null));
            height += dp(12);
        }
        if (header != null) {
            items.add(UItem.asHeader(header));
            height += dp(40);
        }
        return height;
    }

    private int addLoading(ArrayList<UItem> items) {
        final int height = startSection(items, null);
        for (int i = 0; i < 3; ++i) {
            items.add(UItem.asFlicker(i, FlickerLoadingView.USERS_TYPE));
        }
        return height + dp(3 * 56);
    }

    private boolean isBirthday(long userId) {
        return birthdays != null && birthdays.contains(userId);
    }

    private boolean isSearching() {
        return !TextUtils.isEmpty(query);
    }

    private void onQueryChanged(String text) {
        if (TextUtils.equals(query, text)) {
            return;
        }
        query = text;
        AndroidUtilities.cancelRunOnUIThread(searchRunnable);
        cancelSearch();
        searchResult.clear();
        searchChats.clear();
        if (isSearching()) {
            searchRequestId = 0; // loading, until the request is sent
            AndroidUtilities.runOnUIThread(searchRunnable, 350);
        }
        adapter.update(true);
    }

    private void cancelSearch() {
        if (searchRequestId > 0) {
            ConnectionsManager.getInstance(currentAccount).cancelRequest(searchRequestId, true);
        }
        searchRequestId = -1;
    }

    private void search(String query) {
        if (TextUtils.isEmpty(query)) {
            return;
        }
        final TLRPC.TL_contacts_search req = new TLRPC.TL_contacts_search();
        req.q = query;
        req.limit = 50;
        searchRequestId = ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (!TextUtils.equals(this.query, query)) {
                return;
            }
            searchRequestId = -1;
            searchResult.clear();
            searchChats.clear();
            if (res instanceof TLRPC.TL_contacts_found) {
                final TLRPC.TL_contacts_found found = (TLRPC.TL_contacts_found) res;
                final MessagesController messagesController = MessagesController.getInstance(currentAccount);
                messagesController.putUsers(found.users, false);
                messagesController.putChats(found.chats, false);
                final HashSet<Long> added = new HashSet<>();
                addSearchResults(found.my_results, added);
                addSearchResults(found.results, added);
            }
            adapter.update(true);
        }));
    }

    private void addSearchResults(ArrayList<TLRPC.Peer> peers, HashSet<Long> added) {
        final MessagesController messagesController = MessagesController.getInstance(currentAccount);
        for (final TLRPC.Peer peer : peers) {
            final long dialogId = DialogObject.getPeerDialogId(peer);
            if (dialogId == 0 || !added.add(dialogId)) {
                continue;
            }
            if (dialogId < 0) {
                // a gift goes to a channel too
                final TLRPC.Chat chat = messagesController.getChat(-dialogId);
                if (transfer != null && chat != null && ChatObject.isChannelAndNotMegaGroup(chat)) {
                    searchChats.add(chat);
                }
                continue;
            }
            final TLRPC.User user = messagesController.getUser(dialogId);
            if (user != null) {
                searchResult.add(user);
            }
        }
    }

    private void onUserClick(TLRPC.User user) {
        AndroidUtilities.hideKeyboard(simpleActionBar);
        if (stars) {
            final StarsIntroActivity.GiftStarsSheet sheet = new StarsIntroActivity.GiftStarsSheet(getContext(), resourcesProvider, user, this::dismiss);
            if (!AndroidUtilities.isTablet()) {
                sheet.makeAttached(attachedFragment);
            }
            sheet.show();
            return;
        }
        if (UserObject.areGiftsDisabled(user.id)) {
            BulletinFactory.of(container, resourcesProvider).createSimpleBulletin(R.raw.error, AndroidUtilities.replaceTags(LocaleController.formatString(R.string.UserDisallowedGifts, DialogObject.getShortName(user.id)))).show();
            return;
        }
        final List<TLRPC.TL_premiumGiftCodeOption> options = BoostRepository.filterGiftOptionsByBilling(BoostRepository.filterGiftOptions(paymentOptions, 1));
        new GiftSheet(getContext(), currentAccount, user.id, options, this::dismiss)
            .setBirthday(isBirthday(user.id))
            .show();
    }

    private void toggle(TLRPC.User user) {
        if (selected.remove(user.id) == null) {
            if (selected.size() >= multiSelect.maxCount) {
                BulletinFactory.of(container, resourcesProvider)
                    .createSimpleBulletin(R.raw.chats_infotip, LocaleController.formatPluralString("BotMultiContactsSelectorLimit", multiSelect.maxCount))
                    .show(true);
                try {
                    container.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                } catch (Exception ignore) {}
                return;
            }
            selected.put(user.id, user);
        }
        final boolean checked = selected.containsKey(user.id);
        // the user can be in several sections: all of their rows, the ones off the screen too
        for (int i = 0; i < adapter.getItemCount(); ++i) {
            final UItem item = adapter.getItem(i);
            if (item != null && item.object instanceof TLRPC.User && item.dialogId == user.id) {
                item.checked = checked;
            }
        }
        for (int i = 0; i < recyclerListView.getChildCount(); ++i) {
            final View child = recyclerListView.getChildAt(i);
            if (child instanceof SelectorUserCell) {
                final TLRPC.User cellUser = ((SelectorUserCell) child).getUser();
                if (cellUser != null && cellUser.id == user.id) {
                    ((SelectorUserCell) child).setChecked(checked, true);
                }
            }
        }
        updateButton(true);
    }

    private void updateButton(boolean animated) {
        if (button == null) {
            return;
        }
        button.setCount(selected.size(), animated);
        button.setEnabled(!selected.isEmpty());
    }

    private void done() {
        if (selected.isEmpty()) {
            return;
        }
        final ArrayList<TLRPC.User> users = new ArrayList<>(selected.values());
        dismiss();
        if (multiSelect.onDone != null) {
            multiSelect.onDone.run(users);
        }
    }

    private View.OnClickListener openOptions(TLRPC.User user) {
        return view -> ItemOptions.makeOptions(container, resourcesProvider, (View) view.getParent())
            .add(R.drawable.profile_discuss, getString(R.string.SendMessage), () -> openFragment(new ChatActivity(userArgs(user))))
            .add(R.drawable.msg_openprofile, getString(R.string.OpenProfile), () -> openFragment(new ProfileActivity(userArgs(user))))
            .setScrimViewBackground(recyclerListView.getClipBackground((View) view.getParent()))
            .show();
    }

    private static Bundle userArgs(TLRPC.User user) {
        final Bundle args = new Bundle();
        args.putLong("user_id", user.id);
        return args;
    }

    private void openFragment(BaseFragment fragment) {
        final BaseFragment baseFragment = getBaseFragment();
        if (baseFragment != null) {
            baseFragment.presentFragment(fragment);
            return;
        }
        final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
        if (lastFragment == null) {
            return;
        }
        final BaseFragment.BottomSheetParams params = new BaseFragment.BottomSheetParams();
        params.transitionFromLeft = true;
        params.allowNestedScroll = false;
        lastFragment.showAsSheet(fragment, params);
    }

    /** The header's row in the list: the header and a gap before the first section, as under the simple headers. */
    private static int getHeaderRowHeight() {
        return ActionBar.getCurrentActionBarHeight() + dp(HEADER_GAP_DP);
    }

    /**
     * The sheet up to the top of the screen, the header stopped there: for the search. A scroll by the distance, not to the
     * position: the keyboard resizes the list meanwhile, the update of the bottom space made a scroller to the position go
     * past it.
     */
    private void scrollToTop() {
        final float rowTop = getHeaderRowTop();
        if (rowTop == -Float.MAX_VALUE) {
            // scrolled far: the results replace the rows, they start right under the header
            layoutManager.scrollToPositionWithOffset(TOP_ITEMS, AndroidUtilities.statusBarHeight - 1 - (int) recyclerListView.getY());
            return;
        }
        if (rowTop <= AndroidUtilities.statusBarHeight || rowTop == Float.MAX_VALUE) {
            return; // already there
        }
        ignoreScroll = true;
        recyclerListView.smoothScrollBy(0, (int) (rowTop - AndroidUtilities.statusBarHeight) + 1, CubicBezierInterpolator.EASE_OUT_QUINT);
    }

    /** The top of the header's row in the sheet; -Float.MAX_VALUE when scrolled away, Float.MAX_VALUE before the layout. */
    private float getHeaderRowTop() {
        float rowTop = Float.MAX_VALUE;
        for (int i = 0; i < recyclerListView.getChildCount(); ++i) {
            final View child = recyclerListView.getChildAt(i);
            final int position = recyclerListView.getChildAdapterPosition(child);
            if (position == TOP_ITEMS) {
                return child.getY() + recyclerListView.getY();
            } else if (position > TOP_ITEMS) {
                rowTop = -Float.MAX_VALUE; // the row is scrolled away, unless found later
            }
        }
        return rowTop;
    }

    /** The header's row is the first item of the list: the header follows it, up to the top of the screen. */
    private void updateHeader() {
        float rowTop = getHeaderRowTop();
        if (rowTop == Float.MAX_VALUE) {
            rowTop = recyclerListView.getHeight(); // not laid out yet
        }
        final float translation = Math.max(0, rowTop - AndroidUtilities.statusBarHeight);
        simpleActionBar.setTranslationY(translation);
        // the fade under the header only at the top of the screen, over the content scrolled under it
        headerFade.setAlpha((int) (0xFF * Utilities.clamp01(1f - translation / dp(24))));
    }

    /**
     * The sheet's padding on top is a part of contentHeight: the height without the keyboard, or the list would jump up
     * as the keyboard opens for the search.
     */
    @Override
    protected void onPreMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onPreMeasure(widthMeasureSpec, heightMeasureSpec);
        final int width = View.MeasureSpec.getSize(widthMeasureSpec);
        if (width != paddingWidth) {
            paddingWidth = width;
            paddingContentHeight = 0;
        }
        contentHeight = paddingContentHeight = Math.max(paddingContentHeight, contentHeight);
    }

    @Override
    protected void preDrawInternal(Canvas canvas, View parent) {
        updateHeader();
        super.preDrawInternal(canvas, parent);
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        final NotificationCenter notificationCenter = NotificationCenter.getInstance(currentAccount);
        notificationCenter.addWeakObserver(this, NotificationCenter.giftsToUserSent);
        notificationCenter.addWeakObserver(this, NotificationCenter.userInfoDidLoad);
        notificationCenter.addWeakObserver(this, NotificationCenter.contactsDidLoad);
        notificationCenter.addWeakObserver(this, NotificationCenter.reloadHints);
    }

    @Override
    public void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        final NotificationCenter notificationCenter = NotificationCenter.getInstance(currentAccount);
        notificationCenter.removeObserver(this, NotificationCenter.giftsToUserSent);
        notificationCenter.removeObserver(this, NotificationCenter.userInfoDidLoad);
        notificationCenter.removeObserver(this, NotificationCenter.contactsDidLoad);
        notificationCenter.removeObserver(this, NotificationCenter.reloadHints);
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.giftsToUserSent) {
            dismiss();
        } else if (id == NotificationCenter.contactsDidLoad) {
            if (contacts.isEmpty()) {
                final ContactsController contactsController = ContactsController.getInstance(currentAccount);
                contacts.addAll(contactsController.contacts);
                contactsMap.putAll(contactsController.usersSectionsDict);
                contactsLetters.addAll(contactsController.sortedUsersSectionsArray);
                adapter.update(true);
            }
        } else if (id == NotificationCenter.reloadHints) {
            if (hints.isEmpty()) {
                hints.addAll(MediaDataController.getInstance(currentAccount).hints);
                adapter.update(true);
            }
        } else if (id == NotificationCenter.userInfoDidLoad) {
            adapter.update(true);
        }
    }

    @Override
    public void onThemeColorsChanged() {
        super.onThemeColorsChanged();
        if (myGiftsIcon != null || myWalletIcon != null || fragmentIcon != null) {
            myGiftsIcon = myWalletIcon = fragmentIcon = null;
            adapter.update(false);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        adapter.update(false);
    }

    @Override
    public void onBackPressed() {
        if (simpleActionBar.onBackPressed()) {
            return;
        }
        super.onBackPressed();
    }

    @Override
    public void dismiss() {
        AndroidUtilities.hideKeyboard(simpleActionBar);
        super.dismiss();
    }

    @Override
    public void dismissInternal() {
        super.dismissInternal();
        instance = null;
        AndroidUtilities.cancelRunOnUIThread(searchRunnable);
        cancelSearch();
    }

    private void openBirthdaySetup() {
        AlertsCreator.createBirthdayPickerDialog(getContext(), getString(R.string.EditProfileBirthdayTitle), getString(R.string.EditProfileBirthdayButton), null, birthday -> {
            final TL_account.updateBirthday req = new TL_account.updateBirthday();
            req.flags |= 1;
            req.birthday = birthday;
            final TLRPC.UserFull userFull = MessagesController.getInstance(currentAccount).getUserFull(UserConfig.getInstance(currentAccount).getClientUserId());
            final TL_account.TL_birthday oldBirthday = userFull != null ? userFull.birthday : null;
            if (userFull != null) {
                userFull.flags2 |= 32;
                userFull.birthday = birthday;
            }
            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                if (res instanceof TLRPC.TL_boolTrue) {
                    BulletinFactory.of(container, resourcesProvider)
                        .createSimpleBulletin(R.raw.contact_check, getString(R.string.PrivacyBirthdaySetDone))
                        .setDuration(Bulletin.DURATION_PROLONG)
                        .show();
                    return;
                }
                if (userFull != null) {
                    if (oldBirthday == null) {
                        userFull.flags2 &= ~32;
                    } else {
                        userFull.flags2 |= 32;
                    }
                    userFull.birthday = oldBirthday;
                    MessagesStorage.getInstance(currentAccount).updateUserInfo(userFull, false);
                }
                if (err != null && err.text != null && err.text.startsWith("FLOOD_WAIT_")) {
                    new AlertDialog.Builder(getContext(), resourcesProvider)
                        .setTitle(getString(R.string.PrivacyBirthdayTooOftenTitle))
                        .setMessage(getString(R.string.PrivacyBirthdayTooOftenMessage))
                        .setPositiveButton(getString(R.string.OK), null)
                        .show();
                } else {
                    BulletinFactory.of(container, resourcesProvider)
                        .createSimpleBulletin(R.raw.error, getString(R.string.UnknownError))
                        .show();
                }
                adapter.update(true);
            }), ConnectionsManager.RequestFlagDoNotWaitFloodWait);

            MessagesController.getInstance(currentAccount).invalidateContentSettings();
            MessagesController.getInstance(currentAccount).removeSuggestion(0, "BIRTHDAY_SETUP");
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.newSuggestionsAvailable);
            adapter.update(true);
        }, () -> {
            if (getBaseFragment() == null) {
                return;
            }
            final BaseFragment.BottomSheetParams params = new BaseFragment.BottomSheetParams();
            params.transitionFromLeft = true;
            params.allowNestedScroll = false;
            getBaseFragment().showAsSheet(new PrivacyControlActivity(PrivacyControlActivity.PRIVACY_RULES_TYPE_BIRTHDAY), params);
        }, false, false, resourcesProvider).show();
    }

    /** A user in a section: the cell of the selectors without its own background, the section draws it. */
    public static class UserFactory extends UItem.UItemFactory<SelectorUserCell> {
        static { setup(new UserFactory()); }

        @Override
        public SelectorUserCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            final SelectorUserCell cell = new SelectorUserCell(context, false, false, resourcesProvider, false);
            cell.setCellBackgroundVisible(false);
            return cell;
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            final SelectorUserCell cell = (SelectorUserCell) view;
            cell.setUser((TLRPC.User) item.object);
            if (item.subtext != null) {
                cell.setSubtitle(item.subtext);
                cell.setSubtitleColorKey(Theme.key_dialogTextGray3);
            }
            cell.setOptions(item.clickCallback);
            cell.setDivider(divider);
        }

        public static UItem as(int sectionId, TLRPC.User user, CharSequence subtitle, View.OnClickListener options) {
            final UItem item = UItem.ofFactory(UserFactory.class);
            item.id = sectionId;
            item.dialogId = user.id;
            item.object = user;
            item.subtext = subtitle;
            item.clickCallback = options;
            return item;
        }
    }

    /** A row of the transfer's own (the wallet, own gifts, Fragment): an icon in a circle instead of the avatar. */
    public static class OptionFactory extends UItem.UItemFactory<SelectorUserCell> {
        static { setup(new OptionFactory()); }

        @Override
        public SelectorUserCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            final SelectorUserCell cell = new SelectorUserCell(context, false, false, resourcesProvider, false);
            cell.setCellBackgroundVisible(false);
            return cell;
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            final SelectorUserCell cell = (SelectorUserCell) view;
            cell.setCustomUser(item.drawable, item.text, item.subtext);
            cell.setDivider(divider);
        }

        public static UItem as(long id, Drawable icon, CharSequence title, CharSequence subtitle) {
            final UItem item = UItem.ofFactory(OptionFactory.class);
            item.id = (int) id;
            item.drawable = icon;
            item.text = title;
            item.subtext = subtitle;
            return item;
        }
    }

    /** A channel found: a gift goes there too. */
    public static class ChatFactory extends UItem.UItemFactory<SelectorUserCell> {
        static { setup(new ChatFactory()); }

        @Override
        public SelectorUserCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            final SelectorUserCell cell = new SelectorUserCell(context, false, false, resourcesProvider, false);
            cell.setCellBackgroundVisible(false);
            return cell;
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            final SelectorUserCell cell = (SelectorUserCell) view;
            final TLRPC.Chat chat = (TLRPC.Chat) item.object;
            cell.setChat(chat, chat.participants_count);
            cell.setDivider(divider);
        }

        public static UItem as(TLRPC.Chat chat) {
            final UItem item = UItem.ofFactory(ChatFactory.class);
            item.id = SECTION_SEARCH;
            item.dialogId = -chat.id;
            item.object = chat;
            return item;
        }
    }

    /** The same row for the multiple choice: a blue check on the avatar, as when picking chats. */
    public static class CheckUserFactory extends UItem.UItemFactory<SelectorUserCell> {
        static { setup(new CheckUserFactory()); }

        @Override
        public SelectorUserCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            final SelectorUserCell cell = new SelectorUserCell(context, false, true, resourcesProvider, false);
            cell.setCellBackgroundVisible(false);
            return cell;
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            final SelectorUserCell cell = (SelectorUserCell) view;
            cell.setUser((TLRPC.User) item.object);
            cell.setChecked(item.checked, false);
            cell.setDivider(divider);
        }

        public static UItem as(int sectionId, TLRPC.User user, boolean checked) {
            final UItem item = UItem.ofFactory(CheckUserFactory.class);
            item.id = sectionId;
            item.dialogId = user.id;
            item.object = user;
            item.checked = checked;
            return item;
        }
    }
}
