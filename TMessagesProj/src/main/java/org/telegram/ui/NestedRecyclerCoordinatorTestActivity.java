/* Telegram for Android. GPL v2 or later. */
package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.RecyclerPagerView;
import org.telegram.ui.Components.SiblingRecyclerPagerLayout;
import org.telegram.ui.Components.ViewPagerFixed;

/** Isolated manual test. No dependency on the previous nested-pager coordinator. */
public class NestedRecyclerCoordinatorTestActivity extends BaseFragment {
    private static final int COMMON_ROWS = 14;
    private static final int PAGE_BUTTON_HEIGHT_DP = 48;
    private static final int PAGE_BUTTON_GAP_DP = 8;
    private static final int PAGE_BOTTOM_INSET_DP = 24;
    private SiblingRecyclerPagerLayout coordinator;
    private RecyclerPagerView pager;
    private View boundary;
    private boolean tabsPinned;

    @Override public boolean isSupportEdgeToEdge() { return true; }

    @Override public View createView(Context context) {
        actionBar.setAddToContainer(false);
        coordinator = new SiblingRecyclerPagerLayout(context);
        coordinator.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider()));
        fragmentView = coordinator;
        coordinator.setVerticalBleed(dp(48), dp(48));
        coordinator.setGeometry(new SiblingRecyclerPagerLayout.Geometry() {
            @Override public float tabsPinnedTop(SiblingRecyclerPagerLayout parent) {
                // Screen configuration, not a coordinator constant.
                return dp(200);
            }
            @Override public int pageBottomInset(SiblingRecyclerPagerLayout parent) {
                return dp(PAGE_BOTTOM_INSET_DP + PAGE_BUTTON_HEIGHT_DP + 2 * PAGE_BUTTON_GAP_DP);
            }
            @Override public void onTabsPinnedChanged(boolean value) { tabsPinned = value; }
        });

        RecyclerListView commonList = new RecyclerListView(context);
        commonList.setClipToPadding(false);
        commonList.setLayoutManager(coordinator.createCommonLayoutManager(context));
        commonList.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        coordinator.setCommonRecyclerView(commonList, () -> COMMON_ROWS);
        boundary = coordinator.createBoundarySpacer(context);
        boundary.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        commonList.setAdapter(new CommonAdapter(context));

        pager = new RecyclerPagerView(context, getResourceProvider(), coordinator);
        coordinator.setPager(pager, page -> ((Page) page).list);
        ViewPagerFixed.TabsView tabs = pager.createTabsView(true, 3);
        tabs.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite, getResourceProvider()));
        coordinator.setTabs(tabs, dp(48));
        pager.setAdapter(new PageAdapter(context));
        return fragmentView;
    }

    private final class CommonAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final Context context;
        CommonAdapter(Context context) { this.context = context; }
        @Override public int getItemViewType(int position) { return position == COMMON_ROWS ? 1 : 0; }
        @Override public int getItemCount() { return COMMON_ROWS + 1 + 3; }
        @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new RecyclerView.ViewHolder(type == 1 ? boundary : row(context)) {};
        }
        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (position == COMMON_ROWS) return;
            TextView text = (TextView) holder.itemView;
            text.setText(position < COMMON_ROWS ? "Outer item " + position : "Unreachable row " + (position - COMMON_ROWS));
            text.setBackgroundColor(position % 2 == 0 ? 0xfff4f4f6 : Color.WHITE);
        }
    }

    private final class PageAdapter extends ViewPagerFixed.Adapter {
        private final Context context;
        PageAdapter(Context context) { this.context = context; }
        @Override public int getItemCount() { return 3; }
        @Override public int getItemViewType(int position) { return position; }
        @Override public View createView(int type) { return new Page(context, type); }
        @Override public void bindView(View view, int position, int type) {
            // Required for NEW and CACHED pages. Data binding, if any, goes before this call.
            pager.onPageBound(view);
        }
        @Override public CharSequence getItemTitle(int position) {
            return position == 0 ? "Long" : position == 1 ? "Medium" : "Short";
        }
    }

    private static final class Page extends FrameLayout {
        final RecyclerListView list;
        private int buttonClicks;
        Page(Context context, int page) {
            super(context);
            setClipChildren(false);
            setClipToPadding(false);
            // A composite page: the list is several levels below the pager's page root.
            // Every wrapper preserves the same fullscreen viewport and permits blur overscan.
            FrameLayout content = new FrameLayout(context);
            content.setClipChildren(false);
            content.setClipToPadding(false);
            addView(content, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            FrameLayout listContainer = new FrameLayout(context);
            listContainer.setClipChildren(false);
            listContainer.setClipToPadding(false);
            content.addView(listContainer, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            list = new RecyclerListView(context);
            list.setLayoutManager(new LinearLayoutManager(context));
            list.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
            list.setClipToPadding(false);
            list.setAdapter(new PageRows(context, page));
            listContainer.addView(list, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            // Coordinator adds negative vertical margins and compensates them in padding.

            TextView button = new TextView(context);
            button.setTextSize(16);
            button.setTextColor(Color.WHITE);
            button.setBackgroundColor(0xff2678b6);
            button.setGravity(Gravity.CENTER);
            button.setText("Page " + page + " action");
            button.setOnClickListener(view -> button.setText("Page " + page + " clicks: " + ++buttonClicks));
            FrameLayout.LayoutParams buttonParams = new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT, dp(PAGE_BUTTON_HEIGHT_DP), Gravity.BOTTOM);
            buttonParams.leftMargin = buttonParams.rightMargin = dp(16);
            buttonParams.bottomMargin = dp(PAGE_BOTTOM_INSET_DP + PAGE_BUTTON_GAP_DP);
            // The button follows horizontal page motion, but never the list's vertical translation.
            addView(button, buttonParams);
        }
    }

    private static final class PageRows extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final Context context;
        private final int page;
        PageRows(Context context, int page) { this.context = context; this.page = page; }
        @Override public int getItemCount() { return page == 0 ? 50 : page == 1 ? 24 : 4; }
        @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new RecyclerView.ViewHolder(row(context)) {};
        }
        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            TextView text = (TextView) holder.itemView;
            text.setText("Page " + page + ", item " + position);
            text.setBackgroundColor(position % 2 == 0 ? Color.WHITE : 0xffeef5ff);
        }
    }

    private static TextView row(Context context) {
        TextView text = new TextView(context);
        text.setTextSize(16);
        text.setTextColor(Color.BLACK);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setPadding(dp(20), 0, dp(20), 0);
        text.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));
        return text;
    }
}
