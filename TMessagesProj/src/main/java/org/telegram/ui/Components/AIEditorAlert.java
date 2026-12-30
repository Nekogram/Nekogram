package org.telegram.ui.Components;

import static androidx.core.view.ViewCompat.performHapticFeedback;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;
import static org.telegram.messenger.AndroidUtilities.replaceSingleTag;
import static org.telegram.messenger.LocaleController.formatPluralString;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.messenger.TranslateController.normalizeLanguage;
import static org.telegram.ui.Components.TranslateAlert2.capitalFirst;
import static org.telegram.ui.Components.TranslateAlert2.languageName;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.collection.LongSparseArray;
import androidx.core.graphics.ColorUtils;
import androidx.core.math.MathUtils;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AiTonesController;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.utils.code.highlight.CodeHighlighting;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LanguageDetector;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.RichMessageLayout;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.TranslateController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.messenger.utils.tlutils.TLInputAiComposeToneHelper;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_iv;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;
import org.telegram.ui.iv.RichTextStyle;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.EditTextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.Premium.PremiumFeatureBottomSheet;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.PremiumPreviewFragment;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.SelectAnimatedEmojiDialog;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.Stories.recorder.HintView2;

import java.util.ArrayList;
import java.util.HashSet;

public class AIEditorAlert extends BottomSheetWithRecyclerListView implements NotificationCenter.NotificationCenterDelegate {

    public static class PromptTone extends TLGen_AiComposeTone {}

    public static final int TAB_TRANSLATE = 0;
    public static final int TAB_STYLE = 1;
    public static final int TAB_FIX = 2;

    private CharSequence text;
    private TLGen_RichMessage textRich;
    private boolean translatedTextLoading;
    private CharSequence translatedText;
    private TLGen_RichMessage translatedTextRich;
    private boolean styledTextLoading;
    private CharSequence styledText;
    private TLGen_RichMessage styledTextRich;
    private boolean fixedTextLoading;
    private CharSequence fixedText;
    private TLGen_RichMessage fixedTextRich;
    private CharSequence fixedTextToCopy;

    private Utilities.Callback<CharSequence> onUseListener;
    private Utilities.Callback<TLGen_RichMessage> onUseRichListener;
    private long dialogId;
    private boolean editing;
    private Utilities.Callback4<CharSequence, Integer, Integer, Boolean> onSendListener;
    private Utilities.Callback4<TLGen_RichMessage, Integer, Integer, Boolean> onSendRichListener;

    private final boolean[] accusative = new boolean[1];
    private final boolean[] genitive = new boolean[1];
    private String from_lang;
    private String to_lang;
    private String translateTone;
    private String translateToneTitle;
    private TLGen_AiComposeTone translateToneObj; // [AI-ALWAYS] style picked in the Translate language popup (null = Neutral)
    private boolean emojify;

    private final AiTonesController tonesController;

    private final FrameLayout tabsContainer;
    private final Tabs tabs;
    private final Tabs styleTabs;
    private final ImageView closeView;

    private final FrameLayout promptBox;
    private final EditTextCell promptCell;

    private HintView2 styleHint;

    private final LinearLayout buttonContainer;
    private final ButtonWithCounterView allButton;
    private final ButtonWithCounterView button;
    private final ButtonWithCounterView sendButton;

    private final FrameLayout bulletinContainer;

    public AIEditorAlert(Context context, Theme.ResourcesProvider resourcesProvider) {
        // [AI-ALWAYS] stackFromEnd: the sheet's bottom (Apply row) stays put; content changes (loading -> result, the
        // 50/60dp Always cell) grow / shrink the sheet upward, the item animator moves the top edge smoothly
        super(context, null, true, false, false, true, ActionBarType.SLIDING, resourcesProvider);

        tonesController = MessagesController.getInstance(currentAccount).getTonesController();
        tonesController.load();
        tonesController.open = true;

        closeView = new ImageView(context);
        closeView.setScaleType(ImageView.ScaleType.CENTER);
        closeView.setImageResource(R.drawable.ic_close_white);
        ThemeBind.colorFilter(closeView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider, PorterDuff.Mode.SRC_ATOP);
        ThemeBind.selectorBackground(closeView, Theme.createSelectorDrawable(Theme.multAlpha(getThemedColor(Theme.key_windowBackgroundWhiteBlackText), .10f)), null, ThemeBind.multAlpha(Theme.key_windowBackgroundWhiteBlackText, .10f), resourcesProvider);
        actionBar.addView(closeView, LayoutHelper.createFrame(54, 54, Gravity.BOTTOM | Gravity.RIGHT, 0, 0, 8, 0));
        ScaleStateListAnimator.apply(closeView, .1f, 1.5f);
        closeView.setOnClickListener(v -> this.dismiss());

        tabsContainer = new FrameLayout(context);
        tabs = new Tabs(context, currentAccount, false, resourcesProvider);
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        ThemeBind.fillBackground(tabs, Theme.createRoundRectDrawable(dp(28), Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)), ThemeBind.of(Theme.key_windowBackgroundWhite), resourcesProvider);
        tabs.setRoundRadius(28);
        tabs.addTab(R.drawable.outline_ai_translate2, getString(R.string.AIEditorTabTranslate), this::selectTab);
        tabs.addTab(R.drawable.menu_rewrite, getString(R.string.AIEditorTabStyle), this::selectTab);
        tabs.addTab(R.drawable.menu_proofread, getString(R.string.AIEditorTabFix), this::selectTab);
        tabs.selectTab(TAB_STYLE);
        tabsContainer.addView(tabs, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 12, 0, 12, 0));

        promptBox = new FrameLayout(context);
        promptCell = new EditTextCell(context, getString(R.string.ArticleAIPrompt), true, false, MessagesController.getInstance(currentAccount).config.aicomposeTonePromptLengthMax.get(), resourcesProvider);
        promptCell.editText.setImeOptions(EditorInfo.IME_ACTION_DONE);
        promptCell.editText.setMaxLines(5);
        ThemeBind.fillBackground(promptCell, Theme.createRoundRectDrawable(dp(20), Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)), ThemeBind.of(Theme.key_windowBackgroundWhite), resourcesProvider);
        promptCell.editText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                int tab = tabs != null ? tabs.getSelectedTab() : TAB_TRANSLATE;
                if (tab != TAB_STYLE) return;
                if (!(styleTabs != null && styleTabs.getSelectedTone() instanceof PromptTone)) return;
                cancelRequest();
                updatePromptEditText();
                updateButton();
            }
        });
        promptBox.addView(promptCell, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        promptBox.setPadding(dp(6), 0, dp(6), 0);
        promptCell.editText.setPadding(dp(11), dp(15), dp(42 + 11), dp(15));

        styleTabs = new Tabs(context, currentAccount, true, resourcesProvider);
        styleTabs.setDivider(true);
        styleTabs.setPadding(dp(8), dp(8), dp(8), dp(8));
        styleTabs.setRoundRadius(12);
        styleTabs.setOnItemLongClick(tab -> {
            if (tab.tone instanceof TLGen_AiComposeTone_aiComposeTone) {
                final TLGen_AiComposeTone_aiComposeTone tone = (TLGen_AiComposeTone_aiComposeTone) tab.tone;
                ItemOptions.makeOptions(container, resourcesProvider, tab)
                    .setScrimViewBackground(Theme.createRoundRectDrawable(dp(12), Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)))
                    .addIf(tone.creator, R.drawable.msg_edit, getString(R.string.AIEditorEditStyle), () -> {
                        new CreateAiStyleAlert(getContext(), resourcesProvider)
                            .setEditing(tone)
                            .setOnToneEdited(newTone -> {
                                if (newTone instanceof TLGen_AiComposeTone_aiComposeTone) {
                                    tonesController.edit((TLGen_AiComposeTone_aiComposeTone) newTone);
                                }
                                updateStyles();
                            })
                            .show();
                    })
                    .add(R.drawable.msg_share, getString(R.string.AIEditorShareStyle), () -> {
                        final String link = "https://t.me/addstyle/" + tone.slug;
                        new ShareAlert(context, null, link, false, link, false, resourcesProvider) {
                            @Override
                            protected void onSend(LongSparseArray<TLGen_Dialog> dids, int count, TLRPC.TL_forumTopic topic, boolean showToast) {
                                if (!showToast) return;
                                final BulletinFactory bulletinFactory = BulletinFactory.of(bulletinContainer, resourcesProvider);
                                if (bulletinFactory != null) {
                                    if (dids.size() == 1) {
                                        long did = dids.keyAt(0);
                                        if (did == UserConfig.getInstance(currentAccount).clientUserId) {
                                            bulletinFactory.createSimpleBulletin(R.raw.saved_messages, AndroidUtilities.replaceTags(LocaleController.formatString(R.string.AIEditorStyleSharedToSavedMessages)), Bulletin.DURATION_PROLONG).hideAfterBottomSheet(false).show();
                                        } else if (did < 0) {
                                            final TLGen_Chat chat = MessagesController.getInstance(currentAccount).getChat(-did);
                                            bulletinFactory.createSimpleBulletin(R.raw.forward, AndroidUtilities.replaceTags(LocaleController.formatString(R.string.AIEditorStyleSharedTo, topic != null ? topic.title : chat.title)), Bulletin.DURATION_PROLONG).hideAfterBottomSheet(false).show();
                                        } else {
                                            final TLGen_User user = MessagesController.getInstance(currentAccount).getUser(did);
                                            bulletinFactory.createSimpleBulletin(R.raw.forward, AndroidUtilities.replaceTags(LocaleController.formatString(R.string.AIEditorStyleSharedTo, user.first_name)), Bulletin.DURATION_PROLONG).hideAfterBottomSheet(false).show();
                                        }
                                    } else {
                                        bulletinFactory.createSimpleBulletin(R.raw.forward, AndroidUtilities.replaceTags(LocaleController.formatPluralString("AIEditorStyleSharedToManyChats", dids.size(), dids.size()))).hideAfterBottomSheet(false).show();
                                    }
                                    try {
                                        bulletinContainer.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                                    } catch (Exception ignored) {}
                                }
                            }
                        }.show();
                    })
                    .addIf(!tone.creator, R.drawable.msg_delete, getString(R.string.AIEditorRemoveStyle), true, () -> {
                        tonesController.unsave(tone);
                    })
                    .addIf(tone.creator, R.drawable.msg_delete, getString(R.string.AIEditorDeleteStyle), true, () -> {
                        new AlertDialog.Builder(getContext(), resourcesProvider)
                            .setTitle(getString(R.string.AIEditorDeleteStyle))
                            .setMessage(getString(R.string.AIEditorDeleteStyleText))
                            .setNegativeButton(getString(R.string.Cancel), null)
                            .setPositiveButton(getString(R.string.Delete), (di, w) -> {
                                final Browser.Progress progress = di.makeButtonLoading(BUTTON_POSITIVE);

                                progress.init();
                                final TLMethod_aicompose_deleteTone req = new TLMethod_aicompose_deleteTone();
                                req.tone = TLInputAiComposeToneHelper.of(tone);
                                ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (bool, err) -> {
                                    progress.end();

                                    MessagesController.getInstance(currentAccount).getTonesController().remove(tone);
                                    updateStyles();
                                });
                            })
                            .makeRed(AlertDialog.BUTTON_POSITIVE)
                            .show();
                    })
                    .show();
                return true;
            }
            return false;
        });
        updateStyles();
        styleTabs.selectTab(-1);

        to_lang = TranslateAlert2.getToLanguage();
        if (to_lang == null) {
            to_lang = TranslateController.currentLanguage();
        }

        ignoreTouchActionBar = false;
        headerMoveTop = dp(12);
        topPadding = 0.35f;

        setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));

        buttonContainer = new LinearLayout(context);
        buttonContainer.setOrientation(LinearLayout.HORIZONTAL);
        buttonContainer.setPadding(dp(12), dp(6), dp(12), dp(12));
        buttonContainer.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {
            Theme.multAlpha(getThemedColor(Theme.key_windowBackgroundGray), 0.0f),
            getThemedColor(Theme.key_windowBackgroundGray),
            getThemedColor(Theme.key_windowBackgroundGray)
        }));

        button = new ButtonWithCounterView(context, resourcesProvider).setRound();
        button.setScaleLoading(true); // [AI-ALWAYS]
        buttonContainer.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 1, Gravity.FILL));

        sendButton = new ButtonWithCounterView(context, resourcesProvider).setRound();
        sendButton.setOnClickListener(v -> {
            runSend(0, 0, true);
            dismiss();
        });
        sendButton.setOnLongClickListener(v -> {
            if (editing) return false;
            if (!hasSendResult()) return false;
            final boolean self = dialogId == UserConfig.getInstance(currentAccount).getClientUserId();
            ItemOptions.makeOptions(container, resourcesProvider, sendButton)
                .addIf(!self, R.drawable.input_notify_off, getString(R.string.SendWithoutSound), () -> {
                    runSend(0, 0, false);
                    dismiss();
                })
                .add(R.drawable.msg_calendar2, getString(self ? R.string.SetReminder : R.string.ScheduleMessage), () -> {
                    AlertsCreator.createScheduleDatePickerDialog(context, dialogId, new AlertsCreator.ScheduleDatePickerDelegate() {
                        @Override
                        public void didSelectDate(boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
                            runSend(scheduleDate, scheduleRepeatPeriod, notify);
                            dismiss();
                        }
                    }, resourcesProvider);
                })
                .show();
            return true;
        });
        buttonContainer.addView(sendButton, LayoutHelper.createLinear(48, 48, Gravity.RIGHT, 10, 0, 0, 0));

        allButton = new ButtonWithCounterView(context, resourcesProvider).setRound();
        final SpannableStringBuilder limitButtonText = new SpannableStringBuilder(getString(R.string.AIEditorLimitButton));
        limitButtonText.append(" ");
        int from = limitButtonText.length();
        limitButtonText.append("x50");
        limitButtonText.setSpan(new LimitSpan("x50"), from, limitButtonText.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        allButton.setText(limitButtonText);
        allButton.setOnClickListener(v -> {
            new PremiumFeatureBottomSheet(getContext(), PremiumPreviewFragment.PREMIUM_FEATURE_AI_EDITOR, true, resourcesProvider).show();
        });

        FrameLayout.LayoutParams buttonContainerLayoutParams = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM);
        buttonContainerLayoutParams.leftMargin += backgroundPaddingLeft;
        buttonContainerLayoutParams.rightMargin += backgroundPaddingLeft;
        containerView.addView(buttonContainer, buttonContainerLayoutParams);

        FrameLayout.LayoutParams allButtonLayoutParams = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.BOTTOM, 12, 6, 12, 12);
        allButtonLayoutParams.leftMargin += backgroundPaddingLeft;
        allButtonLayoutParams.rightMargin += backgroundPaddingLeft;
        containerView.addView(allButton, allButtonLayoutParams);

        bulletinContainer = new FrameLayout(context);
        final FrameLayout.LayoutParams bulletinContainerLayoutParams = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 200, Gravity.BOTTOM, 0, 0, 0, 12 + 48);
        bulletinContainerLayoutParams.leftMargin += backgroundPaddingLeft;
        bulletinContainerLayoutParams.rightMargin += backgroundPaddingLeft;
        containerView.addView(bulletinContainer, bulletinContainerLayoutParams);

        updateButton(false);

        recyclerListView.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, dp(6 + 48 + 12));
        recyclerListView.setClipToPadding(false);
        recyclerListView.setSections();
        recyclerListView.setOnItemClickListener((view, position) -> {
            final UItem item = adapter.getItem(position - 1);
            if (item == null) return;
        });

        takeTranslationIntoAccount = true;
        final DefaultItemAnimator itemAnimator = new DefaultItemAnimator() {
            @Override
            protected void onMoveAnimationUpdate(RecyclerView.ViewHolder holder) {
                containerView.invalidate();
            }
        };
        itemAnimator.setSupportsChangeAnimations(false);
        itemAnimator.setDelayAnimations(false);
        itemAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        itemAnimator.setDurations(300); // [AI-ALWAYS] was 350
        recyclerListView.setItemAnimator(itemAnimator);
        recyclerListView.setOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                updateStyleHintY();
            }
        });

        adapter.update(false);

        AndroidUtilities.runOnUIThread(this::showStyleHint);

        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.loadedAiComposeTones);
    }

    private void updateButton() {
        updateButton(true);
    }

    @Override
    public void dismiss() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.loadedAiComposeTones);
        if (tonesController != null) {
            tonesController.open = false;
        }
        super.dismiss();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.loadedAiComposeTones) {
            updateStyles();
        }
    }

    private void updateStyles() {
        final TLGen_AiComposeTone wasSelectedTone = styleTabs.getSelectedTone();
        styleTabs.clearTabs();
        if (isRich()) {
            styleTabs.addTab(new PromptTone(), this::selectStyle);
        }
        styleTabs.addTab(null, this::selectStyle);
        for (TLGen_AiComposeTone tone : tonesController.tones) {
            styleTabs.addTab(tone, this::selectStyle);
        }
        if (wasSelectedTone != styleTabs.getSelectedTone()) {
            styleTabs.selectTone(null, true);
        }
    }

    private void updateSendButtonIcon() {
        sendButton.setVisibility(editing || !hasSend() ? View.GONE : View.VISIBLE);
        final SpannableStringBuilder sendButtonText = new SpannableStringBuilder(getString(R.string.Send));
        final ColoredImageSpan sendIconSpan = new ColoredImageSpan(editing ? R.drawable.filled_profile_edit_24 : R.drawable.send_plane_24);
        sendIconSpan.setTranslateY(dp(1));
        sendButtonText.setSpan(sendIconSpan, 0, sendButtonText.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sendButton.setText(sendButtonText);
    }

    private boolean newPrompt;
    private void updatePromptEditText() {
        final boolean isNewPrompt = !TextUtils.equals(promptText, promptCell.editText.getText().toString());
        if (newPrompt == isNewPrompt) return;
        promptCell.editText.animate()
            .alpha((newPrompt = isNewPrompt) ? 1.0f : 0.5f)
            .setDuration(320)
            .start();
        adapter.update(true);
    }

    private String promptText;
    private boolean errored;
    private boolean showLimit;
    private boolean buttonShowLimit;
    // [AI-ALWAYS] Apply loading: the spinner only for requests longer than 150 ms, and once shown it stays >= 300 ms
    private boolean buttonLoadingShown;
    private long buttonLoadingShownAt;
    private Runnable buttonLoadingRunnable;

    private void setButtonLoading(boolean want) {
        if (buttonLoadingRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(buttonLoadingRunnable);
            buttonLoadingRunnable = null;
        }
        if (want == buttonLoadingShown) return;
        final long delay = want ? 150 : Math.max(0, 300 - (android.os.SystemClock.uptimeMillis() - buttonLoadingShownAt));
        buttonLoadingRunnable = () -> {
            buttonLoadingRunnable = null;
            buttonLoadingShown = want;
            if (want) buttonLoadingShownAt = android.os.SystemClock.uptimeMillis();
            button.setLoading(want);
        };
        if (delay <= 0) buttonLoadingRunnable.run();
        else AndroidUtilities.runOnUIThread(buttonLoadingRunnable, delay);
    }

    private void updateButton(boolean animated) {
        if (errored) {
            button.setText(getString(R.string.OK));
            button.setOnClickListener(v -> dismiss());
        } else {
            int tab = tabs != null ? tabs.getSelectedTab() : TAB_TRANSLATE;
            if (tab == TAB_STYLE && styleTabs.getSelectedTone() instanceof PromptTone && !TextUtils.equals(promptCell.getText().toString(), promptText)) {
                button.setText(getString(R.string.ArticleAIGenerate));
                button.setOnClickListener(v -> {
                    AndroidUtilities.hideKeyboard(promptCell.editText);
                    promptText = promptCell.getText().toString();
                    updatePromptEditText();
                    updateButton(true);
                    request();
                });
            } else if (onUseRichListener != null || onUseListener != null) {
                button.setText(getString(R.string.AIEditorApply));
                button.setOnClickListener(v -> {
                    if (onUseRichListener != null) {
                        final TLGen_RichMessage rich = getResultRich();
                        if (rich != null) {
                            onUseRichListener.run(rich);
                        }
                    } else if (onUseListener != null && getResultText() != null) {
                        onUseListener.run(getResultText());
                    }
                    dismiss();
                });
            } else {
                button.setText(getString(R.string.OK));
                button.setOnClickListener(v -> dismiss());
            }
        }
        setButtonLoading(loading); // [AI-ALWAYS] debounced, scale + crossfade

        if (animated && buttonShowLimit == showLimit) return;
        buttonShowLimit = showLimit;
        if (animated) {
            allButton.setVisibility(View.VISIBLE);
            buttonContainer.setVisibility(View.VISIBLE);
            allButton.animate()
                .alpha(showLimit ? 1.0f : 0.0f)
                .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                .setDuration(320)
                .withEndAction(() -> {
                    if (!showLimit) allButton.setVisibility(View.GONE);
                })
                .start();
            buttonContainer.animate()
                .alpha(!showLimit ? 1.0f : 0.0f)
                .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                .setDuration(320)
                .withEndAction(() -> {
                    if (showLimit) buttonContainer.setVisibility(View.GONE);
                })
                .start();
        } else {
            allButton.setVisibility(showLimit ? View.VISIBLE : View.GONE);
            allButton.setAlpha(showLimit ? 1.0f : 0.0f);
            buttonContainer.setVisibility(!showLimit ? View.VISIBLE : View.GONE);
            buttonContainer.setAlpha(!showLimit ? 1.0f : 0.0f);
        }
    }

    private void showStyleHint() {
        if (styleTabs != null && styleTabs.getSelectedTone() != null) return; // [AI-ALWAYS] the chat's style is already picked
        if (styleHint != null) {
            styleHint.hide();
            styleHint = null;
        }

        styleHint = new HintView2(getContext(), HintView2.DIRECTION_TOP);
        styleHint.setRoundingWithCornerEffect(false);
        styleHint.setPadding(dp(8), 0, dp(8), 0);
        styleHint.setRounding(20);
        styleHint.setShadow(dp(12), 0, dp(4), Theme.multAlpha(0xFF000000, .25f));
        styleHint.setText(getString(R.string.AIEditorChooseStyle));
        if (androidx.core.graphics.ColorUtils.calculateLuminance(getThemedColor(Theme.key_windowBackgroundWhite)) < .5f) {
            // [AI-ALWAYS] night: lighten instead of darken (light translucent glass, light primary text)
            styleHint.setBgColor(0x38FFFFFF);
            styleHint.setTextColor(0xFFFFFFFF);
            styleHint.setShadow(dp(12), 0, dp(4), Theme.multAlpha(0xFF000000, .12f));
        }
        styleHint.setJoint(0.5f, 0);
        styleHint.setDuration(8000L);
        containerView.addView(styleHint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 200, Gravity.TOP | Gravity.FILL_HORIZONTAL, 0, 0, 0, 0));
        styleHint.show();

        updateStyleHintY();
        // [AI-STYLE-HINT] user 11-25: the tail pointed above the style icons — it was placed once, before the list had
        // settled (rows still sliding in with the sheet / item animator) and only re-placed on a scroll. It now follows
        // the style row every frame while it is shown.
        final HintView2 hint = styleHint;
        final android.view.ViewTreeObserver.OnPreDrawListener follow = new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (styleHint != hint || hint.getParent() == null) {
                    if (recyclerListView.getViewTreeObserver().isAlive()) recyclerListView.getViewTreeObserver().removeOnPreDrawListener(this);
                    return true;
                }
                placeStyleHint(false);
                return true;
            }
        };
        recyclerListView.getViewTreeObserver().addOnPreDrawListener(follow);
    }

    private final int[] hintLocA = new int[2], hintLocB = new int[2];

    private void updateStyleHintY() {
        placeStyleHint(true);
    }

    private void placeStyleHint(boolean hideIfGone) {
        if (styleHint == null) return;

        View styleTabs = null;
        for (int i = 0; i < recyclerListView.getChildCount(); ++i) {
            final View child = recyclerListView.getChildAt(i);
            final int position = recyclerListView.getChildAdapterPosition(child) - 1;
            final UItem item = adapter.getItem(position);
            if (item != null && item.view == this.styleTabs) {
                styleTabs = child;
                break;
            }
        }
        if (styleTabs != null) {
            styleHint.setVisibility(View.VISIBLE);
            // by window positions: the list isn't a direct child of the sheet's container, so its own y missed the offset
            // of whatever holds it; the row's y here includes its item-animator translation
            styleTabs.getLocationInWindow(hintLocA);
            ((View) styleHint.getParent()).getLocationInWindow(hintLocB);
            final float y = hintLocA[1] - hintLocB[1] + styleTabs.getHeight() * styleTabs.getScaleY();
            if (Math.abs(styleHint.getTranslationY() - y) > .5f) styleHint.setTranslationY(y);
        } else if (!hideIfGone) {
            styleHint.setVisibility(View.INVISIBLE);
        } else {
            styleHint.setVisibility(View.INVISIBLE);
            styleHint.hide();
        }
    }

    private void selectTab(int tab) {
        if (tabs.getSelectedTab() == tab) return;
        if (styleHint != null) {
            styleHint.hide();
        }
        tabs.selectTab(tab);
        request();
        adapter.update(true);
    }

    public static void showStylesLimitToast(BulletinFactory bulletinFactory, int currentAccount) {
        if (bulletinFactory == null || bulletinFactory.getContext() == null) return;
        final MessagesController m = MessagesController.getInstance(currentAccount);
        final boolean isPremium = UserConfig.getInstance(currentAccount).isPremium();
        bulletinFactory.createSimpleBulletin(
            !isPremium ? R.raw.star_premium_2 : R.raw.error,
            getString(R.string.AIEditorStyleLimitTitle),
            replaceSingleTag(
                !isPremium ?
                    formatString(R.string.AIEditorStyleLimitTextPremium, m.config.aicomposeToneSavedLimitDefault.get(), m.config.aicomposeToneSavedLimitPremium.get()) :
                    formatString(R.string.AIEditorStyleLimitText, m.config.aicomposeToneSavedLimitPremium.get()),
                () -> {
                    new PremiumFeatureBottomSheet(bulletinFactory.getContext(), PremiumPreviewFragment.PREMIUM_FEATURE_AI_EDITOR, true, bulletinFactory.getResourcesProvider()).show();
                }
            )
        ).show();
    }

    private void selectStyle(TLGen_AiComposeTone tone) {
        if (styleHint != null) {
            styleHint.hide();
        }
        if (tone instanceof PromptTone) {
            styleTabs.selectTone(tone);
            adapter.update(true);
            AndroidUtilities.runOnUIThread(() -> {
                AndroidUtilities.showKeyboard(promptCell.editText);
            }, 150);
            return;
        }
        if (tone == null) {
            if (
                tonesController.getSavedTonesCount() + 1 >
                    (UserConfig.getInstance(currentAccount).isPremium() ?
                        MessagesController.getInstance(currentAccount).config.aicomposeToneSavedLimitPremium.get() :
                        MessagesController.getInstance(currentAccount).config.aicomposeToneSavedLimitDefault.get()
                    )
            ) {
                showStylesLimitToast(BulletinFactory.of(bulletinContainer, resourcesProvider), currentAccount);
                return;
            }
            new CreateAiStyleAlert(getContext(), resourcesProvider)
                .setOnToneCreated(newTone -> {
                    tonesController.tones.add(0, newTone);
                    updateStyles();

                    BulletinFactory.of(bulletinContainer, resourcesProvider)
                        .createEmojiBulletin(
                            newTone.emoji_id,
                            formatString(R.string.AIEditorToneCreatedTitle, newTone.title),
                            getString(R.string.AIEditorToneCreatedText)
                        )
                        .show();
                })
                .show();
            return;
        }
        if (styleTabs.getSelectedTone() == tone) {
            deselectStyle(); // [AI-ALWAYS] second tap on the selected chip deselects it
            return;
        }
        styleTabs.selectTone(tone);
        request();
        adapter.update(true);
    }

    /** [AI-ALWAYS] Back to the initial "no style" state: Original preview, "Always" off + its subtitle gone. */
    private void deselectStyle() {
        if (loading || styledTextLoading) cancelRequest();
        styleTabs.selectTab(-1);
        styledTextLoading = false;
        styledText = null;
        styledTextRich = null;
        lastRequest[TAB_STYLE] = null;
        if (hasAlways() && AiAlways.get(currentAccount, dialogId) != null) {
            AiAlways.set(currentAccount, dialogId, null);
            if (onAlwaysChanged != null) onAlwaysChanged.run();
        }
        updateButton();
        request(); // emoji-only still rewrites; otherwise a no-op that refreshes the Always cell
        adapter.update(true);
    }

    private void selectStyle(int tab) {
        if (styleTabs.getSelectedTab() == tab) return;
        if (styleHint != null) {
            styleHint.hide();
        }
        styleTabs.selectTab(tab);
        request();
        adapter.update(true);
    }

    @Override
    protected void onContainerViewTranslation() {
        super.onContainerViewTranslation();
        if (keyboardContentAnimator != null) {
            buttonContainer.setTranslationY(-(float) keyboardContentAnimator.getAnimatedValue());
        } else {
            buttonContainer.setTranslationY(0);
        }
    }

    @Override
    protected void onActionBarAlpha(float alpha) {
        closeView.setAlpha(1.0f - alpha);
        closeView.setScaleX(lerp(0.6f, 1.0f, 1.0f - alpha));
        closeView.setScaleY(lerp(0.6f, 1.0f, 1.0f - alpha));
    }

    public static CharSequence copy(CharSequence c) {
        if (!(c instanceof Spanned))
            return c.toString();
        Spanned spanned = (Spanned) c;
        SpannableStringBuilder s = new SpannableStringBuilder(c.toString());
        final Class[] spanClasses = new Class[] {
            TextStyleSpan.class,
            CodeHighlighting.Span.class,
            SquigglyLinesSpan.class,
            URLSpanUserMention.class,
            URLSpanReplacement.class,
            URLSpanMono.class,
            URLSpanNoUnderline.class,
            FormattedDateSpan.class,
            URLSpanBrowser.class,
            URLSpanBotCommand.class,
            AnimatedEmojiSpan.class
        };
        for (Class clazz : spanClasses) {
            Object[] spans = spanned.getSpans(0, spanned.length(), clazz);
            for (Object span : spans) {
                final int start = spanned.getSpanStart(span);
                final int end = spanned.getSpanEnd(span);
                s.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return s;
    }

    public AIEditorAlert setText(TLGen_RichMessage richMessage) {
        this.textRich = richMessage;
        if (LanguageDetector.hasSupport()) {
            LanguageDetector.detectLanguage(format(textRich), lng -> {
                from_lang = lng;
                adapter.update(true);
            }, e -> {
                FileLog.e(e);
            });
        }
        updateStyles();
        return this;
    }

    private static String format(TLGen_RichMessage richMessage) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < richMessage.blocks.size(); ++i) {
            if (i > 0) s.append("\n");
            format(richMessage.blocks.get(i), s);
        }
        return s.toString();
    }
    private static void format(TL_iv.RichText text, StringBuilder out) {
        if (text instanceof TL_iv.textPlain) {
            out.append(((TL_iv.textPlain) text).text);
        } else if (text instanceof TL_iv.textConcat) {
            final TL_iv.textConcat concat = (TL_iv.textConcat) text;
            for (int i = 0; i < concat.texts.size(); ++i)
                format(concat.texts.get(i), out);
        } else if (text != null) {
            format(text.text, out);
        }
    }
    private static void format(TL_iv.PageBlock block, StringBuilder out) {
        if (
            block instanceof TL_iv.pageBlockHeading1 ||
            block instanceof TL_iv.pageBlockHeading2 ||
            block instanceof TL_iv.pageBlockHeading3 ||
            block instanceof TL_iv.pageBlockHeading4 ||
            block instanceof TL_iv.pageBlockHeading5 ||
            block instanceof TL_iv.pageBlockHeading6 ||
            block instanceof TL_iv.pageBlockParagraph ||
            block instanceof TL_iv.pageBlockPreformatted ||
            block instanceof TL_iv.pageBlockFooter
        ) {
            format(block.text, out);
        } else if (
            block instanceof TL_iv.pageBlockMap ||
            block instanceof TL_iv.pageBlockAudio ||
            block instanceof TL_iv.pageBlockDocument ||
            block instanceof TL_iv.pageBlockVideo ||
            block instanceof TL_iv.pageBlockPhoto ||
            block instanceof TL_iv.pageBlockSlideshow ||
            block instanceof TL_iv.pageBlockCollage
        ) {
            if (block.caption != null)
                format(block.caption.text, out);
        } else if (block instanceof TL_iv.pageBlockTable) {
            final TL_iv.pageBlockTable table = (TL_iv.pageBlockTable) block;
            if (table.title != null)
                format(table.title, out);
        } else if (block instanceof TL_iv.pageBlockList) {
            final TL_iv.pageBlockList list = (TL_iv.pageBlockList) block;
            for (int i = 0; i < list.items.size(); ++i) {
                if (i > 0) out.append("\n");
                final TLGen_PageListItem item = list.items.get(i);
                if (item instanceof TLGen_PageListItem_pageListItemText) {
                    format(((TLGen_PageListItem_pageListItemText) item).text, out);
                } else if (item instanceof TLGen_PageListItem_pageListItemBlocks) {
                    final ArrayList<TL_iv.PageBlock> blocks = ((TLGen_PageListItem_pageListItemBlocks) item).blocks;
                    for (int j = 0; j < blocks.size(); ++j) {
                        if (j > 0) out.append("\n");
                        format(blocks.get(j), out);
                    }
                }
            }
        } else if (block instanceof TL_iv.pageBlockOrderedList) {
            final TL_iv.pageBlockOrderedList list = (TL_iv.pageBlockOrderedList) block;
            for (int i = 0; i < list.items.size(); ++i) {
                if (i > 0) out.append("\n");
                final TLGen_PageListOrderedItem item = list.items.get(i);
                if (item instanceof TLGen_PageListOrderedItem_pageListOrderedItemText) {
                    format(((TLGen_PageListOrderedItem_pageListOrderedItemText) item).text, out);
                } else if (item instanceof TLGen_PageListOrderedItem_pageListOrderedItemBlocks) {
                    final ArrayList<TL_iv.PageBlock> blocks = ((TLGen_PageListOrderedItem_pageListOrderedItemBlocks) item).blocks;
                    for (int j = 0; j < blocks.size(); ++j) {
                        if (j > 0) out.append("\n");
                        format(blocks.get(j), out);
                    }
                }
            }
        }
    }

    // Flatten a rich message into a single styled CharSequence (blocks joined by newlines), preserving
    // inline formatting via RichTextStyle. Used to write an AI rich result back into a plain selection.
    public static CharSequence formatStyled(TLGen_RichMessage richMessage) {
        final SpannableStringBuilder s = new SpannableStringBuilder();
        if (richMessage == null) return s;
        for (int i = 0; i < richMessage.blocks.size(); ++i) {
            if (i > 0) s.append("\n");
            formatStyled(richMessage.blocks.get(i), s);
        }
        return s;
    }
    private static void formatStyled(TL_iv.PageBlock block, SpannableStringBuilder out) {
        if (
            block instanceof TL_iv.pageBlockHeading1 ||
            block instanceof TL_iv.pageBlockHeading2 ||
            block instanceof TL_iv.pageBlockHeading3 ||
            block instanceof TL_iv.pageBlockHeading4 ||
            block instanceof TL_iv.pageBlockHeading5 ||
            block instanceof TL_iv.pageBlockHeading6 ||
            block instanceof TL_iv.pageBlockParagraph ||
            block instanceof TL_iv.pageBlockPreformatted ||
            block instanceof TL_iv.pageBlockFooter
        ) {
            out.append(RichTextStyle.toSpannable(block.text, block));
        } else if (
            block instanceof TL_iv.pageBlockMap ||
            block instanceof TL_iv.pageBlockAudio ||
            block instanceof TL_iv.pageBlockDocument ||
            block instanceof TL_iv.pageBlockVideo ||
            block instanceof TL_iv.pageBlockPhoto ||
            block instanceof TL_iv.pageBlockSlideshow ||
            block instanceof TL_iv.pageBlockCollage
        ) {
            if (block.caption != null)
                out.append(RichTextStyle.toSpannable(block.caption.text, null));
        } else if (block instanceof TL_iv.pageBlockTable) {
            final TL_iv.pageBlockTable table = (TL_iv.pageBlockTable) block;
            if (table.title != null)
                out.append(RichTextStyle.toSpannable(table.title, null));
        } else if (block instanceof TL_iv.pageBlockList) {
            final TL_iv.pageBlockList list = (TL_iv.pageBlockList) block;
            for (int i = 0; i < list.items.size(); ++i) {
                if (i > 0) out.append("\n");
                final TLGen_PageListItem item = list.items.get(i);
                if (item instanceof TLGen_PageListItem_pageListItemText) {
                    out.append(RichTextStyle.toSpannable(((TLGen_PageListItem_pageListItemText) item).text, null));
                } else if (item instanceof TLGen_PageListItem_pageListItemBlocks) {
                    final ArrayList<TL_iv.PageBlock> blocks = ((TLGen_PageListItem_pageListItemBlocks) item).blocks;
                    for (int j = 0; j < blocks.size(); ++j) {
                        if (j > 0) out.append("\n");
                        formatStyled(blocks.get(j), out);
                    }
                }
            }
        } else if (block instanceof TL_iv.pageBlockOrderedList) {
            final TL_iv.pageBlockOrderedList list = (TL_iv.pageBlockOrderedList) block;
            for (int i = 0; i < list.items.size(); ++i) {
                if (i > 0) out.append("\n");
                final TLGen_PageListOrderedItem item = list.items.get(i);
                if (item instanceof TLGen_PageListOrderedItem_pageListOrderedItemText) {
                    out.append(RichTextStyle.toSpannable(((TLGen_PageListOrderedItem_pageListOrderedItemText) item).text));
                } else if (item instanceof TLGen_PageListOrderedItem_pageListOrderedItemBlocks) {
                    final ArrayList<TL_iv.PageBlock> blocks = ((TLGen_PageListOrderedItem_pageListOrderedItemBlocks) item).blocks;
                    for (int j = 0; j < blocks.size(); ++j) {
                        if (j > 0) out.append("\n");
                        formatStyled(blocks.get(j), out);
                    }
                }
            }
        }
    }

    private static TLGen_InputRichMessage_inputRichMessage toInput(TLGen_RichMessage rich) {
        final TLGen_InputRichMessage_inputRichMessage in = new TLGen_InputRichMessage_inputRichMessage();
        if (rich == null) return in;
        in.rtl = rich.rtl;
        in.blocks = new ArrayList<>(rich.blocks.size());
        for (int i = 0; i < rich.blocks.size(); ++i) {
            in.blocks.add(SendMessagesHelper.toInputPageBlock(rich.blocks.get(i)));
        }
        if (rich.photos != null && !rich.photos.isEmpty()) {
            in.flags |= TLObject.FLAG_2;
            for (TLRPC.Photo p : rich.photos) {
                final TLGen_InputPhoto_inputPhoto ip = new TLGen_InputPhoto_inputPhoto();
                ip.id = p.id;
                ip.access_hash = p.access_hash;
                ip.file_reference = p.file_reference != null ? p.file_reference : new byte[0];
                in.photos.add(ip);
            }
        }
        if (rich.documents != null && !rich.documents.isEmpty()) {
            in.flags |= TLObject.FLAG_3;
            for (TLRPC.Document d : rich.documents) {
                final TLGen_InputDocument_inputDocument id = new TLGen_InputDocument_inputDocument();
                id.id = d.id;
                id.access_hash = d.access_hash;
                id.file_reference = d.file_reference != null ? d.file_reference : new byte[0];
                in.documents.add(id);
            }
        }
        return in;
    }

    private UItem previewItem(int id, TLGen_RichMessage rich, boolean loading) {
        final UItem item = RichMessageLayout.PreviewView.Factory.of(rich != null ? rich : textRich);
        item.id = id;
        item.checked = loading;
        return item;
    }

    public AIEditorAlert setText(String from_lang, CharSequence text) {
        this.text = copy(text);
        this.from_lang = from_lang;
        return this;
    }
    public AIEditorAlert setText(CharSequence text) {
        this.text = copy(text);
        if (LanguageDetector.hasSupport()) {
            LanguageDetector.detectLanguage(text.toString(), lng -> {
                from_lang = lng;
                adapter.update(true);
            }, e -> {
                FileLog.e(e);
            });
        }
        return this;
    }
    public AIEditorAlert setOnUse(Utilities.Callback<CharSequence> onUse) {
        this.onUseListener = onUse;
        return this;
    }
    public AIEditorAlert setOnUseRich(Utilities.Callback<TLGen_RichMessage> onUseRich) {
        this.onUseRichListener = onUseRich;
        return this;
    }

    private boolean isRich() {
        return textRich != null;
    }
    public AIEditorAlert setOnSend(long dialogId, boolean editing, Utilities.Callback4<CharSequence, Integer, Integer, Boolean> onSend) {
        this.dialogId = dialogId;
        this.editing = editing;
        this.onSendListener = onSend;
        ensureAlwaysCell(); // [AI-ALWAYS]
        return this;
    }
    public AIEditorAlert setOnSendRich(long dialogId, Utilities.Callback4<TLGen_RichMessage, Integer, Integer, Boolean> onSend) {
        this.dialogId = dialogId;
        this.onSendRichListener = onSend;
        return this;
    }

    private boolean hasSend() {
        return onSendRichListener != null || onSendListener != null;
    }
    private boolean hasSendResult() {
        return onSendRichListener != null ? getResultRich() != null : (onSendListener != null && getResultText() != null);
    }
    private void runSend(int scheduleDate, int scheduleRepeatPeriod, boolean notify) {
        if (onSendRichListener != null) {
            final TLGen_RichMessage rich = getResultRich();
            if (rich != null) {
                onSendRichListener.run(rich, scheduleDate, scheduleRepeatPeriod, notify);
            }
        } else if (onSendListener != null && getResultText() != null) {
            onSendListener.run(getResultText(), scheduleDate, scheduleRepeatPeriod, notify);
        }
    }

    private CharSequence title;
    private RLottieDrawable titleLoadingDrawable;

    @Override
    protected CharSequence getTitle() {
        if (title == null) {
            title = getString(R.string.AIEditor);
            titleLoadingDrawable = new RLottieDrawable(R.raw.emoji_stars, dp(24), dp(24));
            titleLoadingDrawable.setAllowDecodeSingleFrame(true);
            titleLoadingDrawable.setAutoRepeat(1);
        }
        return title;
    }

    private UniversalAdapter adapter;
    @Override
    protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
        adapter = new UniversalAdapter(listView, getContext(), currentAccount, 0, true, this::fillItems, resourcesProvider);
        adapter.setApplyBackground(false);
        return adapter;
    }

    private boolean collapsed = true;

    private void toggleEmojify(View view) {
        emojify = !emojify;
        request();
        if (view instanceof LinearLayout) {
            final LinearLayout linearLayout = (LinearLayout) view;
            if (linearLayout.getChildAt(0) instanceof CheckBox2) {
                ((CheckBox2) linearLayout.getChildAt(0)).setChecked(emojify, true);
            }
        }
    }

    private CharSequence getResultText() {
        if (isRich()) {
            final TLGen_RichMessage rich = getResultRich();
            return rich == null ? null : formatStyled(rich);
        }
        if (loading) return null;
        final int tab = tabs.getSelectedTab();
        if (tab == TAB_TRANSLATE) {
            if (translatedTextLoading) return null;
            return translatedText;
        } else if (tab == TAB_FIX) {
            if (fixedTextLoading) return null;
            return fixedTextToCopy;
        } else {
            if (styledTextLoading) return null;
            if (styledText == null)
                return text;
            return styledText;
        }
    }

    private TLGen_RichMessage getResultRich() {
        if (loading) return null;
        final int tab = tabs.getSelectedTab();
        if (tab == TAB_TRANSLATE) {
            if (translatedTextLoading) return null;
            return translatedTextRich;
        } else if (tab == TAB_FIX) {
            if (fixedTextLoading) return null;
            return fixedTextRich;
        } else {
            if (styledTextLoading) return null;
            if (styledTextRich == null)
                return textRich;
            return styledTextRich;
        }
    }

    private void copyResult(View view) {
        if (loading) return;
        AndroidUtilities.addToClipboard(getResultText());
    }

    private void collapse(View view) {
        collapsed = false;
        saveScrollPosition();
        adapter.update(true);
        applyScrolledPosition(true);
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asShadow(null));
        items.add(UItem.asCustomShadow(tabsContainer));
        items.add(UItem.asShadow(null));
        adapter.itemsOffset = 1;
        adapter.whiteSectionStart();
        int tab = tabs != null ? tabs.getSelectedTab() : TAB_TRANSLATE;
        if (tab == TAB_TRANSLATE) {
            if (from_lang != null && !from_lang.equalsIgnoreCase("und")) {
                String lng = languageName(from_lang, null, genitive);
                String from = getString(genitive != null && genitive[0] ? R.string.AIEditorFrom : R.string.AIEditorFromOther);
                int index = from.indexOf("%s");
                String before, after;
                if (index < 0) {
                    before = ""; after = "";
                } else {
                    before = from.substring(0, index);
                    after = from.substring(index + 2);
                }
                if (TextUtils.isEmpty(before)) lng = capitalFirst(lng);
                items.add(TranslateAlert3.Header.Factory.of(3, before, lng, after, null));
            } else {
                items.add(TranslateAlert3.Header.Factory.of(3, getString(R.string.AIEditorOriginalText), null, null, null));
            }
            items.add(isRich() ? previewItem(4, textRich, false) : TranslateAlert3.Text.Factory.of(4, text, collapsed, false, this::collapse, null, null));

            String lng = languageName(to_lang, accusative);
            String to = getString(accusative != null && accusative[0] ? R.string.AIEditorTo : R.string.AIEditorToOther);
            int index = to.indexOf("%s");
            String before, after;
            if (index < 0) {
                before = ""; after = "";
            } else {
                before = to.substring(0, index);
                after = to.substring(index + 2);
            }
            if (TextUtils.isEmpty(before)) lng = capitalFirst(lng);
            items.add(TranslateAlert3.Header.Factory.of(5, before, lng + (translateToneTitle != null ? " (" + translateToneTitle + ")" : ""), after, this::onToLangMenu, emojify, this::toggleEmojify, null));
            items.add(isRich() ? previewItem(6, translatedTextLoading || translatedTextRich == null ? textRich : translatedTextRich, translatedTextLoading) : TranslateAlert3.Text.Factory.of(translatedTextLoading ? 7 : 6, translatedText, false, false, null, null, !translatedTextLoading ? this::copyResult : null));
        } else if (tab == TAB_STYLE) {
            items.add(UItem.asCustom(styleTabs));
            if (styleTabs.getSelectedTone() instanceof PromptTone) {
                items.add(UItem.asCustom(10, promptBox));
                adapter.whiteSectionEnd();
                items.add(UItem.asShadow(11, null));
                adapter.whiteSectionStart();
            }
            if (styleTabs != null && styleTabs.getSelectedTab() < 0 && !emojify || styleTabs.getSelectedTone() instanceof PromptTone && !TextUtils.equals(promptCell.getText().toString(), promptText)) {
                items.add(TranslateAlert3.Header.Factory.of(5, getString(R.string.AIEditorOriginal), null, null, null, emojify, this::toggleEmojify, null));
                items.add(isRich() ? previewItem(6, textRich, false) : TranslateAlert3.Text.Factory.of(styledTextLoading ? 7 : 6, text, false, false, null, null, null));
            } else {
                items.add(TranslateAlert3.Header.Factory.of(7, getString(R.string.AIEditorResult), null, null, null, emojify, this::toggleEmojify, null));
                items.add(isRich() ? previewItem(8, styledTextLoading || styledTextRich == null ? textRich : styledTextRich, styledTextLoading) : TranslateAlert3.Text.Factory.of(styledTextLoading ? 7 : 6, styledText, false, false, null, null, !styledTextLoading ? this::copyResult : null));
            }
        } else if (tab == TAB_FIX) {
            items.add(TranslateAlert3.Header.Factory.of(3, getString(R.string.AIEditorOriginal), null, null, null));
            items.add(isRich() ? previewItem(4, textRich, false) : TranslateAlert3.Text.Factory.of(4, text, collapsed, false, this::collapse, null, null));

            items.add(TranslateAlert3.Header.Factory.of(5, getString(R.string.AIEditorResult), null, null, null));
            items.add(isRich() ? previewItem(6, fixedTextLoading || fixedTextRich == null ? textRich : fixedTextRich, fixedTextLoading) : TranslateAlert3.Text.Factory.of(fixedTextLoading ? 7 : 6, fixedText, false, false, null, null, !fixedTextLoading ? this::copyResult : null));
        }
        adapter.whiteSectionEnd();
        if (hasAlways()) { // [AI-ALWAYS]
            items.add(UItem.asShadow(21, null));
            adapter.whiteSectionStart();
            items.add(UItem.asCustom(20, alwaysCell));
            adapter.whiteSectionEnd();
            items.add(UItem.asShadow(22, ALWAYS_FOOTER));
            return;
        }
        items.add(UItem.asShadow(null));
    }

    // ---------------------------------------------------------------- [AI-ALWAYS] "Always use in this chat"

    private static final String ALWAYS_TITLE = "Always use in this chat";
    private static final String ALWAYS_FOOTER = "Every message you send in this chat will be rewritten with these settings.";
    private AlwaysCell alwaysCell;
    private Runnable onAlwaysChanged;
    private boolean alwaysRestored;

    /** Called after the per-chat setting was turned on / off / changed (the composer updates its send button). */
    public AIEditorAlert setOnAlwaysChanged(Runnable r) {
        onAlwaysChanged = r;
        return this;
    }

    private boolean hasAlways() {
        return alwaysCell != null && onSendListener != null && !editing && !isRich() && dialogId != 0;
    }

    private void ensureAlwaysCell() {
        if (alwaysCell != null) return;
        alwaysCell = new AlwaysCell(getContext(), resourcesProvider);
        // ON = the same accent as the Apply / send buttons (key_featuredStickers_addButton), Day and Night
        alwaysCell.getCheckBox().setColors(Theme.key_switchTrack, Theme.key_featuredStickers_addButton, Theme.key_windowBackgroundWhite, Theme.key_windowBackgroundWhite);
        // same selector as the island rows in Profile / Settings (RecyclerListView.setSections -> key_settings_listSelector);
        // the list clips each child to its rounded section, so a full-rect mask ends up island-shaped
        alwaysCell.setBackground(Theme.createSelectorDrawable(getThemedColor(Theme.key_settings_listSelector), Theme.RIPPLE_MASK_ALL));
        alwaysCell.setOnClickListener(v -> {
            final AiAlways.Setting stored = AiAlways.get(currentAccount, dialogId);
            if (stored != null) {
                AiAlways.set(currentAccount, dialogId, null);
            } else {
                final AiAlways.Setting cur = currentAlways();
                if (cur == null) {
                    AndroidUtilities.shakeViewSpring(alwaysCell, 4);
                    return;
                }
                AiAlways.set(currentAccount, dialogId, cur);
            }
            updateAlways();
            if (onAlwaysChanged != null) onAlwaysChanged.run();
        });
    }

    /** The current selection as a storable setting, or null when it rewrites nothing (e.g. Style with no style picked). */
    private AiAlways.Setting currentAlways() {
        if (tabs == null) return null;
        final int tab = tabs.getSelectedTab();
        final TLMethod_messages_composeMessageWithAI req = buildRequest(tab);
        if (!req.proofread && req.translate_to_lang == null && req.tone == null) return null;
        if (req.tone instanceof TLGen_InputAiComposeTone_inputAiComposeToneSingleUse) return null; // a one-off prompt can't be kept for the chat
        final AiAlways.Setting s = new AiAlways.Setting();
        s.tab = tab;
        s.proofread = req.proofread;
        s.emojify = req.emojify;
        s.lang = req.translate_to_lang;
        s.tone = req.tone;
        if (tab == TAB_TRANSLATE) {
            final String lng = capitalFirst(TranslateAlert2.languageName(to_lang));
            s.label = translateToneTitle != null ? translateToneTitle + " " + lng : lng;
        } else if (tab == TAB_STYLE) {
            final TLGen_AiComposeTone tone = styleTabs.getSelectedTone();
            s.label = tone instanceof PromptTone ? getString(R.string.AIEditorTabStyle) : tone != null && !TextUtils.isEmpty(tone.title) ? tone.title : getString(R.string.AIEditorTabStyle);
        } else {
            s.label = getString(R.string.AIEditorTabFix);
        }
        if (s.emojify) s.label += " + Emoji";
        return s;
    }

    private ArrowRightSpan alwaysArrowSpan;

    /** [AI-ALWAYS] TextCheckCell that morphs 50dp single-line <-> 60dp title + subtitle. */
    private static class AlwaysCell extends TextCheckCell {
        boolean inited;
        private float progress, target;
        private android.animation.ValueAnimator animator;

        AlwaysCell(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context, 21, false, resourcesProvider);
        }

        void setSubtitle(CharSequence sub, boolean animated) {
            if (sub != null) getValueTextView().setText(sub); // on hide the old text stays while it fades out
            final float t = sub != null ? 1.0f : 0.0f;
            if (target == t && (animator != null || progress == t)) return;
            target = t;
            if (animator != null) {
                animator.removeAllListeners();
                animator.cancel();
                animator = null;
            }
            if (!animated) {
                progress = t;
                requestLayout();
                return;
            }
            animator = android.animation.ValueAnimator.ofFloat(progress, t);
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                requestLayout();
            });
            animator.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator animation) {
                    animator = null;
                    progress = target;
                    requestLayout();
                }
            });
            animator.setDuration(240);
            animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            animator.start();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            setMeasuredDimension(getMeasuredWidth(), Math.round(AndroidUtilities.lerp(dp(50), dp(60), progress)));
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            final View title = getChildAt(0), value = getValueTextView();
            if (title == null || value == null) return;
            final int th = title.getMeasuredHeight(), vh = value.getMeasuredHeight(), gap = dp(3);
            final float oneLineTop = (dp(50) - th) / 2f;
            final float twoLineTop = (dp(60) - (th + gap + vh)) / 2f;
            title.setTranslationY(AndroidUtilities.lerp(oneLineTop, twoLineTop, progress) - title.getTop());
            value.setTranslationY(twoLineTop + th + gap + (1f - progress) * dp(5) - value.getTop());
            value.setAlpha(progress);
        }
    }

    /** Small right-pointing arrow (BackDrawable geometry mirrored), sized from the text, coloured with the text. */
    private static class ArrowRightSpan extends ReplacementSpan {
        private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final android.graphics.Rect xBounds = new android.graphics.Rect();
        private float cachedSize = -1, w, stroke, gap, xHeight;

        ArrowRightSpan() {
            arrowPaint.setStyle(Paint.Style.STROKE);
            arrowPaint.setStrokeCap(Paint.Cap.ROUND);
            arrowPaint.setStrokeJoin(Paint.Join.ROUND);
        }

        private void measure(Paint paint) {
            final float size = paint.getTextSize();
            if (size == cachedSize) return;
            cachedSize = size;
            w = size * 0.62f;              // shaft length, ~8dp at 13sp
            stroke = size * 0.1f;          // BackDrawable: 2dp on a ~15dp arrow
            gap = size * 0.3f;
            paint.getTextBounds("x", 0, 1, xBounds);
            xHeight = xBounds.height();
            // BackDrawable proportions: head reaches 0.475 of the length back and 0.46 up/down
            final float hx = w * 0.475f, hy = w * 0.46f;
            path.rewind();
            path.moveTo(0, 0);
            path.lineTo(w, 0);
            path.moveTo(w - hx, -hy);
            path.lineTo(w, 0);
            path.lineTo(w - hx, hy);
            arrowPaint.setStrokeWidth(stroke);
        }

        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, @Nullable Paint.FontMetricsInt fm) {
            measure(paint);
            return (int) Math.ceil(stroke + w + gap);
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, @NonNull Paint paint) {
            measure(paint);
            arrowPaint.setColor(paint.getColor());
            canvas.save();
            canvas.translate(x + stroke / 2f, y - xHeight / 2f);
            canvas.drawPath(path, arrowPaint);
            canvas.restore();
        }
    }

    private void updateAlways() {
        if (!hasAlways()) return;
        AiAlways.Setting stored = AiAlways.get(currentAccount, dialogId);
        final AiAlways.Setting cur = currentAlways();
        if (stored != null && cur != null && (!AiAlways.same(stored, cur) || !TextUtils.equals(stored.label, cur.label))) {
            // while on, the setting follows what the user picks in the sheet
            AiAlways.set(currentAccount, dialogId, cur);
            stored = cur;
            if (onAlwaysChanged != null) onAlwaysChanged.run();
        }
        final boolean on = stored != null;
        final AiAlways.Setting shown = on ? stored : cur;
        // text first (keeps the switch where it is), then the switch animates to the new state
        if (!alwaysCell.inited) {
            alwaysCell.inited = true;
            alwaysCell.setTextAndValueAndCheck(ALWAYS_TITLE, "", false, false, false);
        }
        CharSequence sub = null;
        if (shown != null) {
            if (alwaysArrowSpan == null) alwaysArrowSpan = new ArrowRightSpan();
            final SpannableStringBuilder ssb = new SpannableStringBuilder("→");
            ssb.setSpan(alwaysArrowSpan, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ssb.append(shown.label);
            sub = ssb;
        }
        // no subtitle -> single-line 50dp cell; subtitle -> 60dp two-line, animated
        alwaysCell.setSubtitle(sub, alwaysCell.isLaidOut() && alwaysCell.isAttachedToWindow());
        alwaysCell.setChecked(on);
    }

    /** On open: a chat that already rewrites shows its stored mode / language. */
    private TLGen_AiComposeTone findTone(TLGen_InputAiComposeTone in) {
        return AiAlways.findTone(currentAccount, in);
    }

    private void restoreAlways() {
        if (alwaysRestored || !hasAlways()) return;
        alwaysRestored = true;
        final AiAlways.Setting stored = AiAlways.get(currentAccount, dialogId);
        if (stored == null) return;
        if (stored.tab == TAB_STYLE) {
            // the chat's style (server, possibly set on another device): its chip, if that tone is loaded
            final TLGen_AiComposeTone tone = findTone(stored.tone);
            if (tone != null && styleTabs != null) {
                emojify = stored.emojify;
                tabs.selectTab(TAB_STYLE, false);
                styleTabs.selectTone(tone, false);
            }
        } else if (stored.tab == TAB_TRANSLATE && stored.lang != null) {
            emojify = stored.emojify;
            to_lang = stored.lang;
            translateToneObj = findTone(stored.tone);
            translateToneTitle = translateToneObj != null && !TextUtils.isEmpty(translateToneObj.title) ? translateToneObj.title : null;
            tabs.selectTab(TAB_TRANSLATE, false);
        } else if (stored.tab == TAB_FIX) {
            tabs.selectTab(TAB_FIX, false);
        }
    }

    @Override
    public void show() {
        super.show();
        if (actionBar != null) {
            actionBar.setTitle(getTitle());
        }
        updateSendButtonIcon();
        restoreAlways(); // [AI-ALWAYS]
        adapter.update(false);
        request();

        updateButton();
    }

    private void onToLangMenu(View btn) {
        final ItemOptions o = ItemOptions.makeOptions(container, resourcesProvider, btn);
        o.setMaxHeight(dp(450));
        o.setDrawScrim(false);
        o.setOnTopOfScrim();
        o.setDimAlpha(0x33); // [AI-ALWAYS] black 20 % under the popup, Day and Night; fades with the popup, tap closes
        o.setBlur(false, true); // [SHEET-POPUP-BLUR] a real blur of the sheet under the two menu islands (the dim stays)

        final ScrollView scrollView = new ScrollView(getContext());
        scrollView.setVerticalScrollBarEnabled(false);
        final LinearLayout list = new LinearLayout(getContext());
        list.setOrientation(LinearLayout.VERTICAL);

        scrollView.addView(list);
        // [AI-ALWAYS] two separate islands (iOS): languages | gap | narrow vertical style column; each has its own
        // rounded popup background + shadow (ItemOptions.addSpaceGap(false)) and scrolls on its own; same height
        // + a search row on top of the languages (iOS): both islands one row taller
        final int colH = Math.min(dp(468), AndroidUtilities.displaySize.y / 2 + dp(48));
        o.needsFocus(); // the search field may take the keyboard (only when tapped)
        final int textColor = Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, resourcesProvider);
        final int iconColor = Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, resourcesProvider);
        final LinearLayout langColumn = new LinearLayout(getContext());
        langColumn.setOrientation(LinearLayout.VERTICAL);
        final FrameLayout searchRow = new FrameLayout(getContext());
        final ImageView searchIcon = new ImageView(getContext());
        searchIcon.setScaleType(ImageView.ScaleType.FIT_CENTER); // 18dp glyph in the placeholder colour (like the app's search fields)
        searchIcon.setImageResource(R.drawable.msg_search);
        searchIcon.setColorFilter(new PorterDuffColorFilter(Theme.multAlpha(textColor, .45f), PorterDuff.Mode.SRC_IN));
        searchRow.addView(searchIcon, LayoutHelper.createFrame(18, 18, Gravity.LEFT | Gravity.CENTER_VERTICAL, 16, 0, 0, 0));
        final EditTextBoldCursor searchField = new EditTextBoldCursor(getContext());
        searchField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        searchField.setTextColor(textColor);
        searchField.setHintText(getString(R.string.Search));
        searchField.setHintColor(Theme.multAlpha(textColor, .45f));
        searchField.setCursorColor(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider));
        searchField.setCursorSize(dp(18));
        searchField.setCursorWidth(1.5f);
        searchField.setBackground(null);
        searchField.setPadding(0, 0, 0, 0);
        searchField.setSingleLine(true);
        searchField.setMaxLines(1);
        searchField.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        searchField.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        searchField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                AndroidUtilities.hideKeyboard(searchField);
                return true;
            }
            return false;
        });
        searchRow.addView(searchField, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 42, 0, 40, 0));
        final ImageView clearButton = new ImageView(getContext());
        clearButton.setScaleType(ImageView.ScaleType.CENTER);
        clearButton.setImageResource(R.drawable.ic_close_white);
        clearButton.setColorFilter(new PorterDuffColorFilter(Theme.multAlpha(iconColor, .75f), PorterDuff.Mode.SRC_IN));
        clearButton.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(textColor, .12f), Theme.RIPPLE_MASK_CIRCLE_20DP));
        clearButton.setContentDescription(getString(R.string.ClearButton));
        clearButton.setVisibility(View.GONE);
        clearButton.setOnClickListener(v -> searchField.setText(""));
        searchRow.addView(clearButton, LayoutHelper.createFrame(36, 36, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 4, 0));
        langColumn.addView(searchRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
        final View searchDivider = new View(getContext());
        searchDivider.setBackgroundColor(Theme.multAlpha(textColor, .10f));
        langColumn.addView(searchDivider, new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, Math.max(1, dp(.66f))));
        langColumn.addView(scrollView, new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, 0, 1f));
        final TextView emptyView = new TextView(getContext());
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        emptyView.setTextColor(Theme.multAlpha(textColor, .5f));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setText(getString(R.string.NoResult));
        emptyView.setVisibility(View.GONE);
        list.addView(emptyView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 96));
        o.addView(langColumn, new LinearLayout.LayoutParams(dp(196), colH));
        o.setOnDismiss(() -> AndroidUtilities.hideKeyboard(searchField));
        o.addSpaceGap(false);
        final Tabs toneTabs = new Tabs(getContext(), currentAccount, LinearLayout.VERTICAL, true, resourcesProvider);
        toneTabs.setPadding(dp(6), dp(6), dp(6), dp(6));
        toneTabs.setRoundRadius(12);
        toneTabs.addTab("\u274C", getString(R.string.AIEditorToneNeutral), null, idx -> { // ❌ emoji, like the style emoji
            if (translateToneObj == null) return;
            toneTabs.selectTab(0);
            setTranslateTone(null);
        });
        for (TLGen_AiComposeTone tone : tonesController.tones) {
            toneTabs.addTab(tone, picked -> {
                if (translateToneObj == picked) return;
                toneTabs.selectTone(picked);
                setTranslateTone(picked);
            });
        }
        if (translateToneObj != null) toneTabs.selectTone(translateToneObj, false);
        else toneTabs.selectTab(0, false);
        o.addView(toneTabs, new LinearLayout.LayoutParams(dp(84), colH));
        // both islands wrap their content (addSpaceGap gives MATCH_PARENT widths); visible gap between the cards = 8dp
        final ActionBarPopupWindow.ActionBarPopupWindowLayout langIsland = popupLayoutOf(langColumn);
        final ActionBarPopupWindow.ActionBarPopupWindowLayout toneIsland = popupLayoutOf(toneTabs);
        if (langIsland != null && toneIsland != null) {
            langIsland.setLayoutParams(new LinearLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
            lp.leftMargin = dp(8) - langIsland.getPadding().right - toneIsland.getPadding().left;
            toneIsland.setLayoutParams(lp);
        }

        final ArrayList<TranslateController.Language> suggestedLanguages = TranslateController.getSuggestedLanguages(null);
        final ArrayList<TranslateController.Language> allLanguages = TranslateController.getLanguages();

        final int topRows = list.getChildCount(); // the empty view
        if (!TextUtils.isEmpty(to_lang)) {
            addChecked(o, list, true, TranslateAlert2.capitalFirst(TranslateAlert2.languageName(to_lang)), null);
        }
        for (final TranslateController.Language lng : suggestedLanguages) {
            if (!TextUtils.equals(lng.code, to_lang)) {
                addChecked(o, list, false, lng.displayName, () -> {
                    cancelRequest();
                    to_lang = lng.code; // [AI-ALWAYS] local to the sheet / per-chat setting, not the app-wide translate language
                    request();
                });
            }
        }

        ActionBarPopupWindow.GapView gap = new ActionBarPopupWindow.GapView(getContext(), resourcesProvider);
        gap.setTag(R.id.fit_width_tag, 1);
        list.addView(gap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));

        final int allStart = list.getChildCount();
        for (final TranslateController.Language lng : allLanguages) {
            addChecked(o, list, TextUtils.equals(lng.code, to_lang), lng.displayName, () -> {
                cancelRequest();
                to_lang = lng.code;
                request();
            });
        }
        // [AI-ALWAYS] search: by localized + native name (Language.q); while searching only the full list (no duplicates
        // from the suggested block), "No results" when nothing matches
        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable e) {
                final String q = e.toString().trim().toLowerCase();
                final boolean searching = !q.isEmpty();
                clearButton.setVisibility(e.length() > 0 ? View.VISIBLE : View.GONE);
                for (int i = topRows; i < allStart; ++i) list.getChildAt(i).setVisibility(searching ? View.GONE : View.VISIBLE);
                int shown = 0;
                for (int i = 0; i < allLanguages.size() && allStart + i < list.getChildCount(); ++i) {
                    final TranslateController.Language lng = allLanguages.get(i);
                    final String hay = lng.q != null ? lng.q : (lng.displayName + " " + lng.ownDisplayName).toLowerCase();
                    final boolean match = !searching || hay.contains(q) || lng.code != null && lng.code.toLowerCase().startsWith(q);
                    list.getChildAt(allStart + i).setVisibility(match ? View.VISIBLE : View.GONE);
                    if (match) shown++;
                }
                emptyView.setVisibility(searching && shown == 0 ? View.VISIBLE : View.GONE);
                scrollView.scrollTo(0, 0);
            }
        });

//        o.addSpaceGap(false);
//
//        final Tabs tabs = new Tabs(getContext(), currentAccount, LinearLayout.VERTICAL, false, resourcesProvider);
//        tabs.setPadding(dp(8), dp(8), dp(8), dp(8));
//        tabs.setRoundRadius(12);
//        final Utilities.Callback<Integer> selectStyle = tab -> {
//            if (styleHint != null) {
//                styleHint.hide();
//            }
//            translateTone = tab == 0 ? null : tones[tab - 1];
//            translateToneTitle = tab == 0 ? null : toneTitles[tab - 1];
//            request();
//            o.dismiss();
//        };
//        tabs.addTab("🏳", getString(R.string.AIEditorToneNeutral), null, selectStyle);
//        for (int i = 0; i < tones.length; ++i) {
//            tabs.addTab(null, toneTitles[i], toneDocumentId[i], selectStyle);
//        }
//        tabs.selectTab(translateTone == null ? 0 : 1 + indexOf(tones, translateTone), false);
//        o.addView(tabs, LayoutHelper.createLinear(72, LayoutHelper.MATCH_PARENT));

//        LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, height, !vertical ? -8 : 0, vertical ? -8 : 0, 0, 0)
//        if (tabs.getParent() instanceof LinearLayout && ((LinearLayout) tabs.getParent()).getParent() instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
//            final ActionBarPopupWindow.ActionBarPopupWindowLayout layout = (ActionBarPopupWindow.ActionBarPopupWindowLayout) ((LinearLayout) tabs.getParent()).getParent();
//            layout.setLayoutParams();
//        }

        o.show();
    }

    /** [AI-ALWAYS] the popup card (island) a view was added to */
    private static ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayoutOf(View v) {
        android.view.ViewParent p = v.getParent();
        while (p != null && !(p instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout)) p = p.getParent();
        return (ActionBarPopupWindow.ActionBarPopupWindowLayout) p;
    }

    /** [AI-ALWAYS] translate + style: the header reads "Russian (Viking)", Always follows ("→ Viking Russian"). */
    private void setTranslateTone(TLGen_AiComposeTone tone) {
        translateToneObj = tone;
        translateToneTitle = tone != null && !TextUtils.isEmpty(tone.title) ? tone.title : null;
        cancelRequest();
        request();
        adapter.update(true);
    }

    private int indexOf(String[] strings, String string) {
        for (int i = 0; i < strings.length; ++i) {
            if (TextUtils.equals(strings[i], string))
                return i;
        }
        return -1;
    }

    private void addChecked(final ItemOptions o, LinearLayout list, boolean checked, CharSequence text, Runnable onClick) {
        final int textColorKey = Theme.key_actionBarDefaultSubmenuItem;
        final int iconColorKey = Theme.key_actionBarDefaultSubmenuItemIcon;

        ActionBarMenuSubItem subItem = new ActionBarMenuSubItem(getContext(), true, false, false, resourcesProvider);
        subItem.setPadding(dp(18), 0, dp(18), 0);
        subItem.setText(text);
        subItem.setChecked(checked);

        subItem.setColors(Theme.getColor(textColorKey, resourcesProvider), Theme.getColor(iconColorKey, resourcesProvider));
        subItem.setSelectorColor(Theme.multAlpha(Theme.getColor(textColorKey, resourcesProvider), .12f));

        subItem.setOnClickListener(view -> {
            o.dismiss();
            if (!checked && onClick != null) {
                onClick.run();
            }
        });
        list.addView(subItem, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private int estimateLinesCount() {
        final int tab = tabs.getSelectedTab();
        CharSequence text = this.text;
        if (tab == TAB_TRANSLATE && translatedText != null) text = translatedText;
        if (tab == TAB_STYLE && styledText != null) text = styledText;
        if (tab == TAB_FIX && fixedText != null) text = fixedText;

        final TextPaint textPaint = new TextPaint();
        textPaint.setTextSize(dp(16));
        final Layout layout = new StaticLayout(text, textPaint, AndroidUtilities.displaySize.x - dp(20 + 20 + 12 + 12) - backgroundPaddingLeft - backgroundPaddingLeft, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, true);
        return MathUtils.clamp(layout.getLineCount(), 1, 10);
    }

    /** [AI-ALWAYS] The compose request for a tab (everything but the text) — shared by the sheet and "Always use". */
    private TLMethod_messages_composeMessageWithAI buildRequest(int tab) {
        final TLMethod_messages_composeMessageWithAI req = new TLMethod_messages_composeMessageWithAI();
        if (tab == TAB_TRANSLATE) {
            req.translate_to_lang = normalizeLanguage(to_lang);
            req.tone = translateToneObj != null ? TLInputAiComposeToneHelper.of(translateToneObj) : TLInputAiComposeToneHelper.ofDefault(translateTone);
            req.emojify = emojify;
        } else if (tab == TAB_STYLE) {
            final TLGen_AiComposeTone tone = styleTabs.getSelectedTone();
            if (tone instanceof PromptTone) {
                final TLGen_InputAiComposeTone_inputAiComposeToneSingleUse input = new TLGen_InputAiComposeTone_inputAiComposeToneSingleUse();
                input.custom_prompt = TextUtils.isEmpty(promptText) ? "" : promptText;
                req.tone = input;
            } else if (tone instanceof TLGen_AiComposeTone_aiComposeTone) {
                final TLGen_InputAiComposeTone_inputAiComposeToneID input = new TLGen_InputAiComposeTone_inputAiComposeToneID();
                input.id = ((TLGen_AiComposeTone_aiComposeTone) tone).id;
                input.access_hash = ((TLGen_AiComposeTone_aiComposeTone) tone).access_hash;
                req.tone = input;
            } else if (tone instanceof TLGen_AiComposeTone_aiComposeToneDefault) {
                final TLGen_InputAiComposeTone_inputAiComposeToneDefault input = new TLGen_InputAiComposeTone_inputAiComposeToneDefault();
                input.tone = ((TLGen_AiComposeTone_aiComposeToneDefault) tone).tone;
                req.tone = input;
            }
            req.emojify = emojify;
        } else if (tab == TAB_FIX) {
            req.proofread = true;
        }
        return req;
    }

    private int requestId = -1;

    private boolean loading;
    private TLMethod_messages_composeMessageWithAI[] lastRequest = new TLMethod_messages_composeMessageWithAI[3];
    private TLMethod_messages_composeRichMessageWithAI[] lastRequestRich = new TLMethod_messages_composeRichMessageWithAI[3];
    private void request() {
        updateAlways(); // [AI-ALWAYS] the subtitle follows the current mode / style / language
        if (isRich()) {
            requestRich();
            return;
        }
        final TLRPC.TL_textWithEntities fromText = new TLRPC.TL_textWithEntities();
        final CharSequence[] message = new CharSequence[] { text };
        fromText.entities = MediaDataController.getInstance(currentAccount).getEntities(message, true);
        fromText.text = message[0] == null ? "" : message[0].toString();

        final int tab = tabs.getSelectedTab();

        final TLMethod_messages_composeMessageWithAI req = buildRequest(tab);
        req.text = fromText;

        final TLMethod_messages_composeMessageWithAI lastRequest = this.lastRequest[tab];
        if (lastRequest != null && (
            lastRequest.proofread == req.proofread &&
            lastRequest.emojify == req.emojify &&
            TLInputAiComposeToneHelper.equals(lastRequest.tone, req.tone) &&
            TextUtils.equals(lastRequest.translate_to_lang, req.translate_to_lang)
        )) {
            return;
        } else if (!req.emojify && !req.proofread && req.tone == null && req.translate_to_lang == null) {
            return;
        }

        loading = true;
        errored = false;
        updateButton();

        final SimpleTextView actionBarTitleTextView = actionBar.getTitleTextView();
        actionBarTitleTextView.setRightDrawable(titleLoadingDrawable);
        titleLoadingDrawable.start();

        int linesCount = estimateLinesCount();
        final SpannableStringBuilder loadingText = new SpannableStringBuilder();
        for (int i = 0; i < linesCount; ++i) {
            if (i > 0) loadingText.append("\n");
            int w = dp((int) (Math.random() * 50));
            int from = loadingText.length();
            loadingText.append(getString(R.string.Loading));
            loadingText.setSpan(new LoadingSpan(null, w, 0).setHeight(dp(6)).setAlpha(0.5f).setFullWidth(true), from, loadingText.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (tab == TAB_TRANSLATE) {
            translatedTextLoading = true;
            translatedText = loadingText;
        } else if (tab == TAB_STYLE) {
            styledTextLoading = true;
            styledText = loadingText;
        } else if (tab == TAB_FIX) {
            fixedTextLoading = true;
            fixedText = loadingText;
        }

        requestId = ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            requestId = -1;

            loading = false;
            if (err != null && ("SUMMARY_FLOOD_PREMIUM".equalsIgnoreCase(err.text) || "AICOMPOSE_FLOOD_PREMIUM".equalsIgnoreCase(err.text))) {
                BulletinFactory.of(bulletinContainer, resourcesProvider)
                    .createSimpleBulletin(R.raw.star_premium_2, getString(R.string.AIEditorLimitTitle), AndroidUtilities.replaceTags(getString(R.string.AIEditorLimitText)))
                    .show();
                showLimit = true;
                updateButton();
                return;
            } else if (err != null) {
                BulletinFactory.of(bulletinContainer, resourcesProvider).showForError(err);

                actionBarTitleTextView.setRightDrawable(null);
                errored = true;
                showLimit = false;
                updateButton();
                return;
            }
            if (res == null) {
                actionBarTitleTextView.setRightDrawable(null);

                errored = true;
                showLimit = false;
                updateButton();
                return;
            }

            actionBarTitleTextView.setRightDrawable(null);
            showLimit = false;
            updateButton();
            this.lastRequest[tab] = req;
            if (tab == TAB_TRANSLATE) {
                translatedTextLoading = false;
                translatedText = MessageObject.formatTextWithEntities(res.result_text);
            } else if (tab == TAB_STYLE) {
                styledTextLoading = false;
                styledText = MessageObject.formatTextWithEntities(res.result_text);
            } else if (tab == TAB_FIX) {
                fixedTextLoading = false;
                if (res.diff_text != null) {
                    fixedText = MessageObject.formatTextWithEntities(res.diff_text);
                    fixedTextToCopy = MessageObject.formatTextWithEntities(res.result_text);
                } else {
                    final CharSequence result = MessageObject.formatTextWithEntities(res.result_text);
                    fixedText = fixedTextToCopy = result;
                }
            }

            adapter.update(true);
        });

        adapter.update(true);
    }
    private void requestRich() {
        final int tab = tabs.getSelectedTab();

        final TLMethod_messages_composeRichMessageWithAI req = new TLMethod_messages_composeRichMessageWithAI();
        req.text = toInput(textRich);
        if (tab == TAB_TRANSLATE) {
            req.translate_to_lang = normalizeLanguage(to_lang);
            req.tone = translateToneObj != null ? TLInputAiComposeToneHelper.of(translateToneObj) : TLInputAiComposeToneHelper.ofDefault(translateTone);
            req.emojify = emojify;
        } else if (tab == TAB_STYLE) {
            final TLGen_AiComposeTone tone = styleTabs.getSelectedTone();
            if (tone instanceof PromptTone) {
                final TLGen_InputAiComposeTone_inputAiComposeToneSingleUse input = new TLGen_InputAiComposeTone_inputAiComposeToneSingleUse();
                input.custom_prompt = TextUtils.isEmpty(promptText) ? "" : promptText;
                req.tone = input;
            } else if (tone instanceof TLGen_AiComposeTone_aiComposeTone) {
                final TLGen_InputAiComposeTone_inputAiComposeToneID input = new TLGen_InputAiComposeTone_inputAiComposeToneID();
                input.id = ((TLGen_AiComposeTone_aiComposeTone) tone).id;
                input.access_hash = ((TLGen_AiComposeTone_aiComposeTone) tone).access_hash;
                req.tone = input;
            } else if (tone instanceof TLGen_AiComposeTone_aiComposeToneDefault) {
                final TLGen_InputAiComposeTone_inputAiComposeToneDefault input = new TLGen_InputAiComposeTone_inputAiComposeToneDefault();
                input.tone = ((TLGen_AiComposeTone_aiComposeToneDefault) tone).tone;
                req.tone = input;
            }
            req.emojify = emojify;
        } else if (tab == TAB_FIX) {
            req.proofread = true;
        }

        final TLMethod_messages_composeRichMessageWithAI lastRequest = this.lastRequestRich[tab];
        if (lastRequest != null && (
            lastRequest.proofread == req.proofread &&
            lastRequest.emojify == req.emojify &&
            TLInputAiComposeToneHelper.equals(lastRequest.tone, req.tone) &&
            TextUtils.equals(lastRequest.translate_to_lang, req.translate_to_lang)
        )) {
            return;
        } else if (!req.emojify && !req.proofread && req.tone == null && req.translate_to_lang == null) {
            return;
        }

        loading = true;
        errored = false;
        updateButton();

        final SimpleTextView actionBarTitleTextView = actionBar.getTitleTextView();
        actionBarTitleTextView.setRightDrawable(titleLoadingDrawable);
        titleLoadingDrawable.start();

        if (tab == TAB_TRANSLATE) {
            translatedTextLoading = true;
        } else if (tab == TAB_STYLE) {
            styledTextLoading = true;
        } else if (tab == TAB_FIX) {
            fixedTextLoading = true;
        }

        requestId = ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            requestId = -1;

            loading = false;
            if (err != null && ("SUMMARY_FLOOD_PREMIUM".equalsIgnoreCase(err.text) || "AICOMPOSE_FLOOD_PREMIUM".equalsIgnoreCase(err.text))) {
                BulletinFactory.of(bulletinContainer, resourcesProvider)
                    .createSimpleBulletin(R.raw.star_premium_2, getString(R.string.AIEditorLimitTitle), AndroidUtilities.replaceTags(getString(R.string.AIEditorLimitText)))
                    .show();
                showLimit = true;
                updateButton();
                return;
            } else if (err != null) {
                BulletinFactory.of(bulletinContainer, resourcesProvider).showForError(err);

                actionBarTitleTextView.setRightDrawable(null);
                errored = true;
                showLimit = false;
                updateButton();
                return;
            }
            if (res == null) {
                actionBarTitleTextView.setRightDrawable(null);

                errored = true;
                showLimit = false;
                updateButton();
                return;
            }

            actionBarTitleTextView.setRightDrawable(null);
            showLimit = false;
            updateButton();
            this.lastRequestRich[tab] = req;
            if (tab == TAB_TRANSLATE) {
                translatedTextLoading = false;
                translatedTextRich = res.result;
            } else if (tab == TAB_STYLE) {
                styledTextLoading = false;
                styledTextRich = res.result;
            } else if (tab == TAB_FIX) {
                fixedTextLoading = false;
                fixedTextRich = res.result;
            }

            adapter.update(true);
        });

        adapter.update(true);
    }

    private void cancelRequest() {
        if (requestId >= 0) {
            ConnectionsManager.getInstance(currentAccount).cancelRequest(requestId, true);
            requestId = -1;
        }
        loading = false;
        final SimpleTextView actionBarTitleTextView = actionBar.getTitleTextView();
        if (actionBarTitleTextView != null) {
            actionBarTitleTextView.setRightDrawable(null);
        }
    }

    public static final class Tabs extends FrameLayout {

        private final int currentAccount;
        private final Theme.ResourcesProvider resourcesProvider;

        private final LinearLayout layout;
        private final FrameLayout scrollView;
        private int roundRadiusDp;
        private boolean divider;

        private int selectedTab;
        private AnimatedFloat animatedSelectedTab;
        private int lastSelectedTab = -1; // [AI-ALWAYS] where the selector fades out after a deselect
        private AnimatedFloat animatedSelectorAlpha;

        private Utilities.CallbackReturn<Tab, Boolean> onLongClick;
        public Tabs setOnItemLongClick(Utilities.CallbackReturn<Tab, Boolean> onLongClick) {
            this.onLongClick = onLongClick;
            return this;
        }

        public Tabs(Context context, int currentAccount, boolean withScroll, Theme.ResourcesProvider resourcesProvider) {
            this(context, currentAccount, LinearLayout.HORIZONTAL, withScroll, resourcesProvider);
        }
        public Tabs(Context context, int currentAccount, int orientation, boolean withScroll, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            this.currentAccount = currentAccount;
            this.resourcesProvider = resourcesProvider;

            layout = new LinearLayout(context) {
                private final RectF floorRect = new RectF();
                private final RectF ceilRect  = new RectF();
                private final RectF rect = new RectF();
                private final Paint selectorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override
                protected void dispatchDraw(@NonNull Canvas canvas) {
                    // [AI-ALWAYS] deselect (-1) fades the selector out in place instead of sliding it off to the left
                    final float alpha = animatedSelectorAlpha == null ? 1.0f : animatedSelectorAlpha.set(selectedTab >= 0 ? 1.0f : 0.0f);
                    final float selected = animatedSelectedTab == null ? 0.0f : animatedSelectedTab.set(selectedTab >= 0 ? selectedTab : lastSelectedTab);

                    final int floor = (int) Math.floor(selected);
                    final int ceil = (int) Math.ceil(selected);
                    final float t = selected - floor;

                    if (floor >= 0 && floor < getChildCount()) {
                        final View child = getChildAt(floor);
                        floorRect.set(child.getLeft(), child.getTop(), child.getRight(), child.getBottom());
                    }
                    if (ceil >= 0 && ceil < getChildCount()) {
                        final View child = getChildAt(ceil);
                        ceilRect.set(child.getLeft(), child.getTop(), child.getRight(), child.getBottom());
                    }
                    lerp(floorRect, ceilRect, t, rect);
                    selectorPaint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider), .10f * alpha));
                    if (alpha > 0) canvas.drawRoundRect(rect, dp(roundRadiusDp), dp(roundRadiusDp), selectorPaint);

                    for (int i = 0; i < getChildCount(); ++i) {
                        final View child = getChildAt(i);
                        if (child instanceof Tab) {
                            final float childSelected = Math.max(0, 1.0f - Math.abs(i - selected)) * alpha;
                            ((Tab) child).updateSelected(childSelected, false);
                        }
                    }

                    super.dispatchDraw(canvas);
                }

                @Override
                protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                    final boolean horiz = getOrientation() == LinearLayout.HORIZONTAL;
                    final int availableWidth = horiz ? MeasureSpec.getSize(widthMeasureSpec) : MeasureSpec.getSize(heightMeasureSpec);
                    int totalNaturalWidth = 0;
                    int maximumChildWidth = 0;
                    for (int i = 0; i < getChildCount(); i++) {
                        final View child = getChildAt(i);
                        child.setPadding(dp(10), 0, dp(10), 0); // [AI-ALWAYS] tab cells: >= 10dp air each side of the label
                        child.measure(
                             horiz ? MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED) : widthMeasureSpec,
                            !horiz ? MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED) : heightMeasureSpec
                        );
                        final int size = horiz ? child.getMeasuredWidth() : child.getMeasuredHeight();
                        maximumChildWidth = Math.max(maximumChildWidth, size);
                        totalNaturalWidth += size;
                    }
                    final boolean useWeight = totalNaturalWidth <= availableWidth && maximumChildWidth < (float) availableWidth / getChildCount();
                    for (int i = 0; i < getChildCount(); i++) {
                        final View child = getChildAt(i);
                        final LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
                        child.setPadding(dp(10), 0, dp(10), 0); // [AI-ALWAYS] tab cells: >= 10dp air each side of the label
                        if (useWeight) {
                            if (horiz) lp.width = 0; else lp.height = 0;
                            lp.weight = 1f;
                        } else {
                            if (horiz) {
                                lp.width = LinearLayout.LayoutParams.WRAP_CONTENT;
                            } else {
                                lp.height = LinearLayout.LayoutParams.WRAP_CONTENT;
                            }
                            lp.weight = 0f;
                        }
                    }
                    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                }
            };
            layout.setOrientation(orientation);
            animatedSelectedTab = new AnimatedFloat(layout, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
            animatedSelectorAlpha = new AnimatedFloat(layout, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);

            if (withScroll) {
                if (orientation == LinearLayout.HORIZONTAL) {
                    scrollView = new HorizontalScrollView(context);
                    ((HorizontalScrollView) scrollView).setFillViewport(true);
                } else {
                    scrollView = new ScrollView(context);
                    ((ScrollView) scrollView).setFillViewport(true);
                }
                scrollView.addView(layout);
                addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
            } else {
                scrollView = null;
                addView(layout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
            }
        }

        @Override
        public void setPadding(int left, int top, int right, int bottom) {
            layout.setPadding(left, top, right, bottom);
        }

        public void setDivider(boolean divider) {
            this.divider = divider;
        }

        public void setRoundRadius(int roundRadiusDp) {
            this.roundRadiusDp = roundRadiusDp;
        }

        public void clearTabs() {
            layout.removeAllViews();
        }

        public Tab addTab(int iconResId, CharSequence text, Utilities.Callback<Integer> onClick) {
            final int index = layout.getChildCount();
            final Tab tab = new Tab(getContext(), currentAccount, resourcesProvider);
            tab.setRoundRadius(roundRadiusDp);
            tab.set(iconResId, text);
            tab.setOnClickListener(v -> onClick.run(index));
//            if (scrollView != null) {
//                tab.layout.setPadding(dp(8), 0, dp(8), 0);
//            }
            // [AI-ALWAYS] orientation-aware (a vertical column gave this tab 0 width -> invisible "Neutral")
            layout.addView(tab, LayoutHelper.createLinear(
                layout.getOrientation() == LinearLayout.HORIZONTAL ? 0 : LayoutHelper.MATCH_PARENT,
                layout.getOrientation() == LinearLayout.VERTICAL   ? 0 : LayoutHelper.MATCH_PARENT,
                1,
                Gravity.FILL
            ));
            return tab;
        }

        public Tab addTab(String emoji, CharSequence text, Long documentId, Utilities.Callback<Integer> onClick) {
            final int index = layout.getChildCount();
            final Tab tab = new Tab(getContext(), currentAccount, resourcesProvider);
            tab.setRoundRadius(roundRadiusDp);
            tab.set(emoji, text, documentId);
            tab.setOnClickListener(v -> onClick.run(index));
//            if (scrollView != null) {
//                tab.layout.setPadding(dp(8), 0, dp(8), 0);
//            }
            layout.addView(tab, LayoutHelper.createLinear(
                layout.getOrientation() == LinearLayout.HORIZONTAL ? 0 : LayoutHelper.MATCH_PARENT,
                layout.getOrientation() == LinearLayout.VERTICAL   ? 0 : LayoutHelper.MATCH_PARENT,
                1,
                Gravity.FILL
            ));
            return tab;
        }

        public Tab addTab(TLGen_AiComposeTone tone, Utilities.Callback<TLGen_AiComposeTone> onClick) {
            final Tab tab = new Tab(getContext(), currentAccount, resourcesProvider);
            tab.tone = tone;
            tab.setRoundRadius(roundRadiusDp);
            if (tone == null) {
                tab.accent = false;
                tab.updateColors();
                tab.set(R.drawable.tone_create, getString(R.string.AIEditorStyleNewCreate));
            } else if (tone instanceof PromptTone) {
                tab.accent = false;
                tab.updateColors();
                tab.set(R.drawable.iv_prompt, getString(R.string.AIEditorStylePrompt));
            } else {
                tab.set(null, tone.title, tone.emoji_id);
            }
            tab.setOnClickListener(v -> onClick.run(tone));
            tab.setOnLongClickListener(v -> {
                if (onLongClick != null)
                    return onLongClick.run(tab);
                return false;
            });
            layout.addView(tab, LayoutHelper.createLinear(
                layout.getOrientation() == LinearLayout.HORIZONTAL ? 0 : LayoutHelper.MATCH_PARENT,
                layout.getOrientation() == LinearLayout.VERTICAL   ? 0 : LayoutHelper.MATCH_PARENT,
                1,
                Gravity.FILL
            ));
            return tab;
        }

        public int getSelectedTab() {
            return selectedTab;
        }

        public TLGen_AiComposeTone getSelectedTone() {
            if (selectedTab < 0 || selectedTab >= layout.getChildCount()) return null;
            final View child = layout.getChildAt(selectedTab);
            if (!(child instanceof Tab)) return null;
            return ((Tab) child).tone;
        }

        public void selectTone(TLGen_AiComposeTone tone) {
            selectTone(tone, true);
        }
        public void selectTone(TLGen_AiComposeTone tone, boolean animated) {
            for (int i = 0; i < layout.getChildCount(); ++i) {
                final View child = layout.getChildAt(i);
                if (child instanceof Tab) {
                    if (((Tab) child).tone != null && ((Tab) child).tone == tone) {
                        selectTab(i, animated);
                        return;
                    }
                }
            }
        }

        public void selectTab(int tab) {
            selectTab(tab, true);
        }
        public void selectTab(int tab, boolean animated) {
            if (selectedTab == tab) return;
            final int prevTab = selectedTab;
            selectedTab = tab;
            if (tab >= 0) {
                // [AI-ALWAYS] coming from "nothing selected": appear on the chip (fade) instead of sliding in from the old spot
                if (prevTab < 0 && animatedSelectorAlpha.get() < 0.01f) animatedSelectedTab.force(tab);
                lastSelectedTab = tab;
            }
            if (!animated) {
                animatedSelectedTab.force(selectedTab >= 0 ? selectedTab : lastSelectedTab);
                animatedSelectorAlpha.force(selectedTab >= 0 ? 1.0f : 0.0f);
            }
            if (tab >= 0 && tab < layout.getChildCount()) {
                final View child = layout.getChildAt(tab);
                if (child instanceof Tab) {
                    if (((Tab) child).imageView.getAnimatedEmojiDrawable() != null) {
                        final AnimatedEmojiDrawable animatedEmojiDrawable = ((Tab) child).imageView.getAnimatedEmojiDrawable();
                        if (animatedEmojiDrawable.getImageReceiver() != null) {
                            animatedEmojiDrawable.getImageReceiver().startAnimation();
                        }
                    } else {
                        ((Tab) child).imageView.getImageReceiver().startAnimation();
                    }
                }
            }
            layout.invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                heightMeasureSpec
            );
        }

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            super.dispatchDraw(canvas);
            if (divider) {
                Paint dividerPaint = Theme.getThemePaint(Theme.key_paint_divider, resourcesProvider);
                if (dividerPaint == null)
                    dividerPaint = Theme.dividerPaint;
                canvas.drawRect(dp(10), getHeight() - 1, getWidth() - dp(10), getHeight(), dividerPaint);
            }
        }

        public static final class Tab extends FrameLayout implements Theme.Colorable {

            public final LinearLayout layout;
            private final int currentAccount;
            private final Theme.ResourcesProvider resourcesProvider;
            private int roundRadiusDp;

            public boolean accent = true;
            public TLGen_AiComposeTone tone;
            private boolean isEmoji;
            private final BackupImageView imageView;
            private final TextView textView;

            public Tab(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
                super(context);
                this.currentAccount = currentAccount;
                this.resourcesProvider = resourcesProvider;

                layout = new LinearLayout(context);
                layout.setClipToPadding(false);
                layout.setOrientation(LinearLayout.VERTICAL);
                addView(layout, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 2, 0, 2));

                imageView = new BackupImageView(context);
                NotificationCenter.listenEmojiLoading(imageView);
                layout.addView(imageView, LayoutHelper.createLinear(24, 24, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 4, 0, 0));

                textView = new TextView(context);
                textView.setTypeface(AndroidUtilities.bold());
                textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                textView.setGravity(Gravity.CENTER);
                textView.setSingleLine();
                layout.addView(textView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 2, 0, 0));

                ScaleStateListAnimator.apply(this, .05f, 1.5f);

                updateSelected(0, true);
            }

            public Tab setRoundRadius(int roundRadiusDp) {
                this.roundRadiusDp = roundRadiusDp;
                updateColors();
                return this;
            }

            public void set(int iconResId, CharSequence text) {
                isEmoji = false;
                imageView.setImageResource(iconResId);
                textView.setText(text);
            }

            public void set(final String emoji, CharSequence text, Long documentId) {
                isEmoji = true;
                imageView.setColorFilter(null);
                imageView.setImageDrawable(Emoji.getEmojiDrawable(emoji));
                textView.setText(text);

                int accountForEmoji = currentAccount;
                if (ConnectionsManager.getInstance(accountForEmoji).isTestBackend()) {
                    for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; ++i) {
                        if (UserConfig.getInstance(i).isClientActivated() && !ConnectionsManager.getInstance(i).isTestBackend()) {
                            accountForEmoji = i;
                            break;
                        }
                    }
                }

                if (documentId != null) {
                    final AnimatedEmojiDrawable icon = new AnimatedEmojiDrawable(AnimatedEmojiDrawable.CACHE_TYPE_ALERT_EMOJI_STATUS, currentAccount, documentId);
                    imageView.setAnimatedEmojiDrawable(icon);
                } else if (!TextUtils.isEmpty(emoji)) {
                    final TLGen_InputStickerSet_inputStickerSetShortName inputStickerSetShortName = new TLGen_InputStickerSet_inputStickerSetShortName();
                    inputStickerSetShortName.short_name = "RestrictedEmoji";
                    MediaDataController.getInstance(accountForEmoji).getStickerSet(inputStickerSetShortName, null, false, set -> {
                        if (set == null || set.set == null) return;
                        final String emojiToSearch = emoji.replace("\uFE0F", "");
                        TLRPC.Document document = null;
                        for (int k = 0; k < set.packs.size(); ++k) {
                            if (!set.packs.get(k).documents.isEmpty() && TextUtils.equals(set.packs.get(k).emoticon.replace("\uFE0F", ""), emojiToSearch)) {
                                long documentId1 = set.packs.get(k).documents.get(0);
                                for (int j = 0; j < set.documents.size(); ++j) {
                                    if (set.documents.get(j).id == documentId1) {
                                        document = set.documents.get(j);
                                        break;
                                    }
                                }
                                break;
                            }
                        }

                        if (document != null) {
                            final int size = 24;
                            final Drawable thumb = Emoji.getEmojiDrawable(emoji);
                            final TLRPC.PhotoSize photoSize = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, size);
                            imageView.setImage(
                                ImageLocation.getForDocument(document),
                                size + "_" + size,
                                ImageLocation.getForDocument(photoSize, document),
                                size + "_" + size,
                                thumb,
                                null
                            );
                        }
                    });
                }
            }

            private float selected;
            public void updateSelected(float selected, boolean force) {
                if (!force && Math.abs(selected - this.selected) < 0.01f) return;
                this.selected = selected;
                final int imageColor = ColorUtils.blendARGB(
                    Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider),
                    Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider),
                    selected
                );
                final int textColor = ColorUtils.blendARGB(
                    Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider),
                    Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider),
                    selected
                );
                imageView.setColorFilter(!isEmoji ? new PorterDuffColorFilter(imageColor, PorterDuff.Mode.SRC_IN) : null);
                imageView.setEmojiColorFilter(new PorterDuffColorFilter(imageColor, PorterDuff.Mode.SRC_IN));
                imageView.invalidate();
                textView.setTextColor(textColor);
            }

            @Override
            public void updateColors() {
                updateSelected(selected, true);
                setBackground(Theme.createRadSelectorDrawable(
                    accent ?
                        Theme.multAlpha(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider), 0.10f) :
                        Theme.getColor(Theme.key_listSelector, resourcesProvider),
                    roundRadiusDp, roundRadiusDp
                ));
            }
            @Override
            public void addColorKeys(HashSet<Integer> colors) {
                colors.add(Theme.key_windowBackgroundWhiteBlackText);
                colors.add(Theme.key_featuredStickers_addButton);
                colors.add(Theme.key_listSelector);
            }
        }

    }

    private final class LimitSpan extends ReplacementSpan {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Text text;

        public LimitSpan(CharSequence text) {
            this.text = new Text(text, 13, AndroidUtilities.getTypeface("fonts/num.otf"));
            this.text.paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        }

        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, @Nullable Paint.FontMetricsInt fm) {
            return (int) (this.text.getCurrentWidth() + dp(6.66f));
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, @NonNull Paint paint) {
            final float cy = (top + bottom) / 2f;
            AndroidUtilities.rectTmp.set(x, cy - dp(7.66f), x + this.text.getCurrentWidth() + dp(6.66f), cy + dp(7.66f));

            canvas.saveLayerAlpha(AndroidUtilities.rectTmp, 0xFF, Canvas.ALL_SAVE_FLAG);

            this.paint.setColor(paint.getColor());
            canvas.drawRoundRect(AndroidUtilities.rectTmp, dp(5), dp(5), this.paint);

            this.text.draw(canvas, x + dp(3.33f), cy, 0xFFFFFFFF, 1.0f);

            canvas.restore();
        }
    }

    public static class CreateAiStyleAlert extends BottomSheetWithRecyclerListView {

        private final ImageView closeView;

        private final FrameLayout iconCell;
        private final FrameLayout iconButton;
        private final BackupImageView icon;
        private final EditTextCell titleCell;
        private final EditTextCell promptCell;

        private final FrameLayout checkboxCell;
        private final CheckBox2 checkbox;

        private final FrameLayout buttonContainer;
        private final FrameLayout bulletinContainer;
        private final ButtonWithCounterView button;

        private Long emoji_id;

        private SelectAnimatedEmojiDialog.SelectAnimatedEmojiDialogWindow selectAnimatedEmojiDialog;

        public CreateAiStyleAlert(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context, null, true, false, false, false, ActionBarType.SLIDING, resourcesProvider);

            closeView = new ImageView(context);
            closeView.setScaleType(ImageView.ScaleType.CENTER);
            closeView.setImageResource(R.drawable.ic_close_white);
            ThemeBind.colorFilter(closeView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider, PorterDuff.Mode.SRC_ATOP);
            ThemeBind.selectorBackground(closeView, Theme.createSelectorDrawable(Theme.multAlpha(getThemedColor(Theme.key_windowBackgroundWhiteBlackText), .10f)), null, ThemeBind.multAlpha(Theme.key_windowBackgroundWhiteBlackText, .10f), resourcesProvider);
            actionBar.addView(closeView, LayoutHelper.createFrame(54, 54, Gravity.BOTTOM | Gravity.RIGHT, 0, 0, 8, 0));
            ScaleStateListAnimator.apply(closeView, .1f, 1.5f);
            closeView.setOnClickListener(v -> this.dismiss());

            iconCell = new FrameLayout(context);
            iconButton = new FrameLayout(context);
            ThemeBind.fillBackground(iconButton, Theme.createCircleDrawable(dp(100), Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)), ThemeBind.of(Theme.key_windowBackgroundWhite), resourcesProvider);
            ScaleStateListAnimator.apply(iconButton);
            iconCell.addView(iconButton, LayoutHelper.createFrame(100, 100, Gravity.CENTER));
            icon = new BackupImageView(context);
            updateIcon();
            iconButton.addView(icon, LayoutHelper.createFrame(64, 64, Gravity.CENTER));
            iconButton.setOnClickListener(v -> {
                openIconDialog();
            });

            titleCell = new EditTextCell(context, getString(R.string.AIEditorStyleTitleHint), false, false, MessagesController.getInstance(currentAccount).config.aicomposeToneTitleLengthMax.get(), resourcesProvider);
            titleCell.editText.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override
                public void afterTextChanged(Editable s) {
                    updateButton();
                }
            });
            promptCell = new EditTextCell(context, getString(R.string.AIEditorStylePromptHint), true, false, MessagesController.getInstance(currentAccount).config.aicomposeTonePromptLengthMax.get(), resourcesProvider);
            promptCell.setShowLimitWhenNear(Math.max(100, MessagesController.getInstance(currentAccount).config.aicomposeTonePromptLengthMax.get() / 2));
            promptCell.editText.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override
                public void afterTextChanged(Editable s) {
                    updateButton();
                }
            });


            LinearLayout checkboxLayout = new LinearLayout(context);
            checkboxLayout.setPadding(dp(12), dp(8), dp(12), dp(8));
            checkboxLayout.setClipToPadding(false);
            checkboxLayout.setOrientation(LinearLayout.HORIZONTAL);
            ThemeBind.selectorBackground(checkboxLayout, Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), 24, 24), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
            checkbox = new CheckBox2(context, 24, resourcesProvider);
            checkbox.setColor(Theme.key_radioBackgroundChecked, Theme.key_checkboxDisabled, Theme.key_checkboxCheck);
            checkbox.setDrawUnchecked(true);
            checkbox.setChecked(false, false);
            checkbox.setDrawBackgroundAsArc(10);
            checkboxLayout.addView(checkbox, LayoutHelper.createLinear(26, 26, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            final TextView checkboxTextView = new TextView(context);
            ThemeBind.textColor(checkboxTextView, Theme.key_dialogTextGray2, resourcesProvider);
            checkboxTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            checkboxTextView.setText(getString(R.string.AIEditorStyleAddLink));
            checkboxLayout.addView(checkboxTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 9, 0, 0, 0));
            checkboxLayout.setOnClickListener(v -> {
                checkbox.setChecked(!checkbox.isChecked(), true);
            });

            checkboxCell = new FrameLayout(context);
            checkboxCell.addView(checkboxLayout, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 2, 2, 2, 2));

            behindKeyboardColorKey = Theme.key_windowBackgroundGray;
            setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
            recyclerListView.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, dp(6 + 48 + 12));
            recyclerListView.setClipToPadding(false);
            recyclerListView.setSections();
            recyclerListView.setOnItemClickListener((view, position) -> {
                final UItem item = adapter.getItem(position - 1);
                if (item == null) return;

                if (item.id == 1) {
                    new AlertDialog.Builder(getContext(), resourcesProvider)
                        .setTitle(getString(R.string.AIEditorDeleteStyle))
                        .setMessage(getString(R.string.AIEditorDeleteStyleText))
                        .setNegativeButton(getString(R.string.Cancel), null)
                        .setPositiveButton(getString(R.string.Delete), (di, w) -> {
                            final Browser.Progress progress = di.makeButtonLoading(BUTTON_POSITIVE);

                            progress.init();
                            final TLMethod_aicompose_deleteTone req = new TLMethod_aicompose_deleteTone();
                            req.tone = TLInputAiComposeToneHelper.of(editing);
                            ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (bool, err) -> {
                                progress.end();
                                di.dismiss();
                                dismiss();

                                MessagesController.getInstance(currentAccount).getTonesController().remove(editing);
                            });
                        })
                        .makeRed(AlertDialog.BUTTON_POSITIVE)
                        .show();
                }
            });

            ignoreTouchActionBar = false;
            headerMoveTop = dp(12);
            topPadding = 0.35f;
            smoothKeyboardAnimationEnabled = true;

            takeTranslationIntoAccount = true;
            final DefaultItemAnimator itemAnimator = new DefaultItemAnimator() {
                @Override
                protected void onMoveAnimationUpdate(RecyclerView.ViewHolder holder) {
                    containerView.invalidate();
                }
            };
            itemAnimator.setSupportsChangeAnimations(false);
            itemAnimator.setDelayAnimations(false);
            itemAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            itemAnimator.setDurations(350);
            recyclerListView.setItemAnimator(itemAnimator);

            buttonContainer = new FrameLayout(context);
            buttonContainer.setPadding(dp(12), dp(6), dp(12), dp(12));
            buttonContainer.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {
                Theme.multAlpha(getThemedColor(Theme.key_windowBackgroundGray), 0.0f),
                getThemedColor(Theme.key_windowBackgroundGray),
                getThemedColor(Theme.key_windowBackgroundGray)
            }));

            FrameLayout.LayoutParams buttonContainerLayoutParams = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM);
            buttonContainerLayoutParams.leftMargin += backgroundPaddingLeft;
            buttonContainerLayoutParams.rightMargin += backgroundPaddingLeft;
            containerView.addView(buttonContainer, buttonContainerLayoutParams);

            bulletinContainer = new FrameLayout(context);
            FrameLayout.LayoutParams bulletinContainerLayoutParams = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 6, 0, 6, 48 + 12);
            bulletinContainerLayoutParams.leftMargin += backgroundPaddingLeft;
            bulletinContainerLayoutParams.rightMargin += backgroundPaddingLeft;
            containerView.addView(bulletinContainer, bulletinContainerLayoutParams);

            button = new ButtonWithCounterView(context, resourcesProvider).setRound();
            button.setText(getString(R.string.AIEditorStyleCreate));
            button.setOnClickListener(v -> {
                if (button.isLoading()) return;
                if (!button.isEnabled()) {
                    if (emoji_id == null) {
                        openIconDialog();
                    }
                    return;
                }

                button.setLoading(true);
                if (editing != null) {
                    final TLMethod_aicompose_updateTone req = new TLMethod_aicompose_updateTone();
                    req.flags |= TLObject.FLAG_0;
                    req.display_author = checkbox.isChecked();
                    req.tone = TLInputAiComposeToneHelper.of(editing);
                    req.flags |= TLObject.FLAG_1;
                    req.emoji_id = emoji_id;
                    req.flags |= TLObject.FLAG_2;
                    req.title = titleCell.getText().toString();
                    req.flags |= TLObject.FLAG_3;
                    req.prompt = promptCell.getText().toString();
                    ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (tone, err) -> {
                        button.setLoading(false);
                        if (tone != null) {
                            if (onToneEdited != null) {
                                onToneEdited.run(tone);
                            }
                            dismiss();
                        } else if (err != null) {
                            BulletinFactory.of(bulletinContainer, resourcesProvider)
                                .showForError(err);
                        }
                    });

                } else {
                    final TLMethod_aicompose_createTone req = new TLMethod_aicompose_createTone();
                    req.display_author = checkbox.isChecked();
                    req.emoji_id = emoji_id;
                    req.title = titleCell.getText().toString();
                    req.prompt = promptCell.getText().toString();
                    ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (tone, err) -> {
                        button.setLoading(false);
                        if (tone != null) {
                            dismiss();
                            if (onToneCreated != null) {
                                onToneCreated.run(tone);
                            }
                        } else if (err != null) {
                            if ("TONES_SAVED_TOO_MANY".equalsIgnoreCase(err.text)) {
                                showStylesLimitToast(BulletinFactory.of(bulletinContainer, resourcesProvider), currentAccount);
                            } else {
                                BulletinFactory.of(bulletinContainer, resourcesProvider)
                                    .showForError(err);
                            }
                        }
                    });
                }
            });
            buttonContainer.addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.FILL));
            updateButton();

            adapter.update(false);
        }

        private void openIconDialog() {
            if (selectAnimatedEmojiDialog != null) {
                return;
            }
            final SelectAnimatedEmojiDialog.SelectAnimatedEmojiDialogWindow[] popup = new SelectAnimatedEmojiDialog.SelectAnimatedEmojiDialogWindow[1];
            SelectAnimatedEmojiDialog popupLayout = new SelectAnimatedEmojiDialog(null, getContext(), true, dp(150), SelectAnimatedEmojiDialog.TYPE_AI_STYLE_ICON, resourcesProvider) {
                @Override
                protected boolean willApplyEmoji(View view, Long documentId, TLRPC.Document document, TL_stars.TL_starGiftUnique gift, Integer until) {
                    if (gift != null) {
                        final TLGen_SavedStarGift savedStarGift = StarsController.getInstance(currentAccount).findUserStarGift(gift.id);
                        return savedStarGift == null || MessagesController.getGlobalMainSettings().getInt("statusgiftpage", 0) >= 2;
                    }
                    return true;
                }

                @Override
                protected void onEmojiSelected(View emojiView, Long documentId, TLRPC.Document document, TL_stars.TL_starGiftUnique gift, Integer until) {
                    emoji_id = documentId;
                    updateIcon();
                    updateButton();
                    if (popup[0] != null) {
                        selectAnimatedEmojiDialog = null;
                        popup[0].dismiss();
                    }
                }
            };
            popupLayout.setSelected(emoji_id);
            popupLayout.setSaveState(1);
            popup[0] = selectAnimatedEmojiDialog = new SelectAnimatedEmojiDialog.SelectAnimatedEmojiDialogWindow(popupLayout, LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT) {
                @Override
                public void dismiss() {
                    super.dismiss();
                    selectAnimatedEmojiDialog = null;
                }
            };
            popup[0].showAsDropDown(iconButton, dp(150), -dp(390), Gravity.BOTTOM);
            popup[0].dimBehind();
        }

        @Override
        protected void onSmoothContainerViewLayout(float ty) {
            super.onSmoothContainerViewLayout(ty);
            buttonContainer.setTranslationY(ty);
        }

        private TLGen_AiComposeTone_aiComposeTone editing;
        public CreateAiStyleAlert setEditing(TLGen_AiComposeTone_aiComposeTone tone) {
            editing = tone;

            emoji_id = editing.emoji_id;
            updateIcon();
            titleCell.setText(editing.title);
            promptCell.setText(editing.prompt);
            checkbox.setChecked(editing.author_id != 0, false);

            actionBar.setTitle(getString(R.string.AIEditorEditStyle));
            button.setText(getString(R.string.AIEditorStyleEdit));

            updateButton();
            adapter.update(false);

            return this;
        }

        private Utilities.Callback<TLGen_AiComposeTone> onToneCreated;
        public CreateAiStyleAlert setOnToneCreated(Utilities.Callback<TLGen_AiComposeTone> listener) {
            this.onToneCreated = listener;
            return this;
        }

        private Utilities.Callback<TLGen_AiComposeTone> onToneEdited;
        public CreateAiStyleAlert setOnToneEdited(Utilities.Callback<TLGen_AiComposeTone> listener) {
            this.onToneEdited = listener;
            return this;
        }

        private int themedIconColor;

        private void updateIcon() {
            themedIconColor = 0;
            if (emoji_id == null) {
                icon.setImageResource(R.drawable.menu_smile_add);
                icon.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_dialogEmptyImage, resourcesProvider), PorterDuff.Mode.SRC_IN));
            } else {
                icon.setAnimatedEmojiDrawable(new AnimatedEmojiDrawable(AnimatedEmojiDrawable.CACHE_TYPE_ALERT_PREVIEW_LARGE, currentAccount, emoji_id));
                icon.setColorFilter(null);
                icon.setEmojiColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider), PorterDuff.Mode.SRC_IN));
            }
        }

        private void updateButton() {
            button.setEnabled(
                emoji_id != null &&
                titleCell.getText().length() > 0 &&
                promptCell.getText().length() > 0
            );
        }

        private UniversalAdapter adapter;
        @Override
        protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
            adapter = new UniversalAdapter(listView, getContext(), currentAccount, 0, true, this::fillItems, resourcesProvider);
            adapter.setApplyBackground(false);
            return adapter;
        }

        private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            items.add(UItem.asShadow(null));
            items.add(UItem.asCustomShadow(iconCell));
            items.add(UItem.asShadow(null));
            items.add(UItem.asCustom(titleCell));
            items.add(UItem.asShadow(null));
            items.add(UItem.asCustom(promptCell));
            items.add(UItem.asShadow(null));
            if (editing != null) {
                items.add(UItem.asButton(1, getString(R.string.AIEditorDeleteStyle)).red());
                items.add(UItem.asShadow(null));
            }
            items.add(UItem.asCustomShadow(checkboxCell));
        }

        @Override
        protected CharSequence getTitle() {
            return editing != null ? getString(R.string.AIEditorEditStyle) : getString(R.string.AIEditorNewStyle);
        }
    
        private int themedGrayColor;
        @Override
        public void onThemeColorsChanged() {
            try {
                super.onThemeColorsChanged();
                final int themedGray = getThemedColor(Theme.key_windowBackgroundGray);
                if (themedGray != themedGrayColor) {
                    themedGrayColor = themedGray;
                    setBackgroundColor(themedGray);
                    buttonContainer.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { Theme.multAlpha(themedGray, 0.0f), themedGray, themedGray }));
                }
        
            } catch (Exception e) {
                FileLog.e(e);
            }
            try {
                if (icon != null) {
                    final int iconColor = Theme.getColor(emoji_id == null ? Theme.key_dialogEmptyImage : Theme.key_dialogTextBlack, resourcesProvider);
                    if (iconColor != themedIconColor) {
                        themedIconColor = iconColor;
                        if (emoji_id == null) {
                            icon.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
                        } else {
                            icon.setEmojiColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
                        }
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
}

    public static class AiStyleAlert extends BottomSheetWithRecyclerListView implements NotificationCenter.NotificationCenterDelegate {

        public final TLGen_AiComposeTone tone;
        private final AiTonesController tonesController;

        private final ImageView closeView;

        private final FrameLayout iconCell;
        private final FrameLayout iconButton;
        private final BackupImageView icon;

        private final TextView title;
        private final TextView subtitle;

        private final FrameLayout buttonContainer;
        private final FrameLayout bulletinContainer;
        private final ButtonWithCounterView button;

        public AiStyleAlert(Context context, TLGen_AiComposeTone tone, Theme.ResourcesProvider resourcesProvider) {
            super(context, null, false, false, false, false, ActionBarType.SLIDING, resourcesProvider);

            tonesController = MessagesController.getInstance(currentAccount).getTonesController();
            tonesController.load();

            this.tone = tone;
            examples = new TLGen_AiComposeToneExample[MessagesController.getInstance(currentAccount).config.aicomposeToneExamplesNum.get()];
            if (tone instanceof TLGen_AiComposeTone_aiComposeTone) {
                examples[0] = ((TLGen_AiComposeTone_aiComposeTone) tone).example_english;
            }

            closeView = new ImageView(context);
            closeView.setScaleType(ImageView.ScaleType.CENTER);
            closeView.setImageResource(R.drawable.ic_close_white);
            ThemeBind.colorFilter(closeView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider, PorterDuff.Mode.SRC_ATOP);
            ThemeBind.selectorBackground(closeView, Theme.createSelectorDrawable(Theme.multAlpha(getThemedColor(Theme.key_windowBackgroundWhiteBlackText), .10f)), null, ThemeBind.multAlpha(Theme.key_windowBackgroundWhiteBlackText, .10f), resourcesProvider);
            containerView.addView(closeView, LayoutHelper.createFrame(54, 54, Gravity.TOP | Gravity.RIGHT, 0, 0, 8, 0));
            ScaleStateListAnimator.apply(closeView, .1f, 1.5f);
            closeView.setOnClickListener(v -> this.dismiss());

            iconCell = new FrameLayout(context);
            iconCell.setClipToPadding(false);
            iconCell.setClipChildren(false);
            iconButton = new FrameLayout(context);
            ThemeBind.fillBackground(iconButton, Theme.createCircleDrawable(dp(100), Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)), ThemeBind.of(Theme.key_windowBackgroundWhite), resourcesProvider);
            iconCell.addView(iconButton, LayoutHelper.createFrame(100, 100, Gravity.CENTER, 0, 0, 0, 0));
            icon = new BackupImageView(context);
            icon.setAnimatedEmojiDrawable(new AnimatedEmojiDrawable(AnimatedEmojiDrawable.CACHE_TYPE_ALERT_PREVIEW_LARGE, currentAccount, tone.emoji_id));
            iconButton.addView(icon, LayoutHelper.createFrame(64, 64, Gravity.CENTER));

            title = new TextView(context);
            ThemeBind.textColor(title, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            title.setTypeface(AndroidUtilities.bold());
            title.setGravity(Gravity.CENTER);
            title.setText(tone.title);

            subtitle = new TextView(context);
            ThemeBind.textColor(subtitle, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            subtitle.setGravity(Gravity.CENTER);
            subtitle.setText(getString(R.string.AIEditorStyleText));

            actionBar.setTitle(tone.title);

            behindKeyboardColorKey = Theme.key_windowBackgroundGray;
            setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
            recyclerListView.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, dp(6 + 48 + 12));
            recyclerListView.setClipToPadding(false);
            recyclerListView.setSections();
            recyclerListView.setOnItemClickListener((view, position) -> {
                final UItem item = adapter.getItem(position - 1);
                if (item == null) return;
            });

            ignoreTouchActionBar = false;
            headerMoveTop = dp(36);
            topPadding = 0.35f;

            takeTranslationIntoAccount = true;
            final DefaultItemAnimator itemAnimator = new DefaultItemAnimator() {
                @Override
                protected void onMoveAnimationUpdate(RecyclerView.ViewHolder holder) {
                    containerView.invalidate();
                }
            };
            itemAnimator.setSupportsChangeAnimations(false);
            itemAnimator.setDelayAnimations(false);
            itemAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            itemAnimator.setDurations(350);
            recyclerListView.setItemAnimator(itemAnimator);

            buttonContainer = new FrameLayout(context);
            buttonContainer.setPadding(dp(16), dp(6), dp(16), dp(12));
            buttonContainer.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {
                    Theme.multAlpha(getThemedColor(Theme.key_windowBackgroundGray), 0.0f),
                    getThemedColor(Theme.key_windowBackgroundGray),
                    getThemedColor(Theme.key_windowBackgroundGray)
            }));

            FrameLayout.LayoutParams buttonContainerLayoutParams = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM);
            buttonContainerLayoutParams.leftMargin += backgroundPaddingLeft;
            buttonContainerLayoutParams.rightMargin += backgroundPaddingLeft;
            containerView.addView(buttonContainer, buttonContainerLayoutParams);

            bulletinContainer = new FrameLayout(context);
            FrameLayout.LayoutParams bulletinContainerLayoutParams = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 6, 0, 6, 48 + 12);
            bulletinContainerLayoutParams.leftMargin += backgroundPaddingLeft;
            bulletinContainerLayoutParams.rightMargin += backgroundPaddingLeft;
            containerView.addView(bulletinContainer, bulletinContainerLayoutParams);

            button = new ButtonWithCounterView(context, resourcesProvider).setRound();
            button.setText(getString(isAlreadyAdded() ? R.string.AIEditorStyleDone : R.string.AIEditorAddStyle));
            button.setOnClickListener(v -> {
                if (!button.isEnabled() || button.isLoading()) return;
                if (isAlreadyAdded()) {
                    dismiss();
                    return;
                }

                button.setLoading(true);
                final TLMethod_aicompose_saveTone req = new TLMethod_aicompose_saveTone();
                req.tone = TLInputAiComposeToneHelper.of(tone);
                ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (bool, err) -> {
                    button.setLoading(false);

                    if (err != null) {
                        if ("TONES_SAVED_TOO_MANY".equalsIgnoreCase(err.text)) {
                            showStylesLimitToast(BulletinFactory.of(bulletinContainer, resourcesProvider), currentAccount);
                            return;
                        }
                        BulletinFactory.of(bulletinContainer, resourcesProvider)
                            .showForError(err);
                    } else {
                        MessagesController.getInstance(currentAccount).getTonesController().add(tone);
                        dismiss();

                        BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                        if (lastFragment != null) {
                            BulletinFactory.of(lastFragment)
                                .createEmojiBulletin(
                                    tone.emoji_id,
                                    getString(R.string.AIEditorToneAddedTitle),
                                    formatString(R.string.AIEditorToneAddedText, tone.title)
                                )
                                .show();
                        }
                    }
                });
            });
            buttonContainer.addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.FILL));

            adapter.update(false);
        }

        private boolean isAlreadyAdded() {
            final TLGen_AiComposeTone_aiComposeTone t;
            if (tone instanceof TLGen_AiComposeTone_aiComposeTone) {
                t = (TLGen_AiComposeTone_aiComposeTone) tone;
            } else return false;
            for (int i = 0; i < tonesController.tones.size(); ++i) {
                final TLGen_AiComposeTone tone = tonesController.tones.get(i);
                if (tone instanceof TLGen_AiComposeTone_aiComposeTone && ((TLGen_AiComposeTone_aiComposeTone) tone).id == t.id) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void show() {
            super.show();
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.loadedAiComposeTones);
        }

        @Override
        public void dismiss() {
            super.dismiss();
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.loadedAiComposeTones);
        }

        @Override
        public void didReceivedNotification(int id, int account, Object... args) {
            if (id == NotificationCenter.loadedAiComposeTones) {
                button.setText(getString(isAlreadyAdded() ? R.string.AIEditorStyleDone : R.string.AIEditorAddStyle));
            }
        }

        @Override
        protected void onActionBarAlpha(float alpha) {
            final SimpleTextView titleView = actionBar.getTitleTextView();
            if (titleView != null) {
                titleView.setAlpha(alpha);
            }
            closeView.setTranslationY(actionBar.getTranslationY() + AndroidUtilities.statusBarHeight + ((actionBar.getHeight() - AndroidUtilities.statusBarHeight) - closeView.getHeight()) / 2f + dp(28) * (1.0f - alpha));
        }

        private UniversalAdapter adapter;
        @Override
        protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
            adapter = new UniversalAdapter(listView, getContext(), currentAccount, 0, true, this::fillItems, resourcesProvider);
            adapter.setApplyBackground(false);
            return adapter;
        }

        private CharSequence loadingText() {
            return loadingText(5);
        }
        private CharSequence loadingText(int linesCount) {
            final SpannableStringBuilder loadingText = new SpannableStringBuilder();
            for (int i = 0; i < linesCount; ++i) {
                if (i > 0) loadingText.append("\n");
                int w = dp((int) (Math.random() * 50));
                int from = loadingText.length();
                loadingText.append(getString(R.string.Loading));
                loadingText.setSpan(new LoadingSpan(null, w, 0).setHeight(dp(6)).setAlpha(0.5f).setFullWidth(true), from, loadingText.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            return loadingText;
        }

        private int exampleIndex = 0;
        private TLGen_AiComposeToneExample[] examples;

        private void onAnotherExample(View button) {
            if (!(tone instanceof TLGen_AiComposeTone_aiComposeTone)) return;

            exampleIndex++;
            if (exampleIndex >= examples.length) {
                exampleIndex = 0;
            }

            if (examples[exampleIndex] == null) {
                final int index = exampleIndex;
                final TLMethod_aicompose_getToneExample req = new TLMethod_aicompose_getToneExample();
                req.tone = TLInputAiComposeToneHelper.of(tone);
                req.num = index;
                ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (example, err) -> {
                    if (example != null) {
                        examples[index] = example;
                        adapter.update(true);
                    }
                });
            }

            adapter.update(true);
        }

        private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            adapter.itemsOffset = 1;
            items.add(UItem.asShadow(null));
            items.add(UItem.asCustomShadow(iconCell, true));
            items.add(UItem.asShadow(null));
            items.add(UItem.asCustomShadow(title));
            items.add(UItem.asSpace(dp(1)));
            items.add(UItem.asCustomShadow(subtitle));
            items.add(UItem.asSpace(dp(24)));
            if (tone instanceof TLGen_AiComposeTone_aiComposeTone) {
                final TLGen_AiComposeTone_aiComposeTone t = (TLGen_AiComposeTone_aiComposeTone) tone;
                final TLGen_AiComposeToneExample example = examples[exampleIndex];

                adapter.whiteSectionStart();
                items.add(TranslateAlert3.Header.Factory.of(3, getString(R.string.AIEditorBefore), null, null, null, false, null, this::onAnotherExample));
                items.add(TranslateAlert3.Text.Factory.of(4, example == null ? loadingText() : MessageObject.formatTextWithEntities(example.from), false, false, null, null, null));

                items.add(TranslateAlert3.Header.Factory.of(5, getString(R.string.AIEditorAfter), null, null, null));
                items.add(TranslateAlert3.Text.Factory.of(6, example == null ? loadingText() : MessageObject.formatTextWithEntities(example.to), false, false, null, null, null));

                adapter.whiteSectionEnd();

                final TLGen_User creator = t.author_id != 0 ? MessagesController.getInstance(currentAccount).getUser(t.author_id) : null;
                String username = UserObject.getPublicUsername(creator);
                if (creator == null) {
                    if (t.installs_count > 0) {
                        items.add(UItem.asShadow(formatPluralString("AIEditorUsedBy", t.installs_count)));
                    }
                } else {
                    items.add(UItem.asShadow(AndroidUtilities.replaceSingleLinkKey((t.installs_count > 0 ? formatPluralString("AIEditorUsedBy", t.installs_count) + " " : "") + (TextUtils.isEmpty(username) ? formatString(R.string.AIEditorCreatedBy, UserObject.getUserName(creator)) : formatString(R.string.AIEditorCreatedBy, "@" + username)), Theme.key_chat_messageLinkIn, AiStyleAlert.this.resourcesProvider, () -> {
                        final BaseFragment fragment = LaunchActivity.getSafeLastFragment();
                        if (fragment == null) return;
                        fragment.presentFragment(ProfileActivity.of(t.author_id));

                        dismiss();
                    })));
                }
            }
            items.add(UItem.asSpace(dp(32)));
        }

        @Override
        protected CharSequence getTitle() {
            return tone == null ? "" : tone.title;
        }
    
        private int themedGrayColor;
        @Override
        public void onThemeColorsChanged() {
            try {
                super.onThemeColorsChanged();
                final int themedGray = getThemedColor(Theme.key_windowBackgroundGray);
                if (themedGray != themedGrayColor) {
                    themedGrayColor = themedGray;
                    setBackgroundColor(themedGray);
                    buttonContainer.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { Theme.multAlpha(themedGray, 0.0f), themedGray, themedGray }));
                }
        
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
}


    private int themedGrayColor;
    @Override
    public void onThemeColorsChanged() {
        try {
            super.onThemeColorsChanged();
            final int themedGray = getThemedColor(Theme.key_windowBackgroundGray);
            if (themedGray != themedGrayColor) {
                themedGrayColor = themedGray;
                setBackgroundColor(themedGray);
                buttonContainer.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { Theme.multAlpha(themedGray, 0.0f), themedGray, themedGray }));
            }
    
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}
