package org.telegram.ui.Wallet;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputFilter;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ClickableSpan;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BotWebViewVibrationEffect;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.Components.blur3.utils.Blur3Utils;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Locale;

/**
 * Stake or unstake an amount of Grams. Stake: the typed amount is what goes into the pool (the pool's gas reserve is
 * attached on top and returned); "Stake All" sends stake_all. Unstake: the typed amount of the position, "Unstake All"
 * sends withdraw_all since the position keeps growing; the burn's fee comes from the balance.
 */
public class WalletStakeFragment extends UniversalFragment implements NotificationCenter.NotificationCenterDelegate {

    private final boolean unstake;

    private WalletSendEnterAmount.AmountInputView amountInput;
    private EditTextBoldCursor amountEdit;
    private LinearLayout center;
    private FrameLayout infoView;
    private ImageView infoIcon;
    private TextView infoTitle;
    private TextView infoText;
    private TextView usdView;
    private LinkSpanDrawable.LinksTextView errorView;
    private LinearLayout bottomContainer;
    private TextView allView;
    private TextView balanceView;
    private TextView noteView;
    private ButtonWithCounterView button;

    /** All: set by the All link with the field showing its amount, dropped once the field is edited. */
    private boolean all;
    private String allText;
    private boolean sending;
    private boolean errorShown;
    private int shakeDp = 6;
    private int bottomInset, keyboardInset, lastBottom;
    /** Amounts are checked against info loaded after this, never against a cached or older one. */
    private long openedAt;

    private final ViewTreeObserver.OnPreDrawListener fitCenter = () -> {
        updateCenterGeometry();
        return true;
    };

    /** The keyboard waits for the window's focus: a sheet this screen is opened from still has it for a while. */
    private boolean pendingKeyboard;
    private final Runnable showPendingKeyboard = this::showPendingKeyboard;
    private final ViewTreeObserver.OnWindowFocusChangeListener windowFocusListener = hasFocus -> {
        if (hasFocus) postPendingKeyboard();
    };

    private void postPendingKeyboard() {
        if (!pendingKeyboard || amountEdit == null) return;
        amountEdit.removeCallbacks(showPendingKeyboard);
        amountEdit.post(showPendingKeyboard);
    }

    private void showPendingKeyboard() {
        if (!pendingKeyboard || amountEdit == null || !amountEdit.isAttachedToWindow() || !amountEdit.hasWindowFocus()) return;
        amountEdit.requestFocus();
        if (AndroidUtilities.showKeyboard(amountEdit)) pendingKeyboard = false;
    }

    public WalletStakeFragment(boolean unstake) {
        this.unstake = unstake;
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    protected int getSimpleGlassBackgroundColorKey() {
        return Theme.key_windowBackgroundWhite;
    }

    @Override
    protected CharSequence getTitle() {
        return getString(unstake ? R.string.WalletUnstakeTitle : R.string.WalletStakeTitle);
    }

    @Override
    public boolean onFragmentCreate() {
        getNotificationCenter().addObserver(this, NotificationCenter.walletUpdate);
        getNotificationCenter().addObserver(this, NotificationCenter.walletStakingUpdate);
        openedAt = SystemClock.elapsedRealtime();
        GramWalletStaking.getInstance(currentAccount).load(true);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.walletUpdate);
        getNotificationCenter().removeObserver(this, NotificationCenter.walletStakingUpdate);
        if (sending) {
            GramWalletStaking.getInstance(currentAccount).cancelPrepare();
        }
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.walletUpdate || id == NotificationCenter.walletStakingUpdate) {
            if (all && !sending && amountEdit != null && limit() > 0 && !TextUtils.equals(allText, inputText(limit()))) {
                // the All amount follows the balance (stake) or the position (unstake)
                fillAll();
                return;
            }
            update();
        }
    }

    @Override
    public View createView(Context context) {
        fragmentView = super.createView(context);
        fragmentView.setFocusableInTouchMode(true);
        listView.setVisibility(View.GONE);
        ThemeBind.backgroundColor(fragmentView, Theme.key_windowBackgroundWhite, getResourceProvider());

        final FrameLayout content = (FrameLayout) fragmentView;
        content.setClipChildren(false);
        content.setClipToPadding(false);

        // the estimate on top: the yearly earning (stake) or how the Grams come back (unstake)
        infoView = new FrameLayout(context);
        ThemeBind.fillBackground(infoView, Theme.createRoundRectDrawable(dp(22), getThemedColor(Theme.key_windowBackgroundGray)), ThemeBind.of(Theme.key_windowBackgroundGray), getResourceProvider());
        content.addView(infoView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 16, 8, 16, 0));
        updateTopLayout();
        infoIcon = WalletStakingUI.growthIcon(context, 40);
        infoView.addView(infoIcon, LayoutHelper.createFrame(40, 40, Gravity.LEFT | Gravity.CENTER_VERTICAL, 12, 10, 0, 10));
        final LinearLayout infoTexts = new LinearLayout(context);
        infoTexts.setOrientation(LinearLayout.VERTICAL);
        infoView.addView(infoTexts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 64, 10, 48, 10));
        infoTitle = new TextView(context);
        infoTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        infoTitle.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(infoTitle, Theme.key_windowBackgroundWhiteBlackText, getResourceProvider());
        infoTexts.addView(infoTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        infoText = new TextView(context);
        infoText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        ThemeBind.textColor(infoText, Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
        infoTexts.addView(infoText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
        final ImageView helpView = new ImageView(context);
        helpView.setScaleType(ImageView.ScaleType.CENTER);
        helpView.setImageResource(R.drawable.msg_help);
        ThemeBind.colorFilter(helpView, Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider(), PorterDuff.Mode.SRC_IN);
        ThemeBind.selectorBackground(helpView, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP), null, ThemeBind.of(Theme.key_listSelector), getResourceProvider());
        helpView.setOnClickListener(v -> {
            hideKeyboard();
            WalletStakingUI.showIntro(context, currentAccount, getResourceProvider(), null);
        });
        infoView.addView(helpView, LayoutHelper.createFrame(40, 40, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

        center = new LinearLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            }

            @Override
            protected void onAttachedToWindow() {
                super.onAttachedToWindow();
                getViewTreeObserver().addOnPreDrawListener(fitCenter);
                getViewTreeObserver().addOnWindowFocusChangeListener(windowFocusListener);
            }

            @Override
            protected void onDetachedFromWindow() {
                getViewTreeObserver().removeOnPreDrawListener(fitCenter);
                getViewTreeObserver().removeOnWindowFocusChangeListener(windowFocusListener);
                super.onDetachedFromWindow();
            }
        };
        center.setOrientation(LinearLayout.VERTICAL);
        center.setClipChildren(false);
        center.setClipToPadding(false);
        content.addView(center, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

        amountInput = new WalletSendEnterAmount.AmountInputView(context, getResourceProvider());
        center.addView(amountInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 64, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 0, 16, 0));
        amountInput.setCurrency(GramWallet.getInstance(currentAccount), false);
        amountEdit = amountInput.getEditText();
        amountEdit.setFilters(new InputFilter[]{(source, start, end, dest, dstart, dend) -> {
            final String value = dest.subSequence(0, dstart).toString() + source.subSequence(start, end) + dest.subSequence(dend, dest.length());
            final int decimalIndex = Math.max(value.indexOf('.'), value.indexOf(','));
            if (decimalIndex >= 0 && value.length() - decimalIndex - 1 > 9) {
                return dest.subSequence(dstart, dend);
            }
            if (parseAmount(value).compareTo(BigDecimal.valueOf(Long.MAX_VALUE / 2, 9)) > 0) {
                return dest.subSequence(dstart, dend);
            }
            if (start == end) return null;
            boolean hasDecimal = false;
            for (int i = 0; i < value.length(); i++) {
                final char c = value.charAt(i);
                if (c == '.' || c == ',') {
                    if (hasDecimal) return dest.subSequence(dstart, dend);
                    hasDecimal = true;
                }
            }
            if (dstart == 0 && (value.startsWith(".") || value.startsWith(","))) {
                return "0" + source.subSequence(start, end);
            }
            return value.startsWith("00") ? dest.subSequence(dstart, dend) : null;
        }});
        amountEdit.setImeOptions(EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_ACTION_DONE);
        amountEdit.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                send();
                return true;
            }
            return false;
        });
        amountEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (all && !TextUtils.equals(s, allText)) all = false;
                update();
            }
        });

        usdView = new TextView(context);
        usdView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        usdView.setTypeface(AndroidUtilities.getTypeface("fonts/gram.ttf"));
        usdView.setGravity(Gravity.CENTER);
        usdView.setPadding(dp(10), 0, dp(10), 0);
        ThemeBind.textColor(usdView, ThemeBind.blendOver(Theme.key_windowBackgroundWhite, Theme.key_windowBackgroundWhiteGrayText2), getResourceProvider());
        usdView.setBackground(Theme.createRoundRectDrawable(dp(14), Theme.multAlpha(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2), .08f)));
        center.addView(usdView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 28, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 8, 0, 0));

        errorView = new LinkSpanDrawable.LinksTextView(context, getResourceProvider());
        ThemeBind.textColor(errorView, Theme.key_text_RedBold, getResourceProvider());
        ThemeBind.linkTextColor(errorView, Theme.key_featuredStickers_addButton, getResourceProvider());
        errorView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        errorView.setGravity(Gravity.CENTER);
        errorView.setTypeface(AndroidUtilities.bold());
        errorView.setPadding(dp(10), 0, dp(10), 0);
        errorView.setAlpha(0f);
        center.addView(errorView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 10, 16, 0));

        bottomContainer = new LinearLayout(context);
        bottomContainer.setOrientation(LinearLayout.VERTICAL);
        bottomContainer.setPadding(dp(16), 0, dp(16), dp(12));
        bottomContainer.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{
            Theme.multAlpha(getThemedColor(Theme.key_windowBackgroundWhite), 0f),
            getThemedColor(Theme.key_windowBackgroundWhite),
            getThemedColor(Theme.key_windowBackgroundWhite)
        }));

        allView = new TextView(context);
        allView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        allView.setGravity(Gravity.CENTER);
        allView.setPadding(dp(10), dp(4), dp(10), dp(4));
        ThemeBind.textColor(allView, Theme.key_featuredStickers_addButton, getResourceProvider());
        allView.setText(getString(unstake ? R.string.WalletUnstakeAll : R.string.WalletStakeAll));
        ScaleStateListAnimator.apply(allView);
        allView.setOnClickListener(v -> fillAll());
        bottomContainer.addView(allView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 4));

        balanceView = new TextView(context);
        balanceView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        balanceView.setGravity(Gravity.CENTER);
        ThemeBind.textColor(balanceView, Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
        bottomContainer.addView(balanceView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));

        noteView = new TextView(context);
        noteView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        noteView.setGravity(Gravity.CENTER);
        ThemeBind.textColor(noteView, Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
        noteView.setText(getString(R.string.WalletStakingUpdating));
        noteView.setVisibility(View.GONE);
        bottomContainer.addView(noteView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 4, 16, 0));

        button = new ButtonWithCounterView(context, getResourceProvider()).setRound();
        button.setOnClickListener(v -> send());
        bottomContainer.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL, 0, 14, 0, 0));
        content.addView(bottomContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL));

        update();

        // nothing scrolls under the header: no fade, only the glass of its button, next to the estimate
        final BaseFragmentSimpleGlass glass = getBaseSimpleGlass();
        glass.setViews(content, simpleActionBar, getResourceProvider());
        glass.setCapture((canvas, position) ->
            Blur3Utils.captureRelativeParent((c, p) -> infoView.draw(c), canvas, position, infoView, content));
        simpleActionBar.setButtonsGlassColorProvider(BlurredBackgroundProviderImpl.simpleActionBarOnWhite(getResourceProvider()));

        return fragmentView;
    }

    // ---- amounts

    private long balance() {
        return GramWallet.getInstance(currentAccount).getBalance();
    }

    private TL_wallet.walletStakingInfo info() {
        return GramWalletStaking.getInstance(currentAccount).getInfo();
    }

    /** Stake: the most one can put into the pool. Unstake: the position. */
    private long limit() {
        if (unstake) {
            final TL_wallet.walletStakingInfo info = info();
            return info != null ? info.staked : 0;
        }
        return WalletStakingUI.maxStake(balance());
    }

    private long amount() {
        if (amountEdit == null) return 0;
        final BigInteger nanos = parseAmount(amountEdit.getText().toString()).movePointRight(9).toBigInteger();
        return nanos.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0 ? Long.MAX_VALUE : nanos.longValue();
    }

    private static BigDecimal parseAmount(String value) {
        if (TextUtils.isEmpty(value)) return BigDecimal.ZERO;
        try {
            final BigDecimal amount = new BigDecimal(value.replace(',', '.'));
            return amount.signum() < 0 ? BigDecimal.ZERO : amount;
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO;
        }
    }

    /** Two decimals, rounded down: the field never shows more than there is. */
    private static String inputText(long nanos) {
        return BigDecimal.valueOf(nanos, 9).setScale(2, RoundingMode.DOWN).stripTrailingZeros().toPlainString();
    }

    private void fillAll() {
        final long limit = limit();
        if (limit <= 0) {
            BotWebViewVibrationEffect.APP_ERROR.vibrate();
            return;
        }
        allText = inputText(limit);
        amountInput.setAmountText(allText);
        amountEdit.setSelection(amountEdit.length());
        all = true;
        update();
    }

    /** Whether the operation has to go as "all": the All link, or what would stay is below what can be moved later. */
    private boolean sendsAll(long amount) {
        if (all) return true;
        if (unstake) {
            final long staked = limit();
            return amount >= staked || staked - amount < GramWalletStaking.MIN_UNSTAKE;
        }
        return false;
    }

    /** Null when the amount can be sent, otherwise why not (empty: nothing to say, the button is just off). */
    private CharSequence problem(long amount) {
        final TL_wallet.walletStakingInfo info = info();
        if (info == null || !GramWalletStaking.getInstance(currentAccount).loadedSince(openedAt)) return "";
        final GramWallet wallet = GramWallet.getInstance(currentAccount);
        if (wallet.hasPendingOutgoing() && !wallet.hasPendingStaking()) return getString(R.string.WalletStakingWaitTransfer);
        if (info.halted) return getString(R.string.WalletStakingErrorHalted);
        if (!unstake && info.deposits_closed) return getString(R.string.WalletStakingErrorDepositsClosed);
        if (unstake && info.staked <= 0) return getString(R.string.WalletStakingErrorNothing);
        if (unstake && balance() < GramWalletStaking.UNSTAKE_VALUE + GramWalletStaking.FEE_RESERVE) {
            return withDepositLink(LocaleController.formatSpannable(R.string.WalletUnstakeNeedFee, GramWallet.formatGramsWithUnit(GramWalletStaking.UNSTAKE_VALUE)));
        }
        if (amount <= 0) return "";
        if (unstake) {
            if (amount < GramWalletStaking.MIN_UNSTAKE && !sendsAll(amount)) {
                return LocaleController.formatSpannable(R.string.WalletStakeMinimum, GramWallet.formatGramsWithUnit(GramWalletStaking.MIN_UNSTAKE));
            }
            if (amount > info.staked && !all) {
                return LocaleController.formatSpannable(R.string.WalletStakedAmount, GramWallet.formatGramsBalanceWithUnit(info.staked, false));
            }
        } else {
            if (amount < GramWalletStaking.MIN_STAKE) {
                return LocaleController.formatSpannable(R.string.WalletStakeMinimum, GramWallet.formatGramsWithUnit(GramWalletStaking.MIN_STAKE));
            }
            if (!all && amount > limit()) {
                // rounded up to a hundredth: the text never asks for less than is missing
                final long missing = (amount + GramWalletStaking.STAKE_GAS_RESERVE + GramWalletStaking.STAKE_ALL_RESERVE - balance() + 9_999_999L) / 10_000_000L * 10_000_000L;
                if (amount <= balance()) {
                    return withDepositLink(LocaleController.formatSpannable(R.string.WalletStakeNeedReserve, GramWallet.formatGramsWithUnit(missing)));
                }
                return withDepositLink(getString(R.string.WalletInsufficientFunds));
            }
        }
        return null;
    }

    private CharSequence withDepositLink(CharSequence text) {
        final SpannableStringBuilder sb = new SpannableStringBuilder(text);
        sb.append(" ");
        final int from = sb.length();
        sb.append(getString(R.string.WalletDepositFunds));
        sb.append(" >");
        sb.setSpan(new ColoredImageSpan(R.drawable.settings_arrow).translate(0, dpf2(0.66f)), sb.length() - 1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ClickableSpan() {
            @Override
            public void onClick(@NonNull View view) {
                WalletActivity.openWalletQRAlert(getContext(), currentAccount, getResourceProvider());
            }

            @Override
            public void updateDrawState(@NonNull TextPaint ds) {
                ds.setColor(getThemedColor(Theme.key_featuredStickers_addButton));
                ds.setUnderlineText(false);
            }
        }, from, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private DecimalFormat buttonFormat;

    private void update() {
        if (button == null) return;
        final GramWallet wallet = GramWallet.getInstance(currentAccount);
        final GramWalletStaking staking = GramWalletStaking.getInstance(currentAccount);
        final TL_wallet.walletStakingInfo info = info();
        final long amount = amount();
        final String apr = WalletStakingUI.formatApr(info != null ? info.apr : 0);

        if (unstake) {
            final long staked = info != null ? info.staked : 0;
            final long available = info != null ? Math.min(info.available, staked) : 0;
            final long requested = amount > 0 ? Math.min(amount, staked) : staked;
            final long instant = Math.min(requested, available);
            final long later = requested - instant;
            final int seconds = staking.secondsToRoundClose();
            if (later <= 0) {
                setInfoIcon(false);
                infoTitle.setText(getString(R.string.WalletUnstakeInstantTitle));
                infoText.setText(getString(R.string.WalletUnstakeInstantInfo));
            } else if (instant <= 0) {
                setInfoIcon(true);
                infoTitle.setText(getString(R.string.WalletUnstakeRoundTitle));
                infoText.setText(LocaleController.formatSpannable(R.string.WalletUnstakeRoundInfo, grams(later), WalletStakingUI.formatIn(seconds)));
            } else {
                setInfoIcon(true);
                infoTitle.setText(getString(R.string.WalletUnstakeTwoPartsTitle));
                final SpannableStringBuilder parts = new SpannableStringBuilder();
                appendPart(parts, 1, LocaleController.formatSpannable(R.string.WalletUnstakePartNow, grams(instant)));
                parts.append('\n');
                appendPart(parts, 2, LocaleController.formatSpannable(R.string.WalletUnstakePartLater, grams(later), WalletStakingUI.formatIn(seconds)));
                infoText.setText(parts);
            }
            balanceView.setText(LocaleController.formatSpannable(R.string.WalletStakedAmount, grams(staked)));
        } else {
            setInfoIcon(false);
            // the estimate quotes the pool's rate: nothing is shown in its place until the rate has come
            infoView.setVisibility(info != null ? View.VISIBLE : View.INVISIBLE);
            if (amount > 0 && info != null) {
                infoTitle.setText(LocaleController.formatSpannable(R.string.WalletStakeEarnTitle, WalletStakingUI.formatEstimate(WalletStakingUI.yearly(amount, info.apr))));
                infoText.setText(LocaleController.formatString(R.string.WalletStakeEarnInfo, apr));
            } else {
                infoTitle.setText(LocaleController.formatString(R.string.WalletStakeEarnEmptyTitle, apr));
                infoText.setText(getString(R.string.WalletStakeEarnEmptyInfo));
            }
            balanceView.setText(LocaleController.formatSpannable(R.string.WalletBalanceAmount, grams(balance())));
        }

        usdView.setText("≈ " + wallet.formatCurrency(amount));

        final CharSequence problem = problem(amount);
        final boolean showError = !TextUtils.isEmpty(problem);
        if (showError) errorView.setText(problem);
        if (showError != errorShown) {
            errorShown = showError;
            errorView.animate().alpha(showError ? 1f : 0f).scaleX(showError ? 1f : .6f).scaleY(showError ? 1f : .6f)
                    .setDuration(320).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
        }

        if (buttonFormat == null) {
            buttonFormat = new DecimalFormat("#,##0.#########", new DecimalFormatSymbols(Locale.US));
        }
        final String amountText = amount > 0 ? buttonFormat.format(BigDecimal.valueOf(amount, 9)) : "";
        final int label = unstake ? R.string.WalletUnstakeAmountButton : R.string.WalletStakeAmountButton;
        button.setText(TextUtils.isEmpty(amountText)
                ? getString(unstake ? R.string.WalletUnstakeTitle : R.string.WalletStakeTitle)
                : LocaleController.formatSpannable(label, WalletStakingUI.gramAmount(amountText, true)), true);
        final boolean updating = staking.isUpdating();
        button.setEnabled(problem == null && amount > 0 && !updating);
        button.setLoading(sending);
        allView.setEnabled(limit() > 0);
        allView.setAlpha(limit() > 0 ? 1f : .5f);
        noteView.setVisibility(updating && !sending && info != null ? View.VISIBLE : View.GONE);
    }

    /** "1,344.02 Grams". */
    private static CharSequence grams(long nanos) {
        return GramWallet.formatGramsWithUnit(WalletStakingUI.formatGrouped(nanos));
    }

    /** "① 300 Grams now": a numbered line of the two-parts estimate. */
    private static void appendPart(SpannableStringBuilder sb, int number, CharSequence text) {
        final int from = sb.length();
        sb.append(String.valueOf(number));
        sb.setSpan(new CircledNumberSpan(), from, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(' ').append(text);
    }

    /** The digit in a thin circle of the text's color. */
    private static class CircledNumberSpan extends ReplacementSpan {
        private final TextPaint digitPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            return dp(18);
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, @NonNull Paint paint) {
            final Paint.FontMetrics metrics = paint.getFontMetrics();
            final float cy = y + (metrics.ascent + metrics.descent) / 2f;
            final float cx = x + dp(8);
            circlePaint.setStyle(Paint.Style.STROKE);
            circlePaint.setStrokeWidth(dp(1.1f));
            circlePaint.setColor(paint.getColor());
            canvas.drawCircle(cx, cy, dp(7.5f), circlePaint);
            digitPaint.setColor(paint.getColor());
            digitPaint.setTextSize(dp(10.5f));
            digitPaint.setTextAlign(Paint.Align.CENTER);
            final Paint.FontMetrics digit = digitPaint.getFontMetrics();
            canvas.drawText(text, start, end, cx, cy - (digit.ascent + digit.descent) / 2f, digitPaint);
        }
    }

    private boolean infoClock;

    private void setInfoIcon(boolean clock) {
        if (infoClock == clock) return;
        infoClock = clock;
        infoIcon.setImageResource(clock ? R.drawable.msg_recent : R.drawable.filled_gram_earnings);
    }

    private void send() {
        if (sending || button == null) return;
        final long amount = amount();
        final CharSequence problem = problem(amount);
        if (problem != null || amount <= 0 || GramWalletStaking.getInstance(currentAccount).isUpdating()) {
            BotWebViewVibrationEffect.APP_ERROR.vibrate();
            AndroidUtilities.shakeViewSpring(TextUtils.isEmpty(problem) ? amountEdit : errorView, shakeDp = -shakeDp);
            return;
        }
        // a send of this device still on its way blocks staking (problem()), so stake_all reads a balance that includes it
        final boolean sendAll = sendsAll(amount);
        hideKeyboard();
        sending = true;
        update();
        final Utilities.Callback<String> whenSent = error -> {
            if (GramWallet.isCancelled(error)) {
                sending = false;
                update();
                return;
            }
            if (error != null) {
                sending = false;
                update();
                final CharSequence text = GramWalletStaking.errorText(error);
                if (text != null) {
                    BulletinFactory.of(this).createErrorBulletin(text).show();
                } else {
                    BulletinFactory.of(this).showForError(error);
                }
                GramWalletStaking.getInstance(currentAccount).load(true);
                return;
            }
            final CharSequence sent;
            if (unstake) {
                sent = sendAll ? getString(R.string.WalletUnstakingAllSent) : LocaleController.formatSpannable(R.string.WalletUnstakingSent, GramWallet.formatGramsWithUnit(amount));
            } else {
                sent = LocaleController.formatSpannable(R.string.WalletStakingSent, GramWallet.formatGramsWithUnit(sendAll ? limit() : amount));
            }
            finishFragment();
            BulletinFactory.global().createSimpleBulletin(R.raw.contact_check, sent).show();
        };
        final GramWalletStaking staking = GramWalletStaking.getInstance(currentAccount);
        if (unstake) {
            staking.unstake(amount, sendAll, whenSent);
        } else {
            staking.stake(sendAll ? 0 : Math.min(amount, limit()), sendAll, whenSent);
        }
    }

    private void hideKeyboard() {
        pendingKeyboard = false;
        if (amountEdit == null) return;
        amountEdit.removeCallbacks(showPendingKeyboard);
        fragmentView.requestFocus();
        AndroidUtilities.hideKeyboard(amountEdit);
    }

    @Override
    public void onTransitionAnimationEnd(boolean isOpen, boolean backward) {
        super.onTransitionAnimationEnd(isOpen, backward);
        if (isOpen && !backward && amountEdit != null) {
            amountEdit.requestFocus();
            pendingKeyboard = true;
            postPendingKeyboard();
        }
    }

    @Override
    public void onPause() {
        // the screen is left before the server prepared the transaction: nothing is signed behind the user's back
        if (sending && GramWalletStaking.getInstance(currentAccount).cancelPrepare()) {
            sending = false;
            update();
        }
        hideKeyboard();
        super.onPause();
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public WindowInsetsCompat onInsetsInternal(@NonNull View view, @NonNull WindowInsetsCompat windowInsets) {
        keyboardInset = windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
        return super.onInsetsInternal(view, windowInsets);
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        bottomInset = bottom;
        updateTopLayout();
        if (bottomContainer == null) return;
        final int lift = Math.max(0, keyboardInset - bottomInset);
        bottomContainer.setPadding(dp(16), 0, dp(16), dp(12) + bottomInset);
        if (lastBottom != lift) {
            bottomContainer.animate().cancel();
            bottomContainer.animate().translationY(-lift).setDuration(320).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
            lastBottom = lift;
        }
    }

    private int getHeaderBottom() {
        return getSimpleGlassTopInset() + ActionBar.getCurrentActionBarHeight();
    }

    /** The screen goes under the header and the status bar, the estimate starts under them. */
    private void updateTopLayout() {
        if (infoView == null) return;
        final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) infoView.getLayoutParams();
        final int topMargin = getHeaderBottom() + dp(8);
        if (params.topMargin != topMargin) {
            params.topMargin = topMargin;
            infoView.setLayoutParams(params);
        }
    }

    /** The amount group sits in the middle of the space between the estimate and the buttons, scaled down to fit. */
    private void updateCenterGeometry() {
        if (center == null || bottomContainer == null || center.getHeight() <= 0 || bottomContainer.getHeight() <= 0) return;
        final float top = Math.max(getHeaderBottom(), infoView.getY() + infoView.getHeight());
        final float bottom = Math.min(fragmentView.getHeight() - fragmentView.getPaddingBottom(), bottomContainer.getY());
        final float available = Math.max(0, bottom - top);
        final float gap = Math.min(dp(12), available / 4f);
        final float scale = Math.min(1f, Math.max(0, available - gap * 2) / center.getHeight());
        center.setPivotX(center.getWidth() / 2f);
        center.setPivotY(center.getHeight() / 2f);
        center.setScaleX(scale);
        center.setScaleY(scale);
        center.setTranslationY(top + available / 2f - center.getTop() - center.getHeight() / 2f);
    }
}
