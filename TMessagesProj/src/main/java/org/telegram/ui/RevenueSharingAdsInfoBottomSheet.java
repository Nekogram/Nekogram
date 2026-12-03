package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.BottomSheetWithRecyclerListView;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.RLottieImageView;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;

public class RevenueSharingAdsInfoBottomSheet extends BottomSheetWithRecyclerListView {

    private static final int ITEM_HORIZONTAL_PADDING = 24; // [ADS-SHEET-COMPACT] icons and texts 2dp further left
    private static final int ITEM_TEXT_RIGHT = 12; // [ADS-SHEET-COMPACT] wider text column ("with" stays on the first line)
    private static final int ICON_SIZE = 24;
    private static final int ITEM_TEXT_PADDING = 66;

    private final Paint topIconBgPaint;
    private final LinearLayout customView;
    private ColoredImageSpan arrowSpan;
    private View arrowSpanTextView;

    @Override
    public void onThemeColorsChanged() {
        super.onThemeColorsChanged();
        try {
            if (arrowSpan != null) {
                arrowSpan.setOverrideColor(Theme.getColor(Theme.key_chat_messageLinkIn));
                if (arrowSpanTextView != null) {
                    arrowSpanTextView.invalidate();
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    @SuppressLint("UseCompatLoadingForDrawables")
    public RevenueSharingAdsInfoBottomSheet(Context context, boolean bot, Theme.ResourcesProvider resourcesProvider, Utilities.Callback<ItemOptions> options) {
        super(context, null, false, false, false, resourcesProvider);
        fixNavigationBar();

        topPadding = .2f;

        // [ADS-SHEET-COMPACT] user 11-27: the compact layout of the iOS "Telegram Ads" sheet instead of the long two-part
        // one: a close button, the ads icon on a violet-blue gradient circle, one title, three short rows with black outline
        // icons (Private / Powerful / Easy to Launch, links inline) and the Understood pill.
        topIconBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        LinearLayout linearLayout = customView = new LinearLayout(context);
        linearLayout.setPadding(backgroundPaddingLeft + dp(6), 0, backgroundPaddingLeft + dp(6), 0);
        linearLayout.setOrientation(LinearLayout.VERTICAL);

        FrameLayout topView = new FrameLayout(context);
        View circle = new View(context) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Drawable icon = ContextCompat.getDrawable(context, R.drawable.large_ads_info).mutate();
            @Override protected void onDraw(Canvas canvas) {
                final float w = getWidth(), h = getHeight();
                if (p.getShader() == null) {
                    p.setShader(new LinearGradient(w, 0, 0, h, 0xFFB86CF0, 0xFF6A8CFF, Shader.TileMode.CLAMP));
                }
                canvas.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, p);
                final int s = (int) (Math.min(w, h) * .68f); // [ADS-SHEET-COMPACT] +10%
                icon.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
                icon.setBounds((int) (w - s) / 2, (int) (h - s) / 2, (int) (w + s) / 2, (int) (h + s) / 2);
                icon.draw(canvas);
            }
        };
        topView.addView(circle, LayoutHelper.createFrame(84, 84, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 22, 0, 0));

        // [ADS-SHEET-COMPACT] user 11-27: Android-style close: top right, no plate, grey icon with a round ripple
        ImageView closeView = new ImageView(context);
        closeView.setScaleType(ImageView.ScaleType.CENTER);
        closeView.setImageResource(R.drawable.ic_close_white);
        ThemeBind.colorFilter(closeView, Theme.key_windowBackgroundWhiteGrayIcon, PorterDuff.Mode.SRC_IN);
        closeView.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), Theme.RIPPLE_MASK_CIRCLE_20DP));
        closeView.setContentDescription(LocaleController.getString(R.string.Close));
        closeView.setOnClickListener(v -> dismiss());
        topView.addView(closeView, LayoutHelper.createFrame(40, 40, Gravity.RIGHT | Gravity.TOP, 0, 8, 6, 0));

        if (options != null) {
            ImageView optionsView = new ImageView(context);
            optionsView.setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_ab_other));
            optionsView.setContentDescription(LocaleController.getString(R.string.AccDescrMoreOptions));
            optionsView.setScaleType(ImageView.ScaleType.CENTER);
            ThemeBind.colorFilter(optionsView, Theme.key_dialogTextGray3, PorterDuff.Mode.SRC_ATOP);
            ThemeBind.selectorBackground(optionsView, Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), 1), null, ThemeBind.of(Theme.key_listSelector));
            optionsView.setOnClickListener(v -> {
                options.run(
                    ItemOptions.makeOptions(container, resourcesProvider, optionsView, true)
                        .setGravity(Gravity.RIGHT)
                        .setDrawScrim(false)
                        .translate(dp(12), dp(-32))
                );
            });
            topView.addView(optionsView, LayoutHelper.createFrame(24, 24, Gravity.RIGHT | Gravity.TOP, 12, 16, 52, 12)); // left of the close button
        }
        linearLayout.addView(topView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 106, 0, 0, 0, 0));

        TextView topTitle = new TextView(context);
        topTitle.setText(LocaleController.getString(R.string.AdsInfoCompactTitle));
        topTitle.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(topTitle, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        topTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        topTitle.setGravity(Gravity.CENTER_HORIZONTAL);
        linearLayout.addView(topTitle, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 22, 14, 22, 0));

        CharSequence privateText = AndroidUtilities.replaceSingleTag(LocaleController.getString(R.string.AdsInfoCompactPrivateText), Theme.key_windowBackgroundWhiteBlueText4, 0, () -> {
            dismiss();
            Browser.openUrl(getContext(), LocaleController.getString(R.string.PrivacyPolicyUrl));
        });
        linearLayout.addView(new FeatureCell(context, R.drawable.ads_info_lock, LocaleController.getString(R.string.AdsInfoCompactPrivateTitle), privateText),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 24, 0, 0));
        linearLayout.addView(new FeatureCell(context, R.drawable.ads_info_target, LocaleController.getString(R.string.AdsInfoCompactPowerfulTitle), LocaleController.getString(R.string.AdsInfoCompactPowerfulText)),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18, 0, 0));
        CharSequence launchText = AndroidUtilities.replaceSingleTag(LocaleController.getString(R.string.AdsInfoCompactLaunchText), Theme.key_windowBackgroundWhiteBlueText4, 0, () -> {
            dismiss();
            Browser.openUrl(getContext(), LocaleController.getString(R.string.PromoteUrl));
        });
        linearLayout.addView(new FeatureCell(context, R.drawable.ads_info_rocket, LocaleController.getString(R.string.AdsInfoCompactLaunchTitle), launchText),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18, 0, 8));

        // [ADS-SHEET] The button stays pinned under the scrolling text: a full pill with the OK hand before its label.
        // No plate and no line under it: the text fades out over 24dp just above the button, only while there is text
        // left under it (at the end of the text nothing is covered).
        final float[] fadeAlpha = {1f};
        FrameLayout buttonContainer = new FrameLayout(context) {
            private final Paint fadePaint = new Paint();
            private int fadeColor, fadeHeight;
            {
                setWillNotDraw(false);
            }
            @Override protected void onDraw(Canvas canvas) {
                int color = Theme.getColor(Theme.key_dialogBackground, resourcesProvider);
                if (fadePaint.getShader() == null || fadeColor != color || fadeHeight != getHeight()) {
                    fadeColor = color;
                    fadeHeight = getHeight();
                    int a = Color.alpha(color);
                    fadePaint.setShader(new LinearGradient(0, 0, 0, dp(24), new int[] {
                        androidx.core.graphics.ColorUtils.setAlphaComponent(color, 0),
                        androidx.core.graphics.ColorUtils.setAlphaComponent(color, 0x99 * a / 255),
                        androidx.core.graphics.ColorUtils.setAlphaComponent(color, 0xE6 * a / 255),
                        color,
                    }, new float[] {0f, .45f, .8f, 1f}, Shader.TileMode.CLAMP));
                }
                fadePaint.setAlpha((int) (255 * fadeAlpha[0]));
                canvas.drawRect(0, 0, getWidth(), getHeight(), fadePaint);
            }
        };
        org.telegram.ui.Stories.recorder.ButtonWithCounterView button = new org.telegram.ui.Stories.recorder.ButtonWithCounterView(context, resourcesProvider);
        button.setRoundRadius(24);
        CharSequence label = LocaleController.getString(R.string.AdsInfoCompactButton); // [ADS-SHEET-COMPACT] no OK hand
        button.setText(label, false);
        button.setOnClickListener(e -> { // [ADS-SHEET-COMPACT] "Launch your Ad" opens the ads platform
            dismiss();
            Browser.openUrl(getContext(), LocaleController.getString(R.string.PromoteUrl));
        });
        buttonContainer.addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL, 14, 0, 14, 12));
        buttonContainer.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, 0);
        containerView.addView(buttonContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 60 + 24, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL));
        recyclerListView.setPadding(recyclerListView.getPaddingLeft(), recyclerListView.getPaddingTop(), recyclerListView.getPaddingRight(), dp(60 + 16));
        recyclerListView.setClipToPadding(false);
        Runnable updateFade = () -> {
            int left = recyclerListView.computeVerticalScrollRange() - recyclerListView.computeVerticalScrollExtent() - recyclerListView.computeVerticalScrollOffset();
            float alpha = Math.max(0f, Math.min(1f, left / (float) dp(24)));
            if (fadeAlpha[0] != alpha) {
                fadeAlpha[0] = alpha;
                buttonContainer.invalidate();
            }
        };
        recyclerListView.addOnScrollListener(new androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@androidx.annotation.NonNull androidx.recyclerview.widget.RecyclerView recyclerView, int dx, int dy) {
                updateFade.run();
            }
        });
        recyclerListView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> updateFade.run());

//        ScrollView scrollView = new ScrollView(getContext());
//        scrollView.addView(linearLayout);
//        setCustomView(scrollView);

        adapter.update(false);
    }

    public static RevenueSharingAdsInfoBottomSheet showAlert(Context context, BaseFragment fragment, boolean bot, Theme.ResourcesProvider resourcesProvider) {
        return showAlert(context, fragment, bot, resourcesProvider, null);
    }

    public static RevenueSharingAdsInfoBottomSheet showAlert(Context context, BaseFragment fragment, boolean bot, Theme.ResourcesProvider resourcesProvider, Utilities.Callback<ItemOptions> options) {
        RevenueSharingAdsInfoBottomSheet alert = new RevenueSharingAdsInfoBottomSheet(context, bot, resourcesProvider, options);
        if (fragment != null) {
            if (fragment.getParentActivity() != null) {
                fragment.showDialog(alert);
            }
        } else {
            alert.show();
        }
        return alert;
    }

    private class FeatureCell extends FrameLayout {
        public FeatureCell(Context context, int icon, CharSequence header, CharSequence text) {
            super(context);
            boolean isRtl = LocaleController.isRTL;
            ImageView ivIcon = new ImageView(getContext());
            Drawable iconDrawable = getContext().getResources().getDrawable(icon).mutate();
            ThemeBind.drawableColorFilter(this, iconDrawable, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider, PorterDuff.Mode.SRC_IN); // [ADS-SHEET-COMPACT] black outline icons
            ivIcon.setImageDrawable(iconDrawable);
            addView(ivIcon, LayoutHelper.createFrame(ICON_SIZE, ICON_SIZE, isRtl ? Gravity.RIGHT : Gravity.LEFT, isRtl ? 0 : ITEM_HORIZONTAL_PADDING, 8, isRtl ? ITEM_HORIZONTAL_PADDING : 0, 0));

            TextView tvTitle = new TextView(getContext());
            tvTitle.setText(header);
            ThemeBind.textColor(tvTitle, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15); // [ADS-SHEET-COMPACT]
            tvTitle.setTypeface(AndroidUtilities.bold());
            addView(tvTitle, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, isRtl ? Gravity.RIGHT : Gravity.LEFT, isRtl ? ITEM_TEXT_RIGHT : ITEM_TEXT_PADDING, 0, isRtl ? ITEM_TEXT_PADDING : ITEM_TEXT_RIGHT, 0));

            LinkSpanDrawable.LinksTextView tvSubtitle = new LinkSpanDrawable.LinksTextView(getContext());
            tvSubtitle.setText(text);
            tvSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            ThemeBind.textColor(tvSubtitle, Theme.key_player_actionBarSubtitle, resourcesProvider);
            ThemeBind.linkTextColor(tvSubtitle, Theme.key_windowBackgroundWhiteBlueText4, resourcesProvider); // [ADS-SHEET-COMPACT] the blue of Settings text buttons
            tvSubtitle.setLineSpacing(AndroidUtilities.dp(2), 1f);
            if (android.os.Build.VERSION.SDK_INT >= 23) tvSubtitle.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE); // [ADS-SHEET-COMPACT] fill each line (high-quality breaking pushed "with" down)
            addView(tvSubtitle, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, isRtl ? Gravity.RIGHT : Gravity.LEFT, isRtl ? ITEM_TEXT_RIGHT : ITEM_TEXT_PADDING, 21, isRtl ? ITEM_TEXT_PADDING : ITEM_TEXT_RIGHT, 0));
        }
    }

    @Override
    protected CharSequence getTitle() {
        return LocaleController.getString(R.string.AboutRevenueSharingAds);
    }

    private UniversalAdapter adapter;

    @Override
    protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
        return adapter = new UniversalAdapter(listView, getContext(), currentAccount, 0, true, this::fillItems, resourcesProvider);
    }

    public void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asCustom(customView));
    }

}
