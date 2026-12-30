package org.telegram.ui.Wallet;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.ForegroundColorSpanThemable;
import org.telegram.ui.Components.IconBackgroundColors;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.TableView;
import org.telegram.ui.Stars.StarGiftSheet;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Views of Gram staking: the wallet screen's card, the intro and the position sheets. */
public class WalletStakingUI {

    private static DecimalFormat aprFormat;

    /** apr is a fraction: 0.042 → "4.2%". */
    public static String formatApr(double apr) {
        if (aprFormat == null) {
            aprFormat = new DecimalFormat("0.#", new DecimalFormatSymbols(Locale.US));
            aprFormat.setRoundingMode(RoundingMode.HALF_UP);
        }
        return aprFormat.format(Math.max(0, apr) * 100) + "%";
    }

    /** What {@code amount} earns in a year at {@code apr}, nanos. */
    public static long yearly(long amount, double apr) {
        if (amount <= 0 || !(apr > 0) || Double.isInfinite(apr)) return 0;
        return BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(apr)).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    /** An estimate: whole Grams from one Gram on, otherwise two decimals. */
    public static CharSequence formatEstimate(long nanos) {
        if (nanos >= 1_000_000_000L) {
            final long grams = BigDecimal.valueOf(nanos, 9).setScale(0, RoundingMode.HALF_UP).longValue();
            return GramWallet.formatGramsWithUnit(LocaleController.formatNumber(grams, ','));
        }
        return GramWallet.formatGramsWithUnit(nanos);
    }

    /** "in 45 min" / "in 2 h 5 min" / "soon". */
    public static String formatIn(int seconds) {
        if (seconds <= 0) return getString(R.string.WalletStakingSoon);
        return LocaleController.formatString(R.string.WalletStakingInTime, LocaleController.formatTTLString(Math.max(60, seconds)));
    }

    /** The most one can stake now: the pool's gas reserve and stake_all's own reserve stay out. */
    public static long maxStake(long balance) {
        return Math.max(0, balance - GramWalletStaking.STAKE_GAS_RESERVE - GramWalletStaking.STAKE_ALL_RESERVE);
    }

    private static DecimalFormat groupedFormat;

    /** "1,344.02": grouped, two decimals at most, rounded down like the balance. */
    public static String formatGrouped(long nanos) {
        if (groupedFormat == null) {
            groupedFormat = new DecimalFormat("#,##0.##", new DecimalFormatSymbols(Locale.US));
            groupedFormat.setRoundingMode(RoundingMode.DOWN);
        }
        return groupedFormat.format(BigDecimal.valueOf(nanos, 9));
    }

    /** The Gram icon and the amount: "💎 1,000". */
    public static CharSequence gramAmount(CharSequence amount, boolean recolor) {
        final SpannableStringBuilder sb = new SpannableStringBuilder("G ");
        final ColoredImageSpan icon = new ColoredImageSpan(recolor ? R.drawable.mini_gram_16 : R.drawable.wallet_gram_small, ColoredImageSpan.ALIGN_CENTER);
        icon.recolorDrawable = recolor;
        icon.setSize(dp(16));
        sb.setSpan(icon, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(amount);
        return sb;
    }

    public static void showIntro(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider, Runnable onStake) {
        final BottomSheet sheet = new BottomSheet(context, false, resourcesProvider);
        sheet.fixNavigationBar();
        final TL_wallet.walletStakingInfo info = GramWalletStaking.getInstance(currentAccount).getInfo();

        final LinearLayout layout = sheetLayout(context, R.string.WalletStakingTitle, resourcesProvider);
        // the row quotes the pool's rate: it is left out until the rate has come
        if (info != null) {
            layout.addView(featureRow(context, R.drawable.outline_gram_24, getString(R.string.WalletStakingIntroEarn),
                    LocaleController.formatString(R.string.WalletStakingIntroEarnInfo, formatApr(info.apr)), resourcesProvider),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 18));
        }
        layout.addView(featureRow(context, R.drawable.menu_feature_withdrawals, getString(R.string.WalletStakingIntroWithdraw),
                getString(R.string.WalletStakingIntroWithdrawInfo), resourcesProvider),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 8));

        final ButtonWithCounterView button = new ButtonWithCounterView(context, resourcesProvider).setRound();
        button.setText(onStake != null ? getString(R.string.WalletStakingIntroButton) : StarGiftSheet.replaceUnderstood(getString(R.string.Understood)), false);
        button.setOnClickListener(v -> {
            sheet.dismiss();
            if (onStake != null) onStake.run();
        });
        layout.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, Gravity.FILL_HORIZONTAL | Gravity.TOP, 8, 24, 8, 12));

        sheet.setCustomView(layout);
        sheet.show();
    }

    /** The position: how much is staked at what rate, with Unstake / Stake More. */
    public static void showPosition(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider, Runnable onUnstake, Runnable onStakeMore) {
        final TL_wallet.walletStakingInfo info = GramWalletStaking.getInstance(currentAccount).getInfo();
        if (info == null) return;
        final BottomSheet sheet = new BottomSheet(context, false, resourcesProvider);
        sheet.fixNavigationBar();

        final FrameLayout root = new FrameLayout(context);
        final LinearLayout layout = sheetLayout(context, R.string.WalletStakingYourStake, resourcesProvider);
        root.addView(layout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final TableView table = new TableView(context, resourcesProvider);
        table.addRow(getString(R.string.WalletStakingRowStaked), withCurrency(currentAccount, gramAmount(formatGrouped(info.staked), false), info.staked, resourcesProvider));
        if (info.hasEarnedTotal()) {
            final SpannableStringBuilder earned = new SpannableStringBuilder(gramAmount(formatProfit(info.earned_total, true), false));
            if (info.earned_total > 0) {
                earned.setSpan(new ForegroundColorSpanThemable(Theme.key_color_green, resourcesProvider), 1, earned.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            table.addRow(getString(R.string.WalletStakingRowEarned), withCurrency(currentAccount, earned, info.earned_total, resourcesProvider));
        }
        table.addRow(getString(R.string.WalletStakingRowRate), LocaleController.formatString(R.string.WalletStakingRatePerYear, formatApr(info.apr)));
        // forecasts for the current position at the current rate
        if (info.hasDailyProfit() && info.daily_profit > 0) {
            table.addRow(getString(R.string.WalletStakingRowPerDay), forecast(currentAccount, info.daily_profit, resourcesProvider));
        }
        if (info.hasMonthlyProfit() && info.monthly_profit > 0) {
            table.addRow(getString(R.string.WalletStakingRowPerMonth), forecast(currentAccount, info.monthly_profit, resourcesProvider));
        }
        layout.addView(table, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 0, 8, 0));

        final String note = info.halted ? getString(R.string.WalletStakingHalted) : info.deposits_closed ? getString(R.string.WalletStakingDepositsClosed) : null;
        if (note != null) {
            final TextView noteView = new TextView(context);
            noteView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            noteView.setGravity(Gravity.CENTER);
            ThemeBind.textColor(noteView, Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
            noteView.setText(note);
            layout.addView(noteView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 14, 16, 0));
        }

        if (!info.halted) {
            final LinearLayout buttons = new LinearLayout(context);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            layout.addView(buttons, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 8, 24, 8, 12));

            final ButtonWithCounterView unstake = new ButtonWithCounterView(context, resourcesProvider).setRound();
            unstake.setColor(Theme.getColor(Theme.key_color_red, resourcesProvider));
            unstake.setText(withSign(false, getString(R.string.WalletStakingUnstake), Theme.getColor(Theme.key_color_red, resourcesProvider)), false);
            unstake.setOnClickListener(v -> {
                sheet.dismiss();
                onUnstake.run();
            });
            buttons.addView(unstake, LayoutHelper.createLinear(0, 48, 1f, 0, 0, info.deposits_closed ? 0 : 5, 0));

            if (!info.deposits_closed) {
                final ButtonWithCounterView more = new ButtonWithCounterView(context, resourcesProvider).setRound();
                more.setText(withSign(true, getString(R.string.WalletStakingStakeMore), Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)), false);
                more.setOnClickListener(v -> {
                    sheet.dismiss();
                    onStakeMore.run();
                });
                buttons.addView(more, LayoutHelper.createLinear(0, 48, 1f, 5, 0, 0, 0));
            }
        } else {
            layout.setPadding(layout.getPaddingLeft(), layout.getPaddingTop(), layout.getPaddingRight(), dp(16));
        }

        final ImageView close = new ImageView(context);
        close.setScaleType(ImageView.ScaleType.CENTER);
        close.setImageResource(R.drawable.ic_close_white);
        ThemeBind.colorFilter(close, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider, PorterDuff.Mode.SRC_IN);
        ThemeBind.selectorBackground(close, Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), Theme.RIPPLE_MASK_CIRCLE_20DP), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        close.setContentDescription(getString(R.string.Close));
        close.setOnClickListener(v -> sheet.dismiss());
        root.addView(close, LayoutHelper.createFrame(40, 40, Gravity.LEFT | Gravity.TOP, 8, 0, 0, 0));

        sheet.setCustomView(root);
        sheet.show();
    }

    /** "💎 1,000 ≈$1,600": the amount and, in gray, its value in the local currency when it's known. */
    private static CharSequence withCurrency(int currentAccount, CharSequence amount, long nanos, Theme.ResourcesProvider resourcesProvider) {
        return withCurrency(currentAccount, amount, nanos, false, resourcesProvider);
    }

    /** With manyZeros a small value keeps its significant digits ("≈$0.000632") instead of rounding to zero. */
    private static CharSequence withCurrency(int currentAccount, CharSequence amount, long nanos, boolean manyZeros, Theme.ResourcesProvider resourcesProvider) {
        final SpannableStringBuilder sb = new SpannableStringBuilder(amount);
        final CharSequence usd = GramWallet.getInstance(currentAccount).formatCurrency(Math.abs(nanos), manyZeros);
        if (!TextUtils.isEmpty(usd)) {
            final int from = sb.length();
            sb.append(" ≈").append(usd);
            sb.setSpan(new ForegroundColorSpanThemable(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider), from, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    /** "💎 0.95 ≈$0.74": a forecast, small ones in the local currency with their significant digits. */
    private static CharSequence forecast(int currentAccount, long nanos, Theme.ResourcesProvider resourcesProvider) {
        return withCurrency(currentAccount, gramAmount(formatProfit(nanos, false), false), nanos, true, resourcesProvider);
    }

    /** Profits are small: two decimals from 0.01 on, below that as many as the amount needs, so a small one isn't shown as 0. */
    public static String formatProfit(long nanos, boolean signed) {
        final long abs = Math.abs(nanos);
        final String value = abs >= 10_000_000L ? formatGrouped(abs) : GramWallet.formatGrams(abs);
        if (nanos < 0) return "−" + value;
        return signed && nanos > 0 ? "+" + value : value;
    }

    /** The diamond and the title on top of the staking sheets. */
    private static LinearLayout sheetLayout(Context context, int titleRes, Theme.ResourcesProvider resourcesProvider) {
        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(8), 0, dp(8), 0);

        final WalletDiamondView diamond = new WalletDiamondView(context, 110);
        layout.addView(diamond, LayoutHelper.createLinear(110, 110, Gravity.CENTER_HORIZONTAL, 0, 16, 0, 8));

        final TextView title = new TextView(context);
        title.setGravity(Gravity.CENTER);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        title.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(title, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        title.setText(getString(titleRes));
        layout.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 0, 8, 24));
        return layout;
    }

    /** A white circle with a plus or a minus cut in the button's color, before the label. */
    private static CharSequence withSign(boolean plus, CharSequence text, int buttonColor) {
        final SpannableStringBuilder sb = new SpannableStringBuilder("S");
        final ColoredImageSpan icon = new ColoredImageSpan(new SignDrawable(plus, buttonColor), ColoredImageSpan.ALIGN_CENTER);
        icon.recolorDrawable = false;
        icon.setSize(dp(SignDrawable.SIZE));
        // the icon and a 7 dp gap to the label's ink (its first glyph brings ~1.3 dp of side bearing)
        icon.setWidth(dp(SignDrawable.SIZE + 5.67f));
        sb.setSpan(icon, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(text);
        return sb;
    }

    private static class SignDrawable extends Drawable {
        static final int SIZE = 18;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean plus;
        private final int signColor;

        SignDrawable(boolean plus, int signColor) {
            this.plus = plus;
            this.signColor = signColor;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            final Rect b = getBounds();
            final float cx = b.exactCenterX(), cy = b.exactCenterY(), r = Math.min(b.width(), b.height()) / 2f;
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(cx, cy, r, paint);
            paint.setColor(signColor);
            // an 18 dp circle with a 10.67 x 2.67 dp bar, as in the design
            final float half = r * (10.67f / SIZE), thick = r * (2.67f / SIZE);
            canvas.drawRoundRect(cx - half, cy - thick, cx + half, cy + thick, thick, thick, paint);
            if (plus) {
                canvas.drawRoundRect(cx - thick, cy - half, cx + thick, cy + half, thick, thick, paint);
            }
        }

        @Override
        public int getIntrinsicWidth() {
            return dp(SIZE);
        }

        @Override
        public int getIntrinsicHeight() {
            return dp(SIZE);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {}

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static View featureRow(Context context, int icon, CharSequence header, CharSequence text, Theme.ResourcesProvider resourcesProvider) {
        final FrameLayout row = new FrameLayout(context);
        final ImageView imageView = new ImageView(context);
        imageView.setScaleType(ImageView.ScaleType.CENTER);
        imageView.setImageResource(icon);
        ThemeBind.colorFilter(imageView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider, PorterDuff.Mode.SRC_IN);
        row.addView(imageView, LayoutHelper.createFrame(28, 28, Gravity.TOP | Gravity.LEFT, 0, 2, 0, 0));

        final LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        row.addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.FILL_HORIZONTAL, 44, 0, 0, 0));

        final TextView headerView = new TextView(context);
        headerView.setTypeface(AndroidUtilities.bold());
        headerView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        ThemeBind.textColor(headerView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        headerView.setText(header);
        texts.addView(headerView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 2));

        final TextView textView = new TextView(context);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
        textView.setText(text);
        texts.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return row;
    }

    /** A green circle with the growth icon, the card's and the stake screen's. */
    public static ImageView growthIcon(Context context, int sizeDp) {
        final ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        icon.setImageResource(R.drawable.filled_gram_earnings);
        icon.setColorFilter(0xFFFFFFFF);
        icon.setBackground(Theme.createCircleDrawable(dp(sizeDp), IconBackgroundColors.GREEN.top, IconBackgroundColors.GREEN.bottom));
        return icon;
    }

    /**
     * The wallet screen's staking block under Add Funds / Send: before staking a row offering it, then the position
     * (opening its sheet) with a footer offering to stake the rest of the balance.
     */
    public static class Card extends LinearLayout {
        private final Theme.ResourcesProvider resourcesProvider;
        private final TextView titleView;
        private final TextView subtitleView;
        private final LinkSpanDrawable.LinksTextView footerView;
        private final Runnable onStakeMore;

        public Card(Context context, Theme.ResourcesProvider resourcesProvider, Runnable onClick, Runnable onStakeMore) {
            super(context);
            this.resourcesProvider = resourcesProvider;
            this.onStakeMore = onStakeMore;
            setOrientation(VERTICAL);
            setPadding(dp(16), 0, dp(16), dp(12));
            // the row takes its own touches: the list's item press would otherwise claim the ones around the card
            setClickable(true);

            final FrameLayout card = new FrameLayout(context);
            ThemeBind.selectorBackground(card, Theme.createRadSelectorDrawable(
                Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider),
                Theme.blendOver(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider), Theme.getColor(Theme.key_listSelector, resourcesProvider)),
                20, 20
            ), ThemeBind.of(Theme.key_windowBackgroundWhite), ThemeBind.blendOver(Theme.key_windowBackgroundWhite, Theme.key_listSelector), resourcesProvider);
            addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 72));
            card.addView(growthIcon(context, 44), LayoutHelper.createFrame(44, 44, Gravity.LEFT | Gravity.CENTER_VERTICAL, 14, 0, 0, 0));

            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(VERTICAL);
            card.addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 72, 0, 40, 0));

            titleView = new TextView(context);
            titleView.setSingleLine(true);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            titleView.setTypeface(AndroidUtilities.bold());
            ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            texts.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            subtitleView = new TextView(context);
            subtitleView.setSingleLine(true);
            subtitleView.setEllipsize(TextUtils.TruncateAt.END);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            texts.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            final ImageView arrowView = new ImageView(context);
            arrowView.setImageResource(R.drawable.attach_arrow_right);
            ThemeBind.colorFilter(arrowView, Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider, PorterDuff.Mode.SRC_IN);
            card.addView(arrowView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 16, 0));

            footerView = new LinkSpanDrawable.LinksTextView(context, resourcesProvider);
            footerView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            ThemeBind.textColor(footerView, Theme.key_windowBackgroundWhiteGrayText4, resourcesProvider);
            ThemeBind.linkTextColor(footerView, Theme.key_featuredStickers_addButton, resourcesProvider);
            addView(footerView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 10, 16, 4));

            card.setOnClickListener(v -> onClick.run());
        }

        public void set(TL_wallet.walletStakingInfo info, long balance, boolean updating) {
            final String apr = formatApr(info.apr);
            final boolean position = info.staked > 0;
            if (!position) {
                titleView.setText(LocaleController.formatString(R.string.WalletStakingCardEarn, apr));
                ThemeBind.textColor(subtitleView, Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
                subtitleView.setText(getString(R.string.WalletStakingCardWithdrawAnyTime));
            } else {
                titleView.setText(LocaleController.formatSpannable(R.string.WalletStakingStaked, GramWallet.formatGramsWithUnit(formatGrouped(info.staked))));
                if (updating) {
                    ThemeBind.textColor(subtitleView, Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
                    subtitleView.setText(getString(R.string.WalletStakingUpdating));
                } else {
                    ThemeBind.textColor(subtitleView, Theme.key_color_green, resourcesProvider);
                    subtitleView.setText(LocaleController.formatSpannable(R.string.WalletStakingAprPerYear, apr, formatEstimate(yearly(info.staked, info.apr))));
                }
            }

            CharSequence footer = null;
            if (info.halted) {
                footer = getString(R.string.WalletStakingHalted);
            } else if (position && info.deposits_closed) {
                footer = getString(R.string.WalletStakingDepositsClosed);
            } else if (position && !updating) {
                final long remaining = maxStake(balance);
                if (remaining >= GramWalletStaking.MIN_STAKE) {
                    footer = AndroidUtilities.replaceCharSequence("%1$s",
                            AndroidUtilities.replaceSingleTag(getString(R.string.WalletStakingFooterMore), Theme.key_featuredStickers_addButton, AndroidUtilities.REPLACING_TAG_TYPE_LINK, onStakeMore, resourcesProvider),
                            formatEstimate(yearly(remaining, info.apr)));
                }
            }
            footerView.setText(footer);
            footerView.setVisibility(footer != null ? VISIBLE : GONE);
        }
    }
}
