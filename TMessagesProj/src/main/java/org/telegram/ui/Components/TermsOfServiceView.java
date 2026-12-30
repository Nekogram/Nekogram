package org.telegram.ui.Components;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.URLSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

public class TermsOfServiceView extends FrameLayout {

    private static final int BUTTON_HEIGHT = 48;
    private static final int BUTTONS_PADDING = 16;
    private static final int BUTTONS_PANEL_HEIGHT = BUTTON_HEIGHT + BUTTONS_PADDING * 2;

    private LinkSpanDrawable.LinksTextView textView;
    private TermsOfServiceViewDelegate delegate;
    private TLGen_help_TermsOfService currentTos;
    @SuppressWarnings("FieldCanBeLocal")
    private TextView titleTextView;
    @SuppressWarnings("FieldCanBeLocal")
    private ScrollView scrollView;
    private int currentAccount;

    public interface TermsOfServiceViewDelegate {
        void onAcceptTerms(int account);
        void onDeclineTerms(int account);
    }

    public TermsOfServiceView(final Context context) {
        super(context);
        ThemeBind.backgroundColor(this, Theme.key_windowBackgroundWhite);

        final LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(LinearLayout.VERTICAL);

        ImageView imageView = new ImageView(context);
        imageView.setImageResource(R.drawable.logo_middle);
        linearLayout.addView(imageView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT, 0, 28, 0, 0));

        titleTextView = new TextView(context);
        ThemeBind.textColor(titleTextView, Theme.key_windowBackgroundWhiteBlackText);
        titleTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        titleTextView.setTypeface(AndroidUtilities.bold());
        titleTextView.setText(LocaleController.getString(R.string.PrivacyPolicyAndTerms));
        linearLayout.addView(titleTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT, 0, 20, 0, 0));

        // LinksTextView handles only touches on links, so a drag that starts on the text still scrolls the page
        textView = new LinkSpanDrawable.LinksTextView(context);
        ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteBlackText);
        ThemeBind.linkTextColor(textView, Theme.key_windowBackgroundWhiteLinkText);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        // the in-app browser and instant view would open under this view, which covers the whole window
        textView.setOnLinkPressListener(span -> {
            if (span instanceof URLSpan) {
                Browser.openInExternalBrowser(getContext(), ((URLSpan) span).getURL(), false);
            } else {
                span.onClick(textView);
            }
        });
        textView.setGravity(Gravity.LEFT | Gravity.TOP);
        textView.setLineSpacing(AndroidUtilities.dp(2), 1.0f);
        linearLayout.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT, 0, 15, 0, 15));

        scrollView = new ScrollView(context);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOverScrollMode(OVER_SCROLL_NEVER);
        scrollView.addView(linearLayout, new LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        final LinearLayout buttonsLayout = new LinearLayout(context);
        buttonsLayout.setOrientation(LinearLayout.HORIZONTAL);
        addView(buttonsLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));

        ButtonWithCounterView declineButton = new ButtonWithCounterView(context, null).setNeutral().setRound();
        declineButton.setText(LocaleController.getString(R.string.Decline), false);
        buttonsLayout.addView(declineButton, LayoutHelper.createLinear(0, BUTTON_HEIGHT, 1f, 0, 0, BUTTONS_PADDING / 2, 0));
        declineButton.setOnClickListener(view -> {
            AlertDialog.Builder builder = new AlertDialog.Builder(view.getContext());
            builder.setTitle(LocaleController.getString(R.string.TermsOfService));
            builder.setPositiveButton(LocaleController.getString(R.string.DeclineDeactivate), (dialog, which) -> {
                AlertDialog.Builder builder12 = new AlertDialog.Builder(getContext());
                builder12.setMessage(LocaleController.getString(R.string.TosDeclineDeleteAccount));
                builder12.setTitle(LocaleController.getString(R.string.AppName));
                builder12.setPositiveButton(LocaleController.getString(R.string.Deactivate), (dialogInterface, i) -> {
                    final AlertDialog progressDialog = new AlertDialog(getContext(), AlertDialog.ALERT_TYPE_SPINNER);
                    progressDialog.setCanCancel(false);

                    TLMethod_account_deleteAccount_layer142 req = new TLMethod_account_deleteAccount_layer142();
                    req.reason = "Decline ToS update";
                    ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                        try {
                            progressDialog.dismiss();
                        } catch (Exception e) {
                            FileLog.e(e);
                        }
                        if (TLGen_Bool.boolTrue.is(response)) {
                            MessagesController.getInstance(currentAccount).performLogout(0);
                        } else if (error == null || error.code != -1000) {
                            String errorText = LocaleController.getString(R.string.ErrorOccurred);
                            if (error != null) {
                                errorText += "\n" + error.text;
                            }
                            AlertDialog.Builder builder1 = new AlertDialog.Builder(getContext());
                            builder1.setTitle(LocaleController.getString(R.string.AppName));
                            builder1.setMessage(errorText);
                            builder1.setPositiveButton(LocaleController.getString(R.string.OK), null);
                            builder1.show();
                        }
                    }));
                    progressDialog.show();
                });
                builder12.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                builder12.show();
            });
            builder.setNegativeButton(LocaleController.getString(R.string.Back), null);
            builder.setMessage(LocaleController.getString(R.string.TosUpdateDecline));
            builder.show();
        });

        ButtonWithCounterView acceptButton = new ButtonWithCounterView(context, null).setRound();
        acceptButton.setText(LocaleController.getString(R.string.Accept), false);
        buttonsLayout.addView(acceptButton, LayoutHelper.createLinear(0, BUTTON_HEIGHT, 1f, BUTTONS_PADDING / 2, 0, 0, 0));
        acceptButton.setOnClickListener(view -> {
            if (currentTos.min_age_confirm != 0) {
                AlertDialog.Builder builder = new AlertDialog.Builder(view.getContext());
                builder.setTitle(LocaleController.getString(R.string.TosAgeTitle));
                builder.setPositiveButton(LocaleController.getString(R.string.Agree), (dialog, which) -> accept());
                builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                builder.setMessage(LocaleController.formatString("TosAgeText", R.string.TosAgeText, LocaleController.formatPluralString("Years", currentTos.min_age_confirm)));
                builder.show();
            } else {
                accept();
            }
        });

        final View lineView = new View(context);
        ThemeBind.backgroundColor(lineView, Theme.key_divider);
        final LayoutParams lineParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lineParams.gravity = Gravity.BOTTOM;
        addView(lineView, lineParams);

        // The view covers the whole window (edge to edge): the text scrolls between the status bar and the buttons,
        // the buttons stay above the navigation bar, the background goes under both.
        ViewCompat.setOnApplyWindowInsetsListener(this, (v, windowInsets) -> {
            final Insets insets = AndroidUtilities.getDefaultWindowInsets(windowInsets, false);
            final int panelHeight = AndroidUtilities.dp(BUTTONS_PANEL_HEIGHT) + insets.bottom;
            scrollView.setPadding(AndroidUtilities.dp(24) + insets.left, insets.top, AndroidUtilities.dp(24) + insets.right, panelHeight);
            buttonsLayout.setPadding(AndroidUtilities.dp(BUTTONS_PADDING) + insets.left, AndroidUtilities.dp(BUTTONS_PADDING), AndroidUtilities.dp(BUTTONS_PADDING) + insets.right, AndroidUtilities.dp(BUTTONS_PADDING) + insets.bottom);
            lineParams.bottomMargin = panelHeight;
            lineView.setLayoutParams(lineParams);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void accept() {
        delegate.onAcceptTerms(currentAccount);
        TLMethod_help_acceptTermsOfService req = new TLMethod_help_acceptTermsOfService();
        req.id = currentTos.id;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> {

        });
    }

    public void show(int account, TLGen_help_TermsOfService tos) {
        if (getVisibility() != VISIBLE) {
            setVisibility(VISIBLE);
        }
        SpannableStringBuilder builder = new SpannableStringBuilder(tos.text);
        MessageObject.addEntitiesToText(builder, tos.entities, false, false, false, false);
        addBulletsToText(builder, '-', AndroidUtilities.dp(10f), 0xff50a8eb, AndroidUtilities.dp(4f));
        textView.setText(builder);
        currentTos = tos;
        currentAccount = account;
    }

    public void setDelegate(TermsOfServiceViewDelegate termsOfServiceViewDelegate) {
        delegate = termsOfServiceViewDelegate;
    }

    private static void addBulletsToText(SpannableStringBuilder builder, char bulletChar, int gapWidth, int color, int radius) {
        for (int i = 0, until = builder.length() - 2; i < until; i++) {
            if (builder.charAt(i) == '\n' && builder.charAt(i + 1) == bulletChar && builder.charAt(i + 2) == ' ') {
                final BulletSpan span = new BulletSpan(gapWidth, color, radius);
                builder.replace(i + 1, i + 3, "\0\0");
                builder.setSpan(span, i + 1, i + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }
}
