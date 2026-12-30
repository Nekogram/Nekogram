package org.telegram.ui.bots;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AgentController;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.utils.TextWatcherImpl;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;

/**
 * The model and effort menu of an agent bot chat, growing up out of the model pill under the message field (see
 * {@link AgentChipMenu}): a search over the provider's models (paged), the Recent picks and All Models, and under a darker
 * band the pinned Effort block with its slider (when the model supports effort).
 */
public class AgentModelMenu extends AgentChipMenu {

    private static final int PAGE_SIZE = 20;
    private static final int ROW_HEIGHT = 55;
    private static final int HEADER_HEIGHT = 26;
    private static final int EMPTY_HEIGHT = 48;
    private static final int SEARCH_HEIGHT = 48;
    private static final int LIST_MAX_HEIGHT = 305;
    private static final int BAND_HEIGHT = 8, BAND_MARGIN = 4;
    private static final int EFFORT_HEIGHT = 12 + 20 + 10 + 28 + 14;
    private static final int WIDTH = 264;

    private final AgentController controller;
    private final Content content;

    private String provider;
    private final ArrayList<TLGen_agent_Model> models = new ArrayList<>();
    private String query = "";
    private String nextOffset;
    private boolean endReached;
    private boolean loading;
    private int requestId = -1;
    private String picked;
    // the unfiltered list as loaded so far: clearing the search (or reopening) shows it at once
    private final ArrayList<TLGen_agent_Model> allModels = new ArrayList<>();
    private String allNextOffset;
    private boolean allEndReached;
    // the current model first, then the last picks: taken as the menu opens, so the rows don't move under the finger
    private final ArrayList<TLGen_agent_Model> recent = new ArrayList<>();

    private final Runnable searchRunnable = () -> load(true);

    public AgentModelMenu(int currentAccount, View chip, Glass glass, Theme.ResourcesProvider resourcesProvider) {
        super(currentAccount, chip, glass, resourcesProvider);
        controller = AgentController.getInstance(currentAccount);
        content = new Content(chip.getContext());
        layout.addView(content, LayoutHelper.createLinear(WIDTH, LayoutHelper.WRAP_CONTENT));
    }

    @Override
    protected boolean onPrepare() {
        final TLGen_agent_Settings settings = controller.settings;
        if (settings == null || TextUtils.isEmpty(settings.active_provider)) return false;
        picked = null;
        if (!TextUtils.equals(provider, settings.active_provider)) {
            provider = settings.active_provider;
            allModels.clear();
            query = "";
            content.searchField.setText("");
            load(true);
        } else if (!TextUtils.isEmpty(query)) {
            query = "";
            content.searchField.setText("");
            load(true);
        } else if (models.isEmpty() && !loading) {
            load(true);
        }
        prepareRecent();
        content.update();
        content.updateEffort(false);
        content.listView.scrollToPosition(0);
        return true;
    }

    private void prepareRecent() {
        recent.clear();
        final TLGen_agent_Settings settings = controller.settings;
        final ArrayList<TLGen_agent_Model> stored = controller.getRecentModels(provider);
        if (settings != null && !TextUtils.isEmpty(settings.model)) {
            TLGen_agent_Model current = find(allModels, settings.model);
            if (current == null) current = find(stored, settings.model);
            if (current == null) {
                current = new TLGen_agent_Model();
                current.id = settings.model;
                current.name = TextUtils.isEmpty(settings.model_name) ? settings.model : settings.model_name;
                current.effort_supported = settings.effort_supported;
            }
            recent.add(current);
        }
        for (TLGen_agent_Model model : stored) {
            if (recent.size() >= AgentController.RECENT_MODELS_COUNT) break;
            if (find(recent, model.id) == null) {
                recent.add(model);
            }
        }
    }

    private static TLGen_agent_Model find(ArrayList<TLGen_agent_Model> list, String id) {
        for (int i = 0; i < list.size(); ++i) {
            if (TextUtils.equals(list.get(i).id, id)) return list.get(i);
        }
        return null;
    }

    @Override
    public void dismiss() {
        hideSearchKeyboard();
        super.dismiss();
    }

    @Override
    public void update() {
        if (isShowing()) {
            content.update();
            content.updateEffort(true);
        }
    }

    @Override
    protected void onShown(boolean shown) {
        if (!shown) {
            hideSearchKeyboard();
            content.searchField.clearFocus();
        }
    }

    @Override
    public int getMenuAnchorTint() {
        return AgentModelBar.getPillColor(resourcesProvider);
    }

    @Override
    public int getMenuDimAlpha() {
        return 0x33; // the screen behind dims by 20%
    }

    private void load(boolean reset) {
        if (reset) {
            AndroidUtilities.cancelRunOnUIThread(searchRunnable);
            if (requestId >= 0) {
                ConnectionsManager.getInstance(currentAccount).cancelRequest(requestId, true);
                requestId = -1;
            }
            models.clear();
            nextOffset = null;
            endReached = false;
            loading = false;
            if (TextUtils.isEmpty(query) && !allModels.isEmpty()) {
                models.addAll(allModels);
                nextOffset = allNextOffset;
                endReached = allEndReached;
                content.update();
                return;
            }
        }
        if (loading || endReached || provider == null) return;
        loading = true;
        final String q = query;
        requestId = controller.loadModels(provider, q, nextOffset, PAGE_SIZE, (res, err) -> {
            if (!TextUtils.equals(q, query)) return;
            requestId = -1;
            loading = false;
            if (res != null) {
                models.addAll(res.models);
                nextOffset = res.next_offset;
                endReached = TextUtils.isEmpty(nextOffset) || res.models.isEmpty();
                if (TextUtils.isEmpty(q)) {
                    allModels.clear();
                    allModels.addAll(models);
                    allNextOffset = nextOffset;
                    allEndReached = endReached;
                }
            } else {
                endReached = true;
            }
            content.update();
            AndroidUtilities.runOnUIThread(content::checkLoadMore);
        });
        content.update();
    }

    private void pick(TLGen_agent_Model model) {
        if (!overlay.isOpened()) return;
        final TLGen_agent_Settings settings = controller.settings;
        controller.addRecentModel(provider, model);
        if (settings == null || !TextUtils.equals(settings.model, model.id)) {
            picked = model.id;
            content.adapter.notifyDataSetChanged();
            // the pill shows the new model at once: the menu pours back into it
            controller.setModel(model, null);
        }
        hideSearchKeyboard();
        overlay.close(true);
    }

    private void pickEffort(int stop) {
        final String effort = AgentController.EFFORTS[stop];
        if (!TextUtils.equals(controller.getEffort(), effort)) {
            controller.setEffort(effort, null);
        }
    }

    private static int effortIndex(String effort) {
        for (int i = 0; i < AgentController.EFFORTS.length; ++i) {
            if (TextUtils.equals(AgentController.EFFORTS[i], effort)) return i;
        }
        return 1;
    }

    /** Only the search's own keyboard: one opened for the message field stays. */
    private void hideSearchKeyboard() {
        if (content.searchField.isFocused()) {
            AndroidUtilities.hideKeyboard(content.searchField);
        }
    }

    /* Items */

    private static final int VIEW_TYPE_MODEL = 0;
    private static final int VIEW_TYPE_LOADING = 1;
    private static final int VIEW_TYPE_EMPTY = 2;
    private static final int VIEW_TYPE_HEADER = 3;

    private static class Item {
        final int type;
        final TLGen_agent_Model model;
        final String text;

        Item(int type, TLGen_agent_Model model, String text) {
            this.type = type;
            this.model = model;
            this.text = text;
        }

        int height() {
            switch (type) {
                case VIEW_TYPE_HEADER: return dp(HEADER_HEIGHT);
                case VIEW_TYPE_EMPTY: return dp(EMPTY_HEIGHT);
                default: return dp(ROW_HEIGHT);
            }
        }
    }

    private final ArrayList<Item> items = new ArrayList<>();

    private void buildItems() {
        items.clear();
        final boolean searching = !TextUtils.isEmpty(query);
        final boolean withRecent = !searching && !recent.isEmpty();
        if (withRecent) {
            items.add(new Item(VIEW_TYPE_HEADER, null, getString(R.string.AgentModelsRecent)));
            for (TLGen_agent_Model model : recent) {
                // the loaded one, when there is: it has the description
                final TLGen_agent_Model loaded = find(allModels, model.id);
                items.add(new Item(VIEW_TYPE_MODEL, loaded != null ? loaded : model, null));
            }
            items.add(new Item(VIEW_TYPE_HEADER, null, getString(R.string.AgentModelsAll)));
        }
        int added = 0;
        for (TLGen_agent_Model model : models) {
            if (withRecent && find(recent, model.id) != null) continue;
            items.add(new Item(VIEW_TYPE_MODEL, model, null));
            added++;
        }
        if (loading || !endReached) {
            items.add(new Item(VIEW_TYPE_LOADING, null, null));
        } else if (added == 0 && !withRecent) {
            items.add(new Item(VIEW_TYPE_EMPTY, null, null));
        }
    }

    /* Content: the search, the models and the effort */

    private class Content extends LinearLayout {

        final EditTextBoldCursor searchField;
        final RecyclerListView listView;
        final Adapter adapter;
        final View searchDivider;
        final View effortBand;
        final LinearLayout effortBlock;
        final AnimatedTextView effortValue;
        final AgentEffortSlider effortSlider;
        private int shownEffort = -1;

        Content(Context context) {
            super(context);
            setOrientation(VERTICAL);
            final int text = getColor(Theme.key_actionBarDefaultSubmenuItem);
            final int secondary = Theme.multAlpha(text, .5f);

            final FrameLayout searchRow = new FrameLayout(context);
            final ImageView searchIcon = new ImageView(context);
            searchIcon.setImageResource(R.drawable.smiles_inputsearch);
            searchIcon.setScaleType(ImageView.ScaleType.CENTER);
            searchIcon.setColorFilter(new PorterDuffColorFilter(secondary, PorterDuff.Mode.SRC_IN));
            searchRow.addView(searchIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT), 14, 0, 14, 0));

            searchField = new EditTextBoldCursor(context) {
                @Override
                public boolean onTouchEvent(MotionEvent event) {
                    if (event.getAction() == MotionEvent.ACTION_UP && !hasFocus()) {
                        requestFocus();
                        AndroidUtilities.showKeyboard(this);
                    }
                    return super.onTouchEvent(event);
                }
            };
            searchField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            searchField.setTextColor(text);
            searchField.setHintTextColor(secondary);
            searchField.setCursorColor(getColor(Theme.key_featuredStickers_addButton));
            searchField.setCursorSize(dp(18));
            searchField.setCursorWidth(1.5f);
            searchField.setBackground(null);
            searchField.setPadding(0, 0, 0, 0);
            searchField.setSingleLine();
            searchField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            searchField.setHint(getString(R.string.AgentModelSearch));
            searchField.setGravity(Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT));
            searchField.setOnEditorActionListener((v, actionId, event) -> {
                AndroidUtilities.hideKeyboard(searchField);
                return true;
            });
            searchField.addTextChangedListener(new TextWatcherImpl() {
                @Override
                public void afterTextChanged(Editable s) {
                    final String q = s.toString().trim();
                    if (TextUtils.equals(q, query)) return;
                    query = q;
                    AndroidUtilities.cancelRunOnUIThread(searchRunnable);
                    AndroidUtilities.runOnUIThread(searchRunnable, 300);
                }
            });
            searchRow.addView(searchField, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 52, 0, 16, 0));
            addView(searchRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, SEARCH_HEIGHT));

            searchDivider = new View(context);
            searchDivider.setBackgroundColor(Theme.multAlpha(text, .1f));
            addView(searchDivider, new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, Math.max(1, dp(.5f))));

            listView = new RecyclerListView(context, resourcesProvider);
            listView.setLayoutManager(new LinearLayoutManager(context));
            listView.setAdapter(adapter = new Adapter());
            listView.setVerticalScrollBarEnabled(false);
            listView.setOverScrollMode(OVER_SCROLL_NEVER);
            listView.setItemAnimator(null);
            listView.setClipToPadding(false);
            listView.setPadding(0, dp(2), 0, dp(2));
            listView.setSelectorDrawableColor(Theme.multAlpha(text, .06f));
            listView.setOnItemClickListener((view, position) -> {
                if (position >= 0 && position < items.size() && items.get(position).model != null) {
                    pick(items.get(position).model);
                }
            });
            listView.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    checkLoadMore();
                }

                @Override
                public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                    if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                        AndroidUtilities.hideKeyboard(searchField);
                    }
                }
            });
            addView(listView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0));

            // a separate block under the list: a darker band, "Effort" with the current level, the stepped slider
            effortBand = new View(context);
            final boolean dark = resourcesProvider != null ? resourcesProvider.isDark() : Theme.isCurrentThemeDark();
            effortBand.setBackgroundColor(dark ? 0x3D000000 : 0x0F000000);
            addView(effortBand, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, BAND_HEIGHT, 0, BAND_MARGIN, 0, 0));

            effortBlock = new LinearLayout(context);
            effortBlock.setOrientation(VERTICAL);
            effortBlock.setPadding(dp(16), dp(12), dp(16), dp(14));

            final FrameLayout effortHeader = new FrameLayout(context);
            final TextView effortTitle = new TextView(context);
            effortTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            effortTitle.setTextColor(text);
            effortTitle.setText(getString(R.string.AgentEffort));
            effortHeader.addView(effortTitle, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT)));

            // the level rolls up / down with the knob
            effortValue = new AnimatedTextView(context, false, true, true);
            effortValue.setTextSize(dp(15));
            effortValue.setTextColor(text);
            effortValue.setGravity(LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT);
            effortValue.setAnimationProperties(.6f, 0, 240, CubicBezierInterpolator.EASE_OUT_QUINT);
            effortHeader.addView(effortValue, LayoutHelper.createFrame(120, 20, Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT)));
            effortBlock.addView(effortHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 20));

            effortSlider = new AgentEffortSlider(context, AgentController.EFFORTS.length, resourcesProvider);
            effortSlider.setListener(stop -> {
                showEffort(stop, true);
                pickEffort(stop);
            });
            // the slider's view reaches past the track by its halo's room (into the block's padding): the track stays put
            final int halo = AgentEffortSlider.HALO;
            effortBlock.addView(effortSlider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 28 + 2 * halo, -halo, 10 - halo, -halo, -halo));
            effortBlock.setClipChildren(false);
            effortBlock.setClipToPadding(false);
            addView(effortBlock, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, EFFORT_HEIGHT));
        }

        private boolean hasEffort() {
            return controller.settings != null && controller.settings.effort_supported;
        }

        private void showEffort(int index, boolean animated) {
            if (shownEffort == index) return;
            final boolean up = index > shownEffort;
            shownEffort = index;
            effortValue.setText(AgentModelBar.getEffortName(AgentController.EFFORTS[index]), animated && isAttachedToWindow(), !up);
        }

        void updateEffort(boolean animated) {
            final boolean has = hasEffort();
            final int visibility = has ? VISIBLE : GONE;
            if (effortBlock.getVisibility() != visibility) {
                effortBand.setVisibility(visibility);
                effortBlock.setVisibility(visibility);
                requestLayout();
            }
            final int index = effortIndex(controller.getEffort());
            showEffort(index, animated);
            effortSlider.setStop(index, animated);
        }

        void update() {
            buildItems();
            adapter.notifyDataSetChanged();
            requestLayout();
        }

        void checkLoadMore() {
            if (loading || endReached) return;
            final LinearLayoutManager lm = (LinearLayoutManager) listView.getLayoutManager();
            if (lm != null && lm.findLastVisibleItemPosition() >= adapter.getItemCount() - 4) {
                load(false);
            }
        }

        private ModelCell measureCell;

        private int measureModelRow(TLGen_agent_Model model, int width) {
            if (measureCell == null) {
                measureCell = new ModelCell(getContext());
            }
            measureCell.set(model, isCurrentModel(model));
            measureCell.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            return measureCell.getMeasuredHeight();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            // the list takes what the screen leaves (the keyboard too), up to its cap; the effort block stays whole
            int fixed = dp(SEARCH_HEIGHT) + Math.max(1, dp(.5f));
            if (hasEffort()) {
                fixed += dp(BAND_MARGIN + BAND_HEIGHT + EFFORT_HEIGHT);
            }
            final int available = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(heightMeasureSpec);
            int desired = dp(4);
            for (Item item : items) {
                desired += item.model != null ? measureModelRow(item.model, MeasureSpec.getSize(widthMeasureSpec)) : item.height();
                if (desired > dp(LIST_MAX_HEIGHT)) break;
            }
            if (!endReached || loading) {
                desired = dp(LIST_MAX_HEIGHT);
            }
            desired = Math.min(desired, dp(LIST_MAX_HEIGHT));
            final int list = Math.max(dp(ROW_HEIGHT), Math.min(desired, available - fixed));
            listView.getLayoutParams().height = list;
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(fixed + list, MeasureSpec.EXACTLY));
        }
    }

    private boolean isCurrentModel(TLGen_agent_Model model) {
        final String current = picked != null ? picked : controller.settings != null ? controller.settings.model : null;
        return TextUtils.equals(model.id, current);
    }

    private class Adapter extends RecyclerListView.SelectionAdapter {

        @Override
        public int getItemCount() {
            return items.size();
        }

        @Override
        public int getItemViewType(int position) {
            return items.get(position).type;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() == VIEW_TYPE_MODEL;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final Context context = parent.getContext();
            final int secondary = Theme.multAlpha(getColor(Theme.key_actionBarDefaultSubmenuItem), .5f);
            final View view;
            int height = ROW_HEIGHT;
            if (viewType == VIEW_TYPE_MODEL) {
                view = new ModelCell(context);
            } else if (viewType == VIEW_TYPE_LOADING) {
                view = new LoadingCell(context);
            } else if (viewType == VIEW_TYPE_HEADER) {
                final TextView header = new TextView(context);
                header.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                header.setTypeface(AndroidUtilities.bold());
                header.setTextColor(secondary);
                header.setSingleLine();
                header.setGravity(Gravity.BOTTOM | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT));
                header.setPadding(dp(16), 0, dp(16), dp(3));
                view = header;
                height = HEADER_HEIGHT;
            } else {
                final TextView empty = new TextView(context);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                empty.setTextColor(secondary);
                empty.setGravity(Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT));
                empty.setPadding(dp(16), 0, dp(16), 0);
                empty.setText(getString(R.string.AgentModelsEmpty));
                view = empty;
                height = EMPTY_HEIGHT;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, viewType == VIEW_TYPE_MODEL ? ViewGroup.LayoutParams.WRAP_CONTENT : dp(height)));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            final Item item = items.get(position);
            if (holder.itemView instanceof ModelCell && item.model != null) {
                ((ModelCell) holder.itemView).set(item.model, isCurrentModel(item.model));
            } else if (item.type == VIEW_TYPE_HEADER && holder.itemView instanceof TextView) {
                ((TextView) holder.itemView).setText(item.text);
            }
        }
    }

    private class ModelCell extends FrameLayout {

        private final TextView nameView;
        private final TextView descriptionView;
        private final ImageView checkView;

        ModelCell(Context context) {
            super(context);
            setMinimumHeight(dp(ROW_HEIGHT));
            final int gravity = LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT;
            final int text = getColor(Theme.key_actionBarDefaultSubmenuItem);

            nameView = new TextView(context);
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            nameView.setTextColor(text);
            nameView.setSingleLine();
            nameView.setEllipsize(TextUtils.TruncateAt.END);
            nameView.setGravity(gravity);
            addView(nameView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | gravity, 16, 7, 16, 0));

            descriptionView = new TextView(context);
            descriptionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            descriptionView.setTextColor(Theme.multAlpha(text, .5f));
            descriptionView.setMaxLines(3);
            descriptionView.setEllipsize(TextUtils.TruncateAt.END);
            descriptionView.setGravity(gravity);
            addView(descriptionView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | gravity, 16, 30, 16, 9));

            checkView = new ImageView(context);
            checkView.setImageResource(R.drawable.msg_text_check);
            checkView.setScaleType(ImageView.ScaleType.CENTER);
            checkView.setColorFilter(new PorterDuffColorFilter(text, PorterDuff.Mode.SRC_IN));
            addView(checkView, LayoutHelper.createFrame(24, 24, Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT), 14, 0, 14, 0));
        }

        void set(TLGen_agent_Model model, boolean checked) {
            nameView.setText(model.name);
            final boolean hasDescription = !TextUtils.isEmpty(model.description);
            descriptionView.setText(hasDescription ? model.description : model.id);
            checkView.setVisibility(checked ? VISIBLE : INVISIBLE);
            // the check's room is kept only in the row that has it
            setEndMargin(nameView, dp(checked ? 44 : 16));
            setEndMargin(descriptionView, dp(checked ? 44 : 16));
        }

        private void setEndMargin(View view, int margin) {
            final MarginLayoutParams lp = (MarginLayoutParams) view.getLayoutParams();
            if ((LocaleController.isRTL ? lp.leftMargin : lp.rightMargin) == margin) return;
            if (LocaleController.isRTL) {
                lp.leftMargin = margin;
            } else {
                lp.rightMargin = margin;
            }
            view.requestLayout();
        }
    }

    /** A model row to come: its two lines as soft bars, pulsing. */
    private class LoadingCell extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        LoadingCell(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final float pulse = .5f + .5f * (float) Math.sin(android.os.SystemClock.elapsedRealtime() / 220.0);
            paint.setColor(Theme.multAlpha(getColor(Theme.key_actionBarDefaultSubmenuItem), .06f + .05f * pulse));
            final float x = LocaleController.isRTL ? getWidth() - dp(16) : dp(16);
            final float dir = LocaleController.isRTL ? -1 : 1;
            rect.set(Math.min(x, x + dir * dp(110)), dp(11), Math.max(x, x + dir * dp(110)), dp(23));
            canvas.drawRoundRect(rect, dp(6), dp(6), paint);
            rect.set(Math.min(x, x + dir * dp(170)), dp(32), Math.max(x, x + dir * dp(170)), dp(42));
            canvas.drawRoundRect(rect, dp(5), dp(5), paint);
            invalidate();
        }
    }
}
