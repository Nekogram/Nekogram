package org.telegram.ui.Stars;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BillingController;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LinkSpanDrawable;

public class BalanceCloud extends LinearLayout implements NotificationCenter.NotificationCenterDelegate {

    private final int currentAccount;
    private final Theme.ResourcesProvider resourcesProvider;

    private final TextView textView1;
    private final LinkSpanDrawable.LinksTextView textView2;
    private AmountUtils.Currency currency;

    public BalanceCloud(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
        this(context, currentAccount, AmountUtils.Currency.STARS, resourcesProvider);
    }

    public BalanceCloud(Context context, int currentAccount, AmountUtils.Currency currency, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.currentAccount = currentAccount;
        this.resourcesProvider = resourcesProvider;
        this.currency = currency;

        setOrientation(VERTICAL);
        setPadding(dp(18), dp(9), dp(18), dp(9));
        ThemeBind.fillBackground(this, Theme.createRoundRectDrawable(dp(24), Theme.getColor(Theme.key_undo_background, resourcesProvider)), ThemeBind.of(Theme.key_undo_background), resourcesProvider);

        textView1 = new TextView(context);
        textView1.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        ThemeBind.textColor(textView1, Theme.key_undo_infoColor, resourcesProvider);
        textView1.setGravity(Gravity.CENTER);
        addView(textView1, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, Gravity.CENTER, 0, 0, 0, 0));

        textView2 = new LinkSpanDrawable.LinksTextView(context, resourcesProvider);
        textView2.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        textView2.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(LocaleController.getString(R.string.Gift2MessageStarsInfoLink), () -> {
            new StarsIntroActivity.StarsOptionsSheet(context, resourcesProvider).show();
        }), true, dp(8f / 3f), dp(1)));
        textView2.setGravity(Gravity.CENTER);
        addView(textView2, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, Gravity.CENTER, 0, 1, 0, 0));

        updateBalance(false);
    }

    public void setCurrency(AmountUtils.Currency currency, boolean animated) {
        if (this.currency != currency) {
            this.currency = currency;
            updateBalance(animated);
        }

    }

    private final ColoredImageSpan[] coloredImageSpansTon = new ColoredImageSpan[1];

    private boolean walletBalance;

    /** Shows the built-in wallet's Gram balance instead of the Stars/TON earnings balance. */
    public void setWalletBalance() {
        walletBalance = true;
        currency = AmountUtils.Currency.TON;
        // Design "Offer to Buy": a light one-line pill "Balance: 💎 1,434.45 ›".
        setPadding(dp(14), dp(7), dp(12), dp(7));
        ThemeBind.fillBackground(this, Theme.createRoundRectDrawable(dp(18), Theme.getColor(Theme.key_dialogBackground, resourcesProvider)), ThemeBind.of(Theme.key_dialogBackground), resourcesProvider);
        setElevation(dp(2));
        ThemeBind.textColor(textView1, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        textView1.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        textView2.setVisibility(GONE);
        if (org.telegram.ui.Wallet.GramWallet.getInstance(currentAccount).getBalance() == 0) {
            org.telegram.ui.Wallet.GramWallet.getInstance(currentAccount).invalidateState();
        }
        updateBalance(false);
    }

    private boolean walletTon;

    /** In Grams the built-in wallet's balance instead of the Gram earnings', in the cloud's own look. */
    public void setWalletTon(boolean walletTon, boolean animated) {
        if (this.walletTon != walletTon) {
            this.walletTon = walletTon;
            updateBalance(animated);
        }
    }

    private void updateBalance(boolean animated) {
        final AmountUtils.Amount balance = walletBalance || walletTon && currency == AmountUtils.Currency.TON ?
            AmountUtils.Amount.fromNano(org.telegram.ui.Wallet.GramWallet.getInstance(currentAccount).getBalance(), AmountUtils.Currency.TON) :
            StarsController.getInstance(currentAccount, currency).getBalanceAmount();

        if (walletBalance) {
            final String amount = balance.round(2).asFormatString(',');
            textView1.setText(AndroidUtilities.replaceArrows(StarsIntroActivity.replaceStarsWithPlain(true,
                LocaleController.formatString(R.string.GiftOnchainOfferBalance, "⭐️ " + amount), .85f, coloredImageSpansTon), true, dp(2), dp(.5f)));
            return;
        }
        if (currency == AmountUtils.Currency.STARS) {
            textView1.setText(StarsIntroActivity.replaceStarsWithPlain(LocaleController.formatString(R.string.Gift2MessageStarsInfo, LocaleController.formatNumber(balance.asDecimal(), ',')), .60f));

            ThemeBind.textColor(textView2, Theme.key_undo_cancelColor, resourcesProvider);
            ThemeBind.linkTextColor(textView2, Theme.key_undo_cancelColor, resourcesProvider);
            textView2.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(LocaleController.getString(R.string.Gift2MessageStarsInfoLink), () -> {
                new StarsIntroActivity.StarsOptionsSheet(getContext(), resourcesProvider).show();
            }), true, dp(8f / 3f), dp(1)));
        } else if (currency == AmountUtils.Currency.TON) {
            textView1.setText(StarsIntroActivity.replaceStarsWithPlain(true, AndroidUtilities.replaceTags(LocaleController.formatString(R.string.Gift2MessageStarsInfoTON, walletTon ? balance.round(2).asFormatString(',') : balance.asDecimalString())), .60f, coloredImageSpansTon));
            coloredImageSpansTon[0].setColorKey(Theme.key_undo_cancelColor);

            final StringBuilder sb = new StringBuilder(10);
            sb.append('~');
            sb.append(BillingController.getInstance().formatCurrency((long) (balance.asDouble() * MessagesController.getInstance(currentAccount).config.tonUsdRate.get() * 100), "USD", 2));

            ThemeBind.textColor(textView2, ThemeBind.blend(Theme.key_undo_infoColor, Theme.key_undo_background, 0.33f), resourcesProvider);
            ThemeBind.linkTextColor(textView2, ThemeBind.blend(Theme.key_undo_infoColor, Theme.key_undo_background, 0.33f), resourcesProvider);
            textView2.setText(sb);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        return isEnabled() && super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateBalance(false);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.starBalanceUpdated);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.botStarsUpdated);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.walletUpdate);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.starBalanceUpdated);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.botStarsUpdated);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.walletUpdate);
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.starBalanceUpdated || id == NotificationCenter.walletUpdate && (walletBalance || walletTon)) {
            updateBalance(true);
        }
    }
}
