package org.telegram.ui.bots;

import android.content.Context;
import android.view.Gravity;
import android.view.View;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SizeNotifierFrameLayout;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Stars.BotStarsController;

import java.util.ArrayList;

public class SuggestedAffiliateProgramsFragment extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    private final long dialogId;

    public SuggestedAffiliateProgramsFragment(long dialogId) {
        this.dialogId = dialogId;
    }

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.channelSuggestedBotsUpdate);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.channelSuggestedBotsUpdate);
        super.onFragmentDestroy();
    }

    private UniversalRecyclerView listView;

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
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(LocaleController.getString(R.string.ChannelAffiliatePrograms));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        final SizeNotifierFrameLayout contentView = new SizeNotifierFrameLayout(context);
        ThemeBind.backgroundColor(contentView, Theme.key_windowBackgroundGray, resourceProvider);
        contentView.addView(
            listView = new UniversalRecyclerView(this, this::fillItems, this::onItemClick, null),
            LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL)
        );
        listView.setSections();
        fragmentView = contentView;

        return fragmentView;
    }

    public void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        BotStarsController.ChannelSuggestedBots suggestedBots = BotStarsController.getInstance(currentAccount).getChannelSuggestedBots(dialogId);
        for (int i = 0; i < suggestedBots.bots.size(); ++i) {
            items.add(ChannelAffiliateProgramsFragment.BotCell.Factory.as(suggestedBots.bots.get(i), false));
        }
        if (suggestedBots.isLoading()) {
            items.add(UItem.asFlicker(FlickerLoadingView.PROFILE_SEARCH_CELL));
            items.add(UItem.asFlicker(FlickerLoadingView.PROFILE_SEARCH_CELL));
            items.add(UItem.asFlicker(FlickerLoadingView.PROFILE_SEARCH_CELL));
        }
    }

    public void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.object instanceof TLGen_StarRefProgram) {
            TLGen_StarRefProgram bot = (TLGen_StarRefProgram) item.object;
            ChannelAffiliateProgramsFragment.showConnectAffiliateAlert(getContext(), currentAccount, bot, dialogId, resourceProvider, false);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.channelSuggestedBotsUpdate) {
            Long did = (Long) args[0];
            if (did == dialogId) {
                if (listView != null && listView.getAdapter() instanceof UniversalAdapter) {
                    ((UniversalAdapter) listView.getAdapter()).update(true);
                }
            }
        }
    }

}
