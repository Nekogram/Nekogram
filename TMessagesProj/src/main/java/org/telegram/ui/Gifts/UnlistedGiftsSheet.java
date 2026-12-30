package org.telegram.ui.Gifts;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Components.BottomSheetWithRecyclerListView;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Stars.StarGiftSheet;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.util.ArrayList;

/** "Not for Sale": the gifts under the market's filters that are out of the market, those open to offers first. */
public class UnlistedGiftsSheet extends BottomSheetWithRecyclerListView {

    private static final int PAGE_SIZE = 30;

    private final long dialogId;
    private final ResaleGiftsFragment.ResaleGiftsList filters;
    private final Section offerable = new Section(true);
    private final Section notOfferable = new Section(false);
    private static final int CLOSE_ID = 1;
    private UniversalAdapter adapter;

    public UnlistedGiftsSheet(Context context, int currentAccount, long dialogId, ResaleGiftsFragment.ResaleGiftsList filters, Theme.ResourcesProvider resourcesProvider) {
        super(context, null, false, false, false, ActionBarType.SLIDING, resourcesProvider);
        this.currentAccount = currentAccount;
        this.dialogId = dialogId;
        this.filters = filters;
        fixNavigationBar();
        // the title 32 under the sheet's top, the first section's title 45 under it
        headerPaddingTop = dp(6);
        headerPaddingBottom = dp(-18);
        final float pad = (float) backgroundPaddingLeft / AndroidUtilities.density;

        actionBar.createMenu().addItem(CLOSE_ID, R.drawable.msg_close).setContentDescription(getString(R.string.Close));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == CLOSE_ID) dismiss();
            }
        });

        final GridLayoutManager layoutManager = new GridLayoutManager(context, 3);
        layoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                final UItem item = adapter.getItem(position - 1);
                if (item == null || item.spanCount == UItem.MAX_SPAN_COUNT) return 3;
                return item.spanCount;
            }
        });
        recyclerListView.setLayoutManager(layoutManager);
        recyclerListView.setPadding(backgroundPaddingLeft + dp(8), 0, backgroundPaddingLeft + dp(8), dp(16 + 48 + 16));
        recyclerListView.setItemSelectorColorProvider(position -> 0);
        recyclerListView.setOnItemClickListener((view, position, x, y) -> {
            final UItem item = adapter.getItem(position - 1);
            if (item != null && item.object instanceof TLGen_SavedStarGift) {
                openGift((TLGen_SavedStarGift) item.object);
            }
        });
        recyclerListView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                loadVisible();
            }
        });

        final FrameLayout buttonContainer = new FrameLayout(context);
        ThemeBind.backgroundColor(buttonContainer, Theme.key_dialogBackground, resourcesProvider);
        final ButtonWithCounterView button = new ButtonWithCounterView(context, resourcesProvider).setRound();
        button.setText(getString(R.string.OK), false);
        button.setOnClickListener(v -> dismiss());
        buttonContainer.addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.FILL, pad + 14, 16, pad + 14, 16));
        containerView.addView(buttonContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL));

        adapter.update(false);
        offerable.load();
    }

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.GiftUnlistedTitle);
    }

    @Override
    protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
        return adapter = new UniversalAdapter(listView, getContext(), currentAccount, 0, this::fillItems, resourcesProvider) {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                if (viewType == UniversalAdapter.VIEW_TYPE_HEADER) {
                    final HeaderCell cell = new HeaderCell(getContext(), Theme.key_windowBackgroundWhiteBlueHeader, 21 - 8, 12, 4, false, resourcesProvider);
                    return new RecyclerListView.Holder(cell);
                }
                return super.onCreateViewHolder(parent, viewType);
            }
        };
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        // the base class fills the list once from its constructor, before this one's fields
        if (offerable == null) return;
        if (!offerable.gifts.isEmpty()) {
            items.add(UItem.asHeader(-2, getString(R.string.GiftUnlistedOfferable)));
            for (TLGen_SavedStarGift gift : offerable.gifts) {
                items.add(GiftSheet.GiftCell.Factory.asStarGift(0, gift, true));
            }
        }
        if (!offerable.endReached) {
            addFlickers(items, 10);
            return;
        }
        if (!notOfferable.gifts.isEmpty()) {
            items.add(UItem.asHeader(-3, getString(R.string.GiftUnlistedNotOfferable)));
            for (TLGen_SavedStarGift gift : notOfferable.gifts) {
                items.add(GiftSheet.GiftCell.Factory.asStarGift(0, gift, true));
            }
        }
        if (!notOfferable.endReached) {
            addFlickers(items, 20);
        } else if (offerable.gifts.isEmpty() && notOfferable.gifts.isEmpty()) {
            items.add(UItem.asCenterShadow(getString(R.string.Gift2ResaleFiltersEmptySubtitle)));
        }
    }

    private static void addFlickers(ArrayList<UItem> items, int id) {
        for (int i = 0; i < 3; ++i) {
            items.add(UItem.asFlicker(id + i, FlickerLoadingView.STAR_GIFT_SELECT).setSpanCount(1));
        }
    }

    /** The open-to-offers gifts first, page by page, then the others: by the placeholders on the screen. */
    private void loadVisible() {
        for (int i = 0; i < recyclerListView.getChildCount(); ++i) {
            if (recyclerListView.getChildAt(i) instanceof FlickerLoadingView) {
                (offerable.endReached ? notOfferable : offerable).load();
                return;
            }
        }
    }

    private void openGift(TLGen_SavedStarGift saved) {
        if (!(saved.gift instanceof TL_stars.TL_starGiftUnique)) return;
        final TL_stars.TL_starGiftUnique gift = (TL_stars.TL_starGiftUnique) saved.gift;
        final StarGiftSheet sheet = new StarGiftSheet(getContext(), currentAccount, dialogId, resourcesProvider);
        sheet.setOfferToBuyButton(offerable.gifts.contains(saved));
        sheet.set(gift.slug, gift, null);
        sheet.show();
    }

    @Override
    public void dismiss() {
        offerable.cancel();
        notOfferable.cancel();
        super.dismiss();
    }

    private final class Section {
        private final boolean isOfferable;
        /** Wrapped in saved gifts for the cell without a price. */
        private final ArrayList<TLGen_SavedStarGift> gifts = new ArrayList<>();
        private String offset = "";
        private boolean loading, endReached;
        private int reqId = -1;

        private Section(boolean isOfferable) {
            this.isOfferable = isOfferable;
        }

        private void load() {
            if (loading || endReached) return;
            loading = true;
            final TLMethod_payments_getUnlistedStarGifts req = filters.buildUnlistedRequest(isOfferable, offset, PAGE_SIZE);
            reqId = ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                reqId = -1;
                loading = false;
                if (res instanceof TLGen_payments_UnlistedStarGifts) {
                    final TLGen_payments_UnlistedStarGifts r = (TLGen_payments_UnlistedStarGifts) res;
                    MessagesController.getInstance(currentAccount).putUsers(r.users, false);
                    MessagesController.getInstance(currentAccount).putChats(r.chats, false);
                    for (TL_stars.StarGift gift : r.gifts) {
                        if (!(gift instanceof TL_stars.TL_starGiftUnique)) continue;
                        final TLGen_SavedStarGift saved = new TLGen_SavedStarGift_savedStarGift();
                        saved.gift = gift;
                        saved.name_hidden = true;
                        gifts.add(saved);
                    }
                    offset = r.next_offset;
                    endReached = TextUtils.isEmpty(r.next_offset) || r.gifts.isEmpty();
                } else {
                    // an error ends the section here: the sheet opens again to ask anew
                    endReached = true;
                }
                adapter.update(true);
                AndroidUtilities.runOnUIThread(UnlistedGiftsSheet.this::loadVisible, 150);
            }));
        }

        private void cancel() {
            if (reqId >= 0) {
                ConnectionsManager.getInstance(currentAccount).cancelRequest(reqId, true);
                reqId = -1;
            }
        }
    }
}
