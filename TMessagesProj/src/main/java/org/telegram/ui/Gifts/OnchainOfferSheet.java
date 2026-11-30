package org.telegram.ui.Gifts;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.replaceTags;
import static org.telegram.messenger.LocaleController.formatPluralString;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BillingController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.AccountFrozenAlert;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stars.BalanceCloud;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.Wallet.GramWallet;
import org.telegram.ui.Wallet.WalletActivity;

/**
 * "Offer to Buy" for an on-chain gift (layer 234), paid from the built-in wallet. Designs "OutgoingOffer_2 · Offer to
 * Buy" and "OutgoingOffer_3 · Offer to Buy · insufficient funds": a gray sheet with two cards (Grams to offer, Offer
 * Duration), the wallet's balance pill above it.
 */
public class OnchainOfferSheet extends BottomSheet {

    private static final int[] DURATIONS = { 21600, 43200, 86400, 129600, 172800, 259200 };
    private static final int DEFAULT_DURATION = 172800;

    private static final int ERROR_TOO_SMALL = 1;
    private static final int ERROR_TOO_BIG = 1 << 1;
    private static final int ERROR_NOT_ENOUGH = 1 << 2;

    private final TL_stars.TL_starGiftUnique gift;
    private final long ownerDialogId;
    private final Runnable onSent;
    private final String giftName;
    private final long minAmount;
    private final long maxAmount;

    private final BalanceCloud balanceCloud;
    private final EditTextBoldCursor amountField;
    private final TextView usdView;
    private final LinkSpanDrawable.LinksTextView amountHint;
    private final TextView durationValue;
    private final ButtonWithCounterView button;

    private long amount;
    private int duration = DEFAULT_DURATION;
    private int error;

    public OnchainOfferSheet(Context context, int currentAccount, TL_stars.TL_starGiftUnique gift, long ownerDialogId,
                             Theme.ResourcesProvider resourcesProvider, Runnable onSent) {
        super(context, true, resourcesProvider);
        this.currentAccount = currentAccount;
        this.gift = gift;
        this.ownerDialogId = ownerDialogId;
        this.onSent = onSent;
        this.giftName = OnchainGiftSale.giftName(gift);
        this.minAmount = OnchainGiftOffers.minAmount(gift);
        this.maxAmount = OnchainGiftOffers.maxAmount(gift);
        smoothKeyboardAnimationEnabled = true;
        waitingKeyboard = true;
        setBackgroundColorKey(Theme.key_windowBackgroundGray);
        fixNavigationBarKey(Theme.key_windowBackgroundGray);
        behindKeyboardColorKey = Theme.key_windowBackgroundGray; // the strip under the sheet (keyboard, navigation bar)

        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        final TextView titleView = new TextView(context);
        titleView.setText(getString(R.string.GiftOfferToBuyTitle));
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        layout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52, 22, 0, 22, 4));

        /* Grams to offer */

        final LinearLayout amountCard = card(context);
        layout.addView(amountCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 12, 0, 12, 0));

        final TextView amountTitle = new TextView(context);
        amountTitle.setText(getString(R.string.GiftOnchainOfferGramsToOffer));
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

        amountHint = new LinkSpanDrawable.LinksTextView(context, resourcesProvider);
        amountHint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        amountHint.setLinkTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText2, resourcesProvider));
        layout.addView(amountHint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 9, 24, 0));

        /* Offer Duration */

        final LinearLayout durationCard = card(context);
        durationCard.setOrientation(LinearLayout.HORIZONTAL);
        durationCard.setGravity(Gravity.CENTER_VERTICAL);
        layout.addView(durationCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50, 12, 20, 12, 0));

        final TextView durationTitle = new TextView(context);
        durationTitle.setText(getString(R.string.GiftOfferDuration));
        durationTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        ThemeBind.textColor(durationTitle, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        durationCard.addView(durationTitle, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 18, 0, 8, 0));

        durationValue = new TextView(context);
        durationValue.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        durationValue.setGravity(Gravity.CENTER_VERTICAL);
        durationValue.setCompoundDrawablePadding(dp(4));
        ThemeBind.textColor(durationValue, Theme.key_windowBackgroundWhiteBlueText2, resourcesProvider);
        durationCard.addView(durationValue, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));
        durationCard.setOnClickListener(v -> showDurations(durationValue));

        final TextView durationHint = new TextView(context);
        durationHint.setText(getString(R.string.GiftOnchainOfferDurationInfo));
        durationHint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        ThemeBind.textColor(durationHint, Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
        layout.addView(durationHint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 9, 24, 0));

        /* Button */

        button = new ButtonWithCounterView(context, resourcesProvider).setRound();
        button.setOnClickListener(v -> send());
        layout.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 12, 22, 12, 12));

        setCustomView(layout);

        /* Balance of the wallet, above the sheet */

        balanceCloud = new BalanceCloud(context, currentAccount, AmountUtils.Currency.TON, resourcesProvider);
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
                if (dot >= 0 && str.length() - dot - 1 > 2) {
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

        setDuration(DEFAULT_DURATION);
        setAmount(0);
    }

    private LinearLayout card(Context context) {
        return card(context, resourcesProvider);
    }

    /** A white card with rounded corners on the gray sheet (Grams to offer, Offer Duration; the Fragment price; the off-chain offer). */
    public static LinearLayout card(Context context, Theme.ResourcesProvider resourcesProvider) {
        final LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        ThemeBind.fillBackground(card, Theme.createRoundRectDrawable(dp(16), Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)),
            ThemeBind.of(Theme.key_windowBackgroundWhite), resourcesProvider);
        return card;
    }

    private void setAmount(long amount) {
        this.amount = amount;
        error = 0;
        if (amount > maxAmount) error |= ERROR_TOO_BIG;
        if (amount > 0 && amount < minAmount) error |= ERROR_TOO_SMALL;
        // the offer is funded with the amount entered, the platform's fee inside it (the contract's budget and the
        // network fee are known only once the server prepared it, the confirmation checks those)
        if (amount > 0 && amount <= maxAmount && GramWallet.getInstance(currentAccount).getBalance() < amount) error |= ERROR_NOT_ENOUGH;

        ThemeBind.textColor(amountField, error == 0 ? Theme.key_windowBackgroundWhiteBlackText : Theme.key_text_RedBold, resourcesProvider);
        final double usd = amount / 1_000_000_000.0 * MessagesController.getInstance(currentAccount).config.tonUsdRate.get();
        usdView.setText(BillingController.getInstance().formatCurrency((long) (usd * 100), "USD", 2));
        updateHint();

        final AmountUtils.Amount value = AmountUtils.Amount.fromNano(amount, AmountUtils.Currency.TON);
        button.setText(formatString(R.string.GiftOnchainOfferButton, value.asDecimalString()), true);
        final boolean enabled = amount > 0 && error == 0;
        button.setEnabled(enabled);
        button.setClickable(enabled);
        button.animate().alpha(enabled ? 1f : 0.6f).setDuration(180L).start();
    }

    private void updateHint() {
        amountHint.setOnClickListener(null);
        if ((error & ERROR_TOO_BIG) != 0) {
            amountHint.setText(replaceTags(formatString(R.string.GiftOnchainOfferGramsHigh, AmountUtils.Amount.fromNano(maxAmount, AmountUtils.Currency.TON).round(2).asFormatString(), giftName)));
        } else if ((error & ERROR_TOO_SMALL) != 0) {
            amountHint.setText(replaceTags(formatString(R.string.GiftOnchainOfferGramsLow, AmountUtils.Amount.fromNano(minAmount, AmountUtils.Currency.TON).roundUp(2).asFormatString(), giftName)));
        } else if ((error & ERROR_NOT_ENOUGH) != 0) {
            // "Insufficient funds." in red, "Deposit funds ›" in blue: opens the wallet's Add Funds
            final SpannableStringBuilder sb = new SpannableStringBuilder(AndroidUtilities.replaceArrows(getString(R.string.GiftOnchainOfferInsufficient), true, dp(8f / 3f), dp(1)));
            final int start = sb.toString().indexOf('.') + 1;
            if (start > 0 && start < sb.length()) {
                sb.setSpan(new ForegroundColorSpan(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText2, resourcesProvider)), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            amountHint.setText(sb);
            amountHint.setOnClickListener(v -> WalletActivity.openWalletQRAlert(getContext(), currentAccount, resourcesProvider));
        } else {
            amountHint.setText(replaceTags(formatString(R.string.GiftOnchainOfferGramsInfo, giftName)));
        }
        ThemeBind.textColor(amountHint, error == 0 ? Theme.key_windowBackgroundWhiteGrayText : Theme.key_text_RedBold, resourcesProvider);
    }

    private void setDuration(int duration) {
        this.duration = duration;
        durationValue.setText(formatPluralString("GiftOfferHours", duration / 3600));
        final android.graphics.drawable.Drawable arrows = getContext().getResources().getDrawable(R.drawable.arrows_select).mutate();
        arrows.setColorFilter(new android.graphics.PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText2, resourcesProvider), android.graphics.PorterDuff.Mode.SRC_IN));
        durationValue.setCompoundDrawablesWithIntrinsicBounds(null, null, arrows, null);
    }

    private void showDurations(View anchor) {
        final ItemOptions options = ItemOptions.makeOptions(container, resourcesProvider, anchor);
        for (int d : DURATIONS) {
            options.addChecked(d == duration, formatPluralString("GiftOfferHours", d / 3600), () -> setDuration(d));
        }
        options.setGravity(Gravity.RIGHT);
        // the sheet's glass menu, growing out of "48 hours ⇕"
        showSimpleMenu(anchor, options, true); // down from the row, up over it only when the room below runs out
    }

    private void send() {
        if (!button.isEnabled() || button.isLoading()) return;
        if (MessagesController.getInstance(currentAccount).isFrozen()) {
            AccountFrozenAlert.show(currentAccount);
            return;
        }
        AndroidUtilities.hideKeyboard(amountField);
        final long amount = this.amount;
        final int duration = this.duration;
        button.setLoading(true);
        // a retry of the same offer (amount and duration) reuses its intent, other terms make a new one
        OnchainGiftOffers.intentRandomId(currentAccount, gift.slug, amount, duration, randomId -> {
            if (isDismissed()) return;
            OnchainGiftOffers.send(getContext(), currentAccount, gift, ownerDialogId, amount, duration, randomId, resourcesProvider,
                button::setLoading, BulletinFactory.of(container, resourcesProvider), () -> {
                    if (onSent != null) onSent.run();
                    dismiss();
                }, () -> OnchainGiftOffers.forgetIntents(currentAccount, gift.slug));
        });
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
