package org.telegram.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_feed;
import org.telegram.ui.Cells.FeedPromptCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.TranslateAlert2;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.HashSet;

/**
 * [NEWS-SETTINGS] News Settings: interests, Added's sources, For you's translation and hidden channels, all on the server.
 * The page edits NewsSettings (the server's settings, in memory) and shows them loading until the server sends
 * them; as it closes, what changed is saved (interests with
 * feed.setInterestCategories, sources through feed.getFeed, translation with feed.setForYouSettings), and the feed's
 * "Settings saved" waits for all of them.
 */
public class NewsSettingsActivity extends UniversalFragment implements NotificationCenter.NotificationCenterDelegate {

    public interface Delegate {
        /** The page closed with a change: the feed shows it at once. */
        void onNewsSettingsChanged();
        /** Every change reached the server; sources: Added's sources were among them. */
        default void onNewsSettingsSaved(boolean sources) {}
    }

    private static final int ID_ARCHIVE = 1, ID_TRANSLATE = 2, ID_HIDDEN_PAGE = 3;
    private static final int ID_INTEREST = 1000, ID_FOLDER = 2000, ID_LANGUAGE = 3000;


    /** the gap between islands without a caption */
    private static final int ISLAND_GAP = 14;

    private final Delegate delegate;
    private boolean changed, sourcesChanged, forYouChanged;

    private final ArrayList<TL_feed.InterestCategory> categories = new ArrayList<>();
    private final HashSet<Integer> interests = new HashSet<>(), savedInterests = new HashSet<>();
    private boolean categoriesLoaded;
    private final ArrayList<MessagesController.DialogFilter> folders = new ArrayList<>();
    private final HashSet<Integer> shownFolders = new HashSet<>();
    private final ArrayList<String> languages = new ArrayList<>();
    private org.telegram.ui.Components.TranslateAlert3.Header translateHeader;
    private final HashSet<String> skipped = new HashSet<>();
    /** hidden channels: the server's count */
    private int hiddenCount;

    public NewsSettingsActivity(Delegate delegate) {
        this.delegate = delegate;
    }

    @Override
    public boolean onFragmentCreate() {
        folders.addAll(NewsSettings.foldersWithChannels(currentAccount));
        if (folders.isEmpty()) {
            // no folder holds a channel yet: all folders are listed
            for (MessagesController.DialogFilter filter : getMessagesController().getDialogFilters()) {
                if (filter != null && !filter.isDefault() && !filter.locked) folders.add(filter);
            }
        }
        // the server's filter_ids; none means every channel: every folder ticked
        HashSet<Integer> filter = NewsSettings.getShownFolders(currentAccount);
        for (MessagesController.DialogFilter folder : folders) {
            if (filter.isEmpty() || filter.contains(folder.id)) shownFolders.add(folder.id);
        }
        HashSet<String> skip = NewsSettings.getSkippedLanguages(currentAccount);
        if (skip != null) skipped.addAll(skip);
        else skipped.addAll(NewsSettings.defaultSkippedLanguages(currentAccount));
        loadHiddenCount();
        // opened without News too (the tab's long press): the server's settings replace the cached ones
        NewsSettings.load(currentAccount);
        loadCategories();
        getNotificationCenter().addObserver(this, NotificationCenter.newsSettingsUpdated);
        return super.onFragmentCreate();
    }

    /** [NEWS-SETTINGS] Another session changed the settings: the page shows them, except what was changed here. */
    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id != NotificationCenter.newsSettingsUpdated) return;
        if (!sourcesChanged) {
            shownFolders.clear();
            HashSet<Integer> filter = NewsSettings.getShownFolders(currentAccount);
            for (MessagesController.DialogFilter folder : folders) {
                if (filter.isEmpty() || filter.contains(folder.id)) shownFolders.add(folder.id);
            }
        }
        if (!forYouChanged) {
            skipped.clear();
            HashSet<String> skip = NewsSettings.getSkippedLanguages(currentAccount);
            if (skip != null) skipped.addAll(skip);
            else skipped.addAll(NewsSettings.defaultSkippedLanguages(currentAccount));
        }
        if (listView != null) listView.adapter.update(true);
    }

    private void loadHiddenCount() {
        TL_feed.TL_feed_getHiddenChannels req = new TL_feed.TL_feed_getHiddenChannels();
        req.limit = 1;
        getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (!(response instanceof TL_feed.HiddenChannels)) return;
            int count = ((TL_feed.HiddenChannels) response).count;
            if (count == 0) NewsSettings.setHiddenChannels(currentAccount, new ArrayList<>());
            if (count == hiddenCount) return;
            hiddenCount = count;
            if (listView != null) listView.adapter.update(true);
        }));
    }

    private void loadCategories() {
        getConnectionsManager().sendRequest(new TL_feed.TL_feed_getInterestCategories(), (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (!(response instanceof TL_feed.TL_interestCategories)) return;
            TL_feed.TL_interestCategories result = (TL_feed.TL_interestCategories) response;
            ArrayList<TL_feed.InterestCategory> ordered = NewsSettings.orderInterests(result.categories);
            HashSet<Integer> selected = new HashSet<>(result.selected);
            boolean sameList = sameIds(ordered, categories);
            boolean untouched = interests.equals(savedInterests);
            if (sameList && categoriesLoaded && (!untouched || selected.equals(savedInterests))) return;
            categories.clear();
            categories.addAll(ordered);
            if (untouched) {
                interests.clear();
                interests.addAll(selected);
            }
            savedInterests.clear();
            savedInterests.addAll(selected);
            categoriesLoaded = true;
            if (listView != null) listView.adapter.update(true);
        }));
    }

    private static boolean sameIds(ArrayList<TL_feed.InterestCategory> a, ArrayList<TL_feed.InterestCategory> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).id != b.get(i).id || !android.text.TextUtils.equals(a.get(i).title, b.get(i).title)) return false;
        }
        return true;
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        return fragmentView;
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.NewsSettings);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader(getString(R.string.NewsSettingsInterests)));
        if (!categoriesLoaded) {
            // nothing cached yet: a placeholder of the chips' height
            items.add(UItem.asSpace(AndroidUtilities.dp(12 + 34 * 2 + 28 + 13)));
        } else {
            FeedPromptCell.Prompt block = chipBlock("interests");
            for (TL_feed.InterestCategory category : categories) {
                FeedPromptCell.ChipSpec chip = new FeedPromptCell.ChipSpec(String.valueOf(category.id), category.title, category.emoji);
                chip.emojiDocumentId = category.emoji_document_id;
                block.chips.add(chip);
                if (interests.contains(category.id)) block.selected.add(chip.id);
            }
            block.onChip = id -> {
                int categoryId = Integer.parseInt(id);
                if (!interests.remove(categoryId)) interests.add(categoryId);
                changed();
            };
            items.add(FeedPromptCell.Factory.of(block));
        }
        items.add(UItem.asShadow(getString(R.string.NewsSettingsInterestsInfo)));

        // [NEWS-TRANSLATE] translating For you is Premium's: without it the island isn't shown
        final boolean premium = getUserConfig().isPremium();
        boolean translate = premium && NewsSettings.isTranslateEnabled(currentAccount);
        languages.clear();
        languages.addAll(NewsActivity.translateLanguages(currentAccount));
        if (premium) {
            // the island's header with the translate sheet's language selector
            items.add(UItem.asCustom(translateHeader()));
            items.add(UItem.asCheck(ID_TRANSLATE, getString(R.string.NewsSettingsTranslatePosts)).setChecked(translate));
            items.add(UItem.asSpace(AndroidUtilities.dp(ISLAND_GAP)));
        }
        if (translate) {
            items.add(UItem.asHeader(getString(R.string.NewsTranslateSkip)));
            FeedPromptCell.Prompt block = chipBlock("languages");
            NewsActivity.addDontTranslateChips(block, currentAccount, skipped);
            block.onChip = code -> {
                if (code.equals(NewsTranslator.target(currentAccount))) return;
                if (NewsActivity.CHIP_MORE.equals(code)) {
                    NewsLanguageMenu.showMulti(this, FeedPromptCell.lastChip, NewsTranslator.target(currentAccount), skipped, set -> {
                        skipped.clear();
                        skipped.addAll(set);
                        NewsSettings.setSkippedLanguages(currentAccount, skipped);
                        forYouChanged = true;
                        changed();
                    });
                    return;
                }
                if (!skipped.remove(code)) skipped.add(code);
                NewsSettings.setSkippedLanguages(currentAccount, skipped);
                forYouChanged = true;
                changed();
            };
            items.add(FeedPromptCell.Factory.of(block));
            items.add(UItem.asSpace(AndroidUtilities.dp(ISLAND_GAP)));
        }

        items.add(UItem.asCheck(ID_ARCHIVE, getString(R.string.NewsSettingsIncludeArchive)).setChecked(NewsSettings.includesArchive(currentAccount)));
        items.add(UItem.asShadow(getString(R.string.NewsSettingsIncludeArchiveInfo)));

        if (!folders.isEmpty()) {
            items.add(UItem.asHeader(getString(R.string.NewsSettingsFolders)));
            FeedPromptCell.Prompt block = chipBlock("folders");
            for (MessagesController.DialogFilter folder : folders) {
                block.chips.add(new FeedPromptCell.ChipSpec(String.valueOf(folder.id), folder.name, null));
                if (shownFolders.contains(folder.id)) block.selected.add(String.valueOf(folder.id));
            }
            block.onChip = id -> {
                int folderId = Integer.parseInt(id);
                // the last folder stays: no folder at all would mean every channel
                if (shownFolders.contains(folderId) && shownFolders.size() == 1) return;
                if (!shownFolders.remove(folderId)) shownFolders.add(folderId);
                saveFolders();
                changed();
            };
            items.add(FeedPromptCell.Factory.of(block));
            items.add(UItem.asShadow(getString(R.string.NewsSettingsFoldersInfo)));
        }

        // shown only while something is hidden
        if (hiddenCount > 0) {
            items.add(UItem.asSettingsCell(ID_HIDDEN_PAGE, getString(R.string.NewsSettingsHidden), String.valueOf(hiddenCount)));
            items.add(UItem.asShadow(getString(R.string.NewsSettingsHiddenInfo)));
        }
    }

    private View translateHeader() {
        if (translateHeader == null) {
            translateHeader = new org.telegram.ui.Components.TranslateAlert3.Header(getContext(), getResourceProvider()) {
                @Override
                public void updateColors() {
                    super.updateColors();
                    text1View.setTextColor(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhiteBlueHeader, getResourceProvider()));
                }
            };
            for (android.widget.TextView tv : new android.widget.TextView[] {translateHeader.text1View, translateHeader.text2View}) {
                tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15);
                tv.setTypeface(AndroidUtilities.bold());
            }
            translateHeader.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(15), AndroidUtilities.dp(21), AndroidUtilities.dp(4));
            translateHeader.setLayoutParams(new android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        String target = NewsTranslator.target(currentAccount);
        String name = TranslateAlert2.appLanguageNameCapital(target);
        translateHeader.set(getString(R.string.NewsSettingsTranslateTo) + " ", name == null ? target : name, null,
            v -> showTargetLanguages(translateHeader.layout2), false, null, null);
        translateHeader.updateColors();
        return translateHeader;
    }

    /** The target language menu, under the language selector lifted over the dim; a pick sets News's target. */
    private void showTargetLanguages(View anchor) {
        NewsLanguageMenu.showSingle(this, translateHeader != null ? translateHeader.layout2 : anchor, NewsTranslator.target(currentAccount), this::setTarget);
    }

    private void addLanguage(org.telegram.ui.Components.ItemOptions o, android.widget.LinearLayout list, boolean checked, CharSequence text, Runnable onClick) {
        final int textColorKey = org.telegram.ui.ActionBar.Theme.key_actionBarDefaultSubmenuItem;
        final int iconColorKey = org.telegram.ui.ActionBar.Theme.key_actionBarDefaultSubmenuItemIcon;
        org.telegram.ui.ActionBar.ActionBarMenuSubItem subItem = new org.telegram.ui.ActionBar.ActionBarMenuSubItem(getContext(), true, false, false, getResourceProvider());
        subItem.setPadding(AndroidUtilities.dp(18), 0, AndroidUtilities.dp(18), 0);
        subItem.setText(text);
        subItem.setChecked(checked);
        subItem.setColors(org.telegram.ui.ActionBar.Theme.getColor(textColorKey, getResourceProvider()), org.telegram.ui.ActionBar.Theme.getColor(iconColorKey, getResourceProvider()));
        subItem.setSelectorColor(org.telegram.ui.ActionBar.Theme.multAlpha(org.telegram.ui.ActionBar.Theme.getColor(textColorKey, getResourceProvider()), .12f));
        subItem.setOnClickListener(view -> {
            o.dismiss();
            if (!checked && onClick != null) onClick.run();
        });
        list.addView(subItem, org.telegram.ui.Components.LayoutHelper.createLinear(org.telegram.ui.Components.LayoutHelper.MATCH_PARENT, org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT));
    }

    private void setTarget(String code) {
        NewsSettings.setTranslateTarget(currentAccount, code);
        forYouChanged = true;
        changed();
    }

    private void saveFolders() {
        HashSet<Integer> offered = new HashSet<>();
        for (MessagesController.DialogFilter folder : folders) offered.add(folder.id);
        NewsSettings.setFolders(currentAccount, offered, shownFolders);
        sourcesChanged = true;
    }

    /** A block of the feed cards' chips for an island. */
    private static FeedPromptCell.Prompt chipBlock(String key) {
        FeedPromptCell.Prompt block = new FeedPromptCell.Prompt("settings_" + key, key);
        block.bare = true;
        return block;
    }

    private void changed() {
        changed = true;
        listView.adapter.update(true);
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        final int id = item.id;
        if (id == ID_HIDDEN_PAGE) {
            presentFragment(new NewsHiddenChannelsActivity(count -> {
                changed = true;
                pendingHiddenCount = count;
            }));
            return;
        }
        if (id == ID_ARCHIVE) {
            NewsSettings.setIncludesArchive(currentAccount, !NewsSettings.includesArchive(currentAccount));
            sourcesChanged = true;
        } else if (id == ID_TRANSLATE) {
            boolean enable = !NewsSettings.isTranslateEnabled(currentAccount);
            // turned on with no list on the server yet: it starts with the keyboards' languages
            if (enable && NewsSettings.getSkippedLanguages(currentAccount) == null) {
                skipped.clear();
                skipped.addAll(NewsSettings.defaultSkippedLanguages(currentAccount));
                NewsSettings.setSkippedLanguages(currentAccount, skipped);
            }
            NewsSettings.setTranslate(currentAccount, true, enable);
            forYouChanged = true;
        } else if (id >= ID_LANGUAGE && id < ID_LANGUAGE + languages.size()) {
            String code = languages.get(id - ID_LANGUAGE);
            if (!skipped.remove(code)) skipped.add(code);
            NewsSettings.setSkippedLanguages(currentAccount, skipped);
            forYouChanged = true;
        } else if (id >= ID_FOLDER && id < ID_FOLDER + folders.size()) {
            int folderId = folders.get(id - ID_FOLDER).id;
            if (shownFolders.contains(folderId) && shownFolders.size() == 1) return;
            if (!shownFolders.remove(folderId)) shownFolders.add(folderId);
            saveFolders();
        } else if (id >= ID_INTEREST && id < ID_INTEREST + categories.size()) {
            int categoryId = categories.get(id - ID_INTEREST).id;
            if (!interests.remove(categoryId)) interests.add(categoryId);
        } else {
            return;
        }
        changed = true;
        listView.adapter.update(true);
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    /** the hidden channels' count Hidden Channels left, shown once this page is back in view */
    private int pendingHiddenCount = -1;

    @Override
    public void onResume() {
        super.onResume();
        // back from Hidden Channels: the row follows once the page is in view
        final int now = pendingHiddenCount;
        pendingHiddenCount = -1;
        if (now < 0 || now == hiddenCount) return;
        AndroidUtilities.runOnUIThread(() -> {
            hiddenCount = now;
            if (listView != null) listView.adapter.update(true);
        }, now == 0 ? 320 : 0);
    }

    @Override
    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.newsSettingsUpdated);
        super.onFragmentDestroy();
        final boolean interestsChanged = categoriesLoaded && !interests.isEmpty() && !interests.equals(savedInterests);
        final boolean sources = sourcesChanged;
        final boolean anyChange = changed || interestsChanged;
        if (changed && delegate != null) delegate.onNewsSettingsChanged();
        // the changes go to the server as the page closes; "Settings saved" waits for every one of them
        final int account = currentAccount;
        final Delegate delegate = this.delegate;
        final int[] left = {1};
        final boolean[] failed = {false};
        final Utilities.Callback<Boolean> done = ok -> {
            if (!ok) failed[0] = true;
            if (--left[0] == 0 && !failed[0] && anyChange && delegate != null) delegate.onNewsSettingsSaved(sources);
        };
        if (interestsChanged) {
            left[0]++;
            TL_feed.TL_feed_setInterestCategories req = new TL_feed.TL_feed_setInterestCategories();
            req.category_ids.addAll(interests);
            ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> done.run(response instanceof TLRPC.TL_boolTrue)));
        }
        if (sources) {
            left[0]++;
            NewsSettings.saveSources(account, done);
        }
        if (forYouChanged) {
            left[0]++;
            NewsSettings.saveForYou(account, done);
        }
        done.run(true);
    }
}
