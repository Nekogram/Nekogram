package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.ValueAnimator;
import android.os.Build;
import android.os.SystemClock;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.text.style.ClickableSpan;
import android.text.style.URLSpan;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FeedReports;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FeedTelemetry;
import org.telegram.messenger.browser.Browser;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;

import org.telegram.messenger.Utilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.SimpleActionBarMenuItem;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.Components.blur3.utils.Blur3Utils;
import org.telegram.utils.glass.source.GlassSourceRenderNode;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.FeedCategoriesCell;
import org.telegram.ui.Cells.FeedItemCell;
import org.telegram.ui.Cells.FeedPromptCell;
import org.telegram.ui.Cells.FeedPinchArt;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.FormattedDateSpan;
import org.telegram.ui.Components.URLSpanUserMention;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.TranslateAlert2;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProviderThemed;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.Components.FilterTabsView;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.FragmentSearchField;
import org.telegram.ui.Components.FeedRefreshLayout;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Cells.FeedAdCell;
import org.telegram.ui.Components.Premium.PremiumFeatureBottomSheet;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.RecyclerAnimationScrollHelper;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.RLottieImageView;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Components.inset.WindowAnimatedInsetsProvider;
import org.telegram.ui.Components.ViewPagerFixed;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;

import tw.nekomimi.nekogram.NekoConfig;

public class NewsActivity extends BaseFragment implements MainTabsActivity.TabFragmentDelegate, NotificationCenter.NotificationCenterDelegate, WindowAnimatedInsetsProvider.Listener {

    private GlassSourceColor saveInterestsBlurSource;

    @Override
    public void onThemeColorsChanged() {
        super.onThemeColorsChanged();
        try {
            if (saveInterestsBlurSource != null) {
                saveInterestsBlurSource.setColor(getThemedColor(Theme.key_windowBackgroundWhite));
            }
            if (searchField != null) searchField.updateColors();
            int pillColor = getThemedColor(Theme.key_windowBackgroundWhiteBlueText);
            for (int i = 0; i < 2; i++) {
                FeedState state = feeds[i];
                // [NEWS-NEW-POSTS] the island button: white label and arrow on the accent pill
                int label = getThemedColor(Theme.key_featuredStickers_buttonText);
                if (state.newPostsText != null) state.newPostsText.setTextColor(label);
                if (state.newPostsArrow != null) state.newPostsArrow.setColorFilter(new PorterDuffColorFilter(label, PorterDuff.Mode.SRC_IN));
                if (state.newPostsContent != null) state.newPostsContent.setBackground(newPostsPillBackground());
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
    private static final int PAGE_SIZE = 30;
    private static final int FEED_CACHE_LIMIT = 300;
    // [NEWS-OPEN] For you opened this long after it was last on screen: the New posts pill, then a new feed at once
    private static final long FOR_YOU_NEW_POSTS_MS = 10L * 60L * 1000L, FOR_YOU_START_OVER_MS = 60L * 60L * 1000L;
    private static final String FOR_YOU_VIEWED_KEY = "news_for_you_viewed", FOR_YOU_POST_KEY = "news_for_you_post", FOR_YOU_OFFSET_KEY = "news_for_you_offset";
    private static final int RETRY = -1;
    private static final int RETRY_CATEGORIES = -2;
    private static final int ADDED = 1, SEARCH = 2;
    private static final int MODE_TOGGLE = 1;
    private static final String EXPANDED_KEY = "news_expanded";
    private static final float MORPH_STIFFNESS = 460f;
    private final FeedState[] feeds = {new FeedState(), new FeedState(), new FeedState()};
    private final ArrayList<TLGen_feed_InterestCategory> categories = new ArrayList<>();
    private final HashSet<Integer> selectedCategories = new HashSet<>();
    private final HashSet<Integer> savedCategories = new HashSet<>();
    private boolean savingCategories, destroyed, categoriesLoading, categoriesError, categoriesSaved;
    private int lastFontSize = SharedConfig.fontSize;
    private ViewPagerFixed pager;
    private FilterTabsView tabs;
    // The chat list's search pill under the header; it scrolls away with the feed and opens the search mode.
    private FragmentSearchField searchField;
    private float searchFieldOpen;
    private ValueAnimator searchFieldAnimator;
    private int navigationBarHeight;
    private ProfileActivity.Button2 saveInterestsPill;
    private ButtonWithCounterView saveInterestsButton;
    private Boolean saveInterestsPillVisible;
    private View headerFade;
    private ActionBarMenuItem modeToggle;
    private boolean searching, searchResultsVisible;
    private int imeHeight, targetImeHeight;
    private String searchQuery = "";
    private Runnable searchRunnable;
    private SimpleActionBarMenu headerMenu;
    private boolean expandedMode = MessagesController.getGlobalMainSettings().getBoolean(EXPANDED_KEY, false);
    // Compact (0) to Expanded (1), for every row the user hasn't switched on its own.
    private final MorphValue mode = new MorphValue(expandedMode ? 1f : 0f, expandedMode ? 1f : 0f);
    // Rows switched by a swipe, per tab; a switch of the feed's mode takes them along and forgets them.
    private final HashMap<String, MorphValue> rowModes = new HashMap<>();
    // Expanded posts whose Show more was tapped, for the screen's lifetime.
    private final HashMap<String, MorphValue> showMore = new HashMap<>();
    // What each list keeps in place while its rows change height.
    private final Anchor[] anchors = new Anchor[3];
    // Each list's reads (For you feed, Added added, the search's search), and the action timed until the user is back.
    private final FeedReports.Reads[] reads = new FeedReports.Reads[3];
    private final Runnable telemetryTick = this::telemetryTick;
    private final FeedTelemetry.Timed timed = FeedReports.timed(currentAccount);
    private String timedLink;
    private boolean wasSelected;
    private int lastSelectedPage = -1;
    // [NEWS-OPEN] when For you was last on screen, ms (0: not known)
    private long forYouViewedAt;
    private boolean forYouOnView;
    // [NEWS-SETTINGS] the tab News shows (FeedSettings.open_added); a switch by the user is saved with feed.setSelectedTab
    private int shownTab;
    private boolean restoringTab, tabChosen;

    private static class FeedState {
        final ArrayList<Object> items = new ArrayList<>();
        final HashSet<String> messageKeys = new HashSet<>();
        // Album row message -> all album messages sorted by id.
        final IdentityHashMap<MessageObject, ArrayList<MessageObject>> albums = new IdentityHashMap<>();
        // A post's read key (`readKey`: an album by its grouped id) -> the first answer's recommendation and the item's rank
        // in it (For you, search), and the id it is reported under: an album's lowest part listed, in whatever order.
        final HashMap<String, FeedTelemetry.Attribution> recs = new HashMap<>();
        final HashMap<String, Integer> postIds = new HashMap<>();
        final HashSet<String> unseenNewPosts = new HashSet<>();
        /** For you's posts (readKey) that have been on screen */
        final HashSet<String> seen = new HashSet<>();
        UniversalRecyclerView list;
        RecyclerAnimationScrollHelper scrollHelper;
        FeedRefreshLayout refreshLayout;
        FrameLayout newPostsPillContainer;
        ProfileActivity.Button2 newPostsPill;
        View newPostsContent;
        ImageView newPostsArrow;
        TextView newPostsText;
        Boolean newPostsPillVisible;
        View emptyView;
        FlickerLoadingView loadingView;
        int caughtUpMessage = Utilities.random.nextInt(3);
        boolean loading, loaded, endReached, error, refreshPending, refreshing, retryRefresh;
        /** For you's next request asks for new recommendations (feed.getForYou refresh): a pull, the New posts pill, a feed started over */
        boolean askNew;
        /** the answer on its way is dropped and asked for again */
        boolean stale;
        /** the refresh comes from the New posts pill, which is back if it fails */
        boolean fromPill;
        boolean cacheLoading, cacheLoaded, openRefreshInFlight, wantsOpenRefresh, hasNewer;
        TLGen_FeedPosition offset, readPosition;
        Runnable readRunnable;
        // [NEWS-ADS] A post's (readKey) height when it was last laid out: the gap between two ads is measured with them.
        final HashMap<String, Integer> heights = new HashMap<>();
    }

    // [NEWS-SOURCES] Added's sources card: which one shows (NewsSettings.CARD_*), the one folding away
    private int sourcesFoldingCard;
    private final HashSet<Integer> sourcesPicked = new HashSet<>(), sourcesPickedInitial = new HashSet<>();
    private int lastSaveKind = 1;
    private boolean sourcesPickedInit;
    // while the card answers, Added keeps its posts; then the list crossfades to the new choice
    private HashSet<Long> sourcesFrozenOut;

    // [NEWS-TRANSLATE] the feeds' translation and For you's question about it (0 the question, 1 the languages)
    /** [NEWS-TRANSLATE] translation as last offered to this user, to notice the app config changing it */
    private boolean translationAllowed;
    private final NewsTranslator translator = new NewsTranslator(currentAccount, this::onPostTranslated);
    private int translateStep;
    private boolean translateFolding;
    private final HashSet<String> translateSkipPicked = new HashSet<>();

    // [NEWS-ADS] For you's and Added's ads (feed.getSponsoredMessages, for_you as the tab); search has none.
    private final NewsAds.Queue[] adQueues = new NewsAds.Queue[2];

    private final boolean hasMainTabs;

    public NewsActivity(boolean hasMainTabs) {
        this.hasMainTabs = hasMainTabs;
    }

    @Override public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) return false;
        getNotificationCenter().addWeakObserver(this, NotificationCenter.channelNewsUpdated);
        getNotificationCenter().addWeakObserver(this, NotificationCenter.didReceiveNewMessages);
        getNotificationCenter().addWeakObserver(this, NotificationCenter.newsSettingsUpdated);
        getNotificationCenter().addWeakObserver(this, NotificationCenter.newsFeedRead);
        getNotificationCenter().addWeakObserver(this, NotificationCenter.appConfigUpdated);
        translationAllowed = getMessagesController().newsTranslationAllowed();
        getNotificationCenter().addWeakObserver(this, NotificationCenter.dialogsNeedReload);
        loadArchiveForSources();
        // [NEWS-SETTINGS] the saved settings without loading a feed; News opens on the tab the user left it on
        shownTab = NewsSettings.isOpenAdded(currentAccount) ? 1 : 0;
        NewsSettings.load(currentAccount);
        forYouViewedAt = MessagesController.getMainSettings(currentAccount).getLong(FOR_YOU_VIEWED_KEY, 0);
        for (int i = 0; i < reads.length; i++) reads[i] = new FeedReports.Reads(currentAccount, surface(i));
        AndroidUtilities.runOnUIThread(telemetryTick, 100);
        FeedReports.resume(currentAccount);
        return true;
    }

    @Override public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.channelNewsUpdated) {
            loadFeed(1, true);
        } else if (id == NotificationCenter.newsSettingsUpdated) {
            // [NEWS-SETTINGS] the server's settings differ from the device's (another session, or the first load)
            update(feeds[0]);
            update(feeds[1]);
            applyTranslationSetting();
            restoreTab();
        } else if (id == NotificationCenter.appConfigUpdated) {
            // [NEWS-TRANSLATE] feed_translations_mode_nopremium came or went: the card and the posts on screen follow
            final boolean allowed = getMessagesController().newsTranslationAllowed();
            if (translationAllowed == allowed) return;
            translationAllowed = allowed;
            update(feeds[0]);
            applyTranslationSetting();
        } else if (id == NotificationCenter.newsFeedRead) {
            // [NEWS] updateReadFeed: Added's read position moves on (never back), and the new posts pill follows
            TLGen_Update_updateReadFeed update = (TLGen_Update_updateReadFeed) args[0];
            if (update.filter_id != 0 || update.max_position == null) return;
            FeedState state = feeds[1];
            if (!isNewer(update.max_position, state.readPosition)) return;
            state.readPosition = update.max_position;
            getMessagesStorage().updateNewsFeedState(1, state.offset, state.readPosition);
            updateNewPostsPill(1, true);
        } else if (id == NotificationCenter.dialogsNeedReload) {
            // [NEWS-SOURCES] the archive's channels, as they load, are what the archive question counts
            if (NewsHints.isArchiveAnswered(currentAccount)) return;
            int count = NewsSettings.countArchivedChannels(currentAccount);
            if (count != archivedChannels) {
                archivedChannels = count;
                update(feeds[1]);
            }
            loadArchiveForSources();
        } else if (id == NotificationCenter.didReceiveNewMessages) {
            long dialogId = (Long) args[0];
            if ((Boolean) args[2] || (Integer) args[3] != 0 || dialogId >= 0) return;
            // Added includes every subscribed broadcast channel, not only in_news ones.
            TLGen_Chat chat = getMessagesController().getChat(-dialogId);
            if (!ChatObject.isChannelAndNotMegaGroup(chat) || ChatObject.isNotInChat(chat)) return;
            FeedState state = feeds[1];
            // An unloaded or refreshing feed will fetch these posts from the server.
            if (!state.loaded || state.loading && state.refreshing) return;
            ArrayList<MessageObject> messages = (ArrayList<MessageObject>) args[1];
            // Added's live updates preserve visible content: new posts go above what is on screen, under the pill.
            boolean hadItems = !state.items.isEmpty();
            int anchorPos = -1, anchorTop = 0;
            if (hadItems && state.list != null && state.list.getChildCount() > 0) {
                anchorPos = state.list.layoutManager.findFirstVisibleItemPosition();
                View firstChild = anchorPos >= 0 ? state.list.layoutManager.findViewByPosition(anchorPos) : null;
                anchorTop = firstChild != null ? firstChild.getTop() - state.list.getPaddingTop() : 0;
            }
            int sizeBefore = state.items.size();
            int added = 0;
            // Updates are oldest-first; inserting each at the top leaves the newest first.
            for (MessageObject messageObject : messages) {
                TLRPC.Message message = messageObject.messageOwner;
                if (message == null || message.id <= 0 || message instanceof TLRPC.TL_messageService) continue;
                if (addMessage(state, message, 0)) {
                    added++;
                    if (hadItems && state.readPosition == null) {
                        state.unseenNewPosts.add(readKey(message));
                    }
                }
            }
            if (added > 0) {
                int insertedRows = state.items.size() - sizeBefore;
                if (hadItems && insertedRows > 0 && state.list != null) {
                    state.list.adapter.update(false);
                    if (anchorPos >= 0) {
                        state.list.layoutManager.scrollToPositionWithOffset(anchorPos + insertedRows, anchorTop);
                    }
                    updateSearchField();
                    updateNewPostsPill(1, true);
                } else {
                    update(state);
                }
                trimFeedToCacheLimit(state);
                saveFeedCache(1);
            }
        }
    }

    @Override
    public View createView(Context context) {
        // A rebuild (clearViews) brings a new action bar with the search closed: so is the state.
        searching = searchResultsVisible = false;
        searchQuery = "";
        // A glass header as in Settings: the For you / Added switch in the middle, the "…" pill on the right.
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == MODE_TOGGLE) setExpandedMode(!expandedMode);
                else if (id == -1 && NewsAds.CONSTRUCTOR) showAdsMenu(); // [NEWS-ADS] the trial ads' constructor in the left corner
                else if (id == -1) openNewsSettings(); // [NEWS-SETTINGS] the gear
            }
        });
        SimpleActionBarMenu menu = simpleActionBar.createMenu();
        headerMenu = menu;
        // One button in the corner island: it shows the mode a tap switches to.
        modeToggle = menu.addItem(MODE_TOGGLE, expandedMode ? R.drawable.news_compact : R.drawable.news_expanded);
        updateModeToggle(false);
        // [NEWS-ADS] The left corner island switches the trial ad designs.
        if (NewsAds.CONSTRUCTOR) {
            simpleActionBar.setBackButtonImage(R.drawable.msg_palette);
            simpleActionBar.setBackButtonContentDescription("Ad designs");
        } else {
            // [NEWS-SETTINGS] the left corner island opens News Settings
            simpleActionBar.setBackButtonImage(R.drawable.news_customize);
            simpleActionBar.setBackButtonContentDescription(getString(R.string.NewsSettings));
        }
        FrameLayout root = new FrameLayout(context) {
            @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                updateListPaddings();
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
            // The user's own touch, wheel or key on News (the main tab bar is not News's).
            @Override public boolean dispatchTouchEvent(MotionEvent ev) {
                for (FeedReports.Reads r : reads) r.tracker.userActivity();
                timed.touch(ev.getDownTime());
                return super.dispatchTouchEvent(ev);
            }
            @Override public boolean dispatchGenericMotionEvent(MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_SCROLL) for (FeedReports.Reads r : reads) r.tracker.userActivity();
                return super.dispatchGenericMotionEvent(ev);
            }
            @Override public boolean dispatchKeyEvent(KeyEvent event) {
                for (FeedReports.Reads r : reads) r.tracker.userActivity();
                return super.dispatchKeyEvent(event);
            }
        };
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            androidx.core.graphics.Insets system = AndroidUtilities.getDefaultWindowInsets(insets, false);
            navigationBarHeight = system.bottom;
            targetImeHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            view.setPadding(system.left, view.getPaddingTop(), system.right, 0);
            updateInterestsButton(false);
            // Keyboard animations deliver intermediate heights; without one, jump to the final value.
            view.post(() -> {
                WindowAnimatedInsetsProvider provider = LaunchActivity.instance != null ? LaunchActivity.instance.getRootAnimatedInsetsListener() : null;
                if (provider == null || !provider.hasActiveAnimations()) setImeHeight(targetImeHeight);
            });
            return WindowInsetsCompat.CONSUMED;
        });
        ThemeBind.backgroundColor(root, Theme.key_windowBackgroundWhite, getResourceProvider());
        fragmentView = root;
        if (LaunchActivity.instance != null) {
            LaunchActivity.instance.getRootAnimatedInsetsListener().subscribeToWindowInsetsAnimation(this);
        }
        var noForYou = NekoConfig.hideNewsForYou;
        pager = new ViewPagerFixed(context) {
            @Override public void onTabAnimationUpdate(boolean manual) {
                super.onTabAnimationUpdate(manual);
                syncTabs();
                updateSearchField();
                int current = getCurrentPosition();
                prefetch(current);
                if (current != shownTab && (current == 0 || current == 1)) {
                    shownTab = current;
                    // [NEWS-SETTINGS] the user's pick is remembered on the server
                    if (!restoringTab) {
                        tabChosen = true;
                        NewsSettings.setSelectedTab(currentAccount, current == 1);
                    }
                }
                if (current != lastSelectedPage) {
                    lastSelectedPage = current;
                    maybeRefreshOnOpen(current);
                    trackNewPostsSeen(current);
                    updateNewPostsPill(current, true);
                    updateInterestsButton(true);
                }
            }
            @Override public void onStartTracking() {
                super.onStartTracking();
                closeEmptySearch();
            }
            // Only Added swipes back to For you here; a swipe toward the next page always goes on to the main tabs
            // (For you -> Chats, Added -> Chats), see canParentTabsSlide(). A swipe from a row's edge zone toward the
            // previous page is the row's.
            @Override protected boolean canScrollForward(MotionEvent e) {
                return false;
            }
            @Override protected boolean canScrollBackward(MotionEvent e) {
                return !noForYou && !isPinching() && !isRowSwipeCandidate(false) && super.canScrollBackward(e);
            }
            // The main tabs' pager gives up a swipe, both ways, over a child that can scroll back: on Added this pager
            // could, and swipes toward Chats went nowhere. Which way the feed pager scrolls is canParentTabsSlide()'s call.
            @Override public boolean canScrollHorizontally(int direction) {
                return false;
            }
        };
        if (noForYou) {
            pager.setPosition(1);
        }
        pager.setAllowDisallowInterceptTouch(false);
        pager.setAdapter(new ViewPagerFixed.Adapter() {
            @Override public int getItemCount() { return 2; }
            @Override public int getItemViewType(int position) { return position; }
            @Override public View createView(int viewType) {
                FeedState state = feeds[viewType];
                state.list = createFeedList(context, viewType);
                state.scrollHelper = null;
                state.refreshLayout = new FeedRefreshLayout(context, state.list, resourceProvider, () -> {
                    // [NEWS] a pull asks For you for new recommendations (feed.getForYou refresh)
                    feeds[viewType].askNew = true;
                    loadFeed(viewType, true);
                    if (viewType == 0) loadCategories();
                }) {
                    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
                        return !isFullPageLoading(viewType) && super.onInterceptTouchEvent(event);
                    }
                };
                // The drop wears the tabs pill's glass: its fill, rim and tight shadow.
                state.refreshLayout.setIndicatorGlass(getBaseSimpleGlass().factory, BlurredBackgroundProviderImpl.topPanelTabs(resourceProvider));
                createNewPostsPill(context, viewType);
                state.refreshLayout.addView(state.newPostsPillContainer, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 60, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
                updateNewPostsPillPosition(viewType);
                return state.refreshLayout;
            }
            @Override public void bindView(View view, int position, int viewType) {
                feeds[position].list.adapter.update(false);
                if (!feeds[position].loaded) {
                    if (!feeds[position].cacheLoaded) loadFeedCache(position);
                    else loadFeed(position, false);
                }
                updateNewPostsPill(position, false);
            }
        });
        root.addView(pager, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
        feeds[SEARCH].list = createFeedList(context, SEARCH);
        feeds[SEARCH].list.setAlpha(0f);
        feeds[SEARCH].list.setVisibility(View.GONE);
        root.addView(feeds[SEARCH].list, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        // The content scrolls under the header's glass, captured from whichever lists are on screen.
        getBaseSimpleGlass().setViews(root, pager, simpleActionBar, resourceProvider);
        // The header islands wear the chat list's top-panel glass (its fill tint, rim and shadow), as its folder tabs do.
        simpleActionBar.setButtonsGlassColorProvider(headerGlassColors(false));
        getBaseSimpleGlass().setCapture((canvas, position) -> {
            for (FeedState state : feeds) {
                UniversalRecyclerView list = state.list;
                if (list == null || !list.isAttachedToWindow() || list.getVisibility() != View.VISIBLE || list.getAlpha() <= 0f) continue;
                // The feeds live in the pager, which fades out (and goes) under the search results: they leave the glass with it.
                float alpha = list.getAlpha();
                if (state != feeds[SEARCH]) {
                    if (pager.getVisibility() != View.VISIBLE || pager.getAlpha() <= 0f) continue;
                    alpha *= pager.getAlpha();
                }
                Blur3Utils.captureRelativeParent(list, canvas, position, list, root, (int) (255 * Math.min(1f, alpha)));
            }
        });
        getBaseSimpleGlass().setClipView(null);
        // The main tabs' bottom fade turned upside down: the feed's white, mostly opaque, fading out over its last 60dp.
        headerFade = new HeaderFade(context) {
            private final Paint fadePaint = new Paint();
            private int fadeColor, fadeHeight;
            @Override protected void onDraw(Canvas canvas) {
                int color = getThemedColor(Theme.key_windowBackgroundWhite);
                if (fadePaint.getShader() == null || fadeColor != color || fadeHeight != getHeight()) {
                    fadeColor = color;
                    fadeHeight = getHeight();
                    int alpha = Color.alpha(color);
                    fadePaint.setShader(new LinearGradient(0, Math.max(0, getHeight() - dp(60)), 0, getHeight(), new int[] {
                        ColorUtils.setAlphaComponent(color, 0xE8 * alpha / 285),
                        ColorUtils.setAlphaComponent(color, 0xB0 * alpha / 285),
                        ColorUtils.setAlphaComponent(color, 0x60 * alpha / 285),
                        ColorUtils.setAlphaComponent(color, 0),
                    }, null, Shader.TileMode.CLAMP));
                }
                canvas.drawRect(0, 0, getWidth(), getHeight(), fadePaint);
            }
        };
        headerFade.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(headerFade, root.indexOfChild(simpleActionBar), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 0, Gravity.TOP));
        searchField = createSearchField(context);
        // Under the header's fade, so it fades out as it scrolls beneath the tabs.
        root.addView(searchField, root.indexOfChild(headerFade), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, DialogsActivity.SEARCH_FIELD_HEIGHT, Gravity.TOP, 7, 0, 7, 0));
        simpleActionBar.setBackground(null);
        if (noForYou) {
            simpleActionBar.setTitle(getString(R.string.NewsTitle));
        } else {
            tabs = createTabs(context);
            simpleActionBar.addView(tabs, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        }
        BlurredBackgroundDrawableViewFactory factory = whiteIslandFactory();
        saveInterestsPill = new ProfileActivity.Button2(context);
        BlurredBackgroundDrawable background = factory.create(saveInterestsPill,
                new BlurredBackgroundColorProviderThemed(resourceProvider, Theme.key_windowBackgroundWhite));
        background.setPadding(dp(8));
        background.setRadius(dp(22));
        saveInterestsPill.setBackground(background);
        ScaleStateListAnimator.apply(saveInterestsPill, .02f, 1.2f);
        saveInterestsButton = new ButtonWithCounterView(context, resourceProvider);
        saveInterestsButton.setUseWrapContent(true);
        saveInterestsButton.setPadding(dp(16), 0, dp(16), 0);
        saveInterestsButton.setRoundRadius(19);
        saveInterestsButton.setText(getString(R.string.NewsSaveInterests), false);
        saveInterestsButton.setShowZero(true);
        saveInterestsButton.setStateListAnimator(null);
        saveInterestsPill.addView(saveInterestsButton, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));
        saveInterestsPill.setOnClickListener(v -> {
            // [NEWS-SOURCES] [NEWS-TRANSLATE] the one floating Save for whichever chip card changed
            int kind = floatingSaveKind();
            if (kind == SAVE_FOLDERS) answerFolders();
            else if (kind == SAVE_LANGUAGES) answerTranslate(true);
            else saveCategories();
        });
        root.addView(saveInterestsPill, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 60, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        saveInterestsPillVisible = null;
        updateInterestsButton(false);
        loadCategories();
        Bulletin.addDelegate(this, new Bulletin.Delegate() {
            @Override public int getBottomOffset(int tag) {
                return navigationBarHeight + dp((hasMainTabs ? DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS : 0) + (isInterestsButtonVisible() ? 60 : 0));
            }
        });
        // [NEWS-SETTINGS] the tab the user left News on
        if (pager.getCurrentPosition() != shownTab) {
            restoringTab = true;
            pager.setPosition(shownTab);
            restoringTab = false;
        }
        return root;
    }

    /** [NEWS-SETTINGS] The server remembers another tab: News opens there, unless the user is in it or picked one. */
    private void restoreTab() {
        int tab = NewsSettings.isOpenAdded(currentAccount) ? 1 : 0;
        if (tabChosen || wasSelected || tab == shownTab) return;
        shownTab = tab;
        if (pager == null || pager.getCurrentPosition() == tab) return;
        restoringTab = true;
        pager.setPosition(tab);
        restoringTab = false;
    }

    private UniversalRecyclerView createFeedList(Context context, int page) {
        FeedState state = feeds[page];
        FeedList list = new FeedList(context, page, (items, adapter) -> {
            if (page == SEARCH && TextUtils.isEmpty(searchQuery)) return;
            NewsAds.Queue adQueue = adQueue(page);
            int adDesign = adQueue == null ? NewsAds.DESIGN_OFF : NewsAds.getDesign();
            HashMap<String, NewsAds.Ad> adsAfter = new HashMap<>();
            if (adQueue != null) for (NewsAds.Ad ad : adQueue.placed) if (!ad.hidden && ad.afterKey != null) adsAfter.put(ad.afterKey, ad);
            FeedAdCell.Style adStyle = new FeedAdCell.Style();
            adStyle.design = adDesign;
            adStyle.label = NewsAds.LABELS[Math.min(NewsAds.getLabel(), NewsAds.LABELS.length - 1)];
            adStyle.labelBold = NewsAds.isLabelBold();
            adStyle.labelDots = NewsAds.hasLabelDots();
            adStyle.button = NewsAds.getButton();
            // [NEWS-SOURCES] Added's question stands over its posts once there are some; the posts follow the answer.
            boolean feedShown = hasMessageItems(state) && !isFullPageLoading(page);
            FeedPromptCell.Prompt sources = page == 1 && feedShown ? sourcesPrompt() : null;
            if (sources != null) items.add(FeedPromptCell.Factory.of(sources));
            // [NEWS-PINCH-HINT] after the first post (Expanded) or the second (Compact); a mode switch keeps the slot
            FeedPromptCell.Prompt hint = feedShown && page != SEARCH ? pinchHintPrompt(page) : null;
            if (hint != null && pinchHintSlot < 0) pinchHintSlot = expandedMode ? 1 : 2;
            HashMap<Long, Boolean> excluded = page == 1 ? new HashMap<>() : null;
            HashSet<Long> hiddenChannels = page == 0 ? new HashSet<>(NewsSettings.getHiddenChannels(currentAccount)) : null;
            // [NEWS-TRANSLATE] the question after For you's third post
            FeedPromptCell.Prompt translate = page == 0 && feedShown ? translatePrompt() : null;
            int shownPosts = 0;
            for (Object object : state.items) {
                if (object instanceof MessageObject) {
                    MessageObject message = (MessageObject) object;
                    if (hiddenChannels != null && hiddenChannels.contains(-message.getDialogId())) continue;
                    // never two prompts side by side
                    if (hint != null && shownPosts == pinchHintSlot) {
                        items.add(FeedPromptCell.Factory.of(hint));
                        hint = null;
                    }
                    if (translate != null && shownPosts == 3) {
                        items.add(FeedPromptCell.Factory.of(translate));
                        translate = null;
                    }
                    if (excluded != null && sourcesFrozenOut != null) {
                        if (sourcesFrozenOut.contains(message.getDialogId())) continue;
                    } else if (excluded != null) {
                        Boolean out = excluded.get(message.getDialogId());
                        if (out == null) excluded.put(message.getDialogId(), out = NewsSettings.isExcludedFromAdded(currentAccount, message.getDialogId()));
                        if (out) continue;
                    }
                    items.add(FeedItemCell.Factory.of(message, state.albums.get(message)));
                    shownPosts++;
                    // [NEWS-ADS] An ad stands after the post placeAds put it after.
                    NewsAds.Ad ad = adDesign != NewsAds.DESIGN_OFF && !adsAfter.isEmpty() ? adsAfter.get(readKey(message.messageOwner)) : null;
                    if (ad != null) {
                        // A card is an island of its own: the post over it draws no divider.
                        if (adDesign == NewsAds.DESIGN_CARD) items.get(items.size() - 1).hideDivider = true;
                        UItem adItem = FeedAdCell.Factory.of(ad, adStyle);
                        if (adDesign == NewsAds.DESIGN_CARD) adItem.hideDivider = true;
                        items.add(adItem);
                    }
                }
                else {
                    // [NEWS-SETTINGS] the settings' order: AI first, three balanced rows
                    if (!categories.isEmpty()) items.add(FeedCategoriesCell.Factory.of(NewsSettings.orderInterests(categories), selectedCategories, this::toggleCategory));
                    else if (categoriesError) items.add(UItem.asButton(RETRY_CATEGORIES, getString(R.string.Retry)));
                }
            }
            // Search has no pull-to-refresh spinner, so a new query shows placeholders.
            if (isFullPageLoading(page)) {
                if (state.loadingView == null) {
                    state.loadingView = new FlickerLoadingView(context, resourceProvider);
                    state.loadingView.setViewType(FlickerLoadingView.FEED_ITEM);
                    state.loadingView.setIsSingleCell(false);
                }
                items.add(UItem.asFullscreenCustom(state.loadingView, 0, false));
            } else if ((page == SEARCH || !state.refreshing && state.cacheLoaded) && (state.loading || !state.loaded)) {
                items.add(UItem.asFlicker(-10, FlickerLoadingView.FEED_ITEM));
            } else if (state.error) {
                if (state.emptyView == null) state.emptyView = page == SEARCH ? createEmptySearchView(context) : createEmptyFeedView(context, state.caughtUpMessage);
                items.add(UItem.asFullscreenCustom(state.emptyView, 0, true));
            } else if (page == 1 && feedShown && !state.loading && state.loaded && !hasPostRows(items)) {
                // [NEWS-SOURCES] every post is left out by the sources choice: Added's empty state
                if (state.emptyView == null) state.emptyView = createEmptyFeedView(context, state.caughtUpMessage);
                items.add(UItem.asCustom(state.emptyView, LayoutHelper.WRAP_CONTENT));
            } else if (!state.loading && state.loaded && (items.isEmpty() || state.endReached && page != SEARCH)) {
                if (state.emptyView == null) state.emptyView = page == SEARCH ? createEmptySearchView(context) : createEmptyFeedView(context, state.caughtUpMessage);
                if (items.isEmpty()) {
                    items.add(UItem.asFullscreenCustom(state.emptyView, 0, true));
                } else {
                    items.get(items.size() - 1).hideDivider = true;
                    items.add(UItem.asCustom(state.emptyView, LayoutHelper.WRAP_CONTENT));
                }
            }
            if (!items.isEmpty()) {
                items.get(items.size() - 1).hideDivider = true;
            }
            // [NEWS-TRANSLATE] posts gone from For you's list (a refresh, Not interested, a hidden channel) let their
            // translations go; posts merely scrolled away are still in it
            if (page == 0) {
                HashSet<String> present = new HashSet<>();
                for (UItem item : items) if (item.object instanceof MessageObject) present.add(NewsTranslator.key(((MessageObject) item.object).messageOwner));
                translator.retain(present);
            }
        }, (item, view, position, x, y) -> {
            if (view instanceof FeedAdCell) {
                onAdClick((FeedAdCell) view, ((FeedAdCell) view).getPartAt(x, y));
                return;
            }
            if (item.object instanceof MessageObject) {
                MessageObject message = (MessageObject) item.object;
                FeedItemCell cell = view instanceof FeedItemCell ? (FeedItemCell) view : null;
                int galleryIndex = cell != null ? cell.getGalleryIndexAt(x, y) : -1;
                // a cut post reveals the rest only when its Show more is on screen; otherwise the tap opens the channel
                if (galleryIndex >= 0) openGallery(page, cell, galleryIndex);
                else if (cell != null && cell.isCut() && isShowMoreOnScreen(cell)) revealMore(page, message);
                else openMessage(page, message);
            }
            else if (item.id == RETRY) loadFeed(page, state.retryRefresh);
            else if (item.id == RETRY_CATEGORIES) loadCategories();
        }, (item, view, position, x, y) -> {
            if (view instanceof FeedAdCell) {
                showAdMenu((FeedAdCell) view);
                return true;
            }
            if (!(item.object instanceof MessageObject) || !(view instanceof FeedItemCell)) return false;
            showPostMenu(page, (FeedItemCell) view, (MessageObject) item.object, (ArrayList<MessageObject>) item.object2);
            return true;
        });
        list.setClipToPadding(false);
        list.setPadding(0, getHeaderHeight(), 0, getListBottomPadding(page));
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrollStateChanged(RecyclerView recyclerView, int newState) {
                if (newState != RecyclerView.SCROLL_STATE_DRAGGING) return;
                // The user's scroll takes over from a morph's anchor.
                anchors[page] = null;
                if (page != SEARCH) closeEmptySearch();
                else if (getParentActivity() != null) AndroidUtilities.hideKeyboard(getParentActivity().getCurrentFocus());
            }
            @Override public void onScrolled(RecyclerView recyclerView, int dx, int dy) {
                if (settingsHint != null) settingsHint.invalidate(); // [TOOLTIP-GLASS] the frost follows the feed
                if (page == 0) noteSeen();
                if (page != SEARCH) {
                    updateSearchField();
                    trackNewPostsSeen(page);
                    updateNewPostsPill(page, true);
                }
                if (dy >= 0 && list.layoutManager.findLastVisibleItemPosition() >= list.adapter.getItemCount() - 5 && !state.error) loadFeed(page, false);
                if (page == 1) markVisibleRead(state);
                // [NEWS-MORPH] A morph relayouts the list every frame: the reads follow on the telemetry tick and the
                // prefetch once the rows have landed (onMorphEnd), not for every in-between layout.
                if (isMorphRunning()) return;
                translateVisible(page);
                updateReads(page);
                prefetch(page);
                placeAds(page);
            }
        });
        // The glass (header, tab bar) is captured anew as the list scrolls, its rows come and go and results arrive:
        // search results that arrived after the last capture were missing from it.
        glassEngine.addScrolledView(list);
        return list;
    }

    private View createEmptySearchView(Context context) {
        RLottieImageView sticker = new RLottieImageView(context);
        sticker.setAnimation(R.raw.utyan_empty, 130, 130);
        sticker.playAnimation();

        TextView title = new TextView(context);
        title.setText(getString(R.string.SearchEmptyViewTitle2));
        title.setTextSize(20);
        title.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(title, Theme.key_windowBackgroundWhiteBlackText, getResourceProvider());
        title.setGravity(Gravity.CENTER);

        TextView subtitle = new TextView(context);
        subtitle.setText(getString(R.string.SearchEmptyViewFilteredSubtitle2));
        subtitle.setTextSize(14);
        ThemeBind.textColor(subtitle, Theme.key_windowBackgroundWhiteGrayText, getResourceProvider());
        subtitle.setGravity(Gravity.CENTER);

        LinearLayout content = new LinearLayout(context) {
            @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                // Shrink, then drop, the sticker when the keyboard leaves too little height.
                int available = MeasureSpec.getSize(heightMeasureSpec);
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int textWidth = MeasureSpec.makeMeasureSpec(Math.max(0, MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight()), MeasureSpec.AT_MOST);
                    int unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
                    title.measure(textWidth, unspecified);
                    subtitle.measure(textWidth, unspecified);
                    int size = Math.min(dp(130), available - getPaddingTop() - getPaddingBottom() - title.getMeasuredHeight() - subtitle.getMeasuredHeight() - dp(8 + 16));
                    LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) sticker.getLayoutParams();
                    int visibility = size < dp(56) ? View.GONE : View.VISIBLE;
                    if (sticker.getVisibility() != visibility) sticker.setVisibility(visibility);
                    params.width = params.height = Math.max(0, size);
                }
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        };
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(24), dp(12), dp(24), dp(12));
        content.addView(sticker, LayoutHelper.createLinear(130, 130, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));
        content.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        content.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
        return content;
    }

    private void setSearching(boolean value) {
        if (searching == value) return;
        searching = value;
        if (!value) search("");
        animateSearchField(value);
        updateNewPostsPill(0, true);
        updateNewPostsPill(1, true);
        updateInterestsButton(true);
    }

    /** As on the chat list: the pill itself becomes the field, rises into the header row and the keyboard opens. */
    private void openSearch() {
        if (searchField == null) return;
        setSearching(true);
        searchField.setCloseButtonVisible(true);
        if (!searchField.editText.isFocused()) searchField.editText.requestFocus();
        AndroidUtilities.showKeyboard(searchField.editText);
    }

    private void closeSearch() {
        if (searchField == null || !searching) return;
        // The X's ripple ends with the tap instead of lingering as a grey disc while the field closes.
        searchField.post(searchField::jumpDrawablesToCurrentState);
        searchField.editText.getText().clear();
        AndroidUtilities.hideKeyboard(searchField.editText);
        searchField.editText.clearFocus();
        searchField.setCloseButtonVisible(false);
        setSearching(false);
    }

    private org.telegram.ui.Components.RLottieDrawable toggleShrink, toggleEnlarge;

    /**
     * The toggle's icon is the action it performs, as the link preview's media size button (MessagePreviewView's
     * ToggleButton): media_shrink while compact, media_enlarge while expanded; a switch plays the new state's
     * animation once from its start, otherwise its last frame stands.
     */
    private void updateModeToggle(boolean animated) {
        if (modeToggle == null) return;
        modeToggle.setContentDescription(getString(expandedMode ? R.string.NewsCompact : R.string.NewsExpanded));
        ImageView view = modeToggle.getIconView();
        if (view == null) return;
        if (toggleShrink == null) {
            toggleShrink = toggleLottie(R.raw.media_shrink, view);
            toggleEnlarge = toggleLottie(R.raw.media_enlarge, view);
        }
        org.telegram.ui.Components.RLottieDrawable current = expandedMode ? toggleEnlarge : toggleShrink;
        boolean play = animated && (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled());
        // Only the icon's frames change; the island around it (fill, rim, shadow) stays as it is.
        if (play) {
            toggleShrink.setCurrentFrame(0);
            toggleEnlarge.setCurrentFrame(0);
            view.setImageDrawable(current);
            current.start();
        } else {
            current.stop();
            current.setCurrentFrame(current.getFramesCount() - 1, false);
            view.setImageDrawable(current);
        }
    }

    private static org.telegram.ui.Components.RLottieDrawable toggleLottie(int res, View parent) {
        org.telegram.ui.Components.RLottieDrawable drawable = new org.telegram.ui.Components.RLottieDrawable(res, dp(24), dp(24));
        drawable.setMasterParent(parent);
        drawable.setAllowDecodeSingleFrame(true);
        drawable.setPlayInDirectionOfCustomEndFrame(true);
        drawable.setAutoRepeat(0);
        return drawable;
    }

    private int getHeaderHeight() {
        if (simpleActionBar == null) return ActionBar.getCurrentActionBarHeight();
        return (simpleActionBar.getOccupyStatusBar() ? AndroidUtilities.statusBarHeight : 0) + ActionBar.getCurrentActionBarHeight() + simpleActionBar.getExtraHeight();
    }

    /** The lists start under the header's glass and the refresh drop comes out of its edge. */
    private void updateListPaddings() {
        int top = getHeaderHeight();
        for (int i = 0; i < feeds.length; i++) {
            FeedState state = feeds[i];
            // The feeds start under the search pill; search results start under the header.
            int listTop = (i == SEARCH ? getSearchFieldOpenTop() : getSearchFieldTop()) + dp(DialogsActivity.SEARCH_FIELD_HEIGHT);
            if (state.list != null && state.list.getPaddingTop() != listTop) {
                state.list.setPadding(0, listTop, 0, state.list.getPaddingBottom());
            }
            if (state.refreshLayout != null) state.refreshLayout.setIndicatorTop(listTop);
        }
        updateSearchField();
        if (headerFade != null && headerFade.getLayoutParams().height != top + dp(8)) {
            headerFade.getLayoutParams().height = top + dp(8);
            headerFade.requestLayout();
        }
    }

    // Touching the feeds while the query is still empty means the user went back to browsing.
    private void closeEmptySearch() {
        if (searching && TextUtils.isEmpty(searchQuery)) closeSearch();
    }

    private void setImeHeight(int height) {
        if (imeHeight == height) return;
        imeHeight = height;
        updateInterestsButton(false);
    }

    @Override public View getAnimatedInsetsTargetView() {
        return fragmentView;
    }

    @Override public void onAnimatedInsetsChanged(View view, WindowInsetsCompat insets) {
        setImeHeight(insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
    }

    @Override public void onAnimatedInsetsFinished() {
        setImeHeight(targetImeHeight);
    }

    // The feeds stay on screen while search is open; results replace them once there is a query.
    private void updateSearchResultsVisible() {
        boolean visible = searching && !TextUtils.isEmpty(searchQuery);
        if (searchResultsVisible == visible) return;
        searchResultsVisible = visible;
        UniversalRecyclerView results = feeds[SEARCH].list;
        animateVisible(pager, !visible, 1f);
        animateVisible(results, visible, 1f);
        if (visible) results.scrollToPosition(0);
        // The glass under the header and the tab bar follows the crossfade, and is captured anew once it ends.
        ValueAnimator glass = ValueAnimator.ofFloat(0f, 1f).setDuration(240);
        glass.addUpdateListener(a -> glassEngine.invalidate());
        glass.start();
    }

    private static void animateVisible(View view, boolean visible, float hiddenScale) {
        view.animate().cancel();
        if (visible) view.setVisibility(View.VISIBLE);
        view.animate().alpha(visible ? 1f : 0f).scaleX(visible ? 1f : hiddenScale).scaleY(visible ? 1f : hiddenScale)
                .setDuration(220).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                .withEndAction(visible ? null : () -> view.setVisibility(View.GONE)).start();
    }

    private void search(String query) {
        if (query.equals(searchQuery)) return;
        searchQuery = query;
        FeedState state = feeds[SEARCH];
        if (searchRunnable != null) AndroidUtilities.cancelRunOnUIThread(searchRunnable);
        searchRunnable = null;
        state.items.clear();
        state.messageKeys.clear();
        state.albums.clear();
        state.recs.clear();
        cancelStalePrefetches(SEARCH);
        state.postIds.clear();
        state.emptyView = null;
        state.loaded = false;
        state.error = false;
        state.endReached = false;
        state.refreshPending = false;
        update(state);
        updateSearchResultsVisible();
        if (TextUtils.isEmpty(query)) return;
        AndroidUtilities.runOnUIThread(searchRunnable = () -> {
            searchRunnable = null;
            loadFeed(SEARCH, true);
        }, 500);
    }

    @Override public boolean onBackPressed(boolean invoked) {
        if (searching) {
            if (invoked) closeSearch();
            return false;
        }
        return super.onBackPressed(invoked);
    }

    private View createEmptyFeedView(Context context, int message) {
        FrameLayout empty = new FrameLayout(context);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(24), dp(24), dp(24), dp(24));
        empty.addView(content, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

        BackupImageView sticker = new BackupImageView(context);
        content.addView(sticker, LayoutHelper.createLinear(130, 130, Gravity.CENTER_HORIZONTAL));
        MediaDataController.getInstance(currentAccount).setPlaceholderImage(sticker, "UtyaDuck", "😎", "130_130");

        TextView title = new TextView(context);
        title.setText(getString(message == 1 ? R.string.NewsCaughtUpTitleScroll : message == 2 ? R.string.NewsCaughtUpTitleHeadlines : R.string.NewsCaughtUpTitle));
        title.setTextSize(20);
        title.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(title, Theme.key_windowBackgroundWhiteBlackText, getResourceProvider());
        title.setGravity(Gravity.CENTER);
        content.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 0));

        TextView subtitle = new TextView(context);
        subtitle.setText(getString(message == 1 ? R.string.NewsCaughtUpSubtitleScroll : message == 2 ? R.string.NewsCaughtUpSubtitleHeadlines : R.string.NewsCaughtUpSubtitle));
        subtitle.setTextSize(14);
        ThemeBind.textColor(subtitle, Theme.key_windowBackgroundWhiteGrayText, getResourceProvider());
        subtitle.setGravity(Gravity.CENTER);
        content.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
        return empty;
    }

    @Override public boolean isSupportEdgeToEdge() { return true; }

    @Override protected boolean useSimpleActionBar() { return true; }

    // The feed runs under the glass header and tab bar: a lifted post passes under their pills.
    @Override public boolean clipsScrimUnderOccluders() { return true; }

    @Override public GlassSourceRenderNode getGlassSource() {
        return getBaseSimpleGlass().getGlassSource();
    }

    @Override public GlassSourceRenderNode getFrostedGlassSource() {
        return getBaseSimpleGlass().getFrostedGlassSource();
    }

    private void update(FeedState state) {
        if (state.list != null) state.list.adapter.update(true);
        // [NEWS-TRANSLATE] rows that came on screen without a scroll are checked too
        if (state.list != null && NewsTranslator.isActive(currentAccount)) {
            final int page = indexOfFeed(state);
            if (page >= 0) state.list.post(() -> translateVisible(page));
        }
    }

    private int indexOfFeed(FeedState state) {
        for (int i = 0; i < feeds.length; i++) if (feeds[i] == state) return i;
        return -1;
    }

    private void loadFeed(int page, boolean refresh) {
        FeedState state = feeds[page];
        if (destroyed) return;
        if (state.loading) {
            state.refreshPending |= refresh;
            return;
        }
        if (!refresh && state.endReached) return;
        if (page == SEARCH && TextUtils.isEmpty(searchQuery)) return;
        // Only the debounced request starts a search; load-more waits for its first page.
        if (page == SEARCH && !refresh && (searchRunnable != null || !state.loaded)) return;
        String query = searchQuery;
        state.refreshing = refresh;
        state.retryRefresh = refresh;
        if (refresh) {
            state.unseenNewPosts.clear();
            state.hasNewer = false;
            if (page == 0 || page == 1) {
                updateNewPostsPill(page, true);
            }
        }
        if (refresh && state.refreshLayout != null) state.refreshLayout.setRefreshing(true);
        state.loading = true;
        state.stale = false;
        state.error = false;
        update(state);
        if (refresh) requestAds(page);
        TLMethod<?> request;
        boolean asksNew = page == 0 && state.askNew;
        if (page == 0 || page == SEARCH) {
            TLMethod_feed_getForYou req = new TLMethod_feed_getForYou();
            req.limit = PAGE_SIZE;
            if (page == SEARCH) req.query = query;
            req.refresh = asksNew;
            state.askNew = false;
            request = req;
        } else {
            TLMethod_feed_getFeed req = new TLMethod_feed_getFeed();
            req.limit = PAGE_SIZE;
            req.offset_position = refresh ? null : state.offset;
            request = req;
        }
        int requestId = getConnectionsManager().sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (destroyed) return;
            if (response instanceof TLGen_feed_FeedMessages) NewsSettings.apply(currentAccount, NewsSettings.settingsOf((TLGen_feed_FeedMessages) response));
            state.loading = false;
            if (state.refreshPending) {
                state.refreshPending = false;
                loadFeed(page, true);
                return;
            }
            if (state.stale) {
                state.askNew |= asksNew;
                loadFeed(page, false);
                return;
            }
            if (page == SEARCH && !query.equals(searchQuery)) {
                // The query changed while loading; a pending debounce will request the new one.
                if (!TextUtils.isEmpty(searchQuery) && searchRunnable == null) loadFeed(page, true);
                else update(state);
                return;
            }
            boolean cascade = refresh || !state.loaded;
            state.loaded = true;
            state.refreshing = false;
            if (refresh && (response instanceof TLGen_feed_ForYouFeed || response instanceof TLGen_feed_FeedMessages_feedMessages)) {
                clearFeed(page);
            }
            int count = 0, added = 0;
            if (response instanceof TLGen_feed_ForYouFeed) {
                TLGen_feed_ForYouFeed feed = (TLGen_feed_ForYouFeed) response;
                Long recommendation = (feed.flags & 1) != 0 ? feed.recommendation_id : null;
                cachePeers(feed.users, feed.chats);
                count = feed.items.size();
                int rank = 0;
                for (TLGen_FeedItem item : feed.items) {
                    if (item instanceof TLGen_FeedItem_feedItemMessage) {
                        attribute(state, Collections.singletonList(((TLGen_FeedItem_feedItemMessage) item).message), new FeedTelemetry.Attribution(recommendation, ++rank, "preview"));
                        if (addMessage(state, ((TLGen_FeedItem_feedItemMessage) item).message)) added++;
                    } else if (item instanceof TLGen_FeedItem_feedItemMessageGroup) {
                        ArrayList<TLRPC.Message> group = ((TLGen_FeedItem_feedItemMessageGroup) item).messages;
                        if (group != null) attribute(state, group, new FeedTelemetry.Attribution(recommendation, ++rank, "preview"));
                        TLRPC.Message main = pickGroupMessage(group);
                        if (addMessage(state, main)) added++;
                        if (group != null) for (TLRPC.Message message : group) if (message != main) addMessage(state, message);
                    } else if (item instanceof TLGen_FeedItem_feedItemInterestCategories && page == 0 && !categoriesSaved && !hasCategories(state)) {
                        state.items.add(item);
                    }
                }
            } else if (response instanceof TLGen_feed_FeedMessages_feedMessages) {
                TLGen_feed_FeedMessages_feedMessages feed = (TLGen_feed_FeedMessages_feedMessages) response;
                cachePeers(feed.users, feed.chats);
                if (feed.read_max_position != null && isNewer(feed.read_max_position, state.readPosition)) state.readPosition = feed.read_max_position;
                count = feed.messages.size();
                for (TLRPC.Message message : feed.messages) if (addMessage(state, message)) added++;
                // Prefer the server cursor; older responses may only include messages.
                if (feed.min_position != null) {
                    state.offset = feed.min_position;
                } else if (!feed.messages.isEmpty()) {
                    TLRPC.Message last = feed.messages.get(feed.messages.size() - 1);
                    state.offset = new TLGen_FeedPosition();
                    state.offset.date = last.date;
                    state.offset.peer = last.peer_id;
                    state.offset.id = last.id;
                }
            } else if (!(response instanceof TLGen_feed_FeedMessages_feedMessagesNotModified)) {
                state.error = true;
                // Tried again, it asks for new recommendations again.
                state.askNew = asksNew;
                if (state.fromPill) state.hasNewer = true;
            }
            state.fromPill = false;
            if (!state.error) {
                // Recommendations are fresh batches, not fixed-size history pages.
                // A short batch can still be followed by more recommendations.
                // Search has no cursor (feed.getForYou takes a query and a limit only): asked again, the server sends the same
                // results, so its first answer is all of them. Paging on asked again and again, its rows coming and going.
                state.endReached = page == SEARCH || (page == 0 ? count == 0 : count < PAGE_SIZE || added == 0);
                if (page == 0 || page == 1) {
                    saveFeedCache(page);
                }
            }
            cascade &= !state.error && state.list != null;
            // Unanimated so the item animator doesn't fight the cascade.
            if (cascade) state.list.adapter.update(false);
            else update(state);
            if (refresh && !state.error && state.list != null) state.list.scrollToPosition(0);
            if (page == 0 && !state.error && (refresh || cascade)) {
                // [NEWS-OPEN] a feed loaded from its top is as new as one just seen
                forYouViewedAt = System.currentTimeMillis();
                MessagesController.getMainSettings(currentAccount).edit().putLong(FOR_YOU_VIEWED_KEY, forYouViewedAt).remove(FOR_YOU_POST_KEY).apply();
            }
            if (cascade) cascade(state.list);
            if (refresh && state.refreshLayout != null) state.refreshLayout.setRefreshing(false);
            if (page == 1 && state.list != null) state.list.post(() -> markVisibleRead(state));
            if (page == 0) {
                if (refresh && !savingCategories && !hasCategories(state)) {
                    selectedCategories.clear();
                    selectedCategories.addAll(savedCategories);
                }
                updateInterestsButton(true);
            }
            if (page == 0 || page == 1) updateNewPostsPill(page, true);
            if (refresh) cancelStalePrefetches(page);
            if (state.list != null) state.list.post(() -> {
                prefetch(page);
                placeAds(page);
                translateVisible(page);
            });
        }));
        getConnectionsManager().bindRequestToGuid(requestId, classGuid);
    }

    /** The feed starts over from its top: every post goes. */
    private void clearFeed(int page) {
        FeedState state = feeds[page];
        state.items.clear();
        state.messageKeys.clear();
        state.albums.clear();
        state.recs.clear();
        state.postIds.clear();
        state.seen.clear();
        state.emptyView = null;
        state.caughtUpMessage = Utilities.random.nextInt(3);
        state.offset = null;
        state.endReached = false;
        state.heights.clear();
        // [NEWS-ADS] The feed starts over from its top, and so do its ads.
        NewsAds.Queue adQueue = adQueue(page);
        if (adQueue != null) adQueue.clearPlacements();
    }

    private void cascade(UniversalRecyclerView list) {
        if (list == null) return;
        // Wait for the layout so freshly bound rows are included.
        list.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                list.getViewTreeObserver().removeOnPreDrawListener(this);
                ArrayList<View> children = new ArrayList<>();
                for (int i = 0; i < list.getChildCount(); i++) children.add(list.getChildAt(i));
                Collections.sort(children, (a, b) -> Integer.compare(a.getTop(), b.getTop()));
                for (int i = 0; i < children.size(); i++) {
                    View child = children.get(i);
                    child.animate().cancel();
                    child.setAlpha(0f);
                    child.setTranslationY(dp(24));
                    child.animate().alpha(1f).translationY(0).setStartDelay(i * 40L).setDuration(360).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
                }
                return true;
            }
        });
        list.invalidate();
    }

    @Override public void onParentTabAppear() {
        checkFontSize();
        // [NEWS-FIRST] News and Chats are swiped between: the feed stays exactly where it was (no cascade of its rows, no
        // interests block coming back) unless it loads something new.
        if (pager != null) {
            maybeRefreshOnOpen(pager.getCurrentPosition());
        }
    }

    @Override public void onResume() {
        super.onResume();
        if (parentLayout == null || !parentLayout.isInPreviewMode()) hidePreviewBlur();
        checkFontSize();
        if (wasSelected && pager != null) {
            maybeRefreshOnOpen(pager.getCurrentPosition());
        }
    }

    @Override public void onPause() {
        super.onPause();
        if (forYouOnView) saveForYouPlace();
    }

    private void checkFontSize() {
        if (lastFontSize == SharedConfig.fontSize) return;
        lastFontSize = SharedConfig.fontSize;
        for (FeedState state : feeds) {
            if (state.list == null) continue;
            state.list.getRecycledViewPool().clear();
            for (int i = 0; i < state.list.getChildCount(); i++) {
                View child = state.list.getChildAt(i);
                if (child instanceof FeedItemCell) ((FeedItemCell) child).checkFontSize();
            }
        }
    }

    private void markVisibleRead(FeedState state) {
        if (destroyed || state.list == null) return;
        int first = state.list.layoutManager.findFirstVisibleItemPosition();
        int last = state.list.layoutManager.findLastVisibleItemPosition();
        if (first < 0) return;
        TLRPC.Message max = null;
        for (int i = first; i <= last; i++) {
            UItem item = state.list.adapter.getItem(i);
            if (item == null || !(item.object instanceof MessageObject)) continue;
            TLRPC.Message message = ((MessageObject) item.object).messageOwner;
            if (max == null || message.date > max.date || message.date == max.date && message.id > max.id) max = message;
        }
        if (max == null) return;
        TLGen_FeedPosition position = new TLGen_FeedPosition();
        position.date = max.date;
        position.peer = max.peer_id;
        position.id = max.id;
        if (!isNewer(position, state.readPosition)) return;
        state.readPosition = position;
        getMessagesStorage().updateNewsFeedState(1, state.offset, state.readPosition);
        updateNewPostsPill(1, true);
        if (state.readRunnable != null) AndroidUtilities.cancelRunOnUIThread(state.readRunnable);
        AndroidUtilities.runOnUIThread(state.readRunnable = () -> {
            state.readRunnable = null;
            TLMethod_feed_readFeed req = new TLMethod_feed_readFeed();
            req.max_position = state.readPosition;
            getConnectionsManager().sendRequest(req, (response, error) -> {
                if (response instanceof TLGen_Updates) getMessagesController().processUpdates((TLGen_Updates) response, false);
            });
        }, 500);
    }

    private static boolean isNewer(TLGen_FeedPosition a, TLGen_FeedPosition b) {
        return b == null || a.date > b.date || a.date == b.date && a.id > b.id;
    }

    private boolean addMessage(FeedState state, TLRPC.Message message) {
        return addMessage(state, message, -1);
    }

    private boolean addMessage(FeedState state, TLRPC.Message message, int index) {
        if (message == null || message instanceof TLRPC.TL_messageEmpty || message.peer_id == null) return false;
        String key = MessageObject.getDialogId(message) + ":" + message.id;
        if (!state.messageKeys.add(key)) return false;
        MessageObject messageObject = new MessageObject(currentAccount, message, false, false);
        if (state == feeds[SEARCH]) messageObject.setQuery(searchQuery);
        FeedTelemetry.keepLowest(state.postIds, readKey(message), message.id);
        if (message.grouped_id != 0 && addToAlbum(state, messageObject)) return true;
        if (index < 0) state.items.add(messageObject);
        else state.items.add(index, messageObject);
        return true;
    }

    /** Joins the message to an already listed album row; false when it starts a new row. */
    private boolean addToAlbum(FeedState state, MessageObject messageObject) {
        long dialogId = messageObject.getDialogId(), groupId = messageObject.messageOwner.grouped_id;
        for (int i = 0; i < state.items.size(); i++) {
            Object object = state.items.get(i);
            if (!(object instanceof MessageObject)) continue;
            MessageObject main = (MessageObject) object;
            if (main.messageOwner.grouped_id != groupId || main.getDialogId() != dialogId) continue;
            ArrayList<MessageObject> album = state.albums.get(main);
            if (album == null) {
                album = new ArrayList<>();
                album.add(main);
            }
            album.add(messageObject);
            Collections.sort(album, (a, b) -> Integer.compare(a.getId(), b.getId()));
            // The row shows its message's caption, so prefer the album message that has one.
            if (TextUtils.isEmpty(main.messageOwner.message) && !TextUtils.isEmpty(messageObject.messageOwner.message)) {
                state.albums.remove(main);
                state.items.set(i, main = messageObject);
            }
            state.albums.put(main, album);
            return true;
        }
        return false;
    }

    private static TLRPC.Message pickGroupMessage(ArrayList<TLRPC.Message> messages) {
        if (messages == null || messages.isEmpty()) return null;
        for (TLRPC.Message message : messages) {
            if (message != null && !TextUtils.isEmpty(message.message)) return message;
        }
        return messages.get(0);
    }

    private boolean hasCategories(FeedState state) {
        for (Object item : state.items) if (item instanceof TLGen_FeedItem_feedItemInterestCategories) return true;
        return false;
    }

    private void cachePeers(ArrayList<TLGen_User> users, ArrayList<TLGen_Chat> chats) {
        getMessagesController().putUsers(users, false);
        getMessagesController().putChats(chats, false);
        getMessagesStorage().putUsersAndChats(users, chats, true, true);
    }

    private void loadCategories() {
        if (categoriesLoading || destroyed) return;
        categoriesLoading = true;
        categoriesError = false;
        int id = getConnectionsManager().sendRequest(new TLMethod_feed_getInterestCategories(), (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (destroyed) return;
            categoriesLoading = false;
            if (!(response instanceof TLGen_feed_InterestCategories_interestCategories)) {
                categoriesError = true;
                update(feeds[0]);
                return;
            }
            TLGen_feed_InterestCategories_interestCategories result = (TLGen_feed_InterestCategories_interestCategories) response;
            NewsSettings.setInterests(currentAccount, result);
            categories.clear();
            categories.addAll(result.categories);
            // A refresh must not overwrite unsaved edits or an in-flight save.
            if (!savingCategories && selectedCategories.equals(savedCategories)) {
                selectedCategories.clear();
                selectedCategories.addAll(result.selected);
                savedCategories.clear();
                savedCategories.addAll(result.selected);
            }
            updateInterestsButton(false);
            update(feeds[0]);
        }));
        getConnectionsManager().bindRequestToGuid(id, classGuid);
    }

    private void toggleCategory(int id) {
        if (savingCategories) return;
        if (!selectedCategories.remove(id)) selectedCategories.add(id);
        update(feeds[0]);
        updateInterestsButton(true);
    }

    private int getListBottomPadding(int page) {
        int padding = navigationBarHeight + dp((hasMainTabs ? DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS : 0) + (isInterestsButtonVisible() ? 60 : 0));
        return page == SEARCH ? Math.max(padding, imeHeight) : padding;
    }

    private static final int SAVE_NONE = 0, SAVE_INTERESTS = 1, SAVE_FOLDERS = 2, SAVE_LANGUAGES = 3;

    /** What the floating Save island saves now: the interests, or a changed folders / languages card. */
    private int floatingSaveKind() {
        if (searching) return SAVE_NONE;
        int page = pager != null ? pager.getCurrentPosition() : 0;
        if (page == 0) {
            if (savingCategories || hasCategories(feeds[0]) && !categories.isEmpty() && !selectedCategories.isEmpty() && !selectedCategories.equals(savedCategories)) return SAVE_INTERESTS;
            if (translateStep == 1 && !translateFolding) return SAVE_LANGUAGES;
        } else if (page == 1) {
            if (sourcesFoldingCard == NewsSettings.CARD_NONE && sourcesPickedInit && sourcesCard() == NewsSettings.CARD_FOLDERS && !sourcesPicked.equals(sourcesPickedInitial)) return SAVE_FOLDERS;
        }
        return SAVE_NONE;
    }

    private boolean isInterestsButtonVisible() {
        return floatingSaveKind() != SAVE_NONE;
    }

    private void updateInterestsButton(boolean animated) {
        boolean visible = !NekoConfig.hideNewsForYou && isInterestsButtonVisible();
        if (saveInterestsPill != null) {
            boolean stateChanged = saveInterestsPillVisible == null || saveInterestsPillVisible != visible;
            if (stateChanged || !animated && saveInterestsPill.getVisibility() != (visible ? View.VISIBLE : View.GONE)) {
                saveInterestsPillVisible = visible;
                saveInterestsPill.animate().cancel();
                if (animated && stateChanged) {
                    if (visible) {
                        if (saveInterestsPill.getVisibility() != View.VISIBLE) {
                            saveInterestsPill.setAlpha(0f);
                            saveInterestsPill.setScaleX(.7f);
                            saveInterestsPill.setScaleY(.7f);
                            saveInterestsPill.setTranslationY(dp(10));
                        }
                        saveInterestsPill.setVisibility(View.VISIBLE);
                        saveInterestsPill.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0)
                            .setDuration(320).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).withEndAction(null).start();
                    } else {
                        saveInterestsPill.animate().alpha(0f).scaleX(.7f).scaleY(.7f).translationY(dp(10))
                            .setDuration(320).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                            .withEndAction(() -> saveInterestsPill.setVisibility(View.GONE)).start();
                    }
                } else {
                    saveInterestsPill.setAlpha(visible ? 1f : 0f);
                    saveInterestsPill.setScaleX(visible ? 1f : .7f);
                    saveInterestsPill.setScaleY(visible ? 1f : .7f);
                    saveInterestsPill.setTranslationY(visible ? 0 : dp(10));
                    saveInterestsPill.setVisibility(visible ? View.VISIBLE : View.GONE);
                }
            }
            saveInterestsPill.setEnabled(visible && !savingCategories);
            saveInterestsButton.setLoading(savingCategories);
            int kind = floatingSaveKind();
            if (kind != SAVE_NONE) lastSaveKind = kind;
            int count = lastSaveKind == SAVE_FOLDERS ? sourcesPicked.size() : lastSaveKind == SAVE_LANGUAGES ? translateSkipPicked.size() : selectedCategories.size();
            String label = getString(lastSaveKind == SAVE_FOLDERS || lastSaveKind == SAVE_LANGUAGES ? R.string.NewsSourcesFoldersSave : R.string.NewsSaveInterests);
            saveInterestsButton.setText(label, animated);
            saveInterestsButton.setCount(count, animated);
            saveInterestsPill.setContentDescription(label + ", " + count);
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) saveInterestsPill.getLayoutParams();
            params.bottomMargin = navigationBarHeight + dp((hasMainTabs ? DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS : 0));
            saveInterestsPill.setLayoutParams(params);
        }
        for (int i = 0; i < feeds.length; i++) {
            FeedState state = feeds[i];
            if (state.list == null) continue;
            int padding = getListBottomPadding(i);
            if (state.list.getPaddingBottom() == padding) continue;
            state.list.setPadding(0, state.list.getPaddingTop(), 0, padding);
            // The fullscreen empty view subtracts list padding, so it shrinks above the keyboard.
            if (state.emptyView != null) state.emptyView.requestLayout();
        }
    }

    // MARK: [NEWS-SOURCES]

    private int archivedChannels = -1;

    /**
     * The archive question counts the archived channels: the archive's dialogs (messages.getDialogs, folder 1) load,
     * page by page, while the question is unanswered.
     */
    private void loadArchiveForSources() {
        if (destroyed || NewsHints.isArchiveAnswered(currentAccount)) return;
        MessagesController controller = getMessagesController();
        if (controller.isLoadingDialogs(1)) return;
        ArrayList<TLGen_Dialog> archived = controller.getDialogs(1);
        if (archived != null && archived.size() >= 1000) return;
        boolean fromCache = !controller.isDialogsEndReached(1);
        if (fromCache || !controller.isServerDialogsEndReached(1)) controller.loadDialogs(1, -1, 100, fromCache);
    }

    /** Which sources card Added shows now: the archive question, then the folders one. */
    private int sourcesCard() {
        if (sourcesFoldingCard != NewsSettings.CARD_NONE) return sourcesFoldingCard;
        if (!NewsHints.isArchiveAnswered(currentAccount) && NewsSettings.countArchivedChannels(currentAccount) > 0) return NewsSettings.CARD_ARCHIVE;
        if (!NewsHints.isFoldersAnswered(currentAccount) && !NewsSettings.foldersWithChannels(currentAccount).isEmpty()) return NewsSettings.CARD_FOLDERS;
        return NewsSettings.CARD_NONE;
    }

    private FeedPromptCell.Prompt sourcesPrompt() {
        int card = sourcesCard();
        if (card == NewsSettings.CARD_NONE) return null;
        // one card for both questions: answering the first turns it into the second
        FeedPromptCell.Prompt prompt;
        if (card == NewsSettings.CARD_ARCHIVE) {
            prompt = new FeedPromptCell.Prompt("news_sources", "archive");
            int count = Math.max(1, NewsSettings.countArchivedChannels(currentAccount));
            prompt.title = LocaleController.formatPluralString("NewsSourcesArchive", count, count);
            prompt.buttons.add(new FeedPromptCell.ButtonSpec(getString(R.string.NewsSourcesYes), true, true, () -> answerArchive(true)));
            prompt.buttons.add(new FeedPromptCell.ButtonSpec(getString(R.string.NewsSourcesNo), false, true, () -> answerArchive(false)));
        } else {
            prompt = new FeedPromptCell.Prompt("news_sources", "folders");
            prompt.title = getString(R.string.NewsSourcesFolders);
            ArrayList<MessagesController.DialogFilter> folders = sourcesFolders();
            if (!sourcesPickedInit) {
                sourcesPickedInit = true;
                sourcesPicked.clear();
                if (NewsHints.isFoldersAnswered(currentAccount)) sourcesPicked.addAll(NewsSettings.getShownFolders(currentAccount));
                sourcesPickedInitial.clear();
                sourcesPickedInitial.addAll(sourcesPicked);
            }
            for (MessagesController.DialogFilter folder : folders) {
                prompt.chips.add(new FeedPromptCell.ChipSpec(String.valueOf(folder.id), folder.name, null));
                if (sourcesPicked.contains(folder.id)) prompt.selected.add(String.valueOf(folder.id));
            }
            prompt.onChip = id -> {
                int folderId = Utilities.parseInt(id);
                if (!sourcesPicked.remove(folderId)) sourcesPicked.add(folderId);
                update(feeds[1]);
                updateInterestsButton(true);
            };
        }
        if (sourcesFoldingCard != NewsSettings.CARD_NONE) {
            prompt.folded = () -> {
                if (sourcesFoldingCard == NewsSettings.CARD_NONE) return;
                sourcesFoldingCard = NewsSettings.CARD_NONE;
                update(feeds[1]);
                applySourcesToAdded();
            };
        }
        return prompt;
    }

    /** Channels whose posts Added leaves out under the saved choice. */
    private HashSet<Long> sourcesExcluded() {
        HashSet<Long> out = new HashSet<>(), seen = new HashSet<>();
        for (Object object : feeds[1].items) {
            if (!(object instanceof MessageObject)) continue;
            long dialogId = ((MessageObject) object).getDialogId();
            if (seen.add(dialogId) && NewsSettings.isExcludedFromAdded(currentAccount, dialogId)) out.add(dialogId);
        }
        return out;
    }

    private void freezeAddedSources() {
        if (sourcesFrozenOut == null) sourcesFrozenOut = sourcesExcluded();
    }

    /** Added takes the new choice: if it changed, the list fades out and back in with its new posts. */
    private void applySourcesToAdded() {
        HashSet<Long> before = sourcesFrozenOut;
        if (before == null) return;
        if (before.equals(sourcesExcluded())) {
            sourcesFrozenOut = null;
            return;
        }
        UniversalRecyclerView list = feeds[1].list;
        if (list == null) {
            sourcesFrozenOut = null;
            return;
        }
        list.animate().cancel();
        list.animate().alpha(0f).setDuration(160).setInterpolator(CubicBezierInterpolator.EASE_OUT).withEndAction(() -> {
            sourcesFrozenOut = null;
            if (feeds[1].list != list) return;
            list.adapter.update(false);
            list.scrollToPosition(0);
            list.setTranslationY(dp(12));
            list.animate().alpha(1f).translationY(0).setDuration(320).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).withEndAction(null).start();
            glassEngine.invalidate();
        }).start();
    }

    private ArrayList<MessagesController.DialogFilter> sourcesFolders() {
        return NewsSettings.foldersWithChannels(currentAccount);
    }

    private void answerArchive(boolean include) {
        if (sourcesFoldingCard != NewsSettings.CARD_NONE) return;
        freezeAddedSources();
        NewsSettings.setIncludesArchive(currentAccount, include);
        // the folders question follows in the same card when there is one
        if (sourcesCard() != NewsSettings.CARD_FOLDERS) sourcesFoldingCard = NewsSettings.CARD_ARCHIVE;
        sourcesPickedInit = false;
        update(feeds[1]);
        saveSources();
    }

    private void answerFolders() {
        if (sourcesFoldingCard != NewsSettings.CARD_NONE) return;
        freezeAddedSources();
        HashSet<Integer> offered = new HashSet<>();
        for (MessagesController.DialogFilter folder : sourcesFolders()) offered.add(folder.id);
        HashSet<Integer> shown = new HashSet<>(sourcesPicked);
        shown.retainAll(offered);
        NewsSettings.setFolders(currentAccount, offered, shown);
        sourcesFoldingCard = NewsSettings.CARD_FOLDERS;
        update(feeds[1]);
        updateInterestsButton(true);
        saveSources();
    }

    /**
     * [NEWS-SETTINGS] Added's sources go to the server (through feed.getFeed); once it has them, "Settings saved" and
     * Added loads under them (archived channels let in come only from the server).
     */
    private void saveSources() {
        NewsSettings.saveSources(currentAccount, ok -> {
            if (!ok || destroyed) return;
            onNewsSettingsSaved();
            loadFeed(1, true);
        });
    }

    // MARK: [NEWS-TRANSLATE]

    private FeedPromptCell.Prompt translatePrompt() {
        if (NewsHints.isTranslateAnswered(currentAccount) && !translateFolding) return null;
        // [NEWS-TRANSLATE] translation is Premium's or the app config's
        if (!translateFolding && !getMessagesController().newsTranslationAllowed()) return null;
        FeedPromptCell.Prompt prompt = new FeedPromptCell.Prompt("news_translate", translateStep == 0 ? "ask" : "languages");
        if (translateStep == 0) {
            String target = NewsTranslator.target(currentAccount);
            String language = org.telegram.ui.Components.TranslateAlert2.languageNameCapital(target);
            prompt.title = LocaleController.formatString(R.string.NewsTranslatePrompt, language == null ? target : language);
            prompt.buttons.add(new FeedPromptCell.ButtonSpec(getString(R.string.NewsTranslateYes), true, true, () -> {
                if (translateFolding) return;
                translateStep = 1;
                translateSkipPicked.clear();
                // the server's list if it has one, else the keyboards' languages
                HashSet<String> saved = NewsSettings.getSkippedLanguages(currentAccount);
                translateSkipPicked.addAll(saved != null ? saved : NewsSettings.defaultSkippedLanguages(currentAccount));
                translateSkipPicked.remove(NewsTranslator.target(currentAccount));
                update(feeds[0]);
                updateInterestsButton(true);
            }));
            prompt.buttons.add(new FeedPromptCell.ButtonSpec(getString(R.string.NewsTranslateNotNow), false, true, () -> answerTranslate(false)));
        } else {
            prompt.title = getString(R.string.NewsTranslateSkip);
            addDontTranslateChips(prompt, currentAccount, translateSkipPicked);
            prompt.onChip = code -> {
                if (code.equals(NewsTranslator.target(currentAccount))) return; // the target is never translated
                if (CHIP_MORE.equals(code)) {
                    NewsLanguageMenu.showMulti(this, FeedPromptCell.lastChip, NewsTranslator.target(currentAccount), translateSkipPicked, set -> {
                        translateSkipPicked.clear();
                        translateSkipPicked.addAll(set);
                        update(feeds[0]);
                        updateInterestsButton(true);
                    });
                    return;
                } else if (!translateSkipPicked.remove(code)) {
                    translateSkipPicked.add(code);
                }
                update(feeds[0]);
                updateInterestsButton(true);
            };
        }
        if (translateFolding) {
            prompt.folded = () -> {
                if (!translateFolding) return;
                translateFolding = false;
                translateStep = 0;
                update(feeds[0]);
            };
        }
        return prompt;
    }

    /** The device's language: preselected under "Don't translate". */
    static String systemLanguage() {
        String lang = java.util.Locale.getDefault().getLanguage();
        return TextUtils.isEmpty(lang) ? "en" : lang.toLowerCase();
    }

    /**
     * The languages offered under "Don't translate", as the chat's translate panel suggests them: the app's and the
     * device's language, the chats' Do Not Translate ones and the keyboards' (TranslateController); never the target.
     */
    static ArrayList<String> translateLanguages(int account) {
        final String target = NewsTranslator.target(account);
        ArrayList<String> list = new ArrayList<>();
        for (org.telegram.messenger.TranslateController.Language l : org.telegram.messenger.TranslateController.getSuggestedLanguages(target)) {
            String code = NewsTranslator.normalize(l.code);
            if (!code.isEmpty() && !code.equals(target) && !list.contains(code)) list.add(code);
        }
        String system = systemLanguage();
        if (!system.equals(target) && !list.contains(system)) list.add(0, system);
        return list;
    }

    static final String CHIP_MORE = "more";

    /**
     * [NEWS-TRANSLATE] The Don't translate chips: the target first (always selected), the defaults, picked ones, then More.
     */
    static void addDontTranslateChips(FeedPromptCell.Prompt block, int account, java.util.Set<String> picked) {
        final String target = NewsTranslator.target(account);
        ArrayList<String> codes = new ArrayList<>();
        codes.add(target);
        for (String code : translateLanguages(account)) if (!codes.contains(code)) codes.add(code);
        for (String code : picked) if (!codes.contains(code)) codes.add(code);
        for (String code : codes) {
            String name = org.telegram.ui.Components.TranslateAlert2.languageNameCapital(code);
            block.chips.add(new FeedPromptCell.ChipSpec(code, name == null ? code : name, null));
            if (code.equals(target) || picked.contains(code)) block.selected.add(code);
        }
        block.chips.add(new FeedPromptCell.ChipSpec(CHIP_MORE, withIcon(getString(R.string.NewsTranslateMore), R.drawable.news_chevron_down), null));
    }

    private static CharSequence withIcon(String text, int icon) {
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(text + " \uFFFC");
        org.telegram.ui.Components.ColoredImageSpan span = new org.telegram.ui.Components.ColoredImageSpan(icon, org.telegram.ui.Components.ColoredImageSpan.ALIGN_CENTER);
        span.setSize(dp(12));
        sb.setSpan(span, sb.length() - 1, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private void answerTranslate(boolean translate) {
        if (translateFolding) return;
        if (translate) NewsSettings.setSkippedLanguages(currentAccount, translateSkipPicked);
        NewsSettings.setTranslate(currentAccount, true, translate);
        translateFolding = true;
        update(feeds[0]);
        updateInterestsButton(true);
        if (translate) {
            // [NEWS-SETTINGS] "Settings saved" once the server has it
            NewsSettings.saveForYou(currentAccount, ok -> {
                if (ok && !destroyed) onNewsSettingsSaved();
            });
        } else {
            onNewsSettingsSaved();
        }
        applyTranslationSetting();
    }

    /** The translation setting changed: the posts on screen show it, and those to translate are asked for. */
    void applyTranslationSetting() {
        for (FeedState state : feeds) {
            if (state.list == null) continue;
            for (int i = 0; i < state.list.getChildCount(); i++) {
                View child = state.list.getChildAt(i);
                if (child instanceof FeedItemCell) ((FeedItemCell) child).updateTranslation(true);
            }
        }
        translateVisible(0);
    }

    /**
     * [NEWS-TRANSLATE] On demand, as a chat does: only For you's posts on screen are translated (gathered for a moment
     * and sent in one batch by NewsTranslator). Added and the search are never translated.
     */
    private void translateVisible(int page) {
        if (page != 0 || !NewsTranslator.isActive(currentAccount)) return;
        FeedState state = feeds[page];
        if (state.list == null || state.list.adapter == null) return;
        int first = state.list.layoutManager.findFirstVisibleItemPosition(), last = state.list.layoutManager.findLastVisibleItemPosition();
        if (first < 0) return;
        final int count = state.list.adapter.getItemCount();
        for (int position = first; position <= last && position < count; position++) {
            UItem item = state.list.adapter.getItem(position);
            if (item != null && item.object instanceof MessageObject) translator.check(((MessageObject) item.object).messageOwner);
        }
        // the next posts down get their languages found now, so they arrive already showing Translating…
        for (int position = last + 1, ahead = 0; position < count && ahead < TRANSLATE_DETECT_AHEAD; position++) {
            UItem item = state.list.adapter.getItem(position);
            if (item == null || !(item.object instanceof MessageObject)) continue;
            translator.detectAhead(((MessageObject) item.object).messageOwner);
            ahead++;
        }
    }

    /** How many posts below the screen get their language detected in advance. */
    private static final int TRANSLATE_DETECT_AHEAD = 12;

    /** A post's translation state changed: its row on screen shows it (rows off screen read it as they are bound). */
    private void onPostTranslated(TLRPC.Message message) {
        if (destroyed) return;
        UniversalRecyclerView list = feeds[0].list;
        if (list == null) return;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (child instanceof FeedItemCell && ((FeedItemCell) child).getMessage() != null && ((FeedItemCell) child).getMessage().messageOwner == message) {
                ((FeedItemCell) child).updateTranslation(true);
            }
        }
    }

    // MARK: [NEWS-PINCH-HINT]

    private boolean pinchHintFolding, pinchHintFoldingExpanded;
    private int pinchHintSlot = -1;

    private FeedPromptCell.Prompt pinchHintPrompt(int page) {
        if (NewsHints.isPinchHintDone(currentAccount) && !pinchHintFolding) return null;
        // the hint teaches the gesture leading away from the current mode
        boolean expanded = pinchHintFolding ? pinchHintFoldingExpanded : mode.target > .5f;
        // one state for both modes: a switch crossfades the caption and the art in place
        FeedPromptCell.Prompt prompt = new FeedPromptCell.Prompt("news_pinch", "hint");
        prompt.title = getString(expanded ? R.string.NewsPinchInHint : R.string.NewsPinchOutHint);
        prompt.artKey = "pinch";
        prompt.pinchOut = !expanded;
        prompt.art = context -> new FeedPinchArt(context, !expanded, resourceProvider);
        prompt.onClose = () -> finishPinchHint();
        if (pinchHintFolding) {
            prompt.folded = () -> {
                if (!pinchHintFolding) return;
                pinchHintFolding = false;
                update(feeds[0]);
                update(feeds[1]);
            };
        }
        return prompt;
    }

    /** The gesture was used (or the hint closed): the hint folds away in both feeds and does not come back. */
    private void finishPinchHint() {
        if (NewsHints.isPinchHintDone(currentAccount)) return;
        NewsHints.setPinchHintDone(currentAccount);
        pinchHintFolding = true;
        pinchHintFoldingExpanded = mode.target > .5f;
        update(feeds[0]);
        update(feeds[1]);
    }

    // MARK: [NEWS-TRANSLATE] Don't translate from a post's menu

    /** The language a For you post is translated from (or about to be, or shown in), when it has a name; else null. */
    private String dontTranslateLanguage(int page, MessageObject message) {
        if (page != 0 || message == null || !NewsTranslator.isActive(currentAccount)) return null;
        if (translator.state(message.messageOwner) == NewsTranslator.STATE_NONE) return null;
        String lang = translator.sourceLanguage(message.messageOwner);
        if (lang == null || NewsTranslator.UNKNOWN.equals(lang) || TranslateAlert2.languageName(lang) == null) return null;
        return lang;
    }

    /** "Don't translate Ukrainian", in the language's accusative where the app has one (as the chats' menu says it). */
    private static CharSequence dontTranslateText(String lang) {
        boolean[] accusative = new boolean[1];
        String name = TranslateAlert2.languageName(lang, accusative);
        return LocaleController.formatString(accusative[0] ? R.string.DoNotTranslateLanguage : R.string.DoNotTranslateLanguageOther, name);
    }

    /** Puts the language on Don't translate (saved to the server); its posts on screen go back to their originals. */
    private void dontTranslate(String lang) {
        HashSet<String> skip = NewsSettings.getSkippedLanguages(currentAccount);
        if (skip == null) skip = new HashSet<>();
        if (skip.add(lang)) {
            NewsSettings.setSkippedLanguages(currentAccount, skip);
            NewsSettings.saveForYou(currentAccount, null);
        }
        applyTranslationSetting();
        boolean[] accusative = new boolean[1];
        String name = TranslateAlert2.languageName(lang, accusative);
        CharSequence text = TranslateAlert2.capitalFirst(AndroidUtilities.replaceTags(LocaleController.formatString(accusative[0] ? R.string.AddedToDoNotTranslate : R.string.AddedToDoNotTranslateOther, name)));
        BulletinFactory.of(this).createSimpleBulletin(R.raw.msg_translate, text, getString(R.string.Settings), this::openNewsSettings).show();
    }

    // MARK: [NEWS-SETTINGS]

    void openNewsSettings() {
        presentFragment(new NewsSettingsActivity(new NewsSettingsActivity.Delegate() {
            @Override
            public void onNewsSettingsChanged() {
                // back from the settings with a change: the feeds follow it
                sourcesFrozenOut = null;
                update(feeds[0]);
                update(feeds[1]);
                applyTranslationSetting();
            }

            @Override
            public void onNewsSettingsSaved(boolean sources) {
                if (destroyed) return;
                if (sources) loadFeed(1, true);
                AndroidUtilities.runOnUIThread(NewsActivity.this::showSettingsSavedHint, 150);
            }
        }));
    }

    /** A choice was saved from a card: the gear says the settings live there. */
    private void onNewsSettingsSaved() {
        AndroidUtilities.runOnUIThread(this::showSettingsSavedHint, 420);
    }

    private org.telegram.ui.Stories.recorder.HintView2 settingsHint;

    /** "Settings saved" under the gear (the header glass tooltip). */
    private void showSettingsSavedHint() {
        if (destroyed || !(fragmentView instanceof FrameLayout) || simpleActionBar == null || NewsAds.CONSTRUCTOR) return;
        View gear = simpleActionBar.getBackButton();
        if (gear == null || gear.getVisibility() != View.VISIBLE || !gear.isAttachedToWindow()) return;
        if (settingsHint != null) settingsHint.hide();
        final org.telegram.ui.Stories.recorder.HintView2 hint = settingsHint = new org.telegram.ui.Stories.recorder.HintView2(getContext(), org.telegram.ui.Stories.recorder.HintView2.DIRECTION_TOP)
            .setMultilineText(true)
            .setDuration(3500)
            .setHideByTouch(true)
            .useScale(true)
            .setRounding(12)
            .setInnerPadding(11, 7.15f, 11, 6.85f)
            .setTextSize(14)
            .setLineHeight(16)
            .setArrowSize(7, 6)
            .setFrostedTail(2.5f, 4);
        // the tail's tip on the button's centre, 4dp under its circle
        hint.setPadding(Math.round(gear.getLeft() + simpleActionBar.getLeft()), 0, dp(8), 0);
        // [TOOLTIP-GLASS] frosted over the feed (Android 12+), else the header hints' glass
        FeedState current = feeds[pager != null ? pager.getCurrentPosition() : 0];
        if (Build.VERSION.SDK_INT >= 31 && current.list != null) hint.setFrostedBackdrop(current.list);
        else hint.setGlass(getBaseSimpleGlass().factory);
        android.text.SpannableStringBuilder text = new android.text.SpannableStringBuilder(getString(R.string.NewsSettingsSaved));
        text.setSpan(new org.telegram.ui.Components.TypefaceSpan(AndroidUtilities.bold()), 0, text.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.append('\n').append(getString(R.string.NewsSettingsSavedText));
        hint.setText(text);
        hint.setOnHiddenListener(() -> {
            AndroidUtilities.removeFromParent(hint);
            if (settingsHint == hint) settingsHint = null;
        });
        ((FrameLayout) fragmentView).addView(hint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 150, Gravity.TOP | Gravity.FILL_HORIZONTAL));
        final int[] gearLoc = new int[2], rootLoc = new int[2];
        gear.getLocationInWindow(gearLoc);
        fragmentView.getLocationInWindow(rootLoc);
        final float gearCenterX = gearLoc[0] - rootLoc[0] + gear.getWidth() * gear.getScaleX() / 2f;
        final float gearBottom = gearLoc[1] - rootLoc[1] + gear.getHeight();
        hint.setJointPx(0, gearCenterX - hint.getPaddingLeft());
        // the glass circle is drawn ~1.67dp inside the button's box
        hint.setTranslationY(gearBottom - AndroidUtilities.dpf2(1.67f) + dp(4));
        hint.show();
    }

    private void saveCategories() {
        if (savingCategories || selectedCategories.isEmpty() || selectedCategories.equals(savedCategories)) return;
        savingCategories = true;
        updateInterestsButton(true);
        TLMethod_feed_setInterestCategories req = new TLMethod_feed_setInterestCategories();
        req.category_ids.addAll(selectedCategories);
        int id = getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (destroyed) return;
            savingCategories = false;
            if (TLGen_Bool.boolTrue.is(response)) {
                savedCategories.clear();
                savedCategories.addAll(req.category_ids);
                NewsSettings.setSelectedInterests(currentAccount, req.category_ids);
                categoriesSaved = true;
                for (int i = feeds[0].items.size() - 1; i >= 0; i--) {
                    if (feeds[0].items.get(i) instanceof TLGen_FeedItem_feedItemInterestCategories) feeds[0].items.remove(i);
                }
                update(feeds[0]);
                // A compact centred pill hugging its text (glass radius 24 = half its 48dp height).
                Bulletin saved = BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, getString(R.string.NewsInterestsSaved)).setPillStyle(true);
                if (saved.getLayout() instanceof Bulletin.LottieLayout) {
                    // contact_check fakes its check's cut-out with a black stroke over the white disc, which shows black on
                    // the glass toast; brightness becomes alpha, so the check is see-through and the disc takes the tint.
                    int tint = getThemedColor(Theme.key_undo_infoColor);
                    float third = 1f / 3f;
                    ((Bulletin.LottieLayout) saved.getLayout()).imageView.setColorFilter(new android.graphics.ColorMatrixColorFilter(new float[] {
                        0, 0, 0, 0, Color.red(tint),
                        0, 0, 0, 0, Color.green(tint),
                        0, 0, 0, 0, Color.blue(tint),
                        third, third, third, 0, 0,
                    }));
                }
                saved.show();
            } else {
                BulletinFactory.of(this).createErrorBulletin(getString(R.string.NewsInterestsError)).show();
            }
            updateInterestsButton(true);
        }));
        getConnectionsManager().bindRequestToGuid(id, classGuid);
    }

    private void openMessage(int page, MessageObject message) {
        Bundle args = new Bundle();
        long dialogId = message.getDialogId();
        args.putLong(dialogId < 0 ? "chat_id" : "user_id", Math.abs(dialogId));
        args.putInt("message_id", message.getId());
        args.putBoolean("from_news", true);
        if (getMessagesController().checkCanOpenChat(args, this)) {
            carryTranslation(page, message);
            ChatActivity chatActivity = new ChatActivity(args);
            chatActivity.setNewsPreviewMessage(message);
            timed.end();
            prepareChat(page, message, chatActivity);
            presentFragment(chatActivity);
        }
    }

    /**
     * [NEWS-TRANSLATE] A For you post shown translated goes to its chat translated: the chat shows News's translation
     * instead of asking for it again, and a channel with no translation choice of its own turns translation on
     * (TranslateController.openedNewsTranslation).
     */
    private void carryTranslation(int page, MessageObject message) {
        if (page != 0 || message == null || translator.state(message.messageOwner) != NewsTranslator.STATE_TRANSLATED) return;
        final String from = translator.sourceLanguage(message.messageOwner);
        if (from == null || NewsTranslator.UNKNOWN.equals(from)) return;
        getMessagesController().getTranslateController().openedNewsTranslation(message, from, NewsTranslator.target(currentAccount));
    }

    /**
     * What opening a post's chat gives it (a row tap, the viewer's Show in chat): open_post, sent by the chat once it is
     * created (on a tablet it opens in the right pane and presentFragment says false), and a recommended post's visit.
     */
    private void prepareChat(int page, MessageObject message, ChatActivity chat) {
        FeedTelemetry.Event event = feedEvent(page, message, "open_post", null);
        if (event.attr != null) chat.feedVisit = FeedReports.newVisit(event.attr, new int[] {event.msgId}, message.messageOwner.grouped_id); // no slate (Added, search today): a channel opened by itself
        chat.feedOpenPost = event;
    }

    @Override public boolean canParentTabsSlide(MotionEvent event, boolean forward) {
        if (isRowSwipeCandidate(forward)) return false;
        if (isPinching() || event.getPointerCount() > 1) return false; // [NEWS-PINCH-HINT] a pinch never pages
        if (searchResultsVisible) return true;
        if (pager == null || pager.isManualScrolling()) return false;
        int[] location = new int[2];
        simpleActionBar.getLocationOnScreen(location);
        // Header gestures navigate the main tabs. On the feed, a swipe toward the next page goes to Chats from either
        // page; a swipe back from Added returns to For you (the feed pager's), from For you it is the main tabs'.
        if (event.getRawY() < location[1] + simpleActionBar.getHeight()) return true;
        return forward || pager.getCurrentPosition() <= 0;
    }

    @Override public void onParentScrollToTop() {
        int page = searchResultsVisible ? SEARCH : pager != null ? pager.getCurrentPosition() : -1;
        if (page < 0 || feeds[page].list == null) return;
        if (page == 1 && feeds[1].hasNewer) {
            onNewPostsPillClick(1);
            return;
        }
        scrollToTopOfPage(page);
    }

    private void scrollToTopOfPage(int page) {
        if (page < 0 || page >= feeds.length || feeds[page].list == null) return;
        FeedState state = feeds[page];
        // Near the top the list scrolls there; from further away it jumps, the old and the new rows sliding as in the chat list.
        if (state.list.layoutManager.findFirstVisibleItemPosition() < 2) {
            state.list.smoothScrollToPosition(0);
            return;
        }
        anchors[page] = null;
        if (state.scrollHelper == null) {
            state.scrollHelper = new RecyclerAnimationScrollHelper(state.list, state.list.layoutManager);
            state.scrollHelper.setScrollListener(this::updateSearchField);
            state.scrollHelper.setAnimationCallback(new RecyclerAnimationScrollHelper.AnimationCallback() {
                @Override public void onEndAnimation() {
                    updateSearchField();
                }
            });
        }
        state.scrollHelper.setScrollDirection(RecyclerAnimationScrollHelper.SCROLL_DIRECTION_UP);
        state.scrollHelper.scrollToPosition(0, 0, false, true);
    }
    // MARK: [NEWS-PREFETCH] pictures ahead of the scroll

    /** How many posts below the screen get their small picture fetched ahead. */
    private static final int PREFETCH_POSTS = 6;
    /** Pictures asked ahead, by file name: their post, to drop them once the post has left the feed. */
    private final HashMap<String, Prefetch> prefetches = new HashMap<>();
    private final int[] prefetchedFrom = {-1, -1, -1};

    private static class Prefetch {
        final MessageObject message;
        final TLRPC.PhotoSize size;
        final int page;

        Prefetch(MessageObject message, TLRPC.PhotoSize size, int page) {
            this.message = message;
            this.size = size;
            this.page = page;
        }
    }

    /**
     * The next posts below the screen get their small picture (the compact row's, the gallery's stand-in) with low
     * priority, so scrolling meets pictures, not blurs. A row that comes on screen asks for the same file at its own
     * priority, which the loader raises.
     */
    private void prefetch(int page) {
        if (destroyed || page < 0 || page >= feeds.length) return;
        FeedState state = feeds[page];
        UniversalRecyclerView list = state.list;
        if (list == null || list.adapter == null || state.items.isEmpty()) return;
        int last = list.layoutManager.findLastVisibleItemPosition();
        if (last < 0 || last == prefetchedFrom[page]) return;
        prefetchedFrom[page] = last;
        // From the last post on screen on through the feed's own order.
        int from = 0;
        for (int position = last; position >= 0; position--) {
            UItem item = list.adapter.getItem(position);
            if (item != null && item.object instanceof MessageObject) {
                int index = indexOfIdentity(state.items, item.object);
                if (index >= 0) from = index + 1;
                break;
            }
        }
        int posts = 0;
        FileLoader loader = getFileLoader();
        for (int i = from; i < state.items.size() && posts < PREFETCH_POSTS; i++) {
            Object object = state.items.get(i);
            if (!(object instanceof MessageObject)) continue;
            posts++;
            MessageObject message = (MessageObject) object;
            ArrayList<MessageObject> album = state.albums.get(message);
            // What the row will show first: expanded, its gallery's pictures; compact, its thumbnails.
            boolean expanded = expandProgress(page, message) > 0f;
            int pictures = 0;
            for (MessageObject part : album != null && !album.isEmpty() ? album : Collections.singletonList(message)) {
                if (pictures >= 3) break; // a compact row's thumbnails, an expanded row's first screen of gallery
                FeedItemCell.Preview preview = FeedItemCell.preview(part, expanded);
                if (preview == null) continue;
                pictures++;
                String name = FileLoader.getAttachFileName(preview.size);
                if (TextUtils.isEmpty(name) || prefetches.containsKey(name)) continue;
                if (loader.getPathToAttach(preview.size, "jpg", true).exists()) continue;
                prefetches.put(name, new Prefetch(message, preview.size, page));
                loader.loadFile(preview.location, part, "jpg", FileLoader.PRIORITY_LOW, 1);
            }
        }
    }

    /** A refreshed feed (or a new search) drops the pictures still coming for posts no longer in it. */
    private void cancelStalePrefetches(int page) {
        prefetchedFrom[page] = -1;
        FeedState state = feeds[page];
        java.util.Iterator<java.util.Map.Entry<String, Prefetch>> it = prefetches.entrySet().iterator();
        while (it.hasNext()) {
            Prefetch prefetch = it.next().getValue();
            if (prefetch.page != page || indexOfIdentity(state.items, prefetch.message) >= 0) continue;
            getFileLoader().cancelLoadFile(prefetch.size);
            it.remove();
        }
    }

    private static int indexOfIdentity(ArrayList<Object> items, Object object) {
        for (int i = 0; i < items.size(); i++) if (items.get(i) == object) return i;
        return -1;
    }

    @Override public void onFragmentDestroy() {
        for (Prefetch prefetch : prefetches.values()) getFileLoader().cancelLoadFile(prefetch.size);
        prefetches.clear();
        hidePreviewBlur(); // News dropped under its preview (news_feed turned off): the tab bar comes back
        destroyed = true;
        AndroidUtilities.cancelRunOnUIThread(telemetryTick);
        timed.close();
        for (FeedReports.Reads r : reads) r.finish();
        mode.cancel();
        for (MorphValue value : rowModes.values()) value.cancel();
        for (MorphValue value : showMore.values()) value.cancel();
        if (LaunchActivity.instance != null) {
            LaunchActivity.instance.getRootAnimatedInsetsListener().unsubscribeFromWindowInsetsAnimation(this);
        }
        if (searchRunnable != null) AndroidUtilities.cancelRunOnUIThread(searchRunnable);
        getNotificationCenter().removeObserver(this, NotificationCenter.channelNewsUpdated);
        getNotificationCenter().removeObserver(this, NotificationCenter.didReceiveNewMessages);
        getNotificationCenter().removeObserver(this, NotificationCenter.newsSettingsUpdated);
        getNotificationCenter().removeObserver(this, NotificationCenter.newsFeedRead);
        getNotificationCenter().removeObserver(this, NotificationCenter.appConfigUpdated);
        getNotificationCenter().removeObserver(this, NotificationCenter.dialogsNeedReload);
        Bulletin.removeDelegate(this);
        super.onFragmentDestroy();
        for (FeedState state : feeds) {
            if (state.readRunnable != null) {
                AndroidUtilities.cancelRunOnUIThread(state.readRunnable);
                state.readRunnable.run();
            }
            state.list = null;
            state.scrollHelper = null;
            state.refreshLayout = null;
            state.newPostsPillContainer = null;
            state.newPostsPill = null;
            state.newPostsContent = null;
            state.newPostsArrow = null;
            state.newPostsText = null;
            state.newPostsPillVisible = null;
            state.emptyView = null;
            state.loadingView = null;
        }
    }

    private boolean isFullPageLoading(int page) {
        if (page == SEARCH && TextUtils.isEmpty(searchQuery)) return false;
        FeedState state = feeds[page];
        if (page != SEARCH && !state.cacheLoaded) return false;
        return state.items.isEmpty() && (page == SEARCH || !state.refreshing) && (state.loading || !state.loaded);
    }

    /**
     * The post's menu: feedback on For you's recommendations, its link and forwarding.
     * The post lifts over the blurred feed as a rounded card, scaled just enough to leave 8dp at each side, with the
     * menu always under it. A post too tall to stand over the menu lifts whole, its top under the header, and a drag
     * moves it up and down; it fades out where it goes under the menu or up past the header.
     */
    private void showPostMenu(int page, FeedItemCell cell, MessageObject message, ArrayList<MessageObject> album) {
        if (isRowMorphing(page, message) || fragmentView == null) return;
        // Added is the user's own channels; only recommendations take feedback.
        boolean recommended = page != 1;
        ArrayList<MessageObject> messages = album != null && !album.isEmpty() ? album : new ArrayList<>(Collections.singletonList(message));
        // [NEWS-PREVIEW] A compact row previews its channel as the chat list previews a chat (the post on the chat's
        // wallpaper, the menu under it); an expanded post lifts as a card. Both offer the same actions.
        if (!isRowExpanded(page, message)) {
            showPostChatPreview(page, message, messages, recommended);
            return;
        }
        ItemOptions options = ItemOptions.makeOptions(this, cell);
        if (recommended) {
            // Not interested: the lifted card fades out where it stands while its row leaves the list under it, in one motion.
            options.addView(feedbackRow(22, () -> { options.dismiss(); sendFeedback(page, message, true); }, () -> { options.leaveScrimInPlace().dismiss(); sendFeedback(page, message, false); }));
            options.addGap();
        }
        // [NEWS-TRANSLATE] a translated post's language can be put on Don't translate from here
        final String skipLanguage = dontTranslateLanguage(page, message);
        if (skipLanguage != null) {
            options.add(R.drawable.msg_block2, dontTranslateText(skipLanguage), () -> dontTranslate(skipLanguage)).makeMultiline(false);
        }
        options.add(R.drawable.msg_share, getString(R.string.ShareFile), () -> forward(page, message, messages));
        // It rests between the header and the tab bar, never under their pills.
        int[] location = new int[2];
        fragmentView.getLocationInWindow(location);
        int insetTop = location[1] + getHeaderHeight();
        int insetBottom = fragmentView.getRootView().getHeight() - location[1] - fragmentView.getHeight() + navigationBarHeight + dp(hasMainTabs ? DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS : 0);
        int width = cell.getWidth();
        // [NEWS-PREVIEW] 8dp margins at the sides; a taller post moves with a drag (setMoveScrimScrollable), not shrunk to fit.
        float scale = (width - dp(16)) / (float) width;
        // [NEWS-ADS] The lifted card and its menu share the header menu's corners (22dp) and the menu glass's shadow.
        float radius = dp(22) / scale;
        options.setScrimViewBackground(new CardBackground(getThemedColor(Theme.key_windowBackgroundWhite), radius, scale))
            .setMenuGlassRadius(dp(22))
            .menuFollowsMovingScrim()
            .moveScrimNearPlace()
            .setMenuGlassShadowAlpha(.5f)
            .setRoundRadius((int) radius)
            .setBlur(true)
            .allowMoveScrim()
            .setMoveScrimScale(scale)
            .setMoveScrimScrollable()
            .setMoveScrimOpaque()
            .setMoveScrimInsets(insetTop, insetBottom)
            .forceBottom(true)
            .hideScrimUnder()
            .show();
    }

    /** The fade under the header; a post lifted into its menu passes under it too. */
    private static class HeaderFade extends View implements ItemOptions.ScrimOverlay {
        HeaderFade(Context context) {
            super(context);
        }
    }

    /**
     * The lifted post's card. The menu fades its background with the dim; this one stays opaque, so the post never
     * shows through to the blur on its way out and back, and the dim's progress only rounds its corners.
     */
    private static class CardBackground extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float radius;
        private float progress;

        private final float scale;

        CardBackground(int color, float radius) {
            this(color, radius, 1f);
        }

        /** @param scale the card's lift scale: its shadow is the menu's (4dp, black 7.5%: the glass's, softened) on screen. */
        CardBackground(int color, float radius, float scale) {
            paint.setColor(color);
            this.radius = radius;
            this.scale = scale;
        }

        @Override public void draw(Canvas canvas) {
            rect.set(getBounds());
            paint.setShadowLayer(dp(4) / scale, 0, 0, Theme.multAlpha(0x13000000, progress)); // the menu glass's, at half
            canvas.drawRoundRect(rect, radius * progress, radius * progress, paint);
        }

        @Override public void setAlpha(int alpha) {
            progress = alpha / 255f;
        }

        @Override public void setColorFilter(android.graphics.ColorFilter colorFilter) {}

        @Override public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    /** The thumbs are drawn small in their 24dp icons. */
    private static void enlargeIcon(ItemOptions options) {
        ActionBarMenuSubItem item = options.getLast();
        if (item == null || item.getImageView() == null) return;
        item.getImageView().setScaleX(1.25f);
        item.getImageView().setScaleY(1.25f);
    }

    private String postLink(MessageObject message) {
        TLGen_Chat chat = getMessagesController().getChat(-message.getDialogId());
        String username = ChatObject.getPublicUsername(chat);
        String prefix = "https://" + getMessagesController().linkPrefix + "/";
        if (!TextUtils.isEmpty(username)) return prefix + username + "/" + message.getId();
        return prefix + "c/" + (-message.getDialogId()) + "/" + message.getId();
    }

    private void copyLink(MessageObject message) {
        AndroidUtilities.addToClipboard(postLink(message));
        BulletinFactory.of(this).createCopyLinkBulletin().show();
    }

    /**
     * A post the user is not interested in leaves the feed at once; the server learns either way, through the outbox
     * (persisted, retried, under the post's id: an album's lowest). There is no Undo, so it goes at the tap (reads.md §5).
     */
    private void sendFeedback(int page, MessageObject message, boolean interesting) {
        if (interesting) {
            report(feedEvent(page, message, FeedTelemetry.Event.LIKE, null));
            // [NEWS-PREVIEW] Filled thumbs that nod in (Lottie made from filled_reactions).
            BulletinFactory.of(this).createSimpleBulletin(R.raw.news_thumb_up, getString(R.string.NewsInterestingDone)).show();
            return;
        }
        // [NEWS-SETTINGS] hidden from For you on the server (listed under Hidden Channels); For you leaves it out at once
        // [NEWS-UNSEEN] once the server has answered both, what For you loads next takes them into account
        final int[] unanswered = {2};
        final WeakReference<NewsActivity> screen = new WeakReference<>(this); // an answer may be long in coming (the outbox)
        final Runnable answered = () -> {
            NewsActivity news = screen.get();
            if (--unanswered[0] == 0 && news != null) news.dropUnseenTail();
        };
        timed.end();
        FeedReports.event(currentAccount, feedEvent(page, message, FeedTelemetry.Event.DISLIKE, null), answered);
        NewsSettings.setChannelHidden(currentAccount, -message.getDialogId(), true, error -> {
            answered.run();
            if (error != null && "HIDDEN_CHANNELS_LIMIT".equals(error.text) && !destroyed) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.NewsHiddenChannelsLimit)).show();
            }
        });
        // The row leaves the list at once, as the menu closes: the lifted card fades out in place (leaveScrimInPlace),
        // a preview over the blur closes as the blur clears. The gap closes under them.
        FeedState state = feeds[page];
        if (state.items.remove(message)) {
            state.albums.remove(message);
            update(state);
        }
        BulletinFactory.of(this).createSimpleBulletin(R.raw.news_thumb_down, getString(R.string.NewsNotInterestedDone)).show();
    }

    private void forward(int page, MessageObject message, ArrayList<MessageObject> messages) {
        TLGen_Chat chat = getMessagesController().getChat(-message.getDialogId());
        String link = TextUtils.isEmpty(ChatObject.getPublicUsername(chat)) ? null : postLink(message);
        ShareAlert alert = new ShareAlert(getParentActivity(), messages, null, ChatObject.isChannelAndNotMegaGroup(chat), link, false, resourceProvider);
        // A forward to a chat is the server's to see; a copied link is the client's.
        alert.setDelegate(new ShareAlert.ShareAlertDelegate() {
            @Override public boolean didCopy() {
                report(feedEvent(page, message, "forward", "copy_link"));
                return false;
            }
        });
        showDialog(alert);
    }

    /** Opens the post's pictures in the viewer, zooming out of the tapped one and back into it. */
    private void openGallery(int page, FeedItemCell cell, int index) {
        ArrayList<MessageObject> media = new ArrayList<>(cell.getMedia());
        if (index >= media.size() || getParentActivity() == null) return;
        MessageObject item = media.get(index);
        String kind = FeedReports.mediaKind(item);
        MessageObject post = cell.getMessage();
        FeedTelemetry.Event event = kind != null ? feedEvent(page, post, "open_media", kind) : null;
        MessageObject first = media.get(0);
        PhotoViewer.getInstance().setParentActivity(this);
        boolean opened = PhotoViewer.getInstance().openPhoto(media, index, first.getDialogId(), 0, 0, new PhotoViewer.EmptyPhotoViewerProvider() {
            /** The picture the viewer hid last: Show in Chat closes it with the feed already detached, where no place is found to show it again. */
            private ImageReceiver hidden;
            @Override
            public void willShowInChat(ChatActivity chat) {
                prepareChat(page, post, chat); // as a tap on the post
            }
            @Override
            public void onClose() {
                if (hidden != null) hidden.setVisible(true, true);
                hidden = null;
            }
            @Override
            public PhotoViewer.PlaceProviderObject getPlaceForPhoto(MessageObject messageObject, TLRPC.FileLocation fileLocation, int index, boolean needPreview, boolean closing) {
                if (messageObject == null) return null;
                for (FeedState state : feeds) {
                    UniversalRecyclerView list = state.list;
                    if (list == null || !list.isAttachedToWindow()) continue;
                    for (int i = 0; i < list.getChildCount(); i++) {
                        View child = list.getChildAt(i);
                        if (!(child instanceof FeedItemCell)) continue;
                        FeedItemCell feedCell = (FeedItemCell) child;
                        ArrayList<MessageObject> cellMedia = feedCell.getMedia();
                        for (int j = 0; j < cellMedia.size(); j++) {
                            MessageObject item = cellMedia.get(j);
                            if (item.getId() != messageObject.getId() || item.getDialogId() != messageObject.getDialogId()) continue;
                            BackupImageView image = feedCell.getGalleryImage(j);
                            if (image == null || !image.isAttachedToWindow() || image.getAlpha() <= 0f) return null;
                            int[] coords = new int[2];
                            image.getLocationInWindow(coords);
                            PhotoViewer.PlaceProviderObject object = new PhotoViewer.PlaceProviderObject();
                            object.viewX = coords[0];
                            object.viewY = coords[1];
                            object.parentView = list;
                            list.getLocationInWindow(coords);
                            object.animatingImageViewYOffset = -coords[1];
                            object.imageReceiver = image.getImageReceiver();
                            object.thumb = object.imageReceiver.getBitmapSafe();
                            object.radius = object.imageReceiver.getRoundRadius(true);
                            object.dialogId = messageObject.getDialogId();
                            object.clipTopAddition = getHeaderHeight();
                            hidden = object.imageReceiver;
                            return object;
                        }
                    }
                }
                return null;
            }
        });
        if (opened && event != null) beginTimed(event, true, null);
    }

    private void haptic() {
        try {
            if (fragmentView != null) fragmentView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Exception ignore) {}
    }

    // MARK: [NEWS-ADS] trial sponsored posts

    private void updateAds() {
        for (int page = 0; page < 2; page++) {
            if (feeds[page].list != null) feeds[page].list.adapter.update(true);
        }
    }

    /** The left corner island: the trial ads' constructor (design, label, button) and the shuffler. */
    private void showAdsMenu() {
        if (simpleActionBar == null || simpleActionBar.getBackButton() == null) return;
        ItemOptions options = ItemOptions.makeOptions(this, simpleActionBar.getBackButton(), true);
        int design = NewsAds.getDesign(), label = NewsAds.getLabel(), button = NewsAds.getButton();

        ItemOptions labels = submenu(options, "Label");
        for (int i = 0; i < NewsAds.LABELS.length; i++) {
            final int l = i;
            labels.addChecked(label == l, NewsAds.LABELS[l], () -> { NewsAds.setLabel(l); updateAds(); options.dismiss(); });
        }
        labels.addGap();
        boolean bold = NewsAds.isLabelBold();
        labels.addChecked(bold, "Semibold", () -> { NewsAds.setLabelBold(true); updateAds(); options.dismiss(); });
        labels.addChecked(!bold, "Regular", () -> { NewsAds.setLabelBold(false); updateAds(); options.dismiss(); });
        labels.addGap();
        boolean dots = NewsAds.hasLabelDots();
        labels.addChecked(dots, "Dots (menu)", () -> { NewsAds.setLabelDots(!dots); updateAds(); options.dismiss(); });

        ItemOptions buttons = submenu(options, "Button");
        for (int i = 0; i < NewsAds.BUTTON_NAMES.length; i++) {
            final int b = i;
            buttons.addChecked(button == b, NewsAds.BUTTON_NAMES[b], () -> { NewsAds.setButton(b); updateAds(); options.dismiss(); });
        }

        options.add(R.drawable.menu_tag_edit, "Label", NewsAds.LABELS[label] + (bold ? "" : " · regular"), () -> options.openSwipeback(labels));
        options.add(R.drawable.msg_openin, "Button", NewsAds.BUTTON_NAMES[button], () -> options.openSwipeback(buttons));
        roundPageSelectors(labels, 12);
        roundPageSelectors(buttons, 12);
        options.setDimAlpha(0).show();
    }

    /** A swipeback page's first and last rows ripple within the menu's corners (radius in dp), as the main page's do. */
    private static void roundPageSelectors(ItemOptions page, int radius) {
        LinearLayout layout = page.getLinearLayout();
        if (layout == null) return;
        ActionBarMenuSubItem first = null, last = null;
        for (int i = 0; i < layout.getChildCount(); i++) {
            if (layout.getChildAt(i) instanceof ActionBarMenuSubItem) {
                if (first == null) first = (ActionBarMenuSubItem) layout.getChildAt(i);
                last = (ActionBarMenuSubItem) layout.getChildAt(i);
            }
        }
        if (first != null) first.updateSelectorBackground(true, first == last, radius);
        if (last != null && last != first) last.updateSelectorBackground(false, true, radius);
    }

    /** A page of the menu behind a Back row, as the chat's sponsor info. */
    private ItemOptions submenu(ItemOptions options, String title) {
        ItemOptions page = options.makeSwipeback();
        page.add(R.drawable.msg_arrow_back, getString(R.string.Back), options::closeSwipeback);
        page.addGap();
        if (title != null) page.addText(title, 13);
        return page;
    }

    private void onAdClick(FeedAdCell cell, int part) {
        if (part == FeedAdCell.PART_LABEL && NewsAds.hasLabelDots()) {
            // The dots promise the ad's menu (About These Ads is in it).
            showAdMenu(cell);
            return;
        }
        if (part == FeedAdCell.PART_LABEL) {
            RevenueSharingAdsInfoBottomSheet.showAlert(getContext(), this, false, resourceProvider);
            return;
        }
        NewsAds.Ad ad = cell.getAd();
        if (ad == null) return;
        openAd(ad);
    }

    // MARK: [NEWS-ADS] sponsored posts from the server

    private NewsAds.Queue adQueue(int page) {
        if (page < 0 || page >= adQueues.length) return null;
        if (adQueues[page] == null) adQueues[page] = new NewsAds.Queue(currentAccount, page == 0);
        return adQueues[page];
    }

    /** The tab's next ads, asked for alongside its posts (a no-op while some wait or the server had none this session). */
    private void requestAds(int page) {
        NewsAds.Queue queue = adQueue(page);
        if (queue == null || destroyed || NewsAds.getDesign() == NewsAds.DESIGN_OFF) return;
        queue.load(classGuid, () -> {
            if (destroyed) return;
            FeedState state = feeds[page];
            if (state.list != null) state.list.post(() -> placeAds(page));
        });
    }

    /**
     * Puts the tab's waiting ads among its posts, as many as fit. The first goes after first_after_posts posts, each
     * next one posts_between posts after the one before it, never earlier: an ad waits further down while the posts
     * since the last one are shorter than two screens, and it is only ever put where the user can't see it arrive (after
     * a post that goes on below the list's bottom, or one not laid out yet). The posts run out: the rest wait, unless no
     * ad was shown yet, which then stands at the feed's bottom. Out of ads, the tab asks for more once the user scrolls
     * to the last one.
     */
    private void placeAds(int page) {
        NewsAds.Queue queue = adQueue(page);
        FeedState state = feeds[page];
        if (queue == null || destroyed || state.list == null || !state.loaded || state.loading && state.refreshing || state.error) return;
        if (NewsAds.getDesign() == NewsAds.DESIGN_OFF || isMorphRunning()) return;
        UniversalRecyclerView list = state.list;
        int screen = list.getHeight();
        if (screen <= 0) return;

        // The posts on screen, and their heights.
        HashMap<String, View> laidOut = new HashMap<>();
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (!(child instanceof FeedItemCell) || ((FeedItemCell) child).getMessage() == null) continue;
            String key = readKey(((FeedItemCell) child).getMessage().messageOwner);
            laidOut.put(key, child);
            state.heights.put(key, child.getHeight());
        }
        ArrayList<String> posts = new ArrayList<>();
        for (Object object : state.items) if (object instanceof MessageObject) posts.add(readKey(((MessageObject) object).messageOwner));
        if (posts.isEmpty()) return;
        int lastLaidOut = -1;
        for (int i = posts.size() - 1; i >= 0 && lastLaidOut < 0; i--) if (laidOut.containsKey(posts.get(i))) lastLaidOut = i;
        // A post never laid out (the list jumped past it) counts as long as an average one.
        float estimate = 0;
        for (Integer h : state.heights.values()) estimate += h;
        estimate = state.heights.isEmpty() ? screen / 4f : estimate / state.heights.size();

        boolean changed = false;
        while (!queue.pending.isEmpty()) {
            NewsAds.Ad last = queue.lastPlaced();
            int lastIndex = last == null ? -1 : posts.indexOf(last.afterKey);
            if (last != null && lastIndex < 0) break; // its post left the feed: nothing to count from
            int from = lastIndex + (last == null ? queue.firstAfterPosts : queue.postsBetween);
            // After the first ad, the feed's end leaves the rest unshown: an ad stands between posts.
            int end = last != null && state.endReached ? posts.size() - 1 : posts.size();
            int anchor = -1;
            float gap = 0;
            for (int k = lastIndex + 1; k < end; k++) {
                View view = laidOut.get(posts.get(k));
                boolean below = view == null && k > lastLaidOut;
                // The gap after an ad is measured: wait until its posts are laid out.
                if (below && last != null) break;
                Integer height = view != null ? Integer.valueOf(view.getHeight()) : state.heights.get(posts.get(k));
                gap += height != null ? height : estimate;
                if (k < from || last != null && gap < 2 * screen) continue;
                if (view != null ? view.getBottom() < screen : !below) continue; // it would appear in sight, or behind the user
                anchor = k;
                break;
            }
            if (anchor < 0 && last == null && state.endReached) {
                // The feed ended before an ad could be shown: the first one stands at its bottom.
                anchor = Math.min(from, posts.size() - 1);
            }
            if (anchor < 0) break;
            NewsAds.Ad ad = queue.pending.remove(0);
            ad.afterKey = posts.get(anchor);
            queue.placed.add(ad);
            changed = true;
        }
        if (changed) update(state);

        // Out of ads: more once the user has reached the last one.
        NewsAds.Ad last = queue.lastPlaced();
        if (queue.pending.isEmpty() && (last == null || posts.indexOf(last.afterKey) <= lastLaidOut && !state.endReached)) requestAds(page);
    }

    /** An ad at least half on screen is viewed, once. */
    private void markAdsViewed(int page) {
        NewsAds.Queue queue = adQueue(page);
        UniversalRecyclerView list = feeds[page].list;
        if (queue == null || list == null) return;
        int top = list.getPaddingTop(), bottom = list.getHeight() - list.getPaddingBottom();
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (!(child instanceof FeedAdCell) || child.getHeight() <= 0 || ((FeedAdCell) child).isScrimHidden()) continue;
            int visible = Math.min(bottom, child.getBottom()) - Math.max(top, child.getTop());
            if (visible * 2 >= child.getHeight()) queue.markViewed(((FeedAdCell) child).getAd());
        }
    }

    private NewsAds.Queue queueOf(NewsAds.Ad ad) {
        for (NewsAds.Queue queue : adQueues) if (queue != null && (queue.placed.contains(ad) || queue.pending.contains(ad))) return queue;
        return null;
    }

    /** The ad's link, as a channel's ad opens it. */
    private void openAd(NewsAds.Ad ad) {
        if (ad == null || TextUtils.isEmpty(ad.url) || getParentActivity() == null) return;
        NewsAds.Queue queue = queueOf(ad);
        if (queue != null) queue.markClicked(ad, false);
        Browser.openUrl(getParentActivity(), Uri.parse(ad.url), true, false, false, null, null, false, getMessagesController().config.sponsoredLinksInappAllow.get(), false);
    }

    /** Reported or hidden: the ad leaves the feed (its place still spaces the next one). */
    private void hideAd(NewsAds.Ad ad) {
        if (ad == null || ad.hidden) return;
        ad.hidden = true;
        updateAds();
    }

    private void reportAd(NewsAds.Ad ad) {
        if (ad == null || getContext() == null) return;
        ReportBottomSheet.openSponsored(currentAccount, getContext(), 0, ad.message, BulletinFactory.of(this), resourceProvider,
            () -> showDialog(new PremiumFeatureBottomSheet(this, PremiumPreviewFragment.PREMIUM_FEATURE_ADS, true)),
            () -> hideAd(ad));
    }

    /**
     * As a sponsored post in a channel: Sponsor Info (the link, who the advertiser is, more details), Copy, About
     * These Ads, Report Ad, Hide. The ad lifts out of the list over the blur as a post does.
     */
    /** The menu over the ad where it stands, as it is (compact or expanded), whether long-pressed or opened by its label. */
    private void showAdMenu(FeedAdCell cell) {
        NewsAds.Ad ad = cell.getAd();
        if (ad == null || fragmentView == null) return;
        ItemOptions options = ItemOptions.makeOptions(this, cell, true);

        ItemOptions info = submenu(options, null);
        if (!TextUtils.isEmpty(ad.url)) {
            // The whole link, as a channel's ad shows it (its host decoded); held, it is copied.
            info.add(R.drawable.msg_link2, ad.displayUrl(), () -> {
                options.dismiss();
                openAd(ad);
            });
            View link = info.getLastView();
            if (link instanceof ActionBarMenuSubItem) {
                // Up to two lines, the row taller when it wraps.
                ((ActionBarMenuSubItem) link).setMultiline(false);
                TextView text = ((ActionBarMenuSubItem) link).getTextView();
                text.setMaxWidth(dp(260));
                text.setEllipsize(TextUtils.TruncateAt.END);
            }
            if (link != null) link.setOnLongClickListener(v -> {
                if (AndroidUtilities.addToClipboard(ad.url)) BulletinFactory.of(this).createCopyLinkBulletin().show();
                return true;
            });
        }
        if (ad.sponsorInfo != null) info.add(R.drawable.msg_channel, ad.sponsorInfo, () -> copy(ad.sponsorInfo));
        if (ad.additionalInfo != null) info.add(R.drawable.msg_info, ad.additionalInfo, () -> copy(ad.additionalInfo));

        options.add(R.drawable.msg_channel, getString(R.string.SponsoredMessageSponsorReportable), () -> options.openSwipeback(info));
        options.addGap();
        options.add(R.drawable.msg_copy, getString(R.string.Copy), () -> copy(ad.text));
        options.add(R.drawable.msg_info, getString(R.string.AboutRevenueSharingAds), () -> RevenueSharingAdsInfoBottomSheet.showAlert(getContext(), this, false, resourceProvider));
        if (ad.message.can_report) options.add(R.drawable.msg_block2, getString(R.string.ReportChat), () -> {
            options.dismiss();
            reportAd(ad);
        });
        roundPageSelectors(info, 12);

        int menuHeight = dp(48) * (ad.message.can_report ? 4 : 3) + dp(8) + dp(16);
        int[] location = new int[2];
        fragmentView.getLocationInWindow(location);
        int insetTop = location[1] + getHeaderHeight();
        int insetBottom = fragmentView.getRootView().getHeight() - location[1] - fragmentView.getHeight() + navigationBarHeight + dp((hasMainTabs ? DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS : 0));
        int available = fragmentView.getRootView().getHeight() - insetTop - insetBottom;
        int width = cell.getWidth(), height = cell.getHeight();
        float scale = Math.min((width - dp(16)) / (float) width, (available - menuHeight - dp(16)) / (float) height); // [NEWS-PREVIEW] the most of the screen: 8dp margins
        scale = Math.max(.3f, scale);
        // [NEWS-ADS] The lifted card has the header menu's corners (22dp); its menu a menu's own, as the preview's had.
        float radius = dp(22) / scale;
        haptic();
        options.setScrimViewBackground(new CardBackground(getThemedColor(Theme.key_windowBackgroundWhite), radius, scale))
            .menuFollowsMovingScrim()
            .moveScrimNearPlace()
            .setMenuGlassShadowAlpha(.5f)
            .setRoundRadius((int) radius)
            .setBlur(true)
            .allowMoveScrim()
            .setMoveScrimScale(scale)
            .setMoveScrimOpaque()
            .setMoveScrimInsets(insetTop, insetBottom)
            .forceBottom(true)
            .hideScrimUnder()
            // The menu starts at the lifted card's left edge: its pages (Sponsor Info is wider) all hang from there.
            .allowMoveScrimGravity(Gravity.LEFT)
            .translate(width * (1f - scale) / 2f, 0)
            .show();
    }

    // MARK: [NEWS-PREVIEW] chat-list-style previews from the compact feed

    private View previewBlur;

    /** The feed blurred under a preview, as the chat list does it (DialogsActivity.prepareBlurBitmap). */
    private void preparePreviewBlur() {
        if (fragmentView == null || fragmentView.getWidth() == 0) return;
        if (previewBlur == null) {
            previewBlur = new View(getContext()) {
                @Override public void setAlpha(float alpha) {
                    super.setAlpha(alpha);
                    if (fragmentView != null) fragmentView.invalidate();
                }
            };
            previewBlur.setForeground(new android.graphics.drawable.ColorDrawable(ColorUtils.setAlphaComponent(getThemedColor(Theme.key_windowBackgroundWhite), 100)));
            previewBlur.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            previewBlur.setOnClickListener(v -> finishPreviewFragment());
            ((FrameLayout) fragmentView).addView(previewBlur, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        }
        int w = (int) (fragmentView.getMeasuredWidth() / 9f), h = (int) (fragmentView.getMeasuredHeight() / 9f);
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(getThemedColor(Theme.key_windowBackgroundWhite));
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(1f / 9f, 1f / 9f);
        previewBlur.setVisibility(View.GONE);
        fragmentView.draw(canvas);
        Utilities.stackBlurBitmap(bitmap, Math.max(9, Math.max(w, h) / 180));
        previewBlur.setBackground(new android.graphics.drawable.BitmapDrawable(getContext().getResources(), bitmap));
        previewBlur.setAlpha(0f);
        previewBlur.setVisibility(View.VISIBLE);
        previewBlur.bringToFront();
        setMainTabsVisible(false);
    }

    /** The main tab bar steps aside while a preview stands over the blur, as the chat list's does. */
    private void setMainTabsVisible(boolean visible) {
        if (getParentLayout() == null) return;
        for (BaseFragment f : getParentLayout().getFragmentStack()) {
            if (f instanceof MainTabsActivity) ((MainTabsActivity) f).setTabsVisibleByTab(visible);
        }
    }

    private void hidePreviewBlur() {
        if (previewBlur != null && previewBlur.getVisibility() == View.VISIBLE) {
            previewBlur.setVisibility(View.GONE);
            previewBlur.setBackground(null);
            setMainTabsVisible(true);
        }
    }

    @Override public void onTransitionAnimationProgress(boolean isOpen, float progress) {
        super.onTransitionAnimationProgress(isOpen, progress);
        if (previewBlur != null && previewBlur.getVisibility() == View.VISIBLE) previewBlur.setAlpha(isOpen ? 1f - progress : progress);
    }

    @Override public void onTransitionAnimationEnd(boolean isOpen, boolean backward) {
        super.onTransitionAnimationEnd(isOpen, backward);
        if (isOpen) hidePreviewBlur();
    }

    @Override public void onBecomeFullyHidden() {
        super.onBecomeFullyHidden();
        if (parentLayout == null || !parentLayout.isInPreviewMode()) hidePreviewBlur();
    }

    private ActionBarMenuSubItem previewItem(ActionBarPopupWindow.ActionBarPopupWindowLayout menu, boolean top, boolean bottom, int icon, CharSequence text, Runnable action) {
        ActionBarMenuSubItem item = new ActionBarMenuSubItem(getParentActivity(), top, bottom, resourceProvider);
        item.setTextAndIcon(text, icon);
        item.setMinimumWidth(160);
        item.setOnClickListener(v -> {
            finishPreviewFragment();
            if (action != null) action.run();
        });
        menu.addView(item);
        return item;
    }

    private static final int FEEDBACK_ROW = 64;

    /**
     * Interesting / Not Interested as one binary row: two halves, each a large thumb over a small caption; the row heads
     * the menu, so its halves ripple within the menu's top corners (radius in dp).
     */
    private LinearLayout feedbackRow(int radius, Runnable interesting, Runnable notInteresting) {
        LinearLayout row = new LinearLayout(getParentActivity());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setMinimumWidth(dp(220));
        row.setMinimumHeight(dp(FEEDBACK_ROW));
        int iconColor = getThemedColor(Theme.key_actionBarDefaultSubmenuItemIcon), textColor = getThemedColor(Theme.key_actionBarDefaultSubmenuItem);
        int selector = getThemedColor(Theme.key_dialogButtonSelector);
        for (int k = 0; k < 2; k++) {
            boolean up = k == 0;
            LinearLayout half = new LinearLayout(getParentActivity());
            half.setOrientation(LinearLayout.VERTICAL);
            half.setGravity(Gravity.CENTER);
            ImageView icon = new ImageView(getParentActivity());
            icon.setImageResource(up ? R.drawable.msg_rate_up : R.drawable.msg_rate_down);
            icon.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            half.addView(icon, LayoutHelper.createLinear(30, 30, Gravity.CENTER_HORIZONTAL));
            TextView caption = new TextView(getParentActivity());
            caption.setText(getString(up ? R.string.NewsInteresting : R.string.NewsNotInterested));
            caption.setTextSize(12);
            caption.setTextColor(textColor);
            caption.setSingleLine(true);
            half.addView(caption, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 3, 0, 0));
            float r = dp(radius);
            android.graphics.drawable.GradientDrawable mask = new android.graphics.drawable.GradientDrawable();
            mask.setColor(0xffffffff);
            mask.setCornerRadii(up ? new float[] {r, r, 0, 0, 0, 0, 0, 0} : new float[] {0, 0, r, r, 0, 0, 0, 0});
            half.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(selector), null, mask));
            half.setOnClickListener(v -> (up ? interesting : notInteresting).run());
            row.addView(half, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f));
        }
        return row;
    }

    /** The post's channel opened as a preview at the post (highlighted), with its actions under it. */
    private void showPostChatPreview(int page, MessageObject message, ArrayList<MessageObject> messages, boolean recommended) {
        if (getParentActivity() == null || AndroidUtilities.displaySize.x > AndroidUtilities.displaySize.y) return;
        Bundle args = new Bundle();
        args.putLong("chat_id", -message.getDialogId());
        args.putInt("message_id", message.getId());
        if (!getMessagesController().checkCanOpenChat(args, this)) return;
        ActionBarPopupWindow.ActionBarPopupWindowLayout menu = new ActionBarPopupWindow.ActionBarPopupWindowLayout(getParentActivity(), R.drawable.popup_fixed_alert4, resourceProvider, ActionBarPopupWindow.ActionBarPopupWindowLayout.FLAG_SHOWN_FROM_BOTTOM);
        if (recommended) {
            menu.addView(feedbackRow(12, () -> { finishPreviewFragment(); sendFeedback(page, message, true); }, () -> { finishPreviewFragment(); sendFeedback(page, message, false); }),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, FEEDBACK_ROW));
            menu.addView(new ActionBarPopupWindow.GapView(getParentActivity(), resourceProvider), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));
        }
        // [NEWS-TRANSLATE] a translated post's language can be put on Don't translate from here
        final String skipLanguage = dontTranslateLanguage(page, message);
        if (skipLanguage != null) {
            previewItem(menu, !recommended, false, R.drawable.msg_block2, dontTranslateText(skipLanguage), () -> dontTranslate(skipLanguage)).setMultiline(false);
        }
        previewItem(menu, !recommended && skipLanguage == null, true, R.drawable.msg_share, getString(R.string.ShareFile), () -> forward(page, message, messages));
        haptic();
        preparePreviewBlur();
        carryTranslation(page, message);
        ChatActivity chat = new ChatActivity(args);
        if (presentFragmentAsPreviewWithMenu(chat, menu)) chat.allowExpandPreviewByClick = true;
        else hidePreviewBlur();
    }

    private void copy(String text) {
        if (AndroidUtilities.addToClipboard(text)) {
            BulletinFactory.of(this).createCopyBulletin(getString(R.string.TextCopied)).show();
        }
    }

    /** Switches every row between Compact and Expanded; each list keeps the row it is read at in place. */
    private void setExpandedMode(boolean expanded) {
        setExpandedMode(expanded, false);
    }

    /** @param pinched the pinch already holds each list's anchor (beginPinch): the lists keep them. */
    private void setExpandedMode(boolean expanded, boolean pinched) {
        if (expandedMode == expanded) return;
        expandedMode = expanded;
        // The rows ahead now show other pictures (gallery or thumbnails): fetched anew for the mode.
        java.util.Arrays.fill(prefetchedFrom, -1);
        updateModeToggle(true);
        MessagesController.getGlobalMainSettings().edit().putBoolean(EXPANDED_KEY, expanded).apply();
        haptic();
        for (int page = 0; page < feeds.length; page++) {
            if (!pinched) anchors[page] = captureCentredAnchor(page);
            else if (anchors[page] != null) anchors[page].corrSet = false; // the centred rule's nudge, for the new target
        }
        float target = expanded ? 1f : 0f;
        for (MorphValue row : rowModes.values()) row.animateTo(target);
        mode.animateTo(target);
        // [NEWS-PINCH-HINT] the hint turns to the other gesture
        if (!NewsHints.isPinchHintDone(currentAccount) && !pinchHintFolding) {
            for (int page = 0; page < 2; page++) update(feeds[page]);
        }
    }

    /** Expands or collapses one row; it keeps its top, and lands in view if it was partly above. */
    private void toggleRow(int page, FeedItemCell cell) {
        MessageObject message = cell.getMessage();
        FeedState state = feeds[page];
        if (message == null || state.list == null) return;
        String key = postKey(page, message);
        MorphValue row = rowModes.get(key);
        if (row == null) rowModes.put(key, row = new MorphValue(mode.value, mode.target));
        int position = state.list.getChildAdapterPosition(cell);
        if (position != RecyclerView.NO_POSITION) {
            Anchor anchor = new Anchor();
            anchor.position = position;
            anchor.top = cell.getTop();
            anchor.row = row;
            anchor.from = row.value;
            anchors[page] = anchor;
        }
        haptic();
        if (row.target <= .5f) report(feedEvent(page, message, "expand", null));
        row.animateTo(row.target > .5f ? 0f : 1f);
    }

    private static boolean isShowMoreOnScreen(FeedItemCell cell) {
        if (!(cell.getParent() instanceof View)) return true;
        final View list = (View) cell.getParent();
        final float bottom = cell.getY() + cell.getShowMoreBottom();
        return bottom <= list.getHeight() - list.getPaddingBottom() && bottom >= list.getPaddingTop();
    }

    private void revealMore(int page, MessageObject message) {
        String key = postKey(page, message);
        MorphValue value = showMore.get(key);
        if (value == null || value.target < 1f) report(feedEvent(page, message, "expand", null)); // once per reveal, not per tap
        if (value == null) showMore.put(key, value = new MorphValue(0f, 0f));
        value.animateTo(1f);
    }

    private static String postKey(int page, MessageObject message) {
        return page + "_" + message.getDialogId() + "_" + message.getId();
    }

    private float expandProgress(int page, MessageObject message) {
        MorphValue row = rowModes.get(postKey(page, message));
        return row != null ? row.value : mode.value;
    }

    private boolean isRowExpanded(int page, MessageObject message) {
        MorphValue row = rowModes.get(postKey(page, message));
        return (row != null ? row.target : mode.target) > .5f;
    }

    private boolean isRowMorphing(int page, MessageObject message) {
        MorphValue row = rowModes.get(postKey(page, message));
        return row != null ? row.isRunning() : mode.isRunning();
    }

    /**
     * A list resting at its top keeps its first row's top (the layout manager's own anchor);
     * anywhere else the row crossing the visible centre keeps its midpoint's distance from it.
     */
    private Anchor captureCentredAnchor(int page) {
        UniversalRecyclerView list = feeds[page].list;
        if (list == null || list.getChildCount() == 0 || !list.canScrollVertically(-1)) return null;
        float centre = (list.getHeight() - list.getPaddingBottom()) / 2f;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (child.getTop() > centre || child.getBottom() < centre) continue;
            int position = list.getChildAdapterPosition(child);
            if (position == RecyclerView.NO_POSITION) continue;
            Anchor anchor = new Anchor();
            anchor.position = position;
            anchor.centre = centre;
            anchor.midOffset = (child.getTop() + child.getBottom()) / 2f - centre;
            return anchor;
        }
        return null;
    }

    private void applyAnchor(int page) {
        Anchor anchor = anchors[page];
        UniversalRecyclerView list = feeds[page].list;
        if (anchor == null || list == null) return;
        View view = list.layoutManager.findViewByPosition(anchor.position);
        if (view == null) return;
        float topF;
        if (anchor.pinch) {
            float height = heightAt(view, -1);
            topF = anchor.focal - anchor.frac * height;
            // [NEWS-PINCH] On its way to Expanded the row is drawn into view: from where it was cut (if it was) to the
            // uncovered area as the mode gets there, so it lands whole with no scroll after the fingers let go.
            float expanding = anchor.fromValue >= 1f ? 0f : Math.max(0f, Math.min(1f, (mode.value - anchor.fromValue) / (1f - anchor.fromValue)));
            float low = anchor.visibleTop - (1f - expanding) * Math.max(0f, anchor.visibleTop - anchor.fromTop);
            float high = anchor.visibleBottom + (1f - expanding) * Math.max(0f, anchor.fromBottom - anchor.visibleBottom);
            if (topF + height > high) topF = high - height;
            if (topF < low) topF = low; // a row taller than the area shows its top
        } else if (anchor.row != null) {
            MorphValue row = anchor.row;
            float travelled = row.target == anchor.from ? 1f : Math.max(0f, Math.min(1f, (row.value - anchor.from) / (row.target - anchor.from)));
            topF = AndroidUtilities.lerp(anchor.top, Math.max(list.getPaddingTop(), anchor.top), travelled);
        } else {
            // [NEWS-MORPH] The midpoint rule to the sub-pixel, nudged once so the row's final top is a whole pixel: the
            // rows then glide into place (FeedList.applyFractions) instead of stepping a pixel at the very end.
            if (!anchor.corrSet) {
                float finalTop = anchor.centre + anchor.midOffset - heightAt(view, mode.target) / 2f;
                anchor.corr = Math.round(finalTop) - finalTop;
                anchor.corrSet = true;
            }
            topF = anchor.centre + anchor.midOffset - heightAt(view, -1) / 2f + anchor.corr;
        }
        anchor.topF = topF;
        anchor.hasTopF = true;
        // the layout counts the offset from the list's top padding (under the header), the anchors from its top
        list.layoutManager.scrollToPositionWithOffset(anchor.position, Math.round(topF) - list.getPaddingTop());
    }

    private void onMorphFrame() {
        for (int page = 0; page < feeds.length; page++) {
            UniversalRecyclerView list = feeds[page].list;
            if (list == null) continue;
            for (int i = 0; i < list.getChildCount(); i++) {
                View child = list.getChildAt(i);
                if (child instanceof FeedItemCell) ((FeedItemCell) child).syncProgress();
                else if (child instanceof FeedAdCell) ((FeedAdCell) child).syncProgress();
            }
            applyAnchor(page);
        }
    }

    private void onMorphEnd() {
        if (destroyed) return;
        onMorphFrame();
        if (mode.isRunning()) return;
        boolean running = false;
        for (Iterator<MorphValue> it = rowModes.values().iterator(); it.hasNext(); ) {
            MorphValue row = it.next();
            if (row.isRunning()) running = true;
            else if (row.target == mode.target) it.remove();
        }
        for (MorphValue value : showMore.values()) running |= value.isRunning();
        if (!running) {
            Arrays.fill(anchors, null);
            // [NEWS-MORPH] The rows' sub-pixel offsets end at zero with the morph (a layout may not follow).
            for (FeedState state : feeds) if (state.list instanceof FeedList) ((FeedList) state.list).applyFractions();
            for (int page = 0; page < feeds.length; page++) {
                prefetch(page);
                placeAds(page);
            }
        }
    }

    private boolean isPinching() {
        for (FeedState state : feeds) if (state.list instanceof FeedList && ((FeedList) state.list).pinching) return true;
        return false;
    }

    // MARK: [NEWS-PINCH] the fingers hold the mode between Compact and Expanded


    /**
     * The fingers take the mode where it is (a running switch stops under them). The pinched list keeps the row under
     * the fingers there, the other lists their centred row.
     */
    private void beginPinch(int page, float focalY) {
        mode.track(mode.value);
        for (int p = 0; p < feeds.length; p++) if (p != page) anchors[p] = captureCentredAnchor(p);
        Anchor anchor = capturePinchAnchor(page, focalY);
        anchors[page] = anchor != null ? anchor : captureCentredAnchor(page);
    }

    private Anchor capturePinchAnchor(int page, float focalY) {
        UniversalRecyclerView list = feeds[page].list;
        if (list == null) return null;
        View best = null;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (list.getChildAdapterPosition(child) == RecyclerView.NO_POSITION) continue;
            float top = child.getTop() + child.getTranslationY(), bottom = top + heightAt(child, -1);
            float distance = focalY < top ? top - focalY : focalY > bottom ? focalY - bottom : 0f;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = child;
            }
        }
        if (best == null) return null;
        float top = best.getTop() + best.getTranslationY(), height = heightAt(best, -1);
        Anchor anchor = new Anchor();
        anchor.pinch = true;
        anchor.position = list.getChildAdapterPosition(best);
        anchor.focal = focalY;
        anchor.frac = height > 0 ? Math.max(0f, Math.min(1f, (focalY - top) / height)) : 0f;
        anchor.fromValue = mode.value;
        anchor.fromTop = top;
        anchor.fromBottom = top + height;
        anchor.visibleTop = pinchVisibleTop(page);
        anchor.visibleBottom = list.getHeight() - list.getPaddingBottom();
        return anchor;
    }

    /** The fingers moved: the mode goes to `value`, and the pinched row follows the point under them. */
    private void pinchTo(int page, float value, float focalY) {
        Anchor anchor = anchors[page];
        boolean moved = anchor != null && anchor.pinch && anchor.focal != focalY;
        if (moved) anchor.focal = focalY;
        if (mode.value != value) mode.track(value); // a morph frame places the rows
        else if (moved) applyAnchor(page);
    }

    /**
     * The fingers let go: the mode lands at the end they took it toward (or the one they were flicking to), the pinched
     * row with it where the fingers' rule puts it (applyAnchor): no scroll of its own.
     */
    private void endPinch(int page, boolean expand, float velocity) {
        boolean switching = expand != expandedMode;
        float target = expand ? 1f : 0f;
        mode.release(switching ? target : mode.target, velocity);
        if (switching) {
            finishPinchHint();
            setExpandedMode(expand, true);
        }
    }

    /**
     * The top of what the list shows uncovered, in its coordinates: under the header (For you / Added) and, while it is
     * up, the New posts island.
     */
    private float pinchVisibleTop(int page) {
        FeedState state = feeds[page];
        UniversalRecyclerView list = state.list;
        int[] at = new int[2];
        list.getLocationInWindow(at);
        float listY = at[1];
        float top = getHeaderHeight();
        if (fragmentView != null) {
            fragmentView.getLocationInWindow(at);
            top += at[1] - listY;
        } else {
            top -= listY;
        }
        View pill = state.newPostsPill, button = state.newPostsContent;
        if (pill != null && button != null && Boolean.TRUE.equals(state.newPostsPillVisible) && button.isAttachedToWindow()) {
            // the button's resting place (the accent pill, not its glass island): its appearing slide and scale left out
            pill.getLocationInWindow(at);
            float pillTop = at[1] - pill.getTranslationY() + pill.getHeight() * (pill.getScaleY() - 1f) / 2f;
            float bottom = pillTop + button.getTop() + button.getHeight() - listY;
            top = Math.max(top, bottom);
        }
        return top + dp(6);
    }

    private boolean isRowSwipeCandidate(boolean forward) {
        // Rows reveal Expand / Collapse by a swipe toward the start of the line.
        if (LocaleController.isRTL != forward) return false;
        UniversalRecyclerView list = searchResultsVisible ? feeds[SEARCH].list : pager != null ? feeds[pager.getCurrentPosition()].list : null;
        return list instanceof FeedList && ((FeedList) list).isSwipeCandidate();
    }

    // MARK: read metrics and feed events (reads.md, the iOS client's rules)

    /**
     * Every 100 ms (400 ms while away). A list's reads count while at least half of it is on screen (the pager's and the
     * main tabs' slides, the search's fade), nothing is over News (a screen, a sheet, a dialog, the viewer, the lock) and the app is
     * in the foreground; leaving ends them. A timed action ends when the user is back: News, selected and visible, active
     * again after the action began and left; its media viewer closed (whatever covers News next); News no longer the
     * selected tab.
     */
    private void telemetryTick() {
        MainTabsActivity tabs = null;
        if (getParentLayout() != null) for (BaseFragment f : getParentLayout().getFragmentStack()) if (f instanceof MainTabsActivity) tabs = (MainTabsActivity) f;
        boolean selected = tabs != null && tabs.getCurrentVisibleFragment() == this;
        boolean visible = FeedReports.isVisible(tabs) && !FeedReports.hasDialog(this), active = selected && visible; // News's own dialogs too
        boolean viewer = PhotoViewer.hasInstance() && PhotoViewer.getInstance().isVisible();
        timed.tick(visible, active, viewer, FeedReports.top(this));
        if (!selected && wasSelected) timed.end();
        // [NEWS-ADS] News opened again: a new session of the feed, where a tab that had no ads asks again.
        if (selected && !wasSelected) for (NewsAds.Queue queue : adQueues) if (queue != null) queue.newSession();
        wasSelected = selected;
        boolean counting = false;
        for (int page = 0; page < reads.length; page++) {
            boolean on = visible && FeedReports.isHalfOnScreen(feeds[page].list);
            counting |= on;
            if (on) markAdsViewed(page);
            if (page == 0) trackForYouOnView(on);
            updateReads(page);
            reads[page].tracker.setActive(on);
            reads[page].tracker.tick();
        }
        AndroidUtilities.runOnUIThread(telemetryTick, counting || active ? 100 : 400);
    }

    /**
     * The list's posts in the viewport the header, the floating tab bar and the keyboard leave, with the pull-to-refresh
     * shift; an album keyed by its grouped id; each row measured as it shows (a card, a cut text, the whole post), that
     * layout its role (P3).
     */
    private void updateReads(int page) {
        FeedState state = feeds[page];
        ArrayList<FeedTelemetry.Entry> entries = new ArrayList<>();
        UniversalRecyclerView list = state.list;
        for (int i = 0; list != null && i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            // A row still fading in after a load (the cascade) is not in view yet.
            if (!(child instanceof FeedItemCell) || ((FeedItemCell) child).getMessage() == null || child.getAlpha() < .5f) continue;
            FeedItemCell cell = (FeedItemCell) child;
            MessageObject post = cell.getMessage();
            float top = list.getTranslationY() + child.getY();
            FeedTelemetry.Attribution rec = slate(state, post);
            FeedTelemetry.Entry entry = FeedTelemetry.inView(post.getDialogId(), postId(state, post), post.messageOwner.grouped_id, top, top + child.getHeight(),
                list.getPaddingTop(), list.getHeight() - Math.max(list.getPaddingBottom(), imeHeight), (rec != null ? rec : NO_SLATE).with(layout(page, cell)));
            if (entry != null) entries.add(entry);
        }
        reads[page].tracker.update(entries);
    }

    /**
     * The row's layout where its expand, its Show more and the mode take it (an animation belongs to the new one): a
     * change ends its read and starts the next at once (P1).
     */
    private String layout(int page, FeedItemCell cell) {
        MessageObject message = cell.getMessage();
        if (!isRowExpanded(page, message)) return "card";
        MorphValue more = showMore.get(postKey(page, message));
        return cell.canShowMore() && (more == null || more.target < 1f) ? "cut" : "whole";
    }

    // A read with no slate: no id, no rank, its layout as role (reads.md §5).
    private static final FeedTelemetry.Attribution NO_SLATE = new FeedTelemetry.Attribution(null, 0, null);

    /**
     * A post's slate in its list, the For you or search answer's id and the item's rank; null on Added and for an answer
     * with no id. An action's role is the place's: `preview` with a slate, none without (reads.md §5).
     */
    private static FeedTelemetry.Attribution slate(FeedState state, MessageObject message) {
        return state.recs.get(readKey(message.messageOwner));
    }

    /** A post's key in the feed: an album is one post, by its grouped id. */
    private static String readKey(TLRPC.Message message) {
        return MessageObject.getDialogId(message) + ":" + (message.grouped_id != 0 ? "g" + message.grouped_id : message.id);
    }

    /** An answer's item: a post the feed already lists keeps the answer it came with. */
    private static void attribute(FeedState state, List<TLRPC.Message> item, FeedTelemetry.Attribution attribution) {
        if (attribution.id == null) return; // an answer with no id is no slate
        for (TLRPC.Message m : item) if (m != null && m.peer_id != null && !state.recs.containsKey(readKey(m))) state.recs.put(readKey(m), attribution);
    }

    /** The id a row's post is reported under: an album's lowest part listed (`addMessage`). */
    private static int postId(FeedState state, MessageObject message) {
        Integer id = state.postIds.get(readKey(message.messageOwner));
        return id != null ? id : message.getId();
    }

    private FeedTelemetry.Event feedEvent(int page, MessageObject message, String action, String kind) {
        TLGen_Chat chat = getMessagesController().getChat(-message.getDialogId());
        return new FeedTelemetry.Event(message.getDialogId(), chat != null && !chat.min ? chat.access_hash : 0, postId(feeds[page], message), action, kind,
            surface(page), slate(feeds[page], message), FeedReports.now(currentAccount), Utilities.random.nextLong());
    }

    /** Added is not the feed (reads.md O3): the user's own channels. */
    private static String surface(int page) {
        return page == SEARCH ? "search" : page == ADDED ? "added" : "feed";
    }

    /** An action with no duration; the timed one still waiting ends first. */
    private void report(FeedTelemetry.Event event) {
        timed.end();
        FeedReports.event(currentAccount, event);
    }

    /** An action timed until the user is back (FeedTelemetry.Timed; leaving the tab ends it too). */
    private void beginTimed(FeedTelemetry.Event event, boolean media, String ivUrl) {
        timed.begin(event, media, PhotoViewer.hasInstance() && PhotoViewer.getInstance().isVisible());
        FeedReports.hold(currentAccount, event, ivUrl); // a kill sends it untimed
    }

    /** A row's height at a progress (-1: where it is now), unrounded; other rows their height. */
    private static float heightAt(View view, float progress) {
        if (view instanceof FeedItemCell) return ((FeedItemCell) view).getHeightAt(progress < 0 ? ((FeedItemCell) view).getProgress() : progress);
        if (view instanceof FeedAdCell) return ((FeedAdCell) view).getHeightAt(progress < 0 ? ((FeedAdCell) view).getProgress() : progress);
        return view.getHeight();
    }

    private boolean isMorphRunning() {
        if (mode.isRunning()) return true;
        for (MorphValue row : rowModes.values()) if (row.isRunning()) return true;
        for (MorphValue value : showMore.values()) if (value.isRunning()) return true;
        return false;
    }

    private static class Anchor {
        // [NEWS-MORPH] The anchored row's top to the sub-pixel this frame, and the centred rule's one-off nudge.
        float topF, corr;
        boolean hasTopF, corrSet;
        int position;
        // Centred rule.
        float centre, midOffset;
        // A swiped row's rule: its top, from its row's value when the swipe committed.
        MorphValue row;
        int top;
        float from;
        // [NEWS-PINCH] The pinched row's rule: the point of the row under the fingers (a share of its height) stays
        // under them while it morphs, kept within the uncovered area as the mode heads for Expanded (applyAnchor).
        boolean pinch;
        float focal, frac, fromValue, fromTop, fromBottom, visibleTop, visibleBottom;
    }

    /** A 0..1 value on the morph's spring; a new target turns it around where it is. */
    private final class MorphValue {
        // [NEWS-MORPH] The spring aims this share of the move past its target and stops the moment it crosses it: the
        // morph arrives with some speed instead of an exponential tail, where the last pixel (and the views' switch from
        // a scaled to an exact drawing) landed after a visible pause as a twitch of the whole row.
        private static final float ARRIVE_PAST = .004f;

        float value, target;
        private SpringAnimation spring;
        private boolean rising, arrived;
        // [NEWS-PINCH] held by the fingers: the value follows them, and the morph counts as running until it lands
        private boolean tracking;

        MorphValue(float value, float target) {
            this.value = value;
            this.target = target;
        }

        boolean isRunning() {
            return tracking || spring != null && spring.isRunning();
        }

        /** [NEWS-PINCH] Takes the value out of its spring and puts it where the fingers are; the target stays. */
        void track(float to) {
            tracking = true;
            if (spring != null && spring.isRunning()) spring.cancel(); // its end sees the value running: nothing lands
            if (value == to) return;
            value = to;
            onMorphFrame();
        }

        /** [NEWS-PINCH] Lets the fingers' value go to a target, at their speed (value per second). */
        void release(float to, float velocity) {
            if (!tracking) {
                animateTo(to);
                return;
            }
            tracking = false;
            if (value == to) {
                target = to;
                onMorphEnd();
                return;
            }
            animateTo(to);
            if (spring.isRunning()) spring.setStartVelocity(velocity);
        }

        void animateTo(float to) {
            tracking = false;
            target = to;
            if (spring == null) {
                spring = new SpringAnimation(new FloatValueHolder(value));
                spring.setSpring(new SpringForce(to).setStiffness(MORPH_STIFFNESS).setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY));
                spring.setMinimumVisibleChange(1f / 1000f);
                spring.addUpdateListener((animation, v, velocity) -> {
                    if (rising ? v >= target : v <= target) {
                        arrived = true;
                        spring.cancel();
                        return;
                    }
                    value = v;
                    onMorphFrame();
                });
                spring.addEndListener((animation, canceled, v, velocity) -> {
                    value = arrived ? target : v;
                    arrived = false;
                    onMorphEnd();
                });
            }
            if (!spring.isRunning()) {
                if (value == to) return;
                spring.setStartValue(value);
            }
            rising = to > value;
            spring.animateToFinalPosition(rising ? to + ARRIVE_PAST : to - ARRIVE_PAST);
        }

        void cancel() {
            if (spring != null) spring.cancel();
        }
    }

    /** A feed list whose rows morph between the modes and reveal Expand / Collapse by a swipe from their edge zone. */
    private static final boolean ROW_SWIPE_ENABLED = false;

    private class FeedList extends UniversalRecyclerView implements FeedItemCell.Host, FeedAdCell.Host {
        private final int page;
        private final int touchSlop;
        private FeedItemCell swipeCell;
        private float swipeDownX, swipeDownY, swipeOffset;
        private boolean swipeCandidate, swiping, swipeReached, swipeExpands;
        private ValueAnimator swipeReturn;
        private float drawnCollapse = -1;

        /**
         * [NEWS-FEED] The search pill follows the first row as drawn: removals, folds and morphs move it with no onScrolled.
         */
        @Override protected void dispatchDraw(Canvas canvas) {
            if (page != SEARCH && pager != null && page == pager.getCurrentPosition()) {
                final float collapse = searchFieldCollapse(page);
                if (collapse != drawnCollapse) {
                    drawnCollapse = collapse;
                    updateSearchField();
                }
            }
            super.dispatchDraw(canvas);
        }

        FeedList(Context context, int page, Utilities.Callback2<ArrayList<UItem>, UniversalAdapter> fillItems, Utilities.Callback5<UItem, View, Integer, Float, Float> onClick, Utilities.Callback5Return<UItem, View, Integer, Float, Float, Boolean> onLongClick) {
            super(context, currentAccount, classGuid, fillItems, onClick, onLongClick, resourceProvider);
            this.page = page;
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            setLayoutManager(layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false) {
                @Override public boolean canScrollVertically() {
                    return !isFullPageLoading(page) && super.canScrollVertically();
                }
            });
        }

        @Override public float getExpandProgress(MessageObject message) {
            return expandProgress(page, message);
        }

        // [NEWS-TRANSLATE] For you only
        @Override public int getTranslateState(MessageObject message) {
            return page == 0 ? translator.state(message.messageOwner) : NewsTranslator.STATE_NONE;
        }

        @Override public String getTranslateFrom(MessageObject message) {
            return page == 0 ? translator.sourceLanguage(message.messageOwner) : null;
        }

        @Override public void toggleTranslation(MessageObject message) {
            if (page == 0) translator.toggleOriginal(message.messageOwner);
        }

        @Override public float getShowMoreProgress(MessageObject message) {
            MorphValue value = showMore.get(postKey(page, message));
            return value != null ? value.value : 0f;
        }

        // [NEWS-LINKS] Links open and long-press as in a chat; an open goes through onLink first (its telemetry, a mention).
        private final NewsLinks links = new NewsLinks(NewsActivity.this, resourceProvider, this::onLink);

        @Override public void openLink(LinkSpanDrawable.LinksTextView body, MessageObject message, ArrayList<MessageObject> album, ClickableSpan span) {
            links.onClick(body, message, album, span);
        }

        @Override public void copyMono(MessageObject message, org.telegram.ui.Components.URLSpanMono span) {
            links.copyMono(message, span);
        }

        @Override public void onLinkLongPress(LinkSpanDrawable.LinksTextView body, MessageObject message, ArrayList<MessageObject> album, ClickableSpan span) {
            if (isRowMorphing(page, message)) return;
            links.onLongClick(body, message, album, span);
        }

        @Override public boolean onLink(MessageObject message, ClickableSpan span) {
            // App fix: a mention by name opens the profile as in a chat (the span would open a browser page with the user's
            // id); a user not loaded opens nothing, as in a chat.
            boolean mention = span instanceof URLSpanUserMention;
            TLGen_User user = mention ? getMessagesController().getUser(Utilities.parseLong(((URLSpanUserMention) span).getURL())) : null;
            if (mention && user == null) return true;
            // A formatted date opens its menu (NewsLinks), not a page.
            String url = mention ? "@" : span instanceof URLSpan && !(span instanceof FormattedDateSpan) ? ((URLSpan) span).getURL() : null;
            String kind = FeedTelemetry.linkKind(url, url != null && Browser.isInternalUrl(url, null));
            // A double tap is one event.
            boolean repeat = kind != null && timed.event != null && url.equals(timedLink) && SystemClock.uptimeMillis() - timed.start < 1000;
            if (kind != null && !repeat) {
                boolean iv = kind.equals("iv"); // Browser.openUrl tries it as Instant View, the link as it will see it
                beginTimed(feedEvent(page, message, iv ? "open_iv" : "open_link", iv ? null : kind), false,
                    iv ? Browser.withoutWebAuthTokens(Uri.parse(url)).toString() : null);
                timedLink = url;
            }
            if (!mention) return false;
            if (!repeat) getMessagesController().openChatOrProfileWith(user, null, NewsActivity.this, 0, false);
            return true;
        }

        // A row lifted into its menu leaves the screen but stays in the capture of the glass over the list
        // (the header's and the tab bar's pills), which would otherwise lose it and get it back in one frame.
        private boolean capturing;

        @Override protected void captureChild(Canvas canvas, View child, long drawingTime) {
            capturing = true;
            super.captureChild(canvas, child, drawingTime);
            capturing = false;
        }

        @Override public boolean drawChild(Canvas canvas, View child, long drawingTime) {
            if (!capturing && child instanceof FeedItemCell && ((FeedItemCell) child).isScrimHidden()) return false;
            if (!capturing && child instanceof FeedAdCell && ((FeedAdCell) child).isScrimHidden()) return false;
            return super.drawChild(canvas, child, drawingTime);
        }

        // The gallery scrolls sideways; touching it must not light the row up.
        @Override protected boolean canHighlightChildAt(View child, float x, float y) {
            return !(child instanceof FeedItemCell && ((FeedItemCell) child).isInGallery(x, y)) && super.canHighlightChildAt(child, x, y);
        }

        @Override public void onChildAttachedToWindow(View child) {
            super.onChildAttachedToWindow(child);
            // A cached row comes back without a rebind; it may have missed a morph or font size change meanwhile.
            if (child instanceof FeedItemCell) {
                ((FeedItemCell) child).checkFontSize();
                ((FeedItemCell) child).syncProgress();
            } else if (child instanceof FeedAdCell) ((FeedAdCell) child).syncProgress();
        }

        @Override public float getAdProgress() {
            return mode.value;
        }

        private boolean fractionsApplied;

        // A row leaving mid-morph comes back from the pool without its sub-pixel offset.
        @Override public void onChildDetachedFromWindow(View child) {
            super.onChildDetachedFromWindow(child);
            if (fractionsApplied) child.setTranslationY(0);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            applyFractions();
            // A pressed row that expands (Show more, Expand) grows under its selector: keep it the row's size.
            if (!selectorRect.isEmpty() && selectorView != null && selectorView.getParent() == this) {
                selectorRect.set(selectorView.getLeft(), selectorView.getTop(), selectorView.getRight(), selectorView.getBottom());
                if (selectorDrawable != null) selectorDrawable.setBounds(selectorRect);
            }
        }

        /**
         * [NEWS-MORPH] While rows morph, each row is laid out at whole pixels but drawn where its unrounded position is
         * (the anchored row's exact top, then the rows' unrounded heights up and down from it): the rows glide, and as
         * the morph ends every offset is already zero.
         */
        private void applyFractions() {
            boolean running = isMorphRunning();
            if (!running && !fractionsApplied) return;
            int count = getChildCount();
            if (count == 0) return;
            if (!running) {
                for (int i = 0; i < count; i++) getChildAt(i).setTranslationY(0);
                fractionsApplied = false;
                return;
            }
            Anchor anchor = anchors[page];
            View ref = anchor != null && anchor.hasTopF ? layoutManager.findViewByPosition(anchor.position) : null;
            float refTop;
            if (ref != null) {
                // Only the anchor's fraction: the layout may have clamped the row (no gap above the first one).
                refTop = ref.getTop() + (anchor.topF - Math.round(anchor.topF));
            } else {
                ref = getChildAt(0);
                refTop = ref.getTop();
            }
            int index = indexOfChild(ref);
            float y = refTop;
            for (int i = index; i < count; i++) {
                View child = getChildAt(i);
                child.setTranslationY(y - child.getTop());
                y += heightAt(child, -1);
            }
            y = refTop;
            for (int i = index - 1; i >= 0; i--) {
                View child = getChildAt(i);
                y -= heightAt(child, -1);
                child.setTranslationY(y - child.getTop());
            }
            fractionsApplied = true;
        }

        boolean isSwipeCandidate() {
            return swipeCandidate || swiping;
        }

        // MARK: [NEWS-PINCH] pinch out = Expanded, pinch in = Compact, and anywhere in between while the fingers hold it
        // The span's ratio that takes the mode all the way (a log scale: out and in are alike).
        private static final float PINCH_FULL = 2.2f;
        // Let go past this share of the way, the mode switches; else it returns. A flick switches it sooner, as a fling
        // scrolls: the fingers parting or closing at PINCH_FLING_DP per second, having moved PINCH_FLING_MIN_DP at least.
        private static final float PINCH_COMMIT = .35f;
        private static final int PINCH_FLING_DP = 300, PINCH_FLING_MIN_DP = 12;
        private boolean pinching, pinchCancelSent, pinchHeld;
        private float pinchFromSpan, pinchFromValue, pinchFocalShift, pinchStartSpan;
        private VelocityTracker pinchTracker;

        private float pinchSpan(MotionEvent e, int skip) {
            float x0 = 0, y0 = 0;
            int found = 0;
            for (int i = 0; i < e.getPointerCount() && found < 2; i++) {
                if (i == skip) continue;
                if (found == 0) {
                    x0 = e.getX(i);
                    y0 = e.getY(i);
                } else {
                    return (float) Math.hypot(e.getX(i) - x0, e.getY(i) - y0);
                }
                found++;
            }
            return 0f;
        }

        /** The fingers' centre (the first two, but `skip`), in the list. */
        private float pinchFocal(MotionEvent e, int skip) {
            float sum = 0;
            int found = 0;
            for (int i = 0; i < e.getPointerCount() && found < 2; i++) {
                if (i == skip) continue;
                sum += e.getY(i);
                found++;
            }
            return found > 0 ? sum / found : 0f;
        }

        /** The fingers hold the mode from here: where they are now counts as where the mode is. */
        private void holdPinch(MotionEvent e, int skip, boolean begin) {
            float focal = pinchFocal(e, skip);
            if (begin) {
                beginPinch(page, focal);
                pinchFocalShift = 0f;
                if (pinchTracker == null) pinchTracker = VelocityTracker.obtain();
                pinchTracker.clear();
                pinchTracker.addMovement(e);
                pinchStartSpan = pinchSpan(e, skip);
            } else {
                // another finger: the point the row keeps stays where it was
                Anchor anchor = anchors[page];
                pinchFocalShift = anchor != null && anchor.pinch ? anchor.focal - focal : 0f;
            }
            pinchHeld = true;
            pinchFromSpan = Math.max(dp(16), pinchSpan(e, skip));
            pinchFromValue = mode.value;
        }

        private void movePinch(MotionEvent e) {
            float span = pinchSpan(e, -1);
            if (span <= 0) return;
            float value = pinchFromValue + (float) (Math.log(span / pinchFromSpan) / Math.log(PINCH_FULL));
            value = Math.max(0f, Math.min(1f, value));
            pinchTo(page, value, pinchFocal(e, -1) + pinchFocalShift);
        }

        /**
         * How fast the two fingers part (positive) or close, in pixels per second: their velocities (VelocityTracker, as
         * a fling's) across the line between them.
         */
        private float pinchSpanVelocity(MotionEvent e) {
            if (pinchTracker == null || e.getPointerCount() < 2) return 0f;
            pinchTracker.computeCurrentVelocity(1000);
            int a = e.getPointerId(0), b = e.getPointerId(1);
            float dx = e.getX(1) - e.getX(0), dy = e.getY(1) - e.getY(0), length = (float) Math.hypot(dx, dy);
            if (length <= 0) return 0f;
            float vx = pinchTracker.getXVelocity(b) - pinchTracker.getXVelocity(a), vy = pinchTracker.getYVelocity(b) - pinchTracker.getYVelocity(a);
            return (vx * dx + vy * dy) / length;
        }

        /** The fingers let go: the mode lands at the end they took it toward (or flicked it to), or goes back. */
        private void letGoPinch(MotionEvent e) {
            if (!pinchHeld) return;
            pinchHeld = false;
            float spanVelocity = pinchSpanVelocity(e), span = Math.max(dp(16), pinchSpan(e, -1));
            // the mode's own speed, for the spring: d(log span) / dt over the full ratio's log
            float velocity = (float) (spanVelocity / span / Math.log(PINCH_FULL));
            float from = mode.target, toward = from > .5f ? -1f : 1f;
            float travelled = (mode.value - from) * toward;
            float flick = spanVelocity * toward, moved = (span - pinchStartSpan) * toward;
            boolean commit;
            if (flick >= dp(PINCH_FLING_DP)) commit = moved >= dp(PINCH_FLING_MIN_DP) || travelled >= PINCH_COMMIT;
            else if (flick <= -dp(PINCH_FLING_DP)) commit = false;
            else commit = travelled >= PINCH_COMMIT;
            endPinch(page, commit ? from < .5f : from > .5f, velocity);
        }

        /** @return true while the gesture is a pinch: no scroll, no click, the pagers keep still. */
        private boolean handlePinch(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                pinching = pinchCancelSent = pinchHeld = false;
                return false;
            }
            if (action == MotionEvent.ACTION_POINTER_DOWN && !pinching && e.getPointerCount() == 2 && !swiping && !isFullPageLoading(page)) {
                if (pinchSpan(e, -1) < dp(16)) return false;
                pinching = true;
                swipeCandidate = false;
                stopScroll();
                cancelClickRunnables(true);
                getParent().requestDisallowInterceptTouchEvent(true);
                holdPinch(e, -1, true);
                return true;
            }
            if (!pinching) return false;
            if (pinchTracker != null) pinchTracker.addMovement(e);
            if (action == MotionEvent.ACTION_POINTER_DOWN) {
                // a finger back after letting go holds the mode again; a third one changes the span it counts from
                if (e.getPointerCount() == 2 && !pinchHeld) holdPinch(e, -1, true);
                else if (pinchHeld) holdPinch(e, -1, false);
            } else if (action == MotionEvent.ACTION_MOVE && e.getPointerCount() >= 2) {
                if (pinchHeld) movePinch(e);
            } else if (action == MotionEvent.ACTION_POINTER_UP) {
                if (e.getPointerCount() == 2) letGoPinch(e);
                else if (pinchHeld) holdPinch(e, e.getActionIndex(), false);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                letGoPinch(e);
                pinching = false;
                if (pinchTracker != null) {
                    pinchTracker.recycle();
                    pinchTracker = null;
                }
            }
            // with one finger left the gesture stays the pinch's
            return true;
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (handlePinch(e)) return true;
            if (handleSwipe(e)) return true;
            return super.onInterceptTouchEvent(e);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (handlePinch(e)) {
                if (!pinchCancelSent) {
                    // the list saw the gesture begin: let it forget it
                    pinchCancelSent = true;
                    MotionEvent cancel = MotionEvent.obtain(e);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.onTouchEvent(cancel);
                    cancel.recycle();
                }
                return true;
            }
            if (swiping) {
                handleSwipe(e);
                return true;
            }
            if (e.getActionMasked() != MotionEvent.ACTION_DOWN && handleSwipe(e)) {
                // The list saw the gesture begin; let it forget it.
                MotionEvent cancel = MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.onTouchEvent(cancel);
                cancel.recycle();
                return true;
            }
            return super.onTouchEvent(e);
        }

        /** @return true once the gesture is the row's swipe. */
        private boolean handleSwipe(MotionEvent e) {
            int action = e.getActionMasked();
            float direction = LocaleController.isRTL ? -1 : 1;
            if (action == MotionEvent.ACTION_DOWN) {
                swipeCandidate = swiping = false;
                // Only from the edge zone, as in the chat list: a swipe from the middle pages.
                float zone = getWidth() * .35f;
                boolean inZone = LocaleController.isRTL ? e.getX() > getWidth() - zone : e.getX() < zone;
                View child = findChildViewUnder(e.getX(), e.getY());
                // [NEWS-FIRST] No per-row expand swipe: horizontal swipes belong to the main tabs (News / Chats / Settings).
                if (ROW_SWIPE_ENABLED && inZone && child instanceof FeedItemCell && getScrollState() == SCROLL_STATE_IDLE && (swipeReturn == null || !swipeReturn.isRunning())) {
                    FeedItemCell cell = (FeedItemCell) child;
                    if (cell.getMessage() != null && !isRowMorphing(page, cell.getMessage())) {
                        swipeCell = cell;
                        swipeCandidate = true;
                        swipeDownX = e.getX();
                        swipeDownY = e.getY();
                    }
                }
                return false;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                float dx = (e.getX() - swipeDownX) * direction, dy = e.getY() - swipeDownY;
                if (swiping) {
                    setSwipeOffset(dx);
                    return true;
                }
                if (!swipeCandidate) return false;
                if (dx < -touchSlop || Math.abs(dy) > touchSlop && Math.abs(dy) >= Math.abs(dx)) {
                    swipeCandidate = false;
                    return false;
                }
                if (dx > touchSlop && dx > Math.abs(dy) * 1.5f) {
                    swipeCandidate = false;
                    swiping = true;
                    swipeReached = false;
                    swipeExpands = !isRowExpanded(page, swipeCell.getMessage());
                    // The content starts moving from under the finger, not a slop away from it.
                    swipeDownX = e.getX() - touchSlop * direction;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    cancelClickRunnables(true);
                    setSwipeOffset(touchSlop);
                    return true;
                }
                return false;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                swipeCandidate = false;
                if (!swiping) return false;
                swiping = false;
                finishSwipe(action == MotionEvent.ACTION_UP && swipeReached);
                return true;
            }
            return false;
        }

        private void setSwipeOffset(float dx) {
            float threshold = dp(FeedItemCell.SWIPE_THRESHOLD);
            float offset = Math.max(0, dx);
            if (offset > threshold) offset = threshold + (offset - threshold) * .3f;
            swipeOffset = offset;
            boolean reached = offset >= threshold;
            if (reached != swipeReached) {
                swipeReached = reached;
                if (reached) haptic();
            }
            swipeCell.setSwipe(offset, swipeExpands);
        }

        /** The content springs back while a committed row morphs, landing together. */
        private void finishSwipe(boolean commit) {
            FeedItemCell cell = swipeCell;
            MessageObject message = cell.getMessage();
            boolean expands = swipeExpands;
            if (commit) toggleRow(page, cell);
            if (swipeReturn != null) swipeReturn.cancel();
            swipeReturn = ValueAnimator.ofFloat(swipeOffset, 0f);
            swipeReturn.addUpdateListener(a -> {
                // A row rebound to another post meanwhile drew its own state already.
                if (cell.getMessage() == message) cell.setSwipe((float) a.getAnimatedValue(), expands);
            });
            swipeReturn.setDuration(commit ? 315 : 300);
            swipeReturn.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            swipeReturn.start();
        }
    }

    /** The chat list's search field (FragmentSearchField at rest: 48dp, 4dp inset, r20 grey pill); a tap opens search. */
    private FragmentSearchField createSearchField(Context context) {
        FragmentSearchField field = new FragmentSearchField(context, resourceProvider) {
            @Override public boolean dispatchTouchEvent(MotionEvent ev) {
                if (ev.getAction() == MotionEvent.ACTION_DOWN && getAlpha() < 0.25f) return false;
                return super.dispatchTouchEvent(ev);
            }
        };
        field.setPadding(dp(4), dp(4), dp(4), dp(4));
        field.setPivotX(0);
        field.setPivotY(0);
        field.editText.setHint(getString(R.string.Search));
        field.editText.setContentDescription(getString(R.string.Search));
        // As on the chat list, the pill is the field: focusing it opens search, typing searches.
        field.setupBlurredBackground(getBaseSimpleGlass().factory.create(field).setColorProvider(headerGlassColors(false)));
        field.setBlurredBackgroundVisibility(0f);
        field.editText.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) openSearch();
        });
        field.setCloseButtonOnClickListener(this::closeSearch);
        // Leaving search, the X is gone within ~80 ms instead of the chat list's 380 ms fade.
        field.setCloseButtonHideDuration(80);
        field.editText.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                if (searching) search(s.toString().trim());
            }
        });
        return field;
    }

    /** The raised pill's top: centred in the header row, where the chat list's search field goes. */
    private int getSearchFieldOpenTop() {
        int row = simpleActionBar != null && simpleActionBar.getOccupyStatusBar() ? AndroidUtilities.statusBarHeight : 0;
        return row + (ActionBar.getCurrentActionBarHeight() - dp(DialogsActivity.SEARCH_FIELD_HEIGHT)) / 2;
    }

    /** As far under the header's buttons as the chat list's pill is under its header row. */
    private int getSearchFieldTop() {
        return getHeaderHeight() - dp(9);
    }

    /** Distance the page's list has scrolled from its top, up to the pill's height. */
    private float searchFieldCollapse(int page) {
        int max = dp(DialogsActivity.SEARCH_FIELD_HEIGHT);
        if (page < 0 || page >= SEARCH) return 0;
        UniversalRecyclerView list = feeds[page].list;
        if (list == null || list.getChildCount() == 0) return 0;
        if (list.layoutManager.findFirstVisibleItemPosition() > 0) return max;
        View first = list.layoutManager.findViewByPosition(0);
        if (first == null) return max;
        // During RecyclerAnimationScrollHelper's slide-to-top, row 0 is already laid out at paddingTop while
        // translationY slides it down from above; follow its drawn Y so the search bar only reveals as row 0 arrives.
        if (list.fastScrollAnimationRunning && first.getTranslationY() == 0f) return max;
        return Math.max(0, Math.min(max, list.getPaddingTop() - first.getY()));
    }

    /** As in the chat list: the pill rides up with the feed and fades as it passes under the header. */
    /**
     * [NEWS-HEADER] The top-panel glass with a denser white in Day (85% / 90% instead of 76% / 85%), so pictures under the header tint it less.
     */
    private org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider headerGlassColors(boolean tabs) {
        return new org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProviderBuilder(resourceProvider)
            .setBackgroundColor((r, isDark) -> {
                final boolean liquid = org.telegram.messenger.LiteMode.isEnabled(org.telegram.messenger.LiteMode.FLAG_LIQUID_GLASS);
                final float alpha = isDark ? (liquid ? .85f : .76f) : (liquid ? .90f : .85f);
                final int colorBg = Theme.getColor(Theme.key_windowBackgroundWhite, r);
                final int colorTarget = Theme.getColor(Theme.key_glass_targetMainTopPanel, r);
                return BlurredBackgroundProviderImpl.solveSrcColor(colorBg, colorTarget, alpha);
            })
            .setStrokeColorTop(0x11000000, 0x06FFFFFF)
            .setStrokeColorBottom(0x20000000, 0x11FFFFFF)
            .setShadowColor(0x20000000, 0x04FFFFFF)
            .setShadowLayer(AndroidUtilities.dpf2(tabs ? 1.75f : 2.667f), 0, AndroidUtilities.dpf2(tabs ? .6f : .85f))
            .setStrokeWidth(AndroidUtilities.dpf2(.4f), AndroidUtilities.dpf2(.4f))
            .build();
    }

    private void updateSearchField() {
        if (searchField == null || pager == null) return;
        int current = pager.getCurrentPosition();
        float position = pager.getPositionAnimated();
        float offset = Math.abs(position - current);
        int next = position > current ? current + 1 : current - 1;
        float collapse = AndroidUtilities.lerp(searchFieldCollapse(current), searchFieldCollapse(next), offset);
        float height = dp(DialogsActivity.SEARCH_FIELD_HEIGHT);
        float top = getSearchFieldTop() - collapse;
        // Searching, the pill rises into the header row as the tabs and the menu fade, as on the chat list.
        float rowTop = getSearchFieldOpenTop();
        searchField.setTranslationY(AndroidUtilities.lerp(top, rowTop, searchFieldOpen));
        // The feed rises with it by the same amount on the same clock, so the gap under the pill never changes;
        // its scroll is untouched. Search results start the same distance under the raised pill.
        pager.setTranslationY((rowTop - top) * searchFieldOpen);
        float alpha = AndroidUtilities.lerp(1f - collapse / height, 1f, searchFieldOpen);
        searchField.setAlpha(alpha);
        searchField.setVisibility(alpha > 0 ? View.VISIBLE : View.INVISIBLE);
        searchField.setBlurredBackgroundVisibility(searchFieldOpen);
        // In the header row it sits above the header, so its X and its text take the touches there.
        searchField.setTranslationZ(searchFieldOpen > 0 ? dp(1) : 0);
        float header = 1f - searchFieldOpen;
        if (tabs != null) {
            // Alpha only: a scale's sub-pixel tail made the labels step a pixel as they settled. Taps are off while
            // searching (canPerformActions), so the pill needs no visibility change either.
            tabs.setAlpha(header);
        }
        if (headerMenu != null) {
            headerMenu.setAlpha(header);
            headerMenu.setVisibility(header > 0 ? View.VISIBLE : View.INVISIBLE);
            if (simpleActionBar != null) {
                simpleActionBar.setMenuPillAlpha(header);
            }
        }
        // The left corner island (the gear, or the ads' palette) fades with the menu: the raised field covers it.
        View back = simpleActionBar.getBackButton();
        if (back != null) {
            back.setAlpha(header);
            back.setVisibility(header > 0 ? View.VISIBLE : View.INVISIBLE);
            simpleActionBar.invalidate(); // its glass is drawn by the action bar from the button's alpha
        }
        updateNewPostsPillPosition(0);
        updateNewPostsPillPosition(1);
    }

    private void animateSearchField(boolean open) {
        if (searchFieldAnimator != null) searchFieldAnimator.cancel();
        searchFieldAnimator = ValueAnimator.ofFloat(searchFieldOpen, open ? 1f : 0f);
        searchFieldAnimator.addUpdateListener(a -> {
            searchFieldOpen = (float) a.getAnimatedValue();
            updateSearchField();
        });
        searchFieldAnimator.setDuration(350); // the chat list's search transition (EASE_OUT_QUINT, 350 ms)
        searchFieldAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        searchFieldAnimator.start();
    }

    /**
     * For you / Added as the chat list's folder tabs: the same FilterTabsView in the same glass pill (radius 18,
     * 6.666dp inset, 7dp vertical padding), hugging its two tabs. Its indicator follows the pager while swiping.
     */
    private FilterTabsView createTabs(Context context) {
        FilterTabsView view = new FilterTabsView(context, resourceProvider) {
            @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int width = 2 * dp(23.5f - 12) + getPaddingLeft() + getPaddingRight(), tabs = 0;
                for (int i = 0; i < getTabsCount(); i++) tabs += getTab(i).getWidth(false) + dp(24);
                // each tab 25% wider than its text + padding (designer 11-20)
                final int extra = getTabsCount() > 0 ? Math.round(tabs * .25f / getTabsCount()) : 0;
                setExtraTabWidth(extra);
                width += tabs + extra * getTabsCount();
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightMeasureSpec);
            }
            @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
                getParent().requestDisallowInterceptTouchEvent(true);
                return super.onInterceptTouchEvent(ev);
            }
        };
        view.setBlurredBackground(getBaseSimpleGlass().factory.create(view)
            .setColorProvider(headerGlassColors(true))
            .setRadius(dp(18))
            .setPadding(dp(6.666f)));
        view.setPadding(0, dp(7), 0, dp(7));
        view.setDelegate(new FilterTabsView.FilterTabsViewDelegate() {
            @Override public void onPageSelected(FilterTabsView.Tab tab, boolean forward) {
                if (pager != null) pager.scrollToPosition(tab.id);
            }
            @Override public void onPageScrolled(float progress) {}
            @Override public void onSamePageSelected() {
                onParentScrollToTop();
            }
            @Override public int getTabCounter(int tabId) {
                return 0;
            }
            @Override public boolean didSelectTab(FilterTabsView.TabView tabView, boolean selected) {
                return false;
            }
            @Override public boolean isTabMenuVisible() {
                return false;
            }
            @Override public void onDeletePressed(int id) {}
            @Override public void onPageReorder(int fromId, int toId) {}
            @Override public boolean canPerformActions() {
                return !searching;
            }
        });
        view.addTab(0, 0, getString(R.string.NewsForYou), false, false, false);
        view.addTab(1, 1, getString(R.string.Added), false, false, false);
        view.finishAddingTabs(false);
        view.selectTabWithId(0, 1f);
        return view;
    }

    private static boolean hasPostRows(ArrayList<UItem> items) {
        for (UItem item : items) if (item.object instanceof MessageObject) return true;
        return false;
    }

    private boolean hasMessageItems(FeedState state) {
        for (Object item : state.items) {
            if (item instanceof MessageObject) return true;
        }
        return false;
    }

    private ArrayList<TLRPC.Message> collectCacheMessages(FeedState state) {
        ArrayList<TLRPC.Message> out = new ArrayList<>();
        int posts = 0;
        for (Object item : state.items) {
            if (!(item instanceof MessageObject)) continue;
            if (++posts > FEED_CACHE_LIMIT) break;
            MessageObject main = (MessageObject) item;
            ArrayList<MessageObject> album = state.albums.get(main);
            if (album != null && !album.isEmpty()) {
                for (MessageObject part : album) {
                    if (part != null && part.messageOwner != null) out.add(part.messageOwner);
                }
            } else if (main.messageOwner != null) {
                out.add(main.messageOwner);
            }
        }
        return out;
    }

    private void trimFeedToCacheLimit(FeedState state) {
        int posts = 0;
        for (int i = 0; i < state.items.size(); i++) {
            Object item = state.items.get(i);
            if (!(item instanceof MessageObject)) continue;
            if (++posts <= FEED_CACHE_LIMIT) continue;
            removePost(state, i--);
        }
    }

    /** Takes a post out of the feed, which may list it again later; its readKey. */
    private static String removePost(FeedState state, int index) {
        MessageObject removed = (MessageObject) state.items.remove(index);
        ArrayList<MessageObject> album = state.albums.remove(removed);
        if (album != null) {
            for (MessageObject part : album) {
                if (part != null && part.messageOwner != null) {
                    state.messageKeys.remove(MessageObject.getDialogId(part.messageOwner) + ":" + part.messageOwner.id);
                }
            }
        } else {
            state.messageKeys.remove(MessageObject.getDialogId(removed.messageOwner) + ":" + removed.messageOwner.id);
        }
        String key = readKey(removed.messageOwner);
        state.recs.remove(key);
        state.postIds.remove(key);
        return key;
    }

    private void saveFeedCache(int page) {
        if (page != 0 && page != 1) return;
        FeedState state = feeds[page];
        getMessagesStorage().putNewsFeedCache(page, collectCacheMessages(state), state.offset, state.readPosition);
    }

    private void loadFeedCache(int page) {
        if (page != 0 && page != 1) return;
        FeedState state = feeds[page];
        if (state.cacheLoading || state.cacheLoaded || destroyed) return;
        state.cacheLoading = true;
        getMessagesStorage().getNewsFeedCache(page, cache -> {
            if (destroyed) return;
            state.cacheLoading = false;
            state.cacheLoaded = true;
            if (cache != null) {
                if (!cache.users.isEmpty()) getMessagesController().putUsers(cache.users, true);
                if (!cache.chats.isEmpty()) getMessagesController().putChats(cache.chats, true);
                if (page == 0 && forYouViewedAt == 0) forYouViewedAt = cache.updatedAt;
                // [NEWS-OPEN] For you left too long ago: its cache isn't shown, a new feed loads
                final boolean startOver = page == 0 && !cache.messages.isEmpty() && forYouAway() >= FOR_YOU_START_OVER_MS;
                if (startOver && !state.loaded) state.askNew = true;
                if (state.items.isEmpty() && !cache.messages.isEmpty() && !startOver) {
                    for (TLRPC.Message message : cache.messages) {
                        addMessage(state, message);
                    }
                    state.offset = cache.offset;
                    state.readPosition = cache.readPosition;
                    state.loaded = true;
                    // Cached feed opens still without skeleton or cascade animation, matching iOS.
                    if (state.list != null) {
                        state.list.adapter.update(false);
                        if (page == 0) restoreForYouPlace();
                        state.list.post(() -> {
                            prefetch(page);
                            placeAds(page);
                            updateSearchField();
                            updateNewPostsPill(page, false);
                        });
                    }
                    maybeRefreshOnOpen(page);
                    return;
                }
            }
            if (!state.loaded) {
                loadFeed(page, false);
            } else if (state.wantsOpenRefresh) {
                maybeRefreshOnOpen(page);
            }
        });
    }

    /**
     * The tab was opened. For you follows the time since it was last on screen (openForYou); Added asks for its newest
     * posts and puts them above the listed ones, which stay in place under the New posts pill (AddedFeedContext.revalidate on iOS).
     */
    private void maybeRefreshOnOpen(int page) {
        if (destroyed || page != 0 && page != 1) return;
        if (page == 0) {
            openForYou();
            return;
        }
        FeedState state = feeds[1];
        if (!state.cacheLoaded) {
            state.wantsOpenRefresh = true;
            return;
        }
        state.wantsOpenRefresh = false;
        if (!hasMessageItems(state) || state.loading || state.openRefreshInFlight) return;
        loadAddedOpenRefresh();
    }

    // MARK: [NEWS-OPEN] For you by the time since it was last on screen

    /**
     * For you was opened: soon after it was left it stands where it was; later the New posts pill is over it at once,
     * nothing asked for until its tap; after FOR_YOU_START_OVER_MS its old posts go and a new feed loads.
     */
    private void openForYou() {
        FeedState state = feeds[0];
        // Not loaded yet (loadFeedCache looks at the time itself), or a new feed is on its way.
        if (!state.cacheLoaded || state.refreshing || !hasMessageItems(state)) return;
        long away = forYouAway();
        if (away < FOR_YOU_NEW_POSTS_MS) return;
        if (away < FOR_YOU_START_OVER_MS) {
            state.hasNewer = true;
            updateNewPostsPill(0, true);
            return;
        }
        clearFeed(0);
        state.loaded = false;
        state.error = false;
        state.hasNewer = false;
        state.askNew = true;
        state.stale = state.loading;
        anchors[0] = null;
        if (state.list != null) {
            state.list.stopScroll();
            state.list.adapter.update(false);
            state.list.scrollToPosition(0);
        }
        updateSearchField();
        updateNewPostsPill(0, false);
        updateInterestsButton(true);
        cancelStalePrefetches(0);
        requestAds(0);
        loadFeed(0, false);
    }

    private long forYouAway() {
        return Math.max(0, System.currentTimeMillis() - forYouViewedAt);
    }

    /** On the telemetry tick: For you is on screen (`on`) or not. */
    private void trackForYouOnView(boolean on) {
        if (on) {
            if (!forYouOnView) {
                forYouOnView = true;
                openForYou();
            }
            if (hasMessageItems(feeds[0])) forYouViewedAt = System.currentTimeMillis();
        } else if (forYouOnView) {
            forYouOnView = false;
            saveForYouPlace();
        }
    }

    /** When For you was last on screen and the post at its top, for the next launch. */
    private void saveForYouPlace() {
        if (forYouViewedAt == 0) return;
        String key = null;
        int offset = 0;
        UniversalRecyclerView list = feeds[0].list;
        if (list != null && list.canScrollVertically(-1)) {
            int first = Integer.MAX_VALUE;
            for (int i = 0; i < list.getChildCount(); i++) {
                View child = list.getChildAt(i);
                if (!(child instanceof FeedItemCell) || ((FeedItemCell) child).getMessage() == null) continue;
                int position = list.getChildAdapterPosition(child);
                if (position < 0 || position >= first || child.getBottom() <= list.getPaddingTop()) continue;
                first = position;
                key = readKey(((FeedItemCell) child).getMessage().messageOwner);
                offset = child.getTop() - list.getPaddingTop();
            }
        }
        MessagesController.getMainSettings(currentAccount).edit()
            .putLong(FOR_YOU_VIEWED_KEY, forYouViewedAt)
            .putString(FOR_YOU_POST_KEY, key)
            .putInt(FOR_YOU_OFFSET_KEY, offset)
            .apply();
    }

    /** The cached feed after a launch opens at the post it was left on. */
    private void restoreForYouPlace() {
        UniversalRecyclerView list = feeds[0].list;
        String key = MessagesController.getMainSettings(currentAccount).getString(FOR_YOU_POST_KEY, null);
        if (list == null || key == null) return;
        for (int i = 0; i < list.adapter.getItemCount(); i++) {
            UItem item = list.adapter.getItem(i);
            if (item == null || !(item.object instanceof MessageObject) || !key.equals(readKey(((MessageObject) item.object).messageOwner))) continue;
            list.layoutManager.scrollToPositionWithOffset(i, MessagesController.getMainSettings(currentAccount).getInt(FOR_YOU_OFFSET_KEY, 0));
            return;
        }
    }

    // MARK: [NEWS-UNSEEN] For you's loaded posts that no one has seen

    /** For you's posts laid out in its list are seen: Not interested leaves them. */
    private void noteSeen() {
        FeedState state = feeds[0];
        for (int i = 0; state.list != null && i < state.list.getChildCount(); i++) {
            View child = state.list.getChildAt(i);
            if (child instanceof FeedItemCell && ((FeedItemCell) child).getMessage() != null) state.seen.add(readKey(((FeedItemCell) child).getMessage().messageOwner));
        }
    }

    /**
     * The server has taken a Not interested: the posts loaded below the last seen one were picked without it, so they go
     * and the feed goes on with new ones. An answer still on its way was picked without it too and is asked for again.
     */
    private void dropUnseenTail() {
        FeedState state = feeds[0];
        if (destroyed || !state.cacheLoaded) return;
        if (state.loading && state.refreshing) {
            state.askNew = true;
            state.refreshPending = true;
            return;
        }
        if (!state.loaded) {
            state.stale = state.loading;
            return;
        }
        noteSeen();
        int last = state.items.size() - 1;
        while (last >= 0 && !(state.items.get(last) instanceof MessageObject && state.seen.contains(readKey(((MessageObject) state.items.get(last)).messageOwner)))) last--;
        HashSet<String> dropped = new HashSet<>();
        for (int i = state.items.size() - 1; i > last; i--) {
            if (state.items.get(i) instanceof MessageObject) dropped.add(removePost(state, i));
            else state.items.remove(i);
        }
        NewsAds.Queue queue = adQueue(0);
        if (queue != null) queue.unplace(dropped);
        state.endReached = false;
        state.error = false;
        state.askNew = false;
        cancelStalePrefetches(0);
        updateInterestsButton(true);
        saveFeedCache(0);
        if (state.loading) {
            state.stale = true;
            update(state);
        } else {
            loadFeed(0, false);
        }
    }

    private void loadAddedOpenRefresh() {
        FeedState state = feeds[1];
        state.openRefreshInFlight = true;
        TLMethod_feed_getFeed request = new TLMethod_feed_getFeed();
        request.limit = PAGE_SIZE;
        request.offset_position = null;
        int requestId = getConnectionsManager().sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (destroyed) return;
            if (response instanceof TLGen_feed_FeedMessages) NewsSettings.apply(currentAccount, NewsSettings.settingsOf((TLGen_feed_FeedMessages) response));
            state.openRefreshInFlight = false;
            if (state.loading && state.refreshing) return;

            boolean hadItems = hasMessageItems(state);
            int anchorPos = -1, anchorTop = 0;
            if (hadItems && state.list != null) {
                if (state.list.getChildCount() > 0) {
                    anchorPos = state.list.layoutManager.findFirstVisibleItemPosition();
                    View firstChild = anchorPos >= 0 ? state.list.layoutManager.findViewByPosition(anchorPos) : null;
                    anchorTop = firstChild != null ? firstChild.getTop() - state.list.getPaddingTop() : 0;
                } else {
                    anchorPos = 0;
                    anchorTop = 0;
                }
            }

            if (response instanceof TLGen_feed_FeedMessages_feedMessages) {
                TLGen_feed_FeedMessages_feedMessages feed = (TLGen_feed_FeedMessages_feedMessages) response;
                cachePeers(feed.users, feed.chats);
                if (feed.read_max_position != null && isNewer(feed.read_max_position, state.readPosition)) {
                    state.readPosition = feed.read_max_position;
                }
                boolean hasOverlap = false;
                for (TLRPC.Message message : feed.messages) {
                    if (message != null && message.peer_id != null && state.messageKeys.contains(MessageObject.getDialogId(message) + ":" + message.id)) {
                        hasOverlap = true;
                        break;
                    }
                }
                if (hadItems && !hasOverlap && feed.messages.size() >= PAGE_SIZE) {
                    // Gap of newer posts above our cached window, matching iOS AddedFeedContext.State.hasNewer.
                    state.hasNewer = true;
                    updateNewPostsPill(1, true);
                } else {
                    int insertIndex = 0;
                    ArrayList<String> newKeys = new ArrayList<>();
                    for (TLRPC.Message message : feed.messages) {
                        int before = state.items.size();
                        if (addMessage(state, message, insertIndex)) {
                            if (state.items.size() > before) insertIndex++;
                            newKeys.add(readKey(message));
                        }
                    }
                    if (insertIndex > 0) {
                        if (hadItems && state.readPosition == null) {
                            state.unseenNewPosts.addAll(newKeys);
                        }
                        trimFeedToCacheLimit(state);
                        saveFeedCache(1);
                        if (state.list != null) {
                            state.list.adapter.update(false);
                            if (hadItems && anchorPos >= 0) {
                                state.list.layoutManager.scrollToPositionWithOffset(anchorPos + insertIndex, anchorTop);
                            }
                            state.list.post(() -> {
                                updateSearchField();
                                trackNewPostsSeen(1);
                                updateNewPostsPill(1, true);
                                prefetch(1);
                                placeAds(1);
                            });
                        }
                    } else {
                        updateNewPostsPill(1, true);
                    }
                }
            }
        }));
        getConnectionsManager().bindRequestToGuid(requestId, classGuid);
    }

    private GlassSourceColor whiteIslandSource;
    private BlurredBackgroundDrawableViewFactory whiteIslandFactory;

    /** The Save Interests island's white glass (also the New posts button's): one source for both. */
    private BlurredBackgroundDrawableViewFactory whiteIslandFactory() {
        if (whiteIslandFactory == null) {
            GlassSourceColor source = whiteIslandSource = saveInterestsBlurSource = new GlassSourceColor();
            source.setColor(getThemedColor(Theme.key_windowBackgroundWhite));
            whiteIslandFactory = new BlurredBackgroundDrawableViewFactory(source);
        }
        return whiteIslandFactory;
    }

    /** [NEWS-NEW-POSTS] the island's filled accent pill */
    private android.graphics.drawable.Drawable newPostsPillBackground() {
        return Theme.createSimpleSelectorRoundRectDrawable(dp(19), getThemedColor(Theme.key_featuredStickers_addButton),
            Theme.multAlpha(getThemedColor(Theme.key_featuredStickers_buttonText), .18f));
    }

    private void createNewPostsPill(Context context, int page) {
        FeedState state = feeds[page];
        FrameLayout container = new FrameLayout(context);
        container.setClipChildren(false);
        container.setClipToPadding(false);

        // [NEWS-NEW-POSTS] a white glass island around the accent pill with a white label
        ProfileActivity.Button2 pill = new NewPostsPill(context);
        BlurredBackgroundDrawable background = whiteIslandFactory().create(pill,
                new BlurredBackgroundColorProviderThemed(resourceProvider, Theme.key_windowBackgroundWhite));
        background.setPadding(dp(8));
        background.setRadius(dp(22));
        pill.setBackground(background);
        pill.setPadding(dp(11), dp(11), dp(11), dp(11));
        ScaleStateListAnimator.apply(pill, .02f, 1.2f);

        int labelColor = getThemedColor(Theme.key_featuredStickers_buttonText);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(dp(14), 0, dp(16), 0);
        content.setDuplicateParentStateEnabled(true);
        content.setBackground(newPostsPillBackground());

        ImageView arrow = new ImageView(context);
        arrow.setImageResource(R.drawable.news_arrow_up);
        arrow.setColorFilter(new PorterDuffColorFilter(labelColor, PorterDuff.Mode.SRC_IN));
        content.addView(arrow, LayoutHelper.createLinear(16, 16, Gravity.CENTER_VERTICAL));

        TextView text = new TextView(context);
        text.setTextSize(14);
        text.setTypeface(AndroidUtilities.bold());
        text.setSingleLine(true);
        text.setTextColor(labelColor);
        text.setText(getString(R.string.NewsNewPosts));
        content.addView(text, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 5, 0, 0, 0));

        pill.addView(content, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));
        pill.setOnClickListener(v -> onNewPostsPillClick(page));
        // Hidden as INVISIBLE, not GONE: it stays measured. Shown from GONE mid-layout (the list's onScrolled), its
        // WRAP_CONTENT container kept a 0 width, and taps on the drawn pill went to the post under it.
        pill.setVisibility(View.INVISIBLE);
        pill.setAlpha(0f);

        container.addView(pill, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));
        state.newPostsPillContainer = container;
        state.newPostsPill = pill;
        state.newPostsContent = content;
        state.newPostsArrow = arrow;
        state.newPostsText = text;
        state.newPostsPillVisible = false;
    }

    /** [NEWS-NEW-POSTS] Its glass island is over the feed as the header's and the tab bar's pills: a lifted post passes under it. */
    private static class NewPostsPill extends ProfileActivity.Button2 implements ItemOptions.ScrimOccluder {
        private final Path occlusion = new Path();
        private final android.graphics.Matrix occlusionMatrix = new android.graphics.Matrix();

        NewPostsPill(Context context) {
            super(context);
        }

        @Override
        public void getScrimOcclusions(Utilities.Callback<Path> shapes) {
            if (getAlpha() <= 0 || !(getBackground() instanceof BlurredBackgroundDrawable)) return;
            // placed by its (transformed) top-left: its appearing scale applies about it
            occlusionMatrix.setScale(getScaleX(), getScaleY());
            ((BlurredBackgroundDrawable) getBackground()).getPath().transform(occlusionMatrix, occlusion);
            shapes.run(occlusion);
        }
    }

    private float getNewPostsPillTop(int page) {
        float collapse = searchFieldCollapse(page);
        float searchBottom = getSearchFieldTop() + dp(DialogsActivity.SEARCH_FIELD_HEIGHT) - dp(4) - collapse;
        return Math.max(getHeaderHeight(), searchBottom);
    }

    private void updateNewPostsPillPosition(int page) {
        if (page != 0 && page != 1) return;
        FeedState state = feeds[page];
        if (state.newPostsPillContainer == null) return;
        state.newPostsPillContainer.setTranslationY(getNewPostsPillTop(page) - dp(4));
    }

    /** Added's new posts (Telegram iOS NewsForYouNewPosts.noteVisible): those wholly on screen and below are marked seen. */
    private void trackNewPostsSeen(int page) {
        if (destroyed || searching || page != 1) return;
        if (pager != null && pager.getCurrentPosition() != page) return;
        FeedState state = feeds[page];
        if (state.unseenNewPosts.isEmpty() || state.list == null || state.list.getChildCount() == 0) return;
        UniversalRecyclerView list = state.list;
        int viewportTop = Math.round(getNewPostsPillTop(page));
        int viewportBottom = list.getHeight() - list.getPaddingBottom();
        View firstRow = list.layoutManager.findViewByPosition(0);
        if ((firstRow != null && firstRow.getTop() >= viewportTop - dp(1)) || !list.canScrollVertically(-1)) {
            state.unseenNewPosts.clear();
            return;
        }
        int topmostWhole = -1;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            int pos = list.getChildAdapterPosition(child);
            if (pos < 0) continue;
            if (child.getTop() >= viewportTop - dp(1) && child.getBottom() <= viewportBottom + dp(1)) {
                if (topmostWhole < 0 || pos < topmostWhole) topmostWhole = pos;
            }
        }
        if (topmostWhole >= 0) {
            HashSet<String> keep = new HashSet<>();
            for (int i = 0; i < topmostWhole; i++) {
                UItem item = list.adapter.getItem(i);
                if (item != null && item.object instanceof MessageObject) {
                    String key = readKey(((MessageObject) item.object).messageOwner);
                    if (state.unseenNewPosts.contains(key)) keep.add(key);
                }
            }
            state.unseenNewPosts.retainAll(keep);
        }
    }

    private int findFirstVisibleAdapterPosition(int page) {
        FeedState state = feeds[page];
        if (state.list == null || state.list.getChildCount() == 0) return -1;
        int viewportTop = Math.round(getNewPostsPillTop(page));
        int first = -1;
        for (int i = 0; i < state.list.getChildCount(); i++) {
            View child = state.list.getChildAt(i);
            int pos = state.list.getChildAdapterPosition(child);
            if (pos < 0) continue;
            if (child.getBottom() > viewportTop + dp(1)) {
                if (first < 0 || pos < first) first = pos;
            }
        }
        return first;
    }

    private void updateNewPostsPill(int page, boolean animated) {
        if (page != 0 && page != 1) return;
        FeedState state = feeds[page];
        if (state.newPostsPill == null) return;
        String title = null;
        if (!searching) {
            if (page == 0) {
                if (state.hasNewer) title = getString(R.string.NewsNewPosts);
            } else {
                if (state.hasNewer) {
                    title = getString(R.string.NewsNewPosts);
                } else if (state.list != null) {
                    int firstVisible = findFirstVisibleAdapterPosition(1);
                    if (firstVisible > 0) {
                        int unreadAbove = 0;
                        for (int i = 0; i < firstVisible; i++) {
                            UItem item = state.list.adapter.getItem(i);
                            if (item != null && item.object instanceof MessageObject) {
                                TLRPC.Message msg = ((MessageObject) item.object).messageOwner;
                                if (state.readPosition != null) {
                                    TLGen_FeedPosition pos = new TLGen_FeedPosition();
                                    pos.date = msg.date;
                                    pos.id = msg.id;
                                    if (isNewer(pos, state.readPosition)) unreadAbove++;
                                } else if (state.unseenNewPosts.contains(readKey(msg))) {
                                    unreadAbove++;
                                }
                            }
                        }
                        if (unreadAbove > 0) {
                            title = LocaleController.formatString(R.string.NewsNewPostsCount, unreadAbove);
                        }
                    }
                }
            }
        }
        boolean visible = title != null;
        if (visible) {
            if (state.newPostsText != null && !TextUtils.equals(state.newPostsText.getText(), title)) {
                state.newPostsText.setText(title);
                // Called from the list's onScrolled, which RecyclerView also sends mid-layout: a relayout asked for then
                // is dropped once the pill's parent has laid it out at its old width, and the tap area keeps that width.
                View pill = state.newPostsPill;
                if (pill.isInLayout()) pill.post(pill::requestLayout);
            }
            state.newPostsPill.setContentDescription(title);
        }
        if (state.newPostsPillVisible == null || state.newPostsPillVisible != visible) {
            state.newPostsPillVisible = visible;
            state.newPostsPill.animate().cancel();
            if (animated) {
                if (visible) {
                    if (state.newPostsPill.getVisibility() != View.VISIBLE) {
                        state.newPostsPill.setAlpha(0f);
                        state.newPostsPill.setScaleX(.7f);
                        state.newPostsPill.setScaleY(.7f);
                        state.newPostsPill.setTranslationY(-dp(10));
                    }
                    state.newPostsPill.setVisibility(View.VISIBLE);
                    state.newPostsPill.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0)
                            .setDuration(320).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).withEndAction(null).start();
                } else {
                    state.newPostsPill.animate().alpha(0f).scaleX(.7f).scaleY(.7f).translationY(-dp(10))
                            .setDuration(320).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                            .withEndAction(() -> state.newPostsPill.setVisibility(View.INVISIBLE)).start();
                }
            } else {
                state.newPostsPill.setAlpha(visible ? 1f : 0f);
                state.newPostsPill.setScaleX(visible ? 1f : .7f);
                state.newPostsPill.setScaleY(visible ? 1f : .7f);
                state.newPostsPill.setTranslationY(visible ? 0 : -dp(10));
                state.newPostsPill.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
            }
        }
    }

    private void onNewPostsPillClick(int page) {
        if (page != 0 && page != 1) return;
        FeedState state = feeds[page];
        if (state.hasNewer) {
            // For you's old posts go with the answer: there is no scrolling back to them.
            state.askNew = page == 0;
            state.fromPill = true;
            state.hasNewer = false;
            updateNewPostsPill(page, true);
            loadFeed(page, true);
            return;
        }
        state.unseenNewPosts.clear();
        updateNewPostsPill(page, true);
        scrollToTopOfPage(page);
    }

    /** Moves the tabs' indicator with a swipe, and settles it where the pager lands; a tapped tab animates its own. */
    private void syncTabs() {
        if (tabs == null || pager == null || tabs.isAnimatingIndicator()) return;
        int current = pager.getCurrentPosition();
        float position = pager.getPositionAnimated();
        float offset = Math.abs(position - current);
        if (offset < .001f) {
            tabs.selectTabWithId(current, 1f);
        } else {
            tabs.selectTabWithId(position > current ? current + 1 : current - 1, offset);
        }
    }
}
