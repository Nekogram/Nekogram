package org.telegram.ui.bots;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import org.telegram.messenger.AgentController;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.EditTextCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.Wallet.NewBottomSheet;

import java.util.ArrayList;

public class AgentConnectSheet extends NewBottomSheet implements NotificationCenter.NotificationCenterDelegate {

    private static final int ID_PROVIDER = 1;

    private final AgentController controller;
    private final Utilities.Callback<String> onConnected;
    private final boolean startedWithProvider;

    private final Pages pages;
    private final UniversalRecyclerView providersList;
    private final UniversalRecyclerView keyList;

    private final View providersHeader;
    private final View keyPageHeader;
    private final FrameLayout keyHeaderView;
    private final TextView keyErrorView;
    private final EditTextCell keyEditText;
    private final TextView keyPlaceholderView;
    private final FrameLayout buttonContainer;
    private final ButtonWithCounterView button;

    private TLGen_agent_Provider provider;
    private boolean connecting;

    public AgentConnectSheet(Context context, int currentAccount, TLGen_agent_Provider provider, Utilities.Callback<String> onConnected, Theme.ResourcesProvider resourcesProvider) {
        this(context, new Pages(context), currentAccount, provider, onConnected, resourcesProvider);
    }

    private AgentConnectSheet(Context context, Pages pages, int currentAccount, TLGen_agent_Provider provider, Utilities.Callback<String> onConnected, Theme.ResourcesProvider resourcesProvider) {
        super(context, pages, resourcesProvider);
        this.pages = pages;
        this.currentAccount = currentAccount;
        this.controller = AgentController.getInstance(currentAccount);
        this.provider = provider;
        this.startedWithProvider = provider != null;
        this.onConnected = onConnected;

        smoothKeyboardAnimationEnabled = true;
        smoothKeyboardByBottom = true;

        providersHeader = createHeader(context, getString(R.string.AgentConnectApiKey), null);
        keyPageHeader = createHeader(context, getString(R.string.AgentApiKey), startedWithProvider ? null : v -> showProviders());

        keyHeaderView = new FrameLayout(context);
        final TextView keyHeaderText = new TextView(context);
        keyHeaderText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        keyHeaderText.setTypeface(AndroidUtilities.bold());
        keyHeaderText.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueHeader));
        keyHeaderText.setText(getString(R.string.AgentApiKeyHeader));
        keyHeaderView.addView(keyHeaderText, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.BOTTOM, 21, 15, 21, 0));
        keyErrorView = new TextView(context);
        keyErrorView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        keyErrorView.setTextColor(getThemedColor(Theme.key_text_RedRegular));
        keyErrorView.setText(getString(R.string.AgentApiKeyInvalid));
        keyErrorView.setAlpha(0f);
        keyHeaderView.addView(keyErrorView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.BOTTOM, 21, 15, 21, 0));

        keyEditText = new EditTextCell(context, "", true, false, -1, resourcesProvider);
        keyEditText.editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        keyEditText.editText.setTypeface(Typeface.MONOSPACE);
        // the key is monospace, its placeholder is not: draw the placeholder separately
        keyPlaceholderView = new TextView(context);
        keyPlaceholderView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        keyPlaceholderView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
        keyPlaceholderView.setText(getString(R.string.AgentApiKeyPlaceholder));
        keyPlaceholderView.setSingleLine();
        keyPlaceholderView.setEllipsize(TextUtils.TruncateAt.END);
        keyPlaceholderView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP);
        keyPlaceholderView.setPadding(dp(21), dp(15), dp(21), dp(15));
        keyPlaceholderView.setClickable(false);
        keyPlaceholderView.setFocusable(false);
        keyEditText.addView(keyPlaceholderView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        keyEditText.whenHitEnter(this::connect);
        keyEditText.editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                keyPlaceholderView.setVisibility(s == null || s.length() == 0 ? View.VISIBLE : View.GONE);
                setError(false);
                updateButton();
            }
        });

        buttonContainer = new FrameLayout(context);
        button = new ButtonWithCounterView(context, resourcesProvider).setRound();
        button.setOnClickListener(v -> connect());
        buttonContainer.addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.FILL, 12, 12, 12, 12));

        providersList = createList(context, this::fillProviders, (item, view, position, x, y) -> {
            if (connecting) return;
            if (item.id == ID_PROVIDER && item.object instanceof TLGen_agent_Provider) {
                showKey((TLGen_agent_Provider) item.object);
            }
        });
        keyList = createList(context, this::fillKey, null);
        pages.setPages(providersList, keyList);

        controller.loadProviders();
        providersList.adapter.update(false);
        if (provider != null) {
            setKeyProvider(provider);
            pages.setPage(1, false);
            focusKey();
        }
    }

    private UniversalRecyclerView createList(Context context, Utilities.Callback2<ArrayList<UItem>, UniversalAdapter> fill, Utilities.Callback5<UItem, View, Integer, Float, Float> onClick) {
        final UniversalRecyclerView list = new UniversalRecyclerView(context, currentAccount, 0, true, fill, onClick, null, resourcesProvider);
        list.adapter.setApplyBackground(false);
        list.setSections();
        list.setNestedScrollingEnabled(false);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setItemAnimator(null);
        return list;
    }

    private View createHeader(Context context, CharSequence title, View.OnClickListener onBack) {
        final FrameLayout header = new FrameLayout(context);
        if (onBack != null) {
            final ImageView backView = new ImageView(context);
            backView.setImageResource(R.drawable.ic_ab_back);
            backView.setScaleType(ImageView.ScaleType.CENTER);
            backView.setColorFilter(new PorterDuffColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteBlackText), PorterDuff.Mode.SRC_IN));
            backView.setBackground(Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector)));
            backView.setOnClickListener(onBack);
            ScaleStateListAnimator.apply(backView);
            header.addView(backView, LayoutHelper.createFrame(48, 48, Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT), 6, 0, 6, 0));
        }
        final TextView titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        titleView.setSingleLine();
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setText(title);
        header.addView(titleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL, onBack != null ? 60 : 22, 0, 22, 0));
        header.setMinimumHeight(dp(56));
        return header;
    }

    private void fillProviders(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (controller == null) return;
        items.add(UItem.asCustomShadow(providersHeader));
        items.add(UItem.asHeader(getString(R.string.AgentProviderHeader)));
        for (int i = 0; i < controller.providers.size(); ++i) {
            items.add(AgentProviderCell.Factory.of(ID_PROVIDER, controller.providers.get(i), true));
        }
        if (controller.providers.isEmpty()) {
            items.add(UItem.asFlicker(FlickerLoadingView.USERS_TYPE));
        }
        items.add(UItem.asShadow(getString(R.string.AgentProviderInfo)));
        items.add(UItem.asSpace(dp(8)));
    }

    private void fillKey(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (controller == null || provider == null) return;
        items.add(UItem.asCustomShadow(keyPageHeader));
        final UItem providerItem = AgentProviderCell.Factory.of(0, provider, false);
        providerItem.enabled = false;
        items.add(providerItem);
        items.add(UItem.asShadow(null));
        items.add(UItem.asCustom(keyHeaderView));
        items.add(UItem.asCustom(keyEditText));
        if (!TextUtils.isEmpty(provider.key_url)) {
            final String url = provider.key_url;
            items.add(UItem.asShadow(AndroidUtilities.replaceSingleTag(getString(R.string.AgentApiKeyHint), () -> Browser.openUrl(getContext(), url))));
        } else {
            items.add(UItem.asShadow(getString(R.string.AgentApiKeyHint).replace("**", "")));
        }
        items.add(UItem.asCustomShadow(buttonContainer));
    }

    private void setKeyProvider(TLGen_agent_Provider provider) {
        this.provider = provider;
        keyEditText.setText("");
        setError(false);
        button.setText(formatString(R.string.AgentConnectProvider, provider.title), false);
        updateButton();
        keyList.adapter.update(false);
    }

    private void showKey(TLGen_agent_Provider provider) {
        setKeyProvider(provider);
        pages.setPage(1, true);
        focusKey();
    }

    private void showProviders() {
        if (connecting) return;
        AndroidUtilities.hideKeyboard(keyEditText.editText);
        pages.setPage(0, true);
    }

    private void focusKey() {
        AndroidUtilities.runOnUIThread(() -> {
            keyEditText.editText.requestFocus();
            AndroidUtilities.showKeyboard(keyEditText.editText);
        }, 250);
    }

    private void setError(boolean error) {
        keyErrorView.animate().alpha(error ? 1f : 0f).setDuration(220).start();
    }

    private void updateButton() {
        button.setEnabled(!connecting && !TextUtils.isEmpty(keyEditText.getText().toString().trim()));
    }

    private void connect() {
        if (provider == null || connecting) return;
        final String key = keyEditText.getText().toString().trim();
        if (TextUtils.isEmpty(key)) return;
        connecting = true;
        button.setText(getString(R.string.AgentConnecting), true);
        button.setLoading(true);
        updateButton();
        final String providerId = provider.id;
        controller.connect(providerId, key, err -> {
            connecting = false;
            button.setLoading(false);
            if (provider != null) {
                button.setText(formatString(R.string.AgentConnectProvider, provider.title), true);
            }
            updateButton();
            if (err == null) {
                AndroidUtilities.hideKeyboard(keyEditText.editText);
                dismiss();
                if (onConnected != null) {
                    onConnected.run(providerId);
                }
            } else if ("AGENT_KEY_INVALID".equals(err.text)) {
                setError(true);
                AndroidUtilities.shakeViewSpring(keyEditText, -6);
            } else if ("AGENT_PROVIDER_UNAVAILABLE".equals(err.text)) {
                BulletinFactory.of(getContainer(), resourcesProvider).createErrorBulletin(getString(R.string.AgentProviderUnavailable)).show();
            } else if ("AGENT_NOT_AVAILABLE".equals(err.text)) {
                BulletinFactory.of(getContainer(), resourcesProvider).createErrorBulletin(getString(R.string.AgentNotAvailable)).show();
            } else {
                BulletinFactory.of(getContainer(), resourcesProvider).showForError(err);
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (pages.page == 1 && !startedWithProvider) {
            showProviders();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public void show() {
        super.show();
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.agentSettingsUpdated);
    }

    @Override
    public void dismiss() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.agentSettingsUpdated);
        AndroidUtilities.hideKeyboard(keyEditText.editText);
        super.dismiss();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.agentSettingsUpdated) {
            providersList.adapter.update(false);
        }
    }

    // Two pages side by side: the second one slides in from the right, the height follows.
    private static class Pages extends FrameLayout {

        private View[] views = new View[2];
        private int page;
        private float progress; // 0 -> first page, 1 -> second page
        private ValueAnimator animator;

        public Pages(Context context) {
            super(context);
        }

        public void setPages(View first, View second) {
            views[0] = first;
            views[1] = second;
            addView(first, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
            addView(second, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
            apply();
        }

        public void setPage(int page, boolean animated) {
            this.page = page;
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
            if (!animated) {
                progress = page;
                apply();
                requestLayout();
                return;
            }
            animator = ValueAnimator.ofFloat(progress, page);
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                apply();
                requestLayout();
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (animator == animation) {
                        animator = null;
                        apply();
                    }
                }
            });
            animator.setDuration(320);
            animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            animator.start();
        }

        private void apply() {
            final float w = getMeasuredWidth() > 0 ? getMeasuredWidth() : AndroidUtilities.displaySize.x;
            final float dir = LocaleController.isRTL ? -1 : 1;
            if (views[0] != null) {
                views[0].setTranslationX(-progress * w * dir);
                views[0].setVisibility(progress < 1f ? View.VISIBLE : View.GONE);
            }
            if (views[1] != null) {
                views[1].setTranslationX((1f - progress) * w * dir);
                views[1].setVisibility(progress > 0f ? View.VISIBLE : View.GONE);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            int h0 = 0, h1 = 0;
            if (views[0] != null && views[0].getVisibility() == View.VISIBLE) {
                views[0].measure(widthMeasureSpec, unspecified);
                h0 = views[0].getMeasuredHeight();
            }
            if (views[1] != null && views[1].getVisibility() == View.VISIBLE) {
                views[1].measure(widthMeasureSpec, unspecified);
                h1 = views[1].getMeasuredHeight();
            }
            final int height;
            if (progress <= 0f) {
                height = h0;
            } else if (progress >= 1f) {
                height = h1;
            } else {
                height = AndroidUtilities.lerp(h0, h1, progress);
            }
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            apply();
        }
    }
}
