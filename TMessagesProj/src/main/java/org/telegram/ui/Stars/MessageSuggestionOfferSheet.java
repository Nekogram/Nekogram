package org.telegram.ui.Stars;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.AppGlobalConfig;
import org.telegram.messenger.BillingController;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageSuggestionParams;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.ui.AccountFrozenAlert;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.Forum.ForumUtilities;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.OutlineTextContainerView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.util.concurrent.TimeUnit;

/**
 * Price and publishing time of a suggested post in a channel's direct messages. Offers are made in Stars only;
 * a post that already has a price in Grams opens here with an empty Stars price.
 */
public class MessageSuggestionOfferSheet extends BottomSheet {
    private final @Nullable BalanceCloud balanceCloud;
    private final boolean isMonoForumAdmin;
    private final int mode;

    private final OutlineTextContainerView starsCountEditOutline;
    private final EditTextBoldCursor starsCountEditField;
    private final TextView starsCountEditHint;

    private final EditTextBoldCursor publishingTimeField;
    private final ButtonWithCounterView buttonView;
    private final AnimatedTextView dollarsEqView;

    private final AmountUtils.Amount inputAmountMin;
    private final AmountUtils.Amount inputAmountMax;
    private AmountUtils.Amount inputAmount;

    private long selectedTime = -1;

    private static final int ERROR_FLAG_INCORRECT_INPUT = 1;
    private static final int ERROR_FLAG_AMOUNT_TOO_SMALL = 1 << 1;
    private static final int ERROR_FLAG_AMOUNT_TOO_BIG = 1 << 2;

    private int inputAmountError;
    private boolean balanceCloudVisible;

    @Override
    protected boolean isTouchOutside(float x, float y) {
        if (balanceCloudVisible && balanceCloud != null && x >= balanceCloud.getX() && x <= balanceCloud.getX() + balanceCloud.getWidth() && y >= balanceCloud.getY() && y <= balanceCloud.getY() + balanceCloud.getHeight())
            return false;
        return super.isTouchOutside(x, y);
    }

    public static final int MODE_INPUT = 0;
    public static final int MODE_EDIT = 1;

    public MessageSuggestionOfferSheet(
        Context context,
        int currentAccount,
        long dialogId,
        MessageSuggestionParams startParams,
        ChatActivity chatActivity,
        Theme.ResourcesProvider resourcesProvider,
        int mode,
        Utilities.Callback<MessageSuggestionParams> callback
    ) {
        super(context, true, resourcesProvider);
        this.mode = mode;

        waitingKeyboard = true;
        smoothKeyboardAnimationEnabled = true;
        isMonoForumAdmin = ChatObject.canManageMonoForum(currentAccount, dialogId);

        final AppGlobalConfig config = MessagesController.getInstance(currentAccount).config;
        inputAmountMin = AmountUtils.Amount.fromDecimal(
            config.starsSuggestedPostAmountMin.get(),
            AmountUtils.Currency.STARS);
        inputAmountMax = AmountUtils.Amount.fromDecimal(
            config.starsSuggestedPostAmountMax.get(),
            AmountUtils.Currency.STARS);

        if (!isMonoForumAdmin) {
            balanceCloud = new BalanceCloud(context, currentAccount, resourcesProvider);
            balanceCloud.setScaleX(0.6f);
            balanceCloud.setScaleY(0.6f);
            balanceCloud.setAlpha(0.0f);
            balanceCloud.setEnabled(false);
            balanceCloud.setClickable(false);
            container.addView(balanceCloud, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 48, 0, 0));
            ScaleStateListAnimator.apply(balanceCloud);
            balanceCloud.setOnClickListener(v -> new StarsIntroActivity.StarsOptionsSheet(context, resourcesProvider).show());
        } else {
            balanceCloud = null;
        }

        fixNavigationBarKey(Theme.key_dialogBackground);

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);


        /* Header */

        LinearLayout headerLayout = new LinearLayout(context);
        headerLayout.setOrientation(LinearLayout.HORIZONTAL);
        layout.addView(headerLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 56, Gravity.TOP | Gravity.FILL_HORIZONTAL, 0, 0, 0, 0));

        TextView titleView = new TextView(context);
        ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        titleView.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        titleView.setText(getString(mode == MODE_INPUT ?
            R.string.PostSuggestionsOfferTitle:
            R.string.PostSuggestionsOfferChangeTitle
        ));
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        headerLayout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, 1f, Gravity.FILL, 18 + 4, 0, 18 + 4, 0));

        ImageView closeView = new ImageView(context);
        closeView.setScaleType(ImageView.ScaleType.CENTER);
        closeView.setImageResource(R.drawable.ic_close_white);
        ThemeBind.colorFilter(closeView, Theme.key_dialogEmptyImage, resourcesProvider, PorterDuff.Mode.SRC_IN);
        ScaleStateListAnimator.apply(closeView);
        closeView.setOnClickListener(v -> dismiss());
        headerLayout.addView(closeView, LayoutHelper.createLinear(48, 48, 0, Gravity.CENTER_VERTICAL | Gravity.RIGHT, 0, 0, 6, 0));

        starsCountEditField = new EditTextBoldCursor(context);

        /* Body */

        LinearLayout bodyLayout = new LinearLayout(context);
        bodyLayout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(bodyLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 1f));



        {
            starsCountEditOutline = new OutlineTextContainerView(context);
            starsCountEditField.setCursorSize(dp(20));
            starsCountEditField.setCursorWidth(1.5f);
            starsCountEditField.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            starsCountEditField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            starsCountEditField.setMaxLines(1);
            starsCountEditField.setBackground(null);
            starsCountEditField.setPadding(dp(42), dp(16), dp(16), dp(16));
            ThemeBind.textColor(starsCountEditField, Theme.key_windowBackgroundWhiteBlackText);
            starsCountEditField.requestFocus();

            starsCountEditOutline.setLeftPadding(dp(28));
            starsCountEditOutline.attachEditText(starsCountEditField);
            starsCountEditOutline.animateSelection(true, startParams.amount != null && !startParams.amount.isZero(), false);
            starsCountEditOutline.setForceUseCenter2(true);

            starsCountEditField.setOnFocusChangeListener((v, hasFocus) ->
                starsCountEditOutline.animateSelection(hasFocus, !TextUtils.isEmpty(starsCountEditField.getText())));

            starsCountEditOutline.addView(starsCountEditField, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
            bodyLayout.addView(starsCountEditOutline, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 18, 0, 18, 0));

            final ImageView iconStars = new ImageView(context);
            iconStars.setImageResource(R.drawable.star_small_inner);
            starsCountEditOutline.addView(iconStars, LayoutHelper.createFrame(22, 22, Gravity.LEFT | Gravity.CENTER_VERTICAL, 14, 0, 0, 0));

            dollarsEqView = new AnimatedTextView(context);
            ThemeBind.textColor(dollarsEqView, Theme.key_windowBackgroundWhiteGrayText);
            dollarsEqView.setTextSize(dp(13));
            dollarsEqView.setGravity(Gravity.RIGHT);
            starsCountEditOutline.addView(dollarsEqView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 16, 0));

            starsCountEditHint = new TextView(context);
            ThemeBind.textColor(starsCountEditHint, Theme.key_windowBackgroundWhiteGrayText);
            starsCountEditHint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            bodyLayout.addView(starsCountEditHint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.FILL_HORIZONTAL, 33, 4, 33, 0));
        }
        {
            publishingTimeField = new EditTextBoldCursor(context) {
                @Override
                public boolean dispatchTouchEvent(MotionEvent event) {
                    return false;
                }
            };
            publishingTimeField.setCursorSize(dp(20));
            publishingTimeField.setCursorWidth(1.5f);
            publishingTimeField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            publishingTimeField.setMaxLines(1);
            publishingTimeField.setBackground(null);
            publishingTimeField.setPadding(dp(16), dp(16), dp(16), dp(16));
            ThemeBind.textColor(publishingTimeField, Theme.key_windowBackgroundWhiteBlackText);
            publishingTimeField.setFocusable(false);
            publishingTimeField.setClickable(false);
            publishingTimeField.setEnabled(false);

            OutlineTextContainerView publishingTimeOutline = new OutlineTextContainerView(context);
            publishingTimeOutline.setText(getString(R.string.PostSuggestionsOfferTitleTime));
            publishingTimeOutline.attachEditText(publishingTimeField);
            publishingTimeOutline.addView(publishingTimeField, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 0, 0, 48, 0));
            ScaleStateListAnimator.apply(publishingTimeOutline, .02f, 1.2f);
            publishingTimeOutline.setOnClickListener(v -> AlertsCreator.createSuggestedMessageDatePickerDialog(context, selectedTime, (notify, scheduleDate, scheduleRepeatPeriod) -> {
                if (notify) {
                    setSelectedTime(scheduleDate, true);
                }
            }, resourcesProvider, AlertsCreator.SUGGEST_DATE_PICKER_MODE_EDIT).show());
            bodyLayout.addView(publishingTimeOutline, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 18, 24, 18, 0));

            ImageView iconArrow = new ImageView(context);
            iconArrow.setImageResource(R.drawable.arrow_more);
            ThemeBind.colorFilter(iconArrow, Theme.key_dialogEmptyImage, resourcesProvider, PorterDuff.Mode.SRC_IN);
            publishingTimeOutline.addView(iconArrow, LayoutHelper.createFrame(24, 24, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

            TextView publishingTimeHint = new TextView(context);
            ThemeBind.textColor(publishingTimeHint, Theme.key_windowBackgroundWhiteGrayText);
            publishingTimeHint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);

            SpannableStringBuilder ssb = new SpannableStringBuilder();
            ssb.append(AndroidUtilities.replaceTags(LocaleController.getString(R.string.PostSuggestionsAddTimeHint)));
            ssb.append(' ');
            ssb.append(AndroidUtilities.replaceTags(LocaleController.formatString(R.string.PostSuggestionsAddTimeHint2, MessagesController.getInstance(currentAccount).config.starsSuggestedPostAgeMin.get(TimeUnit.HOURS))));
            publishingTimeHint.setText(ssb);

            bodyLayout.addView(publishingTimeHint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.FILL_HORIZONTAL, 33, 4, 33, 24));
        }



        /* Footer */

        LinearLayout footerLayout = new LinearLayout(context);
        footerLayout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(footerLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));

        buttonView = new ButtonWithCounterView(context, resourcesProvider).setRound();
        buttonView.setOnClickListener(v -> {
            if (chatActivity == null || !buttonView.isEnabled()) {
                return;
            }
            if (MessagesController.getInstance(currentAccount).isFrozen()) {
                AccountFrozenAlert.show(currentAccount);
                return;
            }

            final StarsController starsController = StarsController.getInstance(currentAccount);
            final AmountUtils.Amount balance = starsController.balanceAvailable() ?
                AmountUtils.Amount.of(starsController.getBalance()) : null;

            if (!isMonoForumAdmin && (balance == null || balance.asNano() < inputAmount.asNano())) {
                new StarsIntroActivity.StarsNeededSheet(context, resourcesProvider, inputAmount.asDecimal(), StarsIntroActivity.StarsNeededSheet.TYPE_PRIVATE_MESSAGE, ForumUtilities.getMonoForumTitle(currentAccount, dialogId, true), null, dialogId).show();
            } else {
                callback.run(MessageSuggestionParams.of(inputAmount, selectedTime));
                dismiss();
            }
        });
        if (mode == MODE_EDIT) {
            buttonView.setText(getString(R.string.PostSuggestionsOfferChangeUpdateTerms), false);
        }
        footerLayout.addView(buttonView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 18, 0, 18, 8));

        starsCountEditHint.setText(getString(R.string.PostSuggestionsOfferSubtitleStars));
        starsCountEditField.setInputType(InputType.TYPE_CLASS_NUMBER);
        starsCountEditField.setFilters(new InputFilter[]{
            new InputFilter.LengthFilter(Long.toString(inputAmountMax.asDecimal()).length())
        });

        final boolean startInStars = startParams.amount != null && startParams.amount.currency == AmountUtils.Currency.STARS;
        if (startInStars) {
            setAmount(AmountUtils.Amount.fromNano(startParams.amount.asNano(), AmountUtils.Currency.STARS), !startParams.amount.isZero(), true, false);
        } else {
            setAmount(AmountUtils.Amount.fromNano(0, AmountUtils.Currency.STARS), false, true, false);
        }
        setSelectedTime(startParams.time, false);
        setCustomView(layout);

        starsCountEditField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {

            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {

            }

            @Override
            public void afterTextChanged(Editable s) {
                final boolean isEmpty = s == null || s.toString().isEmpty();
                final AmountUtils.Amount newAmount = !isEmpty ?
                        AmountUtils.Amount.fromDecimal(s.toString(), AmountUtils.Currency.STARS):
                        AmountUtils.Amount.fromNano(0, AmountUtils.Currency.STARS);

                setAmount(newAmount, false, false, true);
                starsCountEditOutline.animateSelection(starsCountEditField.isFocused(), !TextUtils.isEmpty(starsCountEditField.getText()));
            }
        });
    }

    private void setSelectedTime(long selectedTime, boolean animated) {
        if (this.selectedTime != selectedTime) {
            this.selectedTime = selectedTime;
            this.publishingTimeField.setText(formatDateTime(selectedTime));
        }
        checkButtonEnabled(animated);
    }

    private final ColoredImageSpan[] spanRefStars = new ColoredImageSpan[1];

    private void setAmount(@Nullable AmountUtils.Amount amount, boolean updateEditField, boolean force, boolean animated) {
        final AmountUtils.Amount oldAmount = inputAmount;
        final int oldAmountError = inputAmountError;

        inputAmountError = 0;
        if (amount != null) {
            inputAmount = amount;
        } else {
            inputAmount = AmountUtils.Amount.fromNano(0, AmountUtils.Currency.STARS);
            inputAmountError |= ERROR_FLAG_INCORRECT_INPUT;
        }

        if (inputAmountMax.asNano() < inputAmount.asNano()) {
            inputAmountError |= ERROR_FLAG_AMOUNT_TOO_BIG;
        }
        if (!inputAmount.isZero() && inputAmountMin.asNano() > inputAmount.asNano()) {
            inputAmountError |= ERROR_FLAG_AMOUNT_TOO_SMALL;
        }

        final boolean amountChanged = force || oldAmount.asNano() != inputAmount.asNano();
        final boolean amountErrorChanged = force || oldAmountError != inputAmountError;

        if (amountErrorChanged) {
            starsCountEditOutline.animateError(inputAmountError == 0 ? 0 : 1);
            checkAmountInputText();
        }
        if (amountChanged || amountErrorChanged) {
            checkButtonOfferText(animated);
            checkButtonEnabled(animated);
        }
        if (amountChanged) {
            checkRateText(animated);
        }

        if (updateEditField && amountChanged) {
            String textToSet = inputAmount.asDecimalString();
            starsCountEditField.setText(textToSet);
            starsCountEditField.setSelection(textToSet.length());
        }
    }

    private boolean isFullyVisible;

    @Override
    public void onOpenAnimationEnd() {
        super.onOpenAnimationEnd();
        isFullyVisible = true;
        checkBalanceCloudVisibility();
    }

    @Override
    protected void onContainerTranslationYChanged(float translationY) {
        super.onContainerTranslationYChanged(translationY);
        checkBalanceCloudVisibility();
    }

    private void checkBalanceCloudVisibility() {
        final boolean balanceCloudVisible = isFullyVisible && !isDismissed() && balanceCloud != null && containerView.getY() > dp(32);
        if (this.balanceCloudVisible != balanceCloudVisible)  {
            this.balanceCloudVisible = balanceCloudVisible;
            if (balanceCloud != null) {
                balanceCloud.setEnabled(balanceCloudVisible);
                balanceCloud.setClickable(balanceCloudVisible);
                balanceCloud.animate()
                    .scaleX(balanceCloudVisible ? 1f : 0.6f)
                    .scaleY(balanceCloudVisible ? 1f : 0.6f)
                    .alpha(balanceCloudVisible ? 1f : 0f)
                    .setDuration(180L)
                    .start();
            }
        }
    }

    private void checkButtonOfferText(boolean animated) {
        if (mode == MODE_INPUT) {
            if (!inputAmount.isZero()) {
                buttonView.setText(StarsIntroActivity.replaceStars(
                    LocaleController.formatString(R.string.PostSuggestionsOfferStars, LocaleController.formatNumber(inputAmount.asDecimal(), ',')),
                    spanRefStars
                ), animated);
            } else {
                buttonView.setText(LocaleController.getString(R.string.PostSuggestionsOfferForFree), animated);
            }
        } else {
            buttonView.setText(getString(R.string.PostSuggestionsOfferChangeUpdateTerms), animated);
        }
    }

    private void checkButtonEnabled(boolean animated) {
        final boolean newEnabled = inputAmountError == 0 && (inputAmount.asNano() >= 0 || selectedTime > 0);
        if (buttonView.isEnabled() != newEnabled) {
            this.buttonView.setEnabled(newEnabled);
            this.buttonView.setClickable(newEnabled);
            if (animated) {
                this.buttonView.animate().alpha(newEnabled ? 1f : 0.6f).setDuration(180L).start();
            } else {
                this.buttonView.setAlpha(newEnabled ? 1f : 0.6f);
            }
        }
    }

    private void checkAmountInputText() {
        if ((inputAmountError & ERROR_FLAG_AMOUNT_TOO_BIG) != 0) {
            starsCountEditOutline.setText(LocaleController.formatString(R.string.SuggestAPostTooMuch, inputAmountMax.formatAsDecimalSpaced()));
        } else if ((inputAmountError & ERROR_FLAG_AMOUNT_TOO_SMALL) != 0) {
            starsCountEditOutline.setText(LocaleController.formatString(R.string.SuggestAPostTooSmall, inputAmountMin.formatAsDecimalSpaced()));
        } else {
            starsCountEditOutline.setText(getString(R.string.PostSuggestionsOfferTitlePriceStars));
        }
    }

    private void checkRateText(boolean animated) {
        final double rate = MessagesController.getInstance(currentAccount).config.starsUsdWithdrawRate1000.get() * 0.00001;
        final StringBuilder sb = new StringBuilder(10).append('~');
        sb.append(BillingController.getInstance().formatCurrency((long) (inputAmount.asDouble() * rate * 100), "USD", 2));
        dollarsEqView.setText(sb, animated);
    }

    @Override
    public void show() {
        super.show();
        AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(starsCountEditField), 50);
    }

    public static String formatDateTime(long time) {
        if (time <= 0) {
            return LocaleController.getString(R.string.PostSuggestionsAnytime);
        } else {
            final String s = LocaleController.formatDateTime(time, true);
            if (!s.isEmpty())
                return Character.toUpperCase(s.charAt(0)) + s.substring(1);
            return s;
        }
    }
}
