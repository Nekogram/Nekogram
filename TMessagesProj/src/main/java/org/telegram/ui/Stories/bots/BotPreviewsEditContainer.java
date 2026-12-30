package org.telegram.ui.Stories.bots;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;
import static org.telegram.messenger.LocaleController.formatPluralString;
import static org.telegram.messenger.LocaleController.getString;

import org.telegram.messenger.FileLog;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import android.text.Layout;
import android.text.SpannableString;
import android.text.SpannedString;
import android.text.TextUtils;
import android.util.LongSparseArray;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.TranslateController;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.SharedPhotoVideoCell;
import org.telegram.ui.Cells.SharedPhotoVideoCell2;
import org.telegram.ui.Components.BottomSheetWithRecyclerListView;
import org.telegram.ui.Components.ChatAttachAlert;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ExtendedGridLayoutManager;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerAnimationScrollHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SharedMediaLayout;
import org.telegram.ui.Components.Size;
import org.telegram.ui.Components.StickerEmptyView;
import org.telegram.ui.Components.TranslateAlert2;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Components.ViewPagerFixed;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.Stories.StoriesController;
import org.telegram.ui.Stories.StoriesListPlaceProvider;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.utils.grid.GridSpacing;
import org.telegram.utils.grid.GridZoomController;
import org.telegram.utils.grid.GridZoomModel;
import org.telegram.utils.grid.GridZoomRenderer;
import org.telegram.ui.Stories.recorder.StoryEntry;
import org.telegram.ui.Stories.recorder.StoryRecorder;

import java.util.ArrayList;
import java.util.HashMap;

public class BotPreviewsEditContainer extends FrameLayout implements Theme.Colorable, NotificationCenter.NotificationCenterDelegate {

    private final BaseFragment fragment;
    private final int currentAccount;
    private final Theme.ResourcesProvider resourcesProvider;
    private final long bot_id;

    private static LongSparseArray<LongSparseArray<BotPreviewsEditContainer>> attachedContainers;
    private static LongSparseArray<LongSparseArray<StoriesController.BotPreviewsList>> cachedLists;
    private final StoriesController.BotPreviewsList mainList;
    private final ArrayList<StoriesController.BotPreviewsList> langLists = new ArrayList<>();
    private final ArrayList<String> localLangs = new ArrayList<>();

    private final ViewPagerFixed viewPager;
    private final ViewPagerFixed.TabsView tabsView;
    private Boolean shownTabs = null;

    public static void push(int currentAccount, long did, String lang_code, TLGen_BotPreviewMedia media) {
        if (cachedLists != null) {
            LongSparseArray<StoriesController.BotPreviewsList> arr = cachedLists.get(currentAccount);
            if (arr != null) {
                StoriesController.BotPreviewsList list = arr.get(did);
                if (list.currentAccount == currentAccount) {
                    if (TextUtils.equals(list.lang_code, lang_code)) {
                        list.push(media);
                    } else if (!TextUtils.isEmpty(lang_code) && !list.lang_codes.contains(lang_code)) {
                        list.lang_codes.add(lang_code);
                        list.notifyUpdate();
                    }
                }
            }
        }
        if (attachedContainers != null) {
            LongSparseArray<BotPreviewsEditContainer> arr = attachedContainers.get(currentAccount);
            if (arr != null) {
                BotPreviewsEditContainer container = arr.get(did);
                if (container != null) {
                    for (int i = 0; i < container.langLists.size(); ++i) {
                        StoriesController.BotPreviewsList list = container.langLists.get(i);
                        if (list.currentAccount == currentAccount && TextUtils.equals(list.lang_code, lang_code)) {
                            list.push(media);
                        }
                    }
                }
            }
        }
    }
    public static void edit(int currentAccount, long did, String lang_code, TLRPC.InputMedia old_media, TLGen_BotPreviewMedia media) {
        if (cachedLists != null) {
            LongSparseArray<StoriesController.BotPreviewsList> arr = cachedLists.get(currentAccount);
            if (arr != null) {
                StoriesController.BotPreviewsList list = arr.get(did);
                if (list.currentAccount == currentAccount) {
                    if (TextUtils.equals(list.lang_code, lang_code)) {
                        list.edit(old_media, media);
                    } else if (!TextUtils.isEmpty(lang_code) && !list.lang_codes.contains(lang_code)) {
                        list.lang_codes.add(lang_code);
                        list.notifyUpdate();
                    }
                }
            }
        }
        if (attachedContainers != null) {
            LongSparseArray<BotPreviewsEditContainer> arr = attachedContainers.get(currentAccount);
            if (arr != null) {
                BotPreviewsEditContainer container = arr.get(did);
                if (container != null) {
                    for (int i = 0; i < container.langLists.size(); ++i) {
                        StoriesController.BotPreviewsList list = container.langLists.get(i);
                        if (list.currentAccount == currentAccount && TextUtils.equals(list.lang_code, lang_code)) {
                            list.edit(old_media, media);
                        }
                    }
                }
            }
        }
    }

    public BotPreviewsEditContainer(
        Context context,
        BaseFragment fragment,
        long bot_id
    ) {
        super(context);

        this.fragment = fragment;
        this.currentAccount = fragment.getCurrentAccount();
        this.resourcesProvider = fragment.getResourceProvider();
        this.bot_id = bot_id;

        setBackgroundColor(Theme.blendOver(
            Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider),
            Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider), 0.04f)
        ));

        if (cachedLists == null) {
            cachedLists = new LongSparseArray<>();
        }
        LongSparseArray<StoriesController.BotPreviewsList> arr = cachedLists.get(currentAccount);
        if (arr == null) cachedLists.put(currentAccount, arr = new LongSparseArray<>());
        StoriesController.BotPreviewsList list = arr.get(bot_id);
        if (list == null) {
            arr.put(bot_id, list = new StoriesController.BotPreviewsList(currentAccount, bot_id, "", null));
        }
        mainList = list;

        viewPager = new ViewPagerFixed(context) {
            @Override
            protected boolean canScroll(MotionEvent e) {
                if (isActionModeShowed()) return false;
                return super.canScroll(e);
            }
            private String lastLang;
            @Override
            public void onTabAnimationUpdate(boolean manual) {
                String lang = getCurrentLang();
                if (!TextUtils.equals(lastLang, lang)) {
                    lastLang = lang;
                    onSelectedTabChanged();
                }
            }
            @Override
            protected void onTabPageSelected(int position) {
                String lang = getCurrentLang();
                if (!TextUtils.equals(lastLang, lang)) {
                    lastLang = lang;
                    onSelectedTabChanged();
                }
            }
            @Override
            protected void onTabScrollEnd(int position) {
                super.onTabScrollEnd(position);
                String lang = getCurrentLang();
                if (!TextUtils.equals(lastLang, lang)) {
                    lastLang = lang;
                    onSelectedTabChanged();
                }
            }
        };
        viewPager.setAllowDisallowInterceptTouch(true);
        viewPager.setAdapter(new ViewPagerFixed.Adapter() {
            @Override
            public int getItemCount() {
                return 1 + langLists.size();
            }

            @Override
            public View createView(int viewType) {
                return new BotPreviewsEditLangContainer(context);
            }
            @Override
            public int getItemId(int position) {
                if (position == 0) return 0;
                return langLists.get(position - 1).lang_code.hashCode();
            }
            @Override
            public void bindView(View view, int position, int viewType) {
                BotPreviewsEditLangContainer container = (BotPreviewsEditLangContainer) view;
                StoriesController.BotPreviewsList list = position == 0 ? mainList : langLists.get(position - 1);
                list.load(true, 0, null);
                container.setList(list);
                container.setVisibleHeight(visibleHeight);
            }
            @Override
            public String getItemTitle(int position) {
                if (position == 0) {
                    return getString(R.string.ProfileBotLanguageGeneral);
                }
                return TranslateAlert2.languageNameCapital(langLists.get(position - 1).lang_code);
            }
        });
        addView(viewPager, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));

        tabsView = viewPager.createTabsView(true, 9);
        tabsView.tabMarginDp = 12;
        tabsView.setPreTabClick((id, pos) -> {
            if (id == -1) {
                addTranslation();
                return true;
            }
            return false;
        });
        addView(tabsView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 42, Gravity.TOP));

        updateLangs(false);
    }

    public void addTranslation() {
        ChooseLanguageSheet sheet = new ChooseLanguageSheet(fragment, getString(R.string.ProfileBotPreviewLanguageChoose), lng -> {
            if (!localLangs.contains(lng)) {
                localLangs.add(lng);
                updateLangs(true);
            }
            AndroidUtilities.runOnUIThread(() -> {
                int index = -1;
                for (int i = 0; i < langLists.size(); ++i) {
                    if (TextUtils.equals(langLists.get(i).lang_code, lng)) {
                        index = i;
                        break;
                    }
                }
                if (index >= 0) {
                    tabsView.scrollToTab(lng.hashCode(), 1 + index);
                }
            }, 120);
        });
//        sheet.makeAttached(fragment);
        sheet.show();
    }

    public void onSelectedTabChanged() {}

    public RecyclerListView getCurrentListView() {
        View view = viewPager.getCurrentView();
        if (view instanceof BotPreviewsEditLangContainer) {
            return ((BotPreviewsEditLangContainer) view).listView;
        }
        return null;
    }

    public String getCurrentLang() {
        View[] views = viewPager.getViewPages();
        View view = Math.abs(viewPager.getCurrentPosition() - viewPager.getPositionAnimated()) < .5f && views[1] != null ? views[1] : views[0];
        if (view instanceof BotPreviewsEditLangContainer && ((BotPreviewsEditLangContainer) view).list != null) {
            return ((BotPreviewsEditLangContainer) view).list.lang_code;
        }
        return null;
    }

    public StoriesController.BotPreviewsList getCurrentList() {
        View view = viewPager.getCurrentView();
        if (view instanceof BotPreviewsEditLangContainer && ((BotPreviewsEditLangContainer) view).list != null) {
            return ((BotPreviewsEditLangContainer) view).list;
        }
        return null;
    }

    public int getItemsCount() {
        View view = viewPager.getCurrentView();
        if (view instanceof BotPreviewsEditLangContainer && ((BotPreviewsEditLangContainer) view).list != null) {
            return ((BotPreviewsEditLangContainer) view).list.getCount();
        }
        return 0;
    }

    public boolean canScroll(boolean forward) {
        if (forward)
            return viewPager.getCurrentPosition() == (1 + langLists.size()) - 1;
        return viewPager.getCurrentPosition() == 0;
    }

    public boolean isSelectedAll() {
        View view = viewPager.getCurrentView();
        if (view instanceof BotPreviewsEditLangContainer) {
            StoriesController.BotPreviewsList list = ((BotPreviewsEditLangContainer) view).list;
            if (list != null) {
                for (int i = 0; i < list.messageObjects.size(); ++i) {
                    if (!isSelected(list.messageObjects.get(i))) {
                        return false;
                    }
                }
                return true;
            }
        }
        return true;
    }

    public void selectAll() {
        View view = viewPager.getCurrentView();
        if (view instanceof BotPreviewsEditLangContainer) {
            StoriesController.BotPreviewsList list = ((BotPreviewsEditLangContainer) view).list;
            if (list != null) {
                for (int i = 0; i < list.messageObjects.size(); ++i) {
                    if (!isSelected(list.messageObjects.get(i))) {
                        select(list.messageObjects.get(i));
                    }
                }
            }
        }
    }

    public void unselectAll() {
        View view = viewPager.getCurrentView();
        if (view instanceof BotPreviewsEditLangContainer) {
            StoriesController.BotPreviewsList list = ((BotPreviewsEditLangContainer) view).list;
            if (list != null) {
                for (int i = 0; i < list.messageObjects.size(); ++i) {
                    if (isSelected(list.messageObjects.get(i))) {
                        unselect(list.messageObjects.get(i));
                    }
                }
            }
        }
    }

    /** Ends a zoom of the languages' grids at once: for a change of what they show or where. */
    public void cancelGridZoom() {
        final View[] views = viewPager.getViewPages();
        if (views == null) {
            return;
        }
        for (View view : views) {
            if (view instanceof BotPreviewsEditLangContainer) {
                ((BotPreviewsEditLangContainer) view).gridZoom.cancel();
            }
        }
    }

    /** The grids rest at the list's top while the profile scrolls them with it (see GridZoomController.Host#isCellsTopFixed). */
    protected boolean isPinnedToTop() {
        return true;
    }

    /** The column counts of the grids: the steps of their pinch. */
    private static final int[] GRID_COLUMNS = {2, 3, 4, 5, 6};

    private int visibleHeight = AndroidUtilities.displaySize.y;
    public void setVisibleHeight(int height) {
        visibleHeight = height;
        View[] views = viewPager.getViewPages();
        if (views != null) {
            for (int i = 0; i < views.length; ++i) {
                if (views[i] instanceof BotPreviewsEditLangContainer) {
                    ((BotPreviewsEditLangContainer) views[i]).setVisibleHeight(height);
                }
            }
        }
    }

    public String getBotPreviewsSubtitle() {
        StringBuilder sb = new StringBuilder();
        View view = viewPager.getCurrentView();
        if (view instanceof BotPreviewsEditLangContainer) {
            StoriesController.BotPreviewsList list = ((BotPreviewsEditLangContainer) view).list;
            int images = 0, videos = 0;
            if (list != null) {
                for (int i = 0; i < list.messageObjects.size(); ++i) {
                    MessageObject msg = list.messageObjects.get(i);
                    if (msg.storyItem != null && msg.storyItem.media != null) {
                        if (MessageObject.isVideoDocument(msg.storyItem.media.document)) {
                            videos++;
                        } else if (msg.storyItem.media.photo != null) {
                            images++;
                        }
                    }
                }
            }
            if (images == 0 && videos == 0) return getString(R.string.BotPreviewEmpty);
            if (images > 0) sb.append(formatPluralString("Images", images));
            if (videos > 0) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(formatPluralString("Videos", videos));
            }
        }
        return sb.toString();
    }

    public int getStartedTrackingX() {
        return 0;
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.storiesListUpdated) {
            if (args[0] == mainList) {
                updateLangs(true);
                View[] views = viewPager.getViewPages();
                for (View view : views) {
                    if (view instanceof BotPreviewsEditLangContainer && ((BotPreviewsEditLangContainer) view).list == mainList) {
                        ((BotPreviewsEditLangContainer) view).adapter.notifyDataSetChanged();
                    }
                }
            } else if (langLists.indexOf(args[0]) >= 0) {
                View[] views = viewPager.getViewPages();
                for (View view : views) {
                    if (view instanceof BotPreviewsEditLangContainer && ((BotPreviewsEditLangContainer) view).list == args[0]) {
                        ((BotPreviewsEditLangContainer) view).adapter.notifyDataSetChanged();
                    }
                }
            }
        } else if (id == NotificationCenter.storiesUpdated) {
            updateLangs(true);
            View[] views = viewPager.getViewPages();
            for (View view : views) {
                if (view instanceof BotPreviewsEditLangContainer && view instanceof BotPreviewsEditLangContainer) {
                    ((BotPreviewsEditLangContainer) view).adapter.notifyDataSetChanged();
                }
            }
        }
    }

    private void updateLangs(boolean animated) {
        ArrayList<String> langs = new ArrayList<>(mainList.lang_codes);
        for (String l : localLangs) {
            if (!langs.contains(l)) {
                langs.add(l);
            }
        }
        ArrayList<StoriesController.UploadingStory> uploadingStories = MessagesController.getInstance(currentAccount).getStoriesController().getUploadingStories(bot_id);
        if (uploadingStories != null) {
            for (StoriesController.UploadingStory story : uploadingStories) {
                if (story != null && story.entry != null && story.entry.botId == bot_id && !TextUtils.isEmpty(story.entry.botLang) && !langs.contains(story.entry.botLang)) {
                    langs.add(story.entry.botLang);
                }
            }
        }

        ArrayList<StoriesController.BotPreviewsList> oldLangLists = new ArrayList<>(langLists);
        langLists.clear();
        for (String lang_code : langs) {
            StoriesController.BotPreviewsList list = null;
            for (int i = 0; i < oldLangLists.size(); ++i) {
                if (TextUtils.equals(oldLangLists.get(i).lang_code, lang_code)) {
                    list = oldLangLists.get(i);
                    break;
                }
            }
            if (list == null) {
                list = new StoriesController.BotPreviewsList(currentAccount, bot_id, lang_code, null);
                list.load(true, 0, null);
            }
            langLists.add(list);
        }

        viewPager.fillTabs(true);
        SpannableString tab = new SpannableString("+ " + getString(R.string.ProfileBotLanguageAdd));
        ColoredImageSpan span = new ColoredImageSpan(R.drawable.msg_filled_plus);
        span.setScale(.9f, .9f);
        span.spaceScaleX = .85f;
        tab.setSpan(span, 0, 1, SpannedString.SPAN_EXCLUSIVE_EXCLUSIVE);
        tabsView.addTab(-1, tab);
        tabsView.finishAddingTabs();

        final boolean showTabs = (1 + langLists.size()) > 1;
        updateTabs(showTabs, animated);
    }

    public void deleteLang(String lang) {
        if (TextUtils.isEmpty(lang)) return;
        mainList.lang_codes.remove(lang);
        localLangs.remove(lang);
        StoriesController.BotPreviewsList list = null;
        for (int i = 0; i < langLists.size(); ++i) {
            StoriesController.BotPreviewsList l = langLists.get(i);
            if (l != null && TextUtils.equals(l.lang_code, lang)) {
                list = l;
                break;
            }
        }
        if (list != null) {
            TLMethod_bots_deletePreviewMedia req = new TLMethod_bots_deletePreviewMedia();
            req.bot = MessagesController.getInstance(currentAccount).getInputUser(bot_id);
            req.lang_code = lang;
            for (int i = 0; i < list.messageObjects.size(); ++i) {
                MessageObject msg = list.messageObjects.get(i);
                if (msg.storyItem != null && msg.storyItem.media != null) {
                    req.media.add(MessagesController.toInputMedia(msg.storyItem.media));
                }
            }
            ConnectionsManager.getInstance(currentAccount).sendRequest(req, null);
        }
        updateLangs(true);
        tabsView.scrollToTab(-1, 0);
    }

    private float tabsAlpha;
    private ValueAnimator tabsAnimator;
    private void updateTabs(boolean show, boolean animated) {
        if (shownTabs != null && shownTabs == show) {
            return;
        }
        if (tabsAnimator != null) {
            tabsAnimator.cancel();
        }
        shownTabs = show;
        if (!animated) {
            tabsAlpha = show ? 1f : 0f;
            tabsView.setTranslationY(dp(show ? 0 : -42));
            viewPager.setTranslationY(dp(show ? 42 : 0));
        } else {
            tabsAnimator = ValueAnimator.ofFloat(tabsAlpha, show ? 1f : 0f);
            tabsAnimator.addUpdateListener(anm -> {
                tabsAlpha = (float) anm.getAnimatedValue();
                tabsView.setTranslationY(lerp(-dp(42), 0, tabsAlpha));
                viewPager.setTranslationY(lerp(0, dp(42), tabsAlpha));
            });
            tabsAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    tabsAlpha = show ? 1f : 0f;
                    tabsView.setTranslationY(dp(show ? 0 : -42));
                    viewPager.setTranslationY(dp(show ? 42 : 0));
                }
            });
            tabsAnimator.setDuration(320);
            tabsAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            tabsAnimator.start();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (attachedContainers == null) attachedContainers = new LongSparseArray<>();
        LongSparseArray<BotPreviewsEditContainer> arr = attachedContainers.get(currentAccount);
        if (arr == null) attachedContainers.put(currentAccount, arr = new LongSparseArray<>());
        arr.put(bot_id, this);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.storiesListUpdated);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.storiesUpdated);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (attachedContainers == null) attachedContainers = new LongSparseArray<>();
        LongSparseArray<BotPreviewsEditContainer> arr = attachedContainers.get(currentAccount);
        if (arr != null) arr.remove(bot_id);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.storiesListUpdated);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.storiesUpdated);
    }

    protected boolean isActionModeShowed() {
        return false;
    }

    protected boolean isSelected(MessageObject messageObject) { return false; }
    protected boolean select(MessageObject messageObject) { return false; }
    protected boolean unselect(MessageObject messageObject) { return false; }

    public void updateSelection(boolean animated) {
        View view = viewPager.getCurrentView();
        if (view instanceof BotPreviewsEditLangContainer) {
            ((BotPreviewsEditLangContainer) view).updateSelection(animated);
        }
    }

    public void createStory(final String lang_code) {
        if (fragment == null || fragment.getParentActivity() == null) return;

        ChatAttachAlert chatAttachAlert = new ChatAttachAlert(fragment.getParentActivity(), fragment, false, false, false, resourcesProvider);
        chatAttachAlert.setMaxSelectedPhotos(1, false);
        chatAttachAlert.setStoryMediaPicker();
        chatAttachAlert.getPhotoLayout().loadGalleryPhotos();
        if (Build.VERSION.SDK_INT == 21 || Build.VERSION.SDK_INT == 22) {
            AndroidUtilities.hideKeyboard(fragment.getFragmentView().findFocus());
        }
        chatAttachAlert.setDelegate(new ChatAttachAlert.ChatAttachViewDelegate() {
            @Override
            public void didPressedButton(int button, boolean arg, boolean notify, int scheduleDate, int scheduleRepeatPeriod, long effectId, boolean invertMedia, boolean forceDocument, long payStars) {
                if (!chatAttachAlert.getPhotoLayout().getSelectedPhotos().isEmpty()) {
                    HashMap<Object, Object> selectedPhotos = chatAttachAlert.getPhotoLayout().getSelectedPhotos();
                    ArrayList<Object> selectedPhotosOrder = chatAttachAlert.getPhotoLayout().getSelectedPhotosOrder();

                    if (selectedPhotos.size() != 1) {
                        return;
                    }
                    Object value = selectedPhotos.values().iterator().next();
                    if (!(value instanceof MediaController.PhotoEntry)) {
                        return;
                    }

                    MediaController.PhotoEntry entry = (MediaController.PhotoEntry) value;
                    StoryEntry storyEntry = StoryEntry.fromPhotoEntry(entry);
                    storyEntry.botId = bot_id;
                    storyEntry.botLang = lang_code;
                    storyEntry.setupMatrix();
                    StoryRecorder.getInstance(fragment.getParentActivity(), currentAccount).openBotEntry(bot_id, lang_code, storyEntry, null);
                    AndroidUtilities.runOnUIThread(chatAttachAlert::hide, 400);
                }
            }
            @Override
            public boolean selectItemOnClicking() {
                return true;
            }
        });
        chatAttachAlert.init();
        chatAttachAlert.show();
    }

    private int setColumnsCount = Utilities.clamp(SharedConfig.storiesColumnsCount, 6, 2);
    public class BotPreviewsEditLangContainer extends FrameLayout {

        private StoriesController.BotPreviewsList list;

        private int columnsCount = Utilities.clamp(SharedConfig.storiesColumnsCount, 6, 2);

        private final SharedMediaLayout.SharedMediaListView listView;
        private final ExtendedGridLayoutManager layoutManager;
        private final DefaultItemAnimator itemAnimator;

        /** Exact cells and gaps (see updateGridPadding), and the grid's pinch zoom (see GridZoom). */
        private final GridSpacing gridSpacing = new GridSpacing();
        private final GridZoomController gridZoom;

        private final StoriesAdapter adapter;

        private final FlickerLoadingView progressView;
        private final StickerEmptyView emptyView;
        private final TextView emptyViewOr;
        private final ButtonWithCounterView emptyViewButton2;

        private final RecyclerAnimationScrollHelper scrollHelper;
        private ItemTouchHelper reorder;

        private boolean allowStoriesSingleColumn = false;
        private boolean storiesColumnsCountSet = false;

        private final FooterView footer;

        public void setList(StoriesController.BotPreviewsList list) {
            if (this.list != list) {
                gridZoom.cancel();
                allowStoriesSingleColumn = false;
                storiesColumnsCountSet = false;
                columnsCount = setColumnsCount;
            }
            this.list = list;
            adapter.setList(list);
            updateFooter();
        }

        private void updateFooter() {
            final int count = list == null ? 0 : list.getCount();
            final boolean isGeneral = list == null || TextUtils.isEmpty(list.lang_code);
            footer.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
            footer.set(
                isGeneral ?
                    LocaleController.getString(R.string.ProfileBotPreviewFooterGeneral) :
                    LocaleController.formatString(R.string.ProfileBotPreviewFooterLanguage, TranslateAlert2.languageName(list.lang_code)),
                LocaleController.getString(R.string.ProfileBotAddPreview), () -> createStory(list == null ? "" : list.lang_code),
                !isGeneral && count > 0 ? null : LocaleController.getString(isGeneral ?
                        R.string.ProfileBotPreviewFooterCreateTranslation :
                        R.string.ProfileBotPreviewFooterDeleteTranslation
                ),
                !isGeneral && count > 0 ? null : () -> {
                    if (isGeneral) {
                        addTranslation();
                    } else {
                        deleteLang(list.lang_code);
                    }
                }
            );

            if (isGeneral) {
                this.emptyView.title.setVisibility(View.VISIBLE);
                this.emptyView.title.setText(getString(R.string.ProfileBotPreviewEmptyTitle));
                this.emptyView.subtitle.setText(formatPluralString("ProfileBotPreviewEmptyText", MessagesController.getInstance(currentAccount).config.botPreviewMediasMax.get()));
                this.emptyView.button.setText(getString(R.string.ProfileBotPreviewEmptyButton), false);
                this.emptyViewOr.setVisibility(View.GONE);
                this.emptyViewButton2.setVisibility(View.GONE);
            } else {
                this.emptyView.title.setVisibility(View.GONE);
                this.emptyView.subtitle.setText(LocaleController.formatString(R.string.ProfileBotPreviewFooterLanguage, TranslateAlert2.languageName(list.lang_code)));
                this.emptyView.button.setText(getString(R.string.ProfileBotPreviewEmptyButton), false);
                this.emptyViewOr.setVisibility(View.VISIBLE);
                this.emptyViewButton2.setVisibility(View.VISIBLE);
                this.emptyViewButton2.setText(getString(R.string.ProfileBotPreviewFooterDeleteTranslation), false);
                this.emptyViewButton2.setOnClickListener(v -> deleteLang(list.lang_code));
            }
            this.emptyView.button.setVisibility(adapter.getItemCount() >= MessagesController.getInstance(currentAccount).config.botPreviewMediasMax.get() ? View.GONE : View.VISIBLE);
        }

        public void setVisibleHeight(int height) {
            float t = -(getMeasuredHeight() - Math.max(height, dp(280))) / 2f;
            emptyView.setTranslationY(t);
            progressView.setTranslationY(-t);
        }

        public BotPreviewsEditLangContainer(Context context) {
            super(context);

            this.layoutManager = new ExtendedGridLayoutManager(context, 100) {
                @Override
                public boolean supportsPredictiveItemAnimations() {
                    return false;
                }

                @Override
                protected void calculateExtraLayoutSpace(RecyclerView.State state, int[] extraLayoutSpace) {
                    super.calculateExtraLayoutSpace(state, extraLayoutSpace);
                    extraLayoutSpace[1] = Math.max(extraLayoutSpace[1], SharedPhotoVideoCell.getItemSize(1) * 2);
                }

                private final Size size = new Size();
                @Override
                protected Size getSizeForItem(int i) {
                    size.width = size.height = 100;
                    return size;
                }

                @Override
                protected int getFlowItemCount() {
                    return 0;
                }

                @Override
                public void onInitializeAccessibilityNodeInfoForItem(RecyclerView.Recycler recycler, RecyclerView.State state, View host, AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfoForItem(recycler, state, host, info);
                    final AccessibilityNodeInfoCompat.CollectionItemInfoCompat itemInfo = info.getCollectionItemInfo();
                    if (itemInfo != null && itemInfo.isHeading()) {
                        info.setCollectionItemInfo(AccessibilityNodeInfoCompat.CollectionItemInfoCompat.obtain(itemInfo.getRowIndex(), itemInfo.getRowSpan(), itemInfo.getColumnIndex(), itemInfo.getColumnSpan(), false));
                    }
                }

                @Override
                public void setSpanCount(int spanCount) {
                    super.setSpanCount(spanCount);
                }
            };
            layoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
                @Override
                public int getSpanSize(int position) {
                    if (adapter.getItemViewType(position) == 2) {
                        return layoutManager.getSpanCount();
                    }
                    return 1;
                }
            });
            layoutManager.setSpanCount(columnsCount);
            this.itemAnimator = new DefaultItemAnimator();
            this.itemAnimator.setDurations(280);
            this.itemAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            this.itemAnimator.setSupportsChangeAnimations(false);

            this.listView = new SharedMediaLayout.SharedMediaListView(context) {
                @Override
                protected void onMeasure(int widthSpec, int heightSpec) {
                    if (gridZoom != null && getMeasuredWidth() > 0 && MeasureSpec.getSize(widthSpec) != getMeasuredWidth()) {
                        // the zoom's grids are of the width it started at
                        gridZoom.cancel();
                    }
                    updateGridPadding(MeasureSpec.getSize(widthSpec));
                    super.onMeasure(widthSpec, heightSpec);
                }

                @Override
                protected void dispatchDraw(Canvas canvas) {
                    super.dispatchDraw(canvas);
                    footer.setVisibility(adapter.getItemCount() > 0 ? View.VISIBLE : View.GONE);
                    footer.setTranslationY(getListBottom());
                }

                /** The bottom of the last row, from the list's top padding: where the zoom draws it, else where it is laid out. */
                private float getListBottom() {
                    if (gridZoom != null && gridZoom.isActive()) {
                        final GridZoomModel model = gridZoom.getModel();
                        final float small = bottomOf(model, GridZoomModel.SMALL), large = bottomOf(model, GridZoomModel.LARGE);
                        return small + (large - small) * model.getProgress() - getPaddingTop();
                    }
                    int bottom = 0;
                    for (int i = 0; i < getChildCount(); ++i) {
                        View child = getChildAt(i);
                        int childBottom = child.getBottom() - getPaddingTop();
                        if (childBottom > bottom) {
                            bottom = childBottom;
                        }
                    }
                    return bottom;
                }

                private float bottomOf(GridZoomModel model, int grid) {
                    final int rows = model.rowsAt(model.columnsOf(grid));
                    return model.cellsTopOf(grid) + rows * model.getRowPitch() - (rows > 0 ? model.getGap() : 0);
                }
            };
            this.listView.setScrollingTouchSlop(RecyclerView.TOUCH_SLOP_PAGING);
            this.listView.setPinnedSectionOffsetY(-dp(2));
            // the grid's gaps are under its rows: the first row keeps a gap above it too
            this.listView.setPadding(0, dp(2), 0, 0);
            this.listView.setItemAnimator(null);
            this.listView.setClipToPadding(false);
            this.listView.setSectionsType(RecyclerListView.SECTIONS_TYPE_DATE);
            this.listView.setLayoutManager(layoutManager);
            addView(this.listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            this.listView.addItemDecoration(new RecyclerView.ItemDecoration() {
                @Override
                public void getItemOffsets(android.graphics.Rect outRect, View view, RecyclerView parent, RecyclerView.State state) {
                    if (view instanceof SharedPhotoVideoCell2) {
                        final SharedPhotoVideoCell2 cell = (SharedPhotoVideoCell2) view;
                        updateCellCorners(cell);
                        // each cell's gap right of it and under it (see GridSpacing)
                        outRect.set(0, 0, gridSpacing.getGap(), gridSpacing.getGap());
                    } else {
                        outRect.left = 0;
                        outRect.top = 0;
                        outRect.bottom = 0;
                        outRect.right = 0;
                    }
                }
            });
            this.listView.setOnItemClickListener((view, position) -> {
                if (view instanceof SharedPhotoVideoCell2) {
                    SharedPhotoVideoCell2 cell = (SharedPhotoVideoCell2) view;
                    MessageObject obj = cell.getMessageObject();

                    if (isActionModeShowed()) {
                        if (BotPreviewsEditContainer.this.isSelected(obj)) {
                            BotPreviewsEditContainer.this.unselect(obj);
                        } else {
                            BotPreviewsEditContainer.this.select(obj);
                        }
                    } else {
                        fragment.getOrCreateStoryViewer().open(
                            getContext(),
                            obj.getId(),
                            list,
                            StoriesListPlaceProvider.of(listView)
                                .addBottomClip(fragment instanceof ProfileActivity && ((ProfileActivity) fragment).myProfile ? dp(68) : 0)
                        );
                    }
                }
            });
            this.listView.setOnItemLongClickListener((view, position) -> {
                if (isActionModeShowed()) return false;
                if (view instanceof SharedPhotoVideoCell2) {
                    SharedPhotoVideoCell2 cell = (SharedPhotoVideoCell2) view;
                    MessageObject obj = cell.getMessageObject();
                    if (BotPreviewsEditContainer.this.isSelected(obj)) {
                        BotPreviewsEditContainer.this.unselect(obj);
                    } else {
                        BotPreviewsEditContainer.this.select(obj);
                    }
                    return true;
                }
                return false;
            });

            this.adapter = new StoriesAdapter(context) {
                @Override
                public void notifyDataSetChanged() {
                    super.notifyDataSetChanged();
                    if (emptyView != null) {
                        emptyView.showProgress(storiesList != null && storiesList.isLoading());
                    }
                }
            };
            this.listView.setAdapter(adapter);

            this.progressView = new FlickerLoadingView(context) {

                @Override
                public int getColumnsCount() {
                    return columnsCount;
                }

                @Override
                public int getViewType() {
                    setIsSingleCell(false);
                    return FlickerLoadingView.STORIES_TYPE;
                }

                private final Paint backgroundPaint = new Paint();
                @Override
                protected void onDraw(Canvas canvas) {
                    backgroundPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider));
                    canvas.drawRect(0, 0, getMeasuredWidth(), getMeasuredHeight(), backgroundPaint);
                    super.onDraw(canvas);
                }
            };
            this.progressView.showDate(false);

            this.emptyView = new StickerEmptyView(context, this.progressView, StickerEmptyView.STICKER_TYPE_SEARCH);
            this.emptyView.setVisibility(View.GONE);
            this.emptyView.setAnimateLayoutChange(true);
            addView(this.emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            this.emptyView.setOnTouchListener((v, event) -> true);
            this.emptyView.showProgress(true, false);
            this.emptyView.stickerView.setVisibility(View.GONE);
            this.emptyView.title.setText(getString(R.string.ProfileBotPreviewEmptyTitle));
            this.emptyView.subtitle.setText(formatPluralString("ProfileBotPreviewEmptyText", MessagesController.getInstance(currentAccount).config.botPreviewMediasMax.get()));
            this.emptyView.button.setText(getString(R.string.ProfileBotPreviewEmptyButton), false);
            this.emptyView.button.setVisibility(View.VISIBLE);
            this.emptyView.button.setOnClickListener(v -> {
                createStory(list == null ? "" : list.lang_code);
            });
            this.emptyViewOr = new TextView(context) {
                private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override
                protected void dispatchDraw(Canvas canvas) {
                    final int cy = getHeight() / 2 + dp(1);
                    final int h = Math.max(1, dp(.66f));
                    Layout layout = getLayout();
                    if (layout != null) {
                        paint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider), .45f));
                        canvas.drawRect(0, cy - h / 2f, (getWidth() - (layout.getLineWidth(0) + dp(16))) / 2f, cy + h / 2f, paint);
                        canvas.drawRect((getWidth() + layout.getLineWidth(0) + dp(16)) / 2f, cy - h / 2f, getWidth(), cy + h / 2f, paint);
                    }
                    super.dispatchDraw(canvas);
                }
            };
            ThemeBind.textColor(this.emptyViewOr, Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
            this.emptyViewOr.setText(LocaleController.getString(R.string.ProfileBotOr));
            this.emptyViewOr.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            this.emptyViewOr.setTextAlignment(TEXT_ALIGNMENT_CENTER);
            this.emptyViewOr.setGravity(Gravity.CENTER);
            this.emptyViewOr.setTypeface(AndroidUtilities.bold());
            this.emptyView.linearLayout.addView(this.emptyViewOr, LayoutHelper.createLinear(165, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 17, 0, 12));
            this.emptyViewButton2 = new ButtonWithCounterView(context, false, resourcesProvider);
            this.emptyViewButton2.setMinWidth(dp(200));
            this.emptyView.linearLayout.addView(this.emptyViewButton2, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 44, Gravity.CENTER));

            this.emptyView.addView(this.progressView, 0,  LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

            this.listView.setEmptyView(this.emptyView);
            this.listView.setAnimateEmptyView(true, RecyclerListView.EMPTY_VIEW_ANIMATION_TYPE_ALPHA);

            this.scrollHelper = new RecyclerAnimationScrollHelper(this.listView, this.layoutManager);
            this.reorder = new ItemTouchHelper(new ItemTouchHelper.Callback() {
                @Override
                public boolean isLongPressDragEnabled() {
                    return isActionModeShowed();
                }

                @Override
                public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                    if (isActionModeShowed() && adapter.canReorder(viewHolder.getAdapterPosition())) {
                        listView.setItemAnimator(itemAnimator);
                        return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN | ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT, 0);
                    } else {
                        return makeMovementFlags(0, 0);
                    }
                }

                @Override
                public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
                    if (!adapter.canReorder(viewHolder.getAdapterPosition()) || !adapter.canReorder(target.getAdapterPosition())) {
                        return false;
                    }
                    adapter.swapElements(viewHolder.getAdapterPosition(), target.getAdapterPosition());
                    return true;
                }

                @Override
                public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {

                }

                @Override
                public void onSelectedChanged(RecyclerView.ViewHolder viewHolder, int actionState) {
                    if (viewHolder != null) {
                        listView.hideSelector(false);
                    }
                    if (actionState == ItemTouchHelper.ACTION_STATE_IDLE) {
                        adapter.reorderDone();
                        listView.setItemAnimator(null);
                    } else {
                        listView.cancelClickRunnables(false);
                        if (viewHolder != null) {
                            viewHolder.itemView.setPressed(true);
                        }
                    }
                    super.onSelectedChanged(viewHolder, actionState);
                }

                @Override
                public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                    super.clearView(recyclerView, viewHolder);
                    viewHolder.itemView.setPressed(false);
                }
            });
            this.reorder.attachToRecyclerView(listView);

            // after the list's item listeners: a pinch takes the touch from them once it is told from a scroll
            final GridZoom gridZoomHost = new GridZoom();
            this.gridZoom = new GridZoomController(listView, gridZoomHost, GRID_COLUMNS);
            this.listView.setGridZoom(gridZoom, new GridZoomRenderer(listView, gridZoom, gridZoomHost));
            this.listView.addOnItemTouchListener(gridZoom.getGesture());

            this.footer = new FooterView(context, resourcesProvider);
            addView(this.footer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            listView.setPadding(listView.getPaddingLeft(), listView.topPadding, listView.getPaddingRight(), dp(42) + footer.getMeasuredHeight());
        }

        public void updateSelection(boolean animated) {
            for (int i = 0; i < listView.getChildCount(); ++i) {
                View child = listView.getChildAt(i);
                if (child instanceof SharedPhotoVideoCell2) {
                    SharedPhotoVideoCell2 cell = (SharedPhotoVideoCell2) child;
                    cell.setChecked(BotPreviewsEditContainer.this.isSelected(cell.getMessageObject()), animated);
                }
            }
        }

        public class StoriesAdapter extends RecyclerListView.FastScrollAdapter {

            private final Context context;
            private final ArrayList<StoriesController.UploadingStory> uploadingStories = new ArrayList<>();
            @Nullable
            public StoriesController.StoriesList storiesList;

            public StoriesAdapter(Context context) {
                this.context = context;
                checkColumns();
            }

            public void setList(StoriesController.StoriesList list) {
                this.storiesList = list;
                checkColumns();
                notifyDataSetChanged();
            }

            private void checkColumns() {
                if (storiesList == null) {
                    return;
                }
                if ((!storiesColumnsCountSet || allowStoriesSingleColumn && getItemCount() > 1) && getItemCount() > 0) {
                    if (getItemCount() < 5) {
                        columnsCount = Math.max(1, getItemCount());
                        allowStoriesSingleColumn = columnsCount == 1;
                    } else if (allowStoriesSingleColumn || columnsCount == 1) {
                        allowStoriesSingleColumn = false;
                        columnsCount = Utilities.clamp(SharedConfig.storiesColumnsCount, 6, 2);
                    }
                    if (gridZoom != null) {
                        // the zoom's counts are of the grid it started with
                        gridZoom.cancel();
                    }
                    layoutManager.setSpanCount(columnsCount);
                    storiesColumnsCountSet = true;
                }
            }

            @Override
            public void notifyDataSetChanged() {
                if (storiesList instanceof StoriesController.BotPreviewsList) {
                    StoriesController.BotPreviewsList botList = (StoriesController.BotPreviewsList) storiesList;
                    uploadingStories.clear();
                    ArrayList<StoriesController.UploadingStory> list = MessagesController.getInstance(storiesList.currentAccount).getStoriesController().getUploadingStories(bot_id);
                    if (list != null) {
                        for (int i = 0; i < list.size(); ++i) {
                            StoriesController.UploadingStory story = list.get(i);
                            if (story.entry != null && !story.entry.isEdit && TextUtils.equals(story.entry.botLang, botList.lang_code)) {
                                uploadingStories.add(story);
                            }
                        }
                    }
                }
                super.notifyDataSetChanged();
                checkColumns();
                updateFooter();
            }

            @Override
            public int getItemCount() {
                if (storiesList == null) {
                    return 0;
                }
                return uploadingStories.size() + storiesList.getCount();
            }

            @Override
            public int getTotalItemsCount() {
                return getItemCount();
            }

            @Override
            public boolean isEnabled(RecyclerView.ViewHolder holder) {
                return false;
            }

            private SharedPhotoVideoCell2.SharedResources sharedResources;

            FlickerLoadingView globalGradientView;
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
                if (sharedResources == null) {
                    sharedResources = new SharedPhotoVideoCell2.SharedResources(parent.getContext(), resourcesProvider);
                }
                SharedPhotoVideoCell2 cell = new SharedPhotoVideoCell2(context, sharedResources, currentAccount);
                // the gaps are the list's (see the decoration)
                cell.setSpaced(true);
                cell.setCheck2();
                cell.setGradientView(globalGradientView);
                cell.isStory = true;
                return new RecyclerListView.Holder(cell);
            }


            private int columnsCount() {
                return columnsCount;
            }

            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                if (storiesList == null) {
                    return;
                }
                int viewType = holder.getItemViewType();
                if (!(holder.itemView instanceof SharedPhotoVideoCell2)) return;
                SharedPhotoVideoCell2 cell = (SharedPhotoVideoCell2) holder.itemView;
                cell.isStory = true;
                if (position >= 0 && position < uploadingStories.size()) {
                    StoriesController.UploadingStory uploadingStory = uploadingStories.get(position);
                    cell.isStoryPinned = false;
                    if (uploadingStory.sharedMessageObject == null) {
                        final TL_stories.TL_storyItem storyItem = new TL_stories.TL_storyItem();
                        storyItem.id = storyItem.messageId = Long.hashCode(uploadingStory.random_id);
                        storyItem.attachPath = uploadingStory.firstFramePath;
                        uploadingStory.sharedMessageObject = new MessageObject(storiesList.currentAccount, storyItem) {
                            @Override
                            public float getProgress() {
                                return uploadingStory.progress;
                            }
                        };
                        uploadingStory.sharedMessageObject.uploadingStory = uploadingStory;
                    }
                    cell.setMessageObject(uploadingStory.sharedMessageObject, columnsCount());
                    cell.isStory = true;
                    cell.setReorder(false);
                    cell.setChecked(false, false);
                    return;
                }
                position -= uploadingStories.size();
                if (position < 0 || position >= storiesList.messageObjects.size()) {
                    cell.isStoryPinned = false;
                    cell.setMessageObject(null, columnsCount());
                    cell.isStory = true;
                    return;
                }
                MessageObject messageObject = storiesList.messageObjects.get(position);
                cell.isStoryPinned = messageObject != null && storiesList.isPinned(messageObject.getId());
                cell.setReorder(true);
                cell.setMessageObject(messageObject, columnsCount());
                if (isActionModeShowed() && messageObject != null) {
                    cell.setChecked(BotPreviewsEditContainer.this.isSelected(messageObject), true);
                } else {
                    cell.setChecked(false, false);
                }
            }

            public void load(boolean force) {
                if (storiesList == null) {
                    return;
                }

                final int columnCount = columnsCount();
                final int count = Math.min(100, Math.max(1, columnCount / 2) * columnCount * columnCount);
                storiesList.load(force, count);
            }

            @Override
            public int getItemViewType(int i) {
                return 19;
            }

            @Override
            public String getLetter(int position) {
                if (storiesList == null) {
                    return null;
                }
                if (position < 0 || position >= storiesList.messageObjects.size()) {
                    return null;
                }
                MessageObject messageObject = storiesList.messageObjects.get(position);
                if (messageObject == null || messageObject.storyItem == null) {
                    return null;
                }
                return LocaleController.formatYearMont(messageObject.storyItem.date, true);
            }

            @Override
            public void onFastScrollSingleTap() {

            }

            public boolean canReorder(int position) {
                if (storiesList == null) return false;
                if (storiesList instanceof StoriesController.BotPreviewsList) {
                    TLGen_User user = MessagesController.getInstance(currentAccount).getUser(bot_id);
                    return user != null && user.bot && user.bot_has_main_app && user.bot_can_edit;
                }
                if (position < 0 || position >= storiesList.messageObjects.size()) return false;
                MessageObject messageObject = storiesList.messageObjects.get(position);
                return storiesList.isPinned(messageObject.getId());
            }

            public ArrayList<Integer> lastPinnedIds = new ArrayList<>();
            public boolean applyingReorder;

            public boolean swapElements(int fromPosition, int toPosition) {
                if (storiesList == null) return false;
                if (fromPosition < 0 || fromPosition >= storiesList.messageObjects.size()) return false;
                if (toPosition < 0 || toPosition >= storiesList.messageObjects.size()) return false;

                ArrayList<Integer> pinnedIds;
                if (storiesList instanceof StoriesController.BotPreviewsList) {
                    pinnedIds = new ArrayList<>();
                    for (int i = 0; i < storiesList.messageObjects.size(); ++i) {
                        pinnedIds.add(storiesList.messageObjects.get(i).getId());
                    }
                } else {
                    pinnedIds = new ArrayList<>(storiesList.pinnedIds);
                }

                if (!applyingReorder) {
                    lastPinnedIds.clear();
                    lastPinnedIds.addAll(pinnedIds);
                    applyingReorder = true;
                }

                MessageObject from = storiesList.messageObjects.get(fromPosition);
                MessageObject to = storiesList.messageObjects.get(toPosition);

                pinnedIds.remove((Object) from.getId());
                pinnedIds.add(Utilities.clamp(toPosition, pinnedIds.size(), 0), from.getId());

                storiesList.updatePinnedOrder(pinnedIds, false);

                notifyItemMoved(fromPosition, toPosition);

                return true;
            }

            public void reorderDone() {
                if (storiesList == null) return;
                if (!applyingReorder) return;

                ArrayList<Integer> ids;
                if (storiesList instanceof StoriesController.BotPreviewsList) {
                    ids = new ArrayList<>();
                    for (int i = 0; i < storiesList.messageObjects.size(); ++i) {
                        ids.add(storiesList.messageObjects.get(i).getId());
                    }
                } else {
                    ids = storiesList.pinnedIds;
                }

                boolean changed = lastPinnedIds.size() != ids.size();
                if (!changed) {
                    for (int i = 0; i < lastPinnedIds.size(); ++i) {
                        if (lastPinnedIds.get(i) != ids.get(i)) {
                            changed = true;
                            break;
                        }
                    }
                }

                if (changed) {
                    storiesList.updatePinnedOrder(ids, true);
                }

                applyingReorder = false;
            }

            @Override
            public void getPositionForScrollProgress(RecyclerListView listView, float progress, int[] position) {
                // a row is a cell and the gap under it
                int viewHeight = listView.getChildAt(0).getMeasuredHeight() + gridSpacing.getGap();
                int columnsCount = columnsCount();
                int totalHeight = (int) (Math.ceil(getTotalItemsCount() / (float) columnsCount) * viewHeight);
                int listHeight =  listView.getMeasuredHeight() - listView.getPaddingTop();
                if (viewHeight == 0) {
                    position[0] = position[1] = 0;
                    return;
                }
                position[0] = (int) ((progress * (totalHeight - listHeight)) / viewHeight) * columnsCount;
                position[1] = (int) (progress * (totalHeight - listHeight)) % viewHeight;
            }
        }

        /** The list's sides at the count it is laid out at (see GridSpacing): the cells and the gaps are exact. */
        private void updateGridPadding(int width) {
            if (width <= 0) {
                return;
            }
            gridSpacing.update(width, dp(2), layoutManager.getSpanCount(), dp(2));
            final int left = gridSpacing.getPaddingLeft(), right = gridSpacing.getPaddingRight();
            if (listView.getPaddingLeft() != left || listView.getPaddingRight() != right) {
                listView.setPadding(left, listView.getPaddingTop(), right, listView.getPaddingBottom());
            }
        }

        /** The first row's outer corners of a cell: the cell rounds them itself, except while zooming (the zoom draws them). */
        private void updateCellCorners(SharedPhotoVideoCell2 cell) {
            if (gridZoom != null && gridZoom.isActive()) {
                cell.isTop = cell.isFirst = cell.isLast = false;
                return;
            }
            final int position = listView.getChildAdapterPosition(cell), spanCount = layoutManager.getSpanCount();
            cell.isTop = position >= 0 && position < spanCount;
            cell.isFirst = position % spanCount == 0;
            cell.isLast = position % spanCount == spanCount - 1;
        }

        private void updateCellsCorners() {
            for (int i = 0, count = listView.getChildCount(); i < count; i++) {
                final View child = listView.getChildAt(i);
                if (child instanceof SharedPhotoVideoCell2) {
                    updateCellCorners((SharedPhotoVideoCell2) child);
                    child.invalidate();
                }
            }
        }

        /** The pinch zoom of the grid; the count it ends at is the grids' resting count (and the stories' setting). */
        private final class GridZoom implements GridZoomController.Host, GridZoomRenderer.Host {

            private final GridSpacing spacing = new GridSpacing();

            @Override
            public boolean canZoom(float x, float y) {
                return list != null && getParent() != null && viewPager.getCurrentView() == BotPreviewsEditLangContainer.this
                    && !isActionModeShowed() && !allowStoriesSingleColumn && adapter.getItemCount() > 0
                    && !listView.getFastScroll().isPressed()
                    && y >= listView.getPaddingTop() - dp(2);
            }

            @Override
            public void fillModel(@NonNull GridZoomModel model) {
                model.setContent(false, 0, adapter.getItemCount(), 0, listView.getPaddingBottom());
                final int width = listView.getWidth();
                for (int columns : model.getCounts()) {
                    spacing.update(width, dp(2), columns, dp(2));
                    final int cell = spacing.getCellSize();
                    // as SharedPhotoVideoCell2 measures a story
                    model.setColumnState(columns, cell, (int) (1.25f * cell), spacing.getGap(), spacing.getPaddingLeft(), spacing.getContentWidth(), 0);
                }
            }

            @Override
            public int getLayoutColumns() {
                return layoutManager.getSpanCount();
            }

            @Override
            public int keyOf(@NonNull View child) {
                if (!(child instanceof SharedPhotoVideoCell2) || !(child.getLayoutParams() instanceof RecyclerView.LayoutParams)) {
                    return GridZoomModel.KEY_NONE;
                }
                // the position as of the data now (a change moves cells before it rebinds them), not what it is bound to
                final int position = listView.getChildAdapterPosition(child);
                return position == RecyclerView.NO_POSITION ? GridZoomModel.KEY_NONE : position;
            }

            @Override
            public void drawChild(@NonNull Canvas canvas, @NonNull View child, long drawingTime) {
                listView.drawChild(canvas, child, drawingTime);
            }

            @Override
            public int getFirstRowCornerRadius() {
                // as SharedPhotoVideoCell2 rounds the first row
                return dp(18);
            }

            @Nullable
            @Override
            public Object identityOf(int key) {
                if (key < 0) {
                    return null;
                }
                if (key < adapter.uploadingStories.size()) {
                    return adapter.uploadingStories.get(key);
                }
                final int index = key - adapter.uploadingStories.size();
                return adapter.storiesList != null && index < adapter.storiesList.messageObjects.size() ? adapter.storiesList.messageObjects.get(index) : null;
            }

            @Override
            public int findKey(@NonNull Object identity) {
                final int uploading = adapter.uploadingStories.indexOf(identity);
                if (uploading >= 0) {
                    return uploading;
                }
                if (identity instanceof MessageObject && adapter.storiesList != null) {
                    final MessageObject message = (MessageObject) identity;
                    final ArrayList<MessageObject> messages = adapter.storiesList.messageObjects;
                    for (int i = 0, count = messages.size(); i < count; i++) {
                        final MessageObject m = messages.get(i);
                        if (m == message || m.getId() == message.getId()) {
                            return adapter.uploadingStories.size() + i;
                        }
                    }
                }
                return GridZoomModel.KEY_NONE;
            }

            @Override
            public boolean isCellsTopFixed() {
                return !isPinnedToTop();
            }

            @Override
            public float getMaxCellsTop() {
                return listView.getPaddingTop();
            }

            @Override
            public void applyColumns(int columns, float cellsTop, int key, float keyTop) {
                layoutManager.setSpanCount(columns);
                updateGridPadding(listView.getWidth());
                listView.invalidateItemDecorations();
                final int position = key >= 0 ? key : 0;
                final float top = key >= 0 ? keyTop : cellsTop;
                layoutManager.scrollToPositionWithOffset(position, Math.round(top) - listView.getPaddingTop());
            }

            @Override
            public void cancelClicks() {
                listView.cancelClickRunnables(true);
            }

            @Override
            public void onZoomStart() {
                updateCellsCorners();
                listView.invalidate();
            }

            @Override
            public void onZoomFrame() {
                listView.updateGridZoomScales();
            }

            @Override
            public void onZoomEnd(int columns, boolean changed) {
                if (changed) {
                    setColumnsCount = columnsCount = columns;
                    SharedConfig.setStoriesColumnsCount(columns);
                }
                listView.updateGridZoomScales();
                // the cells take the count's marks
                AndroidUtilities.updateVisibleRows(listView);
                // now, not at the next layout: the last one ran with the zoom still on, the next frame draws the cells themselves
                updateCellsCorners();
                listView.invalidate();
            }

            @Override
            public void onListReleased() {
            }
        }

        public class FooterView extends LinearLayout {

            private final TextView textView;
            private final ButtonWithCounterView buttonView;
            private final TextView orTextView;
            private final ButtonWithCounterView button2View;

            public FooterView(Context context, Theme.ResourcesProvider resourcesProvider) {
                super(context);

                setPadding(dp(24), dp(21), dp(24), dp(21));
                setOrientation(VERTICAL);

                textView = new TextView(context);
                ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
                textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                textView.setGravity(Gravity.CENTER);
                textView.setTextAlignment(TEXT_ALIGNMENT_CENTER);
                addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 19));

                buttonView = new ButtonWithCounterView(context, resourcesProvider) {
                    @Override
                    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                    }
                };
                buttonView.setMinWidth(dp(200));
                buttonView.setText(LocaleController.getString(R.string.ProfileBotAddPreview), false);
                addView(buttonView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 44, Gravity.CENTER));

                orTextView = new TextView(context) {
                    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    @Override
                    protected void dispatchDraw(Canvas canvas) {
                        final int cy = getHeight() / 2 + dp(1);
                        final int h = Math.max(1, dp(.66f));
                        Layout layout = getLayout();
                        if (layout != null) {
                            paint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider), .45f));
                            canvas.drawRect(0, cy - h / 2f, (getWidth() - (layout.getLineWidth(0) + dp(16))) / 2f, cy + h / 2f, paint);
                            canvas.drawRect((getWidth() + layout.getLineWidth(0) + dp(16)) / 2f, cy - h / 2f, getWidth(), cy + h / 2f, paint);
                        }
                        super.dispatchDraw(canvas);
                    }
                };
                ThemeBind.textColor(orTextView, Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
                orTextView.setText(LocaleController.getString(R.string.ProfileBotOr));
                orTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                orTextView.setTextAlignment(TEXT_ALIGNMENT_CENTER);
                orTextView.setGravity(Gravity.CENTER);
                orTextView.setTypeface(AndroidUtilities.bold());
                addView(orTextView, LayoutHelper.createLinear(165, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 17, 0, 12));

                button2View = new ButtonWithCounterView(context, false, resourcesProvider);
                button2View.setMinWidth(dp(200));
                addView(button2View, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 44, Gravity.CENTER));
            }

            public void set(
                CharSequence text,
                CharSequence buttonText, Runnable buttonListener
            ) {
                set(text, buttonText, buttonListener, null, null);
            }

            public void set(
                CharSequence text,
                CharSequence buttonText, Runnable buttonListener,
                CharSequence button2Text, Runnable button2Listener
            ) {
                textView.setText(text);
                buttonView.setText(buttonText, false);
                buttonView.setOnClickListener(v -> buttonListener.run());
                if (button2Text == null) {
                    orTextView.setVisibility(View.GONE);
                    button2View.setVisibility(View.GONE);
                } else {
                    orTextView.setVisibility(View.VISIBLE);
                    button2View.setVisibility(View.VISIBLE);
                    button2View.setText(button2Text, false);
                    button2View.setOnClickListener(v -> button2Listener.run());
                }
            }
        }

    }

    private static class ChooseLanguageSheet extends BottomSheetWithRecyclerListView {

        private final int currentAccount;
        private final CharSequence title;
        private UniversalAdapter adapter;

        private FrameLayout searchContainer;
        private ImageView searchImageView;
        private EditTextBoldCursor searchEditText;

        public ChooseLanguageSheet(BaseFragment fragment, CharSequence title, Utilities.Callback<String> whenSelected) {
            super(fragment, true, false, false, fragment.getResourceProvider());

            searchContainer = new FrameLayout(getContext());
            searchImageView = new ImageView(getContext());

            this.currentAccount = fragment.getCurrentAccount();
            this.title = title;
            updateTitle();
            topPadding = .6f;
            setShowHandle(true);
            handleOffset = true;
            fixNavigationBar();
            setSlidingActionBar();

            recyclerListView.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, 0);
            recyclerListView.setOnItemClickListener((view, position) -> {
                if (adapter == null) return;
                position -= 1;
                UItem item = adapter.getItem(position);
                if (item != null && item.object instanceof TranslateController.Language) {
                    whenSelected.run(((TranslateController.Language) item.object).code);
                    dismiss();
                }
            });
        }

        @Override
        protected CharSequence getTitle() {
            return title;
        }

        @Override
        protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
            adapter = new UniversalAdapter(listView, getContext(), currentAccount, 0, this::fillItems, resourcesProvider);
            adapter.setApplyBackground(false);
            return adapter;
        }

        private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            ArrayList<TranslateController.Language> languages = TranslateController.getLanguages();
            for (TranslateController.Language lng : languages) {
                items.add(LanguageView.Factory.of(lng));
            }
        }

        public static class LanguageView extends LinearLayout {

            private final TextView title;
            private final TextView subtitle;

            public LanguageView(Context context) {
                super(context);

                setPadding(dp(22), 0, dp(22), 0);
                setOrientation(VERTICAL);

                title = new TextView(context);
                title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                ThemeBind.textColor(title, Theme.key_dialogTextBlack);
                title.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
                addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 0, 7, 0, 0));

                subtitle = new TextView(context);
                subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                ThemeBind.textColor(subtitle, Theme.key_dialogTextGray2);
                subtitle.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
                addView(subtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 0, 4, 0, 0));
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(
                    MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(dp(56), MeasureSpec.EXACTLY)
                );
            }

            private boolean needDivider;
            public void set(TranslateController.Language lng, boolean divider) {
                title.setText(lng.displayName);
                subtitle.setText(lng.ownDisplayName);

                if (needDivider != divider) invalidate();
                setWillNotDraw(!(needDivider = divider));
            }

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                if (needDivider) {
                    canvas.drawRect(getPaddingLeft(), getHeight() - 1, getWidth(), getHeight(), Theme.dividerPaint);
                }
            }

            public static class Factory extends UItem.UItemFactory<LanguageView> {
                static { setup(new Factory()); }
                @Override
                public LanguageView createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
                    return new LanguageView(context);
                }
                @Override
                public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
                    ((LanguageView) view).set((TranslateController.Language) item.object, divider);
                }
                public static UItem of(TranslateController.Language l) {
                    UItem item = UItem.ofFactory(LanguageView.Factory.class);
                    item.object = l;
                    return item;
                }
            }
        }
    }

    @Override
    public void updateColors() {
        try {
            setBackgroundColor(Theme.blendOver( Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider), Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider), 0.04f) ));
            invalidate();
    
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}
