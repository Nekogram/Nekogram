package org.telegram.ui.Gifts;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.replaceTags;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.AppGlobalConfig;
import org.telegram.messenger.BillingController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stars.BalanceCloud;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.Wallet.WalletActivity;

/**
 * The price of a gift listed on Fragment from the built-in wallet (layer 234), in the style of "Offer to Buy"
 * ({@link OnchainOfferSheet}): a gray sheet, the price in a white card, the hint under it, the wallet's balance pill
 * above the sheet (the listing's contract fee is paid from the wallet).
 */
public class OnchainSellPriceSheet extends BottomSheet {

    private static final int ERROR_TOO_SMALL = 1;
    private static final int ERROR_TOO_BIG = 1 << 1;

    private final long minAmount;
    private final long maxAmount;

    private final EditTextBoldCursor amountField;
    private final TextView usdView;
    private final TextView amountHint;
    private final ButtonWithCounterView button;

    private final TextView titleView;
    private long amount;
    private int error;
    /** The price sheet of a fixed price sale's "Change Price": the current price filled in, its own texts. */
    private boolean changePrice;
    /** The lot's price now (nanograms): "Change Price" to the same price is a paid transaction that changes nothing. */
    private long currentAmount;
    /** The current price is being put into the field as it is, with all its decimals (typing keeps two). */
    private boolean prefilling;
    /** Listing as a standalone fixed price sale ("Sell at Fixed Price"), not a legacy Fragment listing. */
    private boolean fixedSale;

    public OnchainSellPriceSheet(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider, Utilities.Callback<Long> onPrice) {
        super(context, true, resourcesProvider);
        this.currentAccount = currentAccount;
        final AppGlobalConfig config = MessagesController.getInstance(currentAccount).config;
        this.minAmount = Math.max(config.tonStarGiftResaleAmountMin.get(), 10_000_000L);
        this.maxAmount = config.tonStarGiftResaleAmountMax.get();
        smoothKeyboardAnimationEnabled = true;
        waitingKeyboard = true;
        setBackgroundColorKey(Theme.key_windowBackgroundGray);
        fixNavigationBarKey(Theme.key_windowBackgroundGray);
        behindKeyboardColorKey = Theme.key_windowBackgroundGray; // the strip under the sheet (keyboard, navigation bar)

        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        titleView = new TextView(context);
        titleView.setText(getString(R.string.GiftOnchainSellTitle));
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        layout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52, 22, 0, 22, 4));

        /* Price in Grams */

        final LinearLayout amountCard = OnchainOfferSheet.card(context, resourcesProvider);
        layout.addView(amountCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 12, 0, 12, 0));

        final TextView amountTitle = new TextView(context);
        amountTitle.setText(getString(R.string.GiftOnchainSellPriceHeader));
        amountTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        amountTitle.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(amountTitle, Theme.key_windowBackgroundWhiteBlueHeader, resourcesProvider);
        amountCard.addView(amountTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 18, 15, 18, 0));

        final FrameLayout amountRow = new FrameLayout(context);
        amountCard.addView(amountRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52, 0, 2, 0, 4));

        final ImageView gramIcon = new ImageView(context);
        gramIcon.setImageResource(R.drawable.mini_gram_72);
        amountRow.addView(gramIcon, LayoutHelper.createFrame(22, 22, Gravity.LEFT | Gravity.CENTER_VERTICAL, 18, 0, 0, 0));

        amountField = new EditTextBoldCursor(context);
        amountField.setCursorSize(dp(22));
        amountField.setCursorWidth(1.5f);
        amountField.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        amountField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        amountField.setMaxLines(1);
        amountField.setSingleLine(true);
        amountField.setBackground(null);
        amountField.setPadding(0, 0, 0, 0);
        amountField.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amountField.setFilters(new InputFilter[]{ new InputFilter.LengthFilter(Long.toString(maxAmount / 1_000_000_000L).length() + 3) });
        amountField.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText2, resourcesProvider));
        amountField.setHintText("0");
        amountField.setHintColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText, resourcesProvider));
        amountRow.addView(amountField, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 50, 0, 120, 0));

        usdView = new TextView(context);
        usdView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        usdView.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        usdView.setSingleLine(true);
        ThemeBind.textColor(usdView, Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
        amountRow.addView(usdView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 18, 0));

        amountHint = new TextView(context);
        amountHint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        layout.addView(amountHint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 9, 24, 0));

        /* Button */

        button = new ButtonWithCounterView(context, resourcesProvider).setRound();
        button.setOnClickListener(v -> {
            if (!button.isEnabled() || button.isLoading()) return;
            AndroidUtilities.hideKeyboard(amountField);
            onPrice.run(amount);
        });
        layout.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 12, 22, 12, 12));

        setCustomView(layout);

        /* Balance of the wallet, above the sheet */

        final BalanceCloud balanceCloud = new BalanceCloud(context, currentAccount, AmountUtils.Currency.TON, resourcesProvider);
        balanceCloud.setWalletBalance();
        ScaleStateListAnimator.apply(balanceCloud);
        balanceCloud.setOnClickListener(v -> {
            final BaseFragment fragment = LaunchActivity.getSafeLastFragment();
            if (fragment != null) fragment.presentFragment(new WalletActivity());
        });
        container.addView(balanceCloud, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL,
            0, AndroidUtilities.statusBarHeight / AndroidUtilities.density + 8, 0, 0));

        amountField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                final String str = s == null ? "" : s.toString();
                final int dot = str.indexOf('.');
                if (!prefilling && dot >= 0 && str.length() - dot - 1 > 2) {
                    s.delete(dot + 3, str.length());
                    return;
                }
                final boolean empty = str.isEmpty() || ".".equals(str);
                final AmountUtils.Amount parsed = empty ? null : AmountUtils.Amount.fromDecimal(str, AmountUtils.Currency.TON);
                if (!empty && parsed == null) {
                    // past Long.MAX_VALUE nanotons (the length filter lets ten digits through): drop what was just typed,
                    // the rest is already over the limit and says so
                    s.delete(str.length() - 1, str.length());
                    return;
                }
                setAmount(empty ? 0 : parsed.asNano());
            }
        });

        setAmount(0);
    }

    /** "Sell at Fixed Price": its title and the fixed sale's note. */
    public OnchainSellPriceSheet setFixedSale(boolean fixedSale) {
        this.fixedSale = fixedSale;
        if (!changePrice) {
            titleView.setText(getString(fixedSale ? R.string.GiftOnchainSellFixed : R.string.GiftOnchainSellTitle));
        }
        setAmount(amount);
        return this;
    }

    /** "Change Price" of an active fixed price sale, starting from its current price (nanograms). */
    public OnchainSellPriceSheet setChangePrice(long currentAmount) {
        changePrice = true;
        this.currentAmount = currentAmount;
        titleView.setText(getString(R.string.Gift2ChangePrice));
        if (currentAmount > 0) {
            // as it is: a price with more than two decimals (set elsewhere) isn't cut to the two that typing allows,
            // and the field's length filter (sized for typed prices) doesn't cut it either
            final String text = AmountUtils.Amount.fromNano(currentAmount, AmountUtils.Currency.TON).asDecimalString();
            final InputFilter[] filters = amountField.getFilters();
            amountField.setFilters(new InputFilter[0]);
            prefilling = true;
            amountField.setText(text);
            prefilling = false;
            amountField.setFilters(filters);
            amountField.setSelection(amountField.length());
        }
        setAmount(amount);
        return this;
    }

    private void setAmount(long amount) {
        this.amount = amount;
        error = 0;
        if (amount > maxAmount) error |= ERROR_TOO_BIG;
        if (amount > 0 && amount < minAmount) error |= ERROR_TOO_SMALL;

        ThemeBind.textColor(amountField, error == 0 ? Theme.key_windowBackgroundWhiteBlackText : Theme.key_text_RedBold, resourcesProvider);
        final double usd = amount / 1_000_000_000.0 * MessagesController.getInstance(currentAccount).config.tonUsdRate.get();
        usdView.setText(BillingController.getInstance().formatCurrency((long) (usd * 100), "USD", 2));

        if ((error & ERROR_TOO_BIG) != 0) {
            amountHint.setText(replaceTags(formatString(R.string.GiftOnchainSellPriceHigh, AmountUtils.Amount.fromNano(maxAmount, AmountUtils.Currency.TON).asFormatString())));
        } else if ((error & ERROR_TOO_SMALL) != 0) {
            amountHint.setText(replaceTags(formatString(R.string.GiftOnchainSellPriceLow, AmountUtils.Amount.fromNano(minAmount, AmountUtils.Currency.TON).asFormatString())));
        } else {
            // the price is what the buyer pays; what the seller receives of it is on the confirmation
            amountHint.setText(getString(changePrice || fixedSale ? R.string.GiftOnchainSellHintBuyerPays : R.string.GiftOnchainSellHint));
        }
        ThemeBind.textColor(amountHint, error == 0 ? Theme.key_windowBackgroundWhiteGrayText : Theme.key_text_RedBold, resourcesProvider);

        button.setText(formatString(changePrice ? R.string.GiftOnchainChangePriceButton : R.string.GiftOnchainSellPriceButton, AmountUtils.Amount.fromNano(amount, AmountUtils.Currency.TON).asDecimalString()), true);
        final boolean enabled = amount > 0 && error == 0 && !(changePrice && amount == currentAmount);
        button.setEnabled(enabled);
        button.setClickable(enabled);
        button.animate().alpha(enabled ? 1f : 0.6f).setDuration(180L).start();
    }

    @Override
    public void show() {
        super.show();
        AndroidUtilities.runOnUIThread(() -> {
            amountField.requestFocus();
            AndroidUtilities.showKeyboard(amountField);
        }, 50);
    }
}
