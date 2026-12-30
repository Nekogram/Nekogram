package org.telegram.ui.web;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.StickerEmptyView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.TimeZone;

public class HistoryFragment extends UniversalFragment {

    private final Runnable closeToTabs;
    private final Utilities.Callback<BrowserHistory.Entry> whenClicked;

    private ArrayList<BrowserHistory.Entry> history = BrowserHistory.getHistory(loadedHistory -> {
        history = loadedHistory;
        if (listView.isAttachedToWindow()) {
            listView.adapter.update(true);
        }
    });
    private final ArrayList<BrowserHistory.Entry> searchResults = new ArrayList<>();
    private boolean searchLoading;

    private String query;

    private ActionBarMenuItem searchItem;
    private StickerEmptyView emptyView;

    public HistoryFragment(Runnable closeToTabs, Utilities.Callback<BrowserHistory.Entry> whenClicked) {
        super();
        this.closeToTabs = closeToTabs;
        this.whenClicked = whenClicked;
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        ThemeBind.backgroundColor(fragmentView, Theme.key_windowBackgroundGray, getResourceProvider());
        listView.setSections();

        searchItem = simpleActionBar.createMenu().addItem(0, R.drawable.outline_header_search, getResourceProvider()).setIsSearchField(true).setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
            @Override
            public void onSearchExpand() {}

            @Override
            public void onSearchCollapse() {
                query = null;
                searchLoading = false;
                AndroidUtilities.cancelRunOnUIThread(applySearch);

                if (listView != null) {
                    listView.adapter.update(true);
                    listView.layoutManager.scrollToPositionWithOffset(0, 0);
                }

                emptyView.title.setText(getString(TextUtils.isEmpty(query) ? R.string.WebNoHistory : R.string.WebNoSearchedHistory));
            }

            @Override
            public void onTextChanged(EditText editText) {
                final boolean hadQuery = !TextUtils.isEmpty(query);
                final String query = editText.getText().toString();
                if (!TextUtils.equals(HistoryFragment.this.query, query)) {
                    HistoryFragment.this.query = query;
                    scheduleSearch();
                    emptyView.title.setText(getString(TextUtils.isEmpty(query) ? R.string.WebNoHistory : R.string.WebNoSearchedHistory));
                }
                if (listView != null) {
                    listView.adapter.update(true);
                    if (hadQuery != !TextUtils.isEmpty(query)) {
                        listView.layoutManager.scrollToPositionWithOffset(0, 0);
                    }
                }
            }

            private void scheduleSearch() {
                searchLoading = true;
                AndroidUtilities.cancelRunOnUIThread(applySearch);
                AndroidUtilities.runOnUIThread(applySearch, 500);
            }

            private Runnable applySearch = () -> {
                final ArrayList<BrowserHistory.Entry> history = new ArrayList<>(HistoryFragment.this.history);
                final String query = HistoryFragment.this.query;
                Utilities.searchQueue.postRunnable(() -> {
                    final ArrayList<BrowserHistory.Entry> entries = new ArrayList<>();

                    for (int i = 0; i < history.size(); ++i) {
                        BrowserHistory.Entry e = history.get(i);
                        if (matches(e.url, query) || e.meta != null && (matches(e.meta.title, query) || matches(e.meta.sitename, query))) {
                            entries.add(e);
                        }
                    }

                    AndroidUtilities.runOnUIThread(() -> {
                        searchResults.clear();
                        searchResults.addAll(entries);
                        searchLoading = false;

                        if (listView != null) {
                            listView.adapter.update(true);
                        }
                    });
                });
            };

            public boolean matches(String src, String q) {
                if (src == null || q == null) return false;
                final String lsrc = src.toLowerCase();
                final String lq = q.toLowerCase();
                if (lsrc.startsWith(lq) || lsrc.contains(" " + lq) || lsrc.contains("." + lq)) return true;
                final String tsrc = AndroidUtilities.translitSafe(lsrc);
                final String tq = AndroidUtilities.translitSafe(lq);
                return (tsrc.startsWith(tq) || tsrc.contains(" " + tq) || tsrc.contains("." + tq));
            }
        });
        searchItem.setSearchFieldHint(getString(R.string.Search));
        searchItem.setContentDescription(getString(R.string.Search));

        emptyView = new StickerEmptyView(context, null, StickerEmptyView.STICKER_TYPE_SEARCH);
        emptyView.title.setText(getString(TextUtils.isEmpty(query) ? R.string.WebNoHistory : R.string.WebNoSearchedHistory));
        emptyView.subtitle.setVisibility(View.GONE);
        emptyView.showProgress(false, false);
        emptyView.setAnimateLayoutChange(true);
        ((FrameLayout) fragmentView).addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        listView.setEmptyView(emptyView);

        listView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (listView.scrollingByUser) {
                    AndroidUtilities.hideKeyboard(fragmentView);
                }
            }
        });

        return fragmentView;
    }

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.WebHistory);
    }


    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {

        int lastDateKey = 0;
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeZone(TimeZone.getDefault());
        if (TextUtils.isEmpty(query)) {
            if (history != null) {
                for (int i = history.size() - 1; i >= 0; --i) {
                    BrowserHistory.Entry entry = history.get(i);
                    calendar.setTimeInMillis(entry.time);
                    int dateKey = calendar.get(Calendar.YEAR) * 1_00_00 + calendar.get(Calendar.MONTH) * 1_00 + calendar.get(Calendar.DAY_OF_MONTH);
                    if (lastDateKey != dateKey) {
                        if (lastDateKey != 0) {
                            items.add(UItem.asShadow(null));
                        }
                        lastDateKey = dateKey;
                        items.add(UItem.asHeader(LocaleController.formatDateChat(entry.time / 1000L)));
                    }
                    items.add(AddressBarList.BookmarkView.Factory.as(entry, query));
                }
            }
        } else {
            for (int i = searchResults.size() - 1; i >= 0; --i) {
                BrowserHistory.Entry entry = searchResults.get(i);
                calendar.setTimeInMillis(entry.time);
                int dateKey = calendar.get(Calendar.YEAR) * 1_00_00 + calendar.get(Calendar.MONTH) * 1_00 + calendar.get(Calendar.DAY_OF_MONTH);
                if (lastDateKey != dateKey) {
                    if (lastDateKey != 0) {
                        items.add(UItem.asShadow(null));
                    }
                    lastDateKey = dateKey;
                    items.add(UItem.asHeader(LocaleController.formatDateChat(entry.time / 1000L)));
                }
                items.add(AddressBarList.BookmarkView.Factory.as(entry, query));
            }
            if (searchLoading) {
                items.add(UItem.asFlicker(FlickerLoadingView.BROWSER_BOOKMARK));
                items.add(UItem.asFlicker(FlickerLoadingView.BROWSER_BOOKMARK));
                items.add(UItem.asFlicker(FlickerLoadingView.BROWSER_BOOKMARK));
            }
        }
        if (!items.isEmpty()) {
            items.add(UItem.asShadow(null));
        }
    }

    public static boolean matches(String src, String q) {
        if (src == null || q == null) return false;
        final String lsrc = src.toLowerCase();
        final String lq = q.toLowerCase();
        if (lsrc.startsWith(lq) || lsrc.contains(" " + lq) || lsrc.contains("." + lq)) return true;
        final String tsrc = AndroidUtilities.translitSafe(lsrc);
        final String tq = AndroidUtilities.translitSafe(lq);
        return (tsrc.startsWith(tq) || tsrc.contains(" " + tq) || tsrc.contains("." + tq));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.instanceOf(AddressBarList.BookmarkView.Factory.class)) {
            finishFragment();
            whenClicked.run((BrowserHistory.Entry) item.object2);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void updateWithOffset() {
        int position = -1, offset = 0;
        for (int i = 0; i < listView.getChildCount(); ++i) {
            View child = listView.getChildAt(i);
            position = listView.getChildAdapterPosition(child);
            if (position < 0) continue;
            offset = child.getTop();
            break;
        }
        listView.adapter.update(true);
        if (position >= 0) {
            listView.layoutManager.scrollToPositionWithOffset(position, offset);
        } else {
            listView.layoutManager.scrollToPositionWithOffset(0, 0);
        }
    }
}
