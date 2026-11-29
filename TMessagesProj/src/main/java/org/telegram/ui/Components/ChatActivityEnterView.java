/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.lerp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.ui.LaunchActivity.getLastFragment;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ImageSpan;
import android.util.Property;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.webkit.MimeTypeMap;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.collection.LongSparseArray;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.math.MathUtils;
import androidx.core.os.BuildCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.inputmethod.EditorInfoCompat;
import androidx.core.view.inputmethod.InputConnectionCompat;
import androidx.core.view.inputmethod.InputContentInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import org.telegram.ui.recyclerview.ChatListItemAnimator;
import androidx.recyclerview.widget.LinearLayoutManager;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.AnimationNotificationsLocker;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BirthdayController;
import org.telegram.messenger.BotForumHelper;
import org.telegram.messenger.BotWebViewVibrationEffect;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.RichMessageLayout;
import org.telegram.messenger.MessageSuggestionParams;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.SharedPrefsHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.VideoEditedInfo;
import org.telegram.messenger.browser.Browser;
import org.telegram.messenger.camera.CameraController;
import org.telegram.messenger.utils.DrawableUtils;
import org.telegram.messenger.utils.EphemeralMessagesHelper;
import org.telegram.messenger.utils.tlutils.TLKeyboardHelper;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.tgnet.tl.TL_bots;
import org.telegram.tgnet.tl.TL_keyboard;
import org.telegram.tgnet.tl.TL_iv;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.AdjustPanLayoutHelper;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.BasePermissionsActivity;
import org.telegram.ui.Business.BusinessLinksController;
import org.telegram.ui.Business.QuickRepliesController;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.Forum.ForumUtilities;
import org.telegram.ui.Components.Premium.PremiumFeatureBottomSheet;
import org.telegram.ui.Components.Premium.boosts.BoostRepository;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProviderThemed;
import org.telegram.ui.Components.chat.SendButtonBlockedByTypingView;
import org.telegram.ui.Components.chat.layouts.ChatActivitySideControlsButtonsLayout;
import org.telegram.ui.Components.inset.WindowInsetsInAppController;
import org.telegram.ui.ContentPreviewViewer;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.Gifts.GiftSheet;
import org.telegram.ui.GroupStickersActivity;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.LinkManager;
import org.telegram.ui.MessageSendPreview;
import org.telegram.ui.MultiContactsSelectorBottomSheet;
import org.telegram.ui.PhotoViewer;
import org.telegram.ui.PremiumPreviewFragment;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.Stars.StarsIntroActivity;
import org.telegram.ui.StickersActivity;
import org.telegram.ui.Stories.HighlightMessageSheet;
import org.telegram.ui.Stories.recorder.CaptionContainerView;
import org.telegram.ui.Stories.recorder.HintView2;
import org.telegram.ui.bots.BotCommandsMenuContainer;
import org.telegram.ui.bots.BotCommandsMenuView;
import org.telegram.ui.bots.BotKeyboardView;
import org.telegram.ui.bots.BotWebViewAttachedSheet;
import org.telegram.ui.bots.BotWebViewSheet;
import org.telegram.ui.bots.ChatActivityBotWebViewButton;
import org.telegram.ui.bots.WebViewRequestProps;
import org.telegram.ui.iv.BlockRow;
import org.telegram.ui.iv.RichEditor;
import org.telegram.ui.iv.RichHtml;
import org.telegram.ui.iv.RichMessageConvert;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;

public class ChatActivityEnterView extends FrameLayout implements
    NotificationCenter.NotificationCenterDelegate,
    SizeNotifierFrameLayout.SizeNotifierFrameLayoutDelegate,
    StickersAlert.StickersAlertDelegate,
    SuggestEmojiView.AnchorViewDelegate,
    FactorAnimator.Target, Theme.Colorable
{

    private int commonInputType;
    private boolean stickersEnabled;
    private ActionBarMenuSubItem sendWhenOnlineButton;
    private LinearLayout recordTimeContainer;
    private CharSequence overrideHint;
    private CharSequence overrideHint2;
    float emojiButtonScale = 1f;
    float emojiButtonAlpha = 1f;
    float emojiButtonPaddingScale = 1f;
    float emojiButtonPaddingAlpha = 1f;
    private boolean overrideKeyboardAnimation;
    private Runnable animationEndRunnable;
    private float attachLayoutTranslationX;
    protected float attachLayoutPaddingTranslationX;
    private float attachLayoutAlpha = 1f;
    private float attachLayoutPaddingAlpha = 1f;
    private float messageTextTranslationX;
    private float messageTextPaddingTranslationX;
    private float horizontalPadding = 0;
    private boolean sendButtonEnabled = true;
    private TLRPC.UserFull userInfo;
    public HintView2 birthdayHint;
    public HintView2 aiHint;
    private HintView2 sendSuggestHintView;

    public boolean voiceOnce;
    public boolean onceVisible;

    public void drawRecordedPannel(Canvas canvas) {
        if (getAlpha() == 0 || recordedAudioPanel == null || recordedAudioPanel.getParent() == null || recordedAudioPanel.getVisibility() != View.VISIBLE) {
            return;
        }
        int restoreCount = canvas.save();
        canvas.translate(getX() + textFieldContainer.getX() + messageEditTextContainer.getX() + recordedAudioPanel.getX(), getY() + textFieldContainer.getY() + messageEditTextContainer.getY() + recordedAudioPanel.getY());
        if (getAlpha() != 1f) {
            canvas.saveLayerAlpha(0, 0, getMeasuredWidth(), getMeasuredHeight(), (int) (255 * getAlpha()), Canvas.ALL_SAVE_FLAG);
        }
        recordedAudioPanel.draw(canvas);
        canvas.restoreToCount(restoreCount);
    }

    public void setAnimatedTop(int animatedTop) {
        this.animatedTop = animatedTop;
    }

    public float getTopViewEnterProgress() {
        return animatorTopViewVisibility.getFloatValue();
    }

    public interface ChatActivityEnterViewDelegate {

        default void onEditTextScroll() {}
        
        default void onContextMenuOpen() {}

        default void onContextMenuClose() {}

        void onMessageSend(CharSequence message, boolean notify, int scheduleDate, int scheduleRepeatPeriod, long payStars);

        void needSendTyping();

        void onTextChanged(CharSequence text, boolean bigChange, boolean fromDraft);

        void onTextSelectionChanged(int start, int end);

        void onTextSpansChanged(CharSequence text);

        void onAttachButtonHidden();

        void onAttachButtonShow();

        void onWindowSizeChanged(int size);

        default void onEmojiViewTabChanged() {

        }

        void onStickersTab(boolean opened);

        void onMessageEditEnd(boolean loading);

        void didPressAttachButton();

        default void didPressStreamingStop() {}

        default void didPressSuggestionButton() {}

        void needStartRecordVideo(int state, boolean notify, int scheduleDate, int scheduleRepeatPeriod, int ttl, long effectId, long stars);

        void toggleVideoRecordingPause();

        boolean isVideoRecordingPaused();

        void needChangeVideoPreviewState(int state, float seekProgress);

        void onSwitchRecordMode(boolean video);

        void onPreAudioVideoRecord();

        void needStartRecordAudio(int state);

        void needShowMediaBanHint();

        void onStickersExpandedChange();

        void onUpdateSlowModeButton(View button, boolean show, CharSequence time);

        default boolean checkCanRemoveRestrictionsByBoosts() {
            return false;
        }

        default void scrollToSendingMessage() {

        }

        default void openScheduledMessages() {

        }

        default boolean hasScheduledMessages() {
            return true;
        }

        void onSendLongClick();

        void onAudioVideoInterfaceUpdated();

        default void bottomPanelTranslationYChanged(float translation) {

        }

        default void prepareMessageSending() {

        }

        default void onTrendingStickersShowed(boolean show) {

        }

        default boolean hasForwardingMessages() {
            return false;
        }

        /**
         * @return Height of the content view
         */
        default int getContentViewHeight() {
            return 0;
        }

        /**
         * @return Measured keyboard height
         */
        default int measureKeyboardHeight() {
            return 0;
        }

        /**
         * @return A list of available peers to send messages as
         */
        @Nullable
        default TLRPC.TL_channels_sendAsPeers getSendAsPeers() {
            return null;
        }

        default TLRPC.Peer getDefaultSendAs() {
            return null;
        }

        default boolean setDefaultSendAs(long dialogId, long newPeer) {
            return false;
        }

        default TL_stories.StoryItem getReplyToStory() {
            return null;
        }

        default ChatActivity.ReplyQuote getReplyQuote() {
            return null;
        }

        default void onKeyboardRequested() {

        }

        default boolean onceVoiceAvailable() {
            return false;
        }
    }

    public final static int RECORD_STATE_ENTER = 0;
    public final static int RECORD_STATE_SENDING = 1;
    public final static int RECORD_STATE_CANCEL = 2;
    public final static int RECORD_STATE_PREPARING = 3;
    public final static int RECORD_STATE_CANCEL_BY_TIME = 4;
    public final static int RECORD_STATE_CANCEL_BY_GESTURE = 5;

    private final static int POPUP_CONTENT_EMOJI_KEYBOARD = 0;
    private final static int POPUP_CONTENT_BOT_KEYBOARD = 1;

    private int currentAccount = UserConfig.selectedAccount;
    private AccountInstance accountInstance = AccountInstance.getInstance(UserConfig.selectedAccount);

    private boolean isInitLineCount;
    private int lineCount = 1;
    private AdjustPanLayoutHelper adjustPanLayoutHelper;
    private Runnable showTopViewRunnable;
    private Runnable setTextFieldRunnable;
    public boolean preventInput;
    @Nullable
    public NumberTextView captionLimitView;
    private int currentLimit = -1;
    private int codePointCount;
    private CrossOutDrawable notifySilentDrawable;

    private Runnable moveToSendStateRunnable;
    boolean messageTransitionIsRunning;
    boolean textTransitionIsRunning;

    private BotMenuButtonType botMenuButtonType = BotMenuButtonType.NO_BUTTON;
    private String botMenuWebViewTitle;
    private String botMenuWebViewUrl;

    private ChatActivityBotWebViewButton botWebViewButton;

    @Nullable
    private BotCommandsMenuView botCommandsMenuButton;
    public BotCommandsMenuContainer botCommandsMenuContainer;
    private BotCommandsMenuView.BotCommandsAdapter botCommandsAdapter;

    private boolean captionLimitBulletinShown;

    // Send as... stuff
    @Nullable
    public SenderSelectView senderSelectView;
    private SenderSelectPopup senderSelectPopupWindow;
    private Runnable onEmojiSearchClosed;
    private int popupX, popupY;
    private Runnable onKeyboardClosed;

    private ValueAnimator searchAnimator;
    private float searchToOpenProgress;

    private boolean sendRoundEnabled = true;
    private boolean sendVoiceEnabled = true;
    public boolean sendPlainEnabled = true;
    private boolean emojiButtonRestricted;


    private HashMap<View, Float> animationParamsX = new HashMap<>();

    private static class SlowModeBtn extends FrameLayout {
        private final SimpleTextView textView;
        private final RectF bgRect = new RectF();
        private final Paint gradientPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Drawable closeDrawable;
        private boolean isPremiumMode = false;

        public SlowModeBtn(@NonNull Context context) {
            super(context);
            textView = new SimpleTextView(context);
            addView(textView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            setWillNotDraw(false);
            closeDrawable = ContextCompat.getDrawable(context, R.drawable.msg_mini_close_tooltip);
            closeDrawable.setBounds(0, 0, closeDrawable.getIntrinsicWidth(), closeDrawable.getIntrinsicHeight());
            setClipToPadding(false);
            setClipChildren(false);
            ScaleStateListAnimator.apply(this);
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            gradientPaint.setShader(new LinearGradient(0, 0, getMeasuredWidth(), 0, new int[]{0xff7593ff, 0xffa472ff}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        }

        public void setTextSize(int size) {
            textView.setTextSize(size);
            invalidate();
        }

        public void setTextColor(int color) {
            textView.setTextColor(color);
            invalidate();
        }

        public void setGravity(int gravity) {
            textView.setGravity(gravity);
            invalidate();
        }

        public void setText(CharSequence text) {
            textView.setText(text);
            invalidate();
        }

        public void setPremiumMode(boolean premiumMode) {
            this.isPremiumMode = premiumMode;
            invalidate();
        }

        public CharSequence getText() {
            return textView.getText();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (isPremiumMode) {
                canvas.save();
                int heightRect = dp(26);
                canvas.translate(dp(5), ((getMeasuredHeight() - heightRect) / 2f));
                bgRect.set(-dp(5), 0f, (float) getMeasuredWidth() - getPaddingEnd(), (float) heightRect);
                canvas.drawRoundRect(bgRect, heightRect / 2f, heightRect / 2f, gradientPaint);
                canvas.translate(getMeasuredWidth() - getPaddingEnd() - dp(6) - closeDrawable.getIntrinsicWidth(), dp(5));
                closeDrawable.draw(canvas);
                canvas.restore();
            }
        }

        @Override
        protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
            if (child instanceof SimpleTextView && isPremiumMode) {
                SimpleTextView simpleTextView = (SimpleTextView) child;
                canvas.save();
                canvas.scale(0.8f, 0.8f);
                canvas.translate(-dp(12), dp(6));
                int oldColor = simpleTextView.getTextPaint().getColor();
                simpleTextView.getTextPaint().setColor(Color.WHITE);
                boolean result = super.drawChild(canvas, child, drawingTime);
                simpleTextView.getTextPaint().setColor(oldColor);
                canvas.restore();
                return result;
            }
            return super.drawChild(canvas, child, drawingTime);
        }
    }

    @SuppressWarnings("FieldCanBeLocal")
    private View.AccessibilityDelegate mediaMessageButtonsDelegate = new View.AccessibilityDelegate() {
        @Override
        public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            info.setClassName("android.widget.ImageButton");
            info.setClickable(true);
            info.setLongClickable(true);
        }
    };

    boolean ctrlPressed = false;
    boolean shiftPressed = false;

    @Nullable
    public EditTextCaption messageEditText;
    private SlowModeBtn slowModeButton;
    private int slowModeTimer;
    private Runnable updateSlowModeRunnable;
    private SendButtonBlockedByTypingView sendButtonBlockedByTypingView;
    private SendButton sendButton;
    private int sendButtonBackgroundColor;
    public MessageSendPreview messageSendPreview;
    private long sentFromPreview;
    private ActionBarPopupWindow sendPopupWindow;
    private ActionBarPopupWindow.ActionBarPopupWindowLayout sendPopupLayout;
    private ImageView cancelBotButton;
    private ChatActivityEnterViewAnimatedIconView emojiButton;
    private ImageView deleteRichDraftButton;
    @Nullable
    private ImageView expandStickersButton;
    private boolean emojiViewFrozen;
    private EmojiView emojiView;
    private AnimatorSet panelAnimation;
    public boolean emojiViewVisible;
    private boolean botKeyboardViewVisible;
    private TimerView recordTimerView;
    private FrameLayout audioVideoButtonContainer;
    private boolean audioVideoButtonContainerForbidden;
    private ChatActivityEnterViewAnimatedIconView audioVideoSendButton;
    private boolean isInVideoMode;
    @Nullable
    private FrameLayout recordPanel;
    @Nullable
    public FrameLayout recordedAudioPanel;
    @Nullable
    protected VideoTimelineView videoTimelineView;
    @SuppressWarnings("FieldCanBeLocal")
    private RLottieImageView recordDeleteImageView;
    protected RecordedAudioPlayerView audioTimelineView;
    // [DICTATION] 45° "→A" target in the record gesture + the dictation controller
    private org.telegram.ui.Dictation.DictationController dictation;
    // [DICT-VOICE] voice messages forbidden here + a speech model for the keyboard's languages: the mic is a dictation
    // button (its own icon) running the voice recording flow (hold, lock, pause / resume, slide to cancel) with the live
    // text in the pill instead of the timer / waveform; what gets sent is the text, never the voice
    private boolean dictVoiceForbidden, dictHoldMode, dictModelsListening;
    private Drawable dictHoldIcon;
    private final Runnable dictModelsChanged = () -> {
        final ChatActivityEnterView v = ChatActivityEnterView.this;
        if (v.parentFragment != null && !v.destroyed) v.updateRecordButton(v.parentFragment.getCurrentChat(), v.parentFragment.getCurrentUserInfo());
    };
    private org.telegram.ui.VoiceLive.VoiceLiveController voiceLive; // [VOICE-LIVE] live transcript of a locked voice recording
    private boolean voiceLiveClipHidden;
    private boolean voiceLiveMenuOpen; // [VOICE-LIVE-AI] the styles menu is open over a running recording
    private float dictDownX, dictDownY, dictAim;
    private boolean dictAiming, dictHover;
    private float dictationButtonsHidden, sendButtonContainerBaseAlpha = 1f;
    /** [DICTATION] the smiley comes back early (cross-morph with the ✕) while the other native buttons stay hidden. */
    private float dictationEmojiShown;
    private int dictEmojiTint;
    private final android.util.SparseArray<android.graphics.ColorFilter> dictEmojiFilters = new android.util.SparseArray<>();
    private boolean dictCancelling; // [DICTATION] the recording is being cancelled in favour of dictation
    private boolean dictExit;       // [DICTATION] the record circle's exit is the hand-off to the dictation stop button
    private boolean dictTopFade;
    /** [DICTATION] the composer's line-count height animation follows the Enhance rebuild's clock / curve while set. */
    // [DICTATION] Enhance master window: inside it EVERY composer height change animates to end exactly at dictWinEnd
    private long dictWinEnd;
    private android.view.animation.Interpolator dictWinCurve;

    private boolean dictWindowActive() {
        return dictWinEnd > 0 && SystemClock.uptimeMillis() < dictWinEnd;
    }

    public long getLineAnimationDelay() {
        return 0;
    }

    /** Inside the window: the time left until its end (so the height always finishes with the rebuild). */
    public long getLineAnimationDuration(long def) {
        return dictWindowActive() ? Math.max(16, dictWinEnd - SystemClock.uptimeMillis()) : def;
    }

    public android.view.animation.Interpolator getLineAnimationInterpolator(android.view.animation.Interpolator def) {
        return dictWindowActive() && dictWinCurve != null ? dictWinCurve : def;
    }    // [DICTATION] fade the first visible line while the dictated text scrolls
    private long sendAppearSuppressUntil; // [DICTATION] a morph lands on the send button: skip its own fly-in

    /** [DICTATION] the native send circle + icon in window coords: {cx, cy, r, iconLeft, iconTop}; false if unknown. */
    public boolean getSendRestInWindow(float[] out) {
        if (!(sendButton instanceof SendButton) || !((SendButton) sendButton).restValid) return false;
        final SendButton b = (SendButton) sendButton;
        final int[] loc = new int[2];
        b.getLocationInWindow(loc);
        // [DICT-REST-ONSCREEN] user 11-12: after a voice note is recorded and deleted the send button can be left slid off
        // to the right (its own translation) — the dictation button landed there, invisible for the whole session. The
        // rest place is the layout one: the button's own temporary shift is not part of it; off screen = unknown.
        loc[0] -= Math.round(b.getTranslationX());
        loc[1] -= Math.round(b.getTranslationY());
        final View root = b.getRootView();
        if (root != null && root.getWidth() > 0 && (loc[0] + b.restCx - b.restR > root.getWidth() || loc[0] + b.restCx + b.restR < 0)) return false;
        out[0] = loc[0] + b.restCx;
        out[1] = loc[1] + b.restCy;
        out[2] = b.restR;
        out[3] = loc[0] + b.restIconL;
        out[4] = loc[1] + b.restIconT;
        return true;
    }
    private boolean dictGestureCommitted; // [DICTATION] the 45° gesture committed mid-touch: swallow the rest of it
    // --- New Voice (Settings › Design › New Voice) ---
    private boolean newVoiceActive;
    private BlurredBackgroundDrawableViewFactory newVoiceGlassFactory;
    private org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable newVoiceTrashIsland, newVoiceCenterIsland;
    private final Paint newVoiceIslandFallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float newVoiceIslandsT;
    private ValueAnimator newVoiceIslandsAnimator;
    private final int[] newVoiceLoc1 = new int[2], newVoiceLoc2 = new int[2];
    private org.telegram.ui.Components.voice.VoiceTextPanel voiceTextPanel;
    private boolean voiceTextMode;
    private float voiceModeT; // 0 = voice, 1 = text
    private ValueAnimator voiceModeAnimator;
    private org.telegram.ui.Components.voice.VoiceTranscriber voiceTranscriber;
    private final Runnable startVoiceTranscriptionRunnable = this::startVoiceTranscription;
    private long millisecondsRecorded;
    private boolean roundVideoUiFrameClockActive;
    @Nullable
    private SlideTextView slideText;
    @Nullable
    private RecordDot recordDot;
    private SizeNotifierFrameLayout sizeNotifierLayout;
    private ViewGroup viewParentForEmojiView;

    private int originalViewHeight;
    private LinearLayout attachLayout;
    private ViewPropertyAnimator attachButtonAnimator;
    private ImageView attachButton;
    private AiButtonDrawable aiButtonIcon;
    private ImageView aiButton;
    private ImageView richButton;
    private float attachButtonAlpha = 1.0f;
    private ImageView suggestButton;
    @Nullable
    private ImageView botButton;
    @Nullable
    private ImageView reactionsButton;
    public FrameLayout messageEditTextContainer;
    public FrameLayout textFieldContainer;
    public FrameLayout sendButtonContainer;
    private ImageView sendOutlineView;
    public RichMessageLayout.PreviewView richDraftPreview;
    private boolean richDraftActive;
    private TL_iv.RichMessage richDraftMessage;
    @Nullable
    private SendButton doneButton;
    private AnimatorSet doneButtonAnimation;
    protected View topView;
    private BotKeyboardView botKeyboardView;
    private ImageView notifyButton;
    @Nullable
    private ImageView scheduledButton;
    @Nullable
    private ImageView giftButton;
    private boolean scheduleButtonHidden;
    private AnimatorSet scheduledButtonAnimation;
    @Nullable
    private RecordCircle recordCircle;
    public ControlsView controlsView;
    private CloseProgressDrawable2 progressDrawable;
    private Paint dotPaint;
    private int searchingType;
    private Runnable focusRunnable;
    protected int animatedTop;
    @Nullable
    private ReplaceableIconDrawable botButtonDrawable;

    private CharSequence draftMessage;
    private boolean draftSearchWebpage;

    private boolean isPaste;

    private boolean destroyed;

    private MessageObject editingMessageObject;
    private boolean editingCaption;

    private TL_account.TL_businessChatLink editingBusinessLink;

    private BusinessLinkPresetMessage lastSavedBusinessLinkMessage;

    private TLRPC.ChatFull info;

    private boolean hasRecordVideo;

    private int currentPopupContentType = -1;

    private boolean silent;
    private boolean canWriteToChannel;

    private boolean smoothKeyboard;

    private boolean isPaused = true;
    private boolean recordIsCanceled;
    private boolean showKeyboardOnResume;

    private MessageObject botButtonsMessageObject;
    private TLRPC.TL_replyKeyboardMarkup botReplyMarkup;
    private int botCount;
    private boolean hasBotCommands;
    private boolean hasQuickReplies;

    private PowerManager.WakeLock wakeLock;
    private AnimatorSet runningAnimation;
    private AnimatorSet runningAnimation2;
    private AnimatorSet runningAnimationAudio;
    private AnimatorSet recordPannelAnimation;
    private int runningAnimationType;
    private int recordInterfaceState;

    private int keyboardHeight;
    private int keyboardHeightLand;
    private boolean keyboardVisible;
    private int emojiPadding;
    private boolean sendByEnter;
    private long lastTypingTimeSend;
    private float startedDraggingX = -1;
    private float distCanMove = dp(80);
    private boolean recordingAudioVideo;
    public int recordingGuid;
    private boolean forceShowSendButton;
    private boolean allowAnimatedEmoji;
    private boolean allowStickers;
    private boolean allowGifs;

    private int lastSizeChangeValue1;
    private boolean lastSizeChangeValue2;

    private int[] location = new int[2];

    private Activity parentActivity;
    /** The hints on the glass of the chat, when in one. */
    private void setHintGlass(HintView2 hint) {
        if (parentFragment != null) {
            hint.setGlass(parentFragment.getGlassHintFactory());
        }
    }

    private ChatActivity parentFragment;
    private long dialog_id;
    private boolean ignoreTextChange;
    private int innerTextChange;
    private MessageObject replyingMessageObject;
    private MessageObject replyingTopMessage;
    private ChatActivity.ReplyQuote replyingQuote;
    private MessageObject botMessageObject;
    private TLRPC.WebPage messageWebPage;
    private boolean messageWebPageSearch = true;
    private ChatActivityEnterViewDelegate delegate;
    private TrendingStickersAlert trendingStickersAlert;

    private TLRPC.TL_document audioToSend;
    private String audioToSendPath;
    private MessageObject audioToSendMessageObject;
    private VideoEditedInfo videoToSendMessageObject;

    protected boolean topViewShowed;

    private boolean needShowTopView;
    private boolean allowShowTopView;

    private MessageObject pendingMessageObject;
    private TL_keyboard.KeyboardButtonProto pendingLocationButton;

    private boolean waitingForKeyboardOpen;
    private boolean waitingForKeyboardOpenAfterAnimation;
    private boolean wasSendTyping;
    protected boolean shouldAnimateEditTextWithBounds;
    private int animatingContentType = -1;

    private boolean clearBotButtonsOnKeyboardOpen;
    private boolean expandStickersWithKeyboard;
    private float doneButtonEnabledProgress = 1f;
    @Nullable
    private Drawable doneCheckDrawable;
    boolean doneButtonEnabled = true;
    private ValueAnimator doneButtonColorAnimator;

    private Runnable openKeyboardRunnable = new Runnable() {
        @Override
        public void run() {
            if (hasBotWebView() && botCommandsMenuIsShowing() || BaseFragment.hasSheets(parentFragment)) {
                return;
            }

            if (!destroyed && messageEditText != null && waitingForKeyboardOpen && !keyboardVisible && !AndroidUtilities.usingHardwareInput && !AndroidUtilities.isInMultiwindow) {
                if (delegate != null) {
                    delegate.onKeyboardRequested();
                }
                messageEditText.requestFocus();
                AndroidUtilities.showKeyboard(messageEditText);
                AndroidUtilities.cancelRunOnUIThread(openKeyboardRunnable);
                AndroidUtilities.runOnUIThread(openKeyboardRunnable, 100);
            }
        }
    };
    private Runnable updateExpandabilityRunnable = new Runnable() {

        private int lastKnownPage = -1;

        @Override
        public void run() {
            if (emojiView != null) {
                int curPage = emojiView.getCurrentPage();
                if (curPage != lastKnownPage) {
                    lastKnownPage = curPage;
                    boolean prevOpen = stickersTabOpen;
                    stickersTabOpen = curPage == 1 || curPage == 2;
                    boolean prevOpen2 = emojiTabOpen;
                    emojiTabOpen = curPage == 0;
                    if (stickersExpanded) {
                        if (searchingType != 0) {
                            setSearchingTypeInternal(curPage == 0 ? 2 : 1, true);
                            checkStickresExpandHeight();
                        } else if (!stickersTabOpen) {
                            setStickersExpanded(false, true, false);
                        }
                    }
                    if (prevOpen != stickersTabOpen || prevOpen2 != emojiTabOpen) {
                        checkSendButton(true);
                    }
                }
            }
        }
    };

    private Property<View, Integer> roundedTranslationYProperty = new Property<View, Integer>(Integer.class, "translationY") {
        @Override
        public Integer get(View object) {
            return Math.round(object.getTranslationY());
        }

        @Override
        public void set(View object, Integer value) {
            object.setTranslationY(value);
        }
    };

    private Property<RecordCircle, Float> recordCircleScale = new Property<RecordCircle, Float>(Float.class, "scale") {
        @Override
        public Float get(RecordCircle object) {
            return object.getScale();
        }

        @Override
        public void set(RecordCircle object, Float value) {
            object.setScale(value);
        }
    };

    private Property<RecordCircle, Float> recordControlsCircleScale = new Property<RecordCircle, Float>(Float.class, "controlsScale") {
        @Override
        public Float get(RecordCircle object) {
            return object.getControlsScale();
        }

        @Override
        public void set(RecordCircle object, Float value) {
            object.setControlsScale(value);
        }
    };

    private Paint redDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean stickersTabOpen;
    private boolean emojiTabOpen;
    private boolean gifsTabOpen;
    private boolean stickersExpanded;
    private boolean closeAnimationInProgress;
    private Animator stickersExpansionAnim;
    private Animator currentResizeAnimation;
    private float stickersExpansionProgress;
    private int stickersExpandedHeight;
    private boolean stickersDragging;
    private AnimatedArrowDrawable stickersArrow;
    private boolean removeEmojiViewAfterAnimation;

    private Runnable onFinishInitCameraRunnable = new Runnable() {
        @Override
        public void run() {
            if (delegate != null) {
                delegate.needStartRecordVideo(0, true, 0, 0, 0, 0, 0);
            }
        }
    };

    private boolean recordAudioVideoRunnableStarted;
    private boolean calledRecordRunnable;
    private Runnable recordAudioVideoRunnable = new Runnable() {
        @Override
        public void run() {
            if (delegate == null || parentActivity == null) {
                return;
            }
            delegate.onPreAudioVideoRecord();
            calledRecordRunnable = true;
            recordAudioVideoRunnableStarted = false;
            if (slideText != null) {
                slideText.setAlpha(1.0f);
                slideText.setTranslationY(0);
            }
            audioToSendPath = null;
            audioToSend = null;
            if (isInVideoMode()) {
                if (Build.VERSION.SDK_INT >= 23) {
                    boolean hasAudio = parentActivity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
                    boolean hasVideo = parentActivity.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
                    if (!hasAudio || !hasVideo) {
                        String[] permissions = new String[!hasAudio && !hasVideo ? 2 : 1];
                        if (!hasAudio && !hasVideo) {
                            permissions[0] = Manifest.permission.RECORD_AUDIO;
                            permissions[1] = Manifest.permission.CAMERA;
                        } else if (!hasAudio) {
                            permissions[0] = Manifest.permission.RECORD_AUDIO;
                        } else {
                            permissions[0] = Manifest.permission.CAMERA;
                        }
                        parentActivity.requestPermissions(permissions, BasePermissionsActivity.REQUEST_CODE_VIDEO_MESSAGE);
                        return;
                    }
                }
                if (!CameraController.getInstance().isCameraInitied()) {
                    CameraController.getInstance().initCamera(onFinishInitCameraRunnable);
                } else {
                    onFinishInitCameraRunnable.run();
                }
                if (!recordingAudioVideo) {
                    recordingAudioVideo = true;
                    updateRecordInterface(RECORD_STATE_ENTER, true);
                    if (recordCircle != null) {
                        recordCircle.showWaves(false, false);
                    }
                    if (recordTimerView != null) {
                        recordTimerView.reset();
                    }
                }
            } else {
                if (Build.VERSION.SDK_INT >= 23 && parentActivity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    parentActivity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 3);
                    return;
                }
                if (dictHoldMode) { // [DICT-VOICE] the recording's UI, the dictation's microphone — no voice is recorded
                    startDictRecording();
                    return;
                }

                delegate.needStartRecordAudio(1);
                // [DICTATION] the chat's languages from the server (messages.getTranscriptionLangs) — off for now: the local
                // candidates (app, keyboard, device, phone number) are used
                // org.telegram.ui.Dictation.DictationLanguages.request(currentAccount, dialog_id);
                if (org.telegram.ui.Dictation.DictationAsr.isUsable()) { // [DICTATION] none of it without the server's models / a model here or auto-download on
                    if (org.telegram.ui.Dictation.DictationAsr.isGoogleFallback()) {
                        org.telegram.ui.Dictation.Dictation.probeSupport(getContext()); // does a recognition service work here?
                    }
                    final java.util.ArrayList<String> dictationLanguages = org.telegram.ui.Dictation.DictationLanguages.collect(getContext(), currentAccount, dialog_id);
                    final org.telegram.ui.Dictation.DictationAsr.Route asrRoute = org.telegram.ui.Dictation.DictationAsr.route(dictationLanguages, true);
                    if (asrRoute != null) {
                        // [DICTATION] tinyasr's model (recognizer + VAD) for the languages the dictation will be in
                        org.telegram.ui.Dictation.DictationAsr.ensure(asrRoute);
                        org.telegram.ui.Dictation.DictationLid.ensureForAsr(getContext()); // [DICTATION] tinylid picks its language
                    } else {
                        // [DICTATION] tinylid's weights, when the languages include a pair the speech service confuses (ru / uk…)
                        org.telegram.ui.Dictation.DictationLid.ensure(getContext(), dictationLanguages);
                    }
                }
                startedDraggingX = -1;
                TL_stories.StoryItem storyItem = delegate != null ? delegate.getReplyToStory() : null;
                MediaController.getInstance().startRecording(currentAccount, dialog_id, replyingMessageObject, getThreadMessage(), storyItem, recordingGuid, true, parentFragment != null ? parentFragment.getMessageChatSendParams() : null, getSendMonoForumPeerId(), getSendMessageSuggestionParams());
                recordingAudioVideo = true;
                updateRecordInterface(RECORD_STATE_ENTER, true);
                if (recordTimerView != null) {
                    recordTimerView.start(0);
                }
                if (recordDot != null) {
                    recordDot.enterAnimation = false;
                }
                audioVideoButtonContainer.getParent().requestDisallowInterceptTouchEvent(true);
                if (recordCircle != null) {
                    recordCircle.showWaves(true, false);
                }
            }
        }
    };

    private AnimationNotificationsLocker notificationsLocker = new AnimationNotificationsLocker();

    private class RecordDot extends View {

        private float alpha;
        private long lastUpdateTime;
        private boolean isIncr;
        boolean attachedToWindow;
        boolean playing;
        RLottieDrawable drawable;
        private boolean enterAnimation;
        private boolean externalFrameClock;
        private long externalBlinkStartMs = -1L;

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            attachedToWindow = true;
            if (playing) {
                drawable.start();
            }
            drawable.setMasterParent(this);
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            attachedToWindow = false;
            drawable.stop();
            drawable.setMasterParent(null);
        }

        public RecordDot(Context context) {
            super(context);
            int resId = R.raw.chat_audio_record_delete_2;
            drawable = new RLottieDrawable(resId, dp(28), dp(28), false, null);
            drawable.setInvalidateOnProgressSet(true);
            updateColors();
        }

        public void updateColors() {
            int dotColor = getThemedColor(Theme.key_chat_recordedVoiceDot);
            int background = getThemedColor(Theme.key_chat_messagePanelBackground);
            int greyColor = getThemedColor(Theme.key_chat_messagePanelVoiceDelete);
            redDotPaint.setColor(dotColor);
            drawable.beginApplyLayerColors();
            // [DICTATION] no red bin: the red recording dot cross-fades into a grey bin (see onDraw)
            drawable.setLayerColor("Cup Red", greyColor);
            drawable.setLayerColor("Box Red", greyColor);
            drawable.setLayerColor("Cup Grey", greyColor);
            drawable.setLayerColor("Box Grey", greyColor);
            drawable.setLayerColor("Box_Grey 2", greyColor);
            drawable.setLayerColor("Line 1", greyColor);
            drawable.setLayerColor("Line 2", greyColor);
            drawable.setLayerColor("Line 3", greyColor);
            drawable.setLayerColor("Line 1 Dup", background);
            drawable.setLayerColor("Line 2 Dup", background);
            drawable.setLayerColor("Line 3 Dup", background);
            drawable.commitApplyLayerColors();
            // [DICTATION] the lid / box keep their red in cached frames → desaturate the whole bin (grey stays grey, the
            // background-coloured line cut-outs stay background)
            final android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
            cm.setSaturation(0f);
            drawable.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
        }

        public void resetAlpha() {
            redDotPaint.setColor(getThemedColor(Theme.key_chat_recordedVoiceDot));
            alpha = 1.0f;
            lastUpdateTime = System.currentTimeMillis();
            pulseStartMs = -1L;
            externalBlinkStartMs = -1L;
            isIncr = false;
            playing = false;
            drawable.stop();
            vtMode = false; // [VOICE-TRASH]
            vtOpen = vtClose = vtSwap = 0f;
            invalidate();
        }

        // [VOICE-TRASH] ------------------------------------------- red dot → the OUTLINE bin (the preview-delete glyph)
        // The dot shrinks into the bin's centre and drains to grey while the outline bin (chat_audio_record_delete_outline,
        // same Lottie as the preview's delete) grows out of it; its lid opens (frames 0-8) and the whole bin leans toward
        // the dust, the lid closes (30-44) over the last grains, then the bin turns out as the smiley turns in.
        private boolean vtMode;
        private long vtStartMs;
        private float vtR0, vtOpen, vtClose, vtSwap;
        private static final float VT_MORPH_MS = 240f;
        private RLottieDrawable vtBin;
        private final float[] vtOut = new float[3];
        static final float VT_TILT_DEG = 12f;

        private RLottieDrawable vtBin() {
            if (vtBin == null) {
                vtBin = new RLottieDrawable(R.raw.chat_audio_record_delete_outline, dp(28), dp(28), false, null);
                vtBin.setAllowDecodeSingleFrame(true);
                vtBin.setInvalidateOnProgressSet(false); // keep the last frame while the next decodes (no blank)
                final int grey = getThemedColor(Theme.key_chat_messagePanelVoiceDelete);
                vtBin.beginApplyLayerColors();
                vtBin.setLayerColor("Cup Grey", grey);
                vtBin.setLayerColor("Box_Grey 2", grey);
                vtBin.setLayerColor("Box Grey", grey);
                vtBin.commitApplyLayerColors();
                vtBin.setMasterParent(this);
                vtBin.setProgress(0f);
            }
            return vtBin;
        }

        // [DICT-VOICE] dictation: the closed bin instead of the red dot (it's no voice recording); a tap discards once locked
        private boolean dictBin;

        void setDictBin(boolean on) {
            if (dictBin == on) return;
            dictBin = on;
            if (on) vtBin();
            invalidate();
        }

        /** warm up: decode the closed bin's first frame while recording, so the morph never waits for it */
        void prepareTrash() {
            vtBin();
        }

        void startTrashMorph() {
            final long now = android.os.SystemClock.uptimeMillis();
            final float pulse = playing || enterAnimation ? 1f : (externalFrameClock ? alpha : dotPulse(now - (pulseStartMs < 0 ? now : pulseStartMs)));
            vtR0 = dp(5) * lerp(0.85f, 1f, pulse);
            vtMode = true;
            // [DICT-VOICE] the bin is already there (no red dot to shrink into it): straight to the lid
            vtStartMs = dictBin ? now - (long) VT_MORPH_MS : now;
            vtOpen = vtClose = vtSwap = 0f;
            playing = false;
            drawable.stop();
            vtBin().setProgress(0f);
            invalidate();
        }

        /** open: 0..1 (lid opening), close: 0..1 (lid closing) */
        void setTrashLid(float open, float close) {
            vtOpen = open;
            vtClose = close;
            invalidate();
        }

        void setSwapProgress(float t) {
            vtSwap = t;
            invalidate();
        }

        /** how far the bin leans (degrees) right now — the dust's landing point follows the opening */
        float trashTiltDeg() {
            final float lean = vtOpen * (1f - Utilities.clamp(vtClose / 0.8f, 1f, 0f));
            return VT_TILT_DEG * lean * lean * (3f - 2f * lean);
        }

        /** the bin's opening (where the dust goes in), in this view's coordinates (as the preview's bin: 3 dp above centre) */
        float trashMouthY() {
            return getMeasuredHeight() / 2f - dp(3);
        }

        private void drawTrash(Canvas canvas) {
            final float t = Math.min(1f, (android.os.SystemClock.uptimeMillis() - vtStartMs) / VT_MORPH_MS);
            vtBinOut(vtSwap, vtOut);
            final float cx = getMeasuredWidth() / 2f, cy = getMeasuredHeight() / 2f;
            final RLottieDrawable bin = vtBin();
            final float frame = vtClose > 0f ? 30f + 14f * Math.min(1f, vtClose) : 8f * vtOpen;
            bin.setProgress(frame / 52f);
            bin.setBounds(0, 0, getMeasuredWidth(), getMeasuredHeight());
            canvas.save();
            canvas.scale(vtOut[1], vtOut[1], cx, cy);
            canvas.rotate(vtOut[2], cx, cy);
            canvas.rotate(trashTiltDeg(), cx, cy + dp(12)); // leans about its bottom centre, as the preview's bin
            // the dot: shrinks into the centre, drains red → grey, fades as the bin takes over
            final float drain = Math.min(1f, t * 1.8f);
            final float dotA = 1f - vtSmooth(0.25f, 0.85f, t);
            final float e = CubicBezierInterpolator.EASE_OUT.getInterpolation(t);
            if (dotA > 0f) {
                redDotPaint.setColor(ColorUtils.blendARGB(getThemedColor(Theme.key_chat_recordedVoiceDot), getThemedColor(Theme.key_chat_messagePanelVoiceDelete), drain));
                redDotPaint.setAlpha((int) (255 * dotA * vtOut[0]));
                canvas.drawCircle(cx, cy + dp(2) * e, lerp(vtR0, dp(1.5f), e), redDotPaint);
            }
            // the outline bin grows out of the dot (soft overshoot) and fades in over it
            final float binA = vtSmooth(0.05f, 0.6f, t) * vtOut[0];
            if (binA > 0f && bin.hasBitmap()) {
                final float bs = lerp(0.45f, 1f, vtOutBack(t));
                canvas.save();
                canvas.scale(bs, bs, cx, cy + dp(2));
                bin.setAlpha((int) (255 * binA));
                bin.draw(canvas);
                canvas.restore();
            }
            canvas.restore();
            if (t < 1f || !bin.hasBitmap()) invalidate();
        }

        void setExternalFrameClock(boolean enabled) {
            externalFrameClock = enabled;
            lastUpdateTime = System.currentTimeMillis();
            externalBlinkStartMs = -1L;
            invalidate();
        }

        void onExternalFrame(long durationMs) {
            if (!externalFrameClock) return;
            if (enterAnimation || externalBlinkStartMs < 0L) {
                externalBlinkStartMs = durationMs;
                alpha = 1f;
            } else if (!playing) {
                alpha = dotPulse(Math.max(0L, durationMs - externalBlinkStartMs));
            }
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            drawable.setBounds(0, 0, getMeasuredWidth(), getMeasuredHeight());
        }

        private final long DOT_PULSE_MS = 1300L;
        private long pulseStartMs = -1L;
        private final Paint dotGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        /** Calm breathing: 1 at rest, 0 at the soft low point; a smooth cosine, never a blink. */
        private float dotPulse(long elapsedMs) {
            final float ph = (elapsedMs % DOT_PULSE_MS) / (float) DOT_PULSE_MS;
            return 0.5f + 0.5f * (float) Math.cos(ph * Math.PI * 2);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (vtMode) { // [VOICE-TRASH]
                drawTrash(canvas);
                return;
            }
            if (dictBin) { // [DICT-VOICE]
                final RLottieDrawable b = vtBin();
                b.setBounds(0, 0, getMeasuredWidth(), getMeasuredHeight());
                b.setAlpha(255);
                b.draw(canvas);
                return;
            }
            if (!externalFrameClock) {
                final long now = android.os.SystemClock.uptimeMillis();
                if (enterAnimation || pulseStartMs < 0L) {
                    pulseStartMs = now;
                }
                alpha = enterAnimation || playing ? 1f : dotPulse(now - pulseStartMs);
                lastUpdateTime = now;
            }
            // [DICTATION] delete: the grey bin fades in over the first 160 ms while the red dot shrinks and fades out
            final float binK = playing ? Math.min(1f, (android.os.SystemClock.uptimeMillis() - playStartMs) / 160f) : 0f;
            if (playing) {
                drawable.setAlpha((int) (255 * binK));
                drawable.draw(canvas);
                if (binK < 1f) invalidate();
            }
            if (!playing || binK < 1f || !drawable.hasBitmap()) {
                // stays red: scale 0.85..1 and alpha 0.6..1 breathe together, a faint halo breathes with them
                final float pulse = playing ? 1f : alpha;
                final float dotK = playing && drawable.hasBitmap() ? 1f - binK : 1f;
                if (dotK <= 0f) {
                    if (!externalFrameClock) invalidate();
                    return;
                }
                canvas.save();
                final float ds = lerp(.4f, 1f, dotK);
                canvas.scale(ds, ds, getMeasuredWidth() / 2f, getMeasuredHeight() / 2f);
                final float cxDot = getMeasuredWidth() / 2f, cyDot = getMeasuredHeight() / 2f;
                final float r = dp(5) * lerp(0.85f, 1f, pulse);
                if (playing) {
                    // [DICTATION] the dot drains to the bin grey as it shrinks (no red over the grey bin)
                    redDotPaint.setColor(ColorUtils.blendARGB(getThemedColor(Theme.key_chat_recordedVoiceDot), getThemedColor(Theme.key_chat_messagePanelVoiceDelete), Math.min(1f, binK * 2.5f)));
                }
                dotGlowPaint.setColor(redDotPaint.getColor());
                dotGlowPaint.setAlpha((int) (255 * 0.16f * pulse * dotK));
                canvas.drawCircle(cxDot, cyDot, r * lerp(1.35f, 1.75f, pulse), dotGlowPaint);
                redDotPaint.setAlpha((int) (255 * lerp(0.6f, 1f, pulse) * dotK));
                canvas.drawCircle(cxDot, cyDot, r, redDotPaint);
                canvas.restore();
            }
            if (!externalFrameClock) invalidate();
        }

        private long playStartMs;

        public void playDeleteAnimation() {
            playing = true;
            playStartMs = android.os.SystemClock.uptimeMillis();
            drawable.setProgress(0);
            if (attachedToWindow) {
                drawable.start();
            }
        }
    }

    private Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Drawable micOutline;
    private Drawable cameraOutline;
    private Drawable micDrawable;
    private Drawable cameraDrawable;
    private Drawable sendDrawable;
    private RectF pauseRect = new RectF();
    private android.graphics.Rect sendRect = new Rect();
    private android.graphics.Rect rect = new Rect();

    private Drawable lockShadowDrawable;
    private final Theme.ResourcesProvider resourcesProvider;

    private final boolean isChat;

    private Runnable runEmojiPanelAnimation = new Runnable() {
        @Override
        public void run() {
            if (panelAnimation != null && !panelAnimation.isRunning()) {
                panelAnimation.start();
            }
        }
    };

    private final Property<? super View, Float> EMOJI_BUTTON_SCALE = new Property<View, Float>(Float.class, "emoji_button_scale") {
        @Override
        public Float get(View object) {
            return emojiButtonScale;
        }

        @Override
        public void set(View object, Float value) {
            emojiButtonScale = value;
            updateEmojiButtonParams();
        }
    };

    private final Property<? super View, Float> ATTACH_LAYOUT_ALPHA = new Property<View, Float>(Float.class, "attach_scale") {
        @Override
        public Float get(View object) {
            return attachLayoutAlpha;
        }

        @Override
        public void set(View object, Float value) {
            attachLayoutAlpha = value;
            updateAttachLayoutParams();
        }
    };

    private final Property<? super View, Float> EMOJI_BUTTON_ALPHA = new Property<View, Float>(Float.class, "emoji_button_alpha") {
        @Override
        public Float get(View object) {
            return emojiButtonAlpha;
        }

        @Override
        public void set(View object, Float value) {
            emojiButtonAlpha = value;
            updateEmojiButtonParams();
        }
    };

    private final Property<? super View, Float> ATTACH_LAYOUT_TRANSLATION_X = new Property<View, Float>(Float.class, "attach_layout_translation_x") {
        @Override
        public Float get(View object) {
            return attachLayoutTranslationX;
        }

        @Override
        public void set(View object, Float value) {
            attachLayoutTranslationX = value;
            updateAttachLayoutParams();
        }
    };

    private final Property<? super View, Float> MESSAGE_TEXT_TRANSLATION_X = new Property<View, Float>(Float.class, "message_text_translation_x") {
        @Override
        public Float get(View object) {
            return messageTextTranslationX;
        }

        @Override
        public void set(View object, Float value) {
            messageTextTranslationX = value;
            updateMessageTextParams();
        }
    };

    private boolean showTooltip;
    private long showTooltipStartTime;
    private float tooltipAlpha;

    public class ControlsView extends FrameLayout implements Theme.Colorable {

        private HintView2 pauseHint;
        private HintView2 onceHint;

        private Drawable tooltipBackground;
        private Drawable tooltipBackgroundArrow;
        private String tooltipMessage;
        private StaticLayout tooltipLayout;
        private float tooltipWidth;
        private TextPaint tooltipPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        Paint lockBackgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint lockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint lockOutlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Path path = new Path();
        private Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        private CaptionContainerView.PeriodDrawable periodDrawable;

        private Drawable micDrawable;
        private Drawable vidDrawable;

        @Override
        public void setAlpha(float alpha) {
            super.setAlpha(alpha);
        }

        @Override
        protected boolean onSetAlpha(int alpha) {
            return super.onSetAlpha(alpha);
        }

        private VirtualViewHelper virtualViewHelper;

        public ControlsView(Context context) {
            super(context);

            virtualViewHelper = new VirtualViewHelper(this);
            ViewCompat.setAccessibilityDelegate(this, virtualViewHelper);

            periodDrawable = new CaptionContainerView.PeriodDrawable();
            periodDrawable.setCallback(this);
            periodDrawable.setValue(1, voiceOnce, false);

            lockOutlinePaint.setStyle(Paint.Style.STROKE);
            lockOutlinePaint.setStrokeCap(Paint.Cap.ROUND);
            lockOutlinePaint.setStrokeWidth(dpf2(1.7f));

            lockShadowDrawable = getResources().getDrawable(R.drawable.lock_round_shadow);
            ThemeBind.drawableColorFilter(this, lockShadowDrawable, Theme.key_chat_messagePanelVoiceLockShadow, ChatActivityEnterView.this.resourcesProvider, PorterDuff.Mode.MULTIPLY);
            tooltipBackground = Theme.createRoundRectDrawable(dp(5), getThemedColor(Theme.key_chat_gifSaveHintBackground));

            tooltipPaint.setTextSize(dp(14));
            tooltipBackgroundArrow = ContextCompat.getDrawable(context, R.drawable.tooltip_arrow);
            tooltipMessage = getString("SlideUpToLock", R.string.SlideUpToLock);

            radiiLeft[0] = radiiLeft[1] = radiiLeft[6] = radiiLeft[7] = dp(3);
            radiiLeft[2] = radiiLeft[3] = radiiLeft[4] = radiiLeft[5] = 0;

            radiiRight[0] = radiiRight[1] = radiiRight[6] = radiiRight[7] = 0;
            radiiRight[2] = radiiRight[3] = radiiRight[4] = radiiRight[5] = dp(3);

            micDrawable = getResources().getDrawable(R.drawable.input_mic).mutate();
            vidDrawable = getResources().getDrawable(R.drawable.input_video).mutate();

            setWillNotDraw(false);
            updateColors();
        }

        public void showTooltipIfNeed() {
            if (SharedConfig.lockRecordAudioVideoHint < 3) {
                showTooltip = true;
                showTooltipStartTime = System.currentTimeMillis();
            }
        }

        public void showPauseHint() {
            if (MessagesController.getGlobalMainSettings().getInt("voicepausehint", 0) > 3) {
                return;
            }
            // [VOICE-LIVE] hidden while the live transcript is on (low contrast over its blur); the hint code stays
            if (org.telegram.ui.VoiceLive.VoiceLive.isAvailable()) return;
            hideHintView();
            pauseHint = new HintView2(getContext(), HintView2.DIRECTION_RIGHT);
            pauseHint.setJoint(1, 0);
            pauseHint.setMultilineText(true);
            pauseHint.setText(getString(R.string.VoicePauseHint));
            setHintGlass(pauseHint);
            MessagesController.getGlobalMainSettings().edit().putInt("voicepausehint", MessagesController.getGlobalMainSettings().getInt("voicepausehint", 0) + 1).apply();
            addView(pauseHint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 0, 0, 54, 58));
            final HintView2 thisHintView = pauseHint;
            pauseHint.setOnHiddenListener(() -> {
                removeView(thisHintView);
                if (pauseHint == thisHintView) {
                    pauseHint = null;
                }
            });
            pauseHint.show();
        }

        public void showOnceHint() {
            hideHintView();
            onceHint = new HintView2(getContext(), HintView2.DIRECTION_RIGHT);
            onceHint.setJoint(1, 0);
            setHintGlass(onceHint);
            onceHint.setMultilineText(true);
            int text;
            if (isInVideoMode) {
                text = voiceOnce ? R.string.VideoSetOnceHintEnabled : R.string.VideoSetOnceHint;
            } else {
                text = voiceOnce ? R.string.VoiceSetOnceHintEnabled : R.string.VoiceSetOnceHint;
            }
            onceHint.setText(AndroidUtilities.replaceTags(getString(text)));
            onceHint.setMaxWidthPx(HintView2.cutInFancyHalf(onceHint.getText(), onceHint.getTextPaint()));
            if (voiceOnce) {
                onceHint.setIcon(R.raw.fire_on);
            } else {
                MessagesController.getGlobalMainSettings().edit().putInt("voiceoncehint", MessagesController.getGlobalMainSettings().getInt("voiceoncehint", 0) + 1).apply();
            }
            addView(onceHint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 0, 0, 54, 58));
            final HintView2 thisHintView = onceHint;
            onceHint.setOnHiddenListener(() -> {
                removeView(thisHintView);
                if (onceHint == thisHintView) {
                    onceHint = null;
                }
            });
            onceHint.show();
        }

        public void hideHintView() {
            if (pauseHint != null) {
                HintView2 oldPauseHintView = pauseHint;
                oldPauseHintView.setOnHiddenListener(() -> removeView(oldPauseHintView));
                oldPauseHintView.hide();
                pauseHint = null;
            }
            if (onceHint != null) {
                HintView2 oldHintView = onceHint;
                oldHintView.setOnHiddenListener(() -> removeView(oldHintView));
                oldHintView.hide();
                onceHint = null;
            }
        }

        private int lastSize;

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int currentSize = MeasureSpec.getSize(widthMeasureSpec);
            int h = dp(194 + DEFAULT_HEIGHT + 12);
            if (lastSize != currentSize) {
                lastSize = currentSize;
                tooltipLayout = new StaticLayout(tooltipMessage, tooltipPaint, dp(220), Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, true);
                int n = tooltipLayout.getLineCount();
                tooltipWidth = 0;
                for (int i = 0; i < n; i++) {
                    float w = tooltipLayout.getLineWidth(i);
                    if (w > tooltipWidth) {
                        tooltipWidth = w;
                    }
                }
            }
//            if (tooltipLayout != null && tooltipLayout.getLineCount() > 1) {
//                h += tooltipLayout.getHeight() - tooltipLayout.getLineBottom(0);
//            }
            super.onMeasure(
                widthMeasureSpec,
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
            );
        }

        private final RectF rectF = new RectF();
        public final RectF onceRect = new RectF();

        private long lastUpdateTime;

        private final Path path2 = new Path();
        private final float[] radiiLeft = new float[8], radiiRight = new float[8];

        private AnimatedFloat hidePauseT = new AnimatedFloat(this, 0, 350, CubicBezierInterpolator.EASE_OUT_QUINT);

        @Override
        protected void onDraw(Canvas canvas) {
            ensureIslandGlass(); // [DICTATION]
            float sc;
            if (scale <= 0.5f) {
                sc = scale / 0.5f;
            } else if (scale <= 0.75f) {
                sc = 1.0f - (scale - 0.5f) / 0.25f * 0.1f;
            } else {
                sc = 0.9f + (scale - 0.75f) / 0.25f * 0.1f;
            }
            long dt = System.currentTimeMillis() - lastUpdateTime;
            lastUpdateTime = System.currentTimeMillis();

            float yAdd = 0;
            if (lockAnimatedTranslation != 10000) {
                // [DICTATION] 5 dp dead-zone (a still finger's jitter never moves / rotates the lock), then the full 57 dp travel
                final float raw = Math.max(0, startTranslation - lockAnimatedTranslation);
                final float dz = dp(5);
                yAdd = raw <= dz ? 0 : Math.round((raw - dz) * dp(57) / (float) (dp(57) - dz));
                if (yAdd > dp(57)) {
                    yAdd = dp(57);
                }
            }

            final int cx = getMeasuredWidth() - AndroidUtilities.dp2(26);
            float moveProgress = 1.0f - yAdd / dp(57);
            final float multilinTooltipOffset = getMeasuredHeight() - dp(194);

            float lockSize;
            float lockY;
            float lockTopY;
            float lockMiddleY;

            float lockRotation;
            float transformToPauseProgress = 0;
            if (sendButtonVisible) {
                lockSize = dp(36);
                lockY = dp(60) + multilinTooltipOffset + dpf2(30) * (1.0f - sc) - yAdd + dpf2(14f) * moveProgress;

                lockMiddleY = lockY + lockSize / 2f - dpf2(8) + dpf2(2);
                lockTopY =    lockY + lockSize / 2f - dpf2(16) + dpf2(2);
                float snapRotateBackProgress = moveProgress > 0.4f ? 1f : moveProgress / 0.4f;

                lockRotation = 9 * (1f - moveProgress) * (1f - snapAnimationProgress) - 15 * snapAnimationProgress * (1f - snapRotateBackProgress);

                transformToPauseProgress = moveProgress;
            } else {
                // [DICTATION] hold state: an elongated pill (64 dp at rest, was 50) that grows upwards; the lock sits near its
                // top, the ^ hint below it towards the mic. No idle bob — the chevron hints the drag.
                lockSize = dp(36) + (int) (dp(28) * moveProgress);
                lockY = dp(60) - dp(14) * moveProgress + multilinTooltipOffset + (int) (dp(30) * (1.0f - sc)) - (int) yAdd;
                lockMiddleY = lockY + lockSize / 2f - dpf2(8) + dpf2(2) + dpf2(2) * moveProgress - dpf2(10) * moveProgress;
                lockTopY =    lockY + lockSize / 2f - dpf2(16) + dpf2(2) + dpf2(2) * moveProgress - dpf2(10) * moveProgress;
                lockRotation = 9 * (1f - moveProgress);
                snapAnimationProgress = 0;
            }

            if ((showTooltip && System.currentTimeMillis() - showTooltipStartTime > 200) || tooltipAlpha != 0f) {
                if (moveProgress < 0.8f || sendButtonVisible || exitTransition != 0 || transformToSeekbar != 0) {
                    showTooltip = false;
                }
                if (showTooltip) {
                    if (tooltipAlpha != 1f) {
                        tooltipAlpha += dt / 150f;
                        if (tooltipAlpha >= 1f) {
                            tooltipAlpha = 1f;
                            SharedConfig.increaseLockRecordAudioVideoHintShowed();
                        }
                    }
                } else {
                    tooltipAlpha -= dt / 150f;
                    if (tooltipAlpha < 0) {
                        tooltipAlpha = 0f;
                    }
                }


                int alphaInt = (int) (tooltipAlpha * 255);

                tooltipBackground.setAlpha(alphaInt);
                tooltipBackgroundArrow.setAlpha(alphaInt);
                tooltipPaint.setAlpha(alphaInt);

                if (tooltipLayout != null) {
                    canvas.save();
                    rectF.set(0, 0, getMeasuredWidth(), getMeasuredHeight());
                    canvas.translate(getMeasuredWidth() - tooltipWidth - dp(44), multilinTooltipOffset + dpf2(16));
                    tooltipBackground.setBounds(
                            -dp(8), -dp(2),
                            (int) (tooltipWidth + dp(36)), (int) (tooltipLayout.getHeight() + dpf2(4))
                    );
                    tooltipBackground.draw(canvas);
                    tooltipLayout.draw(canvas);
                    canvas.restore();

                    canvas.save();
                    canvas.translate(getMeasuredWidth() - dp(26), multilinTooltipOffset + dpf2(16 + 1) + tooltipLayout.getHeight() / 2f - idleProgress * dpf2(3f));
                    path.reset();
                    path.setLastPoint(-dpf2(5), dpf2(4));
                    path.lineTo(0, 0);
                    path.lineTo(dpf2(5), dpf2(4));

                    p.setColor(Color.WHITE);
                    p.setAlpha(alphaInt);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeJoin(Paint.Join.ROUND);
                    p.setStrokeWidth(dpf2(1.5f));
                    canvas.drawPath(path, p);
                    canvas.restore();

                    canvas.save();
                    tooltipBackgroundArrow.setBounds(
                            cx - tooltipBackgroundArrow.getIntrinsicWidth() / 2, (int) (tooltipLayout.getHeight() + multilinTooltipOffset + dpf2(20)),
                            cx + tooltipBackgroundArrow.getIntrinsicWidth() / 2, (int) (tooltipLayout.getHeight() + multilinTooltipOffset + dpf2(20)) + tooltipBackgroundArrow.getIntrinsicHeight()
                    );
                    tooltipBackgroundArrow.draw(canvas);
                    canvas.restore();
                }
            }

            float progressToSeekbarStep1 = 0f;
            float progressToSeekbarStep2 = 0;
            float exitProgress2 = 0f;
            float hidePause = hidePauseT.set(isInVideoMode && millisecondsRecorded >= 59_000);

            if (transformToSeekbar != 0 && audioTimelineView != null) {
                float step1Time = 0.38f;
                float step2Time = 0.25f;

                progressToSeekbarStep1 = transformToSeekbar > step1Time ? 1f : transformToSeekbar / step1Time;
                progressToSeekbarStep2 = transformToSeekbar > step1Time + step2Time ? 1f : Math.max(0, (transformToSeekbar - step1Time) / step2Time);

                progressToSeekbarStep1 = CubicBezierInterpolator.EASE_BOTH.getInterpolation(progressToSeekbarStep1);
                progressToSeekbarStep2 = CubicBezierInterpolator.EASE_BOTH.getInterpolation(progressToSeekbarStep2);
            } else if (exitTransition != 0) {
                float step1Time = 0.6f;
                float step2Time = 0.4f;

                progressToSeekbarStep1 = exitTransition > step1Time ? 1f : exitTransition / step1Time;
                exitProgress2 = messageTransitionIsRunning ? exitTransition : Math.max(0, (exitTransition - step1Time) / step2Time);

                progressToSeekbarStep1 = CubicBezierInterpolator.EASE_BOTH.getInterpolation(progressToSeekbarStep1);
                exitProgress2 = CubicBezierInterpolator.EASE_BOTH.getInterpolation(exitProgress2);
            }

            canvas.save();
            canvas.clipRect(0, 0, getMeasuredWidth(), getMeasuredHeight() - textFieldContainer.getMeasuredHeight() + (isNewVoicePreview() ? Math.max(0, messageEditTextContainer.getMeasuredHeight() - dp(DEFAULT_HEIGHT)) : 0));
            float translation = 0;
            if (1f - controlsScale != 0) {
                translation = 1f - controlsScale;
//            } else if (progressToSeekbarStep2 != 0) {
//                translation = progressToSeekbarStep2;
            } else if (exitProgress2 != 0) {
                translation = exitProgress2;
            }
            if (slideToCancelProgress < 0.7f || canceledByGesture) {
                showTooltip = false;
                if (slideToCancelLockProgress != 0) {
                    slideToCancelLockProgress -= 0.12f;
                    if (slideToCancelLockProgress < 0) {
                        slideToCancelLockProgress = 0;
                    }
                }
            } else {
                if (slideToCancelLockProgress != 1f) {
                    slideToCancelLockProgress += 0.12f;
                    if (slideToCancelLockProgress > 1f) {
                        slideToCancelLockProgress = 1f;
                    }
                }
            }

            float maxTranslationDy = dpf2(72);
            float dy = (
                maxTranslationDy * translation
                + dpf2(24) * (progressToSeekbarStep1) * (1f - translation)
                + maxTranslationDy * (1f - slideToCancelLockProgress)
            );
            if (dy > maxTranslationDy) {
                dy = maxTranslationDy;
            }
            float s = (1f - hidePause) * controlsScale * (1f - exitProgress2) * slideToCancelLockProgress;
            canvas.scale(s, s, cx, lockMiddleY + dy);

            rectF.set(cx - dpf2(18), lockY + dy, cx + dpf2(18), lockY + dy + lockSize);

            if (useGlassDesign) { // [DICTATION] floating-pill style that reads over light bubbles too
                drawFloatPill(canvas, rectF, dpf2(18), 0, 0, 0, 1f);
            } else if (lockBackgroundDrawable != null){
                lockBackgroundDrawable.setBounds(
                        (int) (rectF.left - dpf2(3)), (int) (rectF.top - dpf2(3)),
                        (int) (rectF.right + dpf2(3)), (int) (rectF.bottom + dpf2(3))
                );
                lockBackgroundDrawable.draw(canvas);
            } else {
                lockShadowDrawable.setBounds(
                        (int) (rectF.left - dpf2(3)), (int) (rectF.top - dpf2(3)),
                        (int) (rectF.right + dpf2(3)), (int) (rectF.bottom + dpf2(3))
                );
                lockShadowDrawable.draw(canvas);
                canvas.drawRoundRect(rectF, dpf2(18), dpf2(18), lockBackgroundPaint);
            }


            pauseRect.set(rectF);
            scale(pauseRect, s);
            if (pauseHint != null) {
                pauseHint.setJointPx(0, rectF.centerY());
                pauseHint.invalidate();
            }

            rectF.set(
                cx - dpf2(6) - dpf2(2) * (1f - transformToPauseProgress),
                lockMiddleY + dy - dpf2(2) * (1f - transformToPauseProgress),
                cx + dp(6) + dpf2(2) * (1f - transformToPauseProgress),
                lockMiddleY + dy + dp(12) + dpf2(2) * (1f - transformToPauseProgress)
            );
            float lockBottom = rectF.bottom;
            float locCx = rectF.centerX();
            float locCy = rectF.centerY();
            canvas.save();

            final float transformToResume = Utilities.clamp(Math.max(transformToSeekbar, dictPausedT) * 2f, 1, 0); // [DICT-VOICE] paused: the mic
            final int wasAlpha = lockPaint.getAlpha();
            final int saveToLayer = canvas.saveLayerAlpha(
                    locCx - dp(24),
                    locCy - dp(24),
                    locCx + dp(24),
                    locCy + dp(24), (int) (wasAlpha * (1f - transformToResume)), Canvas.ALL_SAVE_FLAG);
            lockOutlinePaint.setAlpha(255);
            lockPaint.setAlpha(255);

            canvas.translate(0, dpf2(2) * (1f - moveProgress));
            canvas.rotate(lockRotation, locCx, locCy);

            // lock → pause: one eased progress drives every part of the morph.
            // The shackle sinks into the body (clipped at its top edge, fading), the keyhole closes,
            // then the body splits from the centre into the two pause bars.
            final float morph = CubicBezierInterpolator.EASE_BOTH.getInterpolation(Utilities.clamp(transformToPauseProgress, 1f, 0f));
            final float keyholeT = Utilities.clamp(morph / 0.4f, 1f, 0f);
            final float splitT = CubicBezierInterpolator.EASE_OUT.getInterpolation(Utilities.clamp((morph - 0.3f) / 0.7f, 1f, 0f));
            final float shackleAlpha = 1f - Utilities.clamp((morph - 0.15f) / 0.7f, 1f, 0f);
            if (morph < 1f && shackleAlpha > 0f) {
                AndroidUtilities.rectTmp.set(0, 0, dpf2(8), dpf2(8));
                canvas.save();
                final float clipBottom = dy + lockBottom + dpf2(2) * (1f - moveProgress);
                canvas.clipRect(0, 0, getMeasuredWidth(), transformToPauseProgress > 0 ? Math.min(clipBottom, rectF.top + dpf2(0.5f)) : clipBottom);
                // [DICTATION] the shackle lifts ~1.75 dp in sync with the lock pill's ^ (same period/phase, eased); the body stays
                final float shackleLift = dpf2(1.75f) * lockHintVis * hintEase(0);
                canvas.translate(cx - dpf2(4), rectF.top - dp(6) - lerp(dpf2(2), dpf2(1.5f), moveProgress) /* [DICTATION] was * (1 - idleProgress): shackle drifted in idle */ + dpf2(11) * morph + dpf2(2) * snapAnimationProgress - shackleLift);
                if (lockRotation > 0) {
                    canvas.rotate(lockRotation, dp(8), dp(8));
                }
                lockOutlinePaint.setAlpha((int) (255 * shackleAlpha));
                // the leg grows by the lift so the shackle never separates from the body (one clean vector)
                canvas.drawLine(dpf2(8), dpf2(4), dpf2(8), dpf2(6) + dpf2(4) * (1f - morph) + shackleLift, lockOutlinePaint);
                canvas.drawArc(AndroidUtilities.rectTmp, 0, -180, false, lockOutlinePaint);
                canvas.drawLine(
                        0, dpf2(4),
                        0, dpf2(4) + dpf2(4) * snapAnimationProgress * (1f - moveProgress), // [DICTATION] idle leg growth removed
                        lockOutlinePaint
                );
                lockOutlinePaint.setAlpha(255);
                canvas.restore();
            }

            Drawable resumeDrawable = null;
            if (transformToResume > 0) {
                resumeDrawable = isInVideoMode ? vidDrawable : micDrawable;
            }

            if (transformToPauseProgress > 0) {
                if (periodBackgroundDrawable == null) {
                    canvas.drawRoundRect(rectF, dpf2(3), dpf2(3), lockBackgroundPaint);
                }
                // the body narrows (rectF) while a gap opens from its centre; outer corners 3 → 1.5,
                // inner corners grow with the gap so the halves read as bars, never as a cut box
                final float gapHalf = dpf2(1.66f) * splitT;
                final float outerR = lerp(dpf2(3), dpf2(1.5f), morph);
                final float innerR = dpf2(1.5f) * splitT;
                path2.rewind();
                AndroidUtilities.rectTmp.set(rectF);
                AndroidUtilities.rectTmp.right = rectF.centerX() - gapHalf;
                radiiLeft[0] = radiiLeft[1] = radiiLeft[6] = radiiLeft[7] = outerR;
                radiiLeft[2] = radiiLeft[3] = radiiLeft[4] = radiiLeft[5] = innerR;
                path2.addRoundRect(AndroidUtilities.rectTmp, radiiLeft, Path.Direction.CW);
                AndroidUtilities.rectTmp.set(rectF);
                AndroidUtilities.rectTmp.left = rectF.centerX() + gapHalf;
                radiiRight[2] = radiiRight[3] = radiiRight[4] = radiiRight[5] = outerR;
                radiiRight[0] = radiiRight[1] = radiiRight[6] = radiiRight[7] = innerR;
                path2.addRoundRect(AndroidUtilities.rectTmp, radiiRight, Path.Direction.CW);
                canvas.drawPath(path2, lockPaint);
            } else {
                canvas.drawRoundRect(rectF, dpf2(3), dpf2(3), lockPaint);
            }
            // keyhole: drawn in the same transform as the body (no 2dp offset), closes before the split opens
            if (keyholeT < 1f) {
                canvas.drawCircle(rectF.centerX(), rectF.centerY(), dpf2(2) * (1f - keyholeT), lockBackgroundPaint);
            }
            lockPaint.setAlpha(wasAlpha);
            lockOutlinePaint.setAlpha(wasAlpha);
            canvas.restoreToCount(saveToLayer);

            if (resumeDrawable != null) {
                final float _s = 0.9285f;
                AndroidUtilities.rectTmp2.set(
                    (int) (rectF.centerX() - resumeDrawable.getIntrinsicWidth() / 2 * _s),
                    (int) (rectF.centerY() - resumeDrawable.getIntrinsicHeight() / 2 * _s),
                    (int) (rectF.centerX() + resumeDrawable.getIntrinsicWidth() / 2 * _s),
                    (int) (rectF.centerY() + resumeDrawable.getIntrinsicHeight() / 2 * _s)
                );
                resumeDrawable.setBounds(AndroidUtilities.rectTmp2);
                resumeDrawable.setAlpha((int) (0xFF * transformToResume));
                resumeDrawable.draw(canvas);
            }

            drawLockChevron(canvas, cx, lockY + dy, lockSize, moveProgress, s); // [DICTATION]
            canvas.restore();
            canvas.restore();

            drawDictationTarget(canvas, cx, multilinTooltipOffset, (1f - hidePause) * controlsScale * (1f - exitProgress2) * slideToCancelLockProgress, dy); // [DICTATION]

            final float cy = lerp(lockY, getMeasuredHeight() - dp(118), Math.max(exitTransition, Math.min(progressToSeekbarStep1, slideToCancelLockProgress))) + dy + dp(38) * hidePause;
            rectF.set(cx - dpf2(18), cy, cx + dpf2(18), cy + lockSize);
            onceVisible = delegate != null && delegate.onceVoiceAvailable() && !dictHoldMode; // [DICT-VOICE] text has no view-once
            if (onceVisible) {
                final float onceOffset = dpf2(12);
                rectF.set(
                    rectF.left, rectF.top - dpf2(36) - onceOffset, rectF.right, rectF.top - onceOffset
                );
                if (onceHint != null) {
                    onceHint.setJointPx(0, rectF.centerY());
                    onceHint.invalidate();
                }
                onceRect.set(rectF);
                canvas.save();
                final float s2 = controlsScale * (1f - exitTransition) * slideToCancelLockProgress * snapAnimationProgress;
                canvas.scale(s2, s2, rectF.centerX(), rectF.centerY());

                if (useGlassDesign) { // [DICTATION]
                    drawFloatPill(canvas, rectF, dpf2(18), 0, 0, 0, 1f, floatGlass(1));
                } else if (periodBackgroundDrawable != null) {
                    periodBackgroundDrawable.setBounds(
                        (int) (rectF.left - dpf2(3)), (int) (rectF.top - dpf2(3)),
                        (int) (rectF.right + dpf2(3)), (int) (rectF.bottom + dpf2(3))
                    );
                    periodBackgroundDrawable.draw(canvas);
                } else {
                    lockShadowDrawable.setBounds(
                            (int) (rectF.left - dpf2(3)), (int) (rectF.top - dpf2(3)),
                            (int) (rectF.right + dpf2(3)), (int) (rectF.bottom + dpf2(3))
                    );
                    lockShadowDrawable.draw(canvas);
                    canvas.drawRoundRect(rectF, dpf2(18), dpf2(18), lockBackgroundPaint);
                }
                periodDrawable.setBounds((int) rectF.left, (int) rectF.top, (int) rectF.right, (int) rectF.bottom);
                periodDrawable.draw(canvas);
                canvas.restore();
            }
            drawNewVoiceOverlay(canvas);
        }

        // [DICTATION] the "→A" target, diagonally up-left of the mic; appears with the lock pill, grows + fills blue when aimed at
        private final RectF dictTargetRect = new RectF();
        private boolean dictTapPressed;
        private BlurredBackgroundDrawable dictTargetGlass;
        private final Paint dictFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dictGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dictGlyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final AnimatedFloat dictShownT = new AnimatedFloat(this, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final AnimatedFloat dictHoverT = new AnimatedFloat(this, 0, 260, CubicBezierInterpolator.EASE_OUT_BACK);
        private final AnimatedFloat dictAimT = new AnimatedFloat(this, 0, 60, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final AnimatedFloat dictCommitT = new AnimatedFloat(this, 0, 180, CubicBezierInterpolator.EASE_OUT_QUINT);
        private boolean dictCommitFlash;

        /** [DICTATION] committed: the pill finishes its collapse, fills blue and folds away with the recording UI. */
        void dictCommitFlash() {
            dictCommitFlash = true;
            invalidate();
        }

        private final Path dictGlyphPath = new Path(), dictArrowPath = new Path(), hintChevronPath = new Path();
        private final Paint hintArrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final AnimatedFloat lockChevronT = new AnimatedFloat(this, 0, 220, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final AnimatedFloat dictChevronT = new AnimatedFloat(this, 0, 220, CubicBezierInterpolator.EASE_OUT_QUINT);
        /** Same family as "‹ Slide to cancel": a linear back-and-forth, 1 s each way. */
        private static final long HINT_PERIOD = 2000;
        private static final float PILL_W = 36, PILL_L = 64; // dp, both pills
        private float dictPillCx, dictPillCy; // A pill centre (this view's coords), for the rotated hit test

        /** "A" as one path around (0,0); the hint chevron = the slide-to-cancel "‹" turned to point UP (tip at 0,0). */
        private void buildDictPaths() {
            if (!dictGlyphPath.isEmpty()) return;
            // "→A" as ONE vector (the iPhone's glyph), optically centred on (0,0)
            final float ox = dpf2(0.3f);
            final float ax = ox + dpf2(3.9f), top = -dpf2(6.2f), bot = dpf2(6.2f), half = dpf2(4.6f);
            final Path p = dictGlyphPath; // the "A" (still)
            p.moveTo(ax - half, bot); p.lineTo(ax, top); p.lineTo(ax + half, bot);
            p.moveTo(ax - half * 0.6f, dpf2(2.1f)); p.lineTo(ax + half * 0.6f, dpf2(2.1f));
            final float ay = -dpf2(0.6f), arR = ox - dpf2(2.6f);
            final Path q = dictArrowPath; // the "→" (moves towards the A with the pill's chevron)
            q.moveTo(ox - dpf2(9.2f), ay); q.lineTo(arR, ay);
            // the slide-to-cancel arrowhead (4 : 5 proportions) at 80 %, pointing right — sits inside the A's height
            q.moveTo(arR - dpf2(3.2f), ay - dpf2(4f)); q.lineTo(arR, ay); q.lineTo(arR - dpf2(3.2f), ay + dpf2(4f));
            // the slide-to-cancel "‹" (arms 4 dp deep, ±5 dp wide), stored pointing UP; rotated per use
            // ONE arrow everywhere = the "‹ Slide to cancel" arrow (SlideTextView.arrowPath: 4 dp deep, ±5 dp, 1.6 dp stroke),
            // stored pointing UP (tip at 0,0) and only rotated per use (lock pill: up; →A pill: −45°, along the slide axis)
            hintChevronPath.moveTo(-dpf2(5f), dpf2(4f)); hintChevronPath.lineTo(0, 0); hintChevronPath.lineTo(dpf2(5f), dpf2(4f));
        }

        private final Paint dictRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dictShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path dictShadowPath = new Path();
        private final Matrix dictShadowMatrix = new Matrix();

        private float lockHintVis;

        private boolean isDarkUi() {
            return AndroidUtilities.computePerceivedBrightness(getThemedColor(Theme.key_windowBackgroundWhite)) < .5f;
        }

        /** 0..1 eased (ease-in-out) version of {@link #hintWave}: same period and phase — 1 when the chevron is at its top. */
        private float hintEase(long phaseOffset) {
            final float u = (hintWave(phaseOffset) + 1f) / 2f;
            return u * u * (3f - 2f * u);
        }

        /** −1..1 linear back-and-forth like the slide-to-cancel chevron. */
        private float hintWave(long phaseOffset) {
            final float t = ((System.currentTimeMillis() + phaseOffset) % HINT_PERIOD) / (float) HINT_PERIOD;
            return t < .5f ? -1f + 4f * t : 3f - 4f * t;
        }

        private void setupHintPaint(float alpha) {
            hintArrowPaint.setStyle(Paint.Style.STROKE);
            hintArrowPaint.setStrokeWidth(dpf2(1.6f)); // = slide-to-cancel arrow
            hintArrowPaint.setStrokeCap(Paint.Cap.ROUND);
            hintArrowPaint.setStrokeJoin(Paint.Join.ROUND);
            // Dark: the lock icon's grey for every hold-state element; Light unchanged
            final int c = isDarkUi() ? lockPaint.getColor() : getThemedColor(Theme.key_chat_recordTime);
            hintArrowPaint.setColor(c);
            hintArrowPaint.setAlpha((int) (Color.alpha(c) * alpha));
        }

        /** [DICTATION] ^ in the lower part of the lock pill (towards the mic), moving like "‹ Slide to cancel"; fades
         *  as the finger heads up, gone once the lock engages. */
        private void drawLockChevron(Canvas canvas, float cx, float pillTop, float pillHeight, float moveProgress, float scale) {
            final boolean show = dictationTargetAvailable() && !sendButtonVisible && !dictAiming && !canceledByGesture
                && transformToSeekbar == 0 && recordingAudioVideo;
            final float vis = lockChevronT.set(show) * Utilities.clamp((moveProgress - 0.55f) / 0.45f, 1f, 0f);
            lockHintVis = vis;
            if (vis <= 0.01f) return;
            buildDictPaths();
            setupHintPaint(vis);
            final float baseY = pillTop + pillHeight - dp(17);
            canvas.save();
            canvas.translate(Math.round(cx), baseY - dpf2(2.5f) * hintWave(0));
            canvas.drawPath(hintChevronPath, hintArrowPaint);
            canvas.restore();
            invalidate();
        }

        /** Rotated-pill hit test (the A pill's long axis runs up-left at 45°). */
        private boolean hitDictTarget(float x, float y, float slop) {
            if (dictTargetRect.isEmpty()) return false;
            final float dx = x - dictPillCx, dy = y - dictPillCy;
            final float c = (float) Math.cos(Math.PI / 4), sn = (float) Math.sin(Math.PI / 4);
            final float u = (dx + dy) * c; // along the axis (towards the mic = +)
            final float v = (dx - dy) * sn; // across
            final float hl = dp(PILL_L) / 2f - dp(PILL_W) / 2f, r = dp(PILL_W) / 2f + slop;
            final float uu = Math.max(0, Math.abs(u) - hl);
            return uu * uu + v * v <= r * r;
        }

        private void drawDictationTarget(Canvas canvas, float cx, float offset, float s, float dy) {
            // only during the UNLOCKED hold: locking, cancelling, sending or any end of recording folds it away
            final boolean avail = dictationSlideAvailable() && !canceledByGesture && transformToSeekbar == 0 && recordingAudioVideo && !sendButtonVisible;
            final float shown = dictShownT.set(avail);
            final float vis = Math.max(0f, s) * shown;
            if (vis <= 0.01f) {
                dictTargetRect.setEmpty();
                return;
            }
            buildDictPaths();
            final float hover = Math.max(dictHoverT.set(dictHover), dictCommitT.set(dictCommitFlash));
            final float aim = Math.max(dictAimT.set(dictAim), dictCommitFlash ? 1f : 0f);
            final float w = dp(PILL_W), r = w / 2f;
            // like the lock pill: it shortens towards its far ("→A") end as the finger travels, 1:1; at the commit it is a
            // round button with the A. The far end stays put; the near end (and its chevron) come towards the A.
            final float l = lerp(dp(PILL_L), w, aim);
            final float diag = dp(79);
            final float shift = (dp(PILL_L) - l) / 2f * (float) Math.sqrt(0.5); // centre moves up-left as the near end retracts
            final float tx = Math.round(cx - diag) - shift, ty = Math.round(offset + dp(170) - diag + dy) - shift;
            dictPillCx = tx;
            dictPillCy = ty;
            dictTargetRect.set(tx - l / 2f, ty - l / 2f, tx + l / 2f, ty + l / 2f);
            final float sc = (0.6f + 0.4f * vis) * (1f + 0.04f * aim + 0.08f * Math.max(0f, hover));
            canvas.save();
            // appears / hides like the lock pill: scale + fade, gathering towards the mic (pivot on the gesture axis,
            // between the pill and the mic) so it reads as folding back into it
            final float micY = offset + dp(170) + dy;
            final int dictLayer = vis < 0.999f ? canvas.saveLayerAlpha(tx - l, ty - l, cx + dp(30), micY + dp(30), (int) (255 * vis)) : -1;
            canvas.scale(sc, sc, lerp(tx, cx, 0.6f), lerp(ty, micY, 0.6f));
            final int accent = getThemedColor(Theme.key_chat_messagePanelSend);
            if (hover > 0.01f) {
                dictGlowPaint.setShader(new android.graphics.RadialGradient(tx, ty, l * 0.95f, new int[]{Theme.multAlpha(accent, .5f), Theme.multAlpha(accent, .16f), 0}, new float[]{0.3f, 0.62f, 1f}, Shader.TileMode.CLAMP));
                dictGlowPaint.setAlpha((int) (255 * Math.min(1f, hover)));
                canvas.drawCircle(tx, ty, l * 0.95f, dictGlowPaint);
            }
            // the pill: same glass / size as the lock pill, long axis along the up-left diagonal
            final boolean darkUi = AndroidUtilities.computePerceivedBrightness(getThemedColor(Theme.key_windowBackgroundWhite)) < .5f;
            // the standard island shadow (identical to the lock pill's / composer's glass: same provider colour, 1 dp blur,
            // 1/3 dp down) — drawn from the ROTATED shape but with an UNROTATED offset, so the light still comes from the top
            AndroidUtilities.rectTmp.set(tx - r, ty - l / 2f, tx + r, ty + l / 2f);
            if (useGlassDesign) drawFloatPill(canvas, AndroidUtilities.rectTmp, r, -45, tx, ty, 1f);
            final int shadowC = islandGlassApplied ? dictIslandShadowColor : (colorProvider != null ? colorProvider.getShadowColor() : 0);
            if (!useGlassDesign && Color.alpha(shadowC) > 0) {
                dictShadowPath.rewind();
                AndroidUtilities.rectTmp.set(tx - r, ty - l / 2f, tx + r, ty + l / 2f); // the visible glass shape (bounds − 3 dp padding)
                dictShadowPath.addRoundRect(AndroidUtilities.rectTmp, r, r, Path.Direction.CW);
                dictShadowMatrix.setRotate(-45, tx, ty);
                dictShadowPath.transform(dictShadowMatrix);
                dictShadowPaint.setColor(0);
                dictShadowPaint.setShadowLayer(dpf2(1), 0, dpf2(1 / 3f), shadowC);
                canvas.drawPath(dictShadowPath, dictShadowPaint);
            }
            canvas.save();
            // −45° (canvas angles are clockwise): the top end goes up-LEFT → a "\" pill along the gesture from the mic.
            // Glass (its own shadow off — drawn above), rim and hover fill are drawn inside this rotation; the hit test uses
            // the same axis.
            canvas.rotate(-45, tx, ty);
            AndroidUtilities.rectTmp.set(tx - r, ty - l / 2f, tx + r, ty + l / 2f);
            if (useGlassDesign) {
                // drawn above (drawFloatPill)
            } else if (dictTargetGlass != null) {
                dictTargetGlass.setBounds((int) (AndroidUtilities.rectTmp.left - dpf2(3)), (int) (AndroidUtilities.rectTmp.top - dpf2(3)), (int) (AndroidUtilities.rectTmp.right + dpf2(3)), (int) (AndroidUtilities.rectTmp.bottom + dpf2(3)));
                dictTargetGlass.setAlpha(255);
                dictTargetGlass.draw(canvas);
            } else {
                canvas.drawRoundRect(AndroidUtilities.rectTmp, r, r, lockBackgroundPaint);
            }
            final float fill = Utilities.clamp(hover, 1f, 0f); // blue only when hovered / committed
            if (fill > 0) {
                dictFillPaint.setColor(accent);
                dictFillPaint.setAlpha((int) (Color.alpha(accent) * fill));
                canvas.drawRoundRect(AndroidUtilities.rectTmp, r, r, dictFillPaint);
            }
            dictRimPaint.setStyle(Paint.Style.STROKE);
            dictRimPaint.setStrokeWidth(dpf2(.66f));
            dictRimPaint.setColor(darkUi ? 0x26FFFFFF : 0x1A000000);
            dictRimPaint.setAlpha((int) (Color.alpha(dictRimPaint.getColor()) * (1f - fill)));
            AndroidUtilities.rectTmp.inset(dpf2(.33f), dpf2(.33f));
            canvas.drawRoundRect(AndroidUtilities.rectTmp, r, r, dictRimPaint);
            canvas.restore();
            // axis unit vector towards the far (up-left) end
            final float ax = -(float) Math.sqrt(0.5), ay = ax;
            final float endOff = l / 2f - r; // centre of each rounded end
            // "A" upright on the far end
            dictGlyphPaint.setStyle(Paint.Style.STROKE);
            dictGlyphPaint.setStrokeWidth(dpf2(1.9f)); // reads as heavy as the lock's filled body
            dictGlyphPaint.setStrokeCap(Paint.Cap.ROUND);
            dictGlyphPaint.setStrokeJoin(Paint.Join.ROUND);
            dictGlyphPaint.setColor(ColorUtils.blendARGB(lockPaint.getColor(), 0xFFFFFFFF, fill)); // = the lock icon colour
            canvas.save();
            canvas.translate(tx + ax * (endOff - dpf2(2)), ty + ay * (endOff - dpf2(2)));
            canvas.drawPath(dictGlyphPath, dictGlyphPaint);
            // the → nudges ~1.5 dp towards the A, phase-locked to this pill's chevron (half a period after the lock's)
            final float arrowVis = dictChevronT.get() * (1f - Utilities.clamp(aim * 1.4f, 1f, 0f));
            canvas.translate(dpf2(1.5f) * arrowVis * hintEase(0), 0); // [DICTATION] same phase as every hold hint
            dictGlyphPaint.setStrokeWidth(dpf2(1.6f)); // the → at the slide-to-cancel arrow's weight
            canvas.drawPath(dictArrowPath, dictGlyphPaint);
            dictGlyphPaint.setStrokeWidth(dpf2(1.9f));
            canvas.restore();
            // the "‹" chevron on the near end, pointing up-left along the axis, half a period after the lock's
            final float chev = dictChevronT.set(!dictHover && !dictCommitFlash && recordingAudioVideo && !sendButtonVisible) * (1f - Utilities.clamp(aim * 1.4f, 1f, 0f));
            if (chev > 0.01f) {
                setupHintPaint(chev);
                final float along = -(endOff - dpf2(3)) + dpf2(2.5f) * hintWave(0); // in phase with the lock ^ and slide-to-cancel
                canvas.save();
                canvas.translate(tx + ax * along, ty + ay * along);
                canvas.rotate(-45);
                canvas.drawPath(hintChevronPath, hintArrowPaint); // [DICTATION] one chevron everywhere (= the lock pill's)
                canvas.restore();
            }
            if (dictLayer >= 0) canvas.restoreToCount(dictLayer); // the fade layer (and the scale inside it)
            canvas.restore(); // the outer save
            invalidate();
        }

        // --- New Voice: round "→A" convert-to-text button + trim time bubble ---
        private BlurredBackgroundDrawable tabsBackgroundDrawable;
        private final RectF tabsRect = new RectF();
        private final TextPaint bubblePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bubbleBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bubbleRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint toTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path bubblePath = new Path();
        private final Path bubbleTailPath = new Path();
        private final AnimatedFloat tabsShownT = new AnimatedFloat(this, 0, 380, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final AnimatedFloat tabSelectT = new AnimatedFloat(this, 0, 300, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final AnimatedFloat tabPressT = new AnimatedFloat(this, 0, 180, CubicBezierInterpolator.EASE_OUT_QUINT);
        private int tabPressed = -1;
        private final int[] tmpLoc1 = new int[2], tmpLoc2 = new int[2];

        private static final boolean RECORDED_VOICE_TO_TEXT = false; // [DICTATION]

        private void drawNewVoiceOverlay(Canvas canvas) {
            // [DICTATION] scope: converting an already-recorded voice message to text is not part of the product — the
            // "→A" (voice → text) tab on the recorded strip is disabled; live dictation starts from the hold / lock gesture.
            final boolean show = RECORDED_VOICE_TO_TEXT && newVoiceActive && audioToSend != null && recordedAudioPanel != null && recordedAudioPanel.getVisibility() == VISIBLE && transformToSeekbar > 0.55f && !recordIsCanceled
                && !pauseRect.isEmpty() && (audioTimelineView == null || !audioTimelineView.isVacuuming());
            final float shown = tabsShownT.set(show);
            final float sel = tabSelectT.set(voiceTextMode);
            final float press = tabPressT.set(tabPressed >= 0);
            if (shown > 0 && !pauseRect.isEmpty()) {
                // mirror of the resume (mic) button on the left edge
                final float w = pauseRect.width();
                final float left = getMeasuredWidth() - pauseRect.right;
                tabsRect.set(left, pauseRect.top, left + w, pauseRect.bottom);
                final float s = lerp(0.6f, 1f, shown) * (1f - 0.06f * press);
                canvas.save();
                canvas.scale(s, s, tabsRect.centerX(), tabsRect.centerY());
                final int alpha = (int) (0xFF * shown);
                if (tabsBackgroundDrawable != null) {
                    tabsBackgroundDrawable.setBounds((int) (tabsRect.left - dpf2(3)), (int) (tabsRect.top - dpf2(3)), (int) (tabsRect.right + dpf2(3)), (int) (tabsRect.bottom + dpf2(3)));
                    tabsBackgroundDrawable.setAlpha(alpha);
                    tabsBackgroundDrawable.draw(canvas);
                } else {
                    final int was = lockBackgroundPaint.getAlpha();
                    lockBackgroundPaint.setAlpha((int) (was * shown));
                    canvas.drawRoundRect(tabsRect, tabsRect.width() / 2f, tabsRect.width() / 2f, lockBackgroundPaint);
                    lockBackgroundPaint.setAlpha(was);
                }
                final float cx = tabsRect.centerX(), cy = tabsRect.centerY();
                // "→A" (voice → text); in text mode the button turns into a mic (back to voice)
                if (sel < 1f) {
                    toTextPaint.setStyle(Paint.Style.STROKE);
                    toTextPaint.setStrokeWidth(dpf2(1.66f));
                    toTextPaint.setStrokeCap(Paint.Cap.ROUND);
                    toTextPaint.setStrokeJoin(Paint.Join.ROUND);
                    toTextPaint.setColor(lockPaint.getColor());
                    toTextPaint.setAlpha((int) (Color.alpha(lockPaint.getColor()) * shown * (1f - sel)));
                    canvas.save();
                    final float gs = lerp(1f, 0.6f, sel);
                    canvas.scale(gs, gs, cx, cy);
                    final float ax = cx + dpf2(3.6f), top = cy - dpf2(5.85f), bot = cy + dpf2(5.85f), half = dpf2(4.3f);
                    canvas.drawLine(ax - half, bot, ax, top, toTextPaint);
                    canvas.drawLine(ax, top, ax + half, bot, toTextPaint);
                    canvas.drawLine(ax - half * 0.6f, cy + dpf2(1.9f), ax + half * 0.6f, cy + dpf2(1.9f), toTextPaint);
                    final float ay = cy - dpf2(0.6f), arR = cx - dpf2(2.6f);
                    canvas.drawLine(cx - dpf2(9.4f), ay, arR, ay, toTextPaint);
                    canvas.drawLine(arR - dpf2(2.6f), ay - dpf2(2.6f), arR, ay, toTextPaint);
                    canvas.drawLine(arR - dpf2(2.6f), ay + dpf2(2.6f), arR, ay, toTextPaint);
                    canvas.restore();
                }
                if (sel > 0f) {
                    final float gs = lerp(0.6f, 1f, sel) * 0.9285f;
                    final int iw = (int) (micDrawable.getIntrinsicWidth() / 2f * gs), ih = (int) (micDrawable.getIntrinsicHeight() / 2f * gs);
                    micDrawable.setBounds((int) cx - iw, (int) cy - ih, (int) cx + iw, (int) cy + ih);
                    micDrawable.setAlpha((int) (0xFF * shown * sel));
                    micDrawable.draw(canvas);
                    micDrawable.setAlpha(0xFF);
                }
                canvas.restore();
            } else {
                tabsRect.setEmpty();
            }

            // trim time bubble: the part above the input container is drawn here, the rest by the
            // enter view itself (the input container paints over this view below its top edge)
            getLocationInWindow(tmpLoc2);
            ChatActivityEnterView.this.getLocationInWindow(tmpLoc1);
            drawNewVoiceTrimBubble(this, canvas, tmpLoc2[0], tmpLoc2[1], -100000, tmpLoc1[1]);
        }

        private int hitTab(float x, float y) {
            if (tabsRect.isEmpty() || tabsShownT.get() < 0.8f) return -1;
            AndroidUtilities.rectTmp.set(tabsRect);
            AndroidUtilities.rectTmp.inset(-dp(6), -dp(6));
            return AndroidUtilities.rectTmp.contains(x, y) ? 0 : -1;
        }

        @Override
        protected boolean dispatchHoverEvent(MotionEvent event) {
            return super.dispatchHoverEvent(event) || virtualViewHelper.dispatchHoverEvent(event);
        }

        private BlurredBackgroundColorProviderThemed colorProvider;
        private boolean useGlassDesign;
        private BlurredBackgroundDrawable lockBackgroundDrawable;
        private BlurredBackgroundDrawable periodBackgroundDrawable;

        public void setBlurredBackgroundFactory(BlurredBackgroundDrawableViewFactory factory) {
            useGlassDesign = true;
            newVoiceGlassFactory = factory;

            if (colorProvider == null) {
                colorProvider = new BlurredBackgroundColorProviderThemed(resourcesProvider, Theme.key_chat_messagePanelVoiceLockBackground);
            }

            lockBackgroundDrawable = factory.create(this, colorProvider);
            lockBackgroundDrawable.setRadius(dp(18));
            lockBackgroundDrawable.setPadding(dp(3));

            periodBackgroundDrawable = factory.create(this, colorProvider);
            periodBackgroundDrawable.setRadius(dp(18));
            periodBackgroundDrawable.setPadding(dp(3));

            tabsBackgroundDrawable = factory.create(this, colorProvider);
            tabsBackgroundDrawable.setRadius(dp(18));
            tabsBackgroundDrawable.setPadding(dp(3));

            dictTargetGlass = factory.create(this, colorProvider); // [DICTATION]
            dictTargetGlass.setRadius(dp(18)); // = lock pill
            dictTargetGlass.setShadowAlpha(0f); // its shadow is drawn unrotated by drawDictationTarget
            dictTargetGlass.setPadding(dp(3));
            islandGlassApplied = false;

            updateColors();
        }

        /** [DICTATION] the hold-state pills (lock / pause / once / "→A") use the composer island's own glass (same fill,
         *  rim and shadow) — the voice-lock provider was near-white glass that vanished over light bubbles. */
        private boolean islandGlassApplied;

        private void ensureIslandGlass() {
            if (islandGlassApplied || newVoiceGlassFactory == null) return;
            final org.telegram.ui.Components.chat.ChatInputViewsContainer c = findInputViewsContainer();
            if (c == null || c.blurredBackgroundDrawable == null || c.blurredBackgroundDrawable.getColorProvider() == null) return;
            final org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider p = c.blurredBackgroundDrawable.getColorProvider();
            lockBackgroundDrawable = newVoiceGlassFactory.create(this, p);
            lockBackgroundDrawable.setRadius(dp(18));
            lockBackgroundDrawable.setPadding(dp(3));
            lockBackgroundDrawable.setShadowAlpha(0f);
            periodBackgroundDrawable = newVoiceGlassFactory.create(this, p);
            periodBackgroundDrawable.setRadius(dp(18));
            periodBackgroundDrawable.setPadding(dp(3));
            periodBackgroundDrawable.setShadowAlpha(0f);
            dictTargetGlass = newVoiceGlassFactory.create(this, p);
            dictTargetGlass.setRadius(0);
            dictTargetGlass.setShadowAlpha(0f);
            dictTargetGlass.setPadding(dp(3));
            dictIslandShadowColor = p.getShadowColor();
            islandGlassApplied = true;
        }

        private int dictIslandShadowColor;

        private final Paint floatFill = new Paint(Paint.ANTI_ALIAS_FLAG), floatRim = new Paint(Paint.ANTI_ALIAS_FLAG),
            floatShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path floatPath = new Path();
        private final Matrix floatMatrix = new Matrix();

        /** [DICTATION] the hold-state pills (lock / pause / once / "→A"): a solid, slightly grey pill with a hairline rim
         *  and a soft shadow (light from the top — the offset is never rotated), so they read over white / green bubbles
         *  and the wallpaper alike. {@code rotation} rotates the SHAPE about (px, py). */
        private void drawFloatPill(Canvas canvas, RectF shape, float radius, float rotation, float px, float py, float alpha) {
            drawFloatPill(canvas, shape, radius, rotation, px, py, alpha, floatGlass(rotation != 0 ? 2 : 0));
        }

        /** Real glass: the blur3 backdrop (screen space, never rotated) clipped by the — possibly rotated — pill path, a
         *  light tint so it reads over white / green bubbles, a hairline rim and a soft top-lit shadow. */
        private void drawFloatPill(Canvas canvas, RectF shape, float radius, float rotation, float px, float py, float alpha, BlurredBackgroundDrawable glass) {
            final boolean dark = AndroidUtilities.computePerceivedBrightness(getThemedColor(Theme.key_windowBackgroundWhite)) < .5f;
            floatPath.rewind();
            floatPath.addRoundRect(shape, radius, radius, Path.Direction.CW);
            if (rotation != 0) {
                floatMatrix.setRotate(rotation, px, py);
                floatPath.transform(floatMatrix);
            }
            // 1. shadow only (outside the shape), so the glass inside stays see-through
            canvas.save();
            if (Build.VERSION.SDK_INT >= 26) canvas.clipOutPath(floatPath); else canvas.clipPath(floatPath, android.graphics.Region.Op.DIFFERENCE);
            floatShadow.setColor(0xFF000000);
            if (voiceLive != null && voiceLive.isLive()) {
                // [VOICE-LIVE] user 11-13: over the transcript's frost no wide shadow — a neat thin dark outline instead
                floatShadow.setShadowLayer(dpf2(1.2f), 0, 0, Theme.multAlpha(0xFF000000, (dark ? .36f : .12f) * alpha)); // user 11-13: softer
            } else {
                floatShadow.setShadowLayer(dpf2(8), 0, dpf2(2), Theme.multAlpha(0xFF000000, (dark ? .40f : .16f) * alpha));
            }
            canvas.drawPath(floatPath, floatShadow);
            canvas.restore();
            // 2. backdrop blur through the shape (bounds = the shape's screen-space box; the clip does the shape)
            canvas.save();
            canvas.clipPath(floatPath);
            if (glass != null) {
                floatPath.computeBounds(floatBounds, true);
                glass.setBounds((int) floatBounds.left - dp(3), (int) floatBounds.top - dp(3), (int) floatBounds.right + dp(3), (int) floatBounds.bottom + dp(3));
                glass.setAlpha((int) (255 * alpha));
                glass.draw(canvas);
            }
            // 3. light tint over the blur: still reads over white / green bubbles
            floatFill.setColor(dark ? 0x8C262A30 : 0xC4FFFFFF); // Light: ~77 % white over the blur — separates from wallpaper and bubbles
            floatFill.setAlpha((int) (Color.alpha(floatFill.getColor()) * alpha));
            canvas.drawPaint(floatFill);
            canvas.restore();
            // 4. hairline rim
            floatRim.setStyle(Paint.Style.STROKE);
            floatRim.setStrokeWidth(Math.max(1f, dpf2(.5f)));
            floatRim.setColor(dark ? 0x24FFFFFF : 0x17000000);
            floatRim.setAlpha((int) (Color.alpha(floatRim.getColor()) * alpha));
            canvas.drawPath(floatPath, floatRim);
        }

        private final RectF floatBounds = new RectF();

        // [DICTATION] the hold pills' backdrop: pure blur (a colourless provider — the composer island's provider paints
        // a near-opaque fill that hid the blur); the tint + rim + shadow are drawn by drawFloatPill
        private final BlurredBackgroundDrawable[] floatGlass = new BlurredBackgroundDrawable[3]; // lock, pause, →A
        private final org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider floatGlassColors = new org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider() {
            @Override public int getShadowColor() { return 0; }
            @Override public int getBackgroundColor() { return 0; }
            @Override public int getStrokeColorTop() { return 0; }
            @Override public int getStrokeColorBottom() { return 0; }
        };

        private BlurredBackgroundDrawable floatGlass(int i) {
            if (newVoiceGlassFactory == null) return null;
            if (floatGlass[i] == null) {
                floatGlass[i] = newVoiceGlassFactory.create(this, floatGlassColors);
                floatGlass[i].setRadius(0);
                floatGlass[i].setShadowAlpha(0f);
            }
            return floatGlass[i];
        }

        @Override
        public void updateColors() {
            if (periodDrawable == null || tooltipPaint == null || micDrawable == null || vidDrawable == null) {
                return;
            }
            if (colorProvider != null) {
                colorProvider.updateColors();
            }
            if (lockBackgroundDrawable != null) {
                lockBackgroundDrawable.updateColors();
            }
            if (periodBackgroundDrawable != null) {
                periodBackgroundDrawable.updateColors();
            }
            if (tabsBackgroundDrawable != null) {
                tabsBackgroundDrawable.updateColors();
            }
            if (dictTargetGlass != null) { // [DICTATION]
                dictTargetGlass.updateColors();
            }

            periodDrawable.updateColors(
                getThemedColor(useGlassDesign ? Theme.key_glass_defaultIcon : Theme.key_chat_messagePanelVoiceLock),
                getThemedColor(Theme.key_chat_messagePanelVoiceBackground),
                0xFFFFFFFF
            );

            tooltipPaint.setColor(getThemedColor(Theme.key_chat_gifSaveHintText));
            if (tooltipBackground != null) {
                Theme.setDrawableColor(tooltipBackground, getThemedColor(Theme.key_chat_gifSaveHintBackground));
            } else {
                tooltipBackground = Theme.createRoundRectDrawable(dp(5), getThemedColor(Theme.key_chat_gifSaveHintBackground));
            }
            final int tooltipArrowColor = getThemedColor(Theme.key_chat_gifSaveHintBackground);
            if (tooltipBackgroundArrow != null && tooltipArrowColor != lastTooltipArrowColor) {
                lastTooltipArrowColor = tooltipArrowColor;
                tooltipBackgroundArrow.setColorFilter(new PorterDuffColorFilter(tooltipArrowColor, PorterDuff.Mode.SRC_IN));
            }

            lockBackgroundPaint.setColor(getThemedColor(Theme.key_chat_messagePanelVoiceLockBackground));
            lockPaint.setColor(getThemedColor(useGlassDesign ? Theme.key_glass_defaultIcon : Theme.key_chat_messagePanelVoiceLock));
            lockOutlinePaint.setColor(getThemedColor(useGlassDesign ? Theme.key_glass_defaultIcon : Theme.key_chat_messagePanelVoiceLock));

            final int lockIconColor = getThemedColor(useGlassDesign ? Theme.key_glass_defaultIcon : Theme.key_chat_messagePanelVoiceLock);
            if (!lockIconColorApplied || lockIconColor != lastLockIconColor) {
                lockIconColorApplied = true;
                lastLockIconColor = lockIconColor;
                micDrawable.setColorFilter(new PorterDuffColorFilter(lockIconColor, PorterDuff.Mode.SRC_IN));
                vidDrawable.setColorFilter(new PorterDuffColorFilter(lockIconColor, PorterDuff.Mode.SRC_IN));
            }
        }

        private int lastTooltipArrowColor, lastLockIconColor;
        private boolean lockIconColorApplied;

        private void scale(RectF rect, float s) {
            final float cx = rect.centerX(), cy = rect.centerY();
            rect.left = lerp(cx, rect.left, s);
            rect.right = lerp(cx, rect.right, s);
            rect.top = lerp(cy, rect.top, s);
            rect.bottom = lerp(cy, rect.bottom, s);
        }

        private boolean oncePressed;
        private boolean pausePressed;

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            final int x = (int) event.getX();
            final int y = (int) event.getY();

            // [DICTATION] while locked, tapping the "→A" target switches the recording to dictation
            // [DICTATION] (disabled by design: locking a recording hides the A pill — no tap-to-dictate while locked)
            if (false && (sendButtonVisible && !dictTargetRect.isEmpty() || dictTapPressed)) {
                final int a = event.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN && hitDictTarget(x, y, dp(8))) {
                    dictTapPressed = true;
                    dictHover = true;
                    invalidate();
                    return true;
                } else if (dictTapPressed) {
                    if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                        dictTapPressed = false;
                        dictHover = false;
                        invalidate();
                        if (a == MotionEvent.ACTION_UP && hitDictTarget(x, y, dp(8))) {
                            startDictationFromRecording();
                        }
                    }
                    return true;
                }
            }

            if (newVoiceActive) {
                final int a = event.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    tabPressed = hitTab(x, y);
                    if (tabPressed >= 0) {
                        invalidate();
                        return true;
                    }
                } else if (tabPressed >= 0) {
                    if (a == MotionEvent.ACTION_UP) {
                        final int t = hitTab(x, y);
                        if (t >= 0) {
                            setVoiceTextMode(!voiceTextMode, true);
                            try {
                                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                            } catch (Exception ignore) {}
                        }
                        tabPressed = -1;
                        invalidate();
                    } else if (a == MotionEvent.ACTION_CANCEL) {
                        tabPressed = -1;
                        invalidate();
                    }
                    return true;
                }
            }
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                if (sendButtonVisible) {
                    // [DICTATION] the whole visual pill + 10 dp slop is the pause target, and it consumes the touch, so a tap
                    // on it never falls through to the message list underneath
                    AndroidUtilities.rectTmp.set(pauseRect);
                    AndroidUtilities.rectTmp.inset(-dp(10), -dp(10));
                    pausePressed = !pauseRect.isEmpty() && AndroidUtilities.rectTmp.contains(x, y);
                }
                if (onceVisible && (recordCircle != null && snapAnimationProgress > .1f)) {
                    oncePressed = onceRect.contains(x, y);
                }
            } else if (event.getAction() == MotionEvent.ACTION_UP) {
                AndroidUtilities.rectTmp.set(pauseRect);
                AndroidUtilities.rectTmp.inset(-dp(10), -dp(10));
                if (pausePressed && AndroidUtilities.rectTmp.contains(x, y)) {
                    if (dictHoldMode && !isInVideoMode()) { // [DICT-VOICE] ⏸ / 🎤: listening stops / goes on, the recording UI stays
                        pausePressed = oncePressed = false;
                        dictTogglePause();
                        return true;
                    }
                    if (isInVideoMode()) {
                        if (slideText != null) {
                            slideText.setEnabled(false);
                        }
                        delegate.toggleVideoRecordingPause();
                    } else {
                        final Runnable resume = () -> {
                            if (!MediaController.getInstance().isRecordingPaused()) {
                                MessagesController.getGlobalMainSettings().edit().putInt("voicepausehint", 3).apply();
                            }
                            if (sendButtonVisible) {
                                calledRecordRunnable = true;
                            }
                            MediaController.getInstance().toggleRecordingPause(voiceOnce);
                            delegate.needStartRecordAudio(0);
                            if (slideText != null) {
                                slideText.setEnabled(false);
                            }
                        };
                        if (pauseHint != null && pauseHint.shown()) {
                            hideHintView();
                        }
                        if (newVoiceActive) {
                            setVoiceTextMode(false, false);
                            cancelVoiceTranscription();
                            setNewVoiceIslands(false, true);
                        }
                        if (audioTimelineView != null) {
                            audioTimelineView.setPlaying(false);
                        }
                        if (MediaController.getInstance().isRecordingPaused() && (audioTimelineView.getAudioLeft() > 0.01f || audioTimelineView.getAudioRight() < 0.99f)) {
                            final Runnable trim = () -> {
                                millisecondsRecorded = audioTimelineView.getAudioRightMs() - audioTimelineView.getAudioLeftMs();
                                MediaController.getInstance().trimCurrentRecording(audioTimelineView.getAudioLeftMs(), audioTimelineView.getAudioRightMs(), resume);
                            };
                            if (MessagesController.getGlobalMainSettings().getBoolean("trimvoicehint", true)) {
                                new AlertDialog.Builder(getContext(), resourcesProvider)
                                    .setTitle(getString(R.string.RecordingTrimTitle))
                                    .setMessage(getString(R.string.RecordingTrimText))
                                    .setPositiveButton(getString(R.string.OK), (di, w) -> {
                                        trim.run();
                                        MessagesController.getGlobalMainSettings().edit().putBoolean("trimvoicehint", false).apply();
                                    })
                                    .setNegativeButton(getString(R.string.Cancel), null)
                                    .show();
                            } else {
                                trim.run();
                            }
                        } else {
                            resume.run();
                        }
                    }
                    pausePressed = oncePressed = false;
                    return true;
                } else if (oncePressed && onceRect.contains(x, y)) {
                    voiceOnce = !voiceOnce;
                    periodDrawable.setValue(1, voiceOnce, true);
                    MediaDataController.getInstance(currentAccount).toggleDraftVoiceOnce(dialog_id, parentFragment != null && parentFragment.isTopic ? parentFragment.getTopicId() : 0, voiceOnce);
                    if (voiceOnce) {
                        showOnceHint();
                    } else {
                        hideHintView();
                    }
                    invalidate();
                    pausePressed = oncePressed = false;
                    return true;
                }
                pausePressed = oncePressed = false;
            } else if (event.getAction() == MotionEvent.ACTION_CANCEL) {
                pausePressed = oncePressed = false;
            }
            return pausePressed || oncePressed;
        }

        @Override
        protected boolean verifyDrawable(@NonNull Drawable who) {
            return who == periodDrawable || super.verifyDrawable(who);
        }


        private class VirtualViewHelper extends ExploreByTouchHelper {

            public VirtualViewHelper(@NonNull View host) {
                super(host);
            }

            @Override
            protected int getVirtualViewAt(float x, float y) {
                if (sendButtonVisible && recordCircle != null && pauseRect.contains(x, y)) {
                    return 2;
                }
                if (onceVisible && (recordCircle != null && snapAnimationProgress > .1f) && onceRect.contains(x, y)) {
                    return 4;
                }
                return HOST_ID;
            }

            @Override
            protected void getVisibleVirtualViews(List<Integer> list) {
                if (sendButtonVisible) {
                    list.add(2);
                }
                if (onceVisible && (recordCircle != null && snapAnimationProgress > .1f)) {
                    list.add(4);
                }
            }

            @Override
            protected void onPopulateNodeForVirtualView(int id, @NonNull AccessibilityNodeInfoCompat info) {
                if (id == 2) {
                    rect.set((int) pauseRect.left, (int) pauseRect.top, (int) pauseRect.right, (int) pauseRect.bottom);
                    info.setBoundsInParent(rect);
                    info.setText(getString(transformToSeekbar > .5f ? R.string.AccActionResume : R.string.AccActionPause));
                } else if (id == 4) {
                    rect.set((int) onceRect.left, (int) onceRect.top, (int) onceRect.right, (int) onceRect.bottom);
                    info.setBoundsInParent(rect);
                    info.setText(getString(voiceOnce ? R.string.AccActionOnceDeactivate : R.string.AccActionOnceActivate));
                }
            }

            @Override
            protected boolean onPerformActionForVirtualView(int id, int action, @Nullable Bundle args) {
                return true;
            }
        }
    }

    private float scale;
    private float controlsScale;
    private float slideToCancelProgress;
    private float startTranslation;
    private float lockAnimatedTranslation;
    private float exitTransition;
    private float snapAnimationProgress;
    float idleProgress;
    private float transformToSeekbar;
    private float progressToSeekbarStep1, progressToSeekbarStep2;
    private float slideToCancelLockProgress;
    private boolean canceledByGesture;
    private boolean sendButtonVisible;
    private int slideDelta;

    @Keep
    public float getExitTransition() {
        return exitTransition;
    }

    @Keep
    public void setExitTransition(float value) {
        exitTransition = value;
        if (recordCircle != null) {
            recordCircle.invalidate();
        }
    }

    @Keep
    public float getSlideToCancelProgress() {
        return slideToCancelProgress;
    }

    @Keep
    public void setSlideToCancelProgress(float value) {
        slideToCancelProgress = value;
        float distance = getMeasuredWidth() * 0.35f;
        if (distance > dp(140)) {
            distance = dp(140);
        }
        slideDelta = (int) (-distance * (1f - slideToCancelProgress));
        if (recordCircle != null) {
            recordCircle.invalidate();
        }
    }

    @Keep
    public float getLockAnimatedTranslation() {
        return lockAnimatedTranslation;
    }
    @Keep
    public void setLockAnimatedTranslation(float value) {
        lockAnimatedTranslation = value;
        if (recordCircle != null) {
            recordCircle.invalidate();
        }
    }

    @Keep
    public void setSnapAnimationProgress(float value) {
        snapAnimationProgress = value;
        invalidate();
    }

    public boolean seekbarVisible() {
        return !recordIsCanceled && transformToSeekbar > 0;
    }

    public class RecordCircle extends View {

        private float amplitude;
        private float animateToAmplitude;
        private float animateAmplitudeDiff;
        private long lastUpdateTime;
        private boolean pressed;
        public float progressToSeekbarStep3;
        private float progressToSendButton;

        public float iconScale;

        BlobDrawable tinyWaveDrawable = new BlobDrawable(11, LiteMode.FLAGS_CHAT);
        BlobDrawable bigWaveDrawable = new BlobDrawable(12, LiteMode.FLAGS_CHAT);

        private float circleRadius = dpf2(41);
        private float circleRadiusAmplitude = dp(30);
        RectF rectF = new RectF();

        boolean incIdle;

        private VirtualViewHelper virtualViewHelper;

        private int paintAlpha;
        private float touchSlop;

        private float lastMovingX;
        private float lastMovingY;

        private float wavesEnterAnimation = 0f;
        private boolean showWaves = true;

        public float drawingCx, drawingCy, drawingCircleRadius;

        public boolean voiceEnterTransitionInProgress;
        public boolean skipDraw;
        public boolean vtDustMode; // [VOICE-TRASH] the button has crumbled: draw only its dust
        private int lastSize;

        public RecordCircle(Context context) {
            super(context);

            virtualViewHelper = new VirtualViewHelper(this);
            ViewCompat.setAccessibilityDelegate(this, virtualViewHelper);

            tinyWaveDrawable.minRadius = dp(47);
            tinyWaveDrawable.maxRadius = dp(55);
            tinyWaveDrawable.generateBlob();

            bigWaveDrawable.minRadius = dp(47);
            bigWaveDrawable.maxRadius = dp(55);
            bigWaveDrawable.generateBlob();
            iconScale = 1f;

            final ViewConfiguration vc = ViewConfiguration.get(context);
            touchSlop = vc.getScaledTouchSlop();
            touchSlop *= touchSlop;

            updateColors();
        }

        private void checkDrawables() {
            if (micDrawable != null) {
                return;
            }
            micDrawable = getResources().getDrawable(R.drawable.input_mic_pressed).mutate();
            ThemeBind.drawableColorFilter(this, micDrawable, Theme.key_chat_messagePanelVoicePressed, ChatActivityEnterView.this.resourcesProvider, PorterDuff.Mode.MULTIPLY);

            cameraDrawable = getResources().getDrawable(R.drawable.input_video_pressed).mutate();
            ThemeBind.drawableColorFilter(this, cameraDrawable, Theme.key_chat_messagePanelVoicePressed, ChatActivityEnterView.this.resourcesProvider, PorterDuff.Mode.MULTIPLY);

            sendDrawable = getResources().getDrawable(R.drawable.send_plane_24).mutate(); // [DICTATION] = the native send button's glyph
            ThemeBind.drawableColorFilter(this, sendDrawable, Theme.key_chat_messagePanelVoicePressed, ChatActivityEnterView.this.resourcesProvider, PorterDuff.Mode.MULTIPLY);

            micOutline = getResources().getDrawable(R.drawable.input_mic).mutate();
            ThemeBind.drawableColorFilter(this, micOutline, Theme.key_glass_defaultIcon, ChatActivityEnterView.this.resourcesProvider, PorterDuff.Mode.MULTIPLY);

            cameraOutline = getResources().getDrawable(R.drawable.input_video).mutate();
            ThemeBind.drawableColorFilter(this, cameraOutline, Theme.key_glass_defaultIcon, ChatActivityEnterView.this.resourcesProvider, PorterDuff.Mode.MULTIPLY);
        }

        public void setAmplitude(double value) {
            bigWaveDrawable.setValue((float) (Math.min(WaveDrawable.MAX_AMPLITUDE, value) / WaveDrawable.MAX_AMPLITUDE), true);
            tinyWaveDrawable.setValue((float) (Math.min(WaveDrawable.MAX_AMPLITUDE, value) / WaveDrawable.MAX_AMPLITUDE), false);

            animateToAmplitude = (float) (Math.min(WaveDrawable.MAX_AMPLITUDE, value) / WaveDrawable.MAX_AMPLITUDE);
            animateAmplitudeDiff = (animateToAmplitude - amplitude) / (100 + 500.0f * WaveDrawable.animationSpeedCircle);

            invalidate();
        }

        public float getScale() {
            return scale;
        }

        @Keep
        public void setScale(float value) {
            scale = value;
            invalidate();
        }

        public float getControlsScale() {
            return controlsScale;
        }

        @Keep
        public void setControlsScale(float value) {
            controlsScale = value;
            if (controlsView != null) {
                controlsView.invalidate();
            }
        }

        public boolean isSendButtonVisible() {
            return sendButtonVisible;
        }

        public void setSendButtonInvisible() {
            sendButtonVisible = false;
            invalidate();
            if (controlsView != null) {
                controlsView.invalidate();
            }
        }

        public void resetLockTranslation(boolean toLock) {
            vtDustMode = false; // [VOICE-TRASH]
            if (!toLock) {
                sendButtonVisible = false;
                lockAnimatedTranslation = -1;
                startTranslation = -1;
                slideToCancelProgress = 1f;
                slideToCancelLockProgress = 1f;
                snapAnimationProgress = 0;
                controlsScale = 0f;
            }
            invalidate();
            transformToSeekbar = 0;
            isRecordingStateChanged();
            exitTransition = 0;
            iconScale = 1f;
            scale = 0f;
            tooltipAlpha = 0f;
            showTooltip = false;
            progressToSendButton = 0f;
            canceledByGesture = false;
            if (controlsView != null) {
                controlsView.invalidate();
            }
        }

        public int setLockTranslation(float value) {
            if (sendButtonVisible) {
                return 2;
            }
            if (lockAnimatedTranslation == -1) {
                startTranslation = value;
            }
            lockAnimatedTranslation = value;
            invalidate();
            if (canceledByGesture || slideToCancelProgress < 0.7f) {
                return 1;
            }
            if (startTranslation - lockAnimatedTranslation >= dp(57)) {
                sendButtonVisible = true;
                if (controlsView != null) {
                    controlsView.showPauseHint();
                }
                return 2;
            }
            return 1;
        }

        @SuppressLint("DrawAllocation")
        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int currentSize = MeasureSpec.getSize(widthMeasureSpec);
            int h = dp(194);
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));

            float distance = getMeasuredWidth() * 0.35f;
            if (distance > dp(140)) {
                distance = dp(140);
            }
            slideDelta = (int) (-distance * (1f - slideToCancelProgress));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (skipDraw) {
                return;
            }
            if (vtDustMode) { // [VOICE-TRASH]
                drawRecordCancelDust(canvas, this);
                lastUpdateTime = System.currentTimeMillis();
                return;
            }
            float multilinTooltipOffset = 0;
//            if (tooltipLayout != null && tooltipLayout.getLineCount() > 1) {
//                multilinTooltipOffset = tooltipLayout.getHeight() - tooltipLayout.getLineBottom(0);
//            }
            int cx = getMeasuredWidth() - AndroidUtilities.dp2(26);
            int cy = (int) (dp(170) + multilinTooltipOffset);
//            float yAdd = 0;
//            if (lockAnimatedTranslation != 10000) {
//                yAdd = Math.max(0, (int) (startTranslation - lockAnimatedTranslation));
//                if (yAdd > AndroidUtilities.dp(57)) {
//                    yAdd = AndroidUtilities.dp(57);
//                }
//            }

            drawingCx = cx + slideDelta;
            drawingCy = cy;

            float sc;
            float circleAlpha = 1f;
            if (scale <= 0.5f) {
                sc = scale / 0.5f;
            } else if (scale <= 0.75f) {
                sc = 1.0f - (scale - 0.5f) / 0.25f * 0.1f;
            } else {
                sc = 0.9f + (scale - 0.75f) / 0.25f * 0.1f;
            }
            long dt = System.currentTimeMillis() - lastUpdateTime;
            if (animateToAmplitude != amplitude) {
                amplitude += animateAmplitudeDiff * dt;
                if (animateAmplitudeDiff > 0) {
                    if (amplitude > animateToAmplitude) {
                        amplitude = animateToAmplitude;
                    }
                } else {
                    if (amplitude < animateToAmplitude) {
                        amplitude = animateToAmplitude;
                    }
                }
                invalidate();
            }

            float slideToCancelScale;
            if (canceledByGesture) {
                slideToCancelScale = 0.7f * CubicBezierInterpolator.EASE_OUT.getInterpolation(1f - slideToCancelProgress);
            } else {
                slideToCancelScale = (0.7f + slideToCancelProgress * 0.3f);
            }
            float radius = (circleRadius + circleRadiusAmplitude * amplitude) * sc * slideToCancelScale;

            final float dropBaseRadius = radius; // [DICTATION] drop effect starts from the live circle
            progressToSeekbarStep3 = 0f;
            float progressToSeekbarStep1 = 0f;
            float progressToSeekbarStep2 = 0;
            float exitProgress2 = 0f;
            if (transformToSeekbar != 0 && audioTimelineView != null) {
                float step1Time = 0.38f;
                float step2Time = 0.25f;
                float step3Time = 1f - step1Time - step2Time;

                progressToSeekbarStep1 = transformToSeekbar > step1Time ? 1f : transformToSeekbar / step1Time;
                progressToSeekbarStep2 = transformToSeekbar > step1Time + step2Time ? 1f : Math.max(0, (transformToSeekbar - step1Time) / step2Time);
                progressToSeekbarStep3 = Math.max(0, (transformToSeekbar - step1Time - step2Time) / step3Time);

                progressToSeekbarStep1 = CubicBezierInterpolator.EASE_BOTH.getInterpolation(progressToSeekbarStep1);
                progressToSeekbarStep2 = CubicBezierInterpolator.EASE_BOTH.getInterpolation(progressToSeekbarStep2);
                progressToSeekbarStep3 = CubicBezierInterpolator.EASE_BOTH.getInterpolation(progressToSeekbarStep3);

                radius = radius + dp(16) * progressToSeekbarStep1;

                float toRadius = dp(8);
                radius = toRadius + (radius - toRadius) * (1f - progressToSeekbarStep2);
            } else if (exitTransition != 0 && dictExit) {
                // [DICTATION] the record circle shrinks straight into the dictation stop button (same centre), then
                // dissolves under it — no grow-then-pop
                // the dictation controls draw the shrinking circle (same place, same frame) — ours is hidden at once
                exitProgress2 = 1f;
                circleAlpha = 0f;
                radius = 0;
            } else if (exitTransition != 0) {
                float step1Time = 0.6f;
                float step2Time = 0.4f;

                progressToSeekbarStep1 = exitTransition > step1Time ? 1f : exitTransition / step1Time;
                exitProgress2 = messageTransitionIsRunning ? exitTransition : Math.max(0, (exitTransition - step1Time) / step2Time);

                progressToSeekbarStep1 = CubicBezierInterpolator.EASE_BOTH.getInterpolation(progressToSeekbarStep1);
                exitProgress2 = CubicBezierInterpolator.EASE_BOTH.getInterpolation(exitProgress2);

                radius = radius + dp(16) * progressToSeekbarStep1;
                radius *= (1f - exitProgress2);

                if (LiteMode.isEnabled(LiteMode.FLAGS_CHAT) && exitTransition > 0.6f) {
                    circleAlpha = Math.max(0, 1f - (exitTransition - 0.6f) / 0.4f);
                }
            }

            if (dictHoldMode && dictPausedT > 0 && exitTransition == 0) {
                // [DICT-VOICE] ⏸: nothing is listening, so the big circle settles to the composer's own send button size
                float restR = dp(19);
                if (getSendRestInWindow(restTmp)) restR = restTmp[2];
                radius = lerp(radius, restR, dictPausedT);
            }

            // [DICTATION] cancelled by gesture: the circle stays opaque until it hands off to the native mic (fading it
            // while the native one faded in dipped the combined opacity — a visible blink)

            if (progressToSeekbarStep3 > 0) {
                paint.setColor(ColorUtils.blendARGB(getThemedColor(Theme.key_chat_messagePanelVoiceBackground), getThemedColor(Theme.key_chat_recordedVoiceBackground), progressToSeekbarStep3));
            } else {
                paint.setColor(getThemedColor(Theme.key_chat_messagePanelVoiceBackground));
            }

            Drawable drawable;
            Drawable replaceDrawable = null;
            checkDrawables();
            if (isSendButtonVisible()) {
                if (progressToSendButton != 1f) {
                    progressToSendButton += dt / 150f;
                    if (progressToSendButton > 1f) {
                        progressToSendButton = 1f;
                    }
                    replaceDrawable = isInVideoMode() ? cameraDrawable : micDrawable;
                }
                drawable = sendDrawable;
                sendRect.set(cx - drawable.getIntrinsicWidth() / 2, cy - drawable.getIntrinsicHeight() / 2, cx + drawable.getIntrinsicWidth() / 2, cy + drawable.getIntrinsicHeight() / 2);
                if (replaceDrawable != null) {
                    replaceDrawable.setBounds(cx - replaceDrawable.getIntrinsicWidth() / 2, cy - replaceDrawable.getIntrinsicHeight() / 2, cx + replaceDrawable.getIntrinsicWidth() / 2, cy + replaceDrawable.getIntrinsicHeight() / 2);
                }
            } else {
                drawable = isInVideoMode() ? cameraDrawable : micDrawable;
                sendRect.set(cx - dp(12), cy - dp(12), cx + dp(12), cy + dp(12));
            }
            drawable.setBounds(sendRect);

            if (incIdle) {
                idleProgress += 0.01f;
                if (idleProgress > 1f) {
                    incIdle = false;
                    idleProgress = 1f;
                }
            } else {
                idleProgress -= 0.01f;
                if (idleProgress < 0) {
                    incIdle = true;
                    idleProgress = 0;
                }
            }

            if (LiteMode.isEnabled(LiteMode.FLAGS_CHAT)) {
                tinyWaveDrawable.minRadius = dp(47);
                tinyWaveDrawable.maxRadius = dp(47) + dp(15) * BlobDrawable.FORM_SMALL_MAX;

                bigWaveDrawable.minRadius = dp(50);
                bigWaveDrawable.maxRadius = dp(50) + dp(12) * BlobDrawable.FORM_BIG_MAX;

                bigWaveDrawable.updateAmplitude(dt);
                bigWaveDrawable.update(bigWaveDrawable.amplitude, 1.01f);
                tinyWaveDrawable.updateAmplitude(dt);
                tinyWaveDrawable.update(tinyWaveDrawable.amplitude, 1.02f);

//                bigWaveDrawable.tick(radius);
//                tinyWaveDrawable.tick(radius);
            }
            lastUpdateTime = System.currentTimeMillis();
            float slideToCancelProgress1 = slideToCancelProgress > 0.7f ? 1f : slideToCancelProgress / 0.7f;

            // [DICTATION] on the dictation hand-off the waves shrink away with the circle instead of vanishing in a frame
            final float dictWaveK = (dictExit && exitTransition > 0 ? 1f - CubicBezierInterpolator.EASE_OUT.getInterpolation(Math.min(1f, exitTransition)) : 1f)
                * (dictHoldMode ? 1f - dictPausedT : 1f); // [DICT-VOICE] ⏸: nothing listens, the waves shrink away
            if (LiteMode.isEnabled(LiteMode.FLAGS_CHAT) && progressToSeekbarStep2 != 1 && (exitProgress2 < 0.4f || dictExit && dictWaveK > 0.01f) && slideToCancelProgress1 > 0 && !canceledByGesture) {
                if (showWaves && wavesEnterAnimation != 1f) {
                    wavesEnterAnimation += 0.04f;
                    if (wavesEnterAnimation > 1f) {
                        wavesEnterAnimation = 1f;
                    }
                }
                // [VOICE-LIVE-AI] user 11-13: no waves while the styles menu is open (the recording reads as on hold)
                liveHoldK += ((voiceLiveMenuOpen ? 1f : 0f) - liveHoldK) * 0.18f;
                if (Math.abs((voiceLiveMenuOpen ? 1f : 0f) - liveHoldK) > 0.01f) invalidate();
                if (!voiceEnterTransitionInProgress && liveHoldK < 0.99f) {
                    float enter = CubicBezierInterpolator.EASE_OUT.getInterpolation(wavesEnterAnimation) * (1f - liveHoldK);
                    canvas.save();
                    float s = dictWaveK * scale * (1f - progressToSeekbarStep1) * slideToCancelProgress1 * enter * (BlobDrawable.SCALE_BIG_MIN + 1.4f * bigWaveDrawable.amplitude);
                    canvas.scale(s, s, cx + slideDelta, cy);
                    bigWaveDrawable.draw(cx + slideDelta, cy, canvas, bigWaveDrawable.paint);
                    canvas.restore();
                    s = dictWaveK * scale * (1f - progressToSeekbarStep1) * slideToCancelProgress1 * enter * (BlobDrawable.SCALE_SMALL_MIN + 1.4f * tinyWaveDrawable.amplitude);
                    canvas.save();
                    canvas.scale(s, s, cx + slideDelta, cy);
                    tinyWaveDrawable.draw(cx + slideDelta, cy, canvas, tinyWaveDrawable.paint);
                    canvas.restore();
                }
            }

            if (canceledByGesture && slideToCancelProgress < 1f) {
                radius = Math.max(radius, dp(19));
            }

            if (!voiceEnterTransitionInProgress) {
                paint.setAlpha((int) (paintAlpha * circleAlpha));
                if (scale == 1f) {
                    final boolean dropMode = transformToSeekbar != 0 && newVoiceActive && !isInVideoMode && audioTimelineView != null && !audioTimelineView.allowDraw;
                    if (dropMode) {
                        // [DICTATION] liquid drop: the strip pinches off the circle through a metaball neck
                        drawRecordDrop(canvas, cx + slideDelta, cy, dropBaseRadius, drawable, replaceDrawable);
                    } else if (transformToSeekbar != 0) {
                        if (!isInVideoMode && progressToSeekbarStep3 > 0 && audioTimelineView != null && !(newVoiceActive && audioTimelineView.allowDraw)) {
                            float circleB = cy + radius;
                            float circleT = cy - radius;
                            float circleR = cx + slideDelta + radius;
                            float circleL = cx + slideDelta - radius;

                            int topOffset = 0;
                            int leftOffset = 0;

                            View transformToView = audioTimelineView;
                            View v = (View) transformToView.getParent();
                            while (v != getParent()) {
                                topOffset += v.getY();
                                leftOffset += v.getX();
                                v = (View) v.getParent();
                            }

                            float seekbarT = transformToView.getY() + topOffset - getY();
                            float seekbarB = transformToView.getY() + transformToView.getMeasuredHeight() + topOffset - getY();
                            float seekbarR = transformToView.getX() + transformToView.getMeasuredWidth() + leftOffset - getX() - horizontalPadding;
                            float seekbarL = transformToView.getX() + leftOffset - getX() + horizontalPadding;
                            float toRadius = isInVideoMode() ? 0 : transformToView.getMeasuredHeight() / 2f;

                            float top = lerp(circleT, seekbarT, progressToSeekbarStep3); // seekbarT + (circleT - seekbarT) * (1f - progressToSeekbarStep3);
                            float bottom = lerp(circleB, seekbarB, progressToSeekbarStep3); // seekbarB + (circleB - seekbarB) * (1f - progressToSeekbarStep3);
                            float left = lerp(circleL, seekbarL, progressToSeekbarStep3); //seekbarL + (circleL - seekbarL) * (1f - progressToSeekbarStep3);
                            float right = lerp(circleR, seekbarR, progressToSeekbarStep3); //seekbarR + (circleR - seekbarR) * (1f - progressToSeekbarStep3);
                            float transformRadius = lerp(radius, toRadius, progressToSeekbarStep3); // toRadius + (radius - toRadius) * (1f - progressToSeekbarStep3);

                            rectF.set(left, top, right, bottom);
                            if (newVoiceActive) {
                                // drawn by the timeline itself so it sits above the glass islands
                                getLocationInWindow(newVoiceLoc1);
                                audioTimelineView.getLocationInWindow(newVoiceLoc2);
                                rectF.offset(newVoiceLoc1[0] - newVoiceLoc2[0], newVoiceLoc1[1] - newVoiceLoc2[1]);
                                audioTimelineView.setMorph(rectF, progressToSeekbarStep3);
                            } else {
                                audioTimelineView.drawIn(canvas, rectF, progressToSeekbarStep3);
                            }
                        } else {
                            canvas.drawCircle(cx + slideDelta, cy, radius * (1f - progressToSeekbarStep3), paint);
                        }
                    } else {
                        canvas.drawCircle(cx + slideDelta, cy, radius, paint);
                    }
                    if (!dropMode) { // [DICTATION] the drop draws its own icon on the moving circle
                        canvas.save();
                        float a = (1f - exitProgress2);
                        canvas.translate(slideDelta, 0);
                        sendIconBigK = clamp01((radius - dp(19)) / Math.max(1f, circleRadius - dp(19))); // [DICTATION] +10 % plane while big
                        int iconAlpha = (int) ((1f - progressToSeekbarStep2) * a * 255);
                        if (transformToSeekbar != 0 && drawable == sendDrawable && newVoiceActive && getSendRestInWindow(restTmp)) {
                            // [DICTATION] pause → preview: the plane only SCALES (1.1 → 1) about its own centre and lands on the
                            // native send button's exact icon pixels at full opacity — no fade-out gap, no 1 px offset at the hand-off
                            getLocationInWindow(restLoc);
                            final int iw = drawable.getIntrinsicWidth(), ih = drawable.getIntrinsicHeight();
                            final float nl = restTmp[3] - restLoc[0] - slideDelta, nt = restTmp[4] - restLoc[1];
                            final float l0 = sendRect.left, t0 = sendRect.top;
                            final int il = Math.round(lerp(l0, nl, progressToSeekbarStep1)), it = Math.round(lerp(t0, nt, progressToSeekbarStep1));
                            drawable.setBounds(il, it, il + iw, it + ih);
                            sendIconBigK = 1f - progressToSeekbarStep1;
                            iconAlpha = (int) (a * 255);
                        }
                        if (liveHoldK > 0.01f && transformToSeekbar == 0) {
                            // [VOICE-LIVE-AI] the plane cross-fades into a rounded square while the styles menu is open
                            drawIconInternal(canvas, drawable, replaceDrawable, progressToSendButton, (int) (iconAlpha * (1f - liveHoldK)));
                            final float hs = dpf2(6.5f) * lerp(.6f, 1f, liveHoldK);
                            holdSquarePaint.setColor(0xFFFFFFFF);
                            holdSquarePaint.setAlpha((int) (iconAlpha * liveHoldK));
                            AndroidUtilities.rectTmp.set(cx - hs, cy - hs, cx + hs, cy + hs);
                            canvas.drawRoundRect(AndroidUtilities.rectTmp, dpf2(3f), dpf2(3f), holdSquarePaint);
                        } else {
                            drawIconInternal(canvas, drawable, replaceDrawable, progressToSendButton, iconAlpha);
                        }
                        canvas.restore();
                    }
                }
            }

            if (scale != 1f) {
                canvas.drawCircle(cx + slideDelta, cy, radius, paint);
                float a = (canceledByGesture ? (1f - slideToCancelProgress) : 1);
                canvas.save();
                canvas.translate(slideDelta, 0);
                sendIconBigK = clamp01((radius - dp(19)) / Math.max(1f, circleRadius - dp(19)));
                drawIconInternal(canvas, drawable, replaceDrawable, progressToSendButton, (int) (255 * a));
                canvas.restore();
            }
            drawingCircleRadius = radius;
        }

        private float liveHoldK; // [VOICE-LIVE-AI]
        private final Paint holdSquarePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        // [DICTATION] ---------------------------------------------------------------- liquid drop (circle → strip)
        private final Path dropPath = new Path();
        private final Paint dropPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF dropPill = new RectF();
        private final int[] dropLoc1 = new int[2], dropLoc2 = new int[2];
        private final float[] dropRest = new float[5];
        private static final float DROP_SNAP = 0.5f;

        private float easeInOut(float t) {
            t = Utilities.clamp(t, 1f, 0f);
            return t < .5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
        }

        private float easeOut(float t) {
            t = Utilities.clamp(t, 1f, 0f);
            final float u = 1f - t;
            return 1f - u * u * u;
        }

        /** Damped surface-tension wobble, 0 at the split; u in seconds since the split. */
        private float wobble(float u, float hz) {
            if (u <= 0) return 0;
            return (float) (Math.exp(-u * 8.5) * Math.sin(u * Math.PI * 2 * hz));
        }

        private void drawRecordDrop(Canvas canvas, float c0x, float c0y, float r0, Drawable drawable, Drawable replaceDrawable) {
            final float p = transformToSeekbar; // linear, 0..1 over the animator
            final float duration = 0.56f;

            // target strip (record circle coordinates)
            float top = 0, leftOff = 0;
            View v = (View) audioTimelineView.getParent();
            while (v != null && v != getParent()) {
                top += v.getY();
                leftOff += v.getX();
                v = v.getParent() instanceof View ? (View) v.getParent() : null;
            }
            final float sT = audioTimelineView.getY() + top - getY();
            final float sB = sT + audioTimelineView.getMeasuredHeight();
            final float sL = audioTimelineView.getX() + leftOff - getX() + horizontalPadding;
            final float sR = audioTimelineView.getX() + audioTimelineView.getMeasuredWidth() + leftOff - getX() - horizontalPadding;
            final float capH = Math.min(sB - sT, dp(32));
            final float sCy = (sT + sB) / 2f;

            // where the circle settles: the composer's own send button circle
            float c1x = c0x, c1y = c0y;
            float r1 = dpf2(19);
            boolean exact = false;
            if (getSendRestInWindow(dropRest)) {
                getLocationInWindow(dropLoc1);
                c1x = dropRest[0] - dropLoc1[0];
                c1y = dropRest[1] - dropLoc1[1];
                r1 = dropRest[2];
                exact = true;
            } else if (audioVideoButtonContainer != null && audioVideoButtonContainer.getWidth() > 0) {
                getLocationInWindow(dropLoc1);
                audioVideoButtonContainer.getLocationInWindow(dropLoc2);
                c1x = dropLoc2[0] - dropLoc1[0] + audioVideoButtonContainer.getWidth() - dpf2(3) - r1;
                c1y = dropLoc2[1] - dropLoc1[1] + audioVideoButtonContainer.getHeight() - dpf2(3) - r1;
            }

            final float settle = easeInOut(p / 0.62f);
            final float postSplit = Math.max(0, p - DROP_SNAP) * duration; // seconds since the split
            final float wC = wobble(postSplit, 5.2f), wP = wobble(postSplit - 0.02f, 4.4f);

            // the circle gives up its volume and slides onto the send button
            final float rc = lerp(r0, r1, settle) * (1f + 0.07f * wC);
            final float ccx = lerp(c0x, c1x, settle), ccy = lerp(c0y, c1y, settle);

            // the strip: its right cap leaves the circle, its left end flows out to the strip's start
            final float travel = easeOut(p / 0.58f);
            final float h0 = Math.min(capH, rc * 1.1f);
            final float h = lerp(h0 * 0.8f, capH, easeOut(p / 0.5f)) * (1f - 0.09f * wP);
            // the strip's right cap is held back while attached (the neck stretches), then springs onto its place
            final float pull = dp(16);
            final float pr = p < DROP_SNAP
                ? lerp(ccx - rc * 0.35f, sR - pull, easeOut(p / DROP_SNAP))
                : sR - pull * (float) (Math.exp(-postSplit * 13) * Math.cos(postSplit * Math.PI * 2 * 2.6));
            // the left end only flows out once the recording panel's "Cancel" has faded (it used to run over it)
            final float pl = lerp(ccx - rc * 0.35f - h, sL, easeInOut((p - 0.16f) / 0.6f)) - dp(5) * wP;
            final float pcy = lerp(ccy, sCy, travel);
            dropPill.set(Math.min(pl, pr - h), pcy - h / 2f, pr, pcy + h / 2f);

            final int color = getThemedColor(Theme.key_chat_messagePanelVoiceBackground);
            dropPaint.setColor(ColorUtils.blendARGB(color, getThemedColor(Theme.key_chat_messagePanelSend), easeInOut((p - 0.6f) / 0.4f)));
            dropPaint.setAlpha((int) (paintAlpha * 1f));

            // 1. circle (+ the neck while connected)
            dropPath.rewind();
            dropPath.addCircle(ccx, ccy, rc, Path.Direction.CW);
            final float capR = h / 2f, capX = pr - capR;
            final float gap = (ccx - rc) - pr;
            if (p < DROP_SNAP) {
                // metaball neck between the strip's right cap and the circle: waist thins as they part, pinches at the snap
                final float k = p / DROP_SNAP;
                final float waist = Math.max(dpf2(0.6f), capR * 0.85f * (float) Math.pow(1f - Math.pow(k, 1.4), 1.2));
                addNeck(dropPath, capX, pcy, capR, ccx, ccy, rc, waist, 1f);
            }
            // (no retracting tips after the snap: at 60 fps they read as a little arrow for two frames)

            // 2. the strip itself: ours until the split, then the timeline's own capsule takes over (same colour/shape)
            final boolean handedOff = p >= DROP_SNAP;
            if (!handedOff) {
                dropPath.addRoundRect(dropPill, capR, capR, Path.Direction.CW);
                audioTimelineView.setMorph(dropPill, -1f); // content stays hidden: no stretched bars or text
            } else {
                getLocationInWindow(newVoiceLoc1);
                audioTimelineView.getLocationInWindow(newVoiceLoc2);
                rectF.set(dropPill);
                rectF.offset(newVoiceLoc1[0] - newVoiceLoc2[0], newVoiceLoc1[1] - newVoiceLoc2[1]);
                // 0.35 = capsule fully round, no content; → 1 = settled radius, content faded in
                audioTimelineView.setMorph(rectF, 0.35f + 0.65f * easeOut((p - DROP_SNAP) / (1f - DROP_SNAP)));
            }
            // the settled circle hands over to the real send button underneath (same place/size/colour, with its icon)
            final float handA = 1f - easeInOut((p - 0.72f) / 0.28f);
            if (handA < 1f) {
                final int pa = dropPaint.getAlpha();
                dropPaint.setAlpha((int) (pa * handA));
                canvas.drawCircle(ccx, ccy, rc, dropPaint);
                dropPaint.setAlpha(pa);
                dropPath.rewind();
                if (!handedOff) dropPath.addRoundRect(dropPill, capR, capR, Path.Direction.CW);
            }
            canvas.drawPath(dropPath, dropPaint);

            // the send icon rides the circle the whole way (scaled with it) and hands over together with the circle to the
            // native send button underneath — it never blinks out mid-morph
            // same glyph + size as the native button (no scaling); at the end its bounds ARE the native icon's bounds, so
            // the cross-fade into the real button has no visible swap
            final float iconA = handA;
            if (iconA > 0) {
                canvas.save();
                float txI = ccx - drawable.getBounds().centerX(), tyI = ccy - c0y;
                if (exact) {
                    final float ex = dropRest[3] - dropLoc1[0] - drawable.getBounds().left;
                    final float ey = dropRest[4] - dropLoc1[1] - drawable.getBounds().top;
                    txI = lerp(txI, ex, settle);
                    tyI = lerp(tyI, ey, settle);
                }
                canvas.translate(txI, tyI);
                drawIconInternal(canvas, drawable, replaceDrawable, progressToSendButton, (int) (255 * iconA));
                canvas.restore();
            }
            if (p >= 1f) {
                audioTimelineView.setMorph(rectF, 1f);
            }
        }

        /** Bridge between a left circle (ax, ay, ar) and a right circle (bx, by, br): concave neck with the given waist
         *  half-width; {@code reach} < 1 shortens it into two tips pulled back into the bodies. */
        private void addNeck(Path path, float ax, float ay, float ar, float bx, float by, float br, float waist, float reach) {
            final float dx = bx - ax;
            if (dx <= 0) return;
            // attach points: on each body, at an angle that narrows as the bodies separate
            final float spread = Utilities.clamp(1f - (dx - ar - br) / (ar + br), 1f, 0.15f);
            final float angA = (float) Math.toRadians(25 + 45 * spread), angB = (float) Math.toRadians(25 + 45 * spread);
            final float a1x = ax + ar * (float) Math.cos(angA), a1y = ay - ar * (float) Math.sin(angA);
            final float a2y = ay + ar * (float) Math.sin(angA);
            final float b1x = bx - br * (float) Math.cos(angB), b1y = by - br * (float) Math.sin(angB);
            final float b2y = by + br * (float) Math.sin(angB);
            final float mx = (a1x + b1x) / 2f, my = (ay + by) / 2f;
            if (reach >= 1f) {
                path.moveTo(a1x, a1y);
                path.cubicTo(lerp(a1x, mx, .55f), lerp(a1y, my - waist, .9f), lerp(mx, a1x, .3f), my - waist, mx, my - waist);
                path.cubicTo(lerp(mx, b1x, .3f), my - waist, lerp(b1x, mx, .55f), lerp(b1y, my - waist, .9f), b1x, b1y);
                path.lineTo(b1x, b2y);
                path.cubicTo(lerp(b1x, mx, .55f), lerp(b2y, my + waist, .9f), lerp(mx, b1x, .3f), my + waist, mx, my + waist);
                path.cubicTo(lerp(mx, a1x, .3f), my + waist, lerp(a1x, mx, .55f), lerp(a2y, my + waist, .9f), a1x, a2y);
                path.close();
            } else {
                // two tips: each body keeps a cone towards the other, shrinking with reach
                final float tipA = lerp(ax + ar, mx, reach * 0.8f), tipB = lerp(bx - br, mx, reach * 0.8f);
                final float sA = ar * 0.45f * reach, sB = br * 0.35f * reach;
                path.moveTo(ax + ar * 0.8f, ay - sA);
                path.quadTo(tipA - (tipA - ax - ar) * 0.4f, ay - sA * 0.25f, tipA, ay);
                path.quadTo(tipA - (tipA - ax - ar) * 0.4f, ay + sA * 0.25f, ax + ar * 0.8f, ay + sA);
                path.close();
                path.moveTo(bx - br * 0.8f, by - sB);
                path.quadTo(tipB + (bx - br - tipB) * 0.4f, by - sB * 0.25f, tipB, by);
                path.quadTo(tipB + (bx - br - tipB) * 0.4f, by + sB * 0.25f, bx - br * 0.8f, by + sB);
                path.close();
            }
        }

        @Override
        public void invalidate() {
            super.invalidate();
            if (controlsView != null) {
                controlsView.invalidate();
            }
        }

        public void drawIcon(Canvas canvas, int cx, int cy, float alpha) {
            Drawable drawable;
            Drawable replaceDrawable = null;
            checkDrawables();
            if (isSendButtonVisible()) {
                if (progressToSendButton != 1f) {
                    replaceDrawable = isInVideoMode() ? cameraDrawable : micDrawable;
                }
                drawable = sendDrawable;
                sendRect.set(cx - drawable.getIntrinsicWidth() / 2, cy - drawable.getIntrinsicHeight() / 2, cx + drawable.getIntrinsicWidth() / 2, cy + drawable.getIntrinsicHeight() / 2);
                if (replaceDrawable != null) {
                    replaceDrawable.setBounds(cx - replaceDrawable.getIntrinsicWidth() / 2, cy - replaceDrawable.getIntrinsicHeight() / 2, cx + replaceDrawable.getIntrinsicWidth() / 2, cy + replaceDrawable.getIntrinsicHeight() / 2);
                }
            } else {
                drawable = isInVideoMode() ? cameraDrawable : micDrawable;
                sendRect.set(cx - dp(12), cy - dp(12), cx + dp(12), cy + dp(12));
            }
            drawable.setBounds(sendRect);
            sendIconBigK = clamp01((drawingCircleRadius - dp(19)) / Math.max(1f, circleRadius - dp(19)));
            drawIconInternal(canvas, drawable, replaceDrawable, progressToSendButton, (int) (255 * alpha));
        }

        private final float[] restTmp = new float[5];
        private final int[] restLoc = new int[2];

        /** [DICTATION] 0 = normal send button size … 1 = the big locked-recording circle: the plane grows by 10 % with it. */
        private float sendIconBigK;

        private float clamp01(float v) {
            return v < 0f ? 0f : v > 1f ? 1f : v;
        }

        private void drawIconInternal(Canvas canvas, Drawable drawable, Drawable replaceDrawable, float progressToSendButton, int alpha) {
            final float bigS = drawable == sendDrawable ? 1f + 0.10f * sendIconBigK : 1f;
            if (bigS != 1f) {
                canvas.save();
                canvas.scale(bigS, bigS, drawable.getBounds().exactCenterX(), drawable.getBounds().exactCenterY());
            }
            drawIconInternal0(canvas, drawable, replaceDrawable, progressToSendButton, alpha);
            if (bigS != 1f) canvas.restore();
        }

        private void drawIconInternal0(Canvas canvas, Drawable drawable, Drawable replaceDrawable, float progressToSendButton, int alpha) {
            checkDrawables();
            if (progressToSendButton == 0 || progressToSendButton == 1 || replaceDrawable == null) {
                if (canceledByGesture && slideToCancelProgress == 1f) {
                    View v = audioVideoSendButton;
                    v.setAlpha(1f);
                    // [DICTATION] hand off to the native mic at FULL opacity and size in the same frame (its container
                    // was still fading in → the mic dimmed / blinked for a few frames)
                    if (audioVideoButtonContainer != null) {
                        audioVideoButtonContainer.setAlpha(1f);
                        audioVideoButtonContainer.setScaleX(1f);
                        audioVideoButtonContainer.setScaleY(1f);
                    }
                    setVisibility(View.GONE);
                    return;
                }
                if (canceledByGesture && slideToCancelProgress < 1f) {
                    drawable.setAlpha(255);
                    drawable.draw(canvas);
                } else if (!canceledByGesture) {
                    drawable.setAlpha(alpha);
                    drawable.draw(canvas);
                }
            } else {
                canvas.save();
                canvas.scale(progressToSendButton, progressToSendButton, drawable.getBounds().centerX(), drawable.getBounds().centerY());
                drawable.setAlpha((int) (alpha * progressToSendButton));
                drawable.draw(canvas);
                canvas.restore();

                canvas.save();
                canvas.scale(1f - progressToSendButton, 1f - progressToSendButton, drawable.getBounds().centerX(), drawable.getBounds().centerY());
                replaceDrawable.setAlpha((int) (alpha * (1f - progressToSendButton)));
                replaceDrawable.draw(canvas);
                canvas.restore();
            }
        }

        @Override
        protected boolean dispatchHoverEvent(MotionEvent event) {
            return super.dispatchHoverEvent(event) || virtualViewHelper.dispatchHoverEvent(event);
        }

        public void setTransformToSeekbar(float value) {
            transformToSeekbar = value;
            invalidate();
        }

        public float getTransformToSeekbarProgressStep3() {
            return progressToSeekbarStep3;
        }

        public void updateColors() {
            paint.setColor(getThemedColor(Theme.key_chat_messagePanelVoiceBackground));
            tinyWaveDrawable.paint.setColor(ColorUtils.setAlphaComponent(getThemedColor(Theme.key_chat_messagePanelVoiceBackground), (int) (255 * WaveDrawable.CIRCLE_ALPHA_2)));
            bigWaveDrawable.paint.setColor(ColorUtils.setAlphaComponent(getThemedColor(Theme.key_chat_messagePanelVoiceBackground), (int) (255 * WaveDrawable.CIRCLE_ALPHA_1)));

            paintAlpha = paint.getAlpha();
        }

        public void canceledByGesture() {
            canceledByGesture = true;
        }

        public void setMovingCords(float x, float y) {
            float delta = (x - lastMovingX) * (x - lastMovingX) + (y - lastMovingY) * (y - lastMovingY);
            lastMovingY = y;
            lastMovingX = x;
            if (showTooltip && tooltipAlpha == 0f && delta > touchSlop) {
                showTooltipStartTime = System.currentTimeMillis();
            }
        }

        public void showWaves(boolean b, boolean animated) {
            if (!animated) {
                wavesEnterAnimation = b ? 1f : 0.5f;
            }
            showWaves = b;
        }

        public void drawWaves(Canvas canvas, float cx, float cy, float additionalScale) {
            float enter = CubicBezierInterpolator.EASE_OUT.getInterpolation(wavesEnterAnimation);
            float slideToCancelProgress1 = slideToCancelProgress > 0.7f ? 1f : slideToCancelProgress / 0.7f;
            canvas.save();
            float s = scale * slideToCancelProgress1 * enter * (BlobDrawable.SCALE_BIG_MIN + 1.4f * bigWaveDrawable.amplitude) * additionalScale;
            canvas.scale(s, s, cx, cy);
            bigWaveDrawable.draw(cx, cy, canvas, bigWaveDrawable.paint);
            canvas.restore();
            s = scale * slideToCancelProgress1 * enter * (BlobDrawable.SCALE_SMALL_MIN + 1.4f * tinyWaveDrawable.amplitude) * additionalScale;
            canvas.save();
            canvas.scale(s, s, cx, cy);
            tinyWaveDrawable.draw(cx, cy, canvas, tinyWaveDrawable.paint);
            canvas.restore();
        }

        private class VirtualViewHelper extends ExploreByTouchHelper {

            public VirtualViewHelper(@NonNull View host) {
                super(host);
            }

            private int[] coords = new int[2];

            @Override
            protected int getVirtualViewAt(float x, float y) {
                if (isSendButtonVisible() && recordCircle != null) {
                    if (sendRect.contains((int) x, (int) y)) {
                        return 1;
                    } else if (pauseRect.contains(x, y)) {
                        return 2;
                    } else if (slideText != null && slideText.cancelRect != null) {
                        AndroidUtilities.rectTmp.set(slideText.cancelRect);
                        slideText.getLocationOnScreen(coords);
                        AndroidUtilities.rectTmp.offset(coords[0], coords[1]);
                        recordCircle.getLocationOnScreen(coords);
                        AndroidUtilities.rectTmp.offset(-coords[0], -coords[1]);
                        if (AndroidUtilities.rectTmp.contains(x, y)) {
                            return 3;
                        }
                    }
                }
                return HOST_ID;
            }

            @Override
            protected void getVisibleVirtualViews(List<Integer> list) {
                if (isSendButtonVisible()) {
                    list.add(1);
//                    list.add(2);
                    list.add(3);
                }
            }

            @Override
            protected void onPopulateNodeForVirtualView(int id, @NonNull AccessibilityNodeInfoCompat info) {
                if (id == 1) {
                    info.setBoundsInParent(sendRect);
                    info.setText(getString("Send", R.string.Send));
                } else if (id == 2) {
                    rect.set((int) pauseRect.left, (int) pauseRect.top, (int) pauseRect.right, (int) pauseRect.bottom);
                    info.setBoundsInParent(rect);
                    info.setText(getString(R.string.Stop));
                } else if (id == 3 && recordCircle != null) {
                    if (slideText != null && slideText.cancelRect != null) {
                        AndroidUtilities.rectTmp2.set(slideText.cancelRect);
                        slideText.getLocationOnScreen(coords);
                        AndroidUtilities.rectTmp2.offset(coords[0], coords[1]);
                        recordCircle.getLocationOnScreen(coords);
                        AndroidUtilities.rectTmp2.offset(-coords[0], -coords[1]);
                        info.setBoundsInParent(AndroidUtilities.rectTmp2);
                    }
                    info.setText(getString("Cancel", R.string.Cancel));
                }
            }

            @Override
            protected boolean onPerformActionForVirtualView(int id, int action, @Nullable Bundle args) {
                return true;
            }
        }
    }

    public ChatActivityEnterView(Activity context, SizeNotifierFrameLayout parent, ChatActivity fragment, final boolean isChat) {
        this(context, parent, fragment, isChat, null);
    }

    @SuppressLint("ClickableViewAccessibility")
    public ChatActivityEnterView(Activity context, SizeNotifierFrameLayout parent, ChatActivity fragment, final boolean isChat, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.isChat = isChat;

        smoothKeyboard = isChat && !AndroidUtilities.isInMultiwindow && (fragment == null || !fragment.isInBubbleMode());
        dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotPaint.setColor(getThemedColor(Theme.key_chat_emojiPanelNewTrending));
        setFocusable(true);
        setFocusableInTouchMode(true);
        setWillNotDraw(false);
        setClipChildren(false);

        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordStarted);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordPaused);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordResumed);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordStartError);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.aiChatStyleUpdated); // [AI-ALWAYS]
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordStopped);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordProgressChanged);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.closeChats);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.audioDidSent);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.audioRouteChanged);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.featuredStickersDidLoad);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.messageReceivedByServer2);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.sendingMessagesChanged);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.audioRecordTooShort);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.updateBotMenuButton);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.didUpdatePremiumGiftFieldIcon);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.currentUserPremiumStatusChanged);
        NotificationCenter.getGlobalInstance().addWeakObserver(this, NotificationCenter.emojiLoaded);

        parentActivity = context;
        parentFragment = fragment;
        if (fragment != null) {
            recordingGuid = parentFragment.getClassGuid();
        }
        sizeNotifierLayout = parent;
        viewParentForEmojiView = parent;
        sizeNotifierLayout.setDelegate(this);
        SharedPreferences preferences = MessagesController.getGlobalMainSettings();
        sendByEnter = preferences.getBoolean("send_by_enter", false);

        textFieldContainer = new FrameLayout(context) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                if (botWebViewButton != null && botWebViewButton.getVisibility() == VISIBLE) {
                    return botWebViewButton.dispatchTouchEvent(ev);
                }
                return super.dispatchTouchEvent(ev);
            }
        };
        textFieldContainer.setClipChildren(false);
        textFieldContainer.setClipToPadding(false);
        textFieldContainer.setPadding(0, dp(1), 0, 0);
        addView(textFieldContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.BOTTOM, 0, 1, 0, 0));

        FrameLayout frameLayout = messageEditTextContainer = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                final int height = Math.max(dp(44), getMeasuredHeight());
                if (animatorInputFieldHeight.getFactor() > 0) {
                    // [DICTATION] during an Enhance rebuild the field height runs on the rebuild's clock / curve
                    if (animatorInputFieldHeight.getToFactor() != height) {
                        animatorInputFieldHeight.setDuration(getLineAnimationDuration(ChatListItemAnimator.DEFAULT_DURATION));
                        animatorInputFieldHeight.setStartDelay(0);
                        animatorInputFieldHeight.setInterpolator(getLineAnimationInterpolator(ChatListItemAnimator.DEFAULT_INTERPOLATOR));
                    }
                    animatorInputFieldHeight.animateTo(height);
                } else {
                    animatorInputFieldHeight.forceFactor(height);
                }
                checkUi_TopViewVisibility();
            }

            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                if (!animationParamsX.isEmpty()) {
                    for (int i = 0; i < getChildCount(); i++) {
                        View child = getChildAt(i);
                        Float fromX = animationParamsX.get(child);
                        if (fromX != null) {
                            child.setTranslationX(fromX - child.getLeft());
                            child.animate().translationX(0).setDuration(150).setInterpolator(CubicBezierInterpolator.DEFAULT).start();
                        }
                    }
                    animationParamsX.clear();
                }
            }

            @Override
            protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
                if (child != null && child == messageEditText) {
                    return drawMessageEditText(canvas, () -> super.drawChild(canvas, child, drawingTime));
                }
                if (shouldDrawRecordedAudioPanelInParent && child == recordedAudioPanel) {
                    return true;
                }
                return super.drawChild(canvas, child, drawingTime);
            }
        };
        frameLayout.setClipChildren(false);
        textFieldContainer.addView(frameLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 0, 0, DEFAULT_HEIGHT, 0));

        emojiButton = new ChatActivityEnterViewAnimatedIconView(context) {
            @Override
            protected void onDraw(Canvas canvas) {
                if (dictTrashShown()) { // [DICT-VOICE] the recording's own bin stays in the smiley's place (same glyph, same size)
                    final RLottieDrawable bin = dictTrashBin(this);
                    // exactly where the recording row's bin was (its centre, its 28 dp) — the hand-over doesn't move it
                    float cx = getWidth() / 2f, cy = getHeight() / 2f;
                    final float sx = getScaleX() != 0 ? getScaleX() : 1f, sy = getScaleY() != 0 ? getScaleY() : 1f;
                    // horizontally on the recording's bin; vertically the smiley's own centre (bottom line, as the smiley)
                    if (dictLayoutCenterInWindow(recordDot, dictDotC) && dictLayoutCenterInWindow(this, dictEmojiC)) {
                        cx += (dictDotC[0] - dictEmojiC[0]) / sx;
                    }
                    final float hw = dp(14) / sx, hh = dp(14) / sy;
                    bin.setBounds(Math.round(cx - hw), Math.round(cy - hh), Math.round(cx + hw), Math.round(cy + hh));
                    bin.draw(canvas);
                    return;
                }
                super.onDraw(canvas);
                if (getTag() != null && attachLayout != null && !emojiViewVisible && !isFormatMode() && !MediaDataController.getInstance(currentAccount).getUnreadStickerSets().isEmpty() && dotPaint != null) {
                    int x = getWidth() / 2 + dp(4 + 5);
                    int y = getHeight() / 2 - dp(13 - 5);
                    canvas.drawCircle(x, y, dp(5), dotPaint);

                }
            }
        };
        emojiButton.setContentDescription(getString(R.string.AccDescrEmojiButton));
        emojiButton.setFocusable(true);
        int padding = dp(7.5f);
        emojiButton.setPadding(padding, padding, padding, padding);
        ThemeBind.colorFilter(emojiButton, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.SRC_IN);
        emojiButton.setBackground(Theme.createInsetRoundRectDrawable(getThemedColor(Theme.key_listSelector), dp(19), dp(1), dp(3)));
        emojiButton.setOnClickListener(v -> {
            if (dictTrashShown()) { // [DICT-VOICE] the bin: the dictated text goes
                dictTrashTap();
                return;
            }
            if (adjustPanLayoutHelper != null && adjustPanLayoutHelper.animationInProgress()) {
                return;
            }
            if (emojiButton.isFormatMode()) {
                toggleFormatOptions();
                return;
            }
            if (emojiButtonRestricted) {
                showRestrictedHint();
                return;
            }
            if (!isPopupShowing() || currentPopupContentType != 0) {
                showPopup(1, POPUP_CONTENT_EMOJI_KEYBOARD);
                emojiView.onOpen(messageEditText != null && messageEditText.length() > 0, parentFragment != null && parentFragment.groupEmojiPackHintWasVisible());
            } else {
                if (searchingType != 0) {
                    setSearchingTypeInternal(0, true);
                    if (emojiView != null) {
                        emojiView.closeSearch(false);
                    }
                    if (messageEditText != null) {
                        messageEditText.requestFocus();
                    }
                }
                if (stickersExpanded) {
                    setStickersExpanded(false, true, false);
                    waitingForKeyboardOpenAfterAnimation = true;
                    AndroidUtilities.runOnUIThread(() -> {
                        waitingForKeyboardOpenAfterAnimation = false;
                        openKeyboardInternal();
                    }, 200);
                } else {
                    openKeyboardInternal();
                }
            }
        });
        messageEditTextContainer.addView(emojiButton, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.BOTTOM | Gravity.LEFT, 2, 0, 0, 0));
        setEmojiButtonImage(false, false);

        deleteRichDraftButton = new ImageView(context);
        deleteRichDraftButton.setScaleType(ImageView.ScaleType.CENTER);
        deleteRichDraftButton.setImageResource(R.drawable.menu_delete_old);
        ThemeBind.colorFilter(deleteRichDraftButton, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.SRC_IN);
        deleteRichDraftButton.setBackground(Theme.createInsetRoundRectDrawable(getThemedColor(Theme.key_listSelector), dp(19), dp(1), dp(3)));
        deleteRichDraftButton.setVisibility(View.GONE);
        deleteRichDraftButton.setContentDescription(getString(R.string.ArticleDeleteDraft));
        deleteRichDraftButton.setOnClickListener(v -> {
            new AlertDialog.Builder(getContext(), resourcesProvider)
                .setTitle(getString(R.string.ArticleDeleteDraftTitle))
                .setMessage(getString(R.string.ArticleDeleteDraftMessage))
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.Delete), (di, w) -> {
                    clearRichDraft();
                    if (messageEditText != null) {
                        messageEditText.setText("");
                    }
                })
                .makeRed(AlertDialog.BUTTON_POSITIVE)
                .show();
        });
        messageEditTextContainer.addView(deleteRichDraftButton, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.BOTTOM | Gravity.LEFT, 2, 0, 0, 0));

        if (isChat) {
            final int chatMode = fragment != null ? fragment.getChatMode() : -1;

            attachLayout = new LinearLayout(context) {
                @Override
                protected void onLayout(boolean changed, int l, int t, int r, int b) {
                    super.onLayout(changed, l, t, r, b);
                    setPivotX(getWidth());
                }

                @Override
                protected void dispatchDraw(@NonNull Canvas canvas) {
                    // [DICTATION] faded under the dictation controls regardless of the composer's own attach animations
                    if (dictationButtonsHidden >= 1f) return;
                    if (dictationButtonsHidden > 0f) {
                        final int sc = canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), (int) (255 * (1f - dictationButtonsHidden)));
                        super.dispatchDraw(canvas);
                        canvas.restoreToCount(sc);
                        return;
                    }
                    super.dispatchDraw(canvas);
                }
            };
            attachLayout.setOrientation(LinearLayout.HORIZONTAL);
            attachLayout.setEnabled(false);
            attachLayout.setClipChildren(false);
            messageEditTextContainer.addView(attachLayout, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, DEFAULT_HEIGHT, Gravity.BOTTOM | Gravity.RIGHT, 0, 0, DEFAULT_HEIGHT, 0));

            if (chatMode != ChatActivity.MODE_WELCOME_MESSAGES) {
                notifyButton = new ImageView(context);
                notifySilentDrawable = new CrossOutDrawable(context, R.drawable.input_notify_on, Theme.key_glass_defaultIcon);
                notifyButton.setImageDrawable(notifySilentDrawable);
                notifySilentDrawable.setCrossOut(silent, false);
                notifyButton.setContentDescription(silent ? getString("AccDescrChanSilentOn", R.string.AccDescrChanSilentOn) : getString("AccDescrChanSilentOff", R.string.AccDescrChanSilentOff));
                ThemeBind.colorFilter(notifyButton, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);
                notifyButton.setScaleType(ImageView.ScaleType.CENTER);
                ThemeBind.selectorBackground(notifyButton, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
                notifyButton.setVisibility(canWriteToChannel && (delegate == null || !delegate.hasScheduledMessages()) ? VISIBLE : GONE);
                attachLayout.addView(notifyButton, LayoutHelper.createLinear(DEFAULT_HEIGHT, DEFAULT_HEIGHT));
                notifyButton.setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (fragment == null) return;
                        silent = !silent;
                        if (notifySilentDrawable == null) {
                            notifySilentDrawable = new CrossOutDrawable(context, R.drawable.input_notify_on, Theme.key_glass_defaultIcon);
                        }
                        notifySilentDrawable.setCrossOut(silent, true);
                        notifyButton.setImageDrawable(notifySilentDrawable);
                        MessagesController.getNotificationsSettings(currentAccount).edit().putBoolean("silent_" + dialog_id, silent).commit();
                        NotificationsController.getInstance(currentAccount).updateServerNotificationsSettings(dialog_id, fragment == null ? 0 : fragment.getTopicId());
                        UndoView undoView = fragment.getUndoView();
                        if (undoView != null) {
                            undoView.showWithAction(0, !silent ? UndoView.ACTION_NOTIFY_ON : UndoView.ACTION_NOTIFY_OFF, null);
                        }
                        notifyButton.setContentDescription(silent ? getString("AccDescrChanSilentOn", R.string.AccDescrChanSilentOn) : getString("AccDescrChanSilentOff", R.string.AccDescrChanSilentOff));
                        updateFieldHint(true);
                    }
                });
            }

            attachButton = new ImageView(context) {
                @Override
                public boolean dispatchTouchEvent(MotionEvent event) {
                    if (getAlpha() < 0.5f || dictationButtonsHidden > 0f) return false;
                    return super.dispatchTouchEvent(event);
                }

                @Override
                public void draw(@NonNull Canvas canvas) {
                    // [DICTATION] hidden under the dictation controls whatever the composer's own attach animations
                    // (a transition resetting its alpha showed it over the ■ / send button while listening)
                    if (dictationButtonsHidden >= 1f) return;
                    if (dictationButtonsHidden > 0f) {
                        final int sc = canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), (int) (255 * (1f - dictationButtonsHidden)));
                        super.draw(canvas);
                        canvas.restoreToCount(sc);
                        return;
                    }
                    super.draw(canvas);
                }
            };
            attachButton.setScaleType(ImageView.ScaleType.CENTER);
            ThemeBind.colorFilter(attachButton, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);
            attachButton.setImageResource(R.drawable.msg_input_attach2);
            ThemeBind.selectorBackground(attachButton, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
            messageEditTextContainer.addView(attachButton, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.BOTTOM | Gravity.RIGHT));
            attachButton.setOnClickListener(v -> {
                if (adjustPanLayoutHelper != null && adjustPanLayoutHelper.animationInProgress() || attachLayoutPaddingAlpha == 0f) {
                    return;
                }
                delegate.didPressAttachButton();
            });
            attachButton.setContentDescription(getString(R.string.AccDescrAttachButton));
            updateFieldRight(1);
        }

        aiButton = new ImageView(context);
        aiButton.setImageDrawable(aiButtonIcon = new AiButtonDrawable(context));
        aiButton.setScaleType(ImageView.ScaleType.CENTER);
        ThemeBind.colorFilter(aiButton, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);
        ThemeBind.selectorBackground(aiButton, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP, dp(16)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        textFieldContainer.addView(aiButton, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.TOP | Gravity.LEFT, 0, 1, 0, 0));
        aiButton.setContentDescription(getString(R.string.AIEditor));
        ScaleStateListAnimator.apply(aiButton);
        aiButton.setOnClickListener(v -> {
            MessagesController.getGlobalMainSettings().edit().putInt("aihintshown", 3).apply();
            final long dialogId = parentFragment != null ? parentFragment.getDialogId() : dialog_id;
            if (richDraftActive) {
                if (richDraftMessage == null) return;
                new AIEditorAlert(getContext(), resourcesProvider)
                    .setText(richDraftMessage)
                    .setOnUseRich(this::saveRichDraft)
                    .setOnSendRich(dialogId, (rich, scheduleDate, scheduleRepeatPeriod, notify) -> {
                        saveRichDraft(rich);
                        if (isInScheduleMode() && scheduleDate == 0) {
                            AlertsCreator.createScheduleDatePickerDialog(parentActivity, dialogId, new AlertsCreator.ScheduleDatePickerDelegate() {
                                @Override
                                public void didSelectDate(boolean notify2, int scheduleDate2, int scheduleRepeatPeriod2) {
                                    sendMessageInternal(notify2, scheduleDate2, scheduleRepeatPeriod2, 0, true);
                                }
                            }, resourcesProvider);
                        } else {
                            sendMessageInternal(notify, scheduleDate, scheduleRepeatPeriod, 0, true);
                        }
                    })
                    .show();
                return;
            }
            if (messageEditText == null) return;
            new AIEditorAlert(getContext(), resourcesProvider)
                .setText(messageEditText.getText())
                .setOnAlwaysChanged(this::updateAiAlways) // [AI-ALWAYS]
                .setOnUse(text -> {
                    messageEditText.setText(text);
                    messageEditText.setSelection(text.length(), text.length());
                })
                .setOnSend(dialogId, editingMessageObject != null, (text, scheduleDate, scheduleRepeatPeriod, notify) -> {
                    messageEditText.setText(text);
                    if (editingMessageObject != null) {
                        doneEditingMessage();
                    } else {
                        if (isInScheduleMode() && scheduleDate == 0) {
                            AlertsCreator.createScheduleDatePickerDialog(parentActivity, dialogId, new AlertsCreator.ScheduleDatePickerDelegate() {
                                @Override
                                public void didSelectDate(boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
                                    final boolean shownDialog = sendMessageInternal(notify, scheduleDate, scheduleRepeatPeriod, 0, true);
                                    if (messageSendPreview != null) {
                                        messageSendPreview.dismiss(!shownDialog);
                                        messageSendPreview = null;
                                    }
                                }
                            }, resourcesProvider);
                        } else {
                            sendMessageInternal(notify, scheduleDate, scheduleRepeatPeriod, 0, true);
                        }
                    }
                })
                .show();
        });
        aiButton.setVisibility(View.GONE);
        aiButton.setAlpha(0.0f);
        aiButton.setScaleX(0.6f);
        aiButton.setScaleY(0.6f);

        richButton = new ImageView(context);
        richButton.setImageResource(R.drawable.iv_fullscreen);
        richButton.setScaleType(ImageView.ScaleType.CENTER);
        ThemeBind.colorFilter(richButton, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);
        ThemeBind.selectorBackground(richButton, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP, dp(16)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        textFieldContainer.addView(richButton, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.TOP | Gravity.RIGHT, 0, 1, 0, 0));
        richButton.setContentDescription(getString(R.string.ArticleEditor));
        ScaleStateListAnimator.apply(richButton);
        richButton.setOnClickListener(v -> openRichEditor());
        richButton.setVisibility(View.GONE);
        richButton.setAlpha(0.0f);
        richButton.setScaleX(0.6f);
        richButton.setScaleY(0.6f);

        if (audioToSend != null) {
            createRecordAudioPanel();
        }

        sendOutlineView = new ImageView(context);
        sendOutlineView.setImageResource(R.drawable.send_outline);
        sendOutlineView.setScaleType(ImageView.ScaleType.CENTER);
        sendOutlineView.setVisibility(View.GONE);
        ThemeBind.colorFilter(sendOutlineView, Theme.key_telegram_color, resourcesProvider, PorterDuff.Mode.SRC_IN);
        textFieldContainer.addView(sendOutlineView, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.BOTTOM | Gravity.RIGHT));

        sendButtonContainer = new FrameLayout(context) {
            @Override
            protected void onSizeChanged(int w, int h, int oldw, int oldh) {
                super.onSizeChanged(w, h, oldw, oldh);
                setPivotX(w - dp(22));
                setPivotY(h - dp(22));
            }

            @Override
            protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
                if (child == sendButton && textTransitionIsRunning) {
                    return true;
                }
                return super.drawChild(canvas, child, drawingTime);
            }

            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                if (!isSendButtonEnabled()) {
                    return false;
                }
                return super.dispatchTouchEvent(ev);
            }

            @Override
            public boolean dispatchHoverEvent(MotionEvent event) {
                // the container is wider than its buttons and covers the attach button, don't steal explore-by-touch there
                if (event.getAction() != MotionEvent.ACTION_HOVER_EXIT && !isOverShownButton(event.getX(), event.getY())) {
                    return false;
                }
                return super.dispatchHoverEvent(event);
            }

            private boolean isOverShownButton(float x, float y) {
                for (int i = 0; i < getChildCount(); ++i) {
                    final View child = getChildAt(i);
                    if (child.getVisibility() != VISIBLE || child.getAlpha() <= 0f) {
                        continue;
                    }
                    final float right = child.getX() + child.getWidth();
                    final float left = child == sendButton ? right - sendButton.width() : child.getX();
                    if (x >= left && x < right && y >= child.getY() && y < child.getY() + child.getHeight()) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            public boolean onTouchEvent(MotionEvent event) {
                if (!isSendButtonEnabled()) {
                    return false;
                }
                return super.onTouchEvent(event);
            }
        };
        sendButtonContainer.setClipChildren(false);
        sendButtonContainer.setClipToPadding(false);
        textFieldContainer.addView(sendButtonContainer, LayoutHelper.createFrame(100, DEFAULT_HEIGHT, Gravity.BOTTOM | Gravity.RIGHT));

        audioVideoButtonContainer = new FrameLayout(context) {

            @Override
            public void setVisibility(int visibility) {
                super.setVisibility(visibility);
            }

            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                if (isLiveComment) return false;
                return true;
            }

            @Override
            public boolean onTouchEvent(MotionEvent motionEvent) {
                if (isLiveComment) return false;
                if (dictGestureCommitted) { // [DICTATION] after the commit: moving back or lifting does nothing (no send, no cancel)
                    final int am = motionEvent.getActionMasked();
                    if (am == MotionEvent.ACTION_UP || am == MotionEvent.ACTION_CANCEL || am == MotionEvent.ACTION_DOWN) {
                        dictGestureCommitted = false;
                        if (am != MotionEvent.ACTION_DOWN) return true;
                    } else {
                        return true;
                    }
                }
                createRecordCircle();
                if (motionEvent.getAction() == MotionEvent.ACTION_DOWN) {
                    if (recordCircle.isSendButtonVisible()) {
                        if (dictHoldMode && !isInVideoMode()) { // [DICT-VOICE] the locked circle sends the text, not the voice
                            dictVoiceSend();
                            getParent().requestDisallowInterceptTouchEvent(true);
                            return true;
                        }
                        if (!hasRecordVideo || calledRecordRunnable) {
                            startedDraggingX = -1;
                            if (hasRecordVideo && isInVideoMode()) {
                                if (AlertsCreator.needsPaidMessageAlert(currentAccount, dialog_id)) {
                                    if (slideText != null) {
                                        slideText.setEnabled(false);
                                    }
                                    delegate.toggleVideoRecordingPause();
                                    AlertsCreator.ensurePaidMessageConfirmation(currentAccount, dialog_id, 1, payStars -> {
                                        sendMessageInternal(true, 0, 0, payStars, false);
                                    });
                                    return true;
                                }
                                delegate.needStartRecordVideo(1, true, 0, 0, voiceOnce ? 0x7FFFFFFF : 0, effectId, 0);
                                sendButton.setEffect(effectId = 0);
                            } else {
                                if (recordingAudioVideo && isInScheduleMode()) {
                                    AlertsCreator.createScheduleDatePickerDialog(parentActivity, parentFragment.getDialogId(), (notify, scheduleDate, scheduleRepeatPeriod) -> MediaController.getInstance().stopRecording(1, notify, scheduleDate, false, 0), () -> MediaController.getInstance().stopRecording(0, false, 0, false, 0), resourcesProvider);
                                }
                                if (AlertsCreator.needsPaidMessageAlert(currentAccount, dialog_id)) {
                                    if (isInVideoMode()) {
                                        if (slideText != null) {
                                            slideText.setEnabled(false);
                                        }
                                        delegate.toggleVideoRecordingPause();
                                    } else {
                                        if (sendButtonVisible) {
                                            calledRecordRunnable = true;
                                        }
                                        MediaController.getInstance().toggleRecordingPause(voiceOnce);
                                        delegate.needStartRecordAudio(0);
                                        if (slideText != null) {
                                            slideText.setEnabled(false);
                                        }
                                    }
                                    AlertsCreator.ensurePaidMessageConfirmation(currentAccount, dialog_id, 1, payStars -> {
                                        sendMessageInternal(true, 0, 0, payStars, false);
                                    });
                                    return true;
                                }
                                MediaController.getInstance().stopRecording(isInScheduleMode() ? 3 : 1, true, 0, voiceOnce, 0);
                                delegate.needStartRecordAudio(0);
                            }
                            recordingAudioVideo = false;
                            messageTransitionIsRunning = false;
                            AndroidUtilities.runOnUIThread(moveToSendStateRunnable = () -> {
                                moveToSendStateRunnable = null;
                                updateRecordInterface(RECORD_STATE_SENDING, true);
                            }, 200);
                        }
                        getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    }

                    TLRPC.Chat chat = parentFragment == null ? null : parentFragment.getCurrentChat();
                    TLRPC.UserFull userFull = parentFragment == null ? userInfo : parentFragment.getCurrentUserInfo();
                    if (!dictHoldMode && (chat != null && !(ChatObject.canSendVoice(chat) || (ChatObject.canSendRoundVideo(chat) && hasRecordVideo)) || userFull != null && userFull.voice_messages_forbidden)) {
                        delegate.needShowMediaBanHint();
                        return true;
                    }

                    // [DICTATION] origin of the 45° aim vector; a new recording closes a finished dictation's island
                    dictDownX = motionEvent.getX();
                    dictDownY = motionEvent.getY();
                    dictExit = false;
                    dictGestureCommitted = false;
                    if (controlsView != null) {
                        controlsView.dictCommitFlash = false;
                        controlsView.dictCommitT.set(0f, true);
                    }
                    dictAiming = dictHover = false;
                    dictAim = 0;
                    if (dictation != null && dictation.isActive()) {
                        dictation.finishAll();
                    }
                    if (hasRecordVideo) {
                        calledRecordRunnable = false;
                        recordAudioVideoRunnableStarted = true;
                        AndroidUtilities.runOnUIThread(recordAudioVideoRunnable, 150);
                    } else {
                        recordAudioVideoRunnable.run();
                    }
                    return true;
                } else if (motionEvent.getAction() == MotionEvent.ACTION_UP || motionEvent.getAction() == MotionEvent.ACTION_CANCEL) {
                    // [DICTATION] released on the "→A" target → the recording turns into dictation
                    final boolean dictRelease = motionEvent.getAction() == MotionEvent.ACTION_UP && dictHover && recordingAudioVideo;
                    dictAiming = dictHover = false;
                    dictAim = 0;
                    if (dictRelease) {
                        startDictationFromRecording();
                        return true;
                    }
                    if (motionEvent.getAction() == MotionEvent.ACTION_CANCEL && recordingAudioVideo) {
                        if (slideToCancelProgress < 0.7f) {
                            if (hasRecordVideo && isInVideoMode()) {
                                CameraController.getInstance().cancelOnInitRunnable(onFinishInitCameraRunnable);
                                delegate.needStartRecordVideo(2, true, 0, 0, voiceOnce ? 0x7FFFFFFF : 0, effectId, 0);
                                sendButton.setEffect(effectId = 0);
                            } else {
                                delegate.needStartRecordAudio(0);
                                MediaController.getInstance().stopRecording(0, false, 0, voiceOnce, 0);
                            }
                            millisecondsRecorded = 0;
                            recordingAudioVideo = false;
                            updateRecordInterface(RECORD_STATE_CANCEL_BY_GESTURE, true);
                        } else {
                            sendButtonVisible = true;
                            startLockTransition();
                        }
                        return false;
                    }
                    if (recordCircle != null && recordCircle.isSendButtonVisible() || recordedAudioPanel != null && recordedAudioPanel.getVisibility() == VISIBLE) {
                        if (recordAudioVideoRunnableStarted) {
                            AndroidUtilities.cancelRunOnUIThread(recordAudioVideoRunnable);
                        }
                        return false;
                    }

                    float x = motionEvent.getX() + audioVideoButtonContainer.getX();
                    float dist = (x - startedDraggingX);
                    float alpha = 1.0f + dist / distCanMove;
                    if (alpha < 0.45) {
                        if (dictHoldMode && dictation != null && dictation.isEmbedded()) { // [DICT-VOICE]
                            dictation.cancelEmbedded();
                        } else if (hasRecordVideo && isInVideoMode()) {
                            CameraController.getInstance().cancelOnInitRunnable(onFinishInitCameraRunnable);
                            delegate.needStartRecordVideo(2, true, 0, 0, voiceOnce ? 0x7FFFFFFF : 0, effectId, 0);
                            sendButton.setEffect(effectId = 0);
                        } else {
                            delegate.needStartRecordAudio(0);
                            MediaController.getInstance().stopRecording(0, false, 0, voiceOnce, 0);
                        }
                        millisecondsRecorded = 0;
                        recordingAudioVideo = false;
                        updateRecordInterface(RECORD_STATE_CANCEL_BY_GESTURE, true);
                    } else {
                        if (recordAudioVideoRunnableStarted) {
                            AndroidUtilities.cancelRunOnUIThread(recordAudioVideoRunnable);
                            if (dictHoldMode) {
                                // [DICT-VOICE] a tap: no video mode to switch to (it's forbidden too), nothing to say
                            } else if (sendVoiceEnabled && sendRoundEnabled) {
                                delegate.onSwitchRecordMode(!isInVideoMode());
                                setRecordVideoButtonVisible(!isInVideoMode(), true);
                            } else {
                                delegate.needShowMediaBanHint();
                            }
                            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                            sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED);
                        } else if (!hasRecordVideo || calledRecordRunnable) {
                            startedDraggingX = -1;
                            if (hasRecordVideo && isInVideoMode()) {
                                if (AlertsCreator.needsPaidMessageAlert(currentAccount, dialog_id)) {
                                    if (slideText != null) {
                                        slideText.setEnabled(false);
                                    }
                                    delegate.toggleVideoRecordingPause();
                                    AlertsCreator.ensurePaidMessageConfirmation(currentAccount, dialog_id, 1, payStars -> {
                                        sendMessageInternal(true, 0, 0, payStars, false);
                                    });
                                    return true;
                                }
                                CameraController.getInstance().cancelOnInitRunnable(onFinishInitCameraRunnable);
                                delegate.needStartRecordVideo(1, true, 0, 0, voiceOnce ? 0x7FFFFFFF : 0, effectId, 0);
                                sendButton.setEffect(effectId = 0);
                            } else if (dictHoldMode) {
                                // [DICT-VOICE] lifted: listening stops, the text stays in the field (Enhance, the bin)
                                dictRecordingStop();
                                return true;
                            } else if (!sendVoiceEnabled) {
                                delegate.needShowMediaBanHint();
                            } else {
                                if (AlertsCreator.needsPaidMessageAlert(currentAccount, dialog_id)) {
                                    if (sendButtonVisible) {
                                        calledRecordRunnable = true;
                                    }
                                    MediaController.getInstance().toggleRecordingPause(voiceOnce);
                                    delegate.needStartRecordAudio(0);
                                    if (slideText != null) {
                                        slideText.setEnabled(false);
                                    }
                                    AlertsCreator.ensurePaidMessageConfirmation(currentAccount, dialog_id, 1, payStars -> {
                                        sendMessageInternal(true, 0, 0, payStars, false);
                                    });
                                    return true;
                                }
                                if (recordingAudioVideo && isInScheduleMode()) {
                                    AlertsCreator.createScheduleDatePickerDialog(parentActivity, parentFragment.getDialogId(), (notify, scheduleDate, scheduleRepeatPeriod) -> MediaController.getInstance().stopRecording(1, notify, scheduleDate, false, 0), () -> MediaController.getInstance().stopRecording(0, false, 0, false, 0), resourcesProvider);
                                }
                                delegate.needStartRecordAudio(0);
                                MediaController.getInstance().stopRecording(isInScheduleMode() ? 3 : 1, true, 0, voiceOnce, 0);
                            }
                            recordingAudioVideo = false;
                            messageTransitionIsRunning = false;
                            AndroidUtilities.runOnUIThread(moveToSendStateRunnable = () -> {
                                moveToSendStateRunnable = null;
                                updateRecordInterface(RECORD_STATE_SENDING, true);
                            }, shouldDrawBackground ? 500 : 0);
                        }
                    }
                    return true;
                } else if (motionEvent.getAction() == MotionEvent.ACTION_MOVE && recordingAudioVideo) {
                    float x = motionEvent.getX();
                    float y = motionEvent.getY();
                    if (recordCircle.isSendButtonVisible()) {
                        return false;
                    }
                    if (updateDictationAim(x, y)) { // [DICTATION] aiming up-left at "→A": lock and slide-to-cancel stay put
                        return true;
                    }
                    if (recordCircle.setLockTranslation(y) == 2) {
                        startLockTransition();
                        return false;
                    } else {
                        recordCircle.setMovingCords(x, y);
                    }

                    if (startedDraggingX == -1) {
                        startedDraggingX = x;
                        distCanMove = (float) (sizeNotifierLayout.getMeasuredWidth() * 0.35);
                        if (distCanMove > dp(140)) {
                            distCanMove = dp(140);
                        }
                    }

                    x = x + audioVideoButtonContainer.getX();
                    float dist = (x - startedDraggingX);
                    float alpha = 1.0f + dist / distCanMove;
                    if (startedDraggingX != -1) {
                        if (alpha > 1) {
                            alpha = 1;
                        } else if (alpha < 0) {
                            alpha = 0;
                        }
                        if (slideText != null) {
                            slideText.setSlideX(alpha);
                        }
                        setSlideToCancelProgress(alpha);
                    }

                    if (alpha == 0) {
                        if (hasRecordVideo && isInVideoMode()) {
                            CameraController.getInstance().cancelOnInitRunnable(onFinishInitCameraRunnable);
                            delegate.needStartRecordVideo(2, true, 0, 0, voiceOnce ? 0x7FFFFFFF : 0, effectId, 0);
                            sendButton.setEffect(effectId = 0);
                        } else {
                            delegate.needStartRecordAudio(0);
                            MediaController.getInstance().stopRecording(0, false, 0, voiceOnce, 0);
                        }
                        recordingAudioVideo = false;
                        updateRecordInterface(RECORD_STATE_CANCEL_BY_GESTURE, true);
                    }
                    return true;
                }
                return true;
            }

            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF backgroundRect = new RectF();

            @Override
            protected void dispatchDraw(@NonNull Canvas canvas) {
                if (!audioVideoButtonContainerForbidden) {
                    float s = 1;
                    if (expandStickersButton != null) {
                        if (expandStickersButton.getVisibility() == View.VISIBLE) {
                            s = 1f - expandStickersButton.getAlpha();
                        }
                    }

                    final float r = dpf2(19);
                    paint.setColor(getThemedColor(Theme.key_chat_messagePanelSend));
                    final float margin = dpf2(3);
                    final float height = dpf2(38);
                    final float width = dpf2(38);
                    backgroundRect.set(
                            getMeasuredWidth() - width - margin,
                            getMeasuredHeight() - height - margin,
                            getMeasuredWidth() - margin,
                            getMeasuredHeight() - margin
                    );

                    canvas.save();
                    canvas.scale(s, s, backgroundRect.centerX(), backgroundRect.centerY());
                    canvas.drawRoundRect(backgroundRect, r, r, paint);
                    canvas.restore();
                }
                super.dispatchDraw(canvas);
            }
        };
        audioVideoButtonContainer.setSoundEffectsEnabled(false);
        sendButtonContainer.addView(audioVideoButtonContainer, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.RIGHT | Gravity.BOTTOM));
        audioVideoButtonContainer.setFocusable(true);
        audioVideoButtonContainer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

//        audioVideoButtonContainer.setOnTouchListener((view, motionEvent) -> {
//            createRecordCircle();
//            if (motionEvent.getAction() == MotionEvent.ACTION_DOWN) {
//                if (recordCircle.isSendButtonVisible()) {
//                    if (!hasRecordVideo || calledRecordRunnable) {
//                        startedDraggingX = -1;
//                        if (hasRecordVideo && isInVideoMode()) {
//                            delegate.needStartRecordVideo(1, true, 0);
//                        } else {
//                            if (recordingAudioVideo && isInScheduleMode()) {
//                                AlertsCreator.createScheduleDatePickerDialog(parentActivity, parentFragment.getDialogId(), (notify, scheduleDate) -> MediaController.getInstance().stopRecording(1, notify, scheduleDate), () -> MediaController.getInstance().stopRecording(0, false, 0), resourcesProvider);
//                            }
//                            MediaController.getInstance().stopRecording(isInScheduleMode() ? 3 : 1, true, 0);
//                            delegate.needStartRecordAudio(0);
//                        }
//                        recordingAudioVideo = false;
//                        messageTransitionIsRunning = false;
//                        AndroidUtilities.runOnUIThread(moveToSendStateRunnable = () -> {
//                            moveToSendStateRunnable = null;
//                            updateRecordInterface(RECORD_STATE_SENDING);
//                        }, 200);
//                    }
//                    getParent().requestDisallowInterceptTouchEvent(true);
//                    return true;
//                }
//                if (parentFragment != null) {
//                    TLRPC.Chat chat = parentFragment.getCurrentChat();
//                    TLRPC.UserFull userFull = parentFragment.getCurrentUserInfo();
//                    if (chat != null && !(ChatObject.canSendVoice(chat) || (ChatObject.canSendRoundVideo(chat) && hasRecordVideo)) || userFull != null && userFull.voice_messages_forbidden) {
//                        delegate.needShowMediaBanHint();
//                        return true;
//                    }
//                }
//                if (hasRecordVideo) {
//                    calledRecordRunnable = false;
//                    recordAudioVideoRunnableStarted = true;
//                    AndroidUtilities.runOnUIThread(recordAudioVideoRunnable, 150);
//                } else {
//                    recordAudioVideoRunnable.run();
//                }
//                return true;
//            } else if (motionEvent.getAction() == MotionEvent.ACTION_UP || motionEvent.getAction() == MotionEvent.ACTION_CANCEL) {
//                if (motionEvent.getAction() == MotionEvent.ACTION_CANCEL && recordingAudioVideo) {
//                    if (recordCircle.slideToCancelProgress < 0.7f) {
//                        if (hasRecordVideo && isInVideoMode()) {
//                            CameraController.getInstance().cancelOnInitRunnable(onFinishInitCameraRunnable);
//                            delegate.needStartRecordVideo(2, true, 0);
//                        } else {
//                            delegate.needStartRecordAudio(0);
//                            MediaController.getInstance().stopRecording(0, false, 0);
//                        }
//                        recordingAudioVideo = false;
//                        updateRecordInterface(RECORD_STATE_CANCEL_BY_GESTURE);
//                    } else {
//                        recordCircle.sendButtonVisible = true;
//                        startLockTransition();
//                    }
//                    return false;
//                }
//                if (recordCircle != null && recordCircle.isSendButtonVisible() || recordedAudioPanel != null && recordedAudioPanel.getVisibility() == VISIBLE) {
//                    if (recordAudioVideoRunnableStarted) {
//                        AndroidUtilities.cancelRunOnUIThread(recordAudioVideoRunnable);
//                    }
//                    return false;
//                }
//
//                float x = motionEvent.getX() + audioVideoButtonContainer.getX();
//                float dist = (x - startedDraggingX);
//                float alpha = 1.0f + dist / distCanMove;
//                if (alpha < 0.45) {
//                    if (hasRecordVideo && isInVideoMode()) {
//                        CameraController.getInstance().cancelOnInitRunnable(onFinishInitCameraRunnable);
//                        delegate.needStartRecordVideo(2, true, 0);
//                    } else {
//                        delegate.needStartRecordAudio(0);
//                        MediaController.getInstance().stopRecording(0, false, 0);
//                    }
//                    recordingAudioVideo = false;
//                    updateRecordInterface(RECORD_STATE_CANCEL_BY_GESTURE);
//                } else {
//                    if (recordAudioVideoRunnableStarted) {
//                        AndroidUtilities.cancelRunOnUIThread(recordAudioVideoRunnable);
//                        if (sendVoiceEnabled && sendRoundEnabled) {
//                            delegate.onSwitchRecordMode(!isInVideoMode());
//                            setRecordVideoButtonVisible(!isInVideoMode(), true);
//                        } else {
//                            delegate.needShowMediaBanHint();
//                        }
//                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
//                        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED);
//                    } else if (!hasRecordVideo || calledRecordRunnable) {
//                        startedDraggingX = -1;
//                        if (hasRecordVideo && isInVideoMode()) {
//                            CameraController.getInstance().cancelOnInitRunnable(onFinishInitCameraRunnable);
//                            delegate.needStartRecordVideo(1, true, 0);
//                        } else if (!sendVoiceEnabled) {
//                            delegate.needShowMediaBanHint();
//                        } else {
//                            if (recordingAudioVideo && isInScheduleMode()) {
//                                AlertsCreator.createScheduleDatePickerDialog(parentActivity, parentFragment.getDialogId(), (notify, scheduleDate) -> MediaController.getInstance().stopRecording(1, notify, scheduleDate), () -> MediaController.getInstance().stopRecording(0, false, 0), resourcesProvider);
//                            }
//                            delegate.needStartRecordAudio(0);
//                            MediaController.getInstance().stopRecording(isInScheduleMode() ? 3 : 1, true, 0);
//                        }
//                        recordingAudioVideo = false;
//                        messageTransitionIsRunning = false;
//                        AndroidUtilities.runOnUIThread(moveToSendStateRunnable = () -> {
//                            moveToSendStateRunnable = null;
//                            updateRecordInterface(RECORD_STATE_SENDING);
//                        }, 500);
//                    }
//                }
//                return true;
//            } else if (motionEvent.getAction() == MotionEvent.ACTION_MOVE && recordingAudioVideo) {
//                float x = motionEvent.getX();
//                float y = motionEvent.getY();
//                if (recordCircle.isSendButtonVisible()) {
//                    return false;
//                }
//                if (recordCircle.setLockTranslation(y) == 2) {
//                    startLockTransition();
//                    return false;
//                } else {
//                    recordCircle.setMovingCords(x, y);
//                }
//
//                if (startedDraggingX == -1) {
//                    startedDraggingX = x;
//                    distCanMove = (float) (sizeNotifierLayout.getMeasuredWidth() * 0.35);
//                    if (distCanMove > AndroidUtilities.dp(140)) {
//                        distCanMove = AndroidUtilities.dp(140);
//                    }
//                }
//
//                x = x + audioVideoButtonContainer.getX();
//                float dist = (x - startedDraggingX);
//                float alpha = 1.0f + dist / distCanMove;
//                if (startedDraggingX != -1) {
//                    if (alpha > 1) {
//                        alpha = 1;
//                    } else if (alpha < 0) {
//                        alpha = 0;
//                    }
//                    if (slideText != null) {
//                        slideText.setSlideX(alpha);
//                    }
//                    if (recordCircle != null) {
//                        recordCircle.setSlideToCancelProgress(alpha);
//                    }
//                }
//
//                if (alpha == 0) {
//                    if (hasRecordVideo && isInVideoMode()) {
//                        CameraController.getInstance().cancelOnInitRunnable(onFinishInitCameraRunnable);
//                        delegate.needStartRecordVideo(2, true, 0);
//                    } else {
//                        delegate.needStartRecordAudio(0);
//                        MediaController.getInstance().stopRecording(0, false, 0);
//                    }
//                    recordingAudioVideo = false;
//                    updateRecordInterface(RECORD_STATE_CANCEL_BY_GESTURE);
//                }
//                return true;
//            }
//            view.onTouchEvent(motionEvent);
//            return true;
//        });

        micOutline = getResources().getDrawable(R.drawable.input_mic).mutate();
        ThemeBind.drawableColorFilter(this, micOutline, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);

        cameraOutline = getResources().getDrawable(R.drawable.input_video).mutate();
        ThemeBind.drawableColorFilter(this, cameraOutline, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);

        audioVideoSendButton = new ChatActivityEnterViewAnimatedIconView(context, 24) {
            private final Rect tmpRectF = new Rect();
            @Override
            public void draw(@NonNull Canvas canvas) {
                if (dictHoldMode) { // [DICT-HOLD] the dictation button's own glyph (whatever the voice / video state)
                    if (dictHoldIcon == null) {
                        dictHoldIcon = getResources().getDrawable(R.drawable.input_dictation).mutate();
                        dictHoldIcon.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
                    }
                    final int cx = getMeasuredWidth() / 2, cy = getMeasuredHeight() / 2, h = dp(12);
                    dictHoldIcon.setBounds(cx - h, cy - h, cx + h, cy + h);
                    dictHoldIcon.draw(canvas);
                } else if (audioVideoButtonContainerForbidden) {
                    tmpRectF.set(0, 0, getMeasuredWidth(), getMeasuredHeight());
                    tmpRectF.inset(dp(7.5f), dp(7.5f));
                    Drawable d = getCurrentState() == State.VIDEO ? cameraOutline : micOutline;
                    d.setBounds(tmpRectF);
                    d.draw(canvas);
                } else {
                    super.draw(canvas);
                }
            }
        };
        audioVideoSendButton.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
//        audioVideoSendButton.setFocusable(true);
//        audioVideoSendButton.setAccessibilityDelegate(mediaMessageButtonsDelegate);
        padding = dp(10f);
        audioVideoSendButton.setPadding(padding, padding, padding, padding);
        audioVideoButtonContainer.addView(audioVideoSendButton, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT));

        cancelBotButton = new ImageView(context);
        cancelBotButton.setVisibility(INVISIBLE);
        cancelBotButton.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        cancelBotButton.setImageDrawable(progressDrawable = new CloseProgressDrawable2() {
            @Override
            protected int getCurrentColor() {
                return Theme.getColor(Theme.key_chat_messagePanelCancelInlineBot);
            }
        });
        cancelBotButton.setContentDescription(getString("Cancel", R.string.Cancel));
        cancelBotButton.setSoundEffectsEnabled(false);
        cancelBotButton.setScaleX(0.1f);
        cancelBotButton.setScaleY(0.1f);
        cancelBotButton.setAlpha(0.0f);
        ThemeBind.selectorBackground(cancelBotButton, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        sendButtonContainer.addView(cancelBotButton, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.RIGHT | Gravity.BOTTOM));
        cancelBotButton.setOnClickListener(view -> {
            String text = messageEditText != null ? messageEditText.getText().toString() : "";
            int idx = text.indexOf(' ');
            if (idx == -1 || idx == text.length() - 1) {
                setFieldText("");
            } else {
                setFieldText(text.substring(0, idx + 1));
            }
        });

        sendButton = new SendButton(context, isInScheduleMode() ? R.drawable.input_schedule : R.drawable.send_plane_24, resourcesProvider, true) {
            @Override
            public boolean isInScheduleMode() {
                return ChatActivityEnterView.this.isInScheduleMode();
            }

            @Override
            public boolean isOpen() {
                return messageSendPreview != null && messageSendPreview.isShowing() || super.isOpen();
            }

            @Override
            public boolean isInactive() {
                return !isInScheduleMode() && slowModeTimer == Integer.MAX_VALUE;
            }

            @Override
            public boolean shouldDrawBackground() {
                return shouldDrawBackground;
            }

            @Override
            public void setAlpha(float alpha) {
                super.setAlpha(alpha);
                updateAttachButtonTranslationX();
            }
        };
        sendButton.setVisibility(INVISIBLE);
        sendButton.setContentDescription(getString(R.string.Send));
        sendButton.setSoundEffectsEnabled(false);
        sendButton.setScaleX(0.1f);
        sendButton.setScaleY(0.1f);
        sendButton.setAlpha(0.0f);
        sendButtonContainer.addView(sendButton, LayoutHelper.createFrame(100, DEFAULT_HEIGHT, Gravity.RIGHT | Gravity.BOTTOM));
        sendButton.setOnClickListener(view -> {
            if ((messageSendPreview != null && messageSendPreview.isShowing()) || (runningAnimationAudio != null && runningAnimationAudio.isRunning()) || moveToSendStateRunnable != null) {
                return;
            }
            sendMessage();
        });
        sendButton.setOnLongClickListener(this::onSendLongClick);
        if (AndroidUtilities.isAccessibilityScreenReaderEnabled()) {
            sendButtonContainer.setOnLongClickListener(this::onSendLongClick);
        }

        sendButtonBlockedByTypingView = new SendButtonBlockedByTypingView(context, resourcesProvider);
        sendButtonBlockedByTypingView.setVisibility(View.INVISIBLE);
        sendButtonBlockedByTypingView.setOnClickListener(v -> {
            if (streamingState == BotForumHelper.SteamingSendButtonState.STOP) {
                if (delegate != null) {
                    delegate.didPressStreamingStop();
                }
            }
        });

        sendButtonContainer.addView(sendButtonBlockedByTypingView, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.RIGHT | Gravity.BOTTOM));

        slowModeButton = new SlowModeBtn(context);
        slowModeButton.setTextSize(16);
        slowModeButton.setVisibility(INVISIBLE);
        slowModeButton.setSoundEffectsEnabled(false);
        slowModeButton.setScaleX(0.1f);
        slowModeButton.setScaleY(0.1f);
        slowModeButton.setAlpha(0.0f);
        slowModeButton.setPadding(dp(14), 0, dp(14), 0);
        slowModeButton.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        slowModeButton.setTextColor(getThemedColor(Theme.key_glass_defaultIcon));
        sendButtonContainer.addView(slowModeButton, LayoutHelper.createFrame(74, DEFAULT_HEIGHT, Gravity.RIGHT | Gravity.BOTTOM));
        slowModeButton.setOnClickListener(v -> {
            if (delegate != null) {
                if (delegate.checkCanRemoveRestrictionsByBoosts()) {
                    return;
                }
                delegate.onUpdateSlowModeButton(slowModeButton, true, slowModeButton.getText());
            }
        });
        slowModeButton.setOnLongClickListener(v -> {
            if (messageEditText == null || messageEditText.length() <= 0) {
                return false;
            }
            return onSendLongClick(v);
        });

        SharedPreferences sharedPreferences = MessagesController.getGlobalEmojiSettings();
        keyboardHeight = sharedPreferences.getInt("kbd_height", dp(200));
        keyboardHeightLand = sharedPreferences.getInt("kbd_height_land3", dp(200));

        setRecordVideoButtonVisible(false, false);
        checkSendButton(false);
        checkChannelRights();

        createMessageEditText();
    }

    public void setViewParentForEmoji(ViewGroup viewParent) {
        viewParentForEmojiView = viewParent;
    }

    private long paidMessagesPrice;
    public void updateSendButtonPaid() {
        long paidMessagesPrice = getStarsPrice();
        if (paidMessagesPrice > 0) {
            paidMessagesPrice *= getMessagesCount();
        }
        if (this.paidMessagesPrice != paidMessagesPrice) {
            final View oldSendButton = getSendButtonInternal();
            this.paidMessagesPrice = paidMessagesPrice;
            final View newSendButton = getSendButtonInternal();
            if (oldSendButton != newSendButton) {
                newSendButton.setVisibility(oldSendButton.getVisibility());
                newSendButton.setAlpha(oldSendButton.getAlpha());
                newSendButton.setScaleX(oldSendButton.getScaleX());
                newSendButton.setScaleY(oldSendButton.getScaleY());

                oldSendButton.setVisibility(View.GONE);
            }
            sendButton.setStarsPrice(paidMessagesPrice, 1);
            updateFieldRight(lastAttachVisible);
        }
        if (isLiveComment) {
            createCaptionLimitView();
            int newLimit = areLiveCommentsFree() ? HighlightMessageSheet.getMaxLength(currentAccount) : HighlightMessageSheet.getTierOption(currentAccount, (int) paidMessagesPrice, HighlightMessageSheet.TIER_LENGTH);
            if (currentLimit != newLimit) {
                currentLimit = newLimit;
                int beforeLimit;
                if (currentLimit > 0 && (beforeLimit = currentLimit - codePointCount) <= (isLiveComment ? 5 : 100)) {
                    if (beforeLimit < -9999) {
                        beforeLimit = -9999;
                    }
                    createCaptionLimitView();
                    captionLimitView.setNumber(beforeLimit, captionLimitView.getVisibility() == View.VISIBLE);
                    if (captionLimitView.getVisibility() != View.VISIBLE) {
                        captionLimitView.setVisibility(View.VISIBLE);
                        captionLimitView.setAlpha(0);
                        captionLimitView.setScaleX(0.5f);
                        captionLimitView.setScaleY(0.5f);
                    }
                    captionLimitView.animate().setListener(null).cancel();
                    captionLimitView.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(100).start();
                    captionLimitView.setTextColor(getThemedColor(beforeLimit < 0 ? Theme.key_text_RedRegular : Theme.key_windowBackgroundWhiteGrayText));
                } else if (captionLimitView != null) {
                    captionLimitView.animate().alpha(0).scaleX(0.5f).scaleY(0.5f).setDuration(100).setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            captionLimitView.setVisibility(View.GONE);
                        }
                    });
                }
            }
        }
    }

    public void setOnSendButtonLongClick(OnLongClickListener listener) {
        sendButton.setOnLongClickListener(listener != null ? listener : this::onSendLongClick);
    }

    public long getStarsPrice() {
        return parentFragment != null ?
                parentFragment.getMessagesController().getSendPaidMessagesStars(parentFragment.getDialogId()) :
                MessagesController.getInstance(currentAccount).getSendPaidMessagesStars(dialog_id);
    }

    public boolean areLiveCommentsFree() {
        return false;
    }

    public int getMessagesCount() {
        int count = 0;
        if (parentFragment != null && parentFragment.messagePreviewParams != null) {
            count += parentFragment.messagePreviewParams.getForwardedMessagesCount();
        }
        if (messageEditText != null && !TextUtils.isEmpty(messageEditText.getText())) {
            String textFinal = SendMessagesHelper.getTrimmedString(messageEditText.getText().toString());
            final int limit = accountInstance.getMessagesController().getMaxMessageLength();
            if (textFinal.length() != 0) {
                count += (int) Math.ceil(textFinal.length() / (float) limit);
            } else {
                count++;
            }
        } else if (hasAudioToSend()) {
            count++;
        }
        return Math.max(1, count);
    }

    private void createCaptionLimitView() {
        if (captionLimitView != null) {
            return;
        }

        captionLimitView = new NumberTextView(getContext());
        captionLimitView.setVisibility(View.GONE);
        captionLimitView.setTextSize(15);
        captionLimitView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        captionLimitView.setTypeface(AndroidUtilities.bold());
        captionLimitView.setCenterAlign(true);
        addView(captionLimitView, Math.min(2, getChildCount()), LayoutHelper.createFrame(DEFAULT_HEIGHT, 20, Gravity.BOTTOM | Gravity.RIGHT, 3, 0, 0, DEFAULT_HEIGHT));
    }

    private void createScheduledButton() {
        if (scheduledButton != null || parentFragment == null) {
            return;
        }

        final Drawable drawable1 = getContext().getResources().getDrawable(R.drawable.input_calendar1).mutate();
        final Drawable drawable2 = getContext().getResources().getDrawable(R.drawable.input_calendar2).mutate();
        ThemeBind.drawableColorFilter(this, drawable1, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);
        ThemeBind.drawableColorFilter(this, drawable2, Theme.key_chat_recordedVoiceDot, resourcesProvider, PorterDuff.Mode.MULTIPLY);
        CombinedDrawable combinedDrawable = new CombinedDrawable(drawable1, drawable2);

        scheduledButton = new ImageView(getContext()) {
            private float innerTranslationX;
            @Override
            public float getTranslationX() {
                return innerTranslationX;
            }
            @Override
            public void setTranslationX(float translationX) {
                innerTranslationX = translationX;
                super.setTranslationX(
                    dp(-DEFAULT_HEIGHT) +
                    innerTranslationX + attachLayoutPaddingTranslationX + attachLayoutTranslationX +
                    dp(giftButton != null && giftButton.getVisibility() == View.VISIBLE ? -DEFAULT_HEIGHT : 0) * (giftButton == null ? 0 : giftButton.getAlpha()) +
                    dp(botButton != null && botButton.getVisibility() == VISIBLE ? -DEFAULT_HEIGHT : 0) * (botButton == null ? 0 : botButton.getAlpha())
                );
            }
        };
        scheduledButton.setImageDrawable(combinedDrawable);
        scheduledButton.setVisibility(GONE);
        scheduledButton.setContentDescription(getString(R.string.ScheduledMessages));
        scheduledButton.setScaleType(ImageView.ScaleType.CENTER);
        ThemeBind.selectorBackground(scheduledButton, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        messageEditTextContainer.addView(scheduledButton, 2, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.BOTTOM | Gravity.RIGHT));
        scheduledButton.setOnClickListener(v -> {
            if (delegate != null) {
                delegate.openScheduledMessages();
            }
        });
        scheduledButton.setTranslationX(0);
    }

    private ValueAnimator animateScheduledTranslationX(float to) {
        ValueAnimator va = ValueAnimator.ofFloat(scheduledButton.getTranslationX(), to);
        va.addUpdateListener(a -> {
            scheduledButton.setTranslationX((float) a.getAnimatedValue());
        });
        return va;
    }

    private void createGiftButton() {
        if (giftButton != null || parentFragment == null) {
            return;
        }

        giftButton = new ImageView(getContext()) {
            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                post(ChatActivityEnterView.this::checkBirthdayHint);
            }
            @Override
            public void setAlpha(float alpha) {
                super.setAlpha(alpha);
                if (scheduledButton != null) {
                    scheduledButton.setTranslationX(scheduledButton.getTranslationX());
                }
            }
        };
        giftButton.setImageResource(R.drawable.msg_input_gift);
        ThemeBind.colorFilter(giftButton, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);
        giftButton.setVisibility(GONE);
        giftButton.setContentDescription(getString(R.string.GiftPremium));
        giftButton.setScaleType(ImageView.ScaleType.CENTER);
        ThemeBind.selectorBackground(giftButton, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        attachLayout.addView(giftButton, 0, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.CENTER_VERTICAL | Gravity.RIGHT));
        giftButton.setOnClickListener(v -> {
            SharedPreferences.Editor edit = MessagesController.getInstance(currentAccount).getMainSettings().edit();
            if (BirthdayController.isToday(parentFragment.getCurrentUserInfo())) {
                edit.putBoolean(Calendar.getInstance().get(Calendar.YEAR) + "show_gift_for_" + parentFragment.getDialogId(), false);
            } else {
                edit.putBoolean("show_gift_for_" + parentFragment.getDialogId(), false);
            }
            if (
                MessagesController.getInstance(currentAccount).giftAttachMenuIcon &&
                MessagesController.getInstance(currentAccount).giftTextFieldIcon
            ) {
                edit.putBoolean("show_gift_for_" + parentFragment.getDialogId(), false);
            }
            edit.apply();

            final TLRPC.UserFull myUserInfo = MessagesController.getInstance(currentAccount).getUserFull(UserConfig.getInstance(currentAccount).getClientUserId());
            if (!(getParentFragment().getCurrentUserInfo() != null && getParentFragment().getCurrentUserInfo().display_gifts_button || myUserInfo != null && myUserInfo.display_gifts_button)) {
                AndroidUtilities.updateViewVisibilityAnimated(giftButton, false);
            }

            TLRPC.User user = getParentFragment().getCurrentUser();
            if (user == null) return;
            final boolean birthday = getParentFragment().getCurrentUserInfo() != null && BirthdayController.isToday(getParentFragment().getCurrentUserInfo().birthday);
            final AlertDialog progressDialog = new AlertDialog(getContext(), AlertDialog.ALERT_TYPE_SPINNER);
            progressDialog.showDelayed(200);
            final int reqId = BoostRepository.loadGiftOptions(currentAccount, null, loadedOptions -> {
                progressDialog.dismiss();
                loadedOptions = BoostRepository.filterGiftOptions(loadedOptions, 1);
                loadedOptions = BoostRepository.filterGiftOptionsByBilling(loadedOptions);
                new GiftSheet(getContext(), currentAccount, user.id, loadedOptions, null).setBirthday(birthday).show();
            });
            progressDialog.setOnCancelListener(di -> {
                parentFragment.getConnectionsManager().cancelRequest(reqId, true);
            });
        });
    }

    public void createSuggestionButton() {
        if (suggestButton != null) {
            return;
        }

        suggestButton = new ImageView(getContext());
        suggestButton.setScaleType(ImageView.ScaleType.CENTER);
        ThemeBind.colorFilter(suggestButton, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);
        suggestButton.setImageResource(R.drawable.input_suggest_paid_24);
        ThemeBind.selectorBackground(suggestButton, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        if (isLiveComment) {
            suggestButton.setTranslationX(dp(42));
            textFieldContainer.addView(suggestButton, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.BOTTOM | Gravity.RIGHT, 0, 0, 6 + DEFAULT_HEIGHT, 0));
        } else {
            attachLayout.addView(suggestButton, 0, LayoutHelper.createLinear(DEFAULT_HEIGHT, DEFAULT_HEIGHT));
        }
        suggestButton.setOnClickListener(v -> {
            if (adjustPanLayoutHelper != null && adjustPanLayoutHelper.animationInProgress() || attachLayoutPaddingAlpha == 0f) {
                return;
            }
            delegate.didPressSuggestionButton();
        });
        suggestButton.setContentDescription(getString(R.string.AccDescrAttachButton));
    }

    private boolean suggestButtonVisible;
    private ValueAnimator suggestButtonAppear;
    public void setSuggestionButtonVisible(boolean visible, boolean animated) {
        if (suggestButtonVisible == visible && animated) return;
        if (suggestButton == null) {
            if (visible || isLiveComment) {
                createSuggestionButton();
            } else {
                return;
            }
        }
        final boolean changed = suggestButtonVisible != visible;
        suggestButtonVisible = visible;

        final float s = visible ? 1 : 0.6f;
        final float alpha = visible ? 1 : 0;

        suggestButton.setEnabled(visible);
        suggestButton.setClickable(visible);
        if (suggestButtonAppear != null) {
            suggestButtonAppear.cancel();
            suggestButtonAppear = null;
        }
        if (animated) {
            if (isLiveComment) {
                suggestButton.setVisibility(View.VISIBLE);
            }
            suggestButtonAppear = ValueAnimator.ofFloat(suggestButton.getAlpha(), alpha);
            suggestButtonAppear.addUpdateListener(a -> {
                final float t = (float) a.getAnimatedValue();
                suggestButton.setScaleX(lerp(0.6f, 1, t));
                suggestButton.setScaleY(lerp(0.6f, 1, t));
                suggestButton.setAlpha(t);
            });
            suggestButtonAppear.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (isLiveComment) {
                        suggestButton.setVisibility(visible ? View.VISIBLE : View.GONE);
                    }
                }
            });
            suggestButtonAppear.setDuration(220);
            suggestButtonAppear.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            suggestButtonAppear.start();
        } else {
            suggestButton.setScaleX(s);
            suggestButton.setScaleY(s);
            suggestButton.setAlpha(alpha);
            if (isLiveComment) {
                suggestButton.setVisibility(visible ? View.VISIBLE : View.GONE);
            }
        }

        updateFieldRight(lastAttachVisible);
        if (changed) {
            checkSendButton(true);
        }
    }

    private void createBotButton() {
        if (botButton != null) {
            return;
        }
        botButton = new ImageView(getContext()) {
            @Override
            public void setAlpha(float alpha) {
                super.setAlpha(alpha);
                if (scheduledButton != null) {
                    scheduledButton.setTranslationX(scheduledButton.getTranslationX());
                }
            }
        };
        botButton.setImageDrawable(botButtonDrawable = new ReplaceableIconDrawable(getContext()));
        ThemeBind.drawableColorFilter(this, botButtonDrawable, Theme.key_glass_defaultIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);
        botButtonDrawable.setIcon(R.drawable.input_bot2, false);
        botButton.setScaleType(ImageView.ScaleType.CENTER);
        ThemeBind.selectorBackground(botButton, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        botButton.setVisibility(GONE);
        AndroidUtilities.updateViewVisibilityAnimated(botButton, false, 0.1f, false);
        attachLayout.addView(botButton, 0, LayoutHelper.createLinear(DEFAULT_HEIGHT, DEFAULT_HEIGHT));
        botButton.setOnClickListener(v -> {
//            if (hasBotWebView() && botCommandsMenuIsShowing()) {
//                botWebViewMenuContainer.dismiss(v::callOnClick);
//                return;
//            }
            if (searchingType != 0) {
                setSearchingTypeInternal(0, false);
                emojiView.closeSearch(false);
                if (messageEditText != null) {
                    messageEditText.requestFocus();
                }
            }
            if (botReplyMarkup != null) {
                if (!isPopupShowing() || currentPopupContentType != POPUP_CONTENT_BOT_KEYBOARD) {
                    showPopup(1, POPUP_CONTENT_BOT_KEYBOARD);
                } else if (isPopupShowing() && currentPopupContentType == POPUP_CONTENT_BOT_KEYBOARD) {
                    showPopup(0, POPUP_CONTENT_BOT_KEYBOARD, true, false);
                }
            } else if (hasBotCommands || hasQuickReplies) {
                setFieldText("/");
                if (messageEditText != null) {
                    messageEditText.requestFocus();
                }
                openKeyboard();
            }
            if (stickersExpanded) {
                setStickersExpanded(false, false, false);
            }
        });
    }

    private void createDoneButton(boolean bounceable) {
        if (doneButton != null) {
            return;
        }

        doneButton = new SendButton(getContext(), R.drawable.input_done, resourcesProvider, true) {
            @Override
            public boolean isOpen() {
                return true;
            }

            @Override
            public boolean isInactive() {
                return !doneButtonEnabled;
            }
        };
        doneButton.setContentDescription(getString(R.string.EditMessage));
        if (bounceable) {
            ScaleStateListAnimator.apply(doneButton);
        }
        textFieldContainer.addView(doneButton, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.BOTTOM | Gravity.RIGHT));
    }

    private void createExpandStickersButton() {
        if (expandStickersButton != null) {
            return;
        }
        expandStickersButton = new ImageView(getContext()) {
            @Override
            public void setAlpha(float alpha) {
                super.setAlpha(alpha);
                if (audioVideoButtonContainer != null) {
                    audioVideoButtonContainer.invalidate();
                }
            }

            @Override
            public void setVisibility(int visibility) {
                super.setVisibility(visibility);
                if (audioVideoButtonContainer != null) {
                    audioVideoButtonContainer.invalidate();
                }
            }

            @Override
            public boolean onTouchEvent(MotionEvent event) {
                if (getAlpha() <= 0f) { // for accessibility
                    return false;
                }
                return super.onTouchEvent(event);
            }
        };
        expandStickersButton.setScaleType(ImageView.ScaleType.CENTER);
        expandStickersButton.setImageDrawable(stickersArrow = new AnimatedArrowDrawable(getThemedColor(Theme.key_glass_defaultIcon), false));
        expandStickersButton.setVisibility(GONE);
        expandStickersButton.setScaleX(0.1f);
        expandStickersButton.setScaleY(0.1f);
        expandStickersButton.setAlpha(0.0f);
        ThemeBind.selectorBackground(expandStickersButton, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        sendButtonContainer.addView(expandStickersButton, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.RIGHT | Gravity.BOTTOM));
        expandStickersButton.setOnClickListener(v -> {
            if (expandStickersButton.getVisibility() != VISIBLE || expandStickersButton.getAlpha() != 1.0f || waitingForKeyboardOpen || (keyboardVisible && messageEditText != null && messageEditText.isFocused())) {
                return;
            }
            if (stickersExpanded) {
                if (searchingType != 0) {
                    setSearchingTypeInternal(0, true);
                    emojiView.closeSearch(true);
                    emojiView.hideSearchKeyboard();
                    if (emojiTabOpen) {
                        checkSendButton(true);
                    }
                } else if (!stickersDragging) {
                    if (emojiView != null) {
                        emojiView.showSearchField(false);
                    }
                }
            } else if (!stickersDragging) {
                emojiView.showSearchField(true);
            }
            if (!stickersDragging) {
                setStickersExpanded(!stickersExpanded, true, false);
            }
        });
        expandStickersButton.setContentDescription(getString("AccDescrExpandPanel", R.string.AccDescrExpandPanel));
    }

    private void createRecordAudioPanel() {
        if (recordedAudioPanel != null) {
            return;
        }

        recordedAudioPanel = new FrameLayout(getContext()) {
            @Override
            public boolean hasOverlappingRendering() {
                // new voice: content rides the island's animated top edge outside our bounds,
                // an alpha layer would clip it
                return !newVoiceActive && super.hasOverlappingRendering();
            }

            @Override
            protected void dispatchDraw(@NonNull Canvas canvas) {
                if (newVoiceActive && newVoiceIslandsT > 0) {
                    drawNewVoiceIslands(canvas, this);
                }
                super.dispatchDraw(canvas);
            }

            @Override
            public void setVisibility(int visibility) {
                super.setVisibility(visibility);
                updateSendAsButton();
            }
        };
        recordedAudioPanel.setVisibility(audioToSend == null ? GONE : VISIBLE);
        recordedAudioPanel.setFocusable(true);
        recordedAudioPanel.setFocusableInTouchMode(true);
        recordedAudioPanel.setClickable(true);
        messageEditTextContainer.addView(recordedAudioPanel, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, DEFAULT_HEIGHT, Gravity.BOTTOM));

        recordDeleteImageView = new RLottieImageView(getContext());
        recordDeleteImageView.setScaleType(ImageView.ScaleType.CENTER);
        recordDeleteImageView.setAnimation(R.raw.chat_audio_record_delete_2, 28, 28);
        recordDeleteImageView.getAnimatedDrawable().setInvalidateOnProgressSet(true);
        binStock = recordDeleteImageView.getAnimatedDrawable(); // [VOICE-TRASH] the stock bin, restored outside the new voice preview
        updateRecordedDeleteIconColors();
        recordDeleteImageView.setContentDescription(getString("Delete", R.string.Delete));
        ThemeBind.selectorBackground(recordDeleteImageView, Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        recordedAudioPanel.addView(recordDeleteImageView, LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT));
        recordDeleteImageView.setOnClickListener(v -> {
            if (runningAnimationAudio != null && runningAnimationAudio.isRunning()) {
                return;
            }
            if (startNewVoiceDeleteVacuum()) {
                return;
            }
            resetRecordedState();
        });

        videoTimelineView = new VideoTimelineView(getContext());
        videoTimelineView.setVisibility(INVISIBLE);
        videoTimelineView.useClip = !shouldDrawBackground;
        videoTimelineView.setRoundFrames(true);
        videoTimelineView.setDelegate(new VideoTimelineView.VideoTimelineViewDelegate() {
            @Override
            public void onLeftProgressChanged(float progress) {
                if (videoToSendMessageObject == null) {
                    return;
                }
                videoToSendMessageObject.startTime = (long) (progress * videoToSendMessageObject.estimatedDuration);
                delegate.needChangeVideoPreviewState(2, progress);
            }

            @Override
            public void onRightProgressChanged(float progress) {
                if (videoToSendMessageObject == null) {
                    return;
                }
                videoToSendMessageObject.endTime = (long) (progress * videoToSendMessageObject.estimatedDuration);
                delegate.needChangeVideoPreviewState(2, progress);
            }

            @Override
            public void didStartDragging() {
                delegate.needChangeVideoPreviewState(1, 0);
            }

            @Override
            public void didStopDragging() {
                delegate.needChangeVideoPreviewState(0, 0);
            }
        });
        recordedAudioPanel.addView(videoTimelineView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER_VERTICAL | Gravity.LEFT, 56, 0, 8, 0));

        VideoTimelineView.TimeHintView videoTimeHintView = new VideoTimelineView.TimeHintView(getContext());
        videoTimelineView.setTimeHintView(videoTimeHintView);
        sizeNotifierLayout.addView(videoTimeHintView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 0, 0, 0, 52));

        audioTimelineView = new RecordedAudioPlayerView(getContext(), resourcesProvider);
        recordedAudioPanel.addView(audioTimelineView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 32, Gravity.CENTER_VERTICAL | Gravity.LEFT, DEFAULT_HEIGHT, 0, 4, 0));

        updateFieldRight(lastAttachVisible);
    }

    private void resetRecordedState() {
        if (audioTimelineView != null) {
            audioTimelineView.setPlaying(false);
        }
        if (videoToSendMessageObject != null) {
            CameraController.getInstance().cancelOnInitRunnable(onFinishInitCameraRunnable);
            delegate.needStartRecordVideo(2, true, 0, 0, voiceOnce ? 0x7FFFFFFF : 0, effectId, 0);
            sendButton.setEffect(effectId = 0);
        } else {
            MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
            if (playing != null && playing == audioToSendMessageObject) {
                MediaController.getInstance().cleanupPlayer(true, true);
            }
        }
        if (audioToSendPath != null) {
            if (BuildVars.LOGS_ENABLED) {
                FileLog.d("delete file " + audioToSendPath);
            }
            new File(audioToSendPath).delete();
        }
        MediaController.getInstance().cleanRecording(true);
        MediaDataController.getInstance(currentAccount).pushDraftVoiceMessage(dialog_id, parentFragment != null && parentFragment.isTopic ? parentFragment.getTopicId() : 0, null);
        MediaController.getInstance().stopRecording(0, false, 0, false, 0);
        millisecondsRecorded = 0;
        hideRecordedAudioPanel(false);
        checkSendButton(true);
    }

    // ---------------------------------------------------------------------------------------
    // New Voice: redesigned voice preview + send as text
    // ---------------------------------------------------------------------------------------

    private void applyNewVoiceStyle(boolean animated) {
        final boolean on = !isInVideoMode() && org.telegram.ui.Components.voice.NewVoice.isEnabled() && audioTimelineView != null;
        newVoiceLift = on;
        if (newVoiceActive == on && (!on || voiceTextPanel != null)) {
            if (on) {
                setVoiceTextMode(false, false);
                setNewVoiceIslands(false, animated);
                AndroidUtilities.cancelRunOnUIThread(startVoiceTranscriptionRunnable);
                AndroidUtilities.runOnUIThread(startVoiceTranscriptionRunnable, 700);
            }
            return;
        }
        newVoiceActive = on;
        audioTimelineView.setNewStyle(on);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) audioTimelineView.getLayoutParams();
        // Figma "Voice trim · T1": a 32dp track centred in the 48dp island row
        lp.height = dp(32);
        lp.gravity = on ? Gravity.BOTTOM | Gravity.LEFT : Gravity.CENTER_VERTICAL | Gravity.LEFT;
        // [VOICE-TRACK-CENTRE] user 11-16: the row is DEFAULT_HEIGHT (44 dp), not 48 — an 8 dp margin sat the track 2 dp above the
        // bar's centre (the bin and send are centred on it); (44 - 32) / 2 = 6 dp centres it exactly
        lp.bottomMargin = on ? dp((DEFAULT_HEIGHT - 32) / 2f) : 0;
        lp.leftMargin = dp(on ? NEW_VOICE_TRACK_LEFT : DEFAULT_HEIGHT);
        lp.rightMargin = dp(on ? NEW_VOICE_TRACK_RIGHT : 4);
        audioTimelineView.setLayoutParams(lp);
        if (recordDeleteImageView != null) {
            FrameLayout.LayoutParams dlp = (FrameLayout.LayoutParams) recordDeleteImageView.getLayoutParams();
            dlp.gravity = on ? Gravity.BOTTOM | Gravity.LEFT : Gravity.TOP | Gravity.LEFT;
            recordDeleteImageView.setLayoutParams(dlp);
            // [VOICE-TRASH] the new voice preview's bin = the grey outline bin whose lid opens for the stardust (frame 0 =
            // the closed bin); set up here, well before a delete, so its first frame is decoded and shown without a blank
            final RLottieDrawable want = on ? outlineBinDrawable() : binStock;
            if (want != null && recordDeleteImageView.getAnimatedDrawable() != want) {
                recordDeleteImageView.setAnimation(want);
                // the outline bin keeps showing its last frame while the next one decodes (invalidate-on-set blanked the
                // button at each lid move); the stock bin keeps its stock setting
                want.setInvalidateOnProgressSet(want != binOutline);
                updateRecordedDeleteIconColors();
                recordDeleteImageView.setProgress(0f);
            }
        }
        recordedAudioPanel.setClipChildren(!on);
        FrameLayout.LayoutParams plp = (FrameLayout.LayoutParams) recordedAudioPanel.getLayoutParams();
        plp.height = on ? LayoutHelper.WRAP_CONTENT : dp(DEFAULT_HEIGHT);
        recordedAudioPanel.setLayoutParams(plp);
        recordedAudioPanel.setMinimumHeight(on ? dp(DEFAULT_HEIGHT) : 0);
        if (on) {
            audioTimelineView.setNewStyleDelegate(new RecordedAudioPlayerView.NewStyleDelegate() {
                @Override
                public void onTrimStateInvalidated() {
                    if (controlsView != null) controlsView.invalidate();
                    ChatActivityEnterView.this.invalidate();
                }

                @Override
                public void onTrimmingChanged(boolean trimming) {
                    if (controlsView != null) controlsView.invalidate();
                    if (!trimming) {
                        if (voiceTextPanel != null) {
                            voiceTextPanel.setDuration((int) Math.round(Math.max(1, audioTimelineView.duration * (audioTimelineView.right - audioTimelineView.left))), true);
                        }
                        AndroidUtilities.cancelRunOnUIThread(startVoiceTranscriptionRunnable);
                        AndroidUtilities.runOnUIThread(startVoiceTranscriptionRunnable, 300);
                    }
                }
            });
            if (voiceTextPanel == null) {
                voiceTextPanel = new org.telegram.ui.Components.voice.VoiceTextPanel(getContext(), resourcesProvider, new org.telegram.ui.Components.voice.VoiceTextPanel.Delegate() {
                    @Override
                    public float getVisibleTop(View panel) {
                        // same edge drawChild() clips textFieldContainer to
                        return newVoiceVisibleTop(panel);
                    }

                    @Override
                    public void onTagClick() {
                        if (audioTimelineView != null) audioTimelineView.setPlaying(!audioTimelineView.isPlaying());
                        if (voiceTextPanel != null) voiceTextPanel.invalidate();
                    }

                    @Override
                    public boolean isAudioPlaying() {
                        return audioTimelineView != null && audioTimelineView.isPlaying();
                    }

                    @Override
                    public void onTextChanged() {
                        updateVoiceSendDim();
                    }
                });
                recordedAudioPanel.addView(voiceTextPanel, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 48, 0, 0, 0));
            }
            setVoiceTextMode(false, false);
            setNewVoiceIslands(false, animated);
            AndroidUtilities.cancelRunOnUIThread(startVoiceTranscriptionRunnable);
            AndroidUtilities.runOnUIThread(startVoiceTranscriptionRunnable, 700);
        } else {
            setNewVoiceIslands(false, false);
            audioTimelineView.setNewStyleDelegate(null);
            if (voiceTextPanel != null) {
                recordedAudioPanel.removeView(voiceTextPanel);
                voiceTextPanel = null;
            }
        }
    }

    private org.telegram.ui.Components.chat.ChatInputViewsContainer findInputViewsContainer() {
        android.view.ViewParent p = getParent();
        while (p != null) {
            if (p instanceof org.telegram.ui.Components.chat.ChatInputViewsContainer) {
                return (org.telegram.ui.Components.chat.ChatInputViewsContainer) p;
            }
            p = p.getParent();
        }
        return null;
    }

    /** Split the input island into separate glass islands (trash · timeline) for the preview. */
    private void setNewVoiceIslands(boolean show, boolean animated) {
        final float to = show ? 1f : 0f;
        if (newVoiceIslandsAnimator != null) {
            newVoiceIslandsAnimator.cancel();
            newVoiceIslandsAnimator = null;
        }
        if (!animated || newVoiceIslandsT == to) {
            applyNewVoiceIslands(to);
            return;
        }
        newVoiceIslandsAnimator = ValueAnimator.ofFloat(newVoiceIslandsT, to);
        newVoiceIslandsAnimator.addUpdateListener(a -> applyNewVoiceIslands((float) a.getAnimatedValue()));
        newVoiceIslandsAnimator.setDuration(show ? 360 : 200);
        newVoiceIslandsAnimator.setInterpolator(show ? CubicBezierInterpolator.EASE_OUT_QUINT : CubicBezierInterpolator.EASE_OUT);
        newVoiceIslandsAnimator.start();
    }

    private void applyNewVoiceIslands(float t) {
        newVoiceIslandsT = t;
        final org.telegram.ui.Components.chat.ChatInputViewsContainer c = findInputViewsContainer();
        if (c != null) {
            c.setInputBubbleExtraAlpha(1f - t);
        }
        if (recordedAudioPanel != null) {
            recordedAudioPanel.invalidate();
        }
    }

    private float newVoiceVisibleTop(View panel) {
        final float separatorY = getMeasuredHeight() - animatorInputFieldHeight.getFactor();
        float y = 0;
        View v = panel;
        while (v != null && v != ChatActivityEnterView.this) {
            y += v.getTop() + v.getTranslationY();
            v = v.getParent() instanceof View ? (View) v.getParent() : null;
        }
        return v == null ? panel.getHeight() - dp(DEFAULT_HEIGHT) : separatorY - y;
    }

    private void drawNewVoiceIslands(Canvas canvas, View panel) {
        final float t = newVoiceIslandsT;
        final float t1 = Utilities.clamp(t * 1.25f, 1f, 0f);
        final float t2 = Utilities.clamp((t - 0.18f) * 1.25f, 1f, 0f);
        final float h = panel.getHeight();
        final float top = Math.min(h - dp(DEFAULT_HEIGHT), newVoiceVisibleTop(panel));
        float right = panel.getWidth() - dp(2.5f);
        if (sendButton != null && sendButton.getVisibility() == VISIBLE) {
            sendButton.getBounds(AndroidUtilities.rectTmp);
            sendButton.getLocationInWindow(newVoiceLoc1);
            panel.getLocationInWindow(newVoiceLoc2);
            final float sendLeft = newVoiceLoc1[0] - newVoiceLoc2[0] + AndroidUtilities.rectTmp.left;
            if (sendLeft > dp(120)) {
                right = sendLeft - dp(6);
            }
        }
        if (newVoiceTrashIsland == null && newVoiceGlassFactory != null) {
            final org.telegram.ui.Components.chat.ChatInputViewsContainer c = findInputViewsContainer();
            org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider provider = c != null && c.blurredBackgroundDrawable != null ? c.blurredBackgroundDrawable.getColorProvider() : null;
            if (provider != null) {
                newVoiceTrashIsland = newVoiceGlassFactory.create(panel, provider);
                newVoiceTrashIsland.setRadius(dp(22));
                newVoiceCenterIsland = newVoiceGlassFactory.create(panel, provider);
                newVoiceCenterIsland.setRadius(dp(22));
            }
        }
        for (int k = 0; k < 2; k++) {
            final float tt = k == 0 ? t1 : t2;
            if (tt <= 0) continue;
            if (k == 0) {
                AndroidUtilities.rectTmp.set(0, h - dp(DEFAULT_HEIGHT), dp(DEFAULT_HEIGHT), h);
            } else {
                AndroidUtilities.rectTmp.set(dp(DEFAULT_HEIGHT + 4), top, right, h);
            }
            final float sc = lerp(0.92f, 1f, tt);
            canvas.save();
            canvas.scale(sc, sc, AndroidUtilities.rectTmp.centerX(), h - dp(DEFAULT_HEIGHT) / 2f);
            final org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable d = k == 0 ? newVoiceTrashIsland : newVoiceCenterIsland;
            if (d != null) {
                d.setBounds((int) AndroidUtilities.rectTmp.left, (int) AndroidUtilities.rectTmp.top, (int) AndroidUtilities.rectTmp.right, (int) AndroidUtilities.rectTmp.bottom);
                d.setAlpha((int) (0xFF * tt));
                d.draw(canvas);
            } else {
                newVoiceIslandFallbackPaint.setColor(Theme.multAlpha(getThemedColor(Theme.key_chat_messagePanelBackground), tt));
                canvas.drawRoundRect(AndroidUtilities.rectTmp, dp(22), dp(22), newVoiceIslandFallbackPaint);
            }
            canvas.restore();
        }
    }

    private final TextPaint nvBubblePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint nvBubbleBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint nvBubbleRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path nvBubblePath = new Path();
    private final Path nvBubbleTailPath = new Path();
    private final RectF nvBubbleRect = new RectF();
    private final int[] nvLocTrack = new int[2], nvLocHost = new int[2];

    /**
     * Trim time bubble above the dragged handle: dark glass pill (black 60%, 0.66dp white 12% rim) with a soft tail.
     * Drawn in window coordinates, limited to [clipTopWin, clipBottomWin) so two hosts can share it seamlessly.
     */
    // [DICTATION] the trim time bubble is dark GLASS: the blur3 backdrop (one drawable per host view, screen-space bounds,
    // clipped by the bubble + tail path) under a black 50 % tint, a subtle light rim, white text
    private org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable nvBubbleGlassRec, nvBubbleGlassHost;
    private final org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider nvBubbleGlassColors = new org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider() {
        @Override public int getShadowColor() { return 0; }
        @Override public int getBackgroundColor() { return 0; }
        @Override public int getStrokeColorTop() { return 0; }
        @Override public int getStrokeColorBottom() { return 0; }
    };

    private org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable nvBubbleGlass(View host) {
        if (newVoiceGlassFactory == null) return null;
        final boolean rec = host != this;
        org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable d = rec ? nvBubbleGlassRec : nvBubbleGlassHost;
        if (d == null) {
            d = newVoiceGlassFactory.create(host, nvBubbleGlassColors);
            d.setRadius(0);
            d.setShadowAlpha(0f);
            if (rec) nvBubbleGlassRec = d; else nvBubbleGlassHost = d;
        }
        return d;
    }

    private void drawNewVoiceTrimBubble(View host, Canvas canvas, float hostX, float hostY, float clipTopWin, float clipBottomWin) {
        final float trim = audioTimelineView != null && newVoiceActive ? audioTimelineView.getTrimProgress() : 0;
        if (trim <= 0 || audioTimelineView.getVisibility() != VISIBLE || audioTimelineView.isVacuuming() || clipBottomWin <= clipTopWin) {
            return;
        }
        audioTimelineView.getLocationInWindow(nvLocTrack);
        final float hx = nvLocTrack[0] + audioTimelineView.getTrimHandleX();
        final float th = dpf2(6), tw2 = dpf2(11);
        // tail tip rests on the island's top edge (track top - 4dp)
        final float bottom = nvLocTrack[1] + audioTimelineView.getTrimWindowTop() - dpf2(4) - th;
        final String str = audioTimelineView.getTrimBubbleText();
        nvBubblePaint.setTextSize(dp(13));
        nvBubblePaint.setTypeface(AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM));
        nvBubblePaint.setColor(Color.WHITE);
        final float tw = nvBubblePaint.measureText(str);
        final float bw = tw + dpf2(23), bh = dpf2(29);
        final float screenW = AndroidUtilities.displaySize.x;
        final float bl = Math.max(dp(8), Math.min(screenW - dp(8) - bw, hx - bw / 2f));
        nvBubbleRect.set(bl, bottom - bh, bl + bw, bottom);
        final float tx = Utilities.clamp(hx, nvBubbleRect.right - dp(16), nvBubbleRect.left + dp(16));
        nvBubblePath.rewind();
        nvBubblePath.addRoundRect(nvBubbleRect, bh / 2f, bh / 2f, Path.Direction.CW);
        nvBubbleTailPath.rewind();
        nvBubbleTailPath.moveTo(tx - tw2, bottom - dpf2(2));
        nvBubbleTailPath.lineTo(tx - tw2, bottom);
        nvBubbleTailPath.cubicTo(tx - dpf2(6.5f), bottom, tx - dpf2(3.2f), bottom + th, tx, bottom + th);
        nvBubbleTailPath.cubicTo(tx + dpf2(3.2f), bottom + th, tx + dpf2(6.5f), bottom, tx + tw2, bottom);
        nvBubbleTailPath.lineTo(tx + tw2, bottom - dpf2(2));
        nvBubbleTailPath.close();
        nvBubblePath.op(nvBubbleTailPath, Path.Op.UNION);
        canvas.save();
        canvas.translate(-hostX, -hostY);
        canvas.clipRect(-100000, clipTopWin, 100000, clipBottomWin);
        final float s = lerp(0.8f, 1f, trim);
        canvas.scale(s, s, tx, bottom + th);
        canvas.translate(0, dp(6) * (1f - trim));
        final org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable glass = nvBubbleGlass(host);
        if (glass != null) {
            canvas.save();
            canvas.clipPath(nvBubblePath);
            canvas.translate(hostX, hostY); // the drawable's bounds live in its host's coordinates
            glass.setBounds((int) Math.floor(nvBubbleRect.left - hostX), (int) Math.floor(nvBubbleRect.top - hostY),
                (int) Math.ceil(nvBubbleRect.right - hostX), (int) Math.ceil(bottom + th - hostY));
            glass.setAlpha((int) (0xFF * trim));
            glass.draw(canvas);
            canvas.restore();
        }
        nvBubbleBgPaint.setColor(Theme.multAlpha(0xFF000000, (glass != null ? 0.5f : 0.6f) * trim));
        canvas.drawPath(nvBubblePath, nvBubbleBgPaint);
        nvBubbleRimPaint.setStyle(Paint.Style.STROKE);
        nvBubbleRimPaint.setStrokeWidth(dpf2(0.66f));
        nvBubbleRimPaint.setColor(Theme.multAlpha(0xFFFFFFFF, 0.16f * trim));
        canvas.drawPath(nvBubblePath, nvBubbleRimPaint);
        nvBubblePaint.setAlpha((int) (0xFF * trim));
        canvas.drawText(str, nvBubbleRect.centerX() - tw / 2f, nvBubbleRect.centerY() - (nvBubblePaint.descent() + nvBubblePaint.ascent()) / 2f, nvBubblePaint);
        canvas.restore();
    }

    private static final float NEW_VOICE_TRACK_LEFT = 45;
    private static final float NEW_VOICE_TRACK_RIGHT = 5;
    private boolean newVoiceDeleteVacuumed;
    private Runnable pendingAfterVacuum;

    // [VOICE-TRASH] ------------------------------------------------------------- the preview's bin takes the dust in
    private RLottieDrawable binOutline, binStock;
    private ValueAnimator binOpener;
    private float binOpenT, binArrived;

    /** lid frame: opening (0-8) on its own short timer, held open (8-30) while the dust streams in, closing (30-44) over
     *  arrived 0.72 → 0.95 (44-52 is a static hold that read as the bin lingering) */
    private static final float BIN_CLOSE_FROM = 0.72f, BIN_CLOSE_TO = 0.95f;

    private void applyBinFrame() {
        if (recordDeleteImageView == null || recordDeleteImageView.getAnimatedDrawable() != binOutline) return;
        final float a = binArrived;
        final float f = a < BIN_CLOSE_FROM ? 8f * binOpenT + 22f * (a / BIN_CLOSE_FROM) * binOpenT : 30f + 14f * Math.min(1f, (a - BIN_CLOSE_FROM) / (BIN_CLOSE_TO - BIN_CLOSE_FROM));
        recordDeleteImageView.setProgress(f / 52f);
        applyBinTilt();
    }

    /** while the lid is open the whole bin leans right (toward the dust) around its bottom centre, easing in with the lid
     *  opening and back to 0 as it closes; the dust's landing point follows the opening */
    private static final float BIN_TILT_DEG = 12f;

    private void applyBinTilt() {
        if (recordDeleteImageView == null) return;
        final float a = binArrived;
        final float open = a < BIN_CLOSE_FROM ? binOpenT : 1f - Utilities.clamp((a - BIN_CLOSE_FROM) / (BIN_CLOSE_TO - BIN_CLOSE_FROM), 1f, 0f);
        final float e = open * open * (3f - 2f * open);
        final float deg = BIN_TILT_DEG * e;
        final float d = dp(12); // the bin glyph's bottom, below the view centre
        recordDeleteImageView.setPivotX(recordDeleteImageView.getWidth() / 2f);
        recordDeleteImageView.setPivotY(recordDeleteImageView.getHeight() / 2f + d);
        recordDeleteImageView.setRotation(deg);
        if (audioTimelineView != null) {
            final double th = Math.toRadians(deg);
            final float arm = d + dp(3); // pivot → the opening (the dust target sits 3dp above the centre)
            audioTimelineView.setVacuumTargetOffset(arm * (float) Math.sin(th), arm * (1f - (float) Math.cos(th)));
        }
    }

    private void resetBinFrame() {
        if (binOpener != null) binOpener.cancel();
        binOpenT = binArrived = 0f;
        if (recordDeleteImageView == null) return;
        recordDeleteImageView.setRotation(0f);
        recordDeleteImageView.setPivotX(recordDeleteImageView.getWidth() / 2f);
        recordDeleteImageView.setPivotY(recordDeleteImageView.getHeight() / 2f);
        if (recordDeleteImageView.getAnimatedDrawable() == binOutline) recordDeleteImageView.setProgress(0f); // closed for the next one
    }

    // [VOICE-TRASH] ------------------------------------------------------------- bin → smiley hand-off
    private static final int BIN_SMILE_MS = 260;
    private static final float BIN_SMILE_TURN = 20f; // degrees: both glyphs turn the same way (bin out, smiley in)
    private static final float BIN_SWAP_EARLY = 0.70f; // the swap starts at 70 % of the lid's close (one motion)

    private static float vtSmooth(float e0, float e1, float x) {
        final float t = Utilities.clamp((x - e0) / (e1 - e0), 1f, 0f);
        return t * t * (3f - 2f * t);
    }

    /** easeOutBack with a gentle 1.06 peak */
    private static float vtOutBack(float t) {
        t = Utilities.clamp(t, 1f, 0f);
        final float c1 = 1.1f, c3 = c1 + 1f, u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    /** bin glyph state at swap time t (0..1): {alpha, scale, rotation} */
    static void vtBinOut(float t, float[] out) {
        final float k = CubicBezierInterpolator.EASE_IN.getInterpolation(Utilities.clamp(t / 0.6f, 1f, 0f));
        out[0] = 1f - vtSmooth(0.05f, 0.55f, t);
        out[1] = lerp(1f, 0.55f, k);
        out[2] = BIN_SMILE_TURN * k;
    }

    private void applySmileIn(float t) {
        final float k = Utilities.clamp((t - 0.1f) / 0.9f, 1f, 0f);
        emojiButtonAlpha = (emojiButtonRestricted ? 0.5f : 1f) * vtSmooth(0.12f, 0.6f, t);
        emojiButtonScale = lerp(0.55f, 1f, vtOutBack(k));
        updateEmojiButtonParams();
        emojiButton.setRotation(-BIN_SMILE_TURN * (1f - CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(k)));
    }

    // [VOICE-TRASH] ------------------------------------------------------------------------------------------------
    // Recording cancelled (slide / Cancel): the red dot morphs into the outline bin; the held record BUTTON itself (circle,
    // icon, waves — as it is on screen this frame) crumbles into dust in its own blue that is sucked into the bin; the lid
    // closes as the last grains go in and the bin turns into the smiley. The circle is not drawn otherwise meanwhile, the
    // mic grows back in its place. One time-driven sequence animator inside the cancel animation.
    private Stardust vtDust;
    private Bitmap vtBmp;
    private float vtBmpX, vtBmpY, vtFrontX0, vtFrontX1, vtSeqMs, vtCloseAt, vtSwapAt, vtSwapStart;
    private boolean vtActive;
    private final Paint vtBmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final float VT_FRONT_S = 0.2f, VT_FRONT_DELAY_S = 0.04f;
    private static final int VT_MIC_DELAY = 60, VT_MIC_MS = 200;

    private static float vtHash(int k) {
        int h = k * 0x27d4eb2d;
        h ^= h >>> 15;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        return (h >>> 8) / 16777216f;
    }

    private static int vtLum(int c) {
        return (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10;
    }

    private static int vtGroup(int lum, int[] edge) {
        for (int i = 0; i < 7; i++) if (lum <= edge[i]) return i;
        return 7;
    }

    /** builds the dust + the sequence animator; null when it can't run (then the stock cancel plays) */
    private Animator createRecordCancelDust() {
        if (recordDot == null || recordCircle == null || dictCancelling || !LiteMode.isEnabled(LiteMode.FLAGS_CHAT)
            || !recordCircle.isShown() || recordCircle.skipDraw || recordCircle.getWidth() <= 0) {
            return null;
        }
        if (recordDot.getVisibility() != View.VISIBLE) recordDot.setVisibility(View.VISIBLE);
        recordDot.animate().cancel();
        recordDot.setScaleX(1f);
        recordDot.setScaleY(1f);
        final int[] dl = new int[2], cl = new int[2];
        recordDot.getLocationInWindow(dl);
        recordCircle.getLocationInWindow(cl);
        // the bin's opening, in the record circle's coordinates (the dust is drawn by the circle view: it spans the bar)
        final float tx = dl[0] - cl[0] + recordDot.getWidth() / 2f, ty = dl[1] - cl[1] + recordDot.trashMouthY();
        // snapshot of the button as it is right now (circle + icon + waves)
        final float ccx = recordCircle.drawingCx, ccy = recordCircle.drawingCy;
        final float R = Math.max(recordCircle.drawingCircleRadius, dp(10)) * 1.5f + dp(6);
        final int size = (int) Math.ceil(R * 2);
        final Bitmap bmp;
        try {
            bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        } catch (Throwable e) {
            return null;
        }
        final float bx = ccx - R, by = ccy - R;
        final Canvas c = new Canvas(bmp);
        c.translate(-bx, -by);
        recordCircle.draw(c);
        final int w = size, h = size;
        final int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        final int step = Math.max(1, Math.round(AndroidUtilities.density * 0.75f));
        int cand = 0;
        for (int yy = 0; yy < h; yy += step) for (int xx = 0; xx < w; xx += step) if ((px[yy * w + xx] >>> 24) > 24) cand++;
        if (cand == 0) {
            bmp.recycle();
            return null;
        }
        // the palette: the button's own blue in 8 shades (a little deeper … a touch lighter — never white), by brightness
        final int base = getThemedColor(Theme.key_chat_messagePanelVoiceBackground) | 0xFF000000;
        final float[] mix = {-0.24f, -0.17f, -0.11f, -0.06f, -0.02f, 0.03f, 0.08f, 0.13f};
        final int[] pal = new int[8];
        for (int i = 0; i < 8; i++) pal[i] = mix[i] < 0 ? ColorUtils.blendARGB(base, 0xFF000000, -mix[i]) : ColorUtils.blendARGB(base, 0xFFFFFFFF, mix[i]);
        final int[] sorted = new int[cand];
        int n0 = 0;
        for (int yy = 0; yy < h; yy += step) for (int xx = 0; xx < w; xx += step) {
            final int col = px[yy * w + xx];
            if ((col >>> 24) > 24) sorted[n0++] = vtLum(col);
        }
        java.util.Arrays.sort(sorted);
        final int[] edge = new int[8];
        for (int i = 0; i < 8; i++) edge[i] = sorted[Math.min(cand - 1, (i + 1) * cand / 8)];
        if (vtDust == null) vtDust = new Stardust(2400);
        vtDust.clear();
        vtDust.setDark(false); // no additive halo: plain accent grains in both themes
        vtDust.setPalette(pal);
        vtDust.keepSuckColour = true;
        vtDust.suckSparkle = Theme.isCurrentThemeDark() ? 0.12f : 0f; // Night: ~12 % small white twinkles, as the preview's dust
        vtDust.suckDx = vtDust.suckDy = 0;
        final float keep = Math.min(1f, 1400f / cand);
        final float dpx = AndroidUtilities.density;
        vtFrontX0 = bx;
        vtFrontX1 = bx + w;
        final float[] arrive = new float[2400];
        int n = 0, k = 0;
        for (int yy = 0; yy < h && n < arrive.length; yy += step) {
            for (int xx = 0; xx < w && n < arrive.length; xx += step) {
                final int col = px[yy * w + xx];
                final int a = col >>> 24;
                if (a <= 24) continue;
                k++;
                if (vtHash(k * 7 + 3) > keep * (0.3f + 0.7f * a / 255f)) continue; // the translucent waves: a sparse veil
                final float r1 = vtHash(k * 7 + 11), r2 = vtHash(k * 7 + 12), r3 = vtHash(k * 7 + 14);
                final float sx0 = bx + xx + (r1 - .5f) * step, sy0 = by + yy + (r2 - .5f) * step;
                final float fx = Utilities.clamp((sx0 - vtFrontX0) / (vtFrontX1 - vtFrontX0), 1f, 0f);
                final float delay = VT_FRONT_DELAY_S + fx * VT_FRONT_S + r3 * 0.03f; // born as the front passes
                final float qx = tx + (r2 - .5f) * 3f * dpx, qy = ty + (r1 - .5f) * 2f * dpx;
                final float life = (0.5f + 0.16f * vtHash(k * 7 + 15)) * (0.92f + 0.16f * fx);
                final float cx0 = sx0 + (tx - sx0) * (.3f + .25f * r1), cy0 = Math.min(sy0, ty) - (8f + 22f * r3) * dpx; // a low arc over the bar
                vtDust.spawnSuck(sx0, sy0, cx0, cy0, qx, qy, life, delay, vtGroup(vtLum(col), edge));
                arrive[n++] = delay + life * 0.95f; // visually in (the grain fades over its last 5 %)
            }
        }
        // the "poof": at the burst moment the whole button also throws ~650 extra grains that puff radially outward,
        // decelerate, and are then pulled into the bin with the rest
        final float keepBurst = Math.min(1f, 650f / cand);
        k = 0;
        for (int yy = 0; yy < h && n < arrive.length; yy += step) {
            for (int xx = 0; xx < w && n < arrive.length; xx += step) {
                final int col = px[yy * w + xx];
                final int a = col >>> 24;
                if (a <= 24) continue;
                k++;
                if (vtHash(k * 13 + 5) > keepBurst * (0.3f + 0.7f * a / 255f)) continue;
                final float r1 = vtHash(k * 13 + 6), r2 = vtHash(k * 13 + 7), r3 = vtHash(k * 13 + 8);
                final float sx0 = bx + xx + (r1 - .5f) * step, sy0 = by + yy + (r2 - .5f) * step;
                float dx = sx0 - ccx, dy = sy0 - ccy;
                final float len = (float) Math.sqrt(dx * dx + dy * dy);
                if (len < dp(1)) {
                    final double ang = r3 * Math.PI * 2;
                    dx = (float) Math.cos(ang);
                    dy = (float) Math.sin(ang);
                } else {
                    dx /= len;
                    dy /= len;
                }
                final float dist = (7f + 13f * vtHash(k * 13 + 9)) * dpx;
                final float delay = r3 * 0.05f;
                final float qx = tx + (r2 - .5f) * 3f * dpx, qy = ty + (r1 - .5f) * 2f * dpx;
                final float life = 0.56f + 0.2f * vtHash(k * 13 + 10);
                final float cx0 = sx0 + (tx - sx0) * (.3f + .25f * r1), cy0 = Math.min(sy0, ty) - (8f + 22f * r2) * dpx;
                vtDust.spawnSuck(sx0, sy0, cx0, cy0, qx, qy, life, delay, vtGroup(vtLum(col), edge));
                vtDust.setLastPuff(dx * dist, dy * dist);
                arrive[n++] = delay + life * 0.95f;
            }
        }
        if (n == 0) {
            bmp.recycle();
            return null;
        }
        java.util.Arrays.sort(arrive, 0, n);
        vtCloseAt = arrive[Math.min(n - 1, (int) (n * BIN_CLOSE_FROM))] * 1000f;
        vtSwapAt = arrive[Math.min(n - 1, (int) (n * BIN_CLOSE_TO))] * 1000f;
        vtSwapStart = vtCloseAt + BIN_SWAP_EARLY * Math.max(60f, vtSwapAt - vtCloseAt);
        vtBmp = bmp;
        vtBmpX = bx;
        vtBmpY = by;
        vtSeqMs = 0;
        vtActive = true;
        recordCircle.vtDustMode = true; // from this frame the circle view draws only the crumbling snapshot + the dust
        recordCircle.invalidate();
        recordDot.startTrashMorph();
        emojiButtonAlpha = 0f;
        emojiButtonScale = 0.55f;
        updateEmojiButtonParams();

        final float total = vtSwapAt + BIN_SMILE_MS + 16;
        final ValueAnimator seq = ValueAnimator.ofFloat(0f, total);
        seq.setDuration((long) total);
        seq.setInterpolator(new android.view.animation.LinearInterpolator());
        final RecordDot dot = recordDot;
        final RecordCircle circle = recordCircle;
        final float arm = dp(12) + dp(3); // the bin's pivot (bottom centre) → its opening
        seq.addUpdateListener(an -> {
            final float ms = (float) an.getAnimatedValue();
            vtSeqMs = ms;
            // lid: opens before the first grains arrive, closes over the last ~25 % of them
            final float open = CubicBezierInterpolator.EASE_OUT.getInterpolation(Utilities.clamp((ms - 60f) / 170f, 1f, 0f));
            final float close = Utilities.clamp((ms - vtCloseAt) / Math.max(60f, vtSwapAt - vtCloseAt), 1f, 0f);
            dot.setTrashLid(open, close);
            final double th = Math.toRadians(dot.trashTiltDeg());
            vtDust.suckDx = arm * (float) Math.sin(th);
            vtDust.suckDy = arm * (1f - (float) Math.cos(th));
            if (ms >= vtSwapStart) {
                final float st = Math.min(1f, (ms - vtSwapStart) / BIN_SMILE_MS);
                dot.setSwapProgress(st);
                applySmileIn(st);
            }
            circle.invalidate();
        });
        seq.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (!cancelled) applySmileIn(1f);
                emojiButton.setRotation(0f);
                stopRecordCancelDust();
            }
        });
        return seq;
    }

    /** the mic grows back where the button was (the circle no longer hands off to it) */
    private Animator vtMicIn() {
        if (audioVideoButtonContainer == null) return null;
        final AnimatorSet set = new AnimatorSet();
        set.playTogether(
            ObjectAnimator.ofFloat(audioVideoButtonContainer, View.ALPHA, 0f, 1f),
            ObjectAnimator.ofFloat(audioVideoButtonContainer, View.SCALE_X, 0.6f, 1f),
            ObjectAnimator.ofFloat(audioVideoButtonContainer, View.SCALE_Y, 0.6f, 1f)
        );
        set.setStartDelay(VT_MIC_DELAY);
        set.setDuration(VT_MIC_MS);
        set.setInterpolator(CubicBezierInterpolator.EASE_OUT);
        return set;
    }

    private void stopRecordCancelDust() {
        vtActive = false;
        if (recordTimerView != null) {
            recordTimerView.setScaleX(1f);
            recordTimerView.setScaleY(1f);
        }
        if (recordCircle != null) {
            recordCircle.vtDustMode = false;
            recordCircle.invalidate();
        }
        if (vtDust != null) vtDust.clear();
        if (vtBmp != null) {
            vtBmp.recycle();
            vtBmp = null;
        }
    }

    /** drawn by the record circle view (in its coordinates) instead of the circle while the sequence runs */
    private void drawRecordCancelDust(Canvas canvas, View host) {
        if (!vtActive) return;
        if (vtBmp != null) {
            // the still-intact part of the button: everything right of the dissolve front (it sweeps from the bin side)
            final float clk = vtSeqMs / 1000f;
            final float fk = Utilities.clamp((clk - VT_FRONT_DELAY_S) / VT_FRONT_S, 1f, 0f);
            final float front = lerp(vtFrontX0, vtFrontX1, fk);
            if (fk < 1f) {
                canvas.save();
                canvas.clipRect(front, vtBmpY, vtBmpX + vtBmp.getWidth(), vtBmpY + vtBmp.getHeight());
                // the button bursts: what the front hasn't reached yet also fades within ~90 ms (the poof takes its place)
                vtBmpPaint.setAlpha((int) (255 * (1f - vtSmooth(0.015f, 0.09f, clk))));
                canvas.drawBitmap(vtBmp, vtBmpX, vtBmpY, vtBmpPaint);
                canvas.restore();
            }
        }
        if (vtDust != null && vtDust.draw(canvas, 1f)) host.invalidate();
    }

    private RLottieDrawable outlineBinDrawable() {
        if (binOutline == null) {
            binOutline = new RLottieDrawable(R.raw.chat_audio_record_delete_outline, dp(28), dp(28), false, null);
            binOutline.setAllowDecodeSingleFrame(true);
        }
        return binOutline;
    }

    /** Trash tap in the new voice preview: pieces of the preview get sucked into the can, then the stock delete runs. */
    private boolean startNewVoiceDeleteVacuum() {
        if (!newVoiceActive || voiceTextMode || audioTimelineView == null || audioToSend == null
            || audioTimelineView.getVisibility() != VISIBLE || audioTimelineView.getWidth() <= 0 || recordDeleteImageView == null) {
            return false;
        }
        if (audioTimelineView.isVacuuming()) return true;
        recordDeleteImageView.getLocationInWindow(newVoiceLoc1);
        audioTimelineView.getLocationInWindow(newVoiceLoc2);
        final float tx = newVoiceLoc1[0] - newVoiceLoc2[0] + recordDeleteImageView.getWidth() / 2f;
        final float ty = newVoiceLoc1[1] - newVoiceLoc2[1] + recordDeleteImageView.getHeight() / 2f - dp(3);
        final TLRPC.TL_document doc = audioToSend;
        pendingAfterVacuum = null;
        // the stock delete (send → mic, controls out, field back) runs alongside the suction
        AndroidUtilities.runOnUIThread(() -> {
            if (audioToSend != doc || recordedAudioPanel == null || recordedAudioPanel.getVisibility() != VISIBLE) {
                return;
            }
            newVoiceDeleteVacuumed = true;
            resetRecordedState();
            newVoiceDeleteVacuumed = false;
        }, 100);
        // [DICTATION] no red lid animation: the strip turns into stardust that streams into the bin (it bounces as the last grains enter), then the bin cross-morphs into the smiley
        try {
            recordDeleteImageView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Exception ignore) {}
        if (controlsView != null) controlsView.invalidate();
        // [VOICE-TRASH] the lid opens right away (before the first grains arrive), then the suction progress takes over
        binArrived = 0f;
        binOpenT = 0f;
        if (binOpener != null) binOpener.cancel();
        binOpener = ValueAnimator.ofFloat(0f, 1f);
        binOpener.setDuration(160);
        binOpener.setInterpolator(CubicBezierInterpolator.EASE_OUT);
        binOpener.addUpdateListener(an -> { binOpenT = (float) an.getAnimatedValue(); applyBinFrame(); });
        binOpener.start();
        audioTimelineView.startVacuum(tx, ty, new RecordedAudioPlayerView.VacuumCallback() {
            @Override
            public void onProgress(float arrived) {
                binArrived = arrived;
                applyBinFrame();
                // the bin reacts as the last grains go in: one small bounce (1 → 1.14 → 1)
                if (arrived >= 0.98f) return; // the trash → smiley morph owns the scale from here
                final float k = Utilities.clamp((arrived - 0.55f) / 0.43f, 1f, 0f);
                final float sc = 1f + 0.14f * (float) Math.sin(Math.PI * k);
                recordDeleteImageView.setScaleX(sc);
                recordDeleteImageView.setScaleY(sc);
            }

            @Override
            public void onDone() {
                resetBinFrame();
                final Runnable r = pendingAfterVacuum;
                pendingAfterVacuum = null;
                if (r != null) r.run();
            }
        });
        return true;
    }

    private boolean newVoiceLift;
    private boolean isNewVoicePreview() {
        return newVoiceActive && newVoiceLift && recordedAudioPanel != null && recordedAudioPanel.getVisibility() == VISIBLE;
    }

    private void startVoiceTranscription() {
        if (!ControlsView.RECORDED_VOICE_TO_TEXT) return; // [DICTATION] the "→A" tab is off: nothing would show the text
        if (!newVoiceActive || audioToSendPath == null || audioTimelineView == null) return;
        final long l = audioTimelineView.getAudioLeftMs(), r = audioTimelineView.getAudioRightMs();
        final long startMs = audioTimelineView.needsCut() ? l : 0;
        final long endMs = audioTimelineView.needsCut() ? r : 0;
        final String key = org.telegram.ui.Components.voice.VoiceTranscriber.key(audioToSendPath, startMs, endMs);
        if (voiceTranscriber != null && key.equals(voiceTranscriber.getKey())) return;
        if (voiceTranscriber != null) voiceTranscriber.cancel();
        if (voiceTextPanel != null) {
            final String cached = org.telegram.ui.Components.voice.VoiceTranscriber.cached(key);
            if (cached == null) {
                voiceTextPanel.setTranscribing();
                updateVoiceSendDim();
            }
        }
        voiceTranscriber = new org.telegram.ui.Components.voice.VoiceTranscriber(getContext(), audioToSendPath, startMs, endMs, new org.telegram.ui.Components.voice.VoiceTranscriber.Callback() {
            @Override
            public void onPartial(String text) {}

            @Override
            public void onDone(String text, boolean real) {
                if (voiceTextPanel != null && newVoiceActive) {
                    voiceTextPanel.setTranscript(text, voiceTextMode);
                    updateVoiceSendDim();
                }
            }
        });
        voiceTranscriber.start();
    }

    private void cancelVoiceTranscription() {
        AndroidUtilities.cancelRunOnUIThread(startVoiceTranscriptionRunnable);
        if (voiceTranscriber != null) {
            voiceTranscriber.cancel();
            voiceTranscriber = null;
        }
    }

    private void setVoiceTextMode(boolean text, boolean animated) {
        if (!newVoiceActive || voiceTextPanel == null) {
            voiceTextMode = false;
            return;
        }
        if (voiceTextMode == text && animated) return;
        voiceTextMode = text;
        if (audioTimelineView != null) {
            voiceTextPanel.setDuration((int) Math.round(Math.max(1, audioTimelineView.duration * (audioTimelineView.right - audioTimelineView.left))), false);
        }
        if (text) {
            AndroidUtilities.cancelRunOnUIThread(startVoiceTranscriptionRunnable);
            startVoiceTranscription();
        } else if (voiceTextPanel.editText.hasFocus()) {
            AndroidUtilities.hideKeyboard(voiceTextPanel.editText);
            voiceTextPanel.editText.clearFocus();
        }
        voiceTextPanel.setCollapsing(!text);
        voiceTextPanel.animate().cancel();
        voiceTextPanel.setAlpha(1f);
        voiceTextPanel.setVisibility(VISIBLE);
        if (voiceModeAnimator != null) {
            voiceModeAnimator.cancel();
            voiceModeAnimator = null;
        }
        final float to = text ? 1f : 0f;
        if (!animated) {
            applyVoiceModeT(to);
        } else {
            voiceModeAnimator = ValueAnimator.ofFloat(voiceModeT, to);
            voiceModeAnimator.addUpdateListener(a -> applyVoiceModeT((float) a.getAnimatedValue()));
            voiceModeAnimator.setDuration(360);
            voiceModeAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            voiceModeAnimator.start();
        }
        updateVoiceSendDim();
        if (controlsView != null) controlsView.invalidate();
    }

    private void applyVoiceModeT(float t) {
        voiceModeT = t;
        if (audioTimelineView != null) {
            audioTimelineView.setNewContentAlpha(1f);
            audioTimelineView.setAlpha(Math.max(0f, 1f - t * 1.8f));
            final float s = lerp(1f, 0.94f, t);
            audioTimelineView.setPivotX(dp(17));
            audioTimelineView.setPivotY(audioTimelineView.getHeight() / 2f);
            audioTimelineView.setScaleX(s);
            audioTimelineView.setScaleY(s);
            audioTimelineView.setTranslationX(-dp(20) * t);
            audioTimelineView.setVisibility(t >= 1f ? INVISIBLE : VISIBLE);
        }
        if (voiceTextPanel != null) {
            voiceTextPanel.setModeProgress(t);
            voiceTextPanel.setVisibility(t <= 0f ? GONE : VISIBLE);
        }
    }

    private void updateVoiceSendDim() {
        if (sendButton == null) return;
        final boolean dim = newVoiceActive && voiceTextMode && (voiceTextPanel == null || !voiceTextPanel.isReady() || TextUtils.isEmpty(voiceTextPanel.getText().trim()));
        sendButton.setIconDimmed(dim);
    }

    // [VOICE-FIELD] the mic / once pills lifted over the paused field (vfMicShift), on top of the preview's own lift
    private float vfMicBase, vfMicShift;

    private void setVoiceFieldMicLine(float cy, float k) {
        if (controlsView == null) return;
        float shift = 0, alpha = 1f, scale = 1f;
        if (!Float.isNaN(cy) && !pauseRect.isEmpty() && sizeNotifierLayout != null) {
            final int[] c = new int[2], b = new int[2];
            controlsView.getLocationInWindow(c);
            sizeNotifierLayout.getLocationInWindow(b);
            final float micY0 = c[1] - b[1] - controlsView.getTranslationY() + vfMicBase + pauseRect.centerY();
            final float full = Math.min(0, cy - micY0);
            // user 11-14: no flight (over a long text it travelled far) — the pills fade / shrink out where they are, then
            // grow in at the line above the field, as the Enhance pill appears (and back the same way on resume)
            final float kk = Utilities.clamp(k, 1f, 0f);
            if (full > -1) {
                shift = 0;
            } else if (kk < VF_SWAP) {
                final float t = kk / VF_SWAP;
                shift = 0;
                alpha = 1f - t;
                scale = 1f - .25f * t;
            } else {
                final float t = (kk - VF_SWAP) / (1f - VF_SWAP);
                final float e = 1f - (1f - t) * (1f - t) * (1f - t);
                shift = full;
                alpha = Math.min(1f, t * 1.4f);
                scale = .75f + .25f * e;
            }
            controlsView.setPivotX(pauseRect.centerX());
            controlsView.setPivotY(pauseRect.centerY());
        }
        vfMicAlphaSet = alpha < 1f || vfMicAlphaSet && Float.isNaN(cy);
        if (Math.abs(shift - vfMicShift) >= .5f || shift == 0 && vfMicShift != 0) {
            vfMicShift = shift;
            controlsView.setTranslationY(vfMicBase + vfMicShift);
        }
        if (Math.abs(scale - vfMicScale) > .001f || Math.abs(alpha - vfMicAlpha) > .001f) {
            vfMicScale = scale;
            vfMicAlpha = alpha;
            controlsView.setScaleX(scale);
            controlsView.setScaleY(scale);
            controlsView.setAlpha(alpha);
        }
    }

    private static final float VF_SWAP = .42f;
    private float vfMicScale = 1f, vfMicAlpha = 1f;
    private boolean vfMicAlphaSet;

    private void onNewVoiceIslandHeight(float factor) {
        if (voiceTextPanel != null) {
            voiceTextPanel.setVisibleHeight(factor);
        }
        if (controlsView != null) {
            vfMicBase = isNewVoicePreview() ? -Math.max(0, factor - dp(DEFAULT_HEIGHT)) : 0;
            controlsView.setTranslationY(vfMicBase + vfMicShift);
        }
    }

    private void resetNewVoice() {
        if (!newVoiceActive && voiceTextPanel == null) return;
        cancelVoiceTranscription();
        if (voiceModeAnimator != null) {
            voiceModeAnimator.cancel();
            voiceModeAnimator = null;
        }
        if (voiceTextPanel != null) {
            if (voiceTextPanel.editText.hasFocus()) {
                AndroidUtilities.hideKeyboard(voiceTextPanel.editText);
                voiceTextPanel.editText.clearFocus();
            }
            voiceTextPanel.setCollapsing(true);
        }
        voiceTextMode = false;
        newVoiceLift = false;
        setNewVoiceIslands(false, false);
        applyVoiceModeT(0);
        if (audioTimelineView != null) {
            audioTimelineView.setVisibility(GONE);
        }
        if (recordDeleteImageView != null) {
            recordDeleteImageView.setVisibility(VISIBLE);
        }
        if (controlsView != null) {
            vfMicBase = 0;
            controlsView.setTranslationY(vfMicShift);
        }
        if (sendButton != null) {
            sendButton.setIconDimmed(false);
        }
    }

    private void sendVoiceAsText(boolean notify, int scheduleDate, int scheduleRepeatPeriod, long payStars) {
        final String text = voiceTextPanel == null ? "" : voiceTextPanel.getText().trim();
        if (voiceTextPanel == null || !voiceTextPanel.isReady() || text.isEmpty()) {
            if (sendButton != null) {
                AndroidUtilities.shakeViewSpring(sendButton, 3);
            }
            return;
        }
        if (voiceTextPanel.editText.hasFocus()) {
            AndroidUtilities.hideKeyboard(voiceTextPanel.editText);
        }
        if (audioTimelineView != null) {
            audioTimelineView.setPlaying(false);
        }
        MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
        if (playing != null && playing == audioToSendMessageObject) {
            MediaController.getInstance().cleanupPlayer(true, true);
        }
        if (audioToSendPath != null) {
            new File(audioToSendPath).delete();
        }
        MediaController.getInstance().cleanRecording(true);
        MediaDataController.getInstance(currentAccount).pushDraftVoiceMessage(dialog_id, parentFragment != null && parentFragment.isTopic ? parentFragment.getTopicId() : 0, null);
        MediaController.getInstance().stopRecording(0, false, 0, false, 0);
        cancelVoiceTranscription();
        if (processSendingText(text, notify, scheduleDate, scheduleRepeatPeriod, payStars)) {
            if (delegate != null) {
                delegate.onMessageSend(text, notify, scheduleDate, scheduleRepeatPeriod, payStars);
            }
        }
        // like a normal text send: the field clears right away while the bubble flies in
        voiceTextPanel.animate().alpha(0f).setDuration(90).setInterpolator(CubicBezierInterpolator.EASE_OUT).start();
        voiceTextPanel.setCollapsing(true);
        hideRecordedAudioPanel(true);
        checkSendButton(true);
        AndroidUtilities.runOnUIThread(() -> {
            if (recordCircle != null) {
                recordCircle.setSendButtonInvisible();
            }
        }, 100);
        millisecondsRecorded = 0;
    }

    private void createSenderSelectView() {
        if (senderSelectView != null || getContext() == null) {
            return;
        }
        senderSelectView = new SenderSelectView(getContext());
        senderSelectView.setOnClickListener(v -> {
            if (isLiveComment ? isPopupShowing() : getTranslationY() != 0) {
                onEmojiSearchClosed = () -> senderSelectView.callOnClick();
                if (isLiveComment) {
                    hidePopup(true, false);
                } else {
                    hidePopup(true, true);
                }
                return;
            }
            if (delegate.measureKeyboardHeight() > dp(20)) {
                int totalHeight = delegate.getContentViewHeight();
                int keyboard = delegate.measureKeyboardHeight();
                if (keyboard <= dp(20)) {
                    totalHeight += keyboard;
                }
                if (emojiViewVisible) {
                    totalHeight -= getEmojiPadding();
                }

                if (totalHeight < dp(200)) {
                    onKeyboardClosed = () -> senderSelectView.callOnClick();
                    closeKeyboard();
                    return;
                }
            }
            if (delegate.getSendAsPeers() != null) {
                try {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                } catch (Exception ignored) {
                }
                if (senderSelectPopupWindow != null) {
                    senderSelectPopupWindow.setPauseNotifications(false);
                    senderSelectPopupWindow.startDismissAnimation();
                    return;
                }
                MessagesController controller = MessagesController.getInstance(currentAccount);

                final TLRPC.ChatFull chatFull;
                TLRPC.Peer defPeer;
                if (isLiveComment) {
                    final TLRPC.Chat chat = null;
                    chatFull = null;
                    defPeer = delegate.getDefaultSendAs();
                } else {
                    final TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialog_id);
                    chatFull = MessagesController.getInstance(currentAccount).getChatFull(-dialog_id);
                    defPeer = chatFull != null ? chatFull.default_send_as : null;
                }
                if (defPeer == null && delegate.getSendAsPeers() != null && !delegate.getSendAsPeers().peers.isEmpty()) {
                    defPeer = delegate.getSendAsPeers().peers.get(0).peer;
                }
                final boolean isChannel = ChatObject.isChannelAndNotMegaGroup(controller.getChat(-dialog_id));

                ViewGroup fl;
                if (isLiveComment) {
                    fl = (ViewGroup) getParent();
                } else {
                    fl = parentFragment.getParentLayout().getOverlayContainerView();
                }

                senderSelectPopupWindow = new SenderSelectPopup(getContext(), parentFragment, controller, isChannel, defPeer, delegate.getSendAsPeers(), (recyclerView, senderView, peer) -> {
                    if (senderSelectPopupWindow == null) return;
                    if (chatFull != null) {
                        chatFull.default_send_as = peer;
                    }
                    updateSendAsButton();

                    if (delegate == null || !delegate.setDefaultSendAs(dialog_id, DialogObject.getPeerDialogId(peer))) {
                        controller.setDefaultSendAs(dialog_id, DialogObject.getPeerDialogId(peer));
                    }

                    int[] loc = new int[2];
                    boolean wasSelected = senderView.avatar.isSelected();
                    senderView.avatar.getLocationInWindow(loc);
                    senderView.avatar.setSelected(true, true);

                    SimpleAvatarView avatar = new SimpleAvatarView(getContext());
                    if (peer.channel_id != 0) {
                        TLRPC.Chat chat = controller.getChat(peer.channel_id);
                        if (chat != null) {
                            avatar.setAvatar(chat);
                        }
                    } else if (peer.user_id != 0) {
                        TLRPC.User user = controller.getUser(peer.user_id);
                        if (user != null) {
                            avatar.setAvatar(user);
                        }
                    }
                    for (int i = 0; i < recyclerView.getChildCount(); i++) {
                        View ch = recyclerView.getChildAt(i);
                        if (ch instanceof SenderSelectPopup.SenderView && ch != senderView) {
                            SenderSelectPopup.SenderView childSenderView = (SenderSelectPopup.SenderView) ch;
                            childSenderView.avatar.setSelected(false, true);
                        }
                    }

                    AndroidUtilities.runOnUIThread(() -> {
                        if (senderSelectPopupWindow == null) {
                            return;
                        }
                        Dialog d = new Dialog(getContext(), R.style.TransparentDialogNoAnimation);
                        FrameLayout aFrame = new FrameLayout(getContext());
                        aFrame.addView(avatar, LayoutHelper.createFrame(SenderSelectPopup.AVATAR_SIZE_DP, SenderSelectPopup.AVATAR_SIZE_DP, Gravity.LEFT));
                        d.setContentView(aFrame);
                        d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
                        d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                        d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
                        d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
                        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
                        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
                        d.getWindow().getAttributes().windowAnimations = 0;
                        d.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
                        d.getWindow().setStatusBarColor(0);
                        d.getWindow().setNavigationBarColor(0);

                        int color = Theme.getColor(Theme.key_actionBarDefault, null, true);
                        AndroidUtilities.setLightStatusBar(d, color == Color.WHITE);

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            int color2 = Theme.getColor(Theme.key_windowBackgroundGray, null, true);
                            float brightness = AndroidUtilities.computePerceivedBrightness(color2);
                            AndroidUtilities.setLightNavigationBar(d, brightness >= 0.721f);
                        }
                        float offX = 0, offY = 0;
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            WindowInsets wi = getRootWindowInsets();
                            popupX += wi.getSystemWindowInsetLeft();
                        }

                        senderSelectView.getLocationInWindow(location);
                        float endX = location[0], endY = location[1];

                        float off = dp(5);
                        float startX = loc[0] + popupX + off + dp(4) + offX, startY = loc[1] + popupY + off + offY;
                        avatar.setTranslationX(startX);
                        avatar.setTranslationY(startY);

                        final float startScale = (float) (SenderSelectPopup.AVATAR_SIZE_DP - 10) / SenderSelectPopup.AVATAR_SIZE_DP;
                        final float endScale = senderSelectView.getLayoutParams().width * (isLiveComment ? senderSelectView.getScaleX() : 1.0f) / (float) dp(SenderSelectPopup.AVATAR_SIZE_DP);
                        avatar.setPivotX(0);
                        avatar.setPivotY(0);
                        avatar.setScaleX(startScale);
                        avatar.setScaleY(startScale);

                        avatar.getViewTreeObserver().addOnDrawListener(new ViewTreeObserver.OnDrawListener() {
                            @Override
                            public void onDraw() {
                                avatar.post(() -> {
                                    avatar.getViewTreeObserver().removeOnDrawListener(this);
                                    senderView.avatar.setHideAvatar(true);
                                });
                            }
                        });
                        d.show();

                        if (!isLiveComment) {
                            senderSelectView.setScaleX(1f);
                            senderSelectView.setScaleY(1f);
                        }
                        senderSelectView.setAlpha(1f);

                        float translationStiffness = 700f;
                        senderSelectPopupWindow.startDismissAnimation(
                                isLiveComment ? null :
                                new SpringAnimation(senderSelectView, DynamicAnimation.SCALE_X)
                                        .setSpring(new SpringForce(0.5f)
                                                .setStiffness(SenderSelectPopup.SPRING_STIFFNESS)
                                                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)),
                                isLiveComment ? null :
                                new SpringAnimation(senderSelectView, DynamicAnimation.SCALE_Y)
                                        .setSpring(new SpringForce(0.5f)
                                                .setStiffness(SenderSelectPopup.SPRING_STIFFNESS)
                                                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)),
                                new SpringAnimation(senderSelectView, DynamicAnimation.ALPHA)
                                        .setSpring(new SpringForce(0f)
                                                .setStiffness(SenderSelectPopup.SPRING_STIFFNESS)
                                                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY))
                                        .addEndListener((animation, canceled, value, velocity) -> {
                                            if (d.isShowing()) {
                                                avatar.setTranslationX(endX);
                                                avatar.setTranslationY(endY);

                                                senderSelectView.setProgress(0, false);
                                                if (!isLiveComment) {
                                                    senderSelectView.setScaleX(1);
                                                    senderSelectView.setScaleY(1);
                                                }
                                                senderSelectView.setAlpha(1);

                                                senderSelectView.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                                                    @Override
                                                    public boolean onPreDraw() {
                                                        senderSelectView.getViewTreeObserver().removeOnPreDrawListener(this);
                                                        senderSelectView.postDelayed(d::dismiss, 100);
                                                        return true;
                                                    }
                                                });
                                            }
                                        }),
                                new SpringAnimation(avatar, DynamicAnimation.TRANSLATION_X)
                                        .setStartValue(MathUtils.clamp(startX, endX - dp(6), startX))
                                        .setSpring(new SpringForce(endX)
                                                .setStiffness(translationStiffness)
                                                .setDampingRatio(SpringForce.DAMPING_RATIO_LOW_BOUNCY))
                                        .setMinValue(endX - dp(6)),
                                new SpringAnimation(avatar, DynamicAnimation.TRANSLATION_Y)
                                        .setStartValue(MathUtils.clamp(startY, startY, endY + dp(6)))
                                        .setSpring(new SpringForce(endY)
                                                .setStiffness(translationStiffness)
                                                .setDampingRatio(SpringForce.DAMPING_RATIO_LOW_BOUNCY))
                                        .setMaxValue(endY + dp(6))
                                        .addUpdateListener(new DynamicAnimation.OnAnimationUpdateListener() {
                                            boolean performedHapticFeedback = false;

                                            @Override
                                            public void onAnimationUpdate(DynamicAnimation animation, float value, float velocity) {
                                                if (!performedHapticFeedback && value >= endY) {
                                                    performedHapticFeedback = true;
                                                    try {
                                                        avatar.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                                                    } catch (Exception ignored) {
                                                    }
                                                }
                                            }
                                        })
                                        .addEndListener((animation, canceled, value, velocity) -> {
                                            if (d.isShowing()) {
                                                avatar.setTranslationX(endX);
                                                avatar.setTranslationY(endY);

                                                senderSelectView.setProgress(0, false);
                                                if (!isLiveComment) {
                                                    senderSelectView.setScaleX(1);
                                                    senderSelectView.setScaleY(1);
                                                }
                                                senderSelectView.setAlpha(1);

                                                senderSelectView.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                                                    @Override
                                                    public boolean onPreDraw() {
                                                        senderSelectView.getViewTreeObserver().removeOnPreDrawListener(this);
                                                        senderSelectView.postDelayed(d::dismiss, 100);
                                                        return true;
                                                    }
                                                });
                                            }
                                        }),
                                new SpringAnimation(avatar, DynamicAnimation.SCALE_X)
                                        .setSpring(new SpringForce(endScale)
                                                .setStiffness(1000f)
                                                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)),
                                new SpringAnimation(avatar, DynamicAnimation.SCALE_Y)
                                        .setSpring(new SpringForce(endScale)
                                                .setStiffness(1000f)
                                                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)));
                    }, wasSelected ? 0 : SimpleAvatarView.SELECT_ANIMATION_DURATION);
                }, resourcesProvider) {
                    @Override
                    public void dismiss() {
                        if (senderSelectPopupWindow != this) {
                            super.dismiss();
                            return;
                        }

                        senderSelectPopupWindow = null;

                        if (!runningCustomSprings) {
                            startDismissAnimation();
                            senderSelectView.setProgress(0, true, true);
                        } else {
                            for (SpringAnimation springAnimation : springAnimations) {
                                springAnimation.cancel();
                            }
                            springAnimations.clear();
                            super.dismiss();
                        }
                    }
                };
                senderSelectPopupWindow.setPauseNotifications(true);
                senderSelectPopupWindow.setDismissAnimationDuration(220);
                senderSelectPopupWindow.setOutsideTouchable(true);
                senderSelectPopupWindow.setClippingEnabled(true);
                senderSelectPopupWindow.setFocusable(true);
                senderSelectPopupWindow.getContentView().measure(View.MeasureSpec.makeMeasureSpec(dp(1000), View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(dp(1000), View.MeasureSpec.AT_MOST));
                senderSelectPopupWindow.setInputMethodMode(ActionBarPopupWindow.INPUT_METHOD_NOT_NEEDED);
                senderSelectPopupWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED);
                senderSelectPopupWindow.getContentView().setFocusableInTouchMode(true);
                senderSelectPopupWindow.setAnimationEnabled(false);

                int pad = -dp(4);
                int[] location = new int[2];
                int popupX = pad;
                if (AndroidUtilities.isTablet() && parentFragment != null) {
                    parentFragment.getFragmentView().getLocationInWindow(location);
                    popupX += location[0];
                }
                int totalHeight = delegate.getContentViewHeight();
                int height = senderSelectPopupWindow.getContentView().getMeasuredHeight();
                int keyboard = delegate.measureKeyboardHeight();
                if (keyboard <= dp(20)) {
                    totalHeight += keyboard;
                }
                if (emojiViewVisible) {
                    totalHeight -= getEmojiPadding();
                }

                int shadowPad = dp(1);
                int popupY;
                if (height < totalHeight + pad * 2 - (parentFragment != null && parentFragment.isInBubbleMode() ? 0 : AndroidUtilities.statusBarHeight) - senderSelectPopupWindow.headerText.getMeasuredHeight()) {
                    ChatActivityEnterView.this.getLocationInWindow(location);
                    popupY = location[1] - height - pad - dp(2);
                } else {
                    popupY = parentFragment != null && parentFragment.isInBubbleMode() ? 0 : AndroidUtilities.statusBarHeight;
                    int off = dp(14);
                    senderSelectPopupWindow.recyclerContainer.getLayoutParams().height = totalHeight - popupY - off - getHeightWithTopView();
                }

                senderSelectPopupWindow.startShowAnimation();

                senderSelectPopupWindow.showAtLocation(v, Gravity.LEFT | Gravity.TOP, this.popupX = popupX, this.popupY = popupY);
                senderSelectView.setProgress(1);
            }
        });
        senderSelectView.setVisibility(GONE);
        messageEditTextContainer.addView(senderSelectView, LayoutHelper.createFrame(36, 36, Gravity.BOTTOM | Gravity.LEFT, 4.66f, 4, 4.66f, 4));
    }

    private void createBotCommandsMenuButton() {
        if (botCommandsMenuButton != null) {
            return;
        }
        botCommandsMenuButton = new BotCommandsMenuView(getContext());
        botCommandsMenuButton.setOnClickListener(view -> {
            boolean open = !botCommandsMenuButton.isOpened();
            botCommandsMenuButton.setOpened(open);
            try {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            } catch (Exception ignore) {}
            if (hasBotWebView()) {
                if (open) {
                    if (emojiViewVisible || botKeyboardViewVisible) {
                        AndroidUtilities.runOnUIThread(this::openWebViewMenu, 275);
                        hidePopup(false);
                        return;
                    }

                    openWebViewMenu();
                }
//                else if (botWebViewMenuContainer != null) {
//                    botWebViewMenuContainer.dismiss();
//                }
                return;
            }

            if (open) {
                createBotCommandsMenuContainer();
                botCommandsMenuContainer.show();
            } else if (botCommandsMenuContainer != null) {
                botCommandsMenuContainer.dismiss();
            }
        });
        messageEditTextContainer.addView(botCommandsMenuButton, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 32, Gravity.BOTTOM | Gravity.LEFT, 8, 6, 8, 6));
        AndroidUtilities.updateViewVisibilityAnimated(botCommandsMenuButton, false, 1f, false);
        botCommandsMenuButton.setExpanded(true, false);
    }

    private void createBotWebViewButton() {
        if (botWebViewButton != null) {
            return;
        }
        botWebViewButton = new ChatActivityBotWebViewButton(getContext());
        botWebViewButton.setVisibility(GONE);
        createBotCommandsMenuButton();
        botWebViewButton.setBotMenuButton(botCommandsMenuButton);
        messageEditTextContainer.addView(botWebViewButton, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.BOTTOM));
    }

    private void createRecordCircle() {
        createControlsView();
        if (recordCircle != null) {
            return;
        }
        recordCircle = new RecordCircle(getContext());
        recordCircle.setVisibility(GONE);
        sizeNotifierLayout.addView(recordCircle, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));
    }

    private void createControlsView() {
        if (controlsView != null) {
            return;
        }
        controlsView = new ControlsView(getContext());
        controlsView.setVisibility(GONE);
        sizeNotifierLayout.addView(controlsView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));
    }

    public boolean isRecordCircleOrControlsView(View view) {
        return view != null && (view == controlsView || view == recordCircle);
    }

    private void showRestrictedHint() {
        if (delegate != null && delegate.checkCanRemoveRestrictionsByBoosts()) {
            return;
        }
        if (DialogObject.isChatDialog(dialog_id)) {
            TLRPC.Chat chat = accountInstance.getMessagesController().getChat(-dialog_id);
            BulletinFactory.of(parentFragment).createSimpleBulletin(R.raw.passcode_lock_close, LocaleController.formatString("SendPlainTextRestrictionHint", R.string.SendPlainTextRestrictionHint, ChatObject.getAllowedSendString(chat)), 3).show();
        }
    }

    private void openWebViewMenu() {
        createBotWebViewMenuContainer();
        Runnable onRequestWebView = () -> {
            AndroidUtilities.hideKeyboard(this);
            WebViewRequestProps props = WebViewRequestProps.of(currentAccount, dialog_id, dialog_id, botMenuWebViewTitle, botMenuWebViewUrl, BotWebViewAttachedSheet.TYPE_BOT_MENU_BUTTON, 0, parentFragment == null ? 0L : parentFragment.getSendMonoForumPeerId(), false, null, false, null, null, 0, false, false);
            if (LaunchActivity.instance != null && LaunchActivity.instance.getBottomSheetTabs() != null && LaunchActivity.instance.getBottomSheetTabs().tryReopenTab(props) != null) {
                if (botCommandsMenuButton != null) {
                    botCommandsMenuButton.setOpened(false);
                }
                return;
            }
            if (LinkManager.isWebAppLink(botMenuWebViewUrl)) {
                Browser.Progress progress = new Browser.Progress();
                progress.onEnd(() -> {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (botCommandsMenuButton != null) {
                            botCommandsMenuButton.setOpened(false);
                        }
                    });
                });
                Browser.openAsInternalIntent(getContext(), botMenuWebViewUrl, false, false, progress);
                return;
            }
            final TLRPC.User bot = MessagesController.getInstance(currentAccount).getUser(dialog_id);
            final String restriction_reason = MessagesController.getInstance(currentAccount).getRestrictionReason(bot == null ? null : bot.restriction_reason);
            if (!TextUtils.isEmpty(restriction_reason)) {
                MessagesController.getInstance(currentAccount).showCantOpenAlert(parentFragment, restriction_reason);
                return;
            }
//            if (AndroidUtilities.isTablet() || true) {
                BotWebViewSheet webViewSheet = new BotWebViewSheet(getContext(), resourcesProvider);
                webViewSheet.setDefaultFullsize(false);
                webViewSheet.setNeedsContext(true);
                webViewSheet.setParentActivity(parentActivity);
                webViewSheet.requestWebView(parentFragment, props);
                webViewSheet.show();

                if (botCommandsMenuButton != null) {
                    botCommandsMenuButton.setOpened(false);
                }
//            } else {
//                if (parentFragment != null && parentFragment.getParentActivity() != null) {
//                    BotWebViewAttachedSheet sheet = parentFragment.createBotViewer();
//                    sheet.setDefaultFullsize(false);
//                    sheet.setNeedsContext(false);
//                    sheet.setParentActivity(parentFragment.getParentActivity());
//                    sheet.requestWebView(parentFragment, props);
//                    sheet.show();
//
//                    if (botCommandsMenuButton != null) {
//                        botCommandsMenuButton.setOpened(false);
//                    }
//                }
//            }
        };

        if (SharedPrefsHelper.isWebViewConfirmShown(currentAccount, dialog_id) || MessagesController.getInstance(currentAccount).whitelistedBots.contains(dialog_id)) {
            onRequestWebView.run();
        } else {
            AlertsCreator.createBotLaunchAlert(parentFragment, MessagesController.getInstance(currentAccount).getUser(dialog_id), () -> {
                onRequestWebView.run();
                SharedPrefsHelper.setWebViewConfirmShown(currentAccount, dialog_id, true);
            }, () -> {
                if (botCommandsMenuButton != null && !SharedPrefsHelper.isWebViewConfirmShown(currentAccount, dialog_id))  {
                    botCommandsMenuButton.setOpened(false);
                }
            });
        }
    }

    public void setBotWebViewButtonOffsetX(float offset) {
        emojiButton.setTranslationX(offset);
        if (messageEditText != null) {
            messageTextTranslationX = offset;
            updateMessageTextParams();
        }
        attachButton.setTranslationX(attachLayoutPaddingTranslationX + attachLayoutTranslationX + offset);
        audioVideoSendButton.setTranslationX(offset);
        if (botButton != null) {
            botButton.setTranslationX(offset);
        }
    }

    public void setComposeShadowAlpha(float alpha) {
        composeShadowAlpha = alpha;
        invalidate();
    }

    public ChatActivityBotWebViewButton getBotWebViewButton() {
        createBotWebViewButton();
        return botWebViewButton;
    }

    public ChatActivity getParentFragment() {
        return parentFragment;
    }

    private void checkBotMenu() {
        final boolean shouldBeExpanded = (messageEditText == null || TextUtils.isEmpty(messageEditText.getText())) && !(keyboardVisible || waitingForKeyboardOpen || isPopupShowing());
        if (shouldBeExpanded) {
            createBotCommandsMenuButton();
        }
        if (botCommandsMenuButton != null) {
            boolean wasExpanded = botCommandsMenuButton.expanded;
            botCommandsMenuButton.setExpanded(shouldBeExpanded, true);
            if (wasExpanded != botCommandsMenuButton.expanded) {
                beginDelayedTransition();
            }
        }
    }

    public void forceSmoothKeyboard(boolean smoothKeyboard) {
        this.smoothKeyboard = smoothKeyboard && !AndroidUtilities.isInMultiwindow && (parentFragment == null || !parentFragment.isInBubbleMode());
    }

    protected void onLineCountChanged(int oldLineCount, int newLineCount) {

    }

    private void startLockTransition() {
        AnimatorSet animatorSet = new AnimatorSet();
        try {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Exception ignored) {}

        ObjectAnimator translate = ObjectAnimator.ofFloat(this, "lockAnimatedTranslation", startTranslation);
        translate.setStartDelay(100);
        translate.setDuration(350);
        ObjectAnimator snap = ObjectAnimator.ofFloat(this, "snapAnimationProgress", 1f);
        snap.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        snap.setDuration(250);

        SharedConfig.removeLockRecordAudioVideoHint();

        animatorSet.playTogether(
                snap,
                translate,
                ObjectAnimator.ofFloat(this, "slideToCancelProgress", 1f).setDuration(200),
                ObjectAnimator.ofFloat(slideText, "cancelToProgress", 1f)
        );

        animatorSet.start();
        voiceLiveSync(); // [VOICE-LIVE] locked: the live transcript starts now
    }

    public int getBackgroundTop() {
        int t = getTop();
        if (topView != null && topView.getVisibility() == View.VISIBLE) {
            t += topView.getLayoutParams().height;
        }
        return t;
    }

    @Override
    protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
        boolean clip = child == topView || child == textFieldContainer;
        if (clip) {
            final float separatorY = getMeasuredHeight() - animatorInputFieldHeight.getFactor();
            canvas.save();
            if (child == textFieldContainer) {
                canvas.clipRect(0, separatorY, getMeasuredWidth(), getMeasuredHeight());
            }
            if (child == topView) {
                canvas.clipRect(0, 0, getMeasuredWidth(), separatorY);
            }
        }
        boolean result = super.drawChild(canvas, child, drawingTime);
        if (clip) {
            canvas.restore();
        }
        return result;
    }

    public boolean allowBlur = true;
    public boolean shouldDrawBackground = true;
    public boolean shouldDrawRecordedAudioPanelInParent;
    public boolean isStories;

    Paint backgroundPaint = new Paint();
    private float composeShadowAlpha = 1f;
    private Rect blurBounds = new Rect();
    @Override
    protected void onDraw(Canvas canvas) {
        drawBackground(canvas, true);
    }

    public void drawBackground(Canvas canvas, boolean withComposeShadowDrawable) {
        if (!shouldDrawBackground) {
            return;
        }
        int top = animatedTop;
        top += Theme.chat_composeShadowDrawable.getIntrinsicHeight() * (1f - composeShadowAlpha);
        if (topView != null && topView.getVisibility() == View.VISIBLE) {
            top += (1f - getTopViewEnterProgress()) * topView.getLayoutParams().height;
        }
        int bottom = top + Theme.chat_composeShadowDrawable.getIntrinsicHeight();

        if (withComposeShadowDrawable) {
            Theme.chat_composeShadowDrawable.setAlpha((int) (composeShadowAlpha * 0xFF));
            Theme.chat_composeShadowDrawable.setBounds(0, top, getMeasuredWidth(), bottom);
            Theme.chat_composeShadowDrawable.draw(canvas);
        }

        if (allowBlur) {
            backgroundPaint.setColor(getThemedColor(Theme.key_chat_messagePanelBackground));
            if (SharedConfig.chatBlurEnabled() && sizeNotifierLayout != null) {
                blurBounds.set(0, bottom, getWidth(), getHeight());
                sizeNotifierLayout.drawBlurRect(canvas, getTop(), blurBounds, backgroundPaint, false);
            } else {
                canvas.drawRect(0, bottom, getWidth(), getHeight(), backgroundPaint);
            }
        } else {
            canvas.drawRect(0, bottom, getWidth(), getHeight(), getThemedPaint(Theme.key_paint_chatComposeBackground));
        }
    }

    public float getVisualHeight() {
        float top = animatedTop;
        if (topView != null && topView.getVisibility() == View.VISIBLE) {
            top += (1f - getTopViewEnterProgress()) * topView.getLayoutParams().height;
        }
        return getMeasuredHeight() - top;
    }


    private boolean dismissSendPreviewSent;
    private final Runnable dismissSendPreview = () -> {
        if (messageSendPreview != null) {
            messageSendPreview.dismiss(dismissSendPreviewSent);
            messageSendPreview = null;
        };
    };

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    private ActionBarMenuSubItem actionScheduleButton;
    private boolean onSendLongClick(View view) {
        if (isInScheduleMode() || parentFragment != null && parentFragment.getChatMode() == ChatActivity.MODE_QUICK_REPLIES || animatorEphemeralMessageVisibility.getValue()) {
            return false;
        }

        if (isStories || (messageEditText == null || TextUtils.isEmpty(messageEditText.getText())) && parentFragment != null && parentFragment.messagePreviewParams != null && parentFragment.messagePreviewParams.forwardMessages != null && parentFragment.messagePreviewParams.forwardMessages.messages != null && !parentFragment.messagePreviewParams.forwardMessages.messages.isEmpty()) {

            boolean self = parentFragment != null && UserObject.isUserSelf(parentFragment.getCurrentUser());

            if (sendPopupLayout == null) {
                sendPopupLayout = new ActionBarPopupWindow.ActionBarPopupWindowLayout(parentActivity, resourcesProvider);
                sendPopupLayout.setAnimationEnabled(false);
                sendPopupLayout.setOnTouchListener(new OnTouchListener() {

                    private android.graphics.Rect popupRect = new android.graphics.Rect();

                    @Override
                    public boolean onTouch(View v, MotionEvent event) {
                        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                            if (sendPopupWindow != null && sendPopupWindow.isShowing()) {
                                v.getHitRect(popupRect);
                                if (!popupRect.contains((int) event.getX(), (int) event.getY())) {
                                    sendPopupWindow.dismiss();
                                }
                            }
                        }
                        return false;
                    }
                });
                sendPopupLayout.setDispatchKeyEventListener(keyEvent -> {
                    if (keyEvent.getKeyCode() == KeyEvent.KEYCODE_BACK && keyEvent.getRepeatCount() == 0 && sendPopupWindow != null && sendPopupWindow.isShowing()) {
                        sendPopupWindow.dismiss();
                    }
                });
                sendPopupLayout.setShownFromBottom(false);

                boolean scheduleButtonValue = parentFragment != null && parentFragment.canScheduleMessage();
                boolean sendWithoutSoundButtonValue = !(self || slowModeTimer > 0 && !isInScheduleMode());
                if (scheduleButtonValue) {
                    actionScheduleButton = new ActionBarMenuSubItem(getContext(), true, !sendWithoutSoundButtonValue, resourcesProvider);
                    if (self) {
                        actionScheduleButton.setTextAndIcon(LocaleController.getString(R.string.SetReminder), R.drawable.msg_calendar2);
                    } else {
                        actionScheduleButton.setTextAndIcon(LocaleController.getString(R.string.ScheduleMessage), R.drawable.msg_calendar2);
                    }
                    actionScheduleButton.setMinimumWidth(dp(196));
                    actionScheduleButton.setOnClickListener(v -> {
                        if (sendPopupWindow != null && sendPopupWindow.isShowing()) {
                            sendPopupWindow.dismiss();
                        }
                        AlertsCreator.createScheduleDatePickerDialog(parentActivity, parentFragment.getDialogId(), new AlertsCreator.ScheduleDatePickerDelegate() {
                            @Override
                            public void didSelectDate(boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
                                sendMessageInternal(notify, scheduleDate, 0, 0, true);
                            }
                        }, resourcesProvider);
                    });
                    sendPopupLayout.addView(actionScheduleButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, DEFAULT_HEIGHT));
                    SharedConfig.removeScheduledHint();
                    if (!self && dialog_id > 0) {
                        sendWhenOnlineButton = new ActionBarMenuSubItem(getContext(), true, !sendWithoutSoundButtonValue, resourcesProvider);
                        sendWhenOnlineButton.setTextAndIcon(LocaleController.getString(R.string.SendWhenOnline), R.drawable.msg_online);
                        sendWhenOnlineButton.setMinimumWidth(dp(196));
                        sendWhenOnlineButton.setOnClickListener(v -> {
                            if (sendPopupWindow != null && sendPopupWindow.isShowing()) {
                                sendPopupWindow.dismiss();
                            }
                            sendMessageInternal(true, 0x7FFFFFFE, 0, 0, true);
                        });
                        sendPopupLayout.addView(sendWhenOnlineButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, DEFAULT_HEIGHT));
                    }
                }
                if (sendWithoutSoundButtonValue) {
                    ActionBarMenuSubItem sendWithoutSoundButton = new ActionBarMenuSubItem(getContext(), !scheduleButtonValue, true, resourcesProvider);
                    sendWithoutSoundButton.setTextAndIcon(LocaleController.getString(R.string.SendWithoutSound), R.drawable.input_notify_off);
                    sendWithoutSoundButton.setMinimumWidth(dp(196));
                    sendWithoutSoundButton.setOnClickListener(v -> {
                        if (sendPopupWindow != null && sendPopupWindow.isShowing()) {
                            sendPopupWindow.dismiss();
                        }
                        sendMessageInternal(false, 0, 0, 0, true);
                    });
                    sendPopupLayout.addView(sendWithoutSoundButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, DEFAULT_HEIGHT));
                }
                sendPopupWindow = new ActionBarPopupWindow(sendPopupLayout, LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT) {
                    @Override
                    public void dismiss() {
                        super.dismiss();
                        sendButton.invalidate();
                    }
                };
                sendPopupWindow.setAnimationEnabled(false);
                sendPopupWindow.setAnimationStyle(R.style.PopupContextAnimation2);
                sendPopupWindow.setOutsideTouchable(true);
                sendPopupWindow.setClippingEnabled(true);
                sendPopupWindow.setInputMethodMode(ActionBarPopupWindow.INPUT_METHOD_NOT_NEEDED);
                sendPopupWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED);
                sendPopupWindow.getContentView().setFocusableInTouchMode(true);
                SharedConfig.removeScheduledOrNoSoundHint();

                if (delegate != null) {
                    delegate.onSendLongClick();
                }
            }
            if (actionScheduleButton != null) {
                actionScheduleButton.setVisibility(voiceOnce ? View.GONE : View.VISIBLE);
            }

            if (sendWhenOnlineButton != null) {
                TLRPC.User user = parentFragment == null ? null : parentFragment.getCurrentUser();
                if (user != null && !user.bot && !(user.status instanceof TLRPC.TL_userStatusEmpty) && !(user.status instanceof TLRPC.TL_userStatusOnline) && !(user.status instanceof TLRPC.TL_userStatusRecently) && !(user.status instanceof TLRPC.TL_userStatusLastMonth) && !(user.status instanceof TLRPC.TL_userStatusLastWeek)) {
                    sendWhenOnlineButton.setVisibility(VISIBLE);
                } else {
                    sendWhenOnlineButton.setVisibility(GONE);
                }
            }
            sendPopupLayout.setupRadialSelectors(getThemedColor(Theme.key_dialogButtonSelector));
            sendPopupLayout.measure(MeasureSpec.makeMeasureSpec(dp(1000), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(dp(1000), MeasureSpec.AT_MOST));
            sendPopupWindow.setFocusable(true);
            view.getLocationInWindow(location);
            int y;
            if (keyboardVisible && ChatActivityEnterView.this.getMeasuredHeight() > dp(topView != null && topView.getVisibility() == VISIBLE ? DEFAULT_HEIGHT + 58 : 58)) {
                y = location[1] + view.getMeasuredHeight();
            } else {
                y = location[1] - sendPopupLayout.getMeasuredHeight() - dp(2);
            }
            sendPopupWindow.showAtLocation(view, Gravity.LEFT | Gravity.TOP, location[0] + view.getMeasuredWidth() - sendPopupLayout.getMeasuredWidth() + dp(8), y);
            sendPopupWindow.dimBehind();
            sendButton.invalidate();
            try {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            } catch (Exception ignore) {}

            return true;
        }

        if (messageSendPreview != null) {
            messageSendPreview.dismiss(false);
        }
        AndroidUtilities.cancelRunOnUIThread(dismissSendPreview);
        messageSendPreview = new MessageSendPreview(getContext(), resourcesProvider) {
            @Override
            protected void onEffectChange(long effectId) {
                ChatActivityEnterView.this.setEffectId(effectId);
            }
        };
        messageSendPreview.setOnDismissListener(di -> {
            messageSendPreview = null;
        });

        final boolean containsSendMessage = audioToSendMessageObject != null || messageEditText != null && !TextUtils.isEmpty(messageEditText.getText());
        boolean putCameraTexture = false;
        ArrayList<MessageObject> messages = new ArrayList<>();
        int id = 0;

        if (richDraftMessage != null) {
            TLRPC.TL_message message = new TLRPC.TL_message();
            message.id = id++;
            message.out = true;
            message.peer_id = MessagesController.getInstance(currentAccount).getPeer(dialog_id);
            message.from_id = MessagesController.getInstance(currentAccount).getPeer(UserConfig.getInstance(currentAccount).getClientUserId());
            message.rich_message = richDraftMessage;
            MessageObject messageObject = new MessageObject(currentAccount, message, false, true);
            if (replyingMessageObject != null && !replyingMessageObject.isTopicMainMessage) {
                messageObject.replyMessageObject = replyingMessageObject;
            }
            messageObject.isOutOwnerCached = true;
            messageObject.generateLayout(null);
            messageObject.notime = true;
            messageObject.sendPreview = true;
            messages.add(messageObject);
        } else if (audioToSend != null) {
            TLRPC.TL_message message = new TLRPC.TL_message();
            message.id = id++;
            message.out = true;
            message.peer_id = MessagesController.getInstance(currentAccount).getPeer(dialog_id);
            message.from_id = MessagesController.getInstance(currentAccount).getPeer(UserConfig.getInstance(currentAccount).getClientUserId());
            message.media = new TLRPC.TL_messageMediaDocument();
            message.media.voice = true;
            message.media.document = audioToSend;
            message.send_state = MessageObject.MESSAGE_SEND_STATE_SENDING;
            message.attachPath = audioToSendPath;
            MessageObject messageObject = new MessageObject(currentAccount, message, false, true);
            if (replyingMessageObject != null && !replyingMessageObject.isTopicMainMessage) {
                messageObject.replyMessageObject = replyingMessageObject;
            }
            messageObject.isOutOwnerCached = true;
            messageObject.generateLayout(null);
            messageObject.notime = true;
            messageObject.sendPreview = true;
            messages.add(messageObject);
        } else if (containsSendMessage) {
            TLRPC.TL_message message = new TLRPC.TL_message();
            message.id = id++;
            message.out = true;
            message.peer_id = MessagesController.getInstance(currentAccount).getPeer(dialog_id);
            message.from_id = MessagesController.getInstance(currentAccount).getPeer(UserConfig.getInstance(currentAccount).getClientUserId());

            CharSequence[] text = new CharSequence[]{ new SpannableStringBuilder(messageEditText == null ? "" : messageEditText.getTextToUse()) };
            MessageObject.addLinks(true, text[0]);
            message.entities.addAll(MediaDataController.getInstance(currentAccount).getEntities(text, true));
            message.message = text[0].toString();

            if (replyingMessageObject != null && !replyingMessageObject.isTopicMainMessage) {
                TLRPC.TL_messageReplyHeader reply_to = new TLRPC.TL_messageReplyHeader();
                if (replyingTopMessage != null) {
                    reply_to.flags |= 2;
                    reply_to.reply_to_top_id = replyingTopMessage.getId();
                }
                reply_to.flags |= 16;
                reply_to.reply_to_msg_id = replyingMessageObject.getId();
                message.reply_to = reply_to;
            }
            if (messageWebPage != null) {
                TLRPC.TL_messageMediaWebPage media = new TLRPC.TL_messageMediaWebPage();
                media.webpage = messageWebPage;
                if (parentFragment != null && parentFragment.messagePreviewParams != null && parentFragment.messagePreviewParams.hasMedia) {
                    media.force_small_media = parentFragment.messagePreviewParams.webpageSmall;
                    media.force_large_media = !parentFragment.messagePreviewParams.webpageSmall;
                    message.invert_media = parentFragment.messagePreviewParams.webpageTop;
                }
                message.media = media;
            }

            MessageObject messageObject = new MessageObject(currentAccount, message, false, false);
            if (replyingMessageObject != null && !replyingMessageObject.isTopicMainMessage) {
                messageObject.replyMessageObject = replyingMessageObject;
            }
            messageObject.sendPreview = true;
            messageObject.isOutOwnerCached = true;
            messageObject.type = MessageObject.TYPE_TEXT;
            messageObject.generateLayout(null);
            messageObject.notime = true;
            messages.add(messageObject);
        } else if (parentFragment != null && parentFragment.instantCameraView != null && parentFragment.instantCameraView.getTextureView() != null) {
            putCameraTexture = true;
            messageSendPreview.setCameraTexture(parentFragment.instantCameraView.getTextureView());
        }

//        if (parentFragment != null && parentFragment.messagePreviewParams != null && parentFragment.messagePreviewParams.forwardMessages != null && parentFragment.messagePreviewParams.forwardMessages.messages != null && !parentFragment.messagePreviewParams.forwardMessages.messages.isEmpty()) {
//            for (MessageObject msg : parentFragment.messagePreviewParams.forwardMessages.messages) {
//                TLRPC.TL_message tlmsg = new TLRPC.TL_message();
//                tlmsg.id = id++;
//                tlmsg.flags = msg.messageOwner.flags;
//                tlmsg.message = msg.messageOwner.message;
//                tlmsg.entities = msg.messageOwner.entities;
//                tlmsg.media = msg.messageOwner.media;
//                tlmsg.peer_id = MessagesController.getInstance(currentAccount).getPeer(dialog_id);
//                tlmsg.out = true;
//                tlmsg.grouped_id = msg.messageOwner.grouped_id;
//                TLRPC.TL_messageFwdHeader fwd = new TLRPC.TL_messageFwdHeader();
//                fwd.flags |= 1;
//                fwd.date = tlmsg.date;
//                tlmsg.date = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
//                fwd.from_id = msg.messageOwner.from_id;
//                tlmsg.fwd_from = fwd;
//                tlmsg.flags |= TLRPC.MESSAGE_FLAG_FWD;
//                tlmsg.from_id = MessagesController.getInstance(currentAccount).getPeer(UserConfig.getInstance(currentAccount).getClientUserId());
//                MessageObject fwdmsg = new MessageObject(currentAccount, tlmsg, true, false);
//                fwdmsg.notime = true;
//                fwdmsg.isOutOwnerCached = true;
//                messages.add(fwdmsg);
//            }
//        }

        messageSendPreview.setMessageObjects(messages);
        if (containsSendMessage && audioToSend == null) {
            messageSendPreview.setEditText(messageEditText, this::drawMessageEditText, canvas -> drawBackground(canvas, false));
        }
        messageSendPreview.setSendButton(sendButton, true, v -> {
            sentFromPreview = System.currentTimeMillis();
            final boolean shownDialog = sendMessage();
            if (!containsSendMessage && messageSendPreview != null) {
                messageSendPreview.dismiss(!shownDialog);
                messageSendPreview = null;
            } else {
                dismissSendPreviewSent = !shownDialog;
                AndroidUtilities.cancelRunOnUIThread(dismissSendPreview);
                AndroidUtilities.runOnUIThread(dismissSendPreview, 500);
            }
        });
        if ((containsSendMessage || putCameraTexture) && dialog_id >= 0) {
            messageSendPreview.allowEffectSelector(parentFragment);
            messageSendPreview.setEffectId(effectId);
        }

        ItemOptions options = ItemOptions.makeOptions(this, resourcesProvider, sendButton);

        final boolean self = parentFragment != null && UserObject.isUserSelf(parentFragment.getCurrentUser());
        boolean scheduleButtonValue = parentFragment != null && parentFragment.canScheduleMessage();
        boolean sendWithoutSoundButtonValue = !(self || slowModeTimer > 0 && !isInScheduleMode());
        if (scheduleButtonValue) {
            options.add(R.drawable.msg_calendar2, getString(self ? R.string.SetReminder : R.string.ScheduleMessage), () -> {
                AlertsCreator.createScheduleDatePickerDialog(parentActivity, parentFragment.getDialogId(), new AlertsCreator.ScheduleDatePickerDelegate() {
                    @Override
                    public void didSelectDate(boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
                        sendMessageInternal(notify, scheduleDate, scheduleRepeatPeriod, 0, true);
                        if (messageSendPreview != null) {
                            messageSendPreview.dismissInstant();
                            messageSendPreview = null;
                        }
                    }
                }, resourcesProvider);
            });

            if (!self && dialog_id > 0) {
                options.add(R.drawable.msg_online, getString(R.string.SendWhenOnline), () -> {
                    sendMessageInternal(true, 0x7FFFFFFE, 0, 0, true);
                    if (messageSendPreview != null) {
                        messageSendPreview.dismiss(false);
                        messageSendPreview = null;
                    }
                });
                sendWhenOnlineButton = options.getLast();
            }
        }

        if (parentFragment != null && delegate != null && ChatObject.isMonoForum(parentFragment.getCurrentChat())) {
            options.add(R.drawable.input_suggest_paid_24, getString(R.string.PostSuggestionsSendWithOffer), () -> {
                if (messageSendPreview != null) {
                    messageSendPreview.dismiss(false);
                    messageSendPreview = null;
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (delegate != null) {
                        delegate.didPressSuggestionButton();
                    }
                }, 600);
            });
            /*
            options.add(R.drawable.input_suggest_paid_24, getString(R.string.PostSuggestionsSendWithOffer), () -> {
                new StarsSuggestionSheet(getContext(), currentAccount, parentFragment.getDialogId(),
                        parentFragment.messageSuggestionParams != null ? parentFragment.messageSuggestionParams: MessageSuggestionParams.empty(),
                        parentFragment, resourcesProvider, StarsSuggestionSheet.MODE_INPUT, (params) -> {

                    parentFragment.messageSuggestionParams = params;
                    sendMessageInternal(true, 0, 0, true);

                    if (messageSendPreview != null) {
                        messageSendPreview.dismiss(true);
                        messageSendPreview = null;
                    }
                }).show();
            })
            ;*/
        }

        if (sendWithoutSoundButtonValue) {
            options.add(R.drawable.input_notify_off, getString(R.string.SendWithoutSound), () -> {
                sentFromPreview = System.currentTimeMillis();
                final boolean shownDialog = sendMessageInternal(false, 0, 0, 0, true);
                if (!containsSendMessage && messageSendPreview != null) {
                    messageSendPreview.dismiss(!shownDialog);
                    messageSendPreview = null;
                } else {
                    dismissSendPreviewSent = !shownDialog;
                    AndroidUtilities.cancelRunOnUIThread(dismissSendPreview);
                    AndroidUtilities.runOnUIThread(dismissSendPreview, 500);
                }
            });
        }
        options.setupSelectors();
        if (sendWhenOnlineButton != null) {
            TLRPC.User user = parentFragment == null ? null : parentFragment.getCurrentUser();
            if (user != null && !user.bot && !(user.status instanceof TLRPC.TL_userStatusEmpty) && !(user.status instanceof TLRPC.TL_userStatusOnline) && !(user.status instanceof TLRPC.TL_userStatusRecently) && !(user.status instanceof TLRPC.TL_userStatusLastMonth) && !(user.status instanceof TLRPC.TL_userStatusLastWeek)) {
                sendWhenOnlineButton.setVisibility(VISIBLE);
            } else {
                sendWhenOnlineButton.setVisibility(GONE);
            }
        }
        messageSendPreview.setItemOptions(options);

        messageSendPreview.show();

        try {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Exception ignore) {}

        return false;
    }

    private void createBotCommandsMenuContainer() {
        if (botCommandsMenuContainer != null) {
            return;
        }
        botCommandsMenuContainer = new BotCommandsMenuContainer(getContext()) {
            boolean ignoreLayout = false;

            @Override
            protected void onDismiss() {
                super.onDismiss();
                if (botCommandsMenuButton != null) {
                    botCommandsMenuButton.setOpened(false);
                }
            }

            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                if (!ignoreLayout) {
                    ignoreLayout = true;
                    updateBotCommandsMenuContainerTopPadding();
                }
            }
        };
        botCommandsMenuContainer.listView.setLayoutManager(new LinearLayoutManager(getContext()));
        botCommandsMenuContainer.listView.setAdapter(botCommandsAdapter = new BotCommandsMenuView.BotCommandsAdapter());
        botCommandsMenuContainer.listView.setOnItemClickListener(new RecyclerListView.OnItemClickListener() {
            @Override
            public void onItemClick(View view, int position) {
                if (view instanceof BotCommandsMenuView.BotCommandView) {
                    String command = ((BotCommandsMenuView.BotCommandView) view).getCommand();
                    if (TextUtils.isEmpty(command)) {
                        return;
                    }
                    if (isInScheduleMode()) {
                        AlertsCreator.createScheduleDatePickerDialog(parentActivity, dialog_id, (notify, scheduleDate, scheduleRepeatPeriod) -> {
                            final SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(command, dialog_id, replyingMessageObject, getThreadMessage(), null, false, null, null, null, notify, scheduleDate, scheduleRepeatPeriod, null, false);
                            params.sendMessageChatArguments = parentFragment != null ? parentFragment.getMessageChatSendParams() : null;
                            params.effect_id = effectId;
                            SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
                            setFieldText("");
                            botCommandsMenuContainer.dismiss();
                            sendButton.setEffect(effectId = 0);
                        }, resourcesProvider);
                    } else {
                        if (parentFragment != null && parentFragment.checkSlowMode(view)) {
                            return;
                        }
                        AlertsCreator.ensurePaidMessageConfirmation(currentAccount, dialog_id, 1, stars -> {
                            final SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(command, dialog_id, replyingMessageObject, getThreadMessage(), null, false, null, null, null, true, 0, 0, null, false);
                            params.sendMessageChatArguments = parentFragment != null ? parentFragment.getMessageChatSendParams() : null;
                            params.effect_id = effectId;
                            params.payStars = stars;
                            params.monoForumPeer = getSendMonoForumPeerId();
                            params.suggestionParams = getSendMessageSuggestionParams();
                            SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
                            setFieldText("");
                            botCommandsMenuContainer.dismiss();
                            sendButton.setEffect(effectId = 0);
                        });
                    }
                }
            }
        });
        botCommandsMenuContainer.listView.setOnItemLongClickListener(new RecyclerListView.OnItemLongClickListener() {
            @Override
            public boolean onItemClick(View view, int position) {
                if (view instanceof BotCommandsMenuView.BotCommandView) {
                    String command = ((BotCommandsMenuView.BotCommandView) view).getCommand();
                    setFieldText(command + " ");
                    botCommandsMenuContainer.dismiss();
                    return true;
                }
                return false;
            }
        });
        botCommandsMenuContainer.setClipToPadding(false);
        sizeNotifierLayout.addView(botCommandsMenuContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.BOTTOM));
        botCommandsMenuContainer.setVisibility(View.GONE);

        if (lastBotInfo != null) {
            botCommandsAdapter.setBotInfo(lastBotInfo);
        }
        updateBotCommandsMenuContainerTopPadding();
    }

    private void updateBotCommandsMenuContainerTopPadding() {
        if (botCommandsMenuContainer == null) {
            return;
        }
        int padding;

        final int viewsCount = botCommandsMenuContainer.listView.getChildCount();
        int measuredFourViewsHeight = 0;
        for (int i = 0; i < viewsCount; i++) {
            final View child = botCommandsMenuContainer.listView.getChildAt(i);
            if (i < 4) {
                measuredFourViewsHeight += child.getMeasuredHeight();
            }
        }

        if (measuredFourViewsHeight > 0) {
            padding = Math.max(0, sizeNotifierLayout.getMeasuredHeight() - measuredFourViewsHeight - dp(8) - dp(viewsCount > 4 ? 12 : 0));
        } else {
            if (botCommandsAdapter.getItemCount() > 4) {
                padding = Math.max(0, sizeNotifierLayout.getMeasuredHeight() - dp(8 + 36 * 4.3f));
            } else {
                padding = Math.max(0, sizeNotifierLayout.getMeasuredHeight() - dp(8 + 36 * Math.max(1, Math.min(4, botCommandsAdapter.getItemCount()))));
            }
        }

        if (botCommandsMenuContainer.listView.getPaddingTop() != padding) {
            botCommandsMenuContainer.listView.setTopGlowOffset(padding);
            if (botCommandLastPosition == -1 && botCommandsMenuContainer.getVisibility() == View.VISIBLE && botCommandsMenuContainer.listView.getLayoutManager() != null) {
                LinearLayoutManager layoutManager = (LinearLayoutManager) botCommandsMenuContainer.listView.getLayoutManager();
                int p = layoutManager.findFirstVisibleItemPosition();
                if (p >= 0) {
                    View view = layoutManager.findViewByPosition(p);
                    if (view != null) {
                        botCommandLastPosition = p;
                        botCommandLastTop = view.getTop() - botCommandsMenuContainer.listView.getPaddingTop();
                    }
                }
            }
            botCommandsMenuContainer.listView.setPadding(0, padding, 0, dp(8));
        }
    }

    private void createBotWebViewMenuContainer() {
//        if (botWebViewMenuContainer != null) {
//            return;
//        }
//        botWebViewMenuContainer = new BotWebViewMenuContainer(getContext(), this) {
//            @Override
//            public void onDismiss() {
//                super.onDismiss();
//                if (botCommandsMenuButton != null) {
//                    botCommandsMenuButton.setOpened(false);
//                }
//            }
//        };
//        sizeNotifierLayout.addView(botWebViewMenuContainer, 15, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.BOTTOM));
//        botWebViewMenuContainer.setVisibility(GONE);
//        botWebViewMenuContainer.setOnDismissGlobalListener(()->{
//            if (botButtonsMessageObject != null && (messageEditText == null || TextUtils.isEmpty(messageEditText.getTextToUse())) && !botWebViewMenuContainer.hasSavedText()) {
//                showPopup(1, POPUP_CONTENT_BOT_KEYBOARD);
//            }
//        });
    }

    private ArrayList<TextWatcher> messageEditTextWatchers;
    private boolean messageEditTextEnabled = true;

    private class ChatActivityEditTextCaption extends EditTextCaption {
        public ChatActivityEditTextCaption(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context, resourcesProvider);
        }

        CanvasButton canvasButton;

        @Override
        protected void onScrollChanged(int horiz, int vert, int oldHoriz, int oldVert) {
            super.onScrollChanged(horiz, vert, oldHoriz, oldVert);
            if (delegate != null) {
                delegate.onEditTextScroll();
            }
        }

        @Override
        protected void onContextMenuOpen() {
            if (delegate != null) {
                delegate.onContextMenuOpen();
            }
        }

        @Override
        protected void onContextMenuClose() {
            if (delegate != null) {
                delegate.onContextMenuClose();
            }
        }

        private void send(InputContentInfoCompat inputContentInfo, boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
            if (messageSendPreview != null) {
                messageSendPreview.dismiss(true);
                messageSendPreview = null;
            }
            if (replyingQuote != null && parentFragment != null && replyingQuote.outdated) {
                parentFragment.showQuoteMessageUpdate();
                return;
            }
            ClipDescription description = inputContentInfo.getDescription();
            if (description.hasMimeType("image/gif")) {
                SendMessagesHelper.prepareSendingDocument(accountInstance, null, null, inputContentInfo.getContentUri(), null, "image/gif", dialog_id, replyingMessageObject, getThreadMessage(), null, replyingQuote, null, notify, 0, inputContentInfo, parentFragment != null ? parentFragment.getMessageChatSendParams() : null, false);
            } else {
                SendMessagesHelper.prepareSendingPhoto(accountInstance, null, inputContentInfo.getContentUri(), dialog_id, replyingMessageObject, getThreadMessage(), replyingQuote, null, null, null, inputContentInfo, 0, null, notify, 0, parentFragment == null ? 0 : parentFragment.getChatMode(), parentFragment != null ? parentFragment.getMessageChatSendParams() : null);
            }
            if (delegate != null) {
                delegate.onMessageSend(null, true, scheduleDate, scheduleRepeatPeriod, 0);
            }
        }

        @Override
        public InputConnection onCreateInputConnection(EditorInfo editorInfo) {
            final InputConnection ic = super.onCreateInputConnection(editorInfo);
            if (ic == null) {
                return null;
            }
            try {
                if (isEditingBusinessLink() || isLiveComment) {
                    EditorInfoCompat.setContentMimeTypes(editorInfo, null);
                } else {
                    EditorInfoCompat.setContentMimeTypes(editorInfo, new String[]{"image/gif", "image/*", "image/jpg", "image/png", "image/webp"});
                }
                final InputConnectionCompat.OnCommitContentListener callback = (inputContentInfo, flags, opts) -> {
                    if (isLiveComment) {
                        return true;
                    }
                    if (BuildCompat.isAtLeastNMR1() && (flags & InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0) {
                        try {
                            inputContentInfo.requestPermission();
                        } catch (Exception e) {
                            return false;
                        }
                    }
                    if (inputContentInfo.getDescription().hasMimeType("image/gif") || SendMessagesHelper.shouldSendWebPAsSticker(null, inputContentInfo.getContentUri())) {
                        if (isInScheduleMode()) {
                            AlertsCreator.createScheduleDatePickerDialog(parentActivity, parentFragment.getDialogId(), (notify, scheduleDate, scheduleRepeatPeriod) -> send(inputContentInfo, notify, scheduleDate, scheduleRepeatPeriod), resourcesProvider);
                        } else {
                            send(inputContentInfo, true, 0, 0);
                        }
                    } else {
                        editPhoto(inputContentInfo.getContentUri(), inputContentInfo.getDescription().getMimeType(0));
                    }
                    return true;
                };
                return InputConnectionCompat.createWrapper(ic, editorInfo, callback);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            return ic;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (stickersDragging || stickersExpansionAnim != null) {
                return false;
            }
            if (!sendPlainEnabled && !isEditingMessage()) {
                if (canvasButton == null) {
                    canvasButton = new CanvasButton(this);
                    canvasButton.setDelegate(() -> {
                        showRestrictedHint();
                    });
                }
                canvasButton.setRect(0, 0, getMeasuredWidth(), getMeasuredHeight());
                return canvasButton.checkTouchEvent(event);
            }
            if (isPopupShowing() && event.getAction() == MotionEvent.ACTION_DOWN) {
                if (searchingType != 0) {
                    setSearchingTypeInternal(0, false);
                    emojiView.closeSearch(false);
                    requestFocus();
                }
                showPopup(AndroidUtilities.usingHardwareInput ? 0 : 2, POPUP_CONTENT_EMOJI_KEYBOARD);
                if (stickersExpanded) {
                    setStickersExpanded(false, true, false);
                    waitingForKeyboardOpenAfterAnimation = true;
                    AndroidUtilities.runOnUIThread(() -> {
                        waitingForKeyboardOpenAfterAnimation = false;
                        openKeyboardInternal();
                    }, 200);
                } else {
                    openKeyboardInternal();
                }
                return true;
            }
            try {
                return super.onTouchEvent(event);
            } catch (Exception e) {
                FileLog.e(e);
            }
            return false;
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            if (preventInput) {
                return false;
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.isCtrlPressed() && !event.isAltPressed() && handleFormattingShortcut(event)) {
                return true;
            }
            return super.dispatchKeyEvent(event);
        }

        private boolean handleFormattingShortcut(KeyEvent event) {
            final boolean shift = event.isShiftPressed();
            int flag = 0;
            boolean link = false;
            if (!shift) {
                switch (event.getKeyCode()) {
                    case KeyEvent.KEYCODE_B: flag = TextStyleSpan.FLAG_STYLE_BOLD; break;
                    case KeyEvent.KEYCODE_I: flag = TextStyleSpan.FLAG_STYLE_ITALIC; break;
                    case KeyEvent.KEYCODE_U: flag = TextStyleSpan.FLAG_STYLE_UNDERLINE; break;
                    case KeyEvent.KEYCODE_E: flag = TextStyleSpan.FLAG_STYLE_MONO; break;
                    case KeyEvent.KEYCODE_K: link = true; break;
                }
            } else {
                switch (event.getKeyCode()) {
                    case KeyEvent.KEYCODE_X:
                    case KeyEvent.KEYCODE_S: flag = TextStyleSpan.FLAG_STYLE_STRIKE; break;
                    case KeyEvent.KEYCODE_M: flag = TextStyleSpan.FLAG_STYLE_MONO; break;
                    case KeyEvent.KEYCODE_P: flag = TextStyleSpan.FLAG_STYLE_SPOILER; break;
                }
            }
            if (!link && flag == 0) {
                return false;
            }
            if (getSelectionStart() == getSelectionEnd()) {
                return false;
            }
            if (link) {
                makeSelectedUrl();
            } else {
                toggleStyleForSelection(flag);
            }
            return true;
        }

        @Override
        protected void onSelectionChanged(int selStart, int selEnd) {
            super.onSelectionChanged(selStart, selEnd);
            if (delegate != null) {
                delegate.onTextSelectionChanged(selStart, selEnd);
            }
            updateFormatButton(true);
        }

        @Override
        protected void extendActionMode(ActionMode actionMode, Menu menu) {
            if (parentFragment != null) {
                parentFragment.extendActionMode(menu);
            } else {
                ChatActivityEnterView.this.extendActionMode(menu);
            }
        }

        @Override
        public boolean requestRectangleOnScreen(Rect rectangle) {
            rectangle.bottom += dp(1000);
            return super.requestRectangleOnScreen(rectangle);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            isInitLineCount = getMeasuredWidth() == 0 && getMeasuredHeight() == 0;
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            if (isInitLineCount) {
                lineCount = getLineCount();
                showAiButton(lineCount > 2 && !TextUtils.isEmpty(getText().toString().trim()));
                showRichButton(lineCount > 2 && !TextUtils.isEmpty(getText().toString().trim()));
            }
            isInitLineCount = false;
        }

        @Override
        public boolean onTextContextMenuItem(int id) {
            if (id == android.R.id.paste) {
                isPaste = true;

                ClipboardManager clipboard = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clipData = clipboard.getPrimaryClip();
                if (clipData != null) {
                    if (clipData.getItemCount() == 1 && clipData.getDescription().hasMimeType("image/*") && !isEditingBusinessLink()) {
                        editPhoto(clipData.getItemAt(0).getUri(), clipData.getDescription().getMimeType(0));
                    }
                }
            }
            return super.onTextContextMenuItem(id);
        }

        private void editPhoto(Uri uri, String mime) {
            final File file = AndroidUtilities.generatePicturePath(parentFragment != null && parentFragment.isSecretChat(), MimeTypeMap.getSingleton().getExtensionFromMimeType(mime));
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    InputStream in = getContext().getContentResolver().openInputStream(uri);
                    FileOutputStream fos = new FileOutputStream(file);
                    byte[] buffer = new byte[1024];
                    int lengthRead;
                    while ((lengthRead = in.read(buffer)) > 0) {
                        fos.write(buffer, 0, lengthRead);
                        fos.flush();
                    }
                    in.close();
                    fos.close();
                    MediaController.PhotoEntry photoEntry = new MediaController.PhotoEntry(0, -1, 0, file.getAbsolutePath(), 0, false, 0, 0, 0);
                    ArrayList<Object> entries = new ArrayList<>();
                    entries.add(photoEntry);
                    AndroidUtilities.runOnUIThread(() -> {
                        openPhotoViewerForEdit(entries, file);
                    });
                } catch (Throwable e) {
                    e.printStackTrace();
                }
            });
        }

        private void openPhotoViewerForEdit(ArrayList<Object> entries, File sourceFile) {
            if (parentFragment == null || parentFragment.getParentActivity() == null) {
                return;
            }
            MediaController.PhotoEntry photoEntry = (MediaController.PhotoEntry) entries.get(0);
            if (keyboardVisible) {
                AndroidUtilities.hideKeyboard(this);
                AndroidUtilities.runOnUIThread(new Runnable() {
                    @Override
                    public void run() {
                        openPhotoViewerForEdit(entries, sourceFile);
                    }
                }, 100);
                return;
            }

            PhotoViewer.getInstance().setParentActivity(parentFragment, resourcesProvider);
            PhotoViewer.getInstance().openPhotoForSelect(entries, 0, 2, false, new PhotoViewer.EmptyPhotoViewerProvider() {
                boolean sending;
                @Override
                public void sendButtonPressed(int index, VideoEditedInfo videoEditedInfo, boolean notify, int scheduleDate, int scheduleRepeatPeriod, boolean forceDocument) {
                    if (replyingQuote != null && parentFragment != null && replyingQuote.outdated) {
                        parentFragment.showQuoteMessageUpdate();
                        return;
                    }
                    ArrayList<SendMessagesHelper.SendingMediaInfo> photos = new ArrayList<>();
                    SendMessagesHelper.SendingMediaInfo info = new SendMessagesHelper.SendingMediaInfo();
                    if (!photoEntry.isVideo && photoEntry.imagePath != null) {
                        info.path = photoEntry.imagePath;
                    } else if (photoEntry.path != null) {
                        info.path = photoEntry.path;
                    }
                    info.thumbPath = photoEntry.thumbPath;
                    info.isLivePhoto = photoEntry.isLivePhoto();
                    info.isVideo = photoEntry.isVideo;
                    info.discardLivePhoto = photoEntry.isUnalivePhoto();
                    info.livePhotoVideoOffset = photoEntry.livePhotoVideoOffset;
                    info.livePhotoTimestampUs = photoEntry.livePhotoTimestampUs;
                    info.caption = photoEntry.caption != null ? photoEntry.caption.toString() : null;
                    info.entities = photoEntry.entities;
                    info.masks = photoEntry.stickers;
                    info.ttl = photoEntry.ttl;
                    info.videoEditedInfo = videoEditedInfo;
                    info.canDeleteAfter = true;
                    photos.add(info);
                    photoEntry.reset();
                    sending = true;
                    boolean updateStickersOrder = SendMessagesHelper.checkUpdateStickersOrder(info.caption);
                    SendMessagesHelper.prepareSendingMedia(accountInstance, photos, dialog_id, replyingMessageObject, getThreadMessage(), null, replyingQuote, false, false, editingMessageObject, notify, scheduleDate, scheduleRepeatPeriod, parentFragment == null ? 0 : parentFragment.getChatMode(), updateStickersOrder, null, parentFragment != null ? parentFragment.getMessageChatSendParams() : null, 0, false, 0, getSendMonoForumPeerId(), parentFragment != null ? parentFragment.messageSuggestionParams : null);
                    if (delegate != null) {
                        delegate.onMessageSend(null, true, scheduleDate, scheduleRepeatPeriod, 0);
                    }
                }

                @Override
                public void willHidePhotoViewer() {
                    if (!sending) {
                        try {
                            sourceFile.delete();
                        } catch (Throwable ignore) {

                        }
                    }
                }

                @Override
                public boolean canCaptureMorePhotos() {
                    return false;
                }
            }, parentFragment);
        }

        @Override
        protected Theme.ResourcesProvider getResourcesProvider() {
            return resourcesProvider;
        }

        @Override
        public boolean requestFocus(int direction, Rect previouslyFocusedRect) {
            if (!sendPlainEnabled && !isEditingMessage()) {
                return false;
            }
            onKeyboardShown();
            return super.requestFocus(direction, previouslyFocusedRect);
        }

        @Override
        public void setOffsetY(float offset) {
            super.setOffsetY(offset);
            if (sizeNotifierLayout.getForeground() != null) {
                sizeNotifierLayout.invalidateDrawable(sizeNotifierLayout.getForeground());
            }
        }
    }

    protected void onKeyboardShown() {

    }

    public void extendActionMode(Menu menu) {

    }

    /**
     * Samsung keyboard does not support incognito mode.
     * Also on samsung keyboard when the EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING flag is set, the keyboard starts to lag.
     */
    private boolean isKeyboardSupportIncognitoMode() {
        String keyboardName = Settings.Secure.getString(getContext().getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        return keyboardName == null || !keyboardName.startsWith("com.samsung");
    }

    private View mCustomWindowView;

    public void setCustomWindowView(View v) {
        mCustomWindowView = v;
        messageEditText.setWindowView(mCustomWindowView);
    }

    private void createMessageEditText() {
        if (messageEditText != null) {
            return;
        }

        messageEditText = new ChatActivityEditTextCaption(getContext(), resourcesProvider) {

            private boolean firstDraw = true;
            private final Paint dictFadePaint = new Paint();
            private LinearGradient dictFadeShader;
            private final Matrix dictFadeMatrix = new Matrix();
            @Override
            protected void onDraw(Canvas canvas) {
                // [DICTATION] scrolled text: the first visible line dissolves over one line height instead of being sliced
                final boolean fade = dictTopFade && getScrollY() > 0 && getLayout() != null;
                int sc = -1;
                if (fade) {
                    sc = canvas.saveLayer(-dp(4), getScrollY() - dp(48), getWidth() + dp(4), getScrollY() + getHeight() + dp(48), null);
                }
                // [DICTATION] Enhance rebuild: old text → stardust → new text, in the text's own coordinates
                final org.telegram.ui.Dictation.DictationRebuild fx = aiRebuild != null && aiRebuild.isActive() ? aiRebuild : dictation != null ? dictation.getRebuild() : null; // [AI-ALWAYS] same rebuild
                final boolean rebuilding = fx != null && fx.isActive() && getLayout() != null;
                int rsc = -1;
                final float rox = getTotalPaddingLeft(), roy = getTotalPaddingTop() + getOffsetY();
                if (rebuilding) rsc = fx.beginNew(canvas, rox, roy, getLayout().getWidth(), getLayout().getHeight());
                super.onDraw(canvas);
                if (rebuilding) fx.endNew(canvas, rsc, rox, roy, getLayout().getWidth(), getLayout().getHeight());
                if (fade) {
                    if (dictFadeShader == null) {
                        dictFadeShader = new LinearGradient(0, 0, 0, 1, new int[]{0xFF000000, 0xB3000000, 0x00000000}, new float[]{0f, .45f, 1f}, Shader.TileMode.CLAMP);
                        dictFadePaint.setShader(dictFadeShader);
                        dictFadePaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT));
                    }
                    final float top = getScrollY() + getExtendedPaddingTop() - dp(2);
                    final float h = getLineHeight() * 1.05f;
                    dictFadeMatrix.setScale(1, h);
                    dictFadeMatrix.postTranslate(0, top);
                    dictFadeShader.setLocalMatrix(dictFadeMatrix);
                    canvas.drawRect(-dp(4), getScrollY() - dp(48), getWidth() + dp(4), top + h, dictFadePaint);
                    canvas.restoreToCount(sc);
                }
                if (getLayout() != null && firstDraw) {
                    firstDraw = false;
                    checkSendButton(true);
                }
            }

            @Override
            public boolean onTextContextMenuItem(int id) {
                if (id == android.R.id.paste && handleRichHtmlPaste()) {
                    return true;
                }
                return super.onTextContextMenuItem(id);
            }

            float touchX, touchY;
            boolean clickMaybe;
            @Override
            public boolean onTouchEvent(MotionEvent event) {
                if (botCommandsMenuIsShowing()) {
                    if (event.getAction() == MotionEvent.ACTION_DOWN) {
                        touchX = event.getX();
                        touchY = event.getY();
                        clickMaybe = true;
                    } else if (clickMaybe && event.getAction() == MotionEvent.ACTION_MOVE) {
                        if (Math.abs(event.getX() - touchX) > AndroidUtilities.touchSlop || Math.abs(event.getY() - touchY) > AndroidUtilities.touchSlop) {
                            clickMaybe = false;
                        }
                    } else {
                        if (clickMaybe) {
                            if (delegate != null) {
                                fixHandlesColor();
                                delegate.onKeyboardRequested();
                            }
                            if (messageEditText != null && !AndroidUtilities.showKeyboard(messageEditText)) {
                                messageEditText.clearFocus();
                                messageEditText.requestFocus();
                            }
                        }
                    }
                    return clickMaybe;
                } else {
                    if (event.getAction() == MotionEvent.ACTION_DOWN) {
                        if (delegate != null) {
                            fixHandlesColor();
                            delegate.onKeyboardRequested();
                        }
                    }
                    return super.onTouchEvent(event);
                }
            }

            /*
             * The color of the handles changes when opened PhotoView and write a comment.
             */
            private void fixHandlesColor() {
                ThemeBind.editHandlesColor(this, Theme.key_chat_TextSelectionCursor, ChatActivityEnterView.this.resourcesProvider);
            }

            @Override
            public void setOffsetY(float offset) {
                super.setOffsetY(offset);
                messageEditTextContainer.invalidate();
            }

            @Override
            protected void onAttachedToWindow() {
                super.onAttachedToWindow();
                if (mCustomWindowView != null) {
                    setWindowView(mCustomWindowView);
                } else if (parentFragment != null && parentFragment.getParentLayout() != null && parentFragment.getParentLayout().isSheet()) {
                    setWindowView(parentFragment.getParentLayout().getWindow().getDecorView());
                } else {
                    setWindowView(parentActivity.getWindow().getDecorView());
                }
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                if (lineCount != messageEditText.getLineCount()) {
                    showAiButton(messageEditText.getLineCount() > 2 && messageEditText.getText() != null && !TextUtils.isEmpty(messageEditText.getText().toString().trim()));
                    showRichButton(messageEditText.getLineCount() > 2 && messageEditText.getText() != null && !TextUtils.isEmpty(messageEditText.getText().toString().trim()));
                }
            }
        };
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            messageEditText.setFallbackLineSpacing(false);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            messageEditText.setLocalePreferredLineHeightForMinimumUsed(false);
        }
        messageEditText.setDelegate(() -> {
            messageEditText.invalidateEffects();
            if (delegate != null) {
                delegate.onTextSpansChanged(messageEditText.getTextToUse());
            }
        });
        if (parentFragment != null && parentFragment.getParentLayout() != null && parentFragment.getParentLayout().isSheet()) {
            messageEditText.setWindowView(parentFragment.getParentLayout().getWindow().getDecorView());
        } else {
            messageEditText.setWindowView(parentActivity.getWindow().getDecorView());
        }
        TLRPC.EncryptedChat encryptedChat = parentFragment != null ? parentFragment.getCurrentEncryptedChat() : null;
        messageEditText.setAllowTextEntitiesIntersection(supportsSendingNewEntities());
        int flags = EditorInfo.IME_FLAG_NO_EXTRACT_UI;
        if (isKeyboardSupportIncognitoMode() && encryptedChat != null) {
            flags |= EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING;
        }
        messageEditText.setIncludeFontPadding(false);
        messageEditText.setImeOptions(flags);
        messageEditText.setInputType(commonInputType = (messageEditText.getInputType() | EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES | EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE));
        updateFieldHint(false);
        messageEditText.setSingleLine(false);
        messageEditText.setMaxLines(6);
        messageEditText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        messageEditText.setGravity(Gravity.BOTTOM);
        messageEditText.setPadding(0, dp(9), 0, dp(10));
        messageEditText.setBackgroundDrawable(null);
        ThemeBind.textColor(messageEditText, Theme.key_chat_messagePanelText, resourcesProvider);
        ThemeBind.linkTextColor(messageEditText, Theme.key_chat_messageLinkOut, resourcesProvider);
        ThemeBind.highlightColor(messageEditText, Theme.key_chat_inTextSelectionHighlight, resourcesProvider);
        ThemeBind.editHintColor(messageEditText, Theme.key_chat_messagePanelHint, resourcesProvider);
        ThemeBind.hintTextColor(messageEditText, Theme.key_chat_messagePanelHint, resourcesProvider);
        ThemeBind.cursorColor(messageEditText, Theme.key_chat_messagePanelCursor, resourcesProvider);
        ThemeBind.editHandlesColor(messageEditText, Theme.key_chat_TextSelectionCursor, resourcesProvider);
        messageEditTextContainer.addView(messageEditText, 1, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 52, 0, isChat ? 50 : 2, 1.5f));

        richDraftPreview = new RichMessageLayout.PreviewView(getContext(), currentAccount, resourcesProvider);
        richDraftPreview.setAllowActions(false);
        richDraftPreview.setMaxHeight(dp(150));
        richDraftPreview.setMinHeight(dp(DEFAULT_HEIGHT + DEFAULT_HEIGHT));
        richDraftPreview.setVisibility(View.GONE);
        richDraftPreview.setPadding(dp(8), dp(9), dp(8), dp(10));
        richDraftPreview.setOnClickListener(v -> openRichEditor());
        messageEditTextContainer.addView(richDraftPreview, 2, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 52 - 8, 0, (isChat ? 50 : 2) - 8, 1.5f));
        messageEditText.setOnKeyListener(new OnKeyListener() {

            @Override
            public boolean onKey(View view, int keyCode, KeyEvent keyEvent) {
                if (keyEvent != null) {
                    shiftPressed = keyEvent.isShiftPressed();
                    ctrlPressed = keyEvent.isCtrlPressed();
                }
                if (keyCode == KeyEvent.KEYCODE_BACK && !keyboardVisible && isPopupShowing() && keyEvent.getAction() == KeyEvent.ACTION_UP) {
                    if (ContentPreviewViewer.hasInstance() && ContentPreviewViewer.getInstance().isVisible()) {
                        ContentPreviewViewer.getInstance().closeWithMenu();
                        return true;
                    }
                    if (currentPopupContentType == POPUP_CONTENT_BOT_KEYBOARD && botButtonsMessageObject != null) {
                        return false;
                    }
                    if (keyEvent.getAction() == KeyEvent.ACTION_UP) {
                        if (currentPopupContentType == POPUP_CONTENT_BOT_KEYBOARD && botButtonsMessageObject != null) {
                            SharedPreferences preferences = MessagesController.getMainSettings(currentAccount);
                            preferences.edit().putInt("hidekeyboard_" + dialog_id, botButtonsMessageObject.getId()).commit();
                        }
                        if (searchingType != 0) {
                            setSearchingTypeInternal(0, true);
                            if (emojiView != null) {
                                emojiView.closeSearch(true);
                            }
                            messageEditText.requestFocus();
                        } else {
                            if (stickersExpanded) {
                                setStickersExpanded(false, true, false);
                            } else {
                                if (stickersExpansionAnim == null) {
                                    if (botButtonsMessageObject != null && currentPopupContentType != POPUP_CONTENT_BOT_KEYBOARD && TextUtils.isEmpty(messageEditText.getTextToUse())) {
                                        showPopup(1, POPUP_CONTENT_BOT_KEYBOARD);
                                    } else {
                                        showPopup(0, POPUP_CONTENT_EMOJI_KEYBOARD, true, false);
                                    }
                                }
                            }
                        }
                    }
                    return true;
                } else if (keyCode == KeyEvent.KEYCODE_ENTER && !keyEvent.isShiftPressed() && (sendByEnter ? !keyEvent.isCtrlPressed() : keyEvent.isCtrlPressed()) && keyEvent.getAction() == KeyEvent.ACTION_DOWN && editingMessageObject == null) {
                    sendMessage();
                    return true;
                }
                return false;
            }
        });
        messageEditText.setOnEditorActionListener(new TextView.OnEditorActionListener() {

            @Override
            public boolean onEditorAction(TextView textView, int i, KeyEvent keyEvent) {
                if (i == EditorInfo.IME_ACTION_SEND) {
                    sendMessage();
                    return true;
                } else if (keyEvent != null && i == EditorInfo.IME_NULL) {
                    if (!keyEvent.isShiftPressed() && (sendByEnter ? !keyEvent.isCtrlPressed() : keyEvent.isCtrlPressed()) && keyEvent.getAction() == KeyEvent.ACTION_DOWN && editingMessageObject == null) {
                        sendMessage();
                        return true;
                    }
                }
                return false;
            }
        });
        messageEditText.addTextChangedListener(new TextWatcher() {

            private boolean processChange;
            private boolean nextChangeIsSend;
            private CharSequence prevText;
            private boolean ignorePrevTextChange;
            boolean heightShouldBeChanged;

            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
                if (ignorePrevTextChange) {
                    return;
                }
                if (recordingAudioVideo && !dictTypingIntoField()) { // [DICT-VOICE] the dictation's words are wanted
                    prevText = charSequence.toString();
                }
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int start, int before, int count) {
                if (ignorePrevTextChange) {
                    return;
                }

                boolean allowChangeToSmile = true;
                int currentPage;
                if (emojiView == null) {
                    currentPage = MessagesController.getGlobalEmojiSettings().getInt("selected_page", 0);
                } else {
                    currentPage = emojiView.getCurrentPage();
                }
                if (currentPage == 0 || !allowStickers && !allowGifs) {
                    allowChangeToSmile = false;
                }

                if ((before == 0 && !TextUtils.isEmpty(charSequence) || before != 0 && TextUtils.isEmpty(charSequence)) && allowChangeToSmile) {
                    setEmojiButtonImage(false, true);
                }
                if (lineCount != messageEditText.getLineCount()) {
                    heightShouldBeChanged = (messageEditText.getLineCount() >= 4) != (lineCount >= 4);
                    if (!isInitLineCount && messageEditText.getMeasuredWidth() > 0) {
                        onLineCountChanged(lineCount, messageEditText.getLineCount());
                    }
                    lineCount = messageEditText.getLineCount();
                    showAiButton(lineCount > 2 && charSequence != null && !TextUtils.isEmpty(charSequence.toString().trim()));
                    showRichButton(lineCount > 2 && charSequence != null && !TextUtils.isEmpty(charSequence.toString().trim()));
                } else {
                    heightShouldBeChanged = false;
                }

                if (innerTextChange == 1) {
                    return;
                }
                if (sendByEnter && !ctrlPressed && !shiftPressed && !ignoreTextChange && !isPaste && editingMessageObject == null && count > before && charSequence.length() > 0 && charSequence.length() == start + count && charSequence.charAt(charSequence.length() - 1) == '\n') {
                    nextChangeIsSend = true;
                }
                isPaste = false;
                checkSendButton(true);
                CharSequence message = AndroidUtilities.getTrimmedString(charSequence.toString());
                if (delegate != null) {
                    if (!ignoreTextChange) {
                        if (before > count + 1 || (count - before) > 2 || TextUtils.isEmpty(charSequence)) {
                            messageWebPageSearch = true;
                        }
                        delegate.onTextChanged(charSequence, before > count + 1 || (count - before) > 2, false);
                    }
                }
                if (innerTextChange != 2 && (count - before) > 1) {
                    processChange = true;
                }
                if (editingMessageObject == null && !canWriteToChannel && message.length() != 0 && lastTypingTimeSend < System.currentTimeMillis() - 5000 && !ignoreTextChange) {
                    lastTypingTimeSend = System.currentTimeMillis();
                    if (delegate != null) {
                        delegate.needSendTyping();
                    }
                }
                updateSendButtonPaid();
            }

            @Override
            public void afterTextChanged(Editable editable) {
                if (ignorePrevTextChange) {
                    return;
                }
                if (prevText != null) {
                    ignorePrevTextChange = true;
                    editable.replace(0, editable.length(), prevText);
                    prevText = null;
                    ignorePrevTextChange = false;
                    return;
                }
                if (innerTextChange == 0) {
                    if (nextChangeIsSend) {
                        sendMessage();
                        nextChangeIsSend = false;
                    }
                    if (processChange) {
                        ImageSpan[] spans = editable.getSpans(0, editable.length(), ImageSpan.class);
                        for (int i = 0; i < spans.length; i++) {
                            editable.removeSpan(spans[i]);
                        }
                        Emoji.replaceEmoji(editable, messageEditText.getPaint().getFontMetricsInt(), false, null);
                        processChange = false;
                    }
                }

                int beforeLimit;
                codePointCount = Character.codePointCount(editable, 0, editable.length());
                boolean doneButtonEnabledLocal = true;
                if (currentLimit > 0 && (beforeLimit = currentLimit - codePointCount) <= (isLiveComment ? 5 : 100)) {
                    if (beforeLimit < -9999) {
                        beforeLimit = -9999;
                    }
                    createCaptionLimitView();
                    captionLimitView.setNumber(beforeLimit, captionLimitView.getVisibility() == View.VISIBLE);
                    if (captionLimitView.getVisibility() != View.VISIBLE) {
                        captionLimitView.setVisibility(View.VISIBLE);
                        captionLimitView.setAlpha(0);
                        captionLimitView.setScaleX(0.5f);
                        captionLimitView.setScaleY(0.5f);
                    }
                    captionLimitView.animate().setListener(null).cancel();
                    captionLimitView.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(100).start();
                    if (beforeLimit < 0) {
                        doneButtonEnabledLocal = false;
                        captionLimitView.setTextColor(getThemedColor(Theme.key_text_RedRegular));
                    } else {
                        captionLimitView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
                    }
                } else if (captionLimitView != null) {
                    captionLimitView.animate().alpha(0).scaleX(0.5f).scaleY(0.5f).setDuration(100).setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            captionLimitView.setVisibility(View.GONE);
                        }
                    });
                }

                if (doneButtonEnabled != doneButtonEnabledLocal && (doneButton != null)) {
                    doneButtonEnabled = doneButtonEnabledLocal;
                    if (doneButton != null) {
                        doneButton.invalidate();
                    }
                }
                if (botCommandsMenuContainer != null) {
                    botCommandsMenuContainer.dismiss();
                }
                checkBotMenu();

                if (editingCaption && !captionLimitBulletinShown && !MessagesController.getInstance(currentAccount).premiumFeaturesBlocked() && !UserConfig.getInstance(currentAccount).isPremium() && codePointCount > MessagesController.getInstance(currentAccount).captionLengthLimitDefault && codePointCount < MessagesController.getInstance(currentAccount).captionLengthLimitPremium) {
                    captionLimitBulletinShown = true;
                    if (heightShouldBeChanged) {
                        AndroidUtilities.runOnUIThread(() -> showCaptionLimitBulletin(), 300);
                    } else {
                        showCaptionLimitBulletin();
                    }
                }

                showAiButton(lineCount > 2 && editable != null && !TextUtils.isEmpty(editable.toString().trim()));
                checkIsEphemeralMessage(true);
                showRichButton(lineCount > 2 && editable != null && !TextUtils.isEmpty(editable.toString().trim()));
            }
        });
        messageEditText.addTextChangedListener(new EditTextSuggestionsFix());
        messageEditText.setEnabled(messageEditTextEnabled);
        if (messageEditTextWatchers != null) {
            for (TextWatcher textWatcher : messageEditTextWatchers) {
                messageEditText.addTextChangedListener(textWatcher);
            }
            messageEditTextWatchers.clear();
        }
        updateFieldHint(false);
        updateSendAsButton(parentFragment != null && parentFragment.getFragmentBeginToShow());
        if (parentFragment != null) {
            parentFragment.applyDraftMaybe(false);
        }
        updateFieldRight(lastAttachVisible);
    }

    private boolean shownAiButton;
    private void showAiButton(boolean show_) {
        final boolean show = (show_ || richDraftActive) && parentFragment != null && !parentFragment.isSecretChat() && (dictation == null || !dictation.isActive()); // [DICTATION] the styles island replaces it

        if (shownAiButton == show) return;
        if (show) {
            MessagesController.getInstance(currentAccount).getTonesController().load();
        }
        shownAiButton = show;
        aiButton.setVisibility(View.VISIBLE);
        aiButton.animate()
            .alpha(show ? 1.0f : 0.0f)
            .scaleX(show ? 1.0f : 0.6f)
            .scaleY(show ? 1.0f : 0.6f)
            .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
            .setDuration(420)
            .withEndAction(() -> {
                if (!show) {
                    aiButton.setVisibility(View.GONE);
                }
            })
            .start();
        if (show) {
            aiButton.postDelayed(aiButtonIcon::animate, 220);

            if (aiHint != null) {
                aiHint.hide();
                aiHint = null;
            }

            if (
                MessagesController.getGlobalMainSettings().getInt("aihintshown", 0) < 3
            ) {
                final HintView2 thisHint = aiHint = new HintView2(getContext(), HintView2.DIRECTION_BOTTOM);
                aiHint.setMultilineText(true);
                aiHint.setText(getString(R.string.AIEditorHint));
                setHintGlass(aiHint);
                aiHint.setJointPx(0f, aiButton.getWidth() / 2f + dp(4));
                addView(aiHint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 200, Gravity.TOP, 0, -200 + 4, 0, 0));
                aiHint.setOnHiddenListener(() -> removeView(thisHint));
                aiHint.setDuration(4000L);
                aiHint.show();
                MessagesController.getGlobalMainSettings().edit().putInt("aihintshown",
                    MessagesController.getGlobalMainSettings().getInt("aihintshown", 0) + 1
                ).apply();
            }
        } else {
            if (aiHint != null) {
                aiHint.hide();
                aiHint = null;
            }
        }
    }

    private boolean shownRichButton;
    private boolean dictRichWasHidden; // [DICTATION] the next re-show after dictation uses the quick fade too

    /** [DICTATION] re-evaluates the expand button when dictation starts / ends. */
    /** [DICTATION] speech is being transcribed into the field right now. */
    @Override
    public boolean isDictationListening() {
        return dictation != null && dictation.isListening();
    }

    private void updateRichForDictation() {
        final boolean dictating = dictation != null && dictation.isActive();
        final Editable ed = messageEditText == null ? null : messageEditText.getText();
        showRichButton(messageEditText != null && messageEditText.getLineCount() > 2 && ed != null && !TextUtils.isEmpty(ed.toString().trim()));
        dictRichWasHidden = dictating;
    }
    private void showRichButton(boolean show_) {
        final boolean dictating = dictation != null && dictation.isActive(); // [DICTATION] no expand button during voice-to-text
        final boolean show = !dictating && (richDraftActive || show_) && parentFragment != null && !parentFragment.isSecretChat() && editingMessageObject == null && MessagesController.getInstance(currentAccount).richEditorAvailable();

        if (shownRichButton == show) return;
        shownRichButton = show;
        richButton.setVisibility(View.VISIBLE);
        richButton.animate()
            .alpha(show ? 1.0f : 0.0f)
            .scaleX(show ? 1.0f : (dictating ? 0.85f : 0.6f))
            .scaleY(show ? 1.0f : (dictating ? 0.85f : 0.6f))
            .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
            .setDuration(dictating || dictRichWasHidden ? 150 : 420)
            .withEndAction(() -> {
                if (!show) {
                    richButton.setVisibility(View.GONE);
                }
            })
            .start();
    }

    public void addTextChangedListener(TextWatcher textWatcher) {
        if (messageEditText != null) {
            messageEditText.addTextChangedListener(textWatcher);
        } else {
            if (messageEditTextWatchers == null) {
                messageEditTextWatchers = new ArrayList<>();
            }
            messageEditTextWatchers.add(textWatcher);
        }
    }

    public boolean isSendButtonVisible() {
        return sendButton.getVisibility() == VISIBLE;
    }

    private void setRecordVideoButtonVisible(boolean visible, boolean animated) {
        if (audioVideoSendButton == null) {
            return;
        }
        isInVideoMode = visible;

        if (animated) {
            SharedPreferences preferences = MessagesController.getGlobalMainSettings();
            boolean isChannel = false;
            if (DialogObject.isChatDialog(dialog_id)) {
                TLRPC.Chat chat = accountInstance.getMessagesController().getChat(-dialog_id);
                isChannel = ChatObject.isChannel(chat) && !chat.megagroup;
            }
            preferences.edit().putBoolean(isChannel ? "currentModeVideoChannel" : "currentModeVideo", visible).apply();
        }
        audioVideoSendButton.setState(isInVideoMode() ? ChatActivityEnterViewAnimatedIconView.State.VIDEO : ChatActivityEnterViewAnimatedIconView.State.VOICE, animated);
        audioVideoSendButton.setContentDescription(getString(isInVideoMode() ? R.string.AccDescrVideoMessage : R.string.AccDescrVoiceMessage));
        audioVideoButtonContainer.setContentDescription(dictHoldMode ? "Hold to dictate" : getString(isInVideoMode() ? R.string.AccDescrVideoMessage : R.string.AccDescrVoiceMessage)); // [DICT-HOLD]
        audioVideoSendButton.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED);
    }

    public boolean isRecordingAudioVideo() {
        return recordingAudioVideo || (runningAnimationAudio != null && runningAnimationAudio.isRunning()) && !recordIsCanceled;
    }

    public boolean isRecordLocked() {
        return recordingAudioVideo && recordCircle.isSendButtonVisible();
    }

    public boolean isVoiceOnce() {
        return voiceOnce;
    }

    public long getRecordTimerStartTime() {
        return recordTimerView != null && recordTimerView.isRunning ? recordTimerView.startTime : 0;
    }

    /** Shows a voice recording that kept running while the input view was recreated, in the locked state. */
    public void restoreVoiceRecording(boolean once, long timerStartTime) {
        final MediaController mediaController = MediaController.getInstance();
        if (destroyed || recordingAudioVideo || !mediaController.isRecordingAudio() || mediaController.isRecordingPaused() || mediaController.getRecordingGuid() != recordingGuid) {
            return;
        }
        isInVideoMode = false;
        if (audioVideoSendButton != null) {
            audioVideoSendButton.setState(ChatActivityEnterViewAnimatedIconView.State.VOICE, false);
        }
        // the new view didn't run recordAudioVideoRunnable: without this the record button ignores the send tap
        calledRecordRunnable = true;
        recordingAudioVideo = true;
        if (delegate != null) {
            delegate.needStartRecordAudio(1);
        }
        updateRecordInterface(RECORD_STATE_ENTER, true);
        if (once) {
            voiceOnce = true;
            if (controlsView != null) {
                controlsView.periodDrawable.setValue(1, true, false);
            }
            MediaDataController.getInstance(currentAccount).toggleDraftVoiceOnce(dialog_id, parentFragment != null && parentFragment.isTopic ? parentFragment.getTopicId() : 0, true);
        }
        millisecondsRecorded = timerStartTime > 0 ? System.currentTimeMillis() - timerStartTime : mediaController.recordTimeCount;
        if (recordTimerView != null) {
            recordTimerView.start(millisecondsRecorded);
        }
        sendButtonVisible = true;
        startLockTransition();
    }

    // [DICTATION] ------------------------------------------------------------------------------------------------
    private boolean dictationTargetAvailable() {
        return org.telegram.ui.Dictation.Dictation.isEnabled() && parentFragment != null && messageEditText != null
            && !(hasRecordVideo && isInVideoMode()) && sendVoiceEnabled;
    }

    /** [VOICE-FIELD] user 11-13: with the field look on, the text already appears while recording — no 45° "→A" slide to
     *  dictation (neither its hint nor the gesture); the lock's ^ stays */
    private boolean dictationSlideAvailable() {
        return dictationTargetAvailable() && !dictHoldMode && !(org.telegram.ui.VoiceLive.VoiceLive.isAvailable() && org.telegram.ui.VoiceLive.VoiceLive.isFieldMode());
    }

    /** Tracks the finger vector from the press point; true while it aims up-left (≈25–65°) at the "→A" target. */
    private boolean updateDictationAim(float x, float y) {
        if (!dictationSlideAvailable()) {
            dictAiming = dictHover = false;
            return false;
        }
        final float ddx = dictDownX - x, ddy = dictDownY - y; // + = left / up
        final float dist = (float) Math.hypot(ddx, ddy);
        final double ang = Math.toDegrees(Math.atan2(ddy, ddx));
        final boolean wasAiming = dictAiming;
        if (ddx > 0 && ddy > 0 && dist > dp(16) && ang >= 25 && ang <= 65) {
            dictAiming = true;
        } else if (wasAiming && ddx > 0 && ddy > 0 && dist > dp(10) && ang >= 15 && ang <= 75) {
            dictAiming = true; // hysteresis: don't drop out on a slightly wobbly diagonal
        } else {
            dictAiming = false;
        }
        // progress = the finger's travel ALONG the diagonal, 1:1 (sliding back reverses it); commits at the threshold
        // without waiting for the finger to lift — like the lock
        final float threshold = dp(64);
        final float along = (ddx + ddy) * (float) Math.sqrt(0.5);
        dictAim = dictAiming ? Utilities.clamp(along / threshold, 1f, 0f) : 0f;
        if (controlsView != null) controlsView.invalidate();
        if (dictAiming && along >= threshold && recordingAudioVideo) {
            commitDictationGesture();
        }
        return dictAiming;
    }

    /** The 45° gesture reached the threshold: dictation starts NOW; the rest of this touch (moves, the lift) is ignored. */
    private void commitDictationGesture() {
        dictGestureCommitted = true;
        if (controlsView != null) controlsView.dictCommitFlash();
        try {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Exception ignore) {}
        startDictationFromRecording(false);
    }

    private void startDictationFromRecording() {
        startDictationFromRecording(true);
    }

    private void startDictationFromRecording(boolean haptic) {
        if (!dictationSlideAvailable()) return; // no speech recognition service on this device / [VOICE-FIELD] the field look
        dictAiming = dictHover = false;
        dictAim = 0;
        float[] dot = null, circle = null;
        if (recordCircle != null && recordCircle.isShown() && recordCircle.drawingCircleRadius > dp(4)) {
            // the live record circle → the dictation stop button shrinks out of it (one continuous morph)
            final int[] a = new int[2];
            recordCircle.getLocationInWindow(a);
            circle = new float[]{a[0] + recordCircle.drawingCx, a[1] + recordCircle.drawingCy, recordCircle.drawingCircleRadius};
        }
        if (recordDot != null && recordDot.getWidth() > 0 && recordDot.isShown() && recordDot.getScaleX() > 0.5f) {
            // where the red dot is right now (sizeNotifierLayout coords) → the ✕ grows out of it
            final int[] a = new int[2], b = new int[2];
            recordDot.getLocationInWindow(a);
            sizeNotifierLayout.getLocationInWindow(b);
            dot = new float[]{a[0] - b[0] + recordDot.getWidth() / 2f, a[1] - b[1] + recordDot.getHeight() / 2f};
        }
        if (recordingAudioVideo || recordCircle != null && recordCircle.isSendButtonVisible()) {
            millisecondsRecorded = 0;
            dictCancelling = true;
            dictExit = true;
            try {
                cancelRecordingAudioVideo();
            } finally {
                dictCancelling = false;
            }
        }
        ensureDictation().setMorphFrom(dot, getThemedColor(Theme.key_chat_recordedVoiceDot));
        ensureDictation().setMorphCircle(circle, getThemedColor(Theme.key_chat_messagePanelVoiceBackground));
        if (haptic) {
            try {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            } catch (Exception ignore) {}
        }
        ensureDictation().start();
    }

    // ---------------------------------------------------------------- [AI-ALWAYS] "Always use in this chat"
    // The AI Editor's per-chat setting: sparkles on the send button while on; on send the text is rewritten by the
    // sheet's own request (wave inside the send circle while it runs), rebuilt in place by the dictation Enhance rebuild
    // (DictationRebuild, height on the same clock), then sent normally. Failure: wave stops, text stays, toast, no send.
    private AiAlways.SendFx aiFx;
    private org.telegram.ui.Dictation.DictationRebuild aiRebuild;
    private int aiReqId = -1;
    private boolean aiBusy, aiBypass;
    private Runnable aiSendRunnable;
    private long aiSentUptime;

    /** [AI-ALWAYS] the send that is starting now carries an Always-rewritten text (TextMessageEnterTransition: no doubled text). */
    public boolean isAiSendRecent() {
        return aiSentUptime != 0 && SystemClock.uptimeMillis() - aiSentUptime < 1500;
    }

    private long aiDialogId() {
        return parentFragment != null ? parentFragment.getDialogId() : dialog_id;
    }

    // [VOICE-SEND-SPARKLE] the AI sparkles belong to a text that goes through the AI rewrite (Always / the dictation
    // styles): never while a plain voice / video note is recorded, previewed or being sent — the button morphs back
    // after the send, so they also stay away for a short grace after
    private long aiPlainMediaUptime;
    private static final long AI_PLAIN_MEDIA_GRACE = 1200;

    boolean isPlainMediaSend() {
        final boolean dictating = voiceTextMode || voiceTextPanel != null || (dictation != null && dictation.isActive());
        if (audioToSend != null || videoToSendMessageObject != null || (isRecordingAudioVideo() && !dictating)) {
            aiPlainMediaUptime = SystemClock.uptimeMillis();
            return true;
        }
        return aiPlainMediaUptime != 0 && SystemClock.uptimeMillis() - aiPlainMediaUptime < AI_PLAIN_MEDIA_GRACE;
    }

    public void updateAiAlways() {
        if (!(sendButton instanceof SendButton)) return;
        final boolean on = AiAlways.get(currentAccount, aiDialogId()) != null;
        if (aiFx == null) {
            if (!on) return;
            aiFx = new AiAlways.SendFx(sendButton);
            ((SendButton) sendButton).aiFx = aiFx;
            ((SendButton) sendButton).aiOwner = this; // [VOICE-SEND-SPARKLE]
        }
        aiFx.setSparkles(on);
        if (on) ensureAiRebuild();
    }

    // [AI-ALWAYS] Night only: the Voice→Text field glow + magic particles (same DictationGlow, not a copy), ~45 % strength,
    // its band = the rewrite front, enveloped by the rewrite clock (eases in at the start, out to 0 at the end)
    private org.telegram.ui.Dictation.DictationGlow aiGlow;
    private final RectF aiGlowRect = new RectF();
    private static final float AI_GLOW_STRENGTH = .45f;

    private void ensureAiGlow() {
        final org.telegram.ui.Components.chat.ChatInputViewsContainer c = findInputViewsContainer();
        if (c == null) return;
        if (aiGlow == null) aiGlow = new org.telegram.ui.Dictation.DictationGlow();
        if (c.aiGlowDrawer == null) {
            c.aiGlowDrawer = (canvas, island) -> {
                final org.telegram.ui.Dictation.DictationRebuild r = aiRebuild;
                if (r == null || !r.isActive() || aiGlow == null) return;
                final boolean dark = org.telegram.ui.Dictation.DictationGlow.isDark(getThemedColor(Theme.key_windowBackgroundWhite));
                if (!dark) return; // Day: off
                final float s = r.sweep();
                if (s < 0f) return;
                final float env = Math.min(1f, s / .15f) * Math.min(1f, (1f - s) / .3f);
                aiGlow.setDark(true);
                if (env > .001f) {
                    aiGlowRect.set(island);
                    aiGlow.draw(canvas, aiGlowRect, Math.min(dp(org.telegram.ui.Components.chat.ChatInputViewsContainer.INPUT_BUBBLE_RADIUS), aiGlowRect.height() / 2f),
                        AI_GLOW_STRENGTH * env, s, .35f);
                }
                c.postInvalidateOnAnimation();
            };
        }
    }

    /** Created (and its cold paths warmed) as soon as the setting is on, not on the first send. */
    private void ensureAiRebuild() {
        if (aiRebuild != null || messageEditText == null) return;
        aiRebuild = new org.telegram.ui.Dictation.DictationRebuild(messageEditText);
        aiRebuild.setCrossfade(true);
        ensureAiGlow();
        final int w = Math.max(messageEditText.getWidth(), AndroidUtilities.displaySize.x);
        aiRebuild.prewarm(w, AndroidUtilities.dp(160));
    }

    private boolean aiAlwaysIntercept() {
        if (aiBypass) return false;
        if (aiBusy) return true; // a rewrite is running: taps are no-ops
        if (messageEditText == null || editingMessageObject != null || richDraftActive || isInScheduleMode()) return false;
        if (parentFragment != null && parentFragment.isSecretChat()) return false;
        final AiAlways.Setting setting = AiAlways.get(currentAccount, aiDialogId());
        if (setting == null) return false;
        final Editable ed = messageEditText.getText();
        final String original = ed == null ? "" : ed.toString();
        if (TextUtils.isEmpty(original.trim()) || original.trim().startsWith("/")) return false; // nothing to rewrite / bot command
        updateAiAlways();
        aiBusy = true;
        if (aiFx != null) {
            aiFx.setHold(true);
            aiFx.setBusy(true);
        }
        final CharSequence src = new SpannableStringBuilder(ed);
        aiReqId = AiAlways.request(currentAccount, src, setting, (result, err) -> {
            aiReqId = -1;
            if (!aiBusy) return; // cancelled
            final Editable now = messageEditText != null ? messageEditText.getText() : null;
            if (now == null || !original.equals(now.toString())) {
                aiAlwaysCancel(false); // the user changed the text meanwhile: never overwrite it, never send
                return;
            }
            if (result == null) {
                aiAlwaysCancel(true);
                return;
            }
            final long dur = aiRebuildTo(result);
            // like the demo the wave keeps running through the reflow and eases out as the text settles (no pop)
            AndroidUtilities.runOnUIThread(() -> {
                if (aiBusy && aiFx != null) aiFx.setBusy(false);
            }, Math.max(0, dur - 260));
            aiSendRunnable = new Runnable() { @Override public void run() {
                // the sweep's clock starts on its first drawn frame: never send before it has ended
                final long left = aiRebuild != null && aiRebuild.isActive() ? aiRebuild.doneUptime() - SystemClock.uptimeMillis() : 0;
                if (left > 0) {
                    AndroidUtilities.runOnUIThread(this, left + 16);
                    return;
                }
                aiSendRunnable = null;
                aiBusy = false;
                aiBypass = true;
                aiSentUptime = SystemClock.uptimeMillis();
                if (aiRebuild != null) aiRebuild.cancel(); // nothing of the rebuild (old bitmap, dust) may reach the send snapshot
                try {
                    sendMessage();
                } finally {
                    aiBypass = false;
                    // the send button fades out now: keep the sparkles away until it is gone (no 1-frame flash)
                    AndroidUtilities.runOnUIThread(ChatActivityEnterView.this::aiEndFlow, 450);
                }
            }};
            AndroidUtilities.runOnUIThread(aiSendRunnable, dur + 140);
        });
        return true;
    }

    private void aiAlwaysCancel(boolean error) {
        if (aiReqId >= 0) {
            ConnectionsManager.getInstance(currentAccount).cancelRequest(aiReqId, true);
            aiReqId = -1;
        }
        if (aiSendRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(aiSendRunnable);
            aiSendRunnable = null;
        }
        aiBusy = false;
        if (aiFx != null) aiFx.setBusy(false);
        aiEndFlow();
        if (error && parentFragment != null) {
            BulletinFactory.of(parentFragment).createSimpleBulletin(R.raw.error, "Couldn't rewrite the message. It wasn't sent.").show();
        }
    }

    private void aiEndFlow() {
        if (aiFx != null) aiFx.setHold(false);
        if (aiTopFade) {
            aiTopFade = false;
            dictTopFade = false;
            if (messageEditText != null) messageEditText.invalidate();
        }
    }

    private boolean aiTopFade;

    /** Old text → new text with the dictation rebuild (same sweep, dust, tint and height clock); returns its duration. */
    private long aiRebuildTo(CharSequence text) {
        final EditTextCaption et = messageEditText;
        final Editable e = et.getText();
        ensureAiRebuild();
        final android.text.Layout ol = et.getLayout();
        boolean ok = false;
        long dur = 0;
        if (ol != null && ol.getWidth() > 0) {
            final boolean dark = ColorUtils.calculateLuminance(getThemedColor(Theme.key_windowBackgroundWhite)) < .5f;
            final float w = ol.getWidth();
            final android.text.StaticLayout nl = android.text.StaticLayout.Builder.obtain(text, 0, text.length(), et.getPaint(), ol.getWidth()).build();
            // one front over exactly the text (d = x + 0.9·y), old visible rows + the rows the taller result adds:
            // no dead time before / after, the crossfade band starts and ends just outside the glyphs
            final int scroll = et.getScrollY();
            final int visH = Math.max(1, et.getHeight() - et.getTotalPaddingTop() - et.getTotalPaddingBottom());
            final float bottom = Math.max(scroll + visH, Math.min(nl.getHeight(), scroll + 2 * visH));
            final float half = aiRebuild.getCrossHalf();
            ok = aiRebuild.begin(0.9f * scroll - half - dp(4), w + 0.9f * bottom + half + dp(4), dark, getThemedColor(Theme.key_chat_messagePanelSend) | 0xFF000000); // [AI-ALWAYS] new text in the composer accent
            if (ok) {
                dur = org.telegram.ui.Dictation.DictationRebuild.crossDurationFor(ol.getLineCount(), nl.getLineCount());
                dictWinEnd = SystemClock.uptimeMillis() + dur; // the composer height follows the rebuild's clock / curve
                dictWinCurve = org.telegram.ui.Dictation.DictationRebuild.CURVE;
            }
        }
        android.view.inputmethod.BaseInputConnection.removeComposingSpans(e);
        e.replace(0, e.length(), text);
        et.setSelection(e.length());
        final android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.restartInput(et);
        if (ok) {
            // a result taller than the field scrolls: the first visible line dissolves (dictation's top fade), never sliced
            if (!dictTopFade) {
                aiTopFade = true;
                dictTopFade = true;
            }
            aiRebuild.afterReplace(dur);
            ensureAiGlow();
            final org.telegram.ui.Components.chat.ChatInputViewsContainer gc = findInputViewsContainer();
            if (gc != null) gc.invalidate();
            dictWinEnd = aiRebuild.endUptime();
            // the sweep's clock is re-anchored on its first drawn frame: keep the height on that same clock
            aiRebuild.setOnStart(() -> {
                if (dictWinCurve == org.telegram.ui.Dictation.DictationRebuild.CURVE) dictWinEnd = aiRebuild.endUptime();
            });
            et.invalidate();
            AndroidUtilities.runOnUIThread(() -> {
                dictWinEnd = 0;
                dictWinCurve = null;
            }, dur + 120);
        }
        return dur;
    }

    // [VOICE-LIVE] ------------------------------------------------------------------------------------------------
    // Settings › Experimental › Header Settings › "Voice: live transcript" (default off). Off and never used: every hook
    // below is one preference read and returns — nothing is created, nothing changes.

    /** Any recording state change: anything but ENTER ends the live transcript now (send, cancel, pause…); ENTER
     *  (recording started / resumed) lets it buffer and, once locked, go live. */
    private void voiceLiveOnRecordState(int recordState) {
        if (dictHoldMode) return; // [DICT-VOICE] the dictation is the transcript here
        if (voiceLive == null && !org.telegram.ui.VoiceLive.VoiceLive.isEnabled()) return;
        if (voiceLive != null && voiceLive.isFieldActive()) { // [VOICE-FIELD] pause → preview keeps the field; resume continues it
            if (recordState == RECORD_STATE_SENDING || recordState == RECORD_STATE_CANCEL || recordState == RECORD_STATE_CANCEL_BY_TIME
                || recordState == RECORD_STATE_CANCEL_BY_GESTURE) {
                voiceLive.dispose("field: record state " + recordState);
            } else {
                AndroidUtilities.runOnUIThread(this::voiceLiveSync);
            }
            return;
        }
        if (voiceLive != null && voiceLive.isReview()) { // [VOICE-LIVE-REVIEW] the paused draft: only its end closes the layer
            if (recordState == RECORD_STATE_SENDING || recordState == RECORD_STATE_CANCEL || recordState == RECORD_STATE_CANCEL_BY_TIME
                || recordState == RECORD_STATE_CANCEL_BY_GESTURE || recordState == RECORD_STATE_ENTER) {
                voiceLive.dispose("review: record state " + recordState);
            }
            return;
        }
        if (recordState != RECORD_STATE_ENTER) {
            if (voiceLive != null) voiceLive.dispose("record state " + recordState);
            return;
        }
        AndroidUtilities.runOnUIThread(this::voiceLiveSync); // after recordingAudioVideo / the lock state settle
    }

    private void voiceLiveSync() {
        if (voiceLive == null && !org.telegram.ui.VoiceLive.VoiceLive.isAvailable()) return;
        if (destroyed || dictHoldMode) return;
        ensureVoiceLive().sync();
    }

    private boolean voiceLiveRecording() {
        return recordingAudioVideo && !destroyed && !isPaused && !(hasRecordVideo && isInVideoMode()) && sendVoiceEnabled && !dictHoldMode
            && parentFragment != null && messageEditText != null
            && !MediaController.getInstance().isRecordingPaused()
            && (dictation == null || !dictation.isActive()) && !voiceTextMode;
    }

    /** Edit / Send from the overlay: the voice is cancelled (no trash animation, as when dictation takes over), then the
     *  text goes into the field after whatever is there, or is sent through the send button's path. */
    private long voiceLiveApply(String text, boolean send, long delayMs) {
        return voiceLiveApply(text, send, delayMs, true);
    }

    private long voiceLiveApply(String text, boolean send, long delayMs, boolean keyboard) {
        return voiceLiveApply(text, send ? this::sendMessage : null, delayMs, keyboard);
    }

    /** [VOICE-FIELD-SEND-PREVIEW] long press on the voice field's send button: the text as a message in the send preview,
     *  as a typed one — effects, Schedule, Send without sound; sent from there through the composer */
    private long voiceLiveEffectId;
    private Drawable voiceLiveEffectEmoji;

    private void voiceLiveSendPreview(String text, Runnable handOff, org.telegram.ui.VoiceLive.VoiceFieldOverlay field) {
        if (sendButton == null || sendButton.getWidth() <= 0) return;
        if (messageSendPreview != null) messageSendPreview.dismiss(false);
        AndroidUtilities.cancelRunOnUIThread(dismissSendPreview);
        messageSendPreview = new MessageSendPreview(getContext(), resourcesProvider) {
            @Override
            protected void onEffectChange(long effectId) {
                ChatActivityEnterView.this.setEffectId(effectId);
                if (field != null) field.invalidate();
            }
        };
        messageSendPreview.setOnDismissListener(di -> messageSendPreview = null);
        // the field's text flies into the message, the preview's send button opens from the field's own
        final org.telegram.ui.VoiceLive.VoiceFieldOverlay.MessageSendPreviewSource src = field != null ? field.createSendPreviewSource() : null;
        final boolean[] sent = new boolean[1];
        if (src != null) {
            // once sent the source text is gone (as the composer's emptied field): the message flies into the chat from
            // where the field's text was, nothing is drawn back there
            messageSendPreview.setTextSource(new MessageSendPreview.TextSource() {
                private final float[] origin = new float[4];
                private boolean have;
                @Override public void getTextOrigin(float[] out) {
                    if (!sent[0] || !have) {
                        src.getTextOrigin(origin);
                        have = true;
                    }
                    System.arraycopy(origin, 0, out, 0, 4);
                }
                @Override public float getTextSize() { return src.getTextSize(); }
                @Override public void setTextHidden(boolean hidden) { if (!sent[0]) src.setTextHidden(hidden); }
                @Override public void drawText(Canvas canvas) { if (!sent[0]) src.drawText(canvas); }
            });
            messageSendPreview.setSendAnchor(src);
        }

        final TLRPC.TL_message message = new TLRPC.TL_message();
        message.out = true;
        message.peer_id = MessagesController.getInstance(currentAccount).getPeer(dialog_id);
        message.from_id = MessagesController.getInstance(currentAccount).getPeer(UserConfig.getInstance(currentAccount).getClientUserId());
        final CharSequence[] t = new CharSequence[]{ new SpannableStringBuilder(text) };
        MessageObject.addLinks(true, t[0]);
        message.entities.addAll(MediaDataController.getInstance(currentAccount).getEntities(t, true));
        message.message = t[0].toString();
        if (replyingMessageObject != null && !replyingMessageObject.isTopicMainMessage) {
            final TLRPC.TL_messageReplyHeader reply_to = new TLRPC.TL_messageReplyHeader();
            if (replyingTopMessage != null) {
                reply_to.flags |= 2;
                reply_to.reply_to_top_id = replyingTopMessage.getId();
            }
            reply_to.flags |= 16;
            reply_to.reply_to_msg_id = replyingMessageObject.getId();
            message.reply_to = reply_to;
        }
        final MessageObject messageObject = new MessageObject(currentAccount, message, false, false);
        if (replyingMessageObject != null && !replyingMessageObject.isTopicMainMessage) {
            messageObject.replyMessageObject = replyingMessageObject;
        }
        messageObject.sendPreview = true;
        messageObject.isOutOwnerCached = true;
        messageObject.type = MessageObject.TYPE_TEXT;
        messageObject.generateLayout(null);
        messageObject.notime = true;
        final ArrayList<MessageObject> messages = new ArrayList<>();
        messages.add(messageObject);
        messageSendPreview.setMessageObjects(messages);

        // sends the text through the composer once the voice is gone; the preview leaves as the message appears
        // one send only: unlike the composer's (a second sendMessage finds the field empty), each run would put the
        // text in again — a second tap while the preview leaves sent the message twice
        final Utilities.Callback3<Boolean, Integer, Integer> send = (notify, date, repeat) -> {
            if (sent[0]) return;
            sent[0] = true;
            sentFromPreview = System.currentTimeMillis();
            handOff.run();
            final long at = voiceLiveApply(text, () -> sendMessageInternal(notify, date, repeat, 0, true), 0, true);
            dismissSendPreviewSent = date == 0;
            AndroidUtilities.cancelRunOnUIThread(dismissSendPreview);
            AndroidUtilities.runOnUIThread(dismissSendPreview, at + 500);
        };
        messageSendPreview.setSendButton(sendButton, true, v -> send.run(true, 0, 0));
        if (dialog_id >= 0) {
            messageSendPreview.allowEffectSelector(parentFragment);
            messageSendPreview.setEffectId(effectId);
        }

        final ItemOptions options = ItemOptions.makeOptions(this, resourcesProvider, sendButton);
        final boolean self = parentFragment != null && UserObject.isUserSelf(parentFragment.getCurrentUser());
        if (parentFragment != null && parentFragment.canScheduleMessage()) {
            options.add(R.drawable.msg_calendar2, getString(self ? R.string.SetReminder : R.string.ScheduleMessage), () -> {
                AlertsCreator.createScheduleDatePickerDialog(parentActivity, parentFragment.getDialogId(), new AlertsCreator.ScheduleDatePickerDelegate() {
                    @Override
                    public void didSelectDate(boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
                        send.run(notify, scheduleDate, scheduleRepeatPeriod);
                    }
                }, resourcesProvider);
            });
        }
        if (!(self || slowModeTimer > 0 && !isInScheduleMode())) {
            options.add(R.drawable.input_notify_off, getString(R.string.SendWithoutSound), () -> send.run(false, 0, 0));
        }
        options.setupSelectors();
        messageSendPreview.setItemOptions(options);
        messageSendPreview.show();
    }

    /** @return when the text lands in the field (ms from now); {@code sender} non-null: sent from there */
    private long voiceLiveApply(String text, Runnable sender, long delayMs, boolean keyboard) {
        // [VOICE-LIVE-REVIEW] user 11-13: from a paused / previewed voice (after a style) Edit kept the voice and put no
        // text in — the preview is deleted first (as the bin does), the field comes back, then the text goes in
        if (!recordingAudioVideo && audioToSend != null) {
            resetRecordedState();
            delayMs = Math.max(delayMs, 420);
        }
        if (recordingAudioVideo || recordCircle != null && recordCircle.isSendButtonVisible()) {
            millisecondsRecorded = 0;
            dictCancelling = true;
            try {
                cancelRecordingAudioVideo();
            } finally {
                dictCancelling = false;
            }
        }
        AndroidUtilities.runOnUIThread(() -> {
            if (destroyed || messageEditText == null) return;
            final Editable e = messageEditText.getText();
            if (e == null) return;
            final int len = e.length();
            final String insert = (len > 0 && !Character.isWhitespace(e.charAt(len - 1)) ? " " : "") + text;
            voiceLiveClipHidden = true;
            e.insert(len, insert);
            messageEditText.setSelection(e.length());
            if (sender != null) {
                sender.run();
            } else {
                if (keyboard) openKeyboard(); // [VOICE-FIELD] Enhance: no keyboard, as in the demo
                // user 11-13: the paperclip came back with the cancelled voice's exit although the field now has text —
                // once that exit is over, the composer's normal "has text" state takes over (no clip)
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed) return;
                    checkSendButton(true);
                }, 420);
            }
        }, delayMs); // [VOICE-LIVE-FLY] lands as the flying transcript reaches the field
        return delayMs;
    }

    /** [VOICE-LIVE] a transcript put into the field: no paperclip (in the field or floating beside it) until it's emptied */
    private boolean voiceLiveClipActive() {
        if (voiceLiveClipHidden && (messageEditText == null || messageEditText.length() == 0)) voiceLiveClipHidden = false;
        return voiceLiveClipHidden;
    }

    /** [VOICE-PREVIEW-CLIP] the paperclip stays hidden while a voice is being recorded / previewed (the "preview ready"
     *  send-button pass showed it under the send button for a few frames on pause) and over an inserted transcript; it
     *  returns animated with the delete / send, as before */
    private boolean attachHiddenBySend(boolean captionNearAttach) {
        return captionNearAttach || audioToSend != null || isRecordingAudioVideo() || voiceLiveClipActive();
    }

    private org.telegram.ui.VoiceLive.VoiceLiveController ensureVoiceLive() {
        if (voiceLive == null) {
            voiceLive = new org.telegram.ui.VoiceLive.VoiceLiveController(getContext(), new org.telegram.ui.VoiceLive.VoiceLiveController.Host() {
                @Override public ViewGroup getRoot() { return sizeNotifierLayout; }
                @Override public View getComposerChild() {
                    View v = ChatActivityEnterView.this;
                    while (v != null && v.getParent() != sizeNotifierLayout) {
                        v = v.getParent() instanceof View ? (View) v.getParent() : null;
                    }
                    return v;
                }
                @Override public float getInputTopInRoot() {
                    final int[] a = new int[2], b = new int[2];
                    ChatActivityEnterView.this.getLocationInWindow(a);
                    sizeNotifierLayout.getLocationInWindow(b);
                    return a[1] - b[1]; // the composer's top (a reply panel included)
                }
                @Override public boolean isRecordingVoice() { return voiceLiveRecording(); }
                @Override public boolean isRecordLocked() { return ChatActivityEnterView.this.isRecordLocked(); }
                @Override public int getAccentColor() {
                    return getThemedColor(Theme.key_chat_messagePanelSend) | 0xFF000000;
                }
                @Override public int getCurrentAccount() { return currentAccount; }
                @Override public long getDialogId() { return dialog_id; }
                @Override public Theme.ResourcesProvider getResourcesProvider() { return resourcesProvider; }
                @Override public void applyEdit(String text, long delayMs) { voiceLiveApply(text, false, delayMs); }
                @Override public void applySend(String text, long delayMs) { voiceLiveApply(text, true, delayMs); }
                @Override public void showSendPreview(String text, Runnable handOff, org.telegram.ui.VoiceLive.VoiceFieldOverlay field) { voiceLiveSendPreview(text, handOff, field); }
                @Override public Drawable getEffectEmoji() {
                    if (effectId == 0) return null;
                    if (voiceLiveEffectId != effectId) {
                        voiceLiveEffectId = effectId;
                        final TLRPC.TL_availableEffect fx = MessagesController.getInstance(currentAccount).getEffect(effectId);
                        voiceLiveEffectEmoji = fx != null ? Emoji.getEmojiDrawable(fx.emoticon) : null;
                    }
                    return voiceLiveEffectEmoji;
                }
                @Override public boolean getFieldTextRect(android.graphics.RectF out) { // [VOICE-LIVE-FLY]
                    if (messageEditText == null || messageEditText.getWidth() <= 0) return false;
                    final int[] a = new int[2], b = new int[2];
                    messageEditText.getLocationInWindow(a);
                    sizeNotifierLayout.getLocationInWindow(b);
                    final float x = a[0] - b[0], y = a[1] - b[1];
                    out.set(x + messageEditText.getPaddingLeft(), y + messageEditText.getPaddingTop(),
                        x + messageEditText.getWidth() - messageEditText.getPaddingRight(), y + messageEditText.getHeight() - messageEditText.getPaddingBottom());
                    return true;
                }
                @Override public float getFieldTextSize() { return messageEditText != null ? messageEditText.getTextSize() : AndroidUtilities.dp(18); }
                @Override public void showAiStylesMenu(org.telegram.ui.VoiceLive.VoiceLiveOverlay ov, org.telegram.messenger.Utilities.Callback<Object> onPick) { // [VOICE-LIVE-AI]
                    if (!(parentFragment instanceof ChatActivity)) return;
                    // the pill's content as a view laid exactly over the pill (invisible itself: the menu draws it)
                    final android.graphics.RectF r = new android.graphics.RectF();
                    ov.getEditPillRect(r);
                    final View content = ov.createEditPillContent();
                    final FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) r.width(), (int) r.height());
                    lp.gravity = Gravity.TOP | Gravity.LEFT;
                    lp.leftMargin = (int) (r.left + ov.getLeft());
                    lp.topMargin = (int) (r.top + ov.getTop());
                    content.setAlpha(0f);
                    sizeNotifierLayout.addView(content, lp);
                    final org.telegram.ui.Components.PillMenu.PillGlass pill = new org.telegram.ui.Components.PillMenu.PillGlass() {
                        @Override public View getGlassOwner() { return ov; }
                        @Override public void getGlassRect(android.graphics.RectF out) { ov.getEditPillRect(out); }
                        @Override public void setGlassHidden(boolean hidden) { ov.setEditPillHidden(hidden); }
                    };
                    content.post(() -> {
                        final org.telegram.ui.Components.PillMenu menu = ((ChatActivity) parentFragment).createPillMenu(content, pill);
                        if (menu == null) {
                            AndroidUtilities.removeFromParent(content);
                            return;
                        }
                        final int textColor = getThemedColor(Theme.key_actionBarDefaultSubmenuItem);
                        for (org.telegram.ui.Dictation.DictationAi.Style st : ensureDictation().styleList()) {
                            menu.addRow(org.telegram.ui.Dictation.DictationController.makeStyleRow(getContext(), st, textColor, currentAccount), 48, () -> onPick.run(st)); // user 11-13: roomier rows
                        }
                        menu.setOnClosed(() -> {
                            AndroidUtilities.removeFromParent(content);
                            voiceLiveMenuOpen = false;
                            if (recordCircle != null) recordCircle.invalidate();
                        });
                        voiceLiveMenuOpen = true;
                        if (recordCircle != null) recordCircle.invalidate();
                        menu.setOnProgress(ov::setEditMenuProgress);
                        final int[] cl = new int[2];
                        ChatActivityEnterView.this.getLocationInWindow(cl);
                        menu.setBottomLimit(cl[1]); // never over the composer / the recording bar
                        menu.setMaxHeight(316); // [VOICE-LIVE] as voice-to-text's menus: they scroll past ~7 rows
                        menu.show();
                    });
                }
                @Override public void showLanguageMenu(org.telegram.ui.VoiceLive.VoiceLiveOverlay ov, java.util.List<CharSequence> names, int checked, org.telegram.messenger.Utilities.Callback<Integer> onPick) { // [VOICE-LIVE-LANG]
                    if (!(parentFragment instanceof ChatActivity)) return;
                    final android.graphics.RectF r = new android.graphics.RectF();
                    ov.getLanguagePillRect(r);
                    if (r.isEmpty()) return;
                    final View content = ov.createLanguagePillContent();
                    final FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) r.width(), (int) r.height());
                    lp.gravity = Gravity.TOP | Gravity.LEFT;
                    lp.leftMargin = (int) (r.left + ov.getLeft());
                    lp.topMargin = (int) (r.top + ov.getTop());
                    content.setAlpha(0f);
                    sizeNotifierLayout.addView(content, lp);
                    final org.telegram.ui.Components.PillMenu.PillGlass pill = new org.telegram.ui.Components.PillMenu.PillGlass() {
                        @Override public View getGlassOwner() { return ov; }
                        @Override public void getGlassRect(android.graphics.RectF out) { ov.getLanguagePillRect(out); }
                        @Override public void setGlassHidden(boolean hidden) { ov.setLanguagePillHidden(hidden); }
                    };
                    content.post(() -> {
                        final org.telegram.ui.Components.PillMenu menu = ((ChatActivity) parentFragment).createPillMenu(content, pill);
                        if (menu == null) {
                            AndroidUtilities.removeFromParent(content);
                            return;
                        }
                        final int textColor = getThemedColor(Theme.key_actionBarDefaultSubmenuItem);
                        for (int i = 0; i < names.size(); i++) {
                            final int index = i;
                            menu.addRow(org.telegram.ui.Dictation.DictationController.makeCheckRow(getContext(), names.get(i), textColor, i == checked), 44, () -> onPick.run(index));
                        }
                        menu.setOnClosed(() -> AndroidUtilities.removeFromParent(content));
                        final int[] cl = new int[2];
                        ChatActivityEnterView.this.getLocationInWindow(cl);
                        menu.setBottomLimit(cl[1]); // never over the composer / the recording bar
                        menu.setMaxHeight(316); // [VOICE-LIVE] as voice-to-text's menus: they scroll past ~7 rows
                        menu.show();
                    });
                }
                @Override public void showFieldLanguageMenu(org.telegram.ui.VoiceLive.VoiceFieldOverlay f, java.util.List<CharSequence> names, int checked, org.telegram.messenger.Utilities.Callback<Integer> onPick, Runnable onSettings) { // [VOICE-FIELD-LANG]
                    final android.graphics.RectF r = new android.graphics.RectF();
                    f.getLanguagePillRect(r);
                    if (r.isEmpty() || sizeNotifierLayout == null) return;
                    final FrameLayout box = new FrameLayout(getContext());
                    sizeNotifierLayout.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    final View anchor = new View(getContext());
                    box.addView(anchor, new FrameLayout.LayoutParams((int) r.width(), (int) r.height(), Gravity.TOP | Gravity.LEFT));
                    box.post(() -> {
                        final int[] fo = new int[2], bo = new int[2];
                        f.getLocationInWindow(fo);
                        box.getLocationInWindow(bo);
                        final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) anchor.getLayoutParams();
                        lp.leftMargin = Math.round(r.left + fo[0] - bo[0]);
                        lp.topMargin = Math.round(r.top + fo[1] - bo[1]);
                        anchor.setLayoutParams(lp);
                        anchor.post(() -> {
                            final org.telegram.ui.Gifts.GiftMarketMorphMenu menu = new org.telegram.ui.Gifts.GiftMarketMorphMenu(getContext(), anchor, resourcesProvider, c -> {
                                final int[] b2 = new int[2], s2 = new int[2];
                                box.getLocationInWindow(b2);
                                sizeNotifierLayout.getLocationInWindow(s2);
                                c.save();
                                c.translate(s2[0] - b2[0], s2[1] - b2[1]);
                                final Drawable bg = sizeNotifierLayout.getBackgroundImage();
                                if (bg != null) bg.draw(c);
                                final View list = parentFragment != null ? parentFragment.getChatListView() : null;
                                if (list != null && list.getWidth() > 0) {
                                    c.translate(list.getX(), list.getY());
                                    list.draw(c);
                                }
                                c.restore();
                            });
                            menu.setGrowUp(true).setMinWidth(220).setAnchorFill(0);
                            final int textColor = getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
                            // the languages scroll within the room above the pill (11 of them didn't fit: Settings was cut off);
                            // Settings stays pinned below them
                            // the room in the menu's own frame: from its top (8 dp margin) to the pill (8 dp gap), less the
                            // column's padding (6 + 6) and the pinned Settings row
                            final int room = lp.topMargin - dp(8 + 8 + 12 + 44 + 8 + 12);
                            // user 11-14: at most 6.5 languages tall — the half row shows the list scrolls
                            final int listH = Math.min(Math.min(names.size() * dp(44), dp(44 * 6.5f)), Math.max(dp(44) * 3, room));
                            final android.widget.ScrollView sv = new android.widget.ScrollView(getContext());
                            sv.setVerticalScrollBarEnabled(false);
                            sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
                            // the menu itself sits in a scroll view: the languages' drags are this list's, never the menu's
                            // (it moved the whole menu — Settings too — by a few px and the list didn't scroll)
                            sv.setOnTouchListener((v, ev) -> {
                                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                                return false;
                            });
                            final android.widget.LinearLayout col = new android.widget.LinearLayout(getContext());
                            col.setOrientation(android.widget.LinearLayout.VERTICAL);
                            for (int i = 0; i < names.size(); i++) {
                                final int index = i;
                                final View row = org.telegram.ui.Dictation.DictationController.makeCheckRow(getContext(), names.get(i), textColor, i == checked);
                                row.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(textColor, .08f), Theme.RIPPLE_MASK_ALL));
                                row.setOnClickListener(v -> menu.close(() -> onPick.run(index)));
                                col.addView(row, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
                            }
                            sv.addView(col);
                            // user 11-14: the languages scroll; Settings stays put below a solid gap band (as the chat's ⋮ menu)
                            final FrameLayout listBox = new FrameLayout(getContext());
                            listBox.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                            menu.addRow(listBox, Math.round(listH / AndroidUtilities.density), null);
                            listBox.setBackground(null);
                            menu.addGap();
                            if (checked > 0) sv.post(() -> sv.scrollTo(0, Math.max(0, checked * dp(44) - listH / 2)));
                            // user 11-14: Settings pinned at the bottom, a line apart from the languages
                            final org.telegram.ui.ActionBar.ActionBarMenuSubItem settings = new org.telegram.ui.ActionBar.ActionBarMenuSubItem(getContext(), false, false, resourcesProvider);
                            settings.setTextAndIcon(LocaleController.getString(R.string.SpeechToTextSettings), R.drawable.msg_settings);
                            settings.setColors(textColor, textColor); // a white icon, as the text
                            menu.addRow(settings, 44, onSettings);
                            menu.setOnClosed(() -> AndroidUtilities.removeFromParent(box));
                            box.addView(menu, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                            menu.open();
                        });
                    });
                }
                @Override public void openSpeechSettings() {
                    if (parentFragment != null) parentFragment.presentFragment(new org.telegram.ui.Dictation.SpeechSettingsActivity());
                }
                @Override public void pauseRecording() { // [VOICE-LIVE-REVIEW] as the pause pill does
                    if (!recordingAudioVideo || MediaController.getInstance().isRecordingPaused()) return;
                    if (recordCircle != null && recordCircle.isSendButtonVisible()) calledRecordRunnable = true;
                    MediaController.getInstance().toggleRecordingPause(voiceOnce);
                    delegate.needStartRecordAudio(0);
                    if (slideText != null) slideText.setEnabled(false);
                }
                @Override public float getPauseCenterYInRoot() {
                    if (controlsView == null || pauseRect.isEmpty() || controlsView.getVisibility() != View.VISIBLE) return -1;
                    final int[] a = new int[2], b = new int[2];
                    controlsView.getLocationInWindow(a);
                    sizeNotifierLayout.getLocationInWindow(b);
                    return a[1] - b[1] + pauseRect.centerY();
                }
                @Override public boolean hasVoiceDraft() {
                    return recordingAudioVideo || audioToSend != null || MediaController.getInstance().isRecordingAudio();
                }
                @Override public android.graphics.drawable.Drawable styleIcon(Object style) {
                    if (!(style instanceof org.telegram.ui.Dictation.DictationAi.Style)) return null;
                    final org.telegram.ui.Dictation.DictationAi.Style st = (org.telegram.ui.Dictation.DictationAi.Style) style;
                    if (st.emojiId != 0) return AnimatedEmojiDrawable.make(currentAccount, AnimatedEmojiDrawable.CACHE_TYPE_KEYBOARD, st.emojiId);
                    if (st.enhance) {
                        final org.telegram.ui.Components.AiButtonDrawable d = new org.telegram.ui.Components.AiButtonDrawable(getContext());
                        d.setColorFilter(new PorterDuffColorFilter(Theme.isCurrentThemeDark() ? 0xFFFFFFFF : getThemedColor(Theme.key_windowBackgroundWhiteBlackText), PorterDuff.Mode.SRC_IN));
                        return d;
                    }
                    return null;
                }
                @Override public String styleTitle(Object style) {
                    return style instanceof org.telegram.ui.Dictation.DictationAi.Style ? ((org.telegram.ui.Dictation.DictationAi.Style) style).title() : null;
                }
                @Override public void runAiStyle(Object style, String src, org.telegram.messenger.Utilities.Callback<String> done) {
                    if (!(style instanceof org.telegram.ui.Dictation.DictationAi.Style)) { done.run(null); return; }
                    ensureDictation().runStyle((org.telegram.ui.Dictation.DictationAi.Style) style, src, done);
                }
                // ---- [VOICE-FIELD]
                @Override public boolean isVoicePaused() {
                    return MediaController.getInstance().isRecordingPaused() || audioToSend != null;
                }
                @Override public boolean getFieldFrame(android.graphics.RectF out, boolean paused) {
                    if (sizeNotifierLayout == null || getWidth() <= 0) return false;
                    final int[] a = new int[2], b = new int[2];
                    ChatActivityEnterView.this.getLocationInWindow(a);
                    sizeNotifierLayout.getLocationInWindow(b);
                    final float x = a[0] - b[0], y = a[1] - b[1];
                    if (paused) {
                        // user 11-14: paused, the field takes the composer's full width (as the preview row below: the
                        // bin's left edge … the send button's right edge); the mic rises above it, beside Enhance
                        // user 11-14: exactly the preview row's visible island = this view's own bounds (it's laid out inset
                        // already: 21 … 1059 of 1080 px on the device; an extra inset made the field narrower)
                        final float inset = 0;
                        out.set(x + inset, 0, x + getWidth() - inset, y); // user 11-14: 2 dp closer still
                        return out.width() > dp(80);
                    }
                    float right = x + getWidth() - dp(64);
                    if (controlsView != null && !pauseRect.isEmpty() && controlsView.getVisibility() == View.VISIBLE) {
                        final int[] c = new int[2];
                        controlsView.getLocationInWindow(c);
                        right = c[0] - b[0] + pauseRect.left - dp(8);
                    }
                    // user 11-14: 6 dp closer to the recording / audio island; the left edge = the composer's from the start
                    // (as when paused), so a pause only widens it to the right
                    out.set(x, 0, right, y);
                    return out.width() > dp(80);
                }
                @Override public org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable createGlass(View owner) {
                    final org.telegram.ui.Components.chat.ChatInputViewsContainer c = findInputViewsContainer();
                    if (newVoiceGlassFactory == null || c == null || c.blurredBackgroundDrawable == null || c.blurredBackgroundDrawable.getColorProvider() == null) return null;
                    return newVoiceGlassFactory.create(owner, c.blurredBackgroundDrawable.getColorProvider());
                }
                @Override public boolean getTrim(float[] out) {
                    if (audioTimelineView == null || audioToSend == null || audioTimelineView.getVisibility() != View.VISIBLE) return false;
                    out[0] = audioTimelineView.getAudioLeft();
                    out[1] = audioTimelineView.getAudioRight();
                    out[2] = audioTimelineView.isTrimming() ? 1 : 0;
                    return true;
                }
                @Override public void setFieldMicLine(float cy, float k) { setVoiceFieldMicLine(cy, k); }
                @Override public boolean isChatCovered() { // [VOICE-FIELD-COVER] the message menu, a dialog or a sheet is up
                    if (parentFragment == null) return false;
                    if (parentFragment.scrimPopupWindow != null) return true;
                    final android.app.Dialog d = parentFragment.getVisibleDialog();
                    return d != null && d.isShowing();
                }
                @Override public void showFieldStylesMenu(org.telegram.ui.VoiceLive.VoiceFieldOverlay f, org.telegram.messenger.Utilities.Callback<Object> onPick) {
                    // user 11-14: the first VTT's own styles menu — glass grown out of the Enhance pill, upwards over the
                    // chat (the pill stays visible below it); an invisible anchor sits exactly on the pill
                    final android.graphics.RectF r = new android.graphics.RectF();
                    f.getPillRect(r);
                    if (r.isEmpty() || sizeNotifierLayout == null) return;
                    // the root lays its children out its own way: the anchor and the menu live in a plain full-size frame
                    final FrameLayout box = new FrameLayout(getContext());
                    sizeNotifierLayout.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    final View anchor = new View(getContext());
                    box.addView(anchor, new FrameLayout.LayoutParams((int) r.width(), (int) r.height(), Gravity.TOP | Gravity.LEFT));
                    box.post(() -> {
                        final int[] fo = new int[2], bo = new int[2];
                        f.getLocationInWindow(fo);
                        box.getLocationInWindow(bo);
                        final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) anchor.getLayoutParams();
                        lp.leftMargin = Math.round(r.left + fo[0] - bo[0]);
                        lp.topMargin = Math.round(r.top + fo[1] - bo[1]);
                        anchor.setLayoutParams(lp);
                        anchor.post(() -> ensureDictation().showStylesMenu(box, anchor, c -> {
                            final int[] b2 = new int[2], s2 = new int[2];
                            box.getLocationInWindow(b2);
                            sizeNotifierLayout.getLocationInWindow(s2);
                            c.save();
                            c.translate(s2[0] - b2[0], s2[1] - b2[1]);
                            final Drawable bg = sizeNotifierLayout.getBackgroundImage();
                            if (bg != null) bg.draw(c);
                            final View list = parentFragment != null ? parentFragment.getChatListView() : null;
                            if (list != null && list.getWidth() > 0) {
                                c.translate(list.getX(), list.getY());
                                list.draw(c);
                            }
                            c.restore();
                        }, st -> onPick.run(st), () -> AndroidUtilities.removeFromParent(box)));
                    });
                }
                @Override public Object enhanceStyle() {
                    final java.util.ArrayList<org.telegram.ui.Dictation.DictationAi.Style> l = ensureDictation().styleList();
                    return l.isEmpty() ? org.telegram.ui.Dictation.DictationAi.ENHANCE : l.get(0);
                }
                @Override public void applyEditWithStyle(String text, long delayMs0, Object style) {
                    // [VOICE-FIELD] from the paused preview the text lands later (the preview is deleted first): the style
                    // waits for it (it ran on an empty field)
                    final long delayMs = voiceLiveApply(text, false, delayMs0, false);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (destroyed || !(style instanceof org.telegram.ui.Dictation.DictationAi.Style)) return;
                        ensureDictation().adopt((org.telegram.ui.Dictation.DictationAi.Style) style);
                    }, delayMs + 60);
                }
            });
        }
        return voiceLive;
    }

    // ---------------------------------------------------------------- [DICT-VOICE]

    /** press on the dictation button: the recording UI (circle, lock, pause, slide to cancel) without recording any
     *  voice; the dictation listens itself and writes into the field, which stays visible */
    private void startDictRecording() {
        dictSetPaused(false, false);
        startedDraggingX = -1;
        recordingAudioVideo = true;
        updateRecordInterface(RECORD_STATE_ENTER, true);
        dictPinRecordPanel();
        if (recordCircle != null) recordCircle.showWaves(true, true);
        if (recordDot != null) recordDot.enterAnimation = false;
        audioVideoButtonContainer.getParent().requestDisallowInterceptTouchEvent(true);
        ensureDictation().startEmbedded();
    }

    /** the recording UI goes quietly (no trash, as when dictation takes a recording over) */
    private void dictRecordingEndUi() {
        if (!recordingAudioVideo && (recordCircle == null || !recordCircle.isSendButtonVisible())) return;
        recordingAudioVideo = false;
        millisecondsRecorded = 0;
        dictCancelling = true;
        try {
            updateRecordInterface(RECORD_STATE_CANCEL, true);
        } finally {
            dictCancelling = false;
        }
        // the field got its text while "recording" (checkSendButton waits for that to end): mic → send now
        AndroidUtilities.runOnUIThread(() -> {
            if (!destroyed && !recordingAudioVideo) checkSendButton(true);
        }, 120);
    }

    /** [DICT-VOICE] over a multi-line field the recording's bin sits on the bottom line, where the smiley is (a voice
     *  recording keeps its own top placement) */
    private void dictPinRecordPanel() {
        if (recordPanel == null || !(recordPanel.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
        final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) recordPanel.getLayoutParams();
        final int g = dictHoldMode ? Gravity.BOTTOM : Gravity.NO_GRAVITY;
        if (lp.gravity != g) {
            lp.gravity = g;
            recordPanel.setLayoutParams(lp);
        }
    }

    /** [DICT-VOICE] the embedded dictation writes into the field during the recording UI */
    private boolean dictTypingIntoField() {
        return dictHoldMode && dictation != null && dictation.isEmbedded();
    }

    // ⏸ while locked: listening stops but the recording UI stays (its pause pill turns into the mic, as a paused voice);
    // 🎤 goes on listening, the new words after the text
    private boolean dictPaused;
    private float dictPausedT;
    private android.animation.ValueAnimator dictPausedAnimator;

    private void dictTogglePause() {
        if (!recordingAudioVideo) return;
        if (!dictPaused) {
            if (messageEditText == null || messageEditText.length() == 0) {
                // nothing heard yet: no resume mic left hanging over an empty field — it ends as a release with nothing does
                dictRecordingStop();
                return;
            }
            dictSetPaused(true, true);
            if (dictation != null) dictation.stopEmbedded();
        } else {
            dictSetPaused(false, true);
            ensureDictation().startEmbedded();
        }
        try {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Exception ignore) {}
    }

    private void dictSetPaused(boolean paused, boolean animated) {
        if (dictPausedAnimator != null) {
            dictPausedAnimator.cancel();
            dictPausedAnimator = null;
        }
        dictPaused = paused;
        if (recordCircle != null && recordingAudioVideo && paused) recordCircle.setAmplitude(0);
        if (!animated) {
            dictPausedT = paused ? 1f : 0f;
            if (controlsView != null) controlsView.invalidate();
            if (recordCircle != null) recordCircle.invalidate();
            return;
        }
        dictPausedAnimator = android.animation.ValueAnimator.ofFloat(dictPausedT, paused ? 1f : 0f);
        dictPausedAnimator.addUpdateListener(a -> {
            dictPausedT = (float) a.getAnimatedValue();
            if (controlsView != null) controlsView.invalidate();
            if (recordCircle != null) recordCircle.invalidate();
        });
        dictPausedAnimator.setDuration(220);
        dictPausedAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT);
        dictPausedAnimator.start();
    }

    /** lifted / ⏸: listening stops, the text stays in the field with Enhance and the bin (nothing heard → nothing) */
    private void dictRecordingStop() {
        dictSetPaused(false, false);
        // the text stays: the row's bin becomes the smiley slot's bin in place — the slot is at full size from this frame
        // (the exit would grow it from 0 while the dot vanishes: bin → smiley → bin)
        if (dictation != null) dictation.stopEmbedded();
        if (messageEditText != null && messageEditText.length() > 0) {
            EMOJI_BUTTON_SCALE.set(emojiButton, 1f);
            EMOJI_BUTTON_ALPHA.set(emojiButton, emojiButtonRestricted ? 0.5f : 1f);
        }
        dictRecordingEndUi();
        if (emojiButton != null) emojiButton.invalidate();
    }

    /** the locked circle: the text goes as a message now (paused: what the field holds) */
    private void dictVoiceSend() {
        dictSetPaused(false, false);
        dictRecordingEndUi();
        if (dictation != null && dictation.isListening()) {
            dictation.sendEmbedded();
        } else if (messageEditText != null && messageEditText.length() > 0) {
            sendMessage();
        }
    }

    /** the bin while locked: the dictated words go, with the recording's own cancel */
    private void dictVoiceDiscard() {
        dictSetPaused(false, false);
        if (dictation != null && dictation.isListening()) {
            dictation.cancelEmbedded();
        } else if (dictation != null && dictation.isEmbedded()) { // paused: the text it left goes too
            if (messageEditText != null) messageEditText.setText("");
            dictation.finishAll();
        }
        if (recordingAudioVideo) {
            recordingAudioVideo = false;
            millisecondsRecorded = 0;
            updateRecordInterface(RECORD_STATE_CANCEL, true);
        }
    }

    private android.animation.ValueAnimator dictTrashAnimator;
    private boolean dictTrashLeaving;

    /** the bin tapped: the text fades out as the bin shrinks away, then the field clears and the smiley grows back */
    private void dictTrashTap() {
        if (dictTrashAnimator != null) return;
        dictTrashLeaving = true;
        final float baseAlpha = emojiButtonRestricted ? 0.5f : 1f;
        dictTrashAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f);
        dictTrashAnimator.addUpdateListener(a -> {
            final float t = (float) a.getAnimatedValue();
            if (messageEditText != null) messageEditText.setAlpha(1f - t);
            EMOJI_BUTTON_SCALE.set(emojiButton, lerp(1f, .6f, t));
            EMOJI_BUTTON_ALPHA.set(emojiButton, baseAlpha * (1f - t));
        });
        dictTrashAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                dictTrashAnimator = null;
                dictTrashLeaving = false;
                if (destroyed) return;
                if (messageEditText != null) {
                    messageEditText.setText("");
                    messageEditText.setAlpha(1f);
                }
                if (dictation != null) dictation.finishAll();
                emojiButton.invalidate();
                // the smiley in its place: 60 % → 100 %, fading in
                final android.animation.ValueAnimator in = android.animation.ValueAnimator.ofFloat(0f, 1f);
                in.addUpdateListener(a -> {
                    final float t = (float) a.getAnimatedValue();
                    EMOJI_BUTTON_SCALE.set(emojiButton, lerp(.6f, 1f, t));
                    EMOJI_BUTTON_ALPHA.set(emojiButton, baseAlpha * t);
                });
                in.setDuration(200);
                in.setInterpolator(CubicBezierInterpolator.EASE_OUT);
                in.start();
            }
        });
        dictTrashAnimator.setDuration(180);
        dictTrashAnimator.setInterpolator(CubicBezierInterpolator.EASE_IN);
        dictTrashAnimator.start();
    }

    /** [DICT-VOICE] the dictated text waits in the field (after the recording UI): the bin stands where the smiley is */
    private boolean dictTrashShown() {
        if (dictTrashLeaving) return true; // still the bin while it shrinks away
        return dictHoldMode && dictation != null && dictation.isEmbedded() && !recordingAudioVideo
            && (dictation.isListening() ? dictation.isFinishing() : true) && messageEditText != null && messageEditText.length() > 0;
    }

    private RLottieDrawable dictTrashBin;
    private final float[] dictDotC = new float[2], dictEmojiC = new float[2];
    private final int[] dictLoc = new int[2];

    /** {@code v}'s laid-out centre in window coordinates (its own scale ignored: the record dot is at 0 by then) */
    private boolean dictLayoutCenterInWindow(View v, float[] out) {
        if (v == null || v.getWidth() <= 0 || !(v.getParent() instanceof View)) return false;
        ((View) v.getParent()).getLocationInWindow(dictLoc);
        out[0] = dictLoc[0] + v.getX() + v.getWidth() / 2f;
        out[1] = dictLoc[1] + v.getY() + v.getHeight() / 2f;
        return true;
    }

    /** the outline bin of the recording row (RecordDot's), its closed first frame in the same grey */
    private RLottieDrawable dictTrashBin(View parent) {
        if (dictTrashBin == null) {
            dictTrashBin = new RLottieDrawable(R.raw.chat_audio_record_delete_outline, dp(28), dp(28), false, null);
            dictTrashBin.setAllowDecodeSingleFrame(true);
            dictTrashBin.setInvalidateOnProgressSet(false);
            final int grey = getThemedColor(Theme.key_chat_messagePanelVoiceDelete);
            dictTrashBin.beginApplyLayerColors();
            dictTrashBin.setLayerColor("Cup Grey", grey);
            dictTrashBin.setLayerColor("Box_Grey 2", grey);
            dictTrashBin.setLayerColor("Box Grey", grey);
            dictTrashBin.commitApplyLayerColors();
            dictTrashBin.setMasterParent(parent);
            dictTrashBin.setProgress(0f);
        }
        return dictTrashBin;
    }

    private org.telegram.ui.Dictation.DictationController ensureDictation() {
        if (dictation == null) {
            dictation = new org.telegram.ui.Dictation.DictationController(getContext(), new org.telegram.ui.Dictation.DictationController.Host() {
                @Override public android.widget.EditText getEditText() { return messageEditText; }
                @Override public View getCancelAnchor() { return emojiButton; }
                @Override public View getRightAnchor() { return audioVideoButtonContainer; }
                @Override public View getChatList() { return parentFragment != null ? parentFragment.getChatListView() : null; }
                @Override public boolean getSendRestInWindow(float[] out) {
                    sendAppearSuppressUntil = SystemClock.uptimeMillis() + 1500;
                    return ChatActivityEnterView.this.getSendRestInWindow(out);
                }
                @Override public void setNativeButtonsHidden(float t) {
                    dictationButtonsHidden = t;
                    if (t >= 1f || t <= 0f) {
                        final Editable ed = messageEditText.getText();
                        showAiButton(messageEditText.getLineCount() > 2 && ed != null && !TextUtils.isEmpty(ed.toString().trim()));
                    }
                    updateEmojiButtonParams();
                    if (attachLayout != null) attachLayout.invalidate();
                    if (attachButton != null) attachButton.invalidate();
                    sendButtonContainer.setAlpha(sendButtonContainerBaseAlpha * (1f - t));
                }
                @Override public View getEmojiButton() { return emojiButton; }
                @Override public void openAiEditor(CharSequence text, Utilities.Callback<CharSequence> onUse) {
                    new AIEditorAlert(getContext(), resourcesProvider)
                        .setText(text)
                        .setOnUse(onUse)
                        .show();
                }
                @Override public void setEmojiTint(int color, float k) {
                    // quantised + cached filters: no allocation per frame once the palette has been seen
                    final int base = getThemedColor(Theme.key_glass_defaultIcon);
                    if (k <= 0.004f) {
                        // at rest: EXACTLY the stock icon colour, alpha included (the semi-transparent composer grey)
                        if (dictEmojiTint == 0) return;
                        dictEmojiTint = 0;
                        emojiButton.setColorFilter(new PorterDuffColorFilter(base, PorterDuff.Mode.SRC_IN));
                        return;
                    }
                    // the tint blends in proportionally to the glow, alpha too (stock alpha → opaque bright colour)
                    final int c = ColorUtils.blendARGB(base, color | 0xFF000000, Math.min(1f, k));
                    final int q = c & 0xF8F8F8F8;
                    if (q == dictEmojiTint) return;
                    dictEmojiTint = q;
                    android.graphics.ColorFilter f = dictEmojiFilters.get(q);
                    if (f == null) {
                        f = new PorterDuffColorFilter(q, PorterDuff.Mode.SRC_IN);
                        if (dictEmojiFilters.size() > 512) dictEmojiFilters.clear();
                        dictEmojiFilters.put(q, f);
                    }
                    emojiButton.setColorFilter(f);
                }
                @Override public void setEmojiShown(float t) {
                    dictationEmojiShown = t;
                    updateEmojiButtonParams();
                }
                @Override public void setListeningHint(CharSequence hint) { setOverrideHint(hint, true); }
                @Override public void setListeningHint(CharSequence hint, CharSequence counter) {
                    // only the counter changed: swapped in place (an animated swap scaled the whole tail on every tick)
                    final boolean sameWords = overrideHint != null && overrideHint.toString().startsWith(hint.toString());
                    setOverrideHint(TextUtils.concat(hint, counter), !sameWords);
                }
                @Override public void onEmbeddedLevel(float level) { // [DICT-VOICE] the record circle's waves
                    if (recordCircle != null && recordingAudioVideo) recordCircle.setAmplitude(level * WaveDrawable.MAX_AMPLITUDE);
                }
                @Override public void onActiveChanged() {
                    if (emojiButton != null) emojiButton.invalidate(); // [DICT-VOICE] the bin ↔ smiley
                    updateRichForDictation();
                    if (parentFragment != null) parentFragment.onDictationListeningChanged();
                }
                @Override public void setTopFade(boolean on) {
                    dictTopFade = on;
                    if (messageEditText != null) messageEditText.invalidate();
                }
                @Override public void send() { sendMessage(); }
                @Override public ViewGroup getRoot() { return sizeNotifierLayout; }
                @Override public org.telegram.ui.Components.chat.ChatInputViewsContainer getInputContainer() { return findInputViewsContainer(); }
                @Override public BlurredBackgroundDrawableViewFactory getGlassFactory() { return newVoiceGlassFactory; }
                @Override public void drawBackdrop(Canvas c) {
                    final Drawable bg = sizeNotifierLayout.getBackgroundImage();
                    if (bg != null) {
                        bg.draw(c);
                    }
                    final View list = parentFragment != null ? parentFragment.getChatListView() : null;
                    if (list != null && list.getWidth() > 0) {
                        c.save();
                        c.translate(list.getX(), list.getY());
                        list.draw(c);
                        c.restore();
                    }
                }
                @Override public int getCurrentAccount() { return currentAccount; }
                @Override public long getDialogId() { return dialog_id; }
                @Override public Theme.ResourcesProvider getResourcesProvider() { return resourcesProvider; }
                @Override public void setLineAnimation(long startUptime, long endUptime, android.view.animation.Interpolator curve) {
                    dictWinEnd = endUptime;
                    dictWinCurve = curve;
                }
                @Override public void presentFragment(org.telegram.ui.ActionBar.BaseFragment fragment) {
                    if (parentFragment != null) parentFragment.presentFragment(fragment);
                }
            });
        }
        return dictation;
    }

    public void cancelRecordingAudioVideo() {
        if (hasRecordVideo && isInVideoMode()) {
            CameraController.getInstance().cancelOnInitRunnable(onFinishInitCameraRunnable);
            delegate.needStartRecordVideo(5, true, 0, 0, voiceOnce ? 0x7FFFFFFF : 0, effectId, 0);
            sendButton.setEffect(effectId = 0);
        } else {
            delegate.needStartRecordAudio(0);
            MediaController.getInstance().stopRecording(0, false, 0, false, 0);
        }
        recordingAudioVideo = false;
        updateRecordInterface(RECORD_STATE_CANCEL, true);
    }

    public void showContextProgress(boolean show) {
        if (progressDrawable == null) {
            return;
        }
        if (show) {
            progressDrawable.startAnimation();
        } else {
            progressDrawable.stopAnimation();
        }
    }

    public void setCaption(String caption) {
        if (messageEditText != null) {
            messageEditText.setCaption(caption);
            checkSendButton(true);
        }
    }

    public void setSlowModeTimer(int time) {
        slowModeTimer = time;
        updateSlowModeText();
    }

    public CharSequence getSlowModeTimer() {
        return slowModeTimer > 0 ? slowModeButton.getText() : null;
    }

    private void updateSlowModeText() {
        int serverTime = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
        AndroidUtilities.cancelRunOnUIThread(updateSlowModeRunnable);
        updateSlowModeRunnable = null;
        int currentTime;
        boolean isUploading;
        if (info != null && info.slowmode_seconds != 0 && info.slowmode_next_send_date <= serverTime && (
                (isUploading = SendMessagesHelper.getInstance(currentAccount).isUploadingMessageIdDialog(dialog_id)) ||
                        SendMessagesHelper.getInstance(currentAccount).isSendingMessageIdDialog(dialog_id))
        ) {
            TLRPC.Chat chat = accountInstance.getMessagesController().getChat(info.id);
            if (!ChatObject.hasAdminRights(chat) && !ChatObject.isIgnoredChatRestrictionsForBoosters(info)) {
                currentTime = info.slowmode_seconds;
                slowModeTimer = isUploading ? Integer.MAX_VALUE : Integer.MAX_VALUE - 1;
            } else {
                currentTime = 0;
            }
        } else if (slowModeTimer >= Integer.MAX_VALUE - 1) {
            currentTime = 0;
            if (info != null) {
                accountInstance.getMessagesController().loadFullChat(info.id, 0, true);
            }
        } else {
            currentTime = slowModeTimer - serverTime;
        }
        if (slowModeTimer != 0 && currentTime > 0) {
            slowModeButton.setText(AndroidUtilities.formatDurationNoHours(Math.max(1, currentTime), false));
            if (delegate != null) {
                delegate.onUpdateSlowModeButton(slowModeButton, false, slowModeButton.getText());
            }
            AndroidUtilities.runOnUIThread(updateSlowModeRunnable = this::updateSlowModeText, 100);
        } else {
            slowModeTimer = 0;
        }
        if (!isInScheduleMode()) {
            checkSendButton(true);
        }
    }

    public void addTopView(View view, int height) {
        if (view == null) {
            return;
        }

        topView = view;
        addView(topView, 0, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, height, Gravity.TOP | Gravity.LEFT));
        needShowTopView = false;

        checkUi_TopViewVisibility();
    }

    public void setForceShowSendButton(boolean value, boolean animated) {
        forceShowSendButton = value;
        checkSendButton(animated);
    }

    public void setAllowStickersAndGifs(boolean needAnimatedEmoji, boolean needStickers, boolean needGifs) {
        setAllowStickersAndGifs(needAnimatedEmoji, needStickers, needGifs, false);
    }

    public void setAllowStickersAndGifs(boolean needAnimatedEmoji, boolean needStickers, boolean needGifs, boolean waitingForKeyboardOpen) {
        if ((allowStickers != needStickers || allowGifs != needGifs) && emojiView != null) {
            if (emojiViewVisible && !waitingForKeyboardOpen) {
                removeEmojiViewAfterAnimation = true;
                hidePopup(false);
            } else {
                if (waitingForKeyboardOpen) {
                    openKeyboardInternal();
                }
            }
        }
        allowAnimatedEmoji = needAnimatedEmoji;
        allowStickers = needStickers;
        allowGifs = needGifs;
        if (emojiView != null) {
            emojiView.setAllow(allowStickers, allowGifs, true);
        }
        setEmojiButtonImage(false, !isPaused);
    }

    public void addEmojiToRecent(String code) {
        createEmojiView();
        emojiView.addEmojiToRecent(code);
    }

    public void setOpenGifsTabFirst() {
        createEmojiView();
        MediaDataController.getInstance(currentAccount).loadRecents(MediaDataController.TYPE_IMAGE, true, true, false);
        emojiView.switchToGifRecent();
    }

    public void showTopView(boolean animated, final boolean openKeyboard) {
        showTopView(animated, openKeyboard, false);
    }

    private void showTopView(boolean animated, final boolean openKeyboard, boolean skipAwait) {
        if (topView == null || topViewShowed || getVisibility() != VISIBLE) {
            if ((recordedAudioPanel == null || recordedAudioPanel.getVisibility() != VISIBLE) && (!forceShowSendButton && (replyingQuote == null && replyingMessageObject == null) || openKeyboard)) {
                openKeyboard();
            }
            return;
        }
        boolean openKeyboardInternal = (recordedAudioPanel == null || recordedAudioPanel.getVisibility() != VISIBLE) && (!forceShowSendButton && replyingQuote == null || openKeyboard) && (botReplyMarkup == null || editingMessageObject != null);
        if (!skipAwait && animated && openKeyboardInternal && !(keyboardVisible || isPopupShowing())) {
            openKeyboard();
            if (showTopViewRunnable != null) {
                AndroidUtilities.cancelRunOnUIThread(showTopViewRunnable);
            }
            AndroidUtilities.runOnUIThread(showTopViewRunnable = () -> {
                showTopView(true, false, true);
                showTopViewRunnable = null;
            }, 200);
            return;
        }
        needShowTopView = true;
        topViewShowed = true;
        if (allowShowTopView) {
            animatorTopViewVisibility.setValue(true, animated);
            if (openKeyboardInternal) {
                if (messageEditText != null) {
                    messageEditText.requestFocus();
                }
                openKeyboard();
            }
        }
    }

    public void onEditTimeExpired() {
        if (doneButton != null) {
            doneButton.setVisibility(View.GONE);
        }
    }

    public void showEditDoneProgress(final boolean show, boolean animated) {
        if (doneButton == null) {
            return;
        }
        if (doneButtonAnimation != null) {
            doneButtonAnimation.cancel();
        }
        if (show) {
            doneButton.setEnabled(false);
            doneButton.setLoading(true, SendButton.INFINITE_LOADING);
        } else {
            doneButton.setEnabled(true);
            doneButton.setLoading(false, SendButton.INFINITE_LOADING);
        }
    }

    public void hideTopView(final boolean animated) {
        if (topView == null || !topViewShowed) {
            return;
        }

        if (showTopViewRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(showTopViewRunnable);
        }

        topViewShowed = false;
        needShowTopView = false;
        if (allowShowTopView) {
            animatorTopViewVisibility.setValue(false, animated);
        }
    }

    public boolean isTopViewVisible() {
        return topView != null && topView.getVisibility() == VISIBLE;
    }

    public float topViewVisible() {
        return getTopViewEnterProgress();
    }

    public void onAdjustPanTransitionUpdate(float y, float progress, boolean keyboardVisible) {
//        if (botWebViewMenuContainer != null) {
//            botWebViewMenuContainer.setTranslationY(y);
//        }
    }

    public void onAdjustPanTransitionEnd() {
//        if (botWebViewMenuContainer != null) {
//            botWebViewMenuContainer.onPanTransitionEnd();
//        }
        if (onKeyboardClosed != null) {
            onKeyboardClosed.run();
            onKeyboardClosed = null;
        }
    }

    public void onAdjustPanTransitionStart(boolean keyboardVisible, int contentHeight) {
//        if (botWebViewMenuContainer != null) {
//            botWebViewMenuContainer.onPanTransitionStart(keyboardVisible, contentHeight);
//        }
        if (keyboardVisible && showTopViewRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(showTopViewRunnable);
            showTopViewRunnable.run();
        }

        if (setTextFieldRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(setTextFieldRunnable);
            setTextFieldRunnable.run();
        }

//        if (keyboardVisible && messageEditText != null && messageEditText.hasFocus() && hasBotWebView() && botCommandsMenuIsShowing() && botWebViewMenuContainer != null) {
//            botWebViewMenuContainer.dismiss();
//        }
    }

    private void onWindowSizeChanged() {
        int size = sizeNotifierLayout.getHeight();
        if (!keyboardVisible) {
            size -= emojiPadding;
        }
        if (delegate != null) {
            delegate.onWindowSizeChanged(size);
        }
        if (topView != null) {
            if (size < dp(72) + ActionBar.getCurrentActionBarHeight()) {
                if (allowShowTopView) {
                    allowShowTopView = false;
                    if (needShowTopView) {
                        animatorTopViewVisibility.setValue(false, false);
                    }
                }
            } else {
                if (!allowShowTopView) {
                    allowShowTopView = true;
                    if (needShowTopView) {
                        animatorTopViewVisibility.setValue(true, false);
                    }
                }
            }
        }
    }

    public static final int DEFAULT_HEIGHT = 44;

    private boolean resizeForTopViewLastShow;
    private void resizeForTopView(boolean show) {
        if (resizeForTopViewLastShow == show) {
            return;
        }

        LayoutParams layoutParams = (LayoutParams) textFieldContainer.getLayoutParams();
        layoutParams.topMargin = (show ? topView.getLayoutParams().height : 0);
        layoutParams.topMargin += dp(9); // for prevent clipping
        textFieldContainer.setLayoutParams(layoutParams);

        resizeForTopViewLastShow = show;
        setMinimumHeight(dp(44) + (show ? topView.getLayoutParams().height : 0));
        if (stickersExpanded) {
            if (searchingType == 0) {
                setStickersExpanded(false, true, false);
            } else {
                checkStickresExpandHeight();
            }
        }
    }

    public void onDestroy() {
        aiAlwaysCancel(false); // [AI-ALWAYS]
        if (voiceLive != null) { // [VOICE-LIVE]
            voiceLive.onDestroy();
            voiceLive = null;
        }
        if (dictModelsListening) { // [DICT-HOLD]
            dictModelsListening = false;
            org.telegram.ui.Dictation.DictationAsr.removeListener(dictModelsChanged);
        }
        if (dictation != null) { // [DICTATION]
            dictation.onDestroy();
            dictation = null;
        }
        if (audioTimelineView != null) {
            audioTimelineView.destroy();
        }
        if (audioTimelineView != null && audioToSend != null) {
            MediaDataController.getInstance(currentAccount).setDraftVoiceRegion(dialog_id, parentFragment != null && parentFragment.isTopic ? parentFragment.getTopicId() : 0, audioTimelineView == null ? 0.0f : audioTimelineView.getAudioLeft(), audioTimelineView == null ? 1.0f : audioTimelineView.getAudioRight());
        }
        destroyed = true;
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordStarted);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordPaused);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordResumed);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordStartError);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.aiChatStyleUpdated); // [AI-ALWAYS]
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordStopped);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordProgressChanged);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.closeChats);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.audioDidSent);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.audioRouteChanged);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.featuredStickersDidLoad);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messageReceivedByServer2);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.sendingMessagesChanged);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.audioRecordTooShort);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.updateBotMenuButton);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.didUpdatePremiumGiftFieldIcon);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.currentUserPremiumStatusChanged);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.emojiLoaded);
        if (emojiView != null) {
            emojiView.onDestroy();
        }
        if (updateSlowModeRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(updateSlowModeRunnable);
            updateSlowModeRunnable = null;
        }
        if (wakeLock != null) {
            try {
                wakeLock.release();
                wakeLock = null;
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        if (recordInterfaceState != 0 && !isInVideoMode()) {
            // the voice recording UI took the orientation lock and won't get to release it
            final Activity activity = parentActivity;
            AndroidUtilities.runOnUIThread(() -> AndroidUtilities.unlockOrientation(activity));
        }
        if (sizeNotifierLayout != null) {
            sizeNotifierLayout.setDelegate(null);
        }
        if (senderSelectPopupWindow != null) {
            senderSelectPopupWindow.setPauseNotifications(false);
            senderSelectPopupWindow.dismiss();
        }
    }

    public void checkChannelRights() {
        if (parentFragment == null) {
            return;
        }
        updateRecordButton(parentFragment.getCurrentChat(), parentFragment.getCurrentUserInfo());
    }

    public void updateRecordButton(TLRPC.Chat chat, TLRPC.UserFull userFull) {
        emojiButtonRestricted = false;
        stickersEnabled = true;
        sendPlainEnabled = true;
        sendRoundEnabled = true;
        sendVoiceEnabled = true;

        if (chat != null) {
            audioVideoButtonContainerForbidden = !(ChatObject.canSendVoice(chat) || (ChatObject.canSendRoundVideo(chat) && hasRecordVideo));
            stickersEnabled = ChatObject.canSendStickers(chat);
            sendPlainEnabled = ChatObject.canSendPlain(chat);
            emojiButtonRestricted = !stickersEnabled && !sendPlainEnabled;
            emojiButtonAlpha = emojiButtonRestricted ? 0.5f : 1.0f;
            updateEmojiButtonParams();
            if (!emojiButtonRestricted) {
                if (emojiView != null) {
                    emojiView.setStickersBanned(!sendPlainEnabled, !stickersEnabled, -dialog_id);
                }
            }
            sendRoundEnabled = ChatObject.canSendRoundVideo(chat);
            sendVoiceEnabled = ChatObject.canSendVoice(chat);
        } else if (userFull != null) {
            audioVideoButtonContainerForbidden = userFull.voice_messages_forbidden;
            userInfo = userFull;
        }
        // [DICT-HOLD] forbidden voice → the dictation button where a model for the keyboard's languages exists
        if (chat != null || userFull != null) dictVoiceForbidden = audioVideoButtonContainerForbidden;
        dictHoldMode = dictVoiceForbidden && sendPlainEnabled && !isLiveComment && org.telegram.ui.Dictation.Dictation.canReplaceVoice(getContext());
        audioVideoButtonContainerForbidden = dictVoiceForbidden && !dictHoldMode;
        dictPinRecordPanel();
        if (dictVoiceForbidden && !dictModelsListening) { // the server's model list may come later: asked again then
            dictModelsListening = true;
            org.telegram.ui.Dictation.DictationAsr.addListener(dictModelsChanged);
            org.telegram.ui.Dictation.Dictation.refreshModels();
        }

        audioVideoButtonContainer.setAlpha(audioVideoButtonContainerForbidden ? 0.5f : 1.0f);
        audioVideoButtonContainer.invalidate();
        audioVideoSendButton.setColorFilter(new PorterDuffColorFilter(audioVideoButtonContainerForbidden ?
            getThemedColor(Theme.key_glass_defaultIcon) : Color.WHITE, PorterDuff.Mode.SRC_IN));
        audioVideoSendButton.invalidate();
        updateFieldHint(false);
        boolean currentModeVideo = isInVideoMode;
        if (!sendRoundEnabled && currentModeVideo) {
            currentModeVideo = false;
        }
        if (!sendVoiceEnabled && !currentModeVideo) {
            if (hasRecordVideo) {
                currentModeVideo = true;
            } else {
                currentModeVideo = false;
            }
        }
        if (dictHoldMode) currentModeVideo = false; // [DICT-VOICE] video messages are forbidden too: always the voice flow
        setRecordVideoButtonVisible(currentModeVideo, false);
        if (recordDot != null) recordDot.setDictBin(dictHoldMode);
    }

    public void onBeginHide() {
        if (focusRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(focusRunnable);
            focusRunnable = null;
        }
    }

    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (senderSelectPopupWindow != null){
            senderSelectPopupWindow.setPauseNotifications(false);
            senderSelectPopupWindow.dismiss();
        }
    }

    private Runnable hideKeyboardRunnable;

    public void onPause() {
        isPaused = true;
        if (voiceLive != null) voiceLive.dispose("chat paused"); // [VOICE-LIVE]
        if (dictHoldMode && recordingAudioVideo) dictRecordingStop(); // [DICT-VOICE] nothing records: the text stays
        if (senderSelectPopupWindow != null) {
            senderSelectPopupWindow.setPauseNotifications(false);
            senderSelectPopupWindow.dismiss();
        }
        if (keyboardVisible) {
            showKeyboardOnResume = true;
        }
        AndroidUtilities.runOnUIThread(hideKeyboardRunnable = () -> {
            if (parentFragment == null || parentFragment.isLastFragment()) {
                closeKeyboard();
            }
            hideKeyboardRunnable = null;
        }, 500);
    }

    public void onResume() {
        isPaused = false;
        // [VOICE-FIELD-KEEP] a paused voice restored in this chat brings its field text back (the draft may land a bit later)
        if (org.telegram.ui.VoiceLive.VoiceLive.isFieldMode()) {
            for (long d : new long[]{150, 500, 1200}) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (!isPaused && !destroyed && audioToSend != null) ensureVoiceLive().sync();
                }, d);
            }
        }
        if (hideKeyboardRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(hideKeyboardRunnable);
            hideKeyboardRunnable = null;
        }

        if (hasBotWebView() && botCommandsMenuIsShowing()) {
            return;
        }

        int visibility = getVisibility();
        if (showKeyboardOnResume && !BaseFragment.hasSheets(parentFragment)) {
            showKeyboardOnResume = false;
            if (delegate != null) {
                delegate.onKeyboardRequested();
            }
            if (searchingType == 0 && messageEditText != null) {
                messageEditText.requestFocus();
            }
            AndroidUtilities.showKeyboard(messageEditText);
            if (!AndroidUtilities.usingHardwareInput && !keyboardVisible && !AndroidUtilities.isInMultiwindow) {
                waitingForKeyboardOpen = true;
                AndroidUtilities.cancelRunOnUIThread(openKeyboardRunnable);
                AndroidUtilities.runOnUIThread(openKeyboardRunnable, 100);
            }
        }
    }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        messageEditTextEnabled = visibility == VISIBLE;
        if (messageEditText != null) {
            messageEditText.setEnabled(messageEditTextEnabled);
        }
    }

    /** How tall the field is once emptied (one line): the send transition aims the message above it. */
    public int getRestingFieldHeight() {
        if (messageEditText == null) return dp(DEFAULT_HEIGHT);
        final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) messageEditText.getLayoutParams();
        final int line = messageEditText.getPaddingTop() + messageEditText.getPaddingBottom() + messageEditText.getLineHeight();
        return Math.max(dp(DEFAULT_HEIGHT), line + lp.topMargin + lp.bottomMargin);
    }

    @Override
    public float getEditFieldBottomOffset() {
        if (messageEditText == null) return 0;
        return ((FrameLayout.LayoutParams) messageEditText.getLayoutParams()).bottomMargin - dp(1.5f);
    }

    public void setDialogId(long id, int account) {
        dialog_id = id;
        AndroidUtilities.runOnUIThread(this::updateAiAlways); // [AI-ALWAYS] after the account switch below
        if (currentAccount != account) {
            notificationsLocker.unlock();
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordStarted);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordPaused);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordResumed);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordStartError);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.aiChatStyleUpdated); // [AI-ALWAYS]
                NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordStopped);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.recordProgressChanged);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.closeChats);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.audioDidSent);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.audioRouteChanged);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.featuredStickersDidLoad);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messageReceivedByServer2);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.sendingMessagesChanged);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.audioRecordTooShort);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.updateBotMenuButton);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.didUpdatePremiumGiftFieldIcon);
            NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.currentUserPremiumStatusChanged);
            currentAccount = account;
            accountInstance = AccountInstance.getInstance(currentAccount);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordStarted);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordPaused);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordResumed);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordStartError);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.aiChatStyleUpdated); // [AI-ALWAYS]
                NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordStopped);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.recordProgressChanged);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.closeChats);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.audioDidSent);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.audioRouteChanged);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.featuredStickersDidLoad);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.messageReceivedByServer2);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.sendingMessagesChanged);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.audioRecordTooShort);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.updateBotMenuButton);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.didUpdatePremiumGiftFieldIcon);
            NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.currentUserPremiumStatusChanged);
        }

        sendPlainEnabled = true;
        if (DialogObject.isChatDialog(dialog_id)) {
            TLRPC.Chat chat = accountInstance.getMessagesController().getChat(-dialog_id);
            sendPlainEnabled = ChatObject.canSendPlain(chat);
        }

        updateScheduleButton(false);
        updateGiftButton(false);
        checkRoundVideo();
        checkChannelRights();
        updateFieldHint(false);
        if (messageEditText != null) {
            updateSendAsButton(parentFragment != null && parentFragment.getFragmentBeginToShow());
        }
    }

    public void setChatInfo(TLRPC.ChatFull chatInfo) {
        info = chatInfo;
        if (emojiView != null) {
            emojiView.setChatInfo(info);
        }
        if (slowModeButton != null) {
            slowModeButton.setPremiumMode(ChatObject.isPossibleRemoveChatRestrictionsByBoosts(chatInfo));
        }
        if (ChatObject.isIgnoredChatRestrictionsForBoosters(chatInfo)) {
            return;
        }
        setSlowModeTimer(chatInfo.slowmode_next_send_date);
    }

    public void checkRoundVideo() {
        if (hasRecordVideo) {
            return;
        }
        if (attachLayout == null) {
            hasRecordVideo = false;
            setRecordVideoButtonVisible(false, false);
            return;
        }
        hasRecordVideo = true;
        sendRoundEnabled = true;
        sendVoiceEnabled = true;
        boolean isChannel = false;
        if (DialogObject.isChatDialog(dialog_id)) {
            TLRPC.Chat chat = accountInstance.getMessagesController().getChat(-dialog_id);
            isChannel = ChatObject.isChannel(chat) && !chat.megagroup;
            if (isChannel && !chat.creator && (chat.admin_rights == null || !chat.admin_rights.post_messages)) {
                hasRecordVideo = false;
            }
            sendRoundEnabled = ChatObject.canSendRoundVideo(chat);
            sendVoiceEnabled = ChatObject.canSendVoice(chat);
        }
        if (!SharedConfig.inappCamera) {
            hasRecordVideo = false;
        }
        boolean currentModeVideo = false;
        if (hasRecordVideo) {
            if (SharedConfig.hasCameraCache) {
                CameraController.getInstance().initCamera(null);
            }
            SharedPreferences preferences = MessagesController.getGlobalMainSettings();
            currentModeVideo = preferences.getBoolean(isChannel ? "currentModeVideoChannel" : "currentModeVideo", isChannel);
        }

        if (!sendRoundEnabled && currentModeVideo) {
            currentModeVideo = false;
        }
        if (!sendVoiceEnabled && !currentModeVideo) {
            if (hasRecordVideo) {
                currentModeVideo = true;
            } else {
                currentModeVideo = false;
            }
        }
        setRecordVideoButtonVisible(currentModeVideo, false);
    }

    public boolean isInVideoMode() {
        return isInVideoMode;
    }

    public boolean hasRecordVideo() {
        return hasRecordVideo;
    }

    public MessageObject getReplyingMessageObject() {
        return replyingMessageObject;
    }

    public final ColoredImageSpan[] spans = new ColoredImageSpan[1];
    public void updateFieldHint(boolean animated) {
        if (messageEditText == null) {
            return;
        }
        if (overrideHint != null) {
            messageEditText.setHintText(overrideHint, animated);
            messageEditText.setHintText2(overrideHint2, animated);
            return;
        }
        if (!sendPlainEnabled && !isEditingMessage()) {
            SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder(" d " + getString("PlainTextRestrictedHint", R.string.PlainTextRestrictedHint));
            spannableStringBuilder.setSpan(new ColoredImageSpan(R.drawable.msg_mini_lock3), 1, 2, 0);
            messageEditText.setHintText(spannableStringBuilder, animated);
            messageEditText.setText(null);
            messageEditText.setEnabled(false);
            messageEditText.setInputType(EditorInfo.IME_ACTION_NONE);
            return;
        } else {
            messageEditText.setEnabled(true);
            if (messageEditText.getInputType() != commonInputType) {
                messageEditText.setInputType(commonInputType);
            }
        }
        updateSendButtonPaid();
        final boolean isPostSuggestions = parentFragment != null && parentFragment.getChatMode() == ChatActivity.MODE_SUGGESTIONS && parentFragment.isSubscriberSuggestions;
        long paidMessagesStarsPrice = (parentFragment != null ? parentFragment.getMessagesController().getSendPaidMessagesStars(parentFragment.getDialogId()) : 0);
        if (paidMessagesStarsPrice > 0) {
            paidMessagesStarsPrice *= getMessagesCount();
        }

        final int chatActivityMode = parentFragment != null ? parentFragment.getChatMode() : -1;

        if (chatActivityMode == ChatActivity.MODE_WELCOME_MESSAGES) {
            messageEditText.setHintText(getString(R.string.WelcomeMessageEnter));
        } else if (chatActivityMode == ChatActivity.MODE_QUICK_REPLIES) {
            if (QuickRepliesController.GREETING.equalsIgnoreCase(parentFragment.quickReplyShortcut)) {
                messageEditText.setHintText(getString(R.string.BusinessGreetingEnter));
            } else if (QuickRepliesController.AWAY.equalsIgnoreCase(parentFragment.quickReplyShortcut)) {
                messageEditText.setHintText(getString(R.string.BusinessAwayEnter));
            } else {
                messageEditText.setHintText(getString(R.string.BusinessRepliesEnter));
            }
        } else if (isPostSuggestions) {
            final CharSequence hint = paidMessagesStarsPrice > 0 ?
                StarsIntroActivity.replaceStars(LocaleController.formatString(R.string.SuggestPostForStars, LocaleController.formatNumber((int) paidMessagesStarsPrice, ','), spans)):
                LocaleController.formatString(R.string.SuggestPostForFree);
            messageEditText.setHintText(hint);
            if (spans[0] != null) {
                spans[0].spaceScaleX = 0.9f;
            }
        } else if (isEditingBusinessLink()) {
            messageEditText.setHintText(getString(R.string.BusinessLinksEnter));
        } else if (replyingMessageObject != null && replyingMessageObject.messageOwner.reply_markup != null && !TextUtils.isEmpty(replyingMessageObject.messageOwner.reply_markup.placeholder)) {
            messageEditText.setHintText(replyingMessageObject.messageOwner.reply_markup.placeholder, animated);
        } else if (editingMessageObject != null) {
            messageEditText.setHintText(editingCaption ? getString(R.string.Caption) : getString(R.string.TypeMessage));
        } else if (paidMessagesStarsPrice > 0) {
            messageEditText.setHintText(StarsIntroActivity.replaceStars(LocaleController.formatString(R.string.TypeMessageForStars, LocaleController.formatNumber((int) paidMessagesStarsPrice, ',')), spans));
            if (spans[0] != null) {
                spans[0].spaceScaleX = 0.9f;
            }
        } else if (botKeyboardViewVisible && botButtonsMessageObject != null && botButtonsMessageObject.messageOwner.reply_markup != null && !TextUtils.isEmpty(botButtonsMessageObject.messageOwner.reply_markup.placeholder)) {
            messageEditText.setHintText(botButtonsMessageObject.messageOwner.reply_markup.placeholder, animated);
        } else if (parentFragment != null && parentFragment.isForumInViewAsMessagesMode()) {
            if (replyingTopMessage != null && replyingTopMessage.replyToForumTopic != null && replyingTopMessage.replyToForumTopic.title != null) {
                messageEditText.setHintText(LocaleController.formatString(R.string.TypeMessageIn, replyingTopMessage.replyToForumTopic.title), animated);
            } else {
                final TLRPC.TL_forumTopic topic = MessagesController.getInstance(currentAccount).getTopicsController().findTopic(parentFragment.getCurrentChat().id, 1);
                if (topic != null && topic.title != null) {
                    messageEditText.setHintText(LocaleController.formatString(R.string.TypeMessageIn, topic.title), animated);
                } else {
                    messageEditText.setHintText(getString(R.string.TypeMessage), animated);
                }
            }
        } else {
            boolean isChannel = false;
            boolean anonymously = false;
            if (DialogObject.isChatDialog(dialog_id)) {
                final TLRPC.Chat chat = accountInstance.getMessagesController().getChat(-dialog_id);
                final TLRPC.ChatFull chatFull = accountInstance.getMessagesController().getChatFull(-dialog_id);
                isChannel = ChatObject.isChannelAndNotMegaGroup(chat);
                anonymously = !isChannel && ChatObject.getSendAsPeerId(chat, chatFull) == -dialog_id;
            }
            if (anonymously) {
                messageEditText.setHintText(getString("SendAnonymously", R.string.SendAnonymously));
            } else {
                final TLRPC.User user = accountInstance.getMessagesController().getUser(dialog_id);
                if (user != null && user.bot_forum_view && !user.bot_forum_can_manage_topics && parentFragment != null && !parentFragment.isTopic) {
                    messageEditText.setHintText(getString(R.string.SendBotNoThread));
                } else  if (parentFragment != null && parentFragment.isThreadChat() && !parentFragment.isTopic) {
                    if (parentFragment.isReplyChatComment()) {
                        messageEditText.setHintText(getString(R.string.Comment));
                    } else {
                        messageEditText.setHintText(getString("Reply", R.string.Reply));
                    }
                } else if (isChannel) {
                    if (silent) {
                        messageEditText.setHintText(getString("ChannelSilentBroadcast", R.string.ChannelSilentBroadcast), animated);
                    } else {
                        messageEditText.setHintText(getString("ChannelBroadcast", R.string.ChannelBroadcast), animated);
                    }
                } else {
                    messageEditText.setHintText(getString(R.string.TypeMessage));
                }
            }
        }
    }

    public void setReplyingMessageObject(MessageObject messageObject, ChatActivity.ReplyQuote quote) {
        setReplyingMessageObject(messageObject, quote, null);
    }

    public void setReplyingMessageObject(MessageObject messageObject, ChatActivity.ReplyQuote quote, MessageObject replyingTopMessage) {
        boolean animated = parentFragment != null && parentFragment.isForumInViewAsMessagesMode() && this.replyingTopMessage != replyingTopMessage;
        if (messageObject != null) {
            if (botMessageObject == null && botButtonsMessageObject != replyingMessageObject) {
                botMessageObject = botButtonsMessageObject;
            }
            replyingMessageObject = messageObject;
            replyingQuote = quote;
            this.replyingTopMessage = replyingTopMessage;
            if (!(parentFragment != null && parentFragment.isTopic && parentFragment.getThreadMessage() == replyingMessageObject)) {
                setButtons(replyingMessageObject, true);
            }
        } else if (replyingMessageObject == botButtonsMessageObject) {
            replyingMessageObject = null;
            this.replyingTopMessage = null;
            replyingQuote = null;
            setButtons(botMessageObject, false);
            botMessageObject = null;
        } else {
            replyingMessageObject = null;
            replyingQuote = null;
            this.replyingTopMessage = null;
        }

        checkIsEphemeralMessage(true);

        TL_stories.StoryItem storyItem = delegate != null ? delegate.getReplyToStory() : null;
        MediaController.getInstance().setReplyingMessage(messageObject, getThreadMessage(), storyItem);
        updateFieldHint(animated);
    }

    public boolean isEphemeralMessageVisible() {
        return animatorEphemeralMessageVisibility.getValue();
    }

    private void checkIsEphemeralMessage(boolean animated) {
        final String text = getEditText() != null ? getEditText().toString() : null;
        final boolean isEphemeralVisible = dialog_id < 0 && isChat && editingMessageObject == null && (
            EphemeralMessagesHelper.getInstance(currentAccount).isEphemeralCommand(text, lastBotInfo)
                || replyingMessageObject != null && replyingMessageObject.isEphemeral()
        );

        final boolean changed = animatorEphemeralMessageVisibility.getValue() != isEphemeralVisible;
        animatorEphemeralMessageVisibility.setValue(isEphemeralVisible, animated);
        if (sendButton != null) {
            sendButton.hidePrice = isEphemeralVisible;
            sendButton.invalidate();
        }
        if (changed) {
            checkSendButton(animated);
        }
    }

    public void setWebPage(TLRPC.WebPage webPage, boolean searchWebPages) {
        messageWebPage = webPage;
        messageWebPageSearch = searchWebPages;
    }

    public boolean isMessageWebPageSearchEnabled() {
        return messageWebPageSearch;
    }

    private void hideRecordedAudioPanel(boolean wasSent) {
        if (recordPannelAnimation != null && recordPannelAnimation.isRunning()) {
            return;
        }
        if (newVoiceActive) {
            setNewVoiceIslands(false, true);
        }

        audioToSendPath = null;
        audioToSend = null;
        audioToSendMessageObject = null;
        videoToSendMessageObject = null;
        if (videoTimelineView != null) {
            videoTimelineView.destroy();
        }

        if (audioVideoSendButton != null) {
            audioVideoSendButton.setVisibility(View.VISIBLE);
        }

        if (wasSent) {
            if (attachButton != null) {
                attachButton.setAlpha(attachButtonAlpha = 0f);
                attachButton.setScaleX(0);
                attachButton.setScaleY(0);
            }

            emojiButtonAlpha = 0;
            emojiButtonScale = 0;
            updateEmojiButtonParams();

            recordPannelAnimation = new AnimatorSet();
            ArrayList<Animator> animators = new ArrayList<>();
            animators.add(ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_ALPHA, emojiButtonRestricted ? 0.5f : 1.0f));
            animators.add(ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_SCALE, 1.0f));
            animators.add(ObjectAnimator.ofFloat(recordDeleteImageView, View.ALPHA, 0.0f));
            animators.add(ObjectAnimator.ofFloat(recordDeleteImageView, View.SCALE_X, 0.0f));
            animators.add(ObjectAnimator.ofFloat(recordDeleteImageView, View.SCALE_Y, 0.0f));

            animators.add(ObjectAnimator.ofFloat(recordedAudioPanel, View.ALPHA, 0.0f));
            if (attachButton != null) {
                if (attachButtonAnimator != null) {
                    attachButtonAnimator.cancel();
                    attachButtonAnimator = null;
                }
                animators.add(ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = 1.0f));
                animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_X, 1.0f));
                animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, 1.0f));
            }
            animators.add(ObjectAnimator.ofFloat(messageEditText, View.ALPHA, 1f));
            animators.add(ObjectAnimator.ofFloat(messageEditText, MESSAGE_TEXT_TRANSLATION_X, 0));
            if (controlsView != null) {
                animators.add(ObjectAnimator.ofFloat(controlsView, View.ALPHA, 0));
                controlsView.hideHintView();
            }
            recordPannelAnimation.playTogether(animators);

            if (botCommandsMenuButton != null) {
                botCommandsMenuButton.setAlpha(0f);
                botCommandsMenuButton.setScaleY(0);
                botCommandsMenuButton.setScaleX(0);

                recordPannelAnimation.playTogether(
                        ObjectAnimator.ofFloat(botCommandsMenuButton, View.ALPHA, 1.0f),
                        ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_X, 1.0f),
                        ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_Y, 1.0f)
                );
            }
            recordPannelAnimation.setDuration(150);
            recordPannelAnimation.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (recordedAudioPanel != null) {
                        recordedAudioPanel.setVisibility(GONE);
                    }
                    resetNewVoice();
                    if (messageEditText != null) {
                        messageEditText.requestFocus();
                    }
                    isRecordingStateChanged();
                }
            });

        } else {
            final boolean vacuumed = newVoiceDeleteVacuumed;
            if (recordDeleteImageView != null && !vacuumed) {
                recordDeleteImageView.playAnimation();
            }
            AnimatorSet exitAnimation = new AnimatorSet();

            ArrayList<Animator> animators = new ArrayList<>();
            if (isInVideoMode()) {
                animators.add(ObjectAnimator.ofFloat(videoTimelineView, View.ALPHA, 0.0f));
                animators.add(ObjectAnimator.ofFloat(videoTimelineView, View.TRANSLATION_X, -dp(20)));
                animators.add(ObjectAnimator.ofFloat(messageEditText, MESSAGE_TEXT_TRANSLATION_X, 0));
                if (controlsView != null) {
                    animators.add(ObjectAnimator.ofFloat(controlsView, View.ALPHA, 0.0f));
                    controlsView.hideHintView();
                }
                exitAnimation.playTogether(animators);
                if (emojiButtonPaddingAlpha == 1f) {
                    exitAnimation.playTogether(ObjectAnimator.ofFloat(messageEditText, View.ALPHA, 1f));
                } else {
                    ObjectAnimator messageEditTextAniamtor = ObjectAnimator.ofFloat(messageEditText, View.ALPHA, 1);
                    messageEditTextAniamtor.setStartDelay(750);
                    messageEditTextAniamtor.setDuration(200);
                    exitAnimation.playTogether(messageEditTextAniamtor);
                }
            } else {
                if (messageEditText != null && emojiButtonPaddingAlpha == 1f && !vacuumed) {
                    messageEditText.setAlpha(1f);
                    messageTextTranslationX = 0;
                    updateMessageTextParams();
                } else {
                    messageTextTranslationX = 0;
                    updateMessageTextParams();
                    if (vacuumed && messageEditText != null) {
                        messageEditText.setAlpha(0f);
                    }
                    ObjectAnimator messageEditTextAniamtor = ObjectAnimator.ofFloat(messageEditText, View.ALPHA, 1);
                    // [DICTATION] dust: the placeholder fades in as the grains clear the field (they stream left into the bin)
                    messageEditTextAniamtor.setStartDelay(vacuumed ? 600 : 750);
                    messageEditTextAniamtor.setDuration(vacuumed ? 360 : 200);
                    if (vacuumed) messageEditTextAniamtor.setInterpolator(CubicBezierInterpolator.EASE_OUT);
                    exitAnimation.playTogether(messageEditTextAniamtor);
                }
                if (!vacuumed) {
                    animators.add(ObjectAnimator.ofFloat(audioTimelineView, View.ALPHA, 0.0f));
                    animators.add(ObjectAnimator.ofFloat(audioTimelineView, View.TRANSLATION_X, -dp(20)));
                }
//                animators.add(ObjectAnimator.ofFloat(recordedAudioSeekBar, View.ALPHA, 0.0f));
//                animators.add(ObjectAnimator.ofFloat(recordedAudioPlayButton, View.ALPHA, 0.0f));
//                animators.add(ObjectAnimator.ofFloat(recordedAudioBackground, View.ALPHA, 0.0f));
//                animators.add(ObjectAnimator.ofFloat(recordedAudioTimeTextView, View.ALPHA, 0.0f));
//                animators.add(ObjectAnimator.ofFloat(recordedAudioSeekBar, View.TRANSLATION_X, -dp(20)));
//                animators.add(ObjectAnimator.ofFloat(recordedAudioPlayButton, View.TRANSLATION_X, -dp(20)));
//                animators.add(ObjectAnimator.ofFloat(recordedAudioBackground, View.TRANSLATION_X, -dp(20)));
//                animators.add(ObjectAnimator.ofFloat(recordedAudioTimeTextView, View.TRANSLATION_X, -dp(20)));
                if (controlsView != null) {
                    animators.add(ObjectAnimator.ofFloat(controlsView, View.ALPHA, 0));
                    controlsView.hideHintView();
                }
                exitAnimation.playTogether(animators);
            }
            exitAnimation.setDuration(200);

            AnimatorSet attachIconAnimator;
            if (attachButton != null) {
                if (attachButtonAnimator != null) {
                    attachButtonAnimator.cancel();
                    attachButtonAnimator = null;
                }
                attachButton.setAlpha(attachButtonAlpha = 0f);
                attachButton.setScaleX(0);
                attachButton.setScaleY(0);

                attachIconAnimator = new AnimatorSet();
                attachIconAnimator.playTogether(
                        ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = 1.0f),
                        ObjectAnimator.ofFloat(attachButton, View.SCALE_X, 1.0f),
                        ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, 1.0f)
                );
                attachIconAnimator.setDuration(150);
            } else {
                attachIconAnimator = null;
            }

            emojiButtonAlpha = 0;
            emojiButtonScale = vacuumed ? 0.6f : 0f; // [DICTATION] dust discard: the smiley grows from 60 %, not from a dot
            updateEmojiButtonParams();

            AnimatorSet iconsEndAnimator = new AnimatorSet();

            // [DICTATION] dust discard: one cross-morph trash → smiley in place (trash 1 → 0.6 + fade, smiley 0.6 → 1 +
            // fade, same frames, one curve) — no red lid animation, no shrink to a dot
            final float trashTo = vacuumed ? 0.6f : 0.0f;
            iconsEndAnimator.playTogether(
                    ObjectAnimator.ofFloat(recordDeleteImageView, View.ALPHA, 0.0f),
                    ObjectAnimator.ofFloat(recordDeleteImageView, View.SCALE_X, trashTo),
                    ObjectAnimator.ofFloat(recordDeleteImageView, View.SCALE_Y, trashTo),

                    ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_ALPHA, emojiButtonRestricted ? 0.5f : 1.0f),
                    ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_SCALE, 1.0f)
            );

            if (botCommandsMenuButton != null) {
                botCommandsMenuButton.setAlpha(0f);
                botCommandsMenuButton.setScaleY(0);
                botCommandsMenuButton.setScaleX(0);

                iconsEndAnimator.playTogether(
                        ObjectAnimator.ofFloat(botCommandsMenuButton, View.ALPHA, 1.0f),
                        ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_X, 1.0f),
                        ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_Y, 1.0f)
                );
            }

            iconsEndAnimator.setDuration(vacuumed ? 220 : 150);
            if (vacuumed) iconsEndAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT);
            iconsEndAnimator.setStartDelay(vacuumed ? 1040 : 600); // [DICTATION] only after the last grain has entered the bin

            recordPannelAnimation = new AnimatorSet();
            if (attachIconAnimator != null) {
                recordPannelAnimation.playTogether(
                        exitAnimation,
                        attachIconAnimator,
                        iconsEndAnimator
                );
            } else {
                recordPannelAnimation.playTogether(
                        exitAnimation,
                        iconsEndAnimator
                );
            }

            recordPannelAnimation.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (audioTimelineView != null && audioTimelineView.isVacuuming()) {
                        // let the last pieces land before the panel goes away
                        pendingAfterVacuum = () -> onAnimationEnd(animation);
                        return;
                    }
                    if (videoTimelineView != null) {
                        videoTimelineView.setVisibility(GONE);
                    }
                    if (audioTimelineView != null) {
                        audioTimelineView.setVisibility(GONE);
                    }
//                    if (recordedAudioSeekBar != null) {
//                        recordedAudioSeekBar.setVisibility(GONE);
//                    }
//                    if (recordedAudioPlayButton != null) {
//                        recordedAudioPlayButton.setVisibility(GONE);
//                    }
//                    if (recordedAudioBackground != null) {
//                        recordedAudioBackground.setVisibility(GONE);
//                    }
//                    if (recordedAudioTimeTextView != null) {
//                        recordedAudioTimeTextView.setVisibility(GONE);
//                    }
                    transformToSeekbar = 0;
                    isRecordingStateChanged();
                    hideRecordedAudioPanelInternal();
                    if (recordCircle != null) {
                        recordCircle.setSendButtonInvisible();
                    }
                }
            });
        }
        if (recordPannelAnimation != null) {
            recordPannelAnimation.start();
        }
        if (controlsView != null) {
            controlsView.invalidate();
        }
    }

    private void hideRecordedAudioPanelInternal() {
        resetNewVoice();
        audioToSendPath = null;
        audioToSend = null;
        audioToSendMessageObject = null;
        videoToSendMessageObject = null;
        if (videoTimelineView != null) {
            videoTimelineView.destroy();
        }
        if (audioTimelineView != null) {
            audioTimelineView.setAlpha(1f);
            audioTimelineView.setTranslationX(0);
        }
//        if (recordedAudioSeekBar != null) {
//            recordedAudioSeekBar.setAlpha(1f);
//            recordedAudioSeekBar.setTranslationX(0);
//        }
//        if (recordedAudioPlayButton != null) {
//            recordedAudioPlayButton.setAlpha(1f);
//            recordedAudioPlayButton.setTranslationX(0);
//        }
//        if (recordedAudioBackground != null) {
//            recordedAudioBackground.setAlpha(1f);
//            recordedAudioBackground.setTranslationX(0);
//        }
//        if (recordedAudioTimeTextView != null) {
//            recordedAudioTimeTextView.setAlpha(1f);
//            recordedAudioTimeTextView.setTranslationX(0);
//        }
        if (videoTimelineView != null) {
            videoTimelineView.setAlpha(1f);
            videoTimelineView.setTranslationX(0);
        }
        if (messageEditText != null) {
            messageEditText.setAlpha(1f);
            messageTextTranslationX = 0;
            updateMessageTextParams();
            messageEditText.requestFocus();
        }
        if (recordedAudioPanel != null) {
            recordedAudioPanel.setVisibility(GONE);
        }
        isRecordingStateChanged();
    }

    public boolean sendMessage() {
        if (dictation != null && dictation.isBusy()) {
            return false; // [DICTATION] Enhance / style in progress: never send the old text
        }
        if (aiAlwaysIntercept()) {
            return true; // [AI-ALWAYS] rewritten first, sent automatically afterwards
        }
        if (richDraftActive && !UserConfig.getInstance(currentAccount).isPremium()) {
            RichEditor.openConversionSheet(getContext(), this::openRichEditorWithoutFormatting, () -> {
                if (parentFragment != null) {
                    parentFragment.showDialog(new PremiumFeatureBottomSheet(parentFragment, PremiumPreviewFragment.PREMIUM_FEATURE_RICH_EDITOR, true));
                }
            }, resourcesProvider);
            return true;
        }
        if (isInScheduleMode()) {
            AlertsCreator.createScheduleDatePickerDialog(parentActivity, parentFragment.getDialogId(), new AlertsCreator.ScheduleDatePickerDelegate() {
                @Override
                public void didSelectDate(boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
                    final boolean shownDialog = sendMessageInternal(notify, scheduleDate, scheduleRepeatPeriod, 0, true);
                    if (messageSendPreview != null) {
                        messageSendPreview.dismiss(!shownDialog);
                        messageSendPreview = null;
                    }
                }
            }, resourcesProvider);
            return true;
        } else {
            return sendMessageInternal(true, 0, 0, 0, true);
        }
    }

    protected boolean sendMessageInternal(boolean notify, int scheduleDate, int scheduleRepeatPeriod, long payStars, boolean allowConfirm) {
        final boolean allowConfirmFinal = allowConfirm && !animatorEphemeralMessageVisibility.getValue();

        final Runnable send = () -> {
            if (slowModeTimer == Integer.MAX_VALUE && !isInScheduleMode()) {
                if (delegate != null) {
                    delegate.scrollToSendingMessage();
                }
                return;
            }
            if (parentFragment != null) {
                TLRPC.Chat chat = parentFragment.getCurrentChat();
                TLRPC.User user = parentFragment.getCurrentUser();
                if (user != null || ChatObject.isChannel(chat) && chat.megagroup || !ChatObject.isChannel(chat)) {
                    MessagesController.getNotificationsSettings(currentAccount).edit().putBoolean("silent_" + dialog_id, !notify).commit();
                }
            }
            if (stickersExpanded) {
                setStickersExpanded(false, true, false);
                if (searchingType != 0 && emojiView != null) {
                    emojiView.closeSearch(false);
                    emojiView.hideSearchKeyboard();
                }
            }
            if (allowConfirmFinal && showConfirmAlert(() -> {
                sendMessageInternal(notify, scheduleDate, scheduleRepeatPeriod, payStars, false);
            })) {
                return;
            }
            dismissSendPreviewSent = true;
            if (videoToSendMessageObject != null) {
                delegate.needStartRecordVideo(4, notify, scheduleDate, 0, voiceOnce ? 0x7FFFFFFF : 0, effectId, payStars);
                sendButton.setEffect(effectId = 0);
                hideRecordedAudioPanel(true);
                checkSendButton(true);
                AndroidUtilities.runOnUIThread(() -> {
                    if (recordCircle != null) {
                        recordCircle.setSendButtonInvisible();
                    }
                }, 100);
                millisecondsRecorded = 0;
                return;
            } else if (audioToSend != null && newVoiceActive && voiceTextMode) {
                sendVoiceAsText(notify, scheduleDate, scheduleRepeatPeriod, payStars);
                return;
            } else if (audioToSend != null) {
                MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
                if (playing != null && playing == audioToSendMessageObject) {
                    MediaController.getInstance().cleanupPlayer(true, true);
                }
                MediaController.getInstance().cleanRecording(false);
                MediaDataController.getInstance(currentAccount).pushDraftVoiceMessage(dialog_id, parentFragment != null && parentFragment.isTopic ? parentFragment.getTopicId() : 0, null);
                if (audioTimelineView != null && audioTimelineView.needsCut()) {
                    audioTimelineView.setPlaying(false);
                    final String newAudioToSendPath = audioToSendPath + ".ogg";
                    if (MediaController.cropOpusFile(audioToSendPath, newAudioToSendPath, audioTimelineView.getAudioLeftMs(), audioTimelineView.getAudioRightMs())) {
                        try {
                            new File(audioToSendPath).delete();
                        } catch (Exception e) {
                            FileLog.e(e);
                        }
                        try {
                            new File(newAudioToSendPath).renameTo(new File(audioToSendPath));
                        } catch (Exception e) {
                            FileLog.e(e);
                        }
                        for (int a = 0; a < audioToSend.attributes.size(); a++) {
                            TLRPC.DocumentAttribute attribute = audioToSend.attributes.get(a);
                            if (attribute instanceof TLRPC.TL_documentAttributeAudio) {
                                attribute.waveform = MediaController.getWaveform(audioToSendPath);
                                attribute.duration = audioTimelineView.getNewDuration();
                                break;
                            }
                        }
                    }
                }
                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(audioToSend, null, audioToSendPath, dialog_id, replyingMessageObject, getThreadMessage(), null, null, null, null, notify, scheduleDate, 0, voiceOnce ? 0x7FFFFFFF : 0, null, null, false);
                params.sendMessageChatArguments = parentFragment != null ? parentFragment.getMessageChatSendParams() : null;
                params.effect_id = effectId;
                params.payStars = payStars;
                params.monoForumPeer = getSendMonoForumPeerId();
                params.suggestionParams = getSendMessageSuggestionParams();
                sendButton.setEffect(effectId = 0);
                if (!delegate.hasForwardingMessages()) {
                    MessageObject.SendAnimationData sendAnimationData = new MessageObject.SendAnimationData();
                    sendAnimationData.fromPreview = System.currentTimeMillis() - sentFromPreview < 200;
                    params.sendAnimationData = sendAnimationData;
                }
                applyStoryToSendMessageParams(params);
                SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
                if (delegate != null) {
                    delegate.onMessageSend(null, notify, scheduleDate, scheduleRepeatPeriod, payStars);
                }
                hideRecordedAudioPanel(true);
                checkSendButton(true);
                AndroidUtilities.runOnUIThread(() -> {
                    if (recordCircle != null) {
                        recordCircle.setSendButtonInvisible();
                    }
                }, 100);
                millisecondsRecorded = 0;
                return;
            } else if (richDraftActive && richDraftMessage != null) {
                sendRichDraft(notify, scheduleDate, scheduleRepeatPeriod, payStars);
                return;
            }
            CharSequence message = messageEditText == null ? "" : messageEditText.getTextToUse();
            if (parentFragment != null) {
                TLRPC.Chat chat = parentFragment.getCurrentChat();
                if (chat != null && chat.slowmode_enabled && !ChatObject.hasAdminRights(chat)) {
                    if (message.length() > accountInstance.getMessagesController().getMaxMessageLength()) {
                        AlertsCreator.showSimpleAlert(parentFragment, getString("Slowmode", R.string.Slowmode), getString("SlowmodeSendErrorTooLong", R.string.SlowmodeSendErrorTooLong), resourcesProvider);
                        return;
                    } else if (forceShowSendButton && message.length() > 0) {
                        AlertsCreator.showSimpleAlert(parentFragment, getString("Slowmode", R.string.Slowmode), getString("SlowmodeSendError", R.string.SlowmodeSendError), resourcesProvider);
                        return;
                    }
                }
            }
            if (checkPremiumAnimatedEmoji(currentAccount, dialog_id, parentFragment, null, message)) {
                return;
            }
            if (processSendingText(message, notify, scheduleDate, scheduleRepeatPeriod, payStars)) {
                if (delegate.hasForwardingMessages() || (scheduleDate != 0 && !isInScheduleMode()) || isInScheduleMode()) {
                    if (messageEditText != null) {
                        messageEditText.setText("");
                    }
                    if (delegate != null) {
                        delegate.onMessageSend(message, notify, scheduleDate, scheduleRepeatPeriod, payStars);
                    }
                } else {
                    messageTransitionIsRunning = false;
                    AndroidUtilities.runOnUIThread(moveToSendStateRunnable = () -> {
                        moveToSendStateRunnable = null;
                        hideTopView(true);
                        if (messageEditText != null) {
                            messageEditText.setText("");
                        }
                        if (delegate != null) {
                            delegate.onMessageSend(message, notify, scheduleDate, scheduleRepeatPeriod, payStars);
                        }
                    }, 200);
                }
                lastTypingTimeSend = 0;
            } else if (forceShowSendButton) {
                if (delegate != null) {
                    delegate.onMessageSend(null, notify, scheduleDate, scheduleRepeatPeriod, payStars);
                }
            }
            updateSendButtonPaid();
        };
        if (allowConfirmFinal) {
            boolean alertShown = AlertsCreator.ensurePaidMessageConfirmation(currentAccount, dialog_id, getMessagesCount(), starsPrice -> sendMessageInternal(notify, scheduleDate, scheduleRepeatPeriod, starsPrice, false), payStars);
            if (alertShown && sendButtonVisible) {
                if (isInVideoMode()) {
                    if (delegate.isVideoRecordingPaused())
                        return alertShown;
                    if (slideText != null) {
                        slideText.setEnabled(false);
                    }
                    delegate.toggleVideoRecordingPause();
                } else {
                    if (MediaController.getInstance().isRecordingPaused())
                        return alertShown;
                    if (sendButtonVisible) {
                        calledRecordRunnable = true;
                    }
                    MediaController.getInstance().toggleRecordingPause(voiceOnce);
                    delegate.needStartRecordAudio(0);
                    if (slideText != null) {
                        slideText.setEnabled(false);
                    }
                }
            }
            return alertShown;
        } else {
            send.run();
            return false;
        }
    }

    protected boolean showConfirmAlert(Runnable onConfirmed) {
        return false;
    }

    public static boolean checkPremiumAnimatedEmoji(int currentAccount, long dialogId, BaseFragment parentFragment, FrameLayout container, CharSequence message) {
        if (message == null || parentFragment == null) {
            return false;
        }
        final boolean isPremium = UserConfig.getInstance(currentAccount).isPremium();
        if (!isPremium && UserConfig.getInstance(currentAccount).getClientUserId() != dialogId && message instanceof Spanned) {
            AnimatedEmojiSpan[] animatedEmojis = ((Spanned) message).getSpans(0, message.length(), AnimatedEmojiSpan.class);
            if (animatedEmojis != null) {
                for (int i = 0; i < animatedEmojis.length; ++i) {
                    if (animatedEmojis[i] != null) {
                        TLRPC.Document emoji = animatedEmojis[i].document;
                        if (emoji == null) {
                            emoji = AnimatedEmojiDrawable.findDocument(currentAccount, animatedEmojis[i].getDocumentId());
                        }
                        long documentId = animatedEmojis[i].getDocumentId();
                        if (emoji == null) {
                            ArrayList<TLRPC.TL_messages_stickerSet> sets1 = MediaDataController.getInstance(currentAccount).getStickerSets(MediaDataController.TYPE_EMOJIPACKS);
                            for (TLRPC.TL_messages_stickerSet set : sets1) {
                                if (set != null && set.documents != null && !set.documents.isEmpty()) {
                                    for (TLRPC.Document document : set.documents) {
                                        if (document.id == documentId) {
                                            emoji = document;
                                            break;
                                        }
                                    }
                                }
                                if (emoji != null) {
                                    break;
                                }
                            }
                        }
                        if (emoji == null) {
                            ArrayList<TLRPC.StickerSetCovered> sets2 = MediaDataController.getInstance(currentAccount).getFeaturedEmojiSets();
                            for (TLRPC.StickerSetCovered set : sets2) {
                                if (set != null && set.covers != null && !set.covers.isEmpty()) {
                                    for (TLRPC.Document document : set.covers) {
                                        if (document.id == documentId) {
                                            emoji = document;
                                            break;
                                        }
                                    }
                                }
                                if (emoji != null) {
                                    break;
                                }
                                ArrayList<TLRPC.Document> documents = null;
                                if (set instanceof TLRPC.TL_stickerSetFullCovered) {
                                    documents = ((TLRPC.TL_stickerSetFullCovered) set).documents;
                                } else if (set instanceof TLRPC.TL_stickerSetNoCovered && set.set != null) {
                                    TLRPC.TL_inputStickerSetID inputStickerSetID = new TLRPC.TL_inputStickerSetID();
                                    inputStickerSetID.id = set.set.id;
                                    TLRPC.TL_messages_stickerSet fullSet = MediaDataController.getInstance(currentAccount).getStickerSet(inputStickerSetID, true);
                                    if (fullSet != null && fullSet.documents != null) {
                                        documents = fullSet.documents;
                                    }
                                }
                                if (documents != null && !documents.isEmpty()) {
                                    for (TLRPC.Document document : documents) {
                                        if (document.id == documentId) {
                                            emoji = document;
                                            break;
                                        }
                                    }
                                }
                                if (emoji != null) {
                                    break;
                                }
                            }
                        }

                        if (emoji != null) {
                            TLRPC.ChatFull chatFull = MessagesController.getInstance(currentAccount).getChatFull(-dialogId);
                            if (chatFull != null && chatFull.emojiset != null) {
                                TLRPC.TL_messages_stickerSet stickerSet = MediaDataController.getInstance(currentAccount).getGroupStickerSetById(chatFull.emojiset);
                                if (stickerSet != null) {
                                    for (TLRPC.Document document : stickerSet.documents) {
                                        if (document.id == documentId) {
                                            return false;
                                        }
                                    }
                                }
                            }
                        }

                        if (emoji == null || !MessageObject.isFreeEmoji(emoji)) {
                            BulletinFactory.of(parentFragment)
                                .createEmojiBulletin(
                                    emoji,
                                    AndroidUtilities.replaceTags(getString("UnlockPremiumEmojiHint", R.string.UnlockPremiumEmojiHint)),
                                    getString("PremiumMore", R.string.PremiumMore),
                                    () -> {
                                        if (parentFragment != null) {
                                            new PremiumFeatureBottomSheet(parentFragment, PremiumPreviewFragment.PREMIUM_FEATURE_ANIMATED_EMOJI, false).show();
                                        } else if (parentFragment.getContext() instanceof LaunchActivity) {
                                            ((LaunchActivity) parentFragment.getContext()).presentFragment(new PremiumPreviewFragment(null));
                                        }
                                    }
                                ).show();
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private void showCaptionLimitBulletin() {
        if (parentFragment == null || !ChatObject.isChannelAndNotMegaGroup(parentFragment.getCurrentChat())) {
            return;
        }
        BulletinFactory.of(parentFragment).createCaptionLimitBulletin(MessagesController.getInstance(currentAccount).captionLengthLimitPremium, () -> {
            if (parentFragment != null) {
                parentFragment.presentFragment(new PremiumPreviewFragment("caption_limit"));
            }
        }).show();
    }

    private static class BusinessLinkPresetMessage {
        public String text;
        public ArrayList<TLRPC.MessageEntity> entities;
    }

    private BusinessLinkPresetMessage calculateBusinessLinkPresetMessage() {
        CharSequence text = messageEditText == null ? "" : messageEditText.getTextToUse();
        text = AndroidUtilities.getTrimmedString(text);

        CharSequence[] message = new CharSequence[]{text};
        ArrayList<TLRPC.MessageEntity> entities = MediaDataController.getInstance(currentAccount).getEntities(message, true);
        text = message[0];
        for (int a = 0, N = entities.size(); a < N; a++) {
            TLRPC.MessageEntity entity = entities.get(a);
            if (entity.offset + entity.length > text.length()) {
                entity.length = text.length() - entity.offset;
            }
        }

        BusinessLinkPresetMessage presetMessage = new BusinessLinkPresetMessage();
        presetMessage.text = text.toString();
        presetMessage.entities = entities;
        return presetMessage;
    }

    public boolean businessLinkHasChanges() {
        BusinessLinkPresetMessage currentMessage = calculateBusinessLinkPresetMessage();
        if (!TextUtils.equals(currentMessage.text, lastSavedBusinessLinkMessage.text)) {
            return true;
        }

        if (!MediaDataController.entitiesEqual(lastSavedBusinessLinkMessage.entities, currentMessage.entities)) {
            return true;
        }

        return false;
    }

    private void saveBusinessLink() {
        if (!isEditingBusinessLink()) {
            return;
        }

        if (currentLimit - codePointCount < 0) {
            if (captionLimitView != null) {
                AndroidUtilities.shakeViewSpring(captionLimitView, 3.5f);
                try {
                    captionLimitView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                } catch (Exception ignored) {
                }
            }
            return;
        }

        BusinessLinkPresetMessage message = calculateBusinessLinkPresetMessage();
        lastSavedBusinessLinkMessage = message;
        BusinessLinksController.getInstance(currentAccount).editLinkMessage(editingBusinessLink.link, message.text, message.entities, () -> {
            BulletinFactory.of(parentFragment).createSuccessBulletin(getString(R.string.BusinessLinkSaved)).show();
        });
    }

    public void doneEditingMessage() {
        if (editingMessageObject == null) {
            return;
        }

        if (editingMessageObject.needResendWhenEdit() && !ChatObject.canManageMonoForum(currentAccount, editingMessageObject.getDialogId())) {
            final MessageSuggestionParams params = parentFragment != null && parentFragment.messageSuggestionParams != null ?
                parentFragment.messageSuggestionParams : MessageSuggestionParams.of(editingMessageObject.messageOwner.suggested_post);

            if (!StarsController.isEnoughAmount(currentAccount, params.amount)) {
                if (parentFragment != null) {
                    parentFragment.showSuggestionOfferForEditMessage(params);
                }

                return;
            }
        }

        if (currentLimit - codePointCount < 0) {
            if (captionLimitView != null) {
                AndroidUtilities.shakeViewSpring(captionLimitView, 3.5f);
                try {
                    captionLimitView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                } catch (Exception ignored) {}
            }

            if (!MessagesController.getInstance(currentAccount).premiumFeaturesBlocked() && MessagesController.getInstance(currentAccount).captionLengthLimitPremium > codePointCount) {
                showCaptionLimitBulletin();
            }
            return;
        }
        if (searchingType != 0) {
            setSearchingTypeInternal(0, true);
            emojiView.closeSearch(false);

            if (stickersExpanded) {
                setStickersExpanded(false, true, false);
                waitingForKeyboardOpenAfterAnimation = true;
                AndroidUtilities.runOnUIThread(() -> {
                    waitingForKeyboardOpenAfterAnimation = false;
                    openKeyboardInternal();
                }, 200);
            }
        }
        CharSequence text = messageEditText == null ? "" : messageEditText.getTextToUse();
        if (editingMessageObject == null || editingMessageObject.type != MessageObject.TYPE_EMOJIS) {
            text = AndroidUtilities.getTrimmedString(text);
        }
        CharSequence[] message = new CharSequence[]{text};
        if (TextUtils.isEmpty(message[0]) && (editingMessageObject.messageOwner.media instanceof TLRPC.TL_messageMediaWebPage || editingMessageObject.messageOwner.media instanceof TLRPC.TL_messageMediaEmpty || editingMessageObject.messageOwner.media == null)) {
            AndroidUtilities.shakeViewSpring(messageEditText, -3);
            BotWebViewVibrationEffect.APP_ERROR.vibrate();
            return;
        }
        ArrayList<TLRPC.MessageEntity> entities = MediaDataController.getInstance(currentAccount).getEntities(message, supportsSendingNewEntities());
        if (!TextUtils.equals(message[0], editingMessageObject.messageText) || entities != null && !entities.isEmpty() || !editingMessageObject.messageOwner.entities.isEmpty() || editingMessageObject.messageOwner.media instanceof TLRPC.TL_messageMediaWebPage) {
            editingMessageObject.editingMessage = message[0];
            editingMessageObject.editingMessageEntities = entities;
            editingMessageObject.editingMessageSearchWebPage = messageWebPageSearch;
            if (parentFragment != null && parentFragment.getCurrentChat() != null && (editingMessageObject.type == MessageObject.TYPE_TEXT || editingMessageObject.type == MessageObject.TYPE_EMOJIS) && !ChatObject.canSendEmbed(parentFragment.getCurrentChat())) {
                editingMessageObject.editingMessageSearchWebPage = false;
                editingMessageObject.messageOwner.flags &=~ 512;
                editingMessageObject.messageOwner.media = null;
            } else if (parentFragment != null && parentFragment.messagePreviewParams != null) {
                if (parentFragment.foundWebPage instanceof TLRPC.TL_webPagePending) {
                    editingMessageObject.editingMessageSearchWebPage = false;
                    if (editingMessageObject.type == MessageObject.TYPE_TEXT || editingMessageObject.type == MessageObject.TYPE_EMOJIS) {
                        editingMessageObject.messageOwner.media = new TLRPC.TL_messageMediaEmpty();
                        editingMessageObject.messageOwner.flags |= 512;
                    }
                } else if (parentFragment.messagePreviewParams.webpage != null) {
                    editingMessageObject.editingMessageSearchWebPage = false;
                    editingMessageObject.messageOwner.flags |= 512;
                    editingMessageObject.messageOwner.media = new TLRPC.TL_messageMediaWebPage();
                    editingMessageObject.messageOwner.media.webpage = parentFragment.messagePreviewParams.webpage;
                } else {
                    editingMessageObject.editingMessageSearchWebPage = false;
                    if (editingMessageObject.type == MessageObject.TYPE_TEXT || editingMessageObject.type == MessageObject.TYPE_EMOJIS) {
                        editingMessageObject.messageOwner.flags |= 512;
                        editingMessageObject.messageOwner.media = new TLRPC.TL_messageMediaEmpty();
                    }
                }
                editingMessageObject.messageOwner.invert_media = parentFragment.messagePreviewParams.webpageTop;
                if (parentFragment.messagePreviewParams.hasMedia && editingMessageObject.messageOwner.media instanceof TLRPC.TL_messageMediaWebPage) {
                    editingMessageObject.messageOwner.media.force_small_media = parentFragment.messagePreviewParams.webpageSmall;
                    editingMessageObject.messageOwner.media.force_large_media = !parentFragment.messagePreviewParams.webpageSmall;
                }
            } else {
                editingMessageObject.editingMessageSearchWebPage = false;
                if (editingMessageObject.type == MessageObject.TYPE_TEXT || editingMessageObject.type == MessageObject.TYPE_EMOJIS) {
                    editingMessageObject.messageOwner.flags |= 512;
                    editingMessageObject.messageOwner.media = new TLRPC.TL_messageMediaEmpty();
                }
            }


            if (editingMessageObject.needResendWhenEdit()) {
                SendMessagesHelper.SendMessageParams sendMessageParams = SendMessagesHelper.SendMessageParams.of(
                    editingMessageObject.editingMessage.toString(),
                    editingMessageObject.getDialogId()
                );

                sendMessageParams.suggestionParams = parentFragment != null && parentFragment.messageSuggestionParams != null ?
                        parentFragment.messageSuggestionParams : MessageSuggestionParams.of(editingMessageObject.messageOwner.suggested_post);
                sendMessageParams.monoForumPeer = DialogObject.getPeerDialogId(editingMessageObject.messageOwner.saved_peer_id);
                sendMessageParams.hasMediaSpoilers = editingMessageObject.hasMediaSpoilers();
                sendMessageParams.replyToMsg = editingMessageObject;
                sendMessageParams.parentObject = editingMessageObject;

                if (editingMessageObject.getDocument() instanceof TLRPC.TL_document) {
                    sendMessageParams.document = (TLRPC.TL_document) editingMessageObject.getDocument();
                    sendMessageParams.caption = sendMessageParams.message;
                    sendMessageParams.message = null;
                } else if (editingMessageObject.messageOwner.media != null && !(editingMessageObject.messageOwner.media instanceof TLRPC.TL_messageMediaEmpty)) {
                    if (editingMessageObject.messageOwner.media.photo instanceof TLRPC.TL_photo) {
                        sendMessageParams.photo = (TLRPC.TL_photo) editingMessageObject.messageOwner.media.photo;
                    } else {
                        sendMessageParams.location = editingMessageObject.messageOwner.media;
                    }

                    sendMessageParams.caption = sendMessageParams.message;
                    sendMessageParams.message = null;
                }

                SendMessagesHelper.getInstance(currentAccount).sendMessage(sendMessageParams);
            } else {
                SendMessagesHelper.getInstance(currentAccount).editMessage(editingMessageObject, null, null, null, null, null, null, false, editingMessageObject.hasMediaSpoilers(), null);
            }
        }
        setEditingMessageObject(null, null, false);
    }

    public boolean processSendingText(CharSequence text, boolean notify, int scheduleDate, int scheduleRepeatPeriod, long payStars) {
        if (replyingQuote != null && parentFragment != null && replyingQuote.outdated) {
            parentFragment.showQuoteMessageUpdate();
            return false;
        }
        int[] emojiOnly = new int[1];
        Emoji.parseEmojis(text, emojiOnly);
        boolean hasOnlyEmoji = emojiOnly[0] > 0;
        if (!hasOnlyEmoji) {
            text = AndroidUtilities.getTrimmedString(text);
        }
        boolean supportsNewEntities = supportsSendingNewEntities();
        int maxLength = accountInstance.getMessagesController().getMaxMessageLength();
        if (text.length() != 0) {
            if (delegate != null && parentFragment != null && (scheduleDate != 0) == parentFragment.isInScheduleMode()) {
                delegate.prepareMessageSending();
            }
            int end;
            int start = 0;
            do {
                int whitespaceIndex = -1;
                int dotIndex = -1;
                int tabIndex = -1;
                int enterIndex = -1;
                if (text.length() > start + maxLength) {
                    int i = start + maxLength - 1;
                    int k = 0;
                    while (i > start && k < 300) {
                        char c = text.charAt(i);
                        char c2 = i > 0 ? text.charAt(i - 1) : ' ';
                        if (c == '\n' && c2 == '\n') {
                            tabIndex = i;
                            break;
                        } else if (c == '\n') {
                            enterIndex = i;
                        } else if (dotIndex < 0 && Character.isWhitespace(c) && c2 == '.') {
                            dotIndex = i;
                        } else if (whitespaceIndex < 0 && Character.isWhitespace(c)) {
                            whitespaceIndex = i;
                        }
                        i--;
                        k++;
                    }
                }
                end = Math.min(start + maxLength, text.length());
                if (tabIndex > 0) {
                    end = tabIndex;
                } else if (enterIndex > 0) {
                    end = enterIndex;
                } else if (dotIndex > 0) {
                    end = dotIndex;
                } else if (whitespaceIndex > 0) {
                    end = whitespaceIndex;
                }

                CharSequence part = text.subSequence(start, end);
                if (!hasOnlyEmoji) {
                    part = AndroidUtilities.getTrimmedString(part);
                }
                CharSequence[] message = new CharSequence[]{ part };
                ArrayList<TLRPC.MessageEntity> entities = MediaDataController.getInstance(currentAccount).getEntities(message, supportsNewEntities);
                MessageObject.SendAnimationData sendAnimationData = null;

                if (!delegate.hasForwardingMessages()) {
                    sendAnimationData = new MessageObject.SendAnimationData();
                    sendAnimationData.fromPreview = System.currentTimeMillis() - sentFromPreview < 200;
                    sendAnimationData.width = sendAnimationData.height = dp(22);
                    if (messageEditText != null) {
                        messageEditText.getLocationInWindow(location);
                        sendAnimationData.x = location[0] + dp(11);
                        sendAnimationData.y = location[1] + dp(8 + 11);
                    } else {
                        sendAnimationData.x = dp(DEFAULT_HEIGHT + 11);
                        sendAnimationData.y = AndroidUtilities.displaySize.y - dp(8 + 11);
                    }
                } else if (messageSendPreview != null) {
                    sendAnimationData = new MessageObject.SendAnimationData();
                    sendAnimationData.fromPreview = System.currentTimeMillis() - sentFromPreview < 200;
                }

                boolean updateStickersOrder = false;
                updateStickersOrder = SendMessagesHelper.checkUpdateStickersOrder(text);

                MessageObject replyToTopMsg = getThreadMessage();
                if (replyToTopMsg == null && replyingTopMessage != null) {
                    replyToTopMsg = replyingTopMessage;
                }
                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(message[0].toString(), dialog_id, replyingMessageObject, replyToTopMsg, messageWebPage, messageWebPageSearch, entities, null, null, notify, scheduleDate, scheduleRepeatPeriod, sendAnimationData, updateStickersOrder);
                params.sendMessageChatArguments = parentFragment != null ? parentFragment.getMessageChatSendParams() : null;
                params.effect_id = effectId;
                params.payStars = payStars;
                params.monoForumPeer = getSendMonoForumPeerId();
                params.suggestionParams = getSendMessageSuggestionParams();
                sendButton.setEffect(effectId = 0);
                applyStoryToSendMessageParams(params);
                params.invert_media = parentFragment != null && parentFragment.messagePreviewParams != null && parentFragment.messagePreviewParams.webpageTop;
                if (parentFragment != null && parentFragment.getCurrentChat() != null && !ChatObject.canSendEmbed(parentFragment.getCurrentChat())) {
                    params.searchLinks = false;
                    params.mediaWebPage = null;
                } else if (messageWebPage instanceof TLRPC.TL_webPagePending) {
                    params.searchLinks = true;
                    params.mediaWebPage = null;
                } else if (messageWebPage != null) {
                    params.mediaWebPage = new TLRPC.TL_messageMediaWebPage();
                    params.mediaWebPage.webpage = messageWebPage;
                    params.mediaWebPage.force_large_media = parentFragment != null && parentFragment.messagePreviewParams != null && !parentFragment.messagePreviewParams.webpageSmall;
                    params.mediaWebPage.force_small_media = parentFragment != null && parentFragment.messagePreviewParams != null && parentFragment.messagePreviewParams.webpageSmall;
                }
                if (parentFragment != null) {
                    parentFragment.editingMessageObject = null;
                    parentFragment.foundWebPage = null;
                    if (parentFragment.messagePreviewParams != null) {
                        parentFragment.messagePreviewParams.updateLink(currentAccount, null, "", null, null, null);
                    }
                    setWebPage(null, true);
                    parentFragment.fallbackFieldPanel();
                }
                SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
                start = end + 1;
            } while (end != text.length());
            return true;
        }
        return false;
    }

    public long getSendMonoForumPeerId() {
        return parentFragment != null ? parentFragment.getSendMonoForumPeerId() : 0;
    }

    public MessageSuggestionParams getSendMessageSuggestionParams() {
        return parentFragment != null ? parentFragment.getSendMessageSuggestionParams() : null;
    }

    private void applyStoryToSendMessageParams(SendMessagesHelper.SendMessageParams params) {
        if (delegate != null) {
            params.replyToStoryItem = delegate.getReplyToStory();
            params.replyQuote = delegate.getReplyQuote();
        }
    }

    private boolean supportsSendingNewEntities() {
        TLRPC.EncryptedChat encryptedChat = parentFragment != null ? parentFragment.getCurrentEncryptedChat() : null;
        return encryptedChat == null || AndroidUtilities.getPeerLayerVersion(encryptedChat.layer) >= 101;
    }

    private boolean isSlowModeIgnored() {
        return isInScheduleMode() || animatorEphemeralMessageVisibility.getValue();
    }

    public void checkSendButton(boolean animated) {
        if (editingMessageObject != null || recordingAudioVideo) {
            return;
        }
        if (isPaused) {
            animated = false;
        }
        updateSendButtonPaid();
        final CharSequence message = messageEditText == null ? "" : AndroidUtilities.getTrimmedString(messageEditText.getTextToUse());
        boolean shownSendButton = false;
        if (slowModeTimer > 0 && slowModeTimer != Integer.MAX_VALUE && !isSlowModeIgnored()) {
            if (slowModeButton.getVisibility() != VISIBLE) {
                if (animated) {
                    if (runningAnimationType == 5) {
                        return;
                    }
                    if (runningAnimation != null) {
                        runningAnimation.cancel();
                        runningAnimation = null;
                    }
                    if (runningAnimation2 != null) {
                        runningAnimation2.cancel();
                        runningAnimation2 = null;
                    }
                    if (attachButtonAnimator != null) {
                        attachButtonAnimator.cancel();
                        attachButtonAnimator = null;
                    }

                    if (attachLayout != null) {
                        runningAnimation2 = new AnimatorSet();
                        ArrayList<Animator> animators = new ArrayList<>();
                        animators.add(ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_ALPHA, 0.0f));
                        animators.add(ObjectAnimator.ofFloat(attachLayout, View.SCALE_X, 0.5f));
                        scheduleButtonHidden = false;
                        boolean hasScheduled = delegate != null && delegate.hasScheduledMessages();
                        if (hasScheduled) {
                            createScheduledButton();
                        }
                        if (sideButtons != null) {
                            sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, false, true);
                        }
                        if (attachButton != null) {
                            animators.add(ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = 0.0f));
                            animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_X, 0.5f));
                            animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, 0.5f));
                        }
                        if (scheduledButton != null) {
                            scheduledButton.setScaleY(1.0f);
                            if (hasScheduled) {
                                scheduledButton.setVisibility(VISIBLE);
                                scheduledButton.setTag(1);
                                scheduledButton.setPivotX(dp(DEFAULT_HEIGHT));
                                animators.add(animateScheduledTranslationX(0));
                                animators.add(ObjectAnimator.ofFloat(scheduledButton, View.ALPHA, 1.0f));
                                animators.add(ObjectAnimator.ofFloat(scheduledButton, View.SCALE_X, 1.0f));
                            } else {
                                scheduledButton.setTranslationX(0);
                                scheduledButton.setAlpha(1.0f);
                                scheduledButton.setScaleX(1.0f);
                            }
                        }
                        runningAnimation2.playTogether(animators);
                        runningAnimation2.setDuration(100);
                        runningAnimation2.addListener(new AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (animation.equals(runningAnimation2)) {
                                    attachLayout.setVisibility(GONE);
                                    runningAnimation2 = null;
                                }
                            }

                            @Override
                            public void onAnimationCancel(Animator animation) {
                                if (animation.equals(runningAnimation2)) {
                                    runningAnimation2 = null;
                                }
                            }
                        });
                        runningAnimation2.start();
                        updateFieldRight(0);
                        if (delegate != null && getVisibility() == VISIBLE) {
                            delegate.onAttachButtonHidden();
                        }
                    }

                    runningAnimationType = 5;
                    runningAnimation = new AnimatorSet();

                    ArrayList<Animator> animators = new ArrayList<>();
                    if (audioVideoButtonContainer.getVisibility() == VISIBLE) {
                        animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.SCALE_X, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.SCALE_Y, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.ALPHA, 0.0f));
                    }
                    if (expandStickersButton != null && expandStickersButton.getVisibility() == VISIBLE) {
                        animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.SCALE_X, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.SCALE_Y, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.ALPHA, 0.0f));
                    }
                    if (getSendButtonInternal().getVisibility() == VISIBLE) {
                        animators.add(animateSendButton(false));
                    }
                    if (cancelBotButton.getVisibility() == VISIBLE) {
                        animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.SCALE_X, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.SCALE_Y, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.ALPHA, 0.0f));
                    }
                    animators.add(ObjectAnimator.ofFloat(slowModeButton, View.SCALE_X, 1.0f));
                    animators.add(ObjectAnimator.ofFloat(slowModeButton, View.SCALE_Y, 1.0f));
                    animators.add(ObjectAnimator.ofFloat(slowModeButton, View.ALPHA, 1.0f));
                    setSlowModeButtonVisible(true);
                    runningAnimation.playTogether(animators);
                    runningAnimation.setDuration(220);
                    runningAnimation.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                    runningAnimation.addListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (animation.equals(runningAnimation)) {
                                getSendButtonInternal().setVisibility(GONE);
                                cancelBotButton.setVisibility(GONE);
                                audioVideoButtonContainer.setVisibility(GONE);
                                if (expandStickersButton != null) {
                                    expandStickersButton.setVisibility(GONE);
                                }
                                runningAnimation = null;
                                runningAnimationType = 0;
                            }
                        }

                        @Override
                        public void onAnimationCancel(Animator animation) {
                            if (animation.equals(runningAnimation)) {
                                runningAnimation = null;
                            }
                        }
                    });
                    runningAnimation.start();
                } else {
                    slowModeButton.setScaleX(1.0f);
                    slowModeButton.setScaleY(1.0f);
                    slowModeButton.setAlpha(1.0f);
                    setSlowModeButtonVisible(true);

                    audioVideoSendButton.setScaleX(0.1f);
                    audioVideoSendButton.setScaleY(0.1f);
                    audioVideoSendButton.setAlpha(0.0f);
                    audioVideoButtonContainer.setVisibility(GONE);

                    getSendButtonInternal().setScaleX(0.1f);
                    getSendButtonInternal().setScaleY(0.1f);
                    getSendButtonInternal().setAlpha(0.0f);
                    getSendButtonInternal().setVisibility(GONE);

                    cancelBotButton.setScaleX(0.1f);
                    cancelBotButton.setScaleY(0.1f);
                    cancelBotButton.setAlpha(0.0f);
                    cancelBotButton.setVisibility(GONE);

                    if (expandStickersButton != null && expandStickersButton.getVisibility() == VISIBLE) {
                        expandStickersButton.setScaleX(0.1f);
                        expandStickersButton.setScaleY(0.1f);
                        expandStickersButton.setAlpha(0.0f);
                        expandStickersButton.setVisibility(GONE);
                    }
                    if (attachLayout != null) {
                        attachLayout.setVisibility(GONE);
                        if (delegate != null && getVisibility() == VISIBLE) {
                            delegate.onAttachButtonHidden();
                        }
                        updateFieldRight(0);

                        if (sideButtons != null) {
                            sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, false, false);
                        }
                        if (attachButton != null) {
                            attachButton.setAlpha(attachButtonAlpha = 0.0f);
                            attachButton.setScaleX(0.5f);
                            attachButton.setScaleY(0.5f);
                        }
                    }
                    scheduleButtonHidden = false;
                    final boolean hasScheduled = delegate != null && delegate.hasScheduledMessages();
                    if (hasScheduled) {
                        createScheduledButton();
                    }
                    if (scheduledButton != null) {
                        if (hasScheduled) {
                            scheduledButton.setVisibility(VISIBLE);
                            scheduledButton.setTag(1);
                        }
                        scheduledButton.setTranslationX(0);
                        scheduledButton.setAlpha(1.0f);
                        scheduledButton.setScaleX(1.0f);
                        scheduledButton.setScaleY(1.0f);
                    }
                }
            }
        } else if (message.length() > 0 || forceShowSendButton || richDraftActive || audioToSend != null || videoToSendMessageObject != null || slowModeTimer == Integer.MAX_VALUE && !isSlowModeIgnored() || isLiveComment && getStarsPrice() > 0 || animatorIsBlockedByStreaming.getValue()) {
            shownSendButton = true;
            final String caption = messageEditText == null ? null : messageEditText.getCaption();
            boolean showBotButton = caption != null && (getSendButtonInternal().getVisibility() == VISIBLE || expandStickersButton != null && expandStickersButton.getVisibility() == VISIBLE);
            boolean showSendButton = caption == null && (cancelBotButton.getVisibility() == VISIBLE || expandStickersButton != null && expandStickersButton.getVisibility() == VISIBLE);
            int color;
            if (slowModeTimer == Integer.MAX_VALUE && !isSlowModeIgnored()) {
                color = getThemedColor(Theme.key_glass_defaultIcon);
            } else {
                color = getThemedColor(Theme.key_chat_messagePanelSend);
            }
            boolean captionNearAttach = isCaptionNearAttach();

            if (color != sendButtonBackgroundColor) {
                sendButtonBackgroundColor = color;
                Theme.setSelectorDrawableColor(sendButton.getBackground(), Color.argb(24, Color.red(color), Color.green(color), Color.blue(color)), true);
            }

            if (audioVideoButtonContainer.getVisibility() == VISIBLE || slowModeButton.getVisibility() == VISIBLE || showBotButton || showSendButton || animatorIsBlockedByStreaming.getValue()) {
                if (animated) {
                    if (runningAnimationType == 1 && caption == null || runningAnimationType == 3 && caption != null) {
                        return;
                    }
                    if (runningAnimation != null) {
                        runningAnimation.cancel();
                        runningAnimation = null;
                    }
                    if (runningAnimation2 != null) {
                        runningAnimation2.cancel();
                        runningAnimation2 = null;
                    }

                    if (attachLayout != null) {
                        runningAnimation2 = new AnimatorSet();
                        ArrayList<Animator> animators = new ArrayList<>();
                        animators.add(ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_ALPHA, 0.0f));
                        animators.add(ObjectAnimator.ofFloat(attachLayout, View.SCALE_X, 0.5f));
                        if (attachButtonAnimator != null) {
                            attachButtonAnimator.cancel();
                            attachButtonAnimator = null;
                        }
                        if (sideButtons != null) {
                            sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, captionNearAttach && !voiceLiveClipActive(), true);
                            if (attachButton != null) {
                                animators.add(ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = attachHiddenBySend(captionNearAttach) ? 0.0f : 1.0f));
                                animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_X, attachHiddenBySend(captionNearAttach) ? 0.5f : 1.0f));
                                animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, attachHiddenBySend(captionNearAttach) ? 0.5f : 1.0f));
                            }
                        } else if (attachButton != null) {
                            animators.add(ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = 0.0f));
                            animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_X, 0.5f));
                            animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, 0.5f));
                        }
                        boolean hasScheduled = delegate != null && delegate.hasScheduledMessages();
                        scheduleButtonHidden = true;
                        if (scheduledButton != null) {
                            scheduledButton.setScaleY(1.0f);
                            if (hasScheduled) {
                                scheduledButton.setTag(null);
                                animators.add(ObjectAnimator.ofFloat(scheduledButton, View.ALPHA, 0.0f));
                                animators.add(ObjectAnimator.ofFloat(scheduledButton, View.SCALE_X, 0.0f));
                                animators.add(animateScheduledTranslationX(0));
                            } else {
                                scheduledButton.setAlpha(0.0f);
                                scheduledButton.setScaleX(0.0f);
                                scheduledButton.setTranslationX(0);
                            }
                        }
                        runningAnimation2.playTogether(animators);
                        runningAnimation2.setDuration(100);
                        runningAnimation2.addListener(new AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (animation.equals(runningAnimation2)) {
                                    attachLayout.setVisibility(GONE);
                                    if (hasScheduled && scheduledButton != null) {
                                        scheduledButton.setVisibility(GONE);
                                    }
                                    runningAnimation2 = null;
                                }
                            }

                            @Override
                            public void onAnimationCancel(Animator animation) {
                                if (animation.equals(runningAnimation2)) {
                                    runningAnimation2 = null;
                                }
                            }
                        });
                        runningAnimation2.start();
                        updateFieldRight(0);
                        if (delegate != null && getVisibility() == VISIBLE) {
                            delegate.onAttachButtonHidden();
                        }
                    }

                    runningAnimation = new AnimatorSet();

                    ArrayList<Animator> animators = new ArrayList<>();
                    if (audioVideoButtonContainer.getVisibility() == VISIBLE) {
                        animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.SCALE_X, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.SCALE_Y, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.ALPHA, 0.0f));
                    }
                    if (expandStickersButton != null && expandStickersButton.getVisibility() == VISIBLE) {
                        animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.SCALE_X, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.SCALE_Y, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.ALPHA, 0.0f));
                    }
                    if (slowModeButton.getVisibility() == VISIBLE) {
                        animators.add(ObjectAnimator.ofFloat(slowModeButton, View.SCALE_X, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(slowModeButton, View.SCALE_Y, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(slowModeButton, View.ALPHA, 0.0f));
                    }
                    if (showBotButton) {
                        animators.add(animateSendButton(false));
                    } else if (showSendButton) {
                        animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.SCALE_X, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.SCALE_Y, 0.1f));
                        animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.ALPHA, 0.0f));
                    }
                    if (caption != null) {
                        runningAnimationType = 3;
                        animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.SCALE_X, 1.0f));
                        animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.SCALE_Y, 1.0f));
                        animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.ALPHA, 1.0f));
                        cancelBotButton.setVisibility(VISIBLE);
                    } else {
                        runningAnimationType = 1;
                        animators.add(animateSendButton(true));
                        getSendButtonInternal().setVisibility(VISIBLE);
                    }

                    runningAnimation.playTogether(animators);
                    runningAnimation.setDuration(220);
                    runningAnimation.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                    runningAnimation.addListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (animation.equals(runningAnimation)) {
                                if (caption != null) {
                                    cancelBotButton.setVisibility(VISIBLE);
                                    getSendButtonInternal().setVisibility(GONE);
                                } else {
                                    getSendButtonInternal().setVisibility(VISIBLE);
                                    cancelBotButton.setVisibility(GONE);
                                }
                                audioVideoButtonContainer.setVisibility(GONE);
                                if (expandStickersButton != null) {
                                    expandStickersButton.setVisibility(GONE);
                                }
                                setSlowModeButtonVisible(false);
                                runningAnimation = null;
                                runningAnimationType = 0;
                            }
                        }

                        @Override
                        public void onAnimationCancel(Animator animation) {
                            if (animation.equals(runningAnimation)) {
                                runningAnimation = null;
                            }
                        }
                    });
                    runningAnimation.start();
                } else {
                    audioVideoSendButton.setScaleX(0.1f);
                    audioVideoSendButton.setScaleY(0.1f);
                    audioVideoSendButton.setAlpha(0.0f);
                    audioVideoButtonContainer.setVisibility(GONE);
                    if (slowModeButton.getVisibility() == VISIBLE) {
                        slowModeButton.setScaleX(0.1f);
                        slowModeButton.setScaleY(0.1f);
                        slowModeButton.setAlpha(0.0f);
                        setSlowModeButtonVisible(false);
                    }
                    if (caption != null) {
                        getSendButtonInternal().setScaleX(0.1f);
                        getSendButtonInternal().setScaleY(0.1f);
                        getSendButtonInternal().setAlpha(0.0f);
                        getSendButtonInternal().setVisibility(GONE);
                        cancelBotButton.setScaleX(1.0f);
                        cancelBotButton.setScaleY(1.0f);
                        cancelBotButton.setAlpha(1.0f);
                        cancelBotButton.setVisibility(VISIBLE);
                    } else {
                        cancelBotButton.setScaleX(0.1f);
                        cancelBotButton.setScaleY(0.1f);
                        cancelBotButton.setAlpha(0.0f);
                        getSendButtonInternal().setVisibility(VISIBLE);
                        getSendButtonInternal().setScaleX(1.0f);
                        getSendButtonInternal().setScaleY(1.0f);
                        getSendButtonInternal().setAlpha(1.0f);
                        cancelBotButton.setVisibility(GONE);
                    }
                    if (expandStickersButton != null && expandStickersButton.getVisibility() == VISIBLE) {
                        expandStickersButton.setScaleX(0.1f);
                        expandStickersButton.setScaleY(0.1f);
                        expandStickersButton.setAlpha(0.0f);
                        expandStickersButton.setVisibility(GONE);
                    }
                    if (attachLayout != null) {
                        attachLayout.setVisibility(GONE);
                        if (delegate != null && getVisibility() == VISIBLE) {
                            delegate.onAttachButtonHidden();
                        }
                        updateFieldRight(0);

                        if (sideButtons != null) {
                            sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, captionNearAttach && !voiceLiveClipActive(), true);
                            if (attachButton != null) {
                                attachButton.setAlpha(attachButtonAlpha = attachHiddenBySend(captionNearAttach) ? 0.0f : 1.0f);
                                attachButton.setScaleX(attachHiddenBySend(captionNearAttach) ? 0.5f : 1.0f);
                                attachButton.setScaleY(attachHiddenBySend(captionNearAttach) ? 0.5f : 1.0f);
                            }
                        } else if (attachButton != null) {
                            attachButton.setAlpha(attachButtonAlpha = 0.0f);
                            attachButton.setScaleX(0.5f);
                            attachButton.setScaleY(0.5f);
                        }
                    }
                    scheduleButtonHidden = true;
                    if (scheduledButton != null) {
                        if (delegate != null && delegate.hasScheduledMessages()) {
                            scheduledButton.setVisibility(GONE);
                            scheduledButton.setTag(null);
                        }
                        scheduledButton.setAlpha(0.0f);
                        scheduledButton.setScaleX(0.0f);
                        scheduledButton.setScaleY(1.0f);
                        scheduledButton.setTranslationX(0);
                    }
                }
            } else {
                if (sideButtons != null) {
                    sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, captionNearAttach && !voiceLiveClipActive(), true);
                    if (attachButton != null) {
                        if (attachButtonAnimator != null) {
                            attachButtonAnimator.cancel();
                            attachButtonAnimator = null;
                        }
                        attachButtonAnimator = attachButton.animate()
                            .alpha(attachButtonAlpha = attachHiddenBySend(captionNearAttach) ? 0.0f : 1.0f)
                            .scaleX(attachHiddenBySend(captionNearAttach) ? 0.5f : 1.0f)
                            .scaleY(attachHiddenBySend(captionNearAttach) ? 0.5f : 1.0f)
                            .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                            .setDuration(320);
                        attachButtonAnimator.start();
                    }
                }
            }
        } else if (emojiView != null && emojiViewVisible && (stickersTabOpen || emojiTabOpen && searchingType == 2) && !AndroidUtilities.isInMultiwindow && !isLiveComment) {
            if (animated) {
                if (runningAnimationType == 4) {
                    return;
                }

                if (runningAnimation != null) {
                    runningAnimation.cancel();
                    runningAnimation = null;
                }
                if (runningAnimation2 != null) {
                    runningAnimation2.cancel();
                    runningAnimation2 = null;
                }

                if (attachLayout != null && recordInterfaceState == 0) {
                    attachLayout.setVisibility(VISIBLE);
                    runningAnimation2 = new AnimatorSet();
                    ArrayList<Animator> animators = new ArrayList<>();
                    animators.add(ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_ALPHA, 1.0f));
                    animators.add(ObjectAnimator.ofFloat(attachLayout, View.SCALE_X, 1.0f));
                    if (sideButtons != null) {
                        sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, false, true);
                    }
                    if (attachButton != null) {
                        if (attachButtonAnimator != null) {
                            attachButtonAnimator.cancel();
                            attachButtonAnimator = null;
                        }
                        animators.add(ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = 1.0f));
                        animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_X, 1.0f));
                        animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, 1.0f));
                    }
                    boolean hasScheduled = delegate != null && delegate.hasScheduledMessages();
                    scheduleButtonHidden = false;
                    if (hasScheduled) {
                        createScheduledButton();
                    }
                    if (scheduledButton != null) {
                        scheduledButton.setScaleY(1.0f);
                        if (hasScheduled) {
                            scheduledButton.setVisibility(VISIBLE);
                            scheduledButton.setTag(1);
                            scheduledButton.setPivotX(dp(DEFAULT_HEIGHT));
                            animators.add(ObjectAnimator.ofFloat(scheduledButton, View.ALPHA, 1.0f));
                            animators.add(ObjectAnimator.ofFloat(scheduledButton, View.SCALE_X, 1.0f));
                            animators.add(animateScheduledTranslationX(0));
                        } else {
                            scheduledButton.setAlpha(1.0f);
                            scheduledButton.setScaleX(1.0f);
                            scheduledButton.setTranslationX(0);
                        }
                    }
                    runningAnimation2.playTogether(animators);
                    runningAnimation2.setDuration(100);
                    runningAnimation2.addListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (animation.equals(runningAnimation2)) {
                                runningAnimation2 = null;
                            }
                        }

                        @Override
                        public void onAnimationCancel(Animator animation) {
                            if (animation.equals(runningAnimation2)) {
                                runningAnimation2 = null;
                            }
                        }
                    });
                    runningAnimation2.start();
                    updateFieldRight(1);
                    if (getVisibility() == VISIBLE) {
                        delegate.onAttachButtonShow();
                    }
                }

                createExpandStickersButton();
                expandStickersButton.setVisibility(VISIBLE);
                runningAnimation = new AnimatorSet();
                runningAnimationType = 4;

                ArrayList<Animator> animators = new ArrayList<>();
                animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.SCALE_X, 1.0f));
                animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.SCALE_Y, 1.0f));
                animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.ALPHA, 1.0f));
                if (cancelBotButton.getVisibility() == VISIBLE) {
                    animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.SCALE_X, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.SCALE_Y, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.ALPHA, 0.0f));
                } else if (audioVideoButtonContainer.getVisibility() == VISIBLE) {
                    animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.SCALE_X, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.SCALE_Y, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.ALPHA, 0.0f));
                } else if (slowModeButton.getVisibility() == VISIBLE) {
                    animators.add(ObjectAnimator.ofFloat(slowModeButton, View.SCALE_X, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(slowModeButton, View.SCALE_Y, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(slowModeButton, View.ALPHA, 0.0f));
                } else {
                    animators.add(ObjectAnimator.ofFloat(getSendButtonInternal(), View.SCALE_X, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(getSendButtonInternal(), View.SCALE_Y, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(getSendButtonInternal(), View.ALPHA, 0.0f));
                }

                runningAnimation.playTogether(animators);
                runningAnimation.setDuration(AdjustPanLayoutHelper.keyboardDuration);
                runningAnimation.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (animation.equals(runningAnimation)) {
                            getSendButtonInternal().setVisibility(GONE);
                            cancelBotButton.setVisibility(GONE);
                            setSlowModeButtonVisible(false);
                            audioVideoButtonContainer.setVisibility(GONE);
                            expandStickersButton.setVisibility(VISIBLE);
                            runningAnimation = null;
                            runningAnimationType = 0;
                        }
                    }

                    @Override
                    public void onAnimationCancel(Animator animation) {
                        if (animation.equals(runningAnimation)) {
                            runningAnimation = null;
                        }
                    }
                });
                runningAnimation.start();
            } else {
                slowModeButton.setScaleX(0.1f);
                slowModeButton.setScaleY(0.1f);
                slowModeButton.setAlpha(0.0f);
                setSlowModeButtonVisible(false);
                getSendButtonInternal().setScaleX(0.1f);
                getSendButtonInternal().setScaleY(0.1f);
                getSendButtonInternal().setAlpha(0.0f);
                getSendButtonInternal().setVisibility(GONE);
                cancelBotButton.setScaleX(0.1f);
                cancelBotButton.setScaleY(0.1f);
                cancelBotButton.setAlpha(0.0f);
                cancelBotButton.setVisibility(GONE);
                audioVideoSendButton.setScaleX(0.1f);
                audioVideoSendButton.setScaleY(0.1f);
                audioVideoSendButton.setAlpha(0.0f);
                audioVideoButtonContainer.setVisibility(GONE);
                createExpandStickersButton();
                expandStickersButton.setScaleX(1.0f);
                expandStickersButton.setScaleY(1.0f);
                expandStickersButton.setAlpha(1.0f);
                expandStickersButton.setVisibility(VISIBLE);
                if (attachLayout != null) {
                    if (getVisibility() == VISIBLE) {
                        delegate.onAttachButtonShow();
                    }
                    attachLayout.setVisibility(VISIBLE);
                    updateFieldRight(1);
                }
                scheduleButtonHidden = false;
                final boolean hasScheduled = delegate != null && delegate.hasScheduledMessages();
                if (hasScheduled) {
                    createScheduledButton();
                }
                if (scheduledButton != null) {
                    if (hasScheduled) {
                        scheduledButton.setVisibility(VISIBLE);
                        scheduledButton.setTag(1);
                    }
                    scheduledButton.setAlpha(1.0f);
                    scheduledButton.setScaleX(1.0f);
                    scheduledButton.setScaleY(1.0f);
                    scheduledButton.setTranslationX(0);
                }
            }
        } else if (
            getSendButtonInternal().getVisibility() == VISIBLE ||
            cancelBotButton.getVisibility() == VISIBLE ||
            expandStickersButton != null && expandStickersButton.getVisibility() == VISIBLE ||
            slowModeButton.getVisibility() == VISIBLE
        ) {
            if (animated) {
                if (runningAnimationType == 2) {
                    return;
                }

                if (runningAnimation != null) {
                    runningAnimation.cancel();
                    runningAnimation = null;
                }
                if (runningAnimation2 != null) {
                    runningAnimation2.cancel();
                    runningAnimation2 = null;
                }

                if (attachLayout != null) {
                    if (attachLayout.getVisibility() != View.VISIBLE) {
                        attachLayout.setVisibility(VISIBLE);
                        attachLayoutAlpha = 0f;
                        updateAttachLayoutParams();
                        attachLayout.setScaleX(0f);
                    }
                    runningAnimation2 = new AnimatorSet();
                    ArrayList<Animator> animators = new ArrayList<>();
                    animators.add(ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_ALPHA, 1.0f));
                    animators.add(ObjectAnimator.ofFloat(attachLayout, View.SCALE_X, 1.0f));
                    if (sideButtons != null) {
                        sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, false, true);
                    }
                    if (attachButton != null) {
                        if (attachButtonAnimator != null) {
                            attachButtonAnimator.cancel();
                            attachButtonAnimator = null;
                        }
                        animators.add(ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = 1.0f));
                        animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_X, 1.0f));
                        animators.add(ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, 1.0f));
                    }
                    boolean hasScheduled = delegate != null && delegate.hasScheduledMessages();
                    scheduleButtonHidden = false;
                    if (hasScheduled) {
                        createScheduledButton();
                    }
                    if (scheduledButton != null) {
                        if (hasScheduled) {
                            scheduledButton.setVisibility(VISIBLE);
                            scheduledButton.setTag(1);
                            scheduledButton.setPivotX(dp(DEFAULT_HEIGHT));
                            animators.add(ObjectAnimator.ofFloat(scheduledButton, View.ALPHA, 1.0f));
                            animators.add(ObjectAnimator.ofFloat(scheduledButton, View.SCALE_X, 1.0f));
                            animators.add(animateScheduledTranslationX(0));
                            if (notifyButton != null && notifyButton.getVisibility() == View.VISIBLE) {
                                notifyButton.setVisibility(View.GONE);
                            }
                        } else {
                            scheduledButton.setAlpha(1.0f);
                            scheduledButton.setScaleX(1.0f);
                            scheduledButton.setScaleY(1.0f);
                            scheduledButton.setTranslationX(0);
                        }
                    }
                    runningAnimation2.playTogether(animators);
                    runningAnimation2.setDuration(100);
                    runningAnimation2.addListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (animation.equals(runningAnimation2)) {
                                runningAnimation2 = null;
                            }
                        }

                        @Override
                        public void onAnimationCancel(Animator animation) {
                            if (animation.equals(runningAnimation2)) {
                                runningAnimation2 = null;
                            }
                        }
                    });
                    runningAnimation2.start();
                    updateFieldRight(1);
                    if (getVisibility() == VISIBLE) {
                        delegate.onAttachButtonShow();
                    }
                }

                audioVideoButtonContainer.setVisibility(VISIBLE);
                runningAnimation = new AnimatorSet();
                runningAnimationType = 2;

                ArrayList<Animator> animators = new ArrayList<>();

                float alpha = 1.0f;
                TLRPC.Chat chat = parentFragment == null ? null : parentFragment.getCurrentChat();
                TLRPC.UserFull userFull = parentFragment == null ? userInfo : parentFragment.getCurrentUserInfo();
                if (chat != null) {
                    alpha = (ChatObject.canSendVoice(chat) || ChatObject.canSendRoundVideo(chat)) || dictHoldMode ? 1.0f : 0.5f;
                } else if (userFull != null) {
                    alpha = userFull.voice_messages_forbidden && !dictHoldMode ? 0.5f : 1.0f;
                }

                animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.SCALE_X, 1f));
                animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.SCALE_Y, 1f));
                animators.add(ObjectAnimator.ofFloat(audioVideoSendButton, View.ALPHA, alpha));
                if (cancelBotButton.getVisibility() == VISIBLE) {
                    animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.SCALE_X, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.SCALE_Y, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(cancelBotButton, View.ALPHA, 0.0f));
                } else if (expandStickersButton != null && expandStickersButton.getVisibility() == VISIBLE) {
                    animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.SCALE_X, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.SCALE_Y, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(expandStickersButton, View.ALPHA, 0.0f));
                } else if (slowModeButton.getVisibility() == VISIBLE) {
                    animators.add(ObjectAnimator.ofFloat(slowModeButton, View.SCALE_X, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(slowModeButton, View.SCALE_Y, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(slowModeButton, View.ALPHA, 0.0f));
                } else {
                    animators.add(ObjectAnimator.ofFloat(getSendButtonInternal(), View.SCALE_X, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(getSendButtonInternal(), View.SCALE_Y, 0.1f));
                    animators.add(ObjectAnimator.ofFloat(getSendButtonInternal(), View.ALPHA, 0.0f));
                }

                runningAnimation.playTogether(animators);
                runningAnimation.setDuration(150);
                runningAnimation.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (animation.equals(runningAnimation)) {
                            setSlowModeButtonVisible(false);
                            runningAnimation = null;
                            runningAnimationType = 0;

                            if (audioVideoButtonContainer != null) {
                                audioVideoButtonContainer.setVisibility(VISIBLE);
                            }
                        }
                    }

                    @Override
                    public void onAnimationCancel(Animator animation) {
                        if (animation.equals(runningAnimation)) {
                            runningAnimation = null;
                        }
                    }
                });
                runningAnimation.start();
            } else {
                slowModeButton.setScaleX(0.1f);
                slowModeButton.setScaleY(0.1f);
                slowModeButton.setAlpha(0.0f);
                setSlowModeButtonVisible(false);
                getSendButtonInternal().setScaleX(0.1f);
                getSendButtonInternal().setScaleY(0.1f);
                getSendButtonInternal().setAlpha(0.0f);
                getSendButtonInternal().setVisibility(GONE);
                cancelBotButton.setScaleX(0.1f);
                cancelBotButton.setScaleY(0.1f);
                cancelBotButton.setAlpha(0.0f);
                cancelBotButton.setVisibility(GONE);
                if (expandStickersButton != null) {
                    expandStickersButton.setScaleX(0.1f);
                    expandStickersButton.setScaleY(0.1f);
                    expandStickersButton.setAlpha(0.0f);
                    expandStickersButton.setVisibility(GONE);
                }
                audioVideoSendButton.setScaleX(1.0f);
                audioVideoSendButton.setScaleY(1.0f);
                audioVideoSendButton.setAlpha(1.0f);
                audioVideoButtonContainer.setVisibility(VISIBLE);
                if (attachLayout != null) {
                    if (getVisibility() == VISIBLE) {
                        delegate.onAttachButtonShow();
                    }
                    attachLayoutAlpha = 1.0f;
                    updateAttachLayoutParams();
                    attachLayout.setScaleX(1.0f);
                    attachLayout.setVisibility(VISIBLE);
                    updateFieldRight(1);
                }
                if (attachButton != null) {
                    if (attachButtonAnimator != null) {
                        attachButtonAnimator.cancel();
                        attachButtonAnimator = null;
                    }
                    attachButton.setAlpha(attachButtonAlpha = 1.0f);
                    attachButton.setScaleX(1.0f);
                    attachButton.setScaleY(1.0f);
                }
                scheduleButtonHidden = false;
                final boolean hasScheduled = delegate != null && delegate.hasScheduledMessages();
                if (hasScheduled) {
                    createScheduledButton();
                }
                if (scheduledButton != null) {
                    if (delegate != null && delegate.hasScheduledMessages()) {
                        scheduledButton.setVisibility(VISIBLE);
                        scheduledButton.setTag(1);
                    }
                    scheduledButton.setAlpha(1.0f);
                    scheduledButton.setScaleX(1.0f);
                    scheduledButton.setScaleY(1.0f);
                    scheduledButton.setTranslationX(0);
                }
            }
        }
        if (isStories && suggestButton != null) {
            if (animated) {
                suggestButton.animate().translationX(shownSendButton ? -Math.max(0, sendButton.width() - dp(64)) : dp(42)).setDuration(320).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
            } else {
                suggestButton.setTranslationX(shownSendButton ? -Math.max(0, sendButton.width() - dp(64)) : dp(42));
            }
        }
    }

    private void setSlowModeButtonVisible(boolean visible) {
        slowModeButton.setVisibility(visible ? VISIBLE : GONE);
        int padding = visible ? dp(slowModeButton.isPremiumMode ? 26 : 16) : 0;
        if (messageEditText != null && messageEditText.getPaddingRight() != padding) {
            messageEditText.setPadding(0, dp(9), padding, dp(10));
        }
    }

    private int lastAttachVisible;
    private void updateFieldRight(int attachVisible) {
        lastAttachVisible = attachVisible;
        if (messageEditText == null || (editingMessageObject != null && !editingMessageObject.needResendWhenEdit())) {
            return;
        }
        FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) messageEditText.getLayoutParams();
        int oldRightMargin = layoutParams.rightMargin;
        if (isStories && isLiveComment) {
            layoutParams.rightMargin = dp(suggestButtonVisible ? 50 : 2) + Math.max(0, sendButton.width() - dp(DEFAULT_HEIGHT));
        } else if (attachVisible == 1 || attachVisible == 2/* && layoutParams.rightMargin != dp(2)*/) {
            if (botButton != null && botButton.getVisibility() == VISIBLE && scheduledButton != null && scheduledButton.getVisibility() == VISIBLE && attachButton != null && attachButton.getVisibility() == VISIBLE) {
                layoutParams.rightMargin = dp(146);
            } else if (botButton != null && botButton.getVisibility() == VISIBLE || notifyButton != null && notifyButton.getVisibility() == VISIBLE || scheduledButton != null && scheduledButton.getTag() != null) {
                layoutParams.rightMargin = dp(98);
            } else {
                layoutParams.rightMargin = dp(50);
            }
            if (suggestButtonVisible) {
                layoutParams.rightMargin += dp(48);
            }
        } else {
            if (scheduledButton != null && scheduledButton.getTag() != null) {
                layoutParams.rightMargin = dp(50);
            } else {
                layoutParams.rightMargin = dp(2);
            }
        }
        layoutParams.rightMargin = Math.max(layoutParams.rightMargin, Math.max(0, sendButton.width() - dp(DEFAULT_HEIGHT)));
        if (doneButton != null && doneButton.getVisibility() == VISIBLE) {
            layoutParams.rightMargin = Math.max(layoutParams.rightMargin, Math.max(0, doneButton.width() - dp(DEFAULT_HEIGHT)));
        }
        if (oldRightMargin != layoutParams.rightMargin) {
            messageEditText.setLayoutParams(layoutParams);
        }
        if (recordedAudioPanel != null) {
            FrameLayout.LayoutParams layoutParams2 = (FrameLayout.LayoutParams) recordedAudioPanel.getLayoutParams();
            layoutParams2.rightMargin = editingMessageObject == null ? Math.max(0, sendButton.width() - dp(DEFAULT_HEIGHT)) : 0;
            recordedAudioPanel.setLayoutParams(layoutParams2);
        }
    }

    public void startMessageTransition() {
        if (moveToSendStateRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(moveToSendStateRunnable);
            messageTransitionIsRunning = true;
            moveToSendStateRunnable.run();
            moveToSendStateRunnable = null;
        }
    }

    public boolean canShowMessageTransition() {
        boolean r = moveToSendStateRunnable != null && (messageSendPreview == null || !messageSendPreview.isShowing()) && System.currentTimeMillis() - sentFromPreview > 300;
        sentFromPreview = -1;
        return r;
    }

    private int lastRecordState;
    protected void updateRecordInterface(int recordState, boolean animated) {
        sendAppearSuppressUntil = SystemClock.uptimeMillis() + 1500; // [DICTATION]
        voiceLiveOnRecordState(recordState); // [VOICE-LIVE]
        if (moveToSendStateRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(moveToSendStateRunnable);
            moveToSendStateRunnable = null;
        }
        if (recordCircle != null) {
            recordCircle.voiceEnterTransitionInProgress = false;
        }
        if (recordingAudioVideo) {
            if (recordInterfaceState == 1) {
                lastRecordState = recordState;
                return;
            }
            final boolean fromPause = lastRecordState == RECORD_STATE_PREPARING;

            if (!fromPause) {
                voiceOnce = false;
                if (controlsView != null) {
                    controlsView.periodDrawable.setValue(1, false, false);
                }
                MediaDataController.getInstance(currentAccount).toggleDraftVoiceOnce(dialog_id, parentFragment != null && parentFragment.isTopic ? parentFragment.getTopicId() : 0, voiceOnce);
                millisecondsRecorded = 0;
            }

            createRecordAudioPanel();
            recordInterfaceState = 1;
            if (emojiView != null) {
                emojiView.setEnabled(false);
            }
            try {
                if (wakeLock == null) {
                    PowerManager pm = (PowerManager) ApplicationLoader.applicationContext.getSystemService(Context.POWER_SERVICE);
                    wakeLock = pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK | PowerManager.ON_AFTER_RELEASE, "telegram:audio_record_lock");
                    wakeLock.acquire();
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            AndroidUtilities.lockOrientation(parentActivity);

            if (delegate != null) {
                delegate.needStartRecordAudio(0);
            }

            if (runningAnimationAudio != null) {
                runningAnimationAudio.cancel();
            }

            if (recordPannelAnimation != null) {
                recordPannelAnimation.cancel();
            }

            createRecordPanel();
            if (recordPanel != null) {
                recordPanel.setVisibility(VISIBLE);
            }
            createRecordCircle();
            if (recordCircle != null) {
                recordCircle.voiceEnterTransitionInProgress = false;
                recordCircle.setVisibility(VISIBLE);
                recordCircle.setAmplitude(0);
            }
            if (controlsView != null) {
                controlsView.setVisibility(VISIBLE);
            }
            if (recordDot != null) {
                recordDot.resetAlpha();
                recordDot.prepareTrash(); // [VOICE-TRASH] the outline bin's first frame is decoded before any cancel

                recordDot.setScaleX(0);
                recordDot.setScaleY(0);
                recordDot.enterAnimation = true;
            }

            runningAnimationAudio = new AnimatorSet();

            // [DICT-VOICE] the live text takes the timer's and "slide to cancel"'s place (the gesture itself stays)
            recordTimerView.setVisibility(dictHoldMode ? INVISIBLE : VISIBLE);
            if (slideText != null) slideText.setVisibility(dictHoldMode ? INVISIBLE : VISIBLE);
            if (recordDot != null) recordDot.setDictBin(dictHoldMode);
            recordTimerView.setTranslationX(dp(20));
            recordTimerView.setAlpha(0);
            if (lastRecordState != RECORD_STATE_PREPARING) {
                slideText.setTranslationX(dp(20));
                slideText.setAlpha(0);
                slideText.setCancelToProgress(0f);
                slideText.setSlideX(1f);
                slideText.setEnabled(true);
            } else {
                slideText.setTranslationX(0);
                slideText.setAlpha(0);
                slideText.setCancelToProgress(1f);
                slideText.setEnabled(true);
            }
            recordCircle.resetLockTranslation(lastRecordState == RECORD_STATE_PREPARING);

            recordIsCanceled = false;
            isRecordingStateChanged();

            //ENTER TRANSITION
            AnimatorSet iconChanges = new AnimatorSet();
            iconChanges.playTogether(
                    ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_SCALE, 0),
                    ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_ALPHA, 0),
                    ObjectAnimator.ofFloat(recordDot, View.SCALE_Y, 1),
                    ObjectAnimator.ofFloat(recordDot, View.SCALE_X, 1),
                    ObjectAnimator.ofFloat(recordTimerView, View.TRANSLATION_X, 0),
                    ObjectAnimator.ofFloat(recordTimerView, View.ALPHA, 1)
            );
            iconChanges.playTogether(ObjectAnimator.ofFloat(slideText, View.TRANSLATION_X, 0));
            iconChanges.playTogether(ObjectAnimator.ofFloat(slideText, View.ALPHA, 1));
            if (controlsView != null) {
                iconChanges.playTogether(ObjectAnimator.ofFloat(controlsView, View.ALPHA, 1));
            }
            if (audioVideoSendButton != null) {
                iconChanges.playTogether(ObjectAnimator.ofFloat(audioVideoButtonContainer, View.ALPHA, 0));
            }
            if (botCommandsMenuButton != null) {
                iconChanges.playTogether(
                        ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_Y, 0),
                        ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_X, 0),
                        ObjectAnimator.ofFloat(botCommandsMenuButton, View.ALPHA, 0)
                );
            }

            AnimatorSet viewTransition = new AnimatorSet();
            viewTransition.playTogether(
                    ObjectAnimator.ofFloat(messageEditText, MESSAGE_TEXT_TRANSLATION_X, dictHoldMode ? 0 : dp(20)), // [DICT-VOICE] the text is dictated into it
                    ObjectAnimator.ofFloat(messageEditText, View.ALPHA, dictHoldMode ? 1 : 0),
                    ObjectAnimator.ofFloat(recordedAudioPanel, View.ALPHA, 1f)
            );
            if (fromPause) {
                viewTransition.playTogether(ObjectAnimator.ofFloat(audioTimelineView, View.ALPHA, 0.0f));
//                viewTransition.playTogether(ObjectAnimator.ofFloat(recordedAudioSeekBar, View.ALPHA, 0.0f));
//                viewTransition.playTogether(ObjectAnimator.ofFloat(recordedAudioPlayButton, View.ALPHA, 0.0f));
//                viewTransition.playTogether(ObjectAnimator.ofFloat(recordedAudioBackground, View.ALPHA, 0.0f));
//                viewTransition.playTogether(ObjectAnimator.ofFloat(recordedAudioTimeTextView, View.ALPHA, 0.0f));

                viewTransition.playTogether(ObjectAnimator.ofFloat(recordDeleteImageView, View.ALPHA, 0.0f));
                viewTransition.playTogether(ObjectAnimator.ofFloat(recordDeleteImageView, View.SCALE_X, 0.0f));
                viewTransition.playTogether(ObjectAnimator.ofFloat(recordDeleteImageView, View.SCALE_Y, 0.0f));

                viewTransition.playTogether(ObjectAnimator.ofFloat(videoTimelineView, View.ALPHA, 0));
            }

            if (scheduledButton != null) {
                viewTransition.playTogether(
                    animateScheduledTranslationX(dp(30)),
                    ObjectAnimator.ofFloat(scheduledButton, View.ALPHA, 0f)
                );
            }
            if (attachLayout != null) {
                viewTransition.playTogether(
                        ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_TRANSLATION_X, dp(30)),
                        ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_ALPHA, 0f)
                );
                if (attachButtonAnimator != null) {
                    attachButtonAnimator.cancel();
                    attachButtonAnimator = null;
                }
                viewTransition.playTogether(
                    ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = 0f),
                    ObjectAnimator.ofFloat(attachButton, View.SCALE_X, 0.5f),
                    ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, 0.5f)
                );
            }
            if (sideButtons != null) {
                sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, false, true);
            }

            runningAnimationAudio.playTogether(
                    iconChanges.setDuration(150),
                    viewTransition.setDuration(150),
                    ObjectAnimator.ofFloat(recordCircle, recordCircleScale, 1).setDuration(300)
            );
            if (!fromPause) {
                runningAnimationAudio.playTogether(ObjectAnimator.ofFloat(recordCircle, recordControlsCircleScale, 1).setDuration(300));
            }
            runningAnimationAudio.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animator) {
                    if (animator.equals(runningAnimationAudio)) {
                        runningAnimationAudio = null;
                    }
                    isRecordingStateChanged();
                    slideText.setAlpha(1f);
                    slideText.setTranslationX(0);

                    if (controlsView != null) {
                        controlsView.showTooltipIfNeed();
                    }
                    if (messageEditText != null) {
                        messageEditText.setAlpha(dictHoldMode ? 1f : 0f); // [DICT-VOICE] the dictated text stays seen
                    }
                    if (fromPause) {
                        if (audioTimelineView != null) {
                            audioTimelineView.setVisibility(GONE);
                        }
//                        if (recordedAudioSeekBar != null) {
//                            recordedAudioSeekBar.setVisibility(View.GONE);
//                        }
                        if (recordedAudioPanel != null) {
                            recordedAudioPanel.setVisibility(View.GONE);
                        }
                        isRecordingStateChanged();
                    }
                }
            });
            runningAnimationAudio.setInterpolator(new DecelerateInterpolator());
            runningAnimationAudio.start();
            recordTimerView.start(millisecondsRecorded);
        } else {
            if (recordIsCanceled && recordState == RECORD_STATE_PREPARING) {
                return;
            }
            if (wakeLock != null) {
                try {
                    wakeLock.release();
                    wakeLock = null;
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
            AndroidUtilities.unlockOrientation(parentActivity);
            wasSendTyping = false;
            if (recordInterfaceState == 0) {
                lastRecordState = recordState;
                return;
            }
            accountInstance.getMessagesController().sendTyping(dialog_id, getThreadMessageId(), 2, 0);
            recordInterfaceState = 0;
            if (emojiView != null) {
                emojiView.setEnabled(true);
            }

            boolean shouldShowFastTransition = false;
            if (runningAnimationAudio != null) {
                shouldShowFastTransition = runningAnimationAudio.isRunning();
                if (audioVideoSendButton != null) {
                    audioVideoSendButton.setScaleX(1f);
                    audioVideoSendButton.setScaleY(1f);
                }
                runningAnimationAudio.removeAllListeners();
                runningAnimationAudio.cancel();
            }

            if (recordPannelAnimation != null) {
                recordPannelAnimation.cancel();
            }
            if (messageEditText != null) {
                messageEditText.setVisibility(View.VISIBLE);
            }

            runningAnimationAudio = new AnimatorSet();
            //EXIT TRANSITION
            if (shouldShowFastTransition || recordState == RECORD_STATE_CANCEL_BY_TIME) {
                if (audioVideoSendButton != null) {
                    audioVideoSendButton.setVisibility(View.VISIBLE);
                }
                runningAnimationAudio.playTogether(
                        ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_SCALE, 1),
                        ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_ALPHA, emojiButtonRestricted ? 0.5f : 1.0f),
                        ObjectAnimator.ofFloat(recordDot, View.SCALE_Y, 0),
                        ObjectAnimator.ofFloat(recordDot, View.SCALE_X, 0),
                        ObjectAnimator.ofFloat(recordCircle, recordCircleScale, 0.0f),
                        ObjectAnimator.ofFloat(recordCircle, recordControlsCircleScale, 0.0f),
                        ObjectAnimator.ofFloat(audioVideoButtonContainer, View.ALPHA, 1.0f),
                        ObjectAnimator.ofFloat(recordTimerView, View.ALPHA, 0.0f),
                        ObjectAnimator.ofFloat(audioVideoButtonContainer, View.ALPHA, 1.0f),
                        ObjectAnimator.ofFloat(messageEditText, View.ALPHA, 1),
                        ObjectAnimator.ofFloat(messageEditText, MESSAGE_TEXT_TRANSLATION_X, 0),
                        ObjectAnimator.ofFloat(this, "slideToCancelProgress", 1f)
                );
                if (controlsView != null) {
                    runningAnimationAudio.playTogether(ObjectAnimator.ofFloat(controlsView, View.ALPHA, 0));
                    controlsView.hideHintView();
                }
                if (botCommandsMenuButton != null) {
                    runningAnimationAudio.playTogether(
                            ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_Y, 1),
                            ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_X, 1),
                            ObjectAnimator.ofFloat(botCommandsMenuButton, View.ALPHA, 1)
                    );
                }
                if (audioVideoSendButton != null) {
                    audioVideoSendButton.setScaleX(1f);
                    audioVideoSendButton.setScaleY(1f);
                    runningAnimationAudio.playTogether(ObjectAnimator.ofFloat(audioVideoButtonContainer, View.ALPHA, 1));
                    audioVideoSendButton.setState(isInVideoMode() ? ChatActivityEnterViewAnimatedIconView.State.VIDEO : ChatActivityEnterViewAnimatedIconView.State.VOICE, true);
                }
                if (scheduledButton != null) {
                    runningAnimationAudio.playTogether(
                        animateScheduledTranslationX(0),
                        ObjectAnimator.ofFloat(scheduledButton, View.ALPHA, 1f)
                    );
                }
                if (attachLayout != null) {
                    if (attachButtonAnimator != null) {
                        attachButtonAnimator.cancel();
                        attachButtonAnimator = null;
                    }
                    runningAnimationAudio.playTogether(
                        ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_TRANSLATION_X, 0),
                        ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_ALPHA, 1f)
                    );
                    runningAnimationAudio.playTogether(
                        ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = 1.0f),
                        ObjectAnimator.ofFloat(attachButton, View.SCALE_X, 1.0f),
                        ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, 1.0f)
                    );
                }
                if (sideButtons != null) {
                    sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, false, true);
                }

                recordIsCanceled = true;
                isRecordingStateChanged();
                runningAnimationAudio.setDuration(150);
            } else if (recordState == RECORD_STATE_PREPARING) {
                createRecordAudioPanel();
                createRecordCircle();
                applyNewVoiceStyle(animated);
                if (slideText != null) {
                    slideText.setEnabled(false);
                }
                if (isInVideoMode()) {
//                    if (recordedAudioBackground != null) {
//                        recordedAudioBackground.setVisibility(GONE);
//                    }
//                    if (recordedAudioTimeTextView != null) {
//                        recordedAudioTimeTextView.setVisibility(GONE);
//                    }
//                    if (recordedAudioPlayButton != null) {
//                        recordedAudioPlayButton.setVisibility(GONE);
//                    }
//                    if (recordedAudioSeekBar != null) {
//                        recordedAudioSeekBar.setVisibility(GONE);
//                        isRecordingStateChanged();
//                    }
                    if (audioTimelineView != null) {
                        audioTimelineView.setVisibility(GONE);
                    }
                    if (recordedAudioPanel != null) {
                        recordedAudioPanel.setAlpha(1.0f);
                        recordedAudioPanel.setVisibility(VISIBLE);
                    }
                    if (recordDeleteImageView != null) {
                        recordDeleteImageView.setProgress(0);
                        recordDeleteImageView.stopAnimation();
                    }
                } else {
                    if (videoTimelineView != null) {
                        videoTimelineView.setVisibility(GONE);
                        isRecordingStateChanged();
                    }
//                    if (recordedAudioTimeTextView != null) {
//                        recordedAudioTimeTextView.setVisibility(VISIBLE);
//                        recordedAudioTimeTextView.setAlpha(0f);
//                    }
                    if (recordedAudioPanel != null) {
                        recordedAudioPanel.setVisibility(VISIBLE);
                        recordedAudioPanel.setAlpha(1.0f);
                    }
//                    if (recordedAudioBackground != null) {
//                        recordedAudioBackground.setVisibility(VISIBLE);
//                        recordedAudioBackground.setAlpha(0f);
//                    }
//                    if (recordedAudioPlayButton != null) {
//                        recordedAudioPlayButton.setVisibility(VISIBLE);
//                        recordedAudioPlayButton.setAlpha(0f);
//                    }
//                    if (recordedAudioSeekBar != null) {
//                        recordedAudioSeekBar.setVisibility(VISIBLE);
//                        recordedAudioSeekBar.setAlpha(0f);
//                        isRecordingStateChanged();
//                    }
                    if (audioTimelineView != null) {
                        audioTimelineView.setVisibility(VISIBLE);
                        audioTimelineView.setAlpha(0f);
                    }
                }

                sendButtonVisible = true;
                snapAnimationProgress = 1f;
                lockAnimatedTranslation = startTranslation;
                slideToCancelProgress = 1f;
                if (slideText != null) {
                    slideText.setCancelToProgress(1f);
                }
                if (controlsView != null) {
                    controlsView.invalidate();
                }

                if (recordDeleteImageView != null) {
                    recordDeleteImageView.setAlpha(0f);
                    recordDeleteImageView.setScaleX(0f);
                    recordDeleteImageView.setScaleY(0f);
                    recordDeleteImageView.setProgress(0);
                    recordDeleteImageView.stopAnimation();
                }

                ViewGroup.LayoutParams oldLayoutParams = null;
                ViewGroup parent = null;
                if (!isInVideoMode() && !shouldDrawRecordedAudioPanelInParent) {
                    parent = (ViewGroup) recordedAudioPanel.getParent();
                    oldLayoutParams = recordedAudioPanel.getLayoutParams();
                    parent.removeView(recordedAudioPanel);

                    FrameLayout.LayoutParams newLayoutParams = new FrameLayout.LayoutParams(parent.getMeasuredWidth() - (editingMessageObject == null ? Math.max(0, sendButton.width() - dp(DEFAULT_HEIGHT)) : 0), dp(DEFAULT_HEIGHT));
                    newLayoutParams.gravity = Gravity.BOTTOM;
                    newLayoutParams.leftMargin = dp(7);
                    newLayoutParams.rightMargin = dp(7);
                    sizeNotifierLayout.addView(recordedAudioPanel, newLayoutParams);
                    videoTimelineView.setVisibility(GONE);
                } else {
                    videoTimelineView.setVisibility(VISIBLE);
                }
                isRecordingStateChanged();

                AnimatorSet videoAdditionalAnimations = new AnimatorSet();
                if (!animated) {
                    createRecordPanel();

                    recordCircleScale.set(recordCircle, 1f);
                    recordCircle.setTransformToSeekbar(1f);
                    if (!isInVideoMode()) {
                        if (transformToSeekbar != 0 && audioTimelineView != null) {
                            float step1Time = 0.38f;
                            float step2Time = 0.25f;
                            float step3Time = 1f - step1Time - step2Time;

                            float progressToSeekbarStep3 = Math.max(0, (transformToSeekbar - step1Time - step2Time) / step3Time);
                            progressToSeekbarStep3 = CubicBezierInterpolator.EASE_BOTH.getInterpolation(progressToSeekbarStep3);

//                            seekBarWaveform.setWaveScaling(progressToSeekbarStep3);
//                            recordedAudioTimeTextView.setAlpha(progressToSeekbarStep3);
//                            recordedAudioPlayButton.setAlpha(progressToSeekbarStep3);
//                            recordedAudioPlayButton.setScaleX(progressToSeekbarStep3);
//                            recordedAudioPlayButton.setScaleY(progressToSeekbarStep3);
//                            recordedAudioSeekBar.setAlpha(progressToSeekbarStep3);
//                            recordedAudioSeekBar.invalidate();
                            audioTimelineView.setAlpha(newVoiceActive ? 1f : progressToSeekbarStep3);
                            audioTimelineView.invalidate();
                        }
                    }

                    recordDot.setScaleY(0);
                    recordDot.setScaleX(0);
                    recordTimerView.setAlpha(0f);
                    recordTimerView.setTranslationX(-dp(20));
                    slideText.setAlpha(0);
                    recordDeleteImageView.setAlpha(1f);
                    recordDeleteImageView.setScaleY(1f);
                    recordDeleteImageView.setScaleX(1f);
                    EMOJI_BUTTON_SCALE.set(emojiButton, 0f);
                    EMOJI_BUTTON_ALPHA.set(emojiButton, 0f);
                    messageEditText.setAlpha(0f);

                    if (audioVideoSendButton != null) {
                        audioVideoSendButton.setState(isInVideoMode() ? ChatActivityEnterViewAnimatedIconView.State.VIDEO : ChatActivityEnterViewAnimatedIconView.State.VOICE, animated);
                        audioVideoButtonContainer.setAlpha(1f);
                        audioVideoButtonContainer.setScaleX(1f);
                        audioVideoButtonContainer.setScaleY(1f);
                    }
                    if (botCommandsMenuButton != null) {
                        botCommandsMenuButton.setAlpha(0f);
                        botCommandsMenuButton.setScaleX(0f);
                        botCommandsMenuButton.setScaleY(0f);
                    }

                    if (isInVideoMode()) {
//                        recordedAudioTimeTextView.setAlpha(1f);
                        videoTimelineView.setAlpha(1f);
                    }

                    ViewGroup finalParent = parent;
                    ViewGroup.LayoutParams finalOldLayoutParams = oldLayoutParams;
                    if (finalParent != null) {
                        sizeNotifierLayout.removeView(recordedAudioPanel);
                        finalParent.addView(recordedAudioPanel, finalOldLayoutParams);
                    }
                    recordedAudioPanel.setAlpha(1.0f);
//                    recordedAudioBackground.setAlpha(1f);
//                    recordedAudioTimeTextView.setAlpha(1f);
//                    recordedAudioPlayButton.setAlpha(1f);
//                    recordedAudioPlayButton.setScaleY(1f);
//                    recordedAudioPlayButton.setScaleX(1f);
//                    recordedAudioSeekBar.setAlpha(1f);
                    audioTimelineView.setAlpha(1f);

                    emojiButtonAlpha = emojiButtonScale = 0f;
                    updateEmojiButtonParams();

                    isRecordingStateChanged();
                } else {
                    audioTimelineView.setAllowDraw(false);
                    ValueAnimator transformToSeekbar = ValueAnimator.ofFloat(0, 1f);
                    transformToSeekbar.addUpdateListener(animation -> {
                        float value = (float) animation.getAnimatedValue();
                        recordCircle.setTransformToSeekbar(value);
                        if (!isInVideoMode()) {
                            audioTimelineView.setAlpha(newVoiceActive ? 1f : recordCircle.getTransformToSeekbarProgressStep3());
                            audioTimelineView.invalidate();
                        }
                        isRecordingStateChanged();
                    });
                    transformToSeekbar.addListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            audioTimelineView.setAllowDraw(true);
                            recordCircle.setTransformToSeekbar(1);
                            isRecordingStateChanged();
                        }
                    });
                    transformToSeekbar.setDuration(isInVideoMode() ? 490 : newVoiceActive ? 560 : 580);
                    if (newVoiceActive && !isInVideoMode()) transformToSeekbar.setInterpolator(new android.view.animation.LinearInterpolator()); // [DICTATION] drop paces itself

                    AnimatorSet iconsAnimator = new AnimatorSet();

                    iconsAnimator.playTogether(
                            ObjectAnimator.ofFloat(recordDot, View.SCALE_Y, 0),
                            ObjectAnimator.ofFloat(recordDot, View.SCALE_X, 0),
                            ObjectAnimator.ofFloat(recordTimerView, View.ALPHA, 0.0f),
                            ObjectAnimator.ofFloat(recordTimerView, View.TRANSLATION_X, -dp(20)),
                            ObjectAnimator.ofFloat(slideText, View.ALPHA, 0),
                            ObjectAnimator.ofFloat(recordDeleteImageView, View.ALPHA, 1),
                            ObjectAnimator.ofFloat(recordDeleteImageView, View.SCALE_Y, 1f),
                            ObjectAnimator.ofFloat(recordDeleteImageView, View.SCALE_X, 1f),
                            ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_SCALE, 0),
                            ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_ALPHA, 0),
                            ObjectAnimator.ofFloat(messageEditText, View.ALPHA, 0)
                    );
                    if (recordDeleteImageView != null) {
                        recordDeleteImageView.setAlpha(0f);
                        recordDeleteImageView.setScaleX(0f);
                        recordDeleteImageView.setScaleY(0f);
                    }
                    if (audioVideoSendButton != null) {
                        iconsAnimator.playTogether(
                            ObjectAnimator.ofFloat(audioVideoButtonContainer, View.ALPHA, 1),
                            ObjectAnimator.ofFloat(audioVideoButtonContainer, View.SCALE_X, 1),
                            ObjectAnimator.ofFloat(audioVideoButtonContainer, View.SCALE_Y, 1)
                        );
                        audioVideoSendButton.setState(isInVideoMode() ? ChatActivityEnterViewAnimatedIconView.State.VIDEO : ChatActivityEnterViewAnimatedIconView.State.VOICE, true);
                    }
                    if (botCommandsMenuButton != null) {
                        iconsAnimator.playTogether(
                                ObjectAnimator.ofFloat(botCommandsMenuButton, View.ALPHA, 0),
                                ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_X, 0),
                                ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_Y, 0)
                        );
                    }
                    iconsAnimator.addListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (audioVideoSendButton != null) {
                                audioVideoSendButton.setScaleX(1f);
                                audioVideoSendButton.setScaleY(1f);
                            }
                        }
                    });

                    // [DICTATION] drop: "Cancel" + timer leave BEFORE the stretching strip reaches them
                    final boolean dropFx = newVoiceActive && !isInVideoMode();
                    iconsAnimator.setDuration(dropFx ? 120 : 150);
                    iconsAnimator.setStartDelay(dropFx ? 0 : 150);

                    if (isInVideoMode()) {
//                        recordedAudioTimeTextView.setAlpha(0);
                        videoTimelineView.setAlpha(0);
                        videoAdditionalAnimations.playTogether(
//                            ObjectAnimator.ofFloat(recordedAudioTimeTextView, View.ALPHA, 1),
                            ObjectAnimator.ofFloat(videoTimelineView, View.ALPHA, 1)
                        );
                        videoAdditionalAnimations.setDuration(150);
                        videoAdditionalAnimations.setStartDelay(430);
                    }

                    runningAnimationAudio.playTogether(
                            iconsAnimator,
                            transformToSeekbar,
                            videoAdditionalAnimations
                    );

                    ViewGroup finalParent = parent;
                    ViewGroup.LayoutParams finalOldLayoutParams = oldLayoutParams;
                    runningAnimationAudio.addListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (finalParent != null) {
                                sizeNotifierLayout.removeView(recordedAudioPanel);
                                finalParent.addView(recordedAudioPanel, finalOldLayoutParams);
                            }
                            recordedAudioPanel.setAlpha(1.0f);
//                            recordedAudioBackground.setAlpha(1f);
//                            recordedAudioTimeTextView.setAlpha(1f);
//                            recordedAudioPlayButton.setAlpha(1f);
//                            recordedAudioPlayButton.setScaleY(1f);
//                            recordedAudioPlayButton.setScaleX(1f);
//                            recordedAudioSeekBar.setAlpha(1f);
                            audioTimelineView.setAlpha(1f);

                            emojiButtonAlpha = emojiButtonScale = 0f;
                            updateEmojiButtonParams();

                            if (botCommandsMenuButton != null) {
                                botCommandsMenuButton.setAlpha(0f);
                                botCommandsMenuButton.setScaleX(0f);
                                botCommandsMenuButton.setScaleY(0f);
                            }

                            if (controlsView != null && onceVisible && !voiceOnce && (MessagesController.getGlobalMainSettings().getInt("voiceoncehint", 0) < 3)) {
                                controlsView.showOnceHint();
                            }
                        }
                    });
                }

            } else if (recordState == RECORD_STATE_CANCEL || recordState == RECORD_STATE_CANCEL_BY_GESTURE) {
                if (audioVideoSendButton != null) {
                    audioVideoSendButton.setVisibility(View.VISIBLE);
                }
                recordIsCanceled = true;
                isRecordingStateChanged();
                final Animator vtSeq = createRecordCancelDust(); // [VOICE-TRASH] dot → bin, button → dust → bin → smiley
                AnimatorSet iconsAnimator = new AnimatorSet();
                if (vtSeq == null)
                iconsAnimator.playTogether(
                        ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_SCALE, 1),
                        ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_ALPHA, emojiButtonRestricted ? 0.5f : 1.0f),
                        ObjectAnimator.ofFloat(recordDot, View.SCALE_Y, 0),
                        ObjectAnimator.ofFloat(recordDot, View.SCALE_X, 0)
                );
                if (controlsView != null) {
                    // user 11-13: the pause / once pills hung on for 0.7 s after the circle had gone, then slid down — they
                    // now leave right away with the circle
                    final ObjectAnimator pillsOut = ObjectAnimator.ofFloat(controlsView, View.ALPHA, 0);
                    pillsOut.setDuration(160);
                    pillsOut.setInterpolator(CubicBezierInterpolator.EASE_OUT);
                    runningAnimationAudio.playTogether(pillsOut);
                    controlsView.hideHintView();
                }

                if (botCommandsMenuButton != null) {
                    iconsAnimator.playTogether(
                            ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_Y, 1),
                            ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_X, 1),
                            ObjectAnimator.ofFloat(botCommandsMenuButton, View.ALPHA, 1));
                }
                AnimatorSet recordTimer = new AnimatorSet();
                if (vtSeq != null) { // [VOICE-TRASH] the slide text fades at once, in place (the dust passes over it)
                    recordTimer.playTogether(ObjectAnimator.ofFloat(slideText, View.ALPHA, 0.0f));
                } else
                recordTimer.playTogether(
                        ObjectAnimator.ofFloat(recordTimerView, View.ALPHA, 0.0f),
                        ObjectAnimator.ofFloat(recordTimerView, View.TRANSLATION_X, -dp(20)),
                        ObjectAnimator.ofFloat(slideText, View.ALPHA, 0.0f),
                        ObjectAnimator.ofFloat(slideText, View.TRANSLATION_X, -dp(20))
                );

                if (recordState != RECORD_STATE_CANCEL_BY_GESTURE) {
                    audioVideoButtonContainer.setScaleX(0);
                    audioVideoButtonContainer.setScaleY(0);

                    if (attachButton != null && attachButton.getVisibility() == View.VISIBLE) {
                        attachButton.setScaleX(0.5f);
                        attachButton.setScaleY(0.5f);
                    }

                    if (botButton != null && botButton.getVisibility() == View.VISIBLE) {
                        botButton.setScaleX(0);
                        botButton.setScaleY(0);
                    }

                    iconsAnimator.playTogether(
                            ObjectAnimator.ofFloat(this, "slideToCancelProgress", 1f),
                            ObjectAnimator.ofFloat(audioVideoButtonContainer, View.SCALE_X, 1f),
                            ObjectAnimator.ofFloat(audioVideoButtonContainer, View.SCALE_Y, 1f),
                            ObjectAnimator.ofFloat(audioVideoButtonContainer, View.ALPHA, 1f)
                    );
                    if (attachLayout != null) {
                        if (attachButtonAnimator != null) {
                            attachButtonAnimator.cancel();
                            attachButtonAnimator = null;
                        }
                        iconsAnimator.playTogether(
                            ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_ALPHA, 1f),
                            ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_TRANSLATION_X, 0)
                        );
                        iconsAnimator.playTogether(
                            ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = 1.0f),
                            ObjectAnimator.ofFloat(attachButton, View.SCALE_X, 1.0f),
                            ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, 1.0f)
                        );
                    }
                    if (sideButtons != null) {
                        sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, false, true);
                    }
                    if (botButton != null) {
                        iconsAnimator.playTogether(
                                ObjectAnimator.ofFloat(botButton, View.SCALE_X, 1f),
                                ObjectAnimator.ofFloat(botButton, View.SCALE_Y, 1f)
                        );
                    }
                    if (audioVideoSendButton != null) {
                        iconsAnimator.playTogether(ObjectAnimator.ofFloat(audioVideoButtonContainer, View.ALPHA, 1));
                        iconsAnimator.playTogether(ObjectAnimator.ofFloat(audioVideoButtonContainer, View.SCALE_X, 1));
                        iconsAnimator.playTogether(ObjectAnimator.ofFloat(audioVideoButtonContainer, View.SCALE_Y, 1));
                        audioVideoSendButton.setState(isInVideoMode() ? ChatActivityEnterViewAnimatedIconView.State.VIDEO : ChatActivityEnterViewAnimatedIconView.State.VOICE, true);
                    }
                    if (scheduledButton != null) {
                        iconsAnimator.playTogether(
                            ObjectAnimator.ofFloat(scheduledButton, View.ALPHA, 1f),
                            animateScheduledTranslationX(0)
                        );
                    }
                } else {
                    AnimatorSet icons2 = new AnimatorSet();
                    if (recordState != RECORD_STATE_CANCEL_BY_GESTURE) {
                        // [DICTATION] by gesture the returning record circle hands off to the mic itself (full opacity at landing)
                        icons2.playTogether(ObjectAnimator.ofFloat(audioVideoButtonContainer, View.ALPHA, 1.0f));
                    }
                    if (attachLayout != null) {
                        if (attachButtonAnimator != null) {
                            attachButtonAnimator.cancel();
                            attachButtonAnimator = null;
                        }
                        icons2.playTogether(
                            ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_TRANSLATION_X, 0),
                            ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_ALPHA, 1f)
                        );
                        icons2.playTogether(
                            ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = 1.0f),
                            ObjectAnimator.ofFloat(attachButton, View.SCALE_X, 1.0f),
                            ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, 1.0f)
                        );
                    }
                    if (sideButtons != null) {
                        sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, false, true);
                    }
                    if (scheduledButton != null) {
                        icons2.playTogether(
                            ObjectAnimator.ofFloat(scheduledButton, View.ALPHA, 1f),
                            animateScheduledTranslationX(0)
                        );
                    }

                    icons2.setDuration(150);
                    icons2.setStartDelay(110);
                    icons2.addListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            super.onAnimationEnd(animation);
                            if (audioVideoSendButton != null) {
                                audioVideoSendButton.setAlpha(1f);
                            }
                            if (audioVideoButtonContainer != null) audioVideoButtonContainer.setAlpha(1f); // safety net
                        }
                    });
                    runningAnimationAudio.playTogether(icons2);
                }

                iconsAnimator.setDuration(150);
                iconsAnimator.setStartDelay(dictCancelling ? 0 : 700); // [DICTATION] no wait for a trash animation

                recordTimer.setDuration(dictCancelling ? 110 : vtSeq != null ? 140 : 200);
                recordTimer.setStartDelay(dictCancelling || vtSeq != null ? 0 : 200);
                if (vtSeq != null && recordTimerView != null) {
                    // [VOICE-TRASH] the timer goes at once and nearly in place (it used to slide 20 dp over the bin)
                    recordTimerView.animate().cancel();
                    recordTimerView.setPivotX(0);
                    recordTimerView.setPivotY(recordTimerView.getHeight() / 2f);
                    final AnimatorSet timerOut = new AnimatorSet();
                    timerOut.playTogether(
                        ObjectAnimator.ofFloat(recordTimerView, View.ALPHA, 0f),
                        ObjectAnimator.ofFloat(recordTimerView, View.TRANSLATION_X, recordTimerView.getTranslationX() - dp(6)),
                        ObjectAnimator.ofFloat(recordTimerView, View.SCALE_X, 0.94f),
                        ObjectAnimator.ofFloat(recordTimerView, View.SCALE_Y, 0.94f)
                    );
                    timerOut.setDuration(140);
                    timerOut.setInterpolator(CubicBezierInterpolator.EASE_OUT);
                    runningAnimationAudio.playTogether(timerOut);
                }

                messageTextTranslationX = 0;
                updateMessageTextParams();

                ObjectAnimator messageEditTextAniamtor = ObjectAnimator.ofFloat(messageEditText, View.ALPHA, 1);
                messageEditTextAniamtor.setStartDelay(dictCancelling ? 110 : emojiButtonPaddingAlpha == 1f ? 300 : 700);
                messageEditTextAniamtor.setDuration(200);
                if (vtSeq != null) {
                    // [VOICE-TRASH] the placeholder comes in as the dust clears the field
                    messageEditTextAniamtor.setStartDelay((long) Math.max(300, vtCloseAt - 120));
                    messageEditTextAniamtor.setDuration(320);
                    messageEditTextAniamtor.setInterpolator(CubicBezierInterpolator.EASE_OUT);
                    runningAnimationAudio.playTogether(vtSeq);
                    final Animator mic = vtMicIn();
                    if (mic != null) runningAnimationAudio.playTogether(mic);
                }

                runningAnimationAudio.playTogether(
                        iconsAnimator,
                        recordTimer,
                        messageEditTextAniamtor,
                        ObjectAnimator.ofFloat(this, "lockAnimatedTranslation", startTranslation).setDuration(200)
                );

                if (recordState == RECORD_STATE_CANCEL_BY_GESTURE) {
                    recordCircle.canceledByGesture();
                    ObjectAnimator cancel = ObjectAnimator.ofFloat(this, "slideToCancelProgress", 1f).setDuration(200);
                    cancel.setInterpolator(CubicBezierInterpolator.EASE_BOTH);
                    runningAnimationAudio.playTogether(cancel);
                } else {
                    Animator recordCircleAnimator = ObjectAnimator.ofFloat(this, "exitTransition", 1.0f);
                    recordCircleAnimator.setDuration(dictCancelling ? 280 : 360);
                    recordCircleAnimator.setStartDelay(dictCancelling ? 0 : 490); // [DICTATION] hands over to the stop button at once
                    runningAnimationAudio.playTogether(
                            recordCircleAnimator
                    );
                }
                if (recordDot != null) {
                    if (dictCancelling) {
                        // [DICTATION] no trash: the dictation controls morph this dot into ✕ from this very frame
                        recordDot.setScaleX(0);
                        recordDot.setScaleY(0);
                    } else if (vtSeq == null) { // [VOICE-TRASH] (else the dot is already turning into the bin)
                        recordDot.playDeleteAnimation();
                    }
                }
            } else {

                if (audioVideoSendButton != null) {
                    audioVideoSendButton.setVisibility(View.VISIBLE);
                }

                AnimatorSet iconsAnimator = new AnimatorSet();
                iconsAnimator.playTogether(
                        ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_SCALE, 1),
                        ObjectAnimator.ofFloat(emojiButton, EMOJI_BUTTON_ALPHA, emojiButtonRestricted ? 0.5f : 1.0f),
                        ObjectAnimator.ofFloat(recordDot, View.SCALE_Y, 0),
                        ObjectAnimator.ofFloat(recordDot, View.SCALE_X, 0),
                        ObjectAnimator.ofFloat(audioVideoButtonContainer, View.ALPHA, 1.0f)
                );
                if (controlsView != null) {
                    iconsAnimator.playTogether(ObjectAnimator.ofFloat(controlsView, View.ALPHA, 0));
                    controlsView.hideHintView();
                }
                if (botCommandsMenuButton != null) {
                    iconsAnimator.playTogether(
                            ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_Y, 1),
                            ObjectAnimator.ofFloat(botCommandsMenuButton, View.SCALE_X, 1),
                            ObjectAnimator.ofFloat(botCommandsMenuButton, View.ALPHA, 1));
                }
                if (audioVideoSendButton != null) {
                    audioVideoSendButton.setScaleX(1f);
                    audioVideoSendButton.setScaleY(1f);
                    iconsAnimator.playTogether(ObjectAnimator.ofFloat(audioVideoButtonContainer, View.ALPHA, 1));
                    audioVideoSendButton.setState(isInVideoMode() ? ChatActivityEnterViewAnimatedIconView.State.VIDEO : ChatActivityEnterViewAnimatedIconView.State.VOICE, true);
                }
                if (attachLayout != null) {
                    if (attachButtonAnimator != null) {
                        attachButtonAnimator.cancel();
                        attachButtonAnimator = null;
                    }
                    attachLayoutTranslationX = 0;
                    updateAttachLayoutParams();
                    iconsAnimator.playTogether(
                        ObjectAnimator.ofFloat(attachLayout, ATTACH_LAYOUT_ALPHA, 1f)
                    );
                    iconsAnimator.playTogether(
                        ObjectAnimator.ofFloat(attachButton, View.ALPHA, attachButtonAlpha = 1.0f),
                        ObjectAnimator.ofFloat(attachButton, View.SCALE_X, 1.0f),
                        ObjectAnimator.ofFloat(attachButton, View.SCALE_Y, 1.0f)
                    );
                }
                if (sideButtons != null) {
                    sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, false, true);
                }
                if (scheduledButton != null) {
                    iconsAnimator.playTogether(
                        ObjectAnimator.ofFloat(scheduledButton, View.ALPHA, 1f),
                        animateScheduledTranslationX(0)
                    );
                }

                iconsAnimator.setDuration(150);
                iconsAnimator.setStartDelay(200);

                AnimatorSet recordTimer = new AnimatorSet();
                recordTimer.playTogether(
                        ObjectAnimator.ofFloat(recordTimerView, View.ALPHA, 0.0f),
                        ObjectAnimator.ofFloat(recordTimerView, View.TRANSLATION_X, dp(40)),
                        ObjectAnimator.ofFloat(slideText, View.ALPHA, 0.0f),
                        ObjectAnimator.ofFloat(slideText, View.TRANSLATION_X, dp(40))
                );

                recordTimer.setDuration(150);
                Animator recordCircleAnimator = ObjectAnimator.ofFloat(this, "exitTransition", 1.0f);
                recordCircleAnimator.setDuration(messageTransitionIsRunning ? 220 : 360);

                messageTextTranslationX = 0;
                updateMessageTextParams();

                ObjectAnimator messageEditTextAniamtor = ObjectAnimator.ofFloat(messageEditText, View.ALPHA, 1);
                messageEditTextAniamtor.setStartDelay(emojiButtonPaddingAlpha == 1f ? 150 : 450);
                messageEditTextAniamtor.setDuration(200);

                runningAnimationAudio.playTogether(
                        iconsAnimator,
                        recordTimer,
                        messageEditTextAniamtor,
                        recordCircleAnimator
                );
            }
            runningAnimationAudio.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animator) {
                    if (animator.equals(runningAnimationAudio)) {
                        if (recordState != RECORD_STATE_PREPARING && messageEditText != null && !AndroidUtilities.isAccessibilityScreenReaderEnabled()) {
                            messageEditText.requestFocus();
                        }
                        cancelRecordInterfaceInternal();
                        if (recordState != RECORD_STATE_PREPARING) {
                            if (controlsView != null) {
                                controlsView.setVisibility(GONE);
                            }
                            if (recordCircle != null) {
                                recordCircle.setSendButtonInvisible();
                            }
                        }
                    }
                }
            });
            runningAnimationAudio.start();
            if (recordTimerView != null) {
                recordTimerView.stop();
            }
        }
        delegate.onAudioVideoInterfaceUpdated();
        updateSendAsButton();
        lastRecordState = recordState;
    }

    private void cancelRecordInterfaceInternal() {
        if (recordPanel != null) {
            recordPanel.setVisibility(GONE);
        }
        if (recordCircle != null) {
            recordCircle.setVisibility(GONE);
        }
        runningAnimationAudio = null;
        isRecordingStateChanged();
//        if (recordedAudioBackground != null) {
//            recordedAudioBackground.setAlpha(1f);
//        }
        if (attachLayout != null) {
            attachLayoutTranslationX = 0;
            updateAttachLayoutParams();
        }
        if (slideText != null) {
            slideText.setCancelToProgress(0f);
        }

        delegate.onAudioVideoInterfaceUpdated();
        updateSendAsButton();
    }

    protected void isRecordingStateChanged() {

    }

    private void createRecordPanel() {
        if (recordPanel != null || getContext() == null) {
            return;
        }

        recordPanel = new FrameLayout(getContext()) {
            @Override
            public boolean onTouchEvent(MotionEvent event) {
                return super.onTouchEvent(event);
            }
        };
        recordPanel.setClipChildren(false);
        recordPanel.setVisibility(GONE);
        messageEditTextContainer.addView(recordPanel, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, DEFAULT_HEIGHT));
        recordPanel.setOnTouchListener((v, event) -> true);
        recordPanel.addView(slideText = new SlideTextView(getContext()), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.NO_GRAVITY, 45, 0, 0, 0));

        recordTimeContainer = new LinearLayout(getContext());
        recordTimeContainer.setOrientation(LinearLayout.HORIZONTAL);
        recordTimeContainer.setPadding(dp(13), 0, 0, 0);
        recordTimeContainer.setFocusable(false);

        recordTimeContainer.addView(recordDot = new RecordDot(getContext()), LayoutHelper.createLinear(28, 28, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
        recordDot.setDictBin(dictHoldMode);
        recordDot.setOnClickListener(v -> { // [DICT-VOICE] the bin: discards the locked dictation (held, the finger is busy)
            if (dictHoldMode && recordingAudioVideo && recordCircle != null && recordCircle.isSendButtonVisible()) dictVoiceDiscard();
        });
        recordTimeContainer.addView(recordTimerView = new TimerView(getContext()), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER_VERTICAL, 6, 0, 0, 0));

        recordPanel.addView(recordTimeContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER_VERTICAL));
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (recordingAudioVideo) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (ev.getAction() == MotionEvent.ACTION_DOWN) {
            final View child = AndroidUtilities.findChildViewUnder(this, ev.getX(), ev.getY());
            if (child != birthdayHint && child != aiHint) {
                hideHints();
            }
        }
        return super.onInterceptTouchEvent(ev);
    }

    public void setDelegate(ChatActivityEnterViewDelegate chatActivityEnterViewDelegate) {
        delegate = chatActivityEnterViewDelegate;
    }

    public void setCommand(MessageObject messageObject, String command, boolean longPress, boolean username) {
        if (command == null || getVisibility() != VISIBLE || messageEditText == null) {
            return;
        }
        if (longPress) {
            String text = messageEditText.getText().toString();
            TLRPC.User user = messageObject != null && DialogObject.isChatDialog(dialog_id) ? accountInstance.getMessagesController().getUser(messageObject.messageOwner.from_id.user_id) : null;
            if ((botCount != 1 || username) && user != null && user.bot && !command.contains("@")) {
                text = String.format(Locale.US, "%s@%s", command, UserObject.getPublicUsername(user)) + " " + text.replaceFirst("^/[a-zA-Z@\\d_]{1,255}(\\s|$)", "");
            } else {
                text = command + " " + text.replaceFirst("^/[a-zA-Z@\\d_]{1,255}(\\s|$)", "");
            }
            ignoreTextChange = true;
            messageEditText.setText(text);
            messageEditText.setSelection(messageEditText.getText().length());
            ignoreTextChange = false;
            if (delegate != null) {
                delegate.onTextChanged(messageEditText.getText(), true, false);
            }
            if (!keyboardVisible && currentPopupContentType == -1) {
                openKeyboard();
            }
        } else {
            if (slowModeTimer > 0 && !isInScheduleMode()) {
                if (delegate != null) {
                    delegate.onUpdateSlowModeButton(slowModeButton, true, slowModeButton.getText());
                }
                return;
            }
            TLRPC.User user = messageObject != null && DialogObject.isChatDialog(dialog_id) ? accountInstance.getMessagesController().getUser(messageObject.messageOwner.from_id.user_id) : null;
            SendMessagesHelper.SendMessageParams sendMessageParams;
            if ((botCount != 1 || username) && user != null && user.bot && !command.contains("@")) {
                sendMessageParams = SendMessagesHelper.SendMessageParams.of(String.format(Locale.US, "%s@%s", command, UserObject.getPublicUsername(user)), dialog_id, replyingMessageObject, getThreadMessage(), null, false, null, null, null, true, 0, 0, null, false);
            } else {
                sendMessageParams = SendMessagesHelper.SendMessageParams.of(command, dialog_id, replyingMessageObject, getThreadMessage(), null, false, null, null, null, true, 0, 0, null, false);
            }
            sendMessageParams.sendMessageChatArguments = parentFragment != null ? parentFragment.getMessageChatSendParams() : null;
            sendMessageParams.effect_id = effectId;
            sendButton.setEffect(effectId = 0);
            applyStoryToSendMessageParams(sendMessageParams);
            SendMessagesHelper.getInstance(currentAccount).sendMessage(sendMessageParams);
        }
    }

    public void setEditingBusinessLink(TL_account.TL_businessChatLink businessLink) {
        editingBusinessLink = businessLink;
        updateFieldHint(false);
        if (editingBusinessLink != null) {
            if (doneButtonAnimation != null) {
                doneButtonAnimation.cancel();
                doneButtonAnimation = null;
            }
            createDoneButton(true);
            doneButton.setOnClickListener(view -> saveBusinessLink());

            doneButton.setContentDescription(getString(R.string.Done));
            doneButton.setVisibility(View.VISIBLE);
            doneButton.setScaleX(0.1f);
            doneButton.setScaleY(0.1f);
            doneButton.setAlpha(0.0f);
            doneButton.animate().alpha(1f).scaleX(1).scaleY(1).setDuration(150).setInterpolator(CubicBezierInterpolator.DEFAULT).start();

            currentLimit = accountInstance.getMessagesController().getMaxMessageLength();
            final Paint.FontMetricsInt fontMetricsInt;
            Paint paint = null;
            if (messageEditText != null) {
                paint = messageEditText.getPaint();
            }
            if (paint == null) {
                paint = new TextPaint();
                paint.setTextSize(dp(18));
            }
            fontMetricsInt = paint.getFontMetricsInt();

            ArrayList<TLRPC.MessageEntity> entities = editingBusinessLink.entities;
            if (entities != null && businessLink.message != null) {
                CharSequence spannableText = applyMessageEntities(entities, businessLink.message, fontMetricsInt);
                setFieldText(spannableText);
            } else if (businessLink.message != null) {
                setFieldText(businessLink.message);
            }
            lastSavedBusinessLinkMessage = calculateBusinessLinkPresetMessage();

            setAllowStickersAndGifs(true, false, false);
            getSendButtonInternal().setVisibility(GONE);
            setSlowModeButtonVisible(false);
            cancelBotButton.setVisibility(GONE);
            audioVideoButtonContainer.setVisibility(GONE);
            if (attachLayout != null) {
                attachLayout.setVisibility(GONE);
            }
            if (attachButton != null) {
                attachButton.setAlpha(attachButtonAlpha = 0.0f);
                attachButton.setScaleX(0.5f);
                attachButton.setScaleY(0.5f);
            }
            sendButtonContainer.setVisibility(GONE);
            if (scheduledButton != null) {
                scheduledButton.setVisibility(GONE);
            }
        }
    }

    private boolean captionAbove;
    private long effectId;

    public void setEffectId(long effectId) {
        this.effectId = effectId;
        if (sendButton != null) {
            sendButton.setEffect(effectId);
        }
    }

    public long getEffectId() {
        return effectId;
    }

    private MessageObject editingMessageObjectPreview(MessageObject msg, boolean applyCaption) {
        MessageObject previewMessage = new MessageObject(msg.currentAccount, msg.messageOwner, true, true) {
            @Override
            public boolean isOutOwner() {
                return true;
            }

            @Override
            public boolean needDrawShareButton() {
                return false;
            }
        };
        if (applyCaption) {
            CharSequence[] text = new CharSequence[] { messageEditText == null ? "" : messageEditText.getTextToUse() };
            ArrayList<TLRPC.MessageEntity> entities = MediaDataController.getInstance(currentAccount).getEntities(text, true);
            String message = text[0].toString();
            CharSequence cs = new SpannableStringBuilder(message);
            MessageObject.addEntitiesToText(cs, entities, true, true, false, true);
            cs = Emoji.replaceEmoji(cs, Theme.chat_msgTextPaint.getFontMetricsInt(), false, null);
            cs = MessageObject.replaceAnimatedEmoji(cs, entities, Theme.chat_msgTextPaint.getFontMetricsInt());
            previewMessage.caption = cs;
        }
        return previewMessage;
    }

    public void setEditingMessageObject(MessageObject messageObject, MessageObject.GroupedMessages groupedMessages, boolean caption) {
        if (audioToSend != null || videoToSendMessageObject != null || editingMessageObject == messageObject) {
            return;
        }
        createMessageEditText();
        boolean hadEditingMessage = editingMessageObject != null;
        editingMessageObject = messageObject;
        editingCaption = caption;
        CharSequence textToSetWithKeyboard;
        if (editingMessageObject != null) {
            captionAbove = groupedMessages != null ? groupedMessages.captionAbove : messageObject.messageOwner.invert_media;
            if (doneButtonAnimation != null) {
                doneButtonAnimation.cancel();
                doneButtonAnimation = null;
            }
            createDoneButton(false);
            doneButton.setOnClickListener(view -> doneEditingMessage());

            if (editingMessageObject.needResendWhenEdit() && paidMessagesPrice > 0) {
                doneButton.setStarsPrice(paidMessagesPrice, 1, true);
                doneButton.setLayoutParams(LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.BOTTOM | Gravity.RIGHT));
                doneButton.requestLayout();
            } else {
                doneButton.setStarsPrice(0, 1, true);
                doneButton.setLayoutParams(LayoutHelper.createFrame(DEFAULT_HEIGHT, DEFAULT_HEIGHT, Gravity.BOTTOM | Gravity.RIGHT));
                doneButton.requestLayout();
            }

            doneButton.setOnLongClickListener(v -> {
                if (messageObject.isMediaEmpty()) return false;
                if (messageEditText == null || TextUtils.isEmpty(messageEditText.getTextToUse())) return false;
                if (groupedMessages != null && (!groupedMessages.hasCaption || groupedMessages.isDocuments)) return false;
                if (messageObject != null && messageObject.type != MessageObject.TYPE_PHOTO && messageObject.type != MessageObject.TYPE_VIDEO && messageObject.type != MessageObject.TYPE_GIF) return false;

                MessageSendPreview sendPreview = new MessageSendPreview(getContext(), resourcesProvider);
                sendPreview.allowRelayout = true;

                ArrayList<MessageObject> messageObjects = new ArrayList<>();
                if (groupedMessages != null) {
                    for (int i = 0; i < groupedMessages.messages.size(); ++i) {
                        messageObjects.add(editingMessageObjectPreview(groupedMessages.messages.get(i), i == 0));
                    }
                } else {
                    messageObjects.add(editingMessageObjectPreview(messageObject, true));
                }
                sendPreview.setMessageObjects(messageObjects);

                ItemOptions options = ItemOptions.makeOptions(sizeNotifierLayout, resourcesProvider, doneButton);
                MessagePreviewView.ToggleButton button = new MessagePreviewView.ToggleButton(
                        getContext(),
                        R.raw.position_below, getString(R.string.CaptionAbove),
                        R.raw.position_above, getString(R.string.CaptionBelow),
                        resourcesProvider
                );
                button.setState(!captionAbove, false);
                button.setOnClickListener(v2 -> {
                    captionAbove = !captionAbove;
                    for (int i = 0; i < messageObjects.size(); ++i) {
                        messageObjects.get(i).messageOwner.invert_media = captionAbove;
                    }
                    button.setState(!captionAbove, true);
                    if (!messageObjects.isEmpty()) {
                        sendPreview.changeMessage(messageObjects.get(0));
                    }
                    sendPreview.scrollTo(!captionAbove);
                });
                options.addView(button);
                options.setupSelectors();
                sendPreview.setItemOptions(options);
                sendPreview.setSendButton(doneButton, false, v2 -> {
                    if (groupedMessages != null) {
                        for (MessageObject msg : groupedMessages.messages) {
                            msg.messageOwner.invert_media = captionAbove;
                        }
                        groupedMessages.calculate();
                    } else {
                        messageObject.messageOwner.invert_media = captionAbove;
                    }
                    doneEditingMessage();
                    sendPreview.dismiss(true);
                    captionAbove = false;
                });
                sendPreview.show();

                return true;
            });

            doneButton.setVisibility(View.VISIBLE);
            doneButton.setScaleX(0.1f);
            doneButton.setScaleY(0.1f);
            doneButton.setAlpha(0.0f);
            doneButton.animate().alpha(1f).scaleX(1).scaleY(1).setDuration(150).setInterpolator(CubicBezierInterpolator.DEFAULT).start();

            CharSequence editingText;
            if (caption) {
                currentLimit = accountInstance.getMessagesController().getCaptionMaxLengthLimit();
                editingText = editingMessageObject.caption;
            } else {
                currentLimit = accountInstance.getMessagesController().getMaxMessageLength();
                editingText = editingMessageObject.messageText;
            }
            if (editingText != null) {
                final Paint.FontMetricsInt fontMetricsInt;
                Paint paint = null;
                if (messageEditText != null) {
                    paint = messageEditText.getPaint();
                }
                if (paint == null) {
                    paint = new TextPaint();
                    paint.setTextSize(dp(18));
                }
                fontMetricsInt = paint.getFontMetricsInt();

                ArrayList<TLRPC.MessageEntity> entities = editingMessageObject.messageOwner.entities;
                textToSetWithKeyboard = applyMessageEntities(entities, editingText, fontMetricsInt);
            } else {
                textToSetWithKeyboard = "";
            }
            if (draftMessage == null && !hadEditingMessage) {
                draftMessage = messageEditText != null && messageEditText.length() > 0 ? messageEditText.getText() : null;
                draftSearchWebpage = messageWebPageSearch;
            }
            messageWebPageSearch = !(editingMessageObject.messageOwner.media instanceof TLRPC.TL_messageMediaWebPage && editingMessageObject.messageOwner.media.manual) && (editingMessageObject.type == MessageObject.TYPE_TEXT || editingMessageObject.type == MessageObject.TYPE_EMOJIS);
            if (!keyboardVisible) {
                final CharSequence textToSetWithKeyboardFinal = textToSetWithKeyboard;
                AndroidUtilities.runOnUIThread(setTextFieldRunnable = () -> {
                    setFieldText(textToSetWithKeyboardFinal);
                    setTextFieldRunnable = null;
                }, 200);
            } else {
                if (setTextFieldRunnable != null) {
                    AndroidUtilities.cancelRunOnUIThread(setTextFieldRunnable);
                    setTextFieldRunnable = null;
                }
                setFieldText(textToSetWithKeyboard);
            }
            if (messageEditText != null) {
                messageEditText.requestFocus();
            }
            openKeyboard();
            if (messageEditText != null) {
                FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) messageEditText.getLayoutParams();
                layoutParams.rightMargin = dp(4);
                messageEditText.setLayoutParams(layoutParams);
            }
            if (recordedAudioPanel != null) {
                FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) recordedAudioPanel.getLayoutParams();
                layoutParams.rightMargin = 0;
                recordedAudioPanel.setLayoutParams(layoutParams);
            }
            getSendButtonInternal().setVisibility(GONE);
            setSlowModeButtonVisible(false);
            cancelBotButton.setVisibility(GONE);
            audioVideoButtonContainer.setVisibility(GONE);
            attachLayout.setVisibility(GONE);
            if (attachButton != null) {
                attachButton.setAlpha(attachButtonAlpha = 0.0f);
                attachButton.setScaleX(0.5f);
                attachButton.setScaleY(0.5f);
            }
            sendButtonContainer.setVisibility(GONE);
            if (scheduledButton != null) {
                scheduledButton.setVisibility(GONE);
            }
        } else {
            if (setTextFieldRunnable != null) {
                AndroidUtilities.cancelRunOnUIThread(setTextFieldRunnable);
                setTextFieldRunnable = null;
            }
            if (doneButton != null) {
                doneButton.setVisibility(View.GONE);
            }
            currentLimit = -1;
            delegate.onMessageEditEnd(false);
            sendButtonContainer.setVisibility(VISIBLE);
            cancelBotButton.setScaleX(0.1f);
            cancelBotButton.setScaleY(0.1f);
            cancelBotButton.setAlpha(0.0f);
            cancelBotButton.setVisibility(GONE);
            if (slowModeTimer > 0 && !isInScheduleMode()) {
                if (slowModeTimer == Integer.MAX_VALUE) {
                    getSendButtonInternal().setScaleX(1.0f);
                    getSendButtonInternal().setScaleY(1.0f);
                    getSendButtonInternal().setAlpha(1.0f);
                    getSendButtonInternal().setVisibility(VISIBLE);
                    slowModeButton.setScaleX(0.1f);
                    slowModeButton.setScaleY(0.1f);
                    slowModeButton.setAlpha(0.0f);
                    setSlowModeButtonVisible(false);
                } else {
                    getSendButtonInternal().setScaleX(0.1f);
                    getSendButtonInternal().setScaleY(0.1f);
                    getSendButtonInternal().setAlpha(0.0f);
                    getSendButtonInternal().setVisibility(GONE);
                    slowModeButton.setScaleX(1.0f);
                    slowModeButton.setScaleY(1.0f);
                    slowModeButton.setAlpha(1.0f);
                    setSlowModeButtonVisible(true);
                }
                attachLayout.setScaleX(0.01f);
                attachLayoutAlpha = 0f;
                updateAttachLayoutParams();
                attachLayout.setVisibility(GONE);
                if (attachButton != null) {
                    attachButton.setAlpha(attachButtonAlpha = 0.0f);
                    attachButton.setScaleX(0.5f);
                    attachButton.setScaleY(0.5f);
                }
                audioVideoButtonContainer.setScaleX(0.1f);
                audioVideoButtonContainer.setScaleY(0.1f);
                audioVideoButtonContainer.setAlpha(0.0f);
                audioVideoButtonContainer.setVisibility(GONE);
            } else {
                getSendButtonInternal().setScaleX(0.1f);
                getSendButtonInternal().setScaleY(0.1f);
                getSendButtonInternal().setAlpha(0.0f);
                getSendButtonInternal().setVisibility(GONE);
                slowModeButton.setScaleX(0.1f);
                slowModeButton.setScaleY(0.1f);
                slowModeButton.setAlpha(0.0f);
                setSlowModeButtonVisible(false);
                attachLayout.setScaleX(1.0f);
                attachLayoutAlpha = 1.0f;
                updateAttachLayoutParams();
                attachLayout.setVisibility(VISIBLE);
                if (attachButton != null) {
                    attachButton.setAlpha(attachButtonAlpha = 1.0f);
                    attachButton.setScaleX(1.0f);
                    attachButton.setScaleY(1.0f);
                }
                audioVideoButtonContainer.setScaleX(1.0f);
                audioVideoButtonContainer.setScaleY(1.0f);
                audioVideoButtonContainer.setAlpha(1.0f);
                audioVideoButtonContainer.setVisibility(VISIBLE);
            }
            createScheduledButton();
            if (scheduledButton != null && scheduledButton.getTag() != null) {
                scheduledButton.setScaleX(1.0f);
                scheduledButton.setScaleY(1.0f);
                scheduledButton.setAlpha(1.0f);
                scheduledButton.setVisibility(VISIBLE);
            }
            if (parentFragment != null) {
                parentFragment.editingMessageObject = null;
                parentFragment.foundWebPage = null;
                if (parentFragment.messagePreviewParams != null) {
                    parentFragment.messagePreviewParams.updateLink(currentAccount, null, "", null, null, null);
                }
                setWebPage(null, true);
                parentFragment.fallbackFieldPanel();
            }
            createMessageEditText();
            if (messageEditText != null) {
                messageEditText.setText(draftMessage);
                messageEditText.setSelection(messageEditText.length());
            }
            draftMessage = null;
            messageWebPageSearch = draftSearchWebpage;
            if (getVisibility() == VISIBLE) {
                delegate.onAttachButtonShow();
            }
            updateFieldRight(1);
        }
        updateFieldHint(true);
        updateSendAsButton(true);
        updateButtons();
        updateRichDraftPreview();
    }

    @Nullable
    public static CharSequence applyMessageEntities(ArrayList<TLRPC.MessageEntity> entities, CharSequence text, Paint.FontMetricsInt fontMetricsInt) {
        CharSequence result;
        MediaDataController.sortEntities(entities);
        text = FormattedDateSpan.restoreFormatedDateEntities(text);
        SpannableStringBuilder stringBuilder = new SpannableStringBuilder(text);
        Object[] spansToRemove = stringBuilder.getSpans(0, stringBuilder.length(), Object.class);
        if (spansToRemove != null && spansToRemove.length > 0) {
            for (int a = 0; a < spansToRemove.length; a++) {
                stringBuilder.removeSpan(spansToRemove[a]);
            }
        }
        if (entities != null) {
            try {
                for (int a = 0; a < entities.size(); a++) {
                    TLRPC.MessageEntity entity = entities.get(a);
                    if (entity.offset + entity.length > stringBuilder.length()) {
                        continue;
                    }
                    if (entity instanceof TLRPC.TL_inputMessageEntityMentionName) {
                        if (entity.offset + entity.length < stringBuilder.length() && stringBuilder.charAt(entity.offset + entity.length) == ' ') {
                            entity.length++;
                        }
                        stringBuilder.setSpan(new URLSpanUserMention("" + ((TLRPC.TL_inputMessageEntityMentionName) entity).user_id.user_id, 3), entity.offset, entity.offset + entity.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else if (entity instanceof TLRPC.TL_messageEntityMentionName) {
                        if (entity.offset + entity.length < stringBuilder.length() && stringBuilder.charAt(entity.offset + entity.length) == ' ') {
                            entity.length++;
                        }
                        stringBuilder.setSpan(new URLSpanUserMention("" + ((TLRPC.TL_messageEntityMentionName) entity).user_id, 3), entity.offset, entity.offset + entity.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else if (entity instanceof TLRPC.TL_messageEntityCode) {
                        TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun();
                        run.flags |= TextStyleSpan.FLAG_STYLE_MONO;
                        MediaDataController.addStyleToText(new TextStyleSpan(run), entity.offset, entity.offset + entity.length, stringBuilder, true);
                    } else if (entity instanceof TLRPC.TL_messageEntityPre) {
                        continue;
                    } else if (entity instanceof TLRPC.TL_messageEntityBold) {
                        TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun();
                        run.flags |= TextStyleSpan.FLAG_STYLE_BOLD;
                        MediaDataController.addStyleToText(new TextStyleSpan(run), entity.offset, entity.offset + entity.length, stringBuilder, true);
                    } else if (entity instanceof TLRPC.TL_messageEntityItalic) {
                        TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun();
                        run.flags |= TextStyleSpan.FLAG_STYLE_ITALIC;
                        MediaDataController.addStyleToText(new TextStyleSpan(run), entity.offset, entity.offset + entity.length, stringBuilder, true);
                    } else if (entity instanceof TLRPC.TL_messageEntityStrike) {
                        TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun();
                        run.flags |= TextStyleSpan.FLAG_STYLE_STRIKE;
                        MediaDataController.addStyleToText(new TextStyleSpan(run), entity.offset, entity.offset + entity.length, stringBuilder, true);
                    } else if (entity instanceof TLRPC.TL_messageEntityUnderline) {
                        TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun();
                        run.flags |= TextStyleSpan.FLAG_STYLE_UNDERLINE;
                        MediaDataController.addStyleToText(new TextStyleSpan(run), entity.offset, entity.offset + entity.length, stringBuilder, true);
                    } else if (entity instanceof TLRPC.TL_messageEntityTextUrl) {
                        stringBuilder.setSpan(new URLSpanReplacement(entity.url), entity.offset, entity.offset + entity.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else if (entity instanceof TLRPC.TL_messageEntityFormattedDate) {
                        TLRPC.TL_messageEntityFormattedDate entityFormattedDate = (TLRPC.TL_messageEntityFormattedDate) entity;
                        TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun();
                        run.flags |= TextStyleSpan.FLAG_STYLE_URL;
                        run.start = entity.offset;
                        run.end = entity.offset + entity.length;
                        run.urlEntity = entity;
                        stringBuilder.setSpan(new FormattedDateSpan(
                            stringBuilder.subSequence(entity.offset, entity.offset + entity.length).toString(), run, entityFormattedDate
                        ), entity.offset, entity.offset + entity.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else if (entity instanceof TLRPC.TL_messageEntitySpoiler) {
                        TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun();
                        run.flags |= TextStyleSpan.FLAG_STYLE_SPOILER;
                        MediaDataController.addStyleToText(new TextStyleSpan(run), entity.offset, entity.offset + entity.length, stringBuilder, true);
                    } else if (entity instanceof TLRPC.TL_messageEntityCustomEmoji) {
                        TLRPC.TL_messageEntityCustomEmoji emojiEntity = (TLRPC.TL_messageEntityCustomEmoji) entity;
                        AnimatedEmojiSpan span;
                        if (emojiEntity.document != null) {
                            span = new AnimatedEmojiSpan(emojiEntity.document, fontMetricsInt);
                        } else {
                            span = new AnimatedEmojiSpan(emojiEntity.document_id, fontMetricsInt);
                        }
                        stringBuilder.setSpan(span, entity.offset, entity.offset + entity.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        QuoteSpan.mergeQuotes(stringBuilder, entities);
        result = Emoji.replaceEmoji(new SpannableStringBuilder(stringBuilder), fontMetricsInt, false, null);
        if (entities != null) {
            try {
                for (int a = entities.size() - 1; a >= 0; --a) {
                    TLRPC.MessageEntity entity = entities.get(a);
                    if (entity instanceof TLRPC.TL_messageEntityPre && entity.offset + entity.length <= result.length()) {
                        if (!(result instanceof Spannable)) {
                            result = new SpannableStringBuilder(result);
                        }
                        ((SpannableStringBuilder) result).insert(entity.offset + entity.length, "```\n");
                        ((SpannableStringBuilder) result).insert(entity.offset, "```" + (entity.language == null ? "" : entity.language) + "\n");
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        return result;
    }

    public ImageView getAttachButton() {
        return attachButton;
    }

    public ImageView getSuggestButton() {
        return suggestButton;
    }

    public View getSendButton() {
        return getSendButtonInternal().getVisibility() == VISIBLE ? getSendButtonInternal() : audioVideoButtonContainer;
    }

    public View getSendButtonInternal() {
        return sendButton;
    }

    private BotForumHelper.SteamingSendButtonState streamingState = BotForumHelper.SteamingSendButtonState.NO_STREAMING;

    public void setBlockedByStreaming(BotForumHelper.SteamingSendButtonState state, boolean animated) {
        final boolean hasStreaming = state != BotForumHelper.SteamingSendButtonState.NO_STREAMING;

        final boolean stopAllowed = state == BotForumHelper.SteamingSendButtonState.STOP;
        sendButtonBlockedByTypingView.setStopAllowed(stopAllowed, animated && animatorIsBlockedByStreaming.getFloatValue() > 0);
        sendButtonBlockedByTypingView.setClickable(stopAllowed);
        sendButtonBlockedByTypingView.setEnabled(stopAllowed);

        final boolean changed = animatorIsBlockedByStreaming.getValue() != hasStreaming;
        animatorIsBlockedByStreaming.setValue(hasStreaming, animated);
        streamingState = state;

        if (changed) {
            checkSendButton(animated);
        }
    }

    public ValueAnimator animateSendButton(boolean show) {
        final float fromAlpha = getSendButtonInternal().getAlpha();
        final float toAlpha = show ? 1.0f : 0.0f;
        final float fromScaleX = /*show ? 1 :*/ getSendButtonInternal().getScaleX();
        final float toScaleX = show ? 1.0f : 0.1f;
        final float fromScaleY = /*show ? 1 :*/ getSendButtonInternal().getScaleY();
        final float toScaleY = show ? 1.0f : 0.1f;
        if (show && fromAlpha < 0.25f && getSendButtonInternal() instanceof SendButton && SystemClock.uptimeMillis() > sendAppearSuppressUntil) { // [DICTATION] no fly-in when a morph hands over to it
            ((SendButton) getSendButtonInternal()).appear();
        }
        ValueAnimator a = ValueAnimator.ofFloat(0, 1);
        a.addUpdateListener(anm -> {
            final float t = (float) anm.getAnimatedValue();
            getSendButtonInternal().setAlpha(lerp(fromAlpha, toAlpha, t));
            getSendButtonInternal().setScaleX(lerp(fromScaleX, toScaleX, t));
            getSendButtonInternal().setScaleY(lerp(fromScaleY, toScaleY, t));
        });
        return a;
    }

    public View getAudioVideoButtonContainer() {
        return audioVideoButtonContainer;
    }

    public View getEmojiButton() {
        return emojiButton;
    }

    public EmojiView getEmojiView() {
        return emojiView;
    }

    public TrendingStickersAlert getTrendingStickersAlert() {
        return trendingStickersAlert;
    }

    @Override
    public void updateColors() {
        updateColorsExtra();
        if (dictation != null) { // [DICTATION]
            dictation.updateColors();
        }
        if (messageSendPreview != null) {
            messageSendPreview.updateColors();
        }

        updateRecordedDeleteIconColors();
        if (recordCircle != null) {
            recordCircle.updateColors();
        }
        if (recordDot != null) {
            recordDot.updateColors();
        }
        if (slideText != null) {
            slideText.updateColors();
        }
        if (recordTimerView != null) {
            recordTimerView.updateColors();
        }
        if (videoTimelineView != null) {
            videoTimelineView.updateColors();
        }

        if (captionLimitView != null && messageEditText != null) {
            if (codePointCount - currentLimit < 0) {
                captionLimitView.setTextColor(getThemedColor(Theme.key_text_RedRegular));
            } else {
                captionLimitView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
            }
        }
        int color = getThemedColor(Theme.key_chat_messagePanelVoicePressed);
        int defaultAlpha = Color.alpha(color);
        if (doneCheckDrawable != null) {
            final int doneColor = ColorUtils.setAlphaComponent(color, (int) (defaultAlpha * (0.58f + 0.42f * doneButtonEnabledProgress)));
            if (doneCheckDrawable != lastDoneCheckDrawable || doneColor != lastDoneCheckColor) {
                lastDoneCheckDrawable = doneCheckDrawable;
                lastDoneCheckColor = doneColor;
                doneCheckDrawable.setColorFilter(new PorterDuffColorFilter(doneColor, PorterDuff.Mode.MULTIPLY));
            }
        }
        if (botCommandsMenuContainer != null) {
            botCommandsMenuContainer.updateColors();
        }
        if (botKeyboardView != null) {
            botKeyboardView.updateColors();
        }
        // emojiButton / deleteRichDraftButton / sendOutlineView icon colors are ThemeBind bindings
        final int audioVideoColor = audioVideoButtonContainerForbidden ? getThemedColor(Theme.key_glass_defaultIcon) : Color.WHITE;
        if (audioVideoSendButton != null && (!audioVideoColorApplied || audioVideoColor != lastAudioVideoColor)) {
            audioVideoColorApplied = true;
            lastAudioVideoColor = audioVideoColor;
            audioVideoSendButton.setColorFilter(new PorterDuffColorFilter(audioVideoColor, PorterDuff.Mode.SRC_IN));
        }
        final int selectorColor = getThemedColor(Theme.key_listSelector);
        if (!emojiSelectorApplied || selectorColor != lastEmojiSelectorColor) {
            emojiSelectorApplied = true;
            lastEmojiSelectorColor = selectorColor;
            if (emojiButton != null) {
                emojiButton.setBackground(Theme.createSelectorDrawable(selectorColor));
            }
            if (deleteRichDraftButton != null) {
                deleteRichDraftButton.setBackground(Theme.createInsetRoundRectDrawable(selectorColor, dp(19), dp(1), dp(3)));
            }
        }
    }

    private int lastDoneCheckColor, lastAudioVideoColor, lastEmojiSelectorColor;
    private Drawable lastDoneCheckDrawable;
    private boolean audioVideoColorApplied, emojiSelectorApplied;
    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_chat_messagePanelBackground);
        colors.add(Theme.key_chat_messagePanelVoiceDelete);
        colors.add(Theme.key_text_RedRegular);
        colors.add(Theme.key_windowBackgroundWhiteGrayText);
        colors.add(Theme.key_chat_messagePanelVoicePressed);
        colors.add(Theme.key_chat_emojiPanelNewTrending);
        colors.add(Theme.key_chat_messagePanelSend);
    }

    private void updateColorsExtra() {
        try {
            if (messageEditText != null) {
                ThemeBind.editHintColor(messageEditText, Theme.key_chat_messagePanelHint, resourcesProvider);
                ThemeBind.cursorColor(messageEditText, Theme.key_chat_messagePanelCursor, resourcesProvider);
                ThemeBind.editHandlesColor(messageEditText, Theme.key_chat_TextSelectionCursor, resourcesProvider);
            }
            if (dotPaint != null) {
                dotPaint.setColor(getThemedColor(Theme.key_chat_emojiPanelNewTrending));
            }
            if (slowModeButton != null) {
                slowModeButton.setTextColor(getThemedColor(Theme.key_glass_defaultIcon));
            }
            if (stickersArrow != null) {
                stickersArrow.setColor(getThemedColor(Theme.key_glass_defaultIcon));
            }
            if (sendButton != null && sendButtonBackgroundColor != 0 && sendButton.getBackground() != null) {
                final int color = slowModeTimer == Integer.MAX_VALUE && !isSlowModeIgnored() ? getThemedColor(Theme.key_glass_defaultIcon) : getThemedColor(Theme.key_chat_messagePanelSend);
                if (color != sendButtonBackgroundColor) {
                    sendButtonBackgroundColor = color;
                    Theme.setSelectorDrawableColor(sendButton.getBackground(), Color.argb(24, Color.red(color), Color.green(color), Color.blue(color)), true);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private void updateRecordedDeleteIconColors() {
        int dotColor = getThemedColor(Theme.key_chat_recordedVoiceDot);
        int background = getThemedColor(Theme.key_chat_messagePanelBackground);
        int greyColor = getThemedColor(Theme.key_chat_messagePanelVoiceDelete);

        if (recordDeleteImageView != null) {
            recordDeleteImageView.setLayerColor("Cup Red", dotColor);
            recordDeleteImageView.setLayerColor("Box Red", dotColor);
            recordDeleteImageView.setLayerColor("Cup Grey", greyColor);
            recordDeleteImageView.setLayerColor("Box Grey", greyColor);
            recordDeleteImageView.setLayerColor("Box_Grey 2", greyColor);
            recordDeleteImageView.setLayerColor("Line 1", greyColor);
            recordDeleteImageView.setLayerColor("Line 2", greyColor);
            recordDeleteImageView.setLayerColor("Line 3", greyColor);
            recordDeleteImageView.setLayerColor("Line 1 Dup", background);
            recordDeleteImageView.setLayerColor("Line 2 Dup", background);
            recordDeleteImageView.setLayerColor("Line 3 Dup", background);
        }
    }

    public void setFieldText(CharSequence text) {
        setFieldText(text, true, false);
    }

    public void setFieldText(CharSequence text, boolean ignoreChange) {
        setFieldText(text, ignoreChange, false);
    }

    public void setFieldText(CharSequence text, boolean ignoreChange, boolean fromDraft) {
        if (messageEditText == null) {
            return;
        }
        ignoreTextChange = ignoreChange;
        messageEditText.setText(text);
        messageEditText.invalidateQuotes(true);
        messageEditText.setSelection(messageEditText.getText().length());
        ignoreTextChange = false;
        if (ignoreChange && delegate != null) {
            delegate.onTextChanged(messageEditText.getText(), true, fromDraft);
        }
    }

    public void setVoiceDraft(MediaDataController.DraftVoice draft) {
        if (draft == null) return;
        voiceOnce = draft.once;
        if (controlsView != null) {
            controlsView.periodDrawable.setValue(1, voiceOnce, true);
        }
        TL_stories.StoryItem storyItem = delegate != null ? delegate.getReplyToStory() : null;
        MediaController.getInstance().prepareResumedRecording(currentAccount, draft, dialog_id, replyingMessageObject, getThreadMessage(), storyItem, recordingGuid, parentFragment != null ? parentFragment.getMessageChatSendParams() : null, getSendMonoForumPeerId(), getSendMessageSuggestionParams());
    }

    public void setSelection(int start) {
        if (messageEditText == null) {
            return;
        }
        messageEditText.setSelection(start, messageEditText.length());
    }

    /** Synchronizes the video timeline with an external trim control. */
    public void setVideoTimelineTrim(float start, float end) {
        if (videoTimelineView != null) {
            videoTimelineView.setTrimProgress(start, end);
        }
    }

    /** Selects camera-preview-driven animation ticks for the new round-video recorder. */
    public void setRoundVideoUiFrameClockActive(boolean active) {
        if (roundVideoUiFrameClockActive == active) return;
        roundVideoUiFrameClockActive = active;
        if (recordTimerView != null) recordTimerView.setExternalFrameClock(active);
        if (recordDot != null) recordDot.setExternalFrameClock(active);
        if (slideText != null) slideText.setExternalFrameClock(active);
    }

    /** Advances recording UI on the frame consumed by the camera preview TextureView. */
    public void onRoundVideoUiFrame(long durationMs) {
        if (!roundVideoUiFrameClockActive) return;
        millisecondsRecorded = durationMs;
        if (recordTimerView != null) recordTimerView.onExternalFrame(durationMs);
        if (recordDot != null) recordDot.onExternalFrame(durationMs);
        if (slideText != null) slideText.onExternalFrame();
    }

    public int getCursorPosition() {
        if (messageEditText == null) {
            return 0;
        }
        return messageEditText.getSelectionStart();
    }

    public int getSelectionLength() {
        if (messageEditText == null) {
            return 0;
        }
        try {
            return messageEditText.getSelectionEnd() - messageEditText.getSelectionStart();
        } catch (Exception e) {
            FileLog.e(e);
        }
        return 0;
    }

    public void replaceWithText(int start, int len, CharSequence text, boolean parseEmoji) {
        if (messageEditText == null) {
            return;
        }
        try {
            SpannableStringBuilder builder = new SpannableStringBuilder(messageEditText.getText());
            builder.replace(start, start + len, text);
            if (parseEmoji) {
                Emoji.replaceEmoji(builder, messageEditText.getPaint().getFontMetricsInt(), false, null);
            }
            messageEditText.setText(builder);
            messageEditText.setSelection(start + text.length());
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public void setFieldFocused() {
        AccessibilityManager am = (AccessibilityManager) parentActivity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (messageEditText != null && !am.isTouchExplorationEnabled()) {
            try {
                messageEditText.requestFocus();
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
    }

    public void setFieldFocused(boolean focus) {
        AccessibilityManager am = (AccessibilityManager) parentActivity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (messageEditText == null || am.isTouchExplorationEnabled()) {
            return;
        }
        if (focus && BaseFragment.hasSheets(parentFragment)) {
            focus = false;
        }
        if (focus) {
            if (searchingType == 0 && !messageEditText.isFocused()/* && (botWebViewMenuContainer == null || botWebViewMenuContainer.getVisibility() == View.GONE)*/) {
                AndroidUtilities.runOnUIThread(focusRunnable = () -> {
                    focusRunnable = null;
                    boolean allowFocus;
                    if (AndroidUtilities.isTablet()) {
                        if (parentActivity instanceof LaunchActivity) {
                            LaunchActivity launchActivity = (LaunchActivity) parentActivity;
                            View layout = launchActivity != null && launchActivity.getLayersActionBarLayout() != null ? launchActivity.getLayersActionBarLayout().getView() : null;
                            allowFocus = layout == null || layout.getVisibility() != View.VISIBLE;
                        } else {
                            allowFocus = true;
                        }
                    } else {
                        allowFocus = true;
                    }
                    if (!isPaused && allowFocus && messageEditText != null) {
                        try {
                            messageEditText.requestFocus();
                        } catch (Exception e) {
                            FileLog.e(e);
                        }
                    }
                }, 600);
            }
        } else {
            if (messageEditText != null && messageEditText.isFocused() && (!keyboardVisible || isPaused)) {
                messageEditText.clearFocus();
            }
        }
    }

    public boolean hasText() {
        return messageEditText != null && messageEditText.length() > 0;
    }

    @Nullable
    public EditTextCaption getEditField() {
        return messageEditText;
    }

    public SenderSelectView getSenderSelectView() {
        return senderSelectView;
    }

    public Editable getEditText() {
        if (messageEditText == null) {
            return null;
        }
        return messageEditText.getText();
    }

    public CharSequence getDraftMessage() {
        if (editingMessageObject != null) {
            return TextUtils.isEmpty(draftMessage) ? null : draftMessage;
        }
        if (messageEditText != null && hasText()) {
            return messageEditText.getText();
        }
        return null;
    }

    public CharSequence getFieldText() {
        if (messageEditText != null && hasText()) {
            return messageEditText.getText();
        }
        return null;
    }

    public void openRichEditor() {
        if (messageEditText == null || parentFragment == null) return;
        if (!MessagesController.getInstance(currentAccount).richEditorAvailable()) return;
        final RichEditor editor;
        if (richDraftMessage != null) {
            editor = new RichEditor(richDraftMessage);
        } else {
            final CharSequence fieldText = messageEditText.getText();
            final CharSequence initialText = parseFieldMarkdown(fieldText);
            editor = new RichEditor(initialText);
            if (initialText == fieldText) {
                int selStart = messageEditText.getSelectionStart();
                int selEnd = messageEditText.getSelectionEnd();
                if (selStart < 0) selStart = messageEditText.length();
                if (selEnd < 0) selEnd = selStart;
                editor.setInitialSelection(selStart, selEnd);
            }
            editor.setOnCleared(() -> {
                if (messageEditText != null) {
                    messageEditText.setText("");
                }
            });
        }
        editor.setResourceProvider(resourcesProvider);
        editor.setChatActivity(parentFragment);
        editor.animateFrom(parentFragment);
        editor.setOnSent(() -> {
            if (messageEditText != null) {
                messageEditText.setText("");
            }
            checkSendButton(true);
        });
        parentFragment.presentFragment(editor);
    }

    public void openRichEditorWithHtml(CharSequence before, String html, CharSequence after) {
        if (messageEditText == null || parentFragment == null) return;
        if (!MessagesController.getInstance(currentAccount).richEditorAvailable()) return;
        final RichEditor editor = new RichEditor(html, true).setHtmlSurrounding(before, after);
        editor.setResourceProvider(resourcesProvider);
        editor.setChatActivity(parentFragment);
        editor.animateFrom(parentFragment);
        editor.setOnCleared(() -> {
            if (messageEditText != null) {
                messageEditText.setText("");
            }
        });
        editor.setOnSent(() -> {
            if (messageEditText != null) {
                messageEditText.setText("");
            }
            checkSendButton(true);
        });
        parentFragment.presentFragment(editor);
    }

    private boolean handleRichHtmlPaste() {
        if (messageEditText == null) return false;
        try {
            final ClipboardManager cm = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            final ClipData clip = cm == null ? null : cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() < 1 || clip.getDescription() == null
                    || !clip.getDescription().hasMimeType("text/html")) {
                return false;
            }
            final String html = clip.getItemAt(0).getHtmlText();
            if (TextUtils.isEmpty(html)) return false;
            final java.util.HashMap<Long, TL_iv.RichText> authors = new java.util.HashMap<>();
            final List<BlockRow> rows = RichHtml.parse(html, authors);
            if (rows == null || rows.isEmpty()) return false;

            if (RichMessageConvert.isLossy(rows, authors)) {
                if (!MessagesController.getInstance(currentAccount).richEditorAvailable()) {
                    return false;
                }
                final int selStart = Math.max(0, messageEditText.getSelectionStart());
                final int selEnd = Math.min(messageEditText.getText().length(), messageEditText.getSelectionEnd());
                final CharSequence before = messageEditText.getText().subSequence(0, Math.min(selStart, selEnd));
                final CharSequence after = messageEditText.getText().subSequence(Math.max(selStart, selEnd), messageEditText.getText().length());
                openRichEditorWithHtml(before, html, after);
                return true;
            }

            final SpannableStringBuilder pasted = new SpannableStringBuilder(RichMessageConvert.rowsToCharSequence(rows));
            Emoji.replaceEmoji(pasted, messageEditText.getPaint().getFontMetricsInt(), false, null);
            final AnimatedEmojiSpan[] emoji = pasted.getSpans(0, pasted.length(), AnimatedEmojiSpan.class);
            if (emoji != null) {
                for (AnimatedEmojiSpan span : emoji) {
                    span.applyFontMetrics(messageEditText.getPaint().getFontMetricsInt(), AnimatedEmojiDrawable.getCacheTypeForEnterView());
                }
            }
            final int start = Math.max(0, messageEditText.getSelectionStart());
            final int end = Math.min(messageEditText.getText().length(), messageEditText.getSelectionEnd());
            final QuoteSpan.QuoteStyleSpan[] quotesInSelection = messageEditText.getText().getSpans(start, end, QuoteSpan.QuoteStyleSpan.class);
            if (quotesInSelection != null && quotesInSelection.length > 0) {
                final QuoteSpan.QuoteStyleSpan[] toDelete = pasted.getSpans(0, pasted.length(), QuoteSpan.QuoteStyleSpan.class);
                for (int i = 0; i < toDelete.length; ++i) {
                    pasted.removeSpan(toDelete[i]);
                    pasted.removeSpan(toDelete[i].span);
                }
            } else {
                QuoteSpan.normalizeQuotes(pasted);
            }
            messageEditText.setText(messageEditText.getText().replace(start, end, pasted));
            messageEditText.setSelection(Math.min(start + pasted.length(), messageEditText.getText().length()));
            return true;
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    private CharSequence parseFieldMarkdown(CharSequence text) {
        if (TextUtils.isEmpty(text) || TextUtils.indexOf(text, '`') < 0) {
            return text;
        }
        try {
            final CharSequence[] message = new CharSequence[]{ new SpannableStringBuilder(text) };
            final ArrayList<TLRPC.MessageEntity> entities = MediaDataController.getInstance(currentAccount).getEntities(message, true);
            if (entities == null || entities.isEmpty()) {
                return text;
            }
            final SpannableStringBuilder spanned = new SpannableStringBuilder(message[0]);
            MessageObject.addEntitiesToText(spanned, entities, false, false, false, false);
            return spanned;
        } catch (Exception e) {
            FileLog.e(e);
            return text;
        }
    }

    public boolean isRichDraftActive() {
        return richDraftActive;
    }

    public void setRichDraftPreview(TL_iv.RichMessage rich) {
        if (richDraftPreview == null) return;
        if (!MessagesController.getInstance(currentAccount).richEditorAvailable())
            rich = null;
        richDraftMessage = rich;
        updateRichDraftPreview();
    }

    private void updateRichDraftPreview() {
        if (richDraftPreview == null) return;
        final boolean wasActive = richDraftActive;
        richDraftActive = richDraftMessage != null && editingMessageObject == null;
        if (richDraftActive) {
            richDraftPreview.setResourcesProvider(resourcesProvider);
            richDraftPreview.set(richDraftMessage);
            richDraftPreview.setVisibility(View.VISIBLE);
            if (messageEditText != null) {
                messageEditText.setVisibility(View.GONE);
            }
            emojiButton.setVisibility(View.GONE);
            deleteRichDraftButton.setVisibility(View.VISIBLE);
            sendButton.setLocked(!UserConfig.getInstance(currentAccount).isPremium());
        } else {
            richDraftPreview.setVisibility(View.GONE);
            if (messageEditText != null) {
                messageEditText.setVisibility(View.VISIBLE);
            }
            emojiButton.setVisibility(View.VISIBLE);
            deleteRichDraftButton.setVisibility(View.GONE);
            sendButton.setLocked(false);
        }
        updateButtons();
        if (wasActive != richDraftActive) {
            checkSendButton(true);
        }
    }

    private void updateButtons() {
        showAiButton(messageEditText != null && messageEditText.getLineCount() > 2 && messageEditText.getText() != null && !TextUtils.isEmpty(messageEditText.getText().toString().trim()));
        showRichButton(messageEditText != null && messageEditText.getLineCount() > 2 && messageEditText.getText() != null && !TextUtils.isEmpty(messageEditText.getText().toString().trim()));
    }

    private void sendRichDraftAsSimpleMessage() {
        final TL_iv.RichMessage rich = richDraftMessage;
        if (rich == null || messageEditText == null) return;
        final SpannableStringBuilder simple = new SpannableStringBuilder(RichMessageConvert.toCharSequence(rich));
        Emoji.replaceEmoji(simple, messageEditText.getPaint().getFontMetricsInt(), false, null);
        final AnimatedEmojiSpan[] emoji = simple.getSpans(0, simple.length(), AnimatedEmojiSpan.class);
        if (emoji != null) {
            for (AnimatedEmojiSpan span : emoji) {
                span.applyFontMetrics(messageEditText.getPaint().getFontMetricsInt(), AnimatedEmojiDrawable.getCacheTypeForEnterView());
            }
        }
        QuoteSpan.normalizeQuotes(simple);
        clearRichDraft();
        setFieldText(simple);
        sendMessage();
    }

    // Sends non-lossy rich editor content as a simple message through the normal composer pipeline
    // (used when a non-premium user sends content that has no rich-only formatting).
    public void sendConvertedRichAsSimple(CharSequence simpleText, boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
        if (messageEditText == null) return;
        final SpannableStringBuilder simple = new SpannableStringBuilder(simpleText == null ? "" : simpleText);
        Emoji.replaceEmoji(simple, messageEditText.getPaint().getFontMetricsInt(), false, null);
        final AnimatedEmojiSpan[] emoji = simple.getSpans(0, simple.length(), AnimatedEmojiSpan.class);
        if (emoji != null) {
            for (AnimatedEmojiSpan span : emoji) {
                span.applyFontMetrics(messageEditText.getPaint().getFontMetricsInt(), AnimatedEmojiDrawable.getCacheTypeForEnterView());
            }
        }
        QuoteSpan.normalizeQuotes(simple);
        clearRichDraft();
        setFieldText(simple);
        sendMessageInternal(notify, scheduleDate, scheduleRepeatPeriod, 0, true);
    }

    private void openRichEditorWithoutFormatting() {
        final TL_iv.RichMessage rich = richDraftMessage;
        if (rich == null || messageEditText == null || parentFragment == null) return;
        if (!MessagesController.getInstance(currentAccount).richEditorAvailable()) {
            sendRichDraftAsSimpleMessage();
            return;
        }
        // open with the rich draft, then convert to simple right away (undo restores the formatting)
        final RichEditor editor = new RichEditor(rich).convertToSimpleOnOpen();
        editor.setResourceProvider(resourcesProvider);
        editor.setChatActivity(parentFragment);
        editor.animateFrom(parentFragment);
        editor.setOnCleared(() -> {
            if (messageEditText != null) {
                messageEditText.setText("");
            }
        });
        editor.setOnSent(() -> {
            if (messageEditText != null) {
                messageEditText.setText("");
            }
            checkSendButton(true);
        });
        parentFragment.presentFragment(editor);
    }

    private void sendRichDraft(boolean notify, int scheduleDate, int scheduleRepeatPeriod, long payStars) {
        final TL_iv.RichMessage rich = richDraftMessage;
        if (rich == null) {
            return;
        }
        SendMessagesHelper.prepareSendingArticle(
            accountInstance,
            rich.blocks,
            rich.photos,
            rich.documents,
            null,
            false,
            dialog_id,
            replyingMessageObject,
            getThreadMessage(),
            replyingQuote,
            notify,
            scheduleDate,
            scheduleRepeatPeriod,
            parentFragment != null ? parentFragment.getMessageChatSendParams() : null,
            effectId,
            getSendMonoForumPeerId(),
            payStars
        );
        sendButton.setEffect(effectId = 0);
        messageEditText.setText("");
        clearRichDraft();
        if (delegate != null) {
            delegate.onMessageSend(null, notify, scheduleDate, scheduleRepeatPeriod, payStars);
        }
        checkSendButton(true);
    }

    // RichEditor sent a message itself: let the chat hide the reply panel, as after any other send.
    public void onRichEditorSent(boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
        if (delegate != null) {
            delegate.onMessageSend(null, notify, scheduleDate, scheduleRepeatPeriod, 0);
        }
    }

    public void clearRichDraft() {
        if (parentFragment != null) {
            MediaDataController.getInstance(currentAccount).saveDraft(
                parentFragment.getDialogId(),
                parentFragment.getDraftThreadId(),
                "",
                null,
                null,
                null,
                null,
                0,
                false,
                true,
                null
            );
        }
        setRichDraftPreview(null);
    }

    public void saveRichDraft(TL_iv.RichMessage rich) {
        if (parentFragment != null) {
            MediaDataController.getInstance(currentAccount).saveDraft(parentFragment.getDialogId(), parentFragment.getDraftThreadId(), "", null, null, null, null, 0, false, false, rich);
        }
        setRichDraftPreview(rich);
    }

    public void applyConvertedSimpleDraft(CharSequence simple) {
        if (messageEditText == null) return;
        final SpannableStringBuilder text = new SpannableStringBuilder(simple == null ? "" : simple);
        Emoji.replaceEmoji(text, messageEditText.getPaint().getFontMetricsInt(), false, null);
        final AnimatedEmojiSpan[] emoji = text.getSpans(0, text.length(), AnimatedEmojiSpan.class);
        if (emoji != null) {
            for (AnimatedEmojiSpan span : emoji) {
                span.applyFontMetrics(messageEditText.getPaint().getFontMetricsInt(), AnimatedEmojiDrawable.getCacheTypeForEnterView());
            }
        }
        QuoteSpan.normalizeQuotes(text);
        if (parentFragment != null) {
            final CharSequence[] msg = { new SpannableStringBuilder(text) };
            final ArrayList<TLRPC.MessageEntity> entities = MediaDataController.getInstance(currentAccount).getEntities(msg, true, false);
            MediaDataController.getInstance(currentAccount).saveDraft(parentFragment.getDialogId(), parentFragment.getDraftThreadId(), msg[0], entities, null, null, null, 0, false, false, null);
        }
        setRichDraftPreview(null);

        if (messageEditText.getText() != null) {
            messageEditText.getText().clear();
        }
        setFieldText(text);
    }

    public void updateGiftButton(boolean animated) {

        final TLRPC.UserFull userInfo = getParentFragment() == null ? null : getParentFragment().getCurrentUserInfo();
        final TLRPC.UserFull myUserInfo = MessagesController.getInstance(currentAccount).getUserFull(UserConfig.getInstance(currentAccount).getClientUserId());
        final TLRPC.User user = getParentFragment() == null ? null : getParentFragment().getCurrentUser();
        final boolean visible =
            !MessagesController.getInstance(currentAccount).premiumPurchaseBlocked() &&
            getParentFragment() != null && user != null &&
            !BuildVars.IS_BILLING_UNAVAILABLE &&
            (!UserObject.isUserSelf(user) || myUserInfo != null && myUserInfo.display_gifts_button) &&
            !UserObject.isBot(user) &&
            !MessagesController.isSupportUser(user) &&
            userInfo != null &&
            (
                (
                    !user.premium &&
                    MessagesController.getInstance(currentAccount).giftAttachMenuIcon &&
                    MessagesController.getInstance(currentAccount).giftTextFieldIcon &&
                    MessagesController.getInstance(currentAccount).getMainSettings().getBoolean("show_gift_for_" + parentFragment.getDialogId(), true)
                ) || (
                    BirthdayController.isToday(userInfo.birthday) &&
                    MessagesController.getInstance(currentAccount).getMainSettings().getBoolean(Calendar.getInstance().get(Calendar.YEAR) + "show_gift_for_" + parentFragment.getDialogId(), true)
                ) ||
                (userInfo.display_gifts_button || myUserInfo != null && myUserInfo.display_gifts_button) && !(
                    userInfo.disallowed_stargifts != null &&
                    userInfo.disallowed_stargifts.disallow_premium_gifts &&
                    userInfo.disallowed_stargifts.disallow_limited_stargifts &&
                    userInfo.disallowed_stargifts.disallow_unlimited_stargifts &&
                    userInfo.disallowed_stargifts.disallow_unique_stargifts
                )
            ) &&
            parentFragment != null && parentFragment.getChatMode() == 0;

        if (!visible && birthdayHint != null) {
            birthdayHint.hide();
        }
        if (!visible && giftButton == null) {
            return;
        }
        createGiftButton();

        AndroidUtilities.updateViewVisibilityAnimated(giftButton, visible, 1f, true, 1f, animated, a -> {
            if (scheduledButton != null) {
                scheduledButton.setTranslationX(scheduledButton.getTranslationX());
            }
        });
        if (visible) {
            checkBirthdayHint();
        }
    }

    private void checkBirthdayHint() {
        if (
            birthdayHint == null && giftButton != null && giftButton.getRight() != 0 &&
            parentFragment != null && BirthdayController.isToday(parentFragment.getCurrentUserInfo()) &&
            MessagesController.getInstance(currentAccount).getMainSettings().getBoolean(Calendar.getInstance().get(Calendar.YEAR) + "bdayhint_" + parentFragment.getDialogId(), true)
        ) {
            MessagesController.getInstance(currentAccount).getMainSettings().edit().putBoolean(Calendar.getInstance().get(Calendar.YEAR) + "bdayhint_" + parentFragment.getDialogId(), false).apply();

            birthdayHint = new HintView2(getContext(), HintView2.DIRECTION_BOTTOM);
            birthdayHint.setRounding(13);
            setHintGlass(birthdayHint);
            birthdayHint.setMultilineText(true);
            setBirthdayHintText();
            birthdayHint.setPadding(dp(12), 0, dp(12), 0);
            birthdayHint.setJointPx(1f, -(getWidth() - dp(12) - (messageEditTextContainer.getX() + attachLayout.getX() + giftButton.getX() + giftButton.getMeasuredWidth() / 2f)));
            addView(birthdayHint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 200, Gravity.TOP, 0, -200 + 8, 0, 0));
            birthdayHint.setOnHiddenListener(() -> removeView(birthdayHint));
            birthdayHint.setDuration(8000);
            birthdayHint.show();
        }
    }

    private void setBirthdayHintText() {
        if (birthdayHint == null) return;
        birthdayHint.setText(Emoji.replaceWithRestrictedEmoji(AndroidUtilities.replaceTags(LocaleController.formatString(R.string.UserBirthdayHint, UserObject.getFirstName(parentFragment.getCurrentUser()))), birthdayHint.getTextPaint().getFontMetricsInt(), this::setBirthdayHintText));
        birthdayHint.setMaxWidthPx(HintView2.cutInFancyHalf(birthdayHint.getText(), birthdayHint.getTextPaint()));
    }

    public boolean showSendSuggestionHint() {
        if (sendSuggestHintView == null && suggestButton != null && suggestButton.getVisibility() == VISIBLE && MessagesController.getGlobalMainSettings().getInt("channelsuggesthint2", 0) < 2) {
            sendSuggestHintView = new HintView2(getContext(), HintView2.DIRECTION_BOTTOM);
            sendSuggestHintView.setRounding(13);
            setHintGlass(sendSuggestHintView);
            sendSuggestHintView.setMultilineText(true);
            sendSuggestHintView.setText(LocaleController.formatString(R.string.SuggestAPostBelowHint, ForumUtilities.getMonoForumTitle(currentAccount, dialog_id, true)));
            sendSuggestHintView.setPadding(dp(12), 0, dp(12), 0);
            sendSuggestHintView.setJointPx(1f, -(getWidth() - dp(12) - (messageEditTextContainer.getX() + attachLayout.getX() + suggestButton.getX() + suggestButton.getMeasuredWidth() / 2f)));
            addView(sendSuggestHintView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 200, Gravity.TOP, 0, -200 + 8, 0, 0));
            sendSuggestHintView.setOnHiddenListener(() -> AndroidUtilities.removeFromParent(sendSuggestHintView));
            sendSuggestHintView.setDuration(8000);
            sendSuggestHintView.show();
            MessagesController.getGlobalMainSettings().edit().putInt("channelsuggesthint2", MessagesController.getGlobalMainSettings().getInt("channelsuggesthint2", 0) + 1).apply();
            return true;
        }

        return false;
    }

    public void hideHints() {
        if (sendSuggestHintView != null) {
            sendSuggestHintView.hide();
        }
        if (birthdayHint != null) {
            birthdayHint.hide();
        }
    }

    public void updateScheduleButton(boolean animated) {
        boolean notifyVisible = false;
        if (DialogObject.isChatDialog(dialog_id)) {
            TLRPC.Chat currentChat = accountInstance.getMessagesController().getChat(-dialog_id);
            silent = MessagesController.getNotificationsSettings(currentAccount).getBoolean("silent_" + dialog_id, false);
            canWriteToChannel = ChatObject.isChannel(currentChat) && (currentChat.creator || currentChat.admin_rights != null && currentChat.admin_rights.post_messages) && !currentChat.megagroup;
            if (notifyButton != null) {
                notifyVisible = canWriteToChannel;
                if (notifySilentDrawable == null) {
                    notifySilentDrawable = new CrossOutDrawable(getContext(), R.drawable.input_notify_on, Theme.key_glass_defaultIcon);
                }
                notifySilentDrawable.setCrossOut(silent, false);
                notifyButton.setImageDrawable(notifySilentDrawable);
            }
            if (attachLayout != null) {
                updateFieldRight(attachLayout.getVisibility() == VISIBLE ? 1 : 0);
            }
        }
        boolean hasScheduled = delegate != null && !isInScheduleMode() && delegate.hasScheduledMessages();
        boolean visible = hasScheduled && !scheduleButtonHidden && !recordingAudioVideo;
        if (visible) {
            createScheduledButton();
        }
        if (scheduledButton != null) {
            if (scheduledButton.getTag() != null && visible || scheduledButton.getTag() == null && !visible) {
                if (notifyButton != null) {
                    int newVisibility = !hasScheduled && notifyVisible && scheduledButton.getVisibility() != VISIBLE ? VISIBLE : GONE;
                    if (newVisibility != notifyButton.getVisibility()) {
                        notifyButton.setVisibility(newVisibility);
                    }
                }
                return;
            }
            scheduledButton.setTag(visible ? 1 : null);
        } else if (notifyButton != null) {
            int newVisibility = !hasScheduled && notifyVisible ? VISIBLE : GONE;
            if (newVisibility != notifyButton.getVisibility()) {
                notifyButton.setVisibility(newVisibility);
            }
        }
        if (scheduledButtonAnimation != null) {
            scheduledButtonAnimation.cancel();
            scheduledButtonAnimation = null;
        }
        if (!animated || notifyVisible) {
            if (scheduledButton != null) {
                scheduledButton.setVisibility(visible ? VISIBLE : GONE);
                scheduledButton.setAlpha(visible ? 1.0f : 0.0f);
                scheduledButton.setScaleX(visible ? 1.0f : 0.1f);
                scheduledButton.setScaleY(visible ? 1.0f : 0.1f);
                if (notifyButton != null) {
                    notifyButton.setVisibility(notifyVisible && scheduledButton.getVisibility() != VISIBLE ? VISIBLE : GONE);
                }
                scheduledButton.setTranslationX(0);
            } else if (notifyButton != null) {
                notifyButton.setVisibility(notifyVisible ? VISIBLE : GONE);
            }
        } else if (scheduledButton != null) {
            if (visible) {
                scheduledButton.setVisibility(VISIBLE);
            }
            scheduledButton.setPivotX(dp(24));
            scheduledButtonAnimation = new AnimatorSet();
            scheduledButtonAnimation.playTogether(ObjectAnimator.ofFloat(scheduledButton, View.ALPHA, visible ? 1.0f : 0.0f),
                    ObjectAnimator.ofFloat(scheduledButton, View.SCALE_X, visible ? 1.0f : 0.1f),
                    ObjectAnimator.ofFloat(scheduledButton, View.SCALE_Y, visible ? 1.0f : 0.1f));
            scheduledButtonAnimation.setDuration(180);
            scheduledButtonAnimation.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    scheduledButtonAnimation = null;
                    if (!visible) {
                        scheduledButton.setVisibility(GONE);
                    }
                }
            });
            scheduledButtonAnimation.start();
        }
    }

    public void updateSendAsButton() {
        updateSendAsButton(true);
    }

    public void updateSendAsButton(boolean animated) {
        updateSendAsButton(false, animated);
    }

    public void updateSendAsButton(boolean forceHide, boolean animated) {
        if (delegate == null) {
            return;
        }
        createMessageEditText();
        TLRPC.Chat chat;
        TLRPC.Peer defPeer;
        if (isLiveComment) {
            chat = null;
            defPeer = delegate.getDefaultSendAs();
        } else {
            chat = MessagesController.getInstance(currentAccount).getChat(-dialog_id);
            TLRPC.ChatFull full = MessagesController.getInstance(currentAccount).getChatFull(-dialog_id);
            defPeer = full != null ? full.default_send_as : null;
        }
        if (defPeer == null && delegate.getSendAsPeers() != null && !delegate.getSendAsPeers().peers.isEmpty()) {
            defPeer = delegate.getSendAsPeers().peers.get(0).peer;
        }
        final boolean isVisible = !forceHide && defPeer != null
            && (delegate.getSendAsPeers() == null || delegate.getSendAsPeers().peers.size() > 1)
            && !isEditingMessage() && !isRecordingAudioVideo()
            && (recordedAudioPanel == null || recordedAudioPanel.getVisibility() != View.VISIBLE)
            && (isLiveComment || (!ChatObject.isChannelAndNotMegaGroup(chat) || ChatObject.canSendAsPeers(chat)) && !ChatObject.isMonoForum(chat))
            && (parentFragment == null || parentFragment.getChatMode() != ChatActivity.MODE_WELCOME_MESSAGES);
        if (isVisible) {
            createSenderSelectView();
        }
        if (defPeer != null) {
            if (defPeer.channel_id != 0) {
                TLRPC.Chat ch = MessagesController.getInstance(currentAccount).getChat(defPeer.channel_id);
                if (ch != null && senderSelectView != null) {
                    senderSelectView.setAvatar(ch);
                    senderSelectView.setContentDescription(LocaleController.formatString(R.string.AccDescrSendAs, ch.title));
                }
            } else {
                TLRPC.User user = MessagesController.getInstance(currentAccount).getUser(defPeer.user_id);
                if (user != null && senderSelectView != null) {
                    senderSelectView.setAvatar(user);
                    senderSelectView.setContentDescription(LocaleController.formatString(R.string.AccDescrSendAs, ContactsController.formatName(user.first_name, user.last_name)));
                }
            }
        }
        boolean wasVisible = senderSelectView != null && senderSelectView.getVisibility() == View.VISIBLE;
        int pad = dp(2);
        float startAlpha = isVisible ? 0 : 1;
        float endAlpha = isVisible ? 1 : 0;
        final float startX, endX;
        if (senderSelectView != null) {
            MarginLayoutParams params = (MarginLayoutParams) senderSelectView.getLayoutParams();
            startX = isVisible ? -senderSelectView.getLayoutParams().width - params.leftMargin - pad : 0;
            endX = isVisible ? 0 : -senderSelectView.getLayoutParams().width - params.leftMargin - pad;
        } else {
            startX = endX = 0;
        }

        if (wasVisible == isVisible) {
            return;
        }

        ValueAnimator animator = senderSelectView == null ? null : (ValueAnimator) senderSelectView.getTag();
        if (animator != null) {
            animator.cancel();
            senderSelectView.setTag(null);
        }

        if ((isLiveComment || parentFragment != null && parentFragment.getOtherSameChatsDiff() == 0 && parentFragment.fragmentOpened) && animated) {
            ValueAnimator anim = ValueAnimator.ofFloat(0, 1).setDuration(150);
            if (senderSelectView != null) {
                senderSelectView.setTranslationX(startX);
            }
            messageTextTranslationX = startX;
            updateMessageTextParams();
            anim.addUpdateListener(animation -> {
                final float val = (float) animation.getAnimatedValue();
                final float tx = startX + (endX - startX) * val;
                if (senderSelectView != null) {
                    senderSelectView.setAlpha(startAlpha + (endAlpha - startAlpha) * val);
                    senderSelectView.setTranslationX(tx);
                }
                emojiButton.setTranslationX(tx);
                messageTextTranslationX = tx;
                updateMessageTextParams();
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationStart(Animator animation) {
                    if (isVisible) {
                        createSenderSelectView();
                        senderSelectView.setVisibility(VISIBLE);
                    }
                    float tx = 0;
                    if (senderSelectView != null) {
                        senderSelectView.setAlpha(startAlpha);
                        senderSelectView.setTranslationX(startX);
                        tx = senderSelectView.getTranslationX();
                    }
                    emojiButton.setTranslationX(tx);
                    messageTextTranslationX = tx;
                    updateMessageTextParams();

                    if (botCommandsMenuButton != null && botCommandsMenuButton.getTag() == null) {
                        animationParamsX.clear();
                    }
                }

                @Override
                public void onAnimationEnd(Animator animation) {
                    if (!isVisible) {
                        if (senderSelectView != null) {
                            senderSelectView.setVisibility(GONE);
                        }
                        emojiButton.setTranslationX(0);
                        messageTextTranslationX = 0;
                        updateMessageTextParams();
                    }
                }

                @Override
                public void onAnimationCancel(Animator animation) {
                    float tx = 0;
                    if (isVisible) {
                        createSenderSelectView();
                    }
                    if (senderSelectView != null) {
                        senderSelectView.setVisibility(isVisible ? VISIBLE : GONE);
                        senderSelectView.setAlpha(endAlpha);
                        senderSelectView.setTranslationX(endX);
                        tx = senderSelectView.getTranslationX();
                    }
                    emojiButton.setTranslationX(tx);
                    messageTextTranslationX = tx;
                    updateMessageTextParams();
                    requestLayout();
                }
            });
            anim.start();
            if (senderSelectView != null) {
                senderSelectView.setTag(anim);
            }
        } else {
            if (isVisible) {
                createSenderSelectView();
            }
            if (senderSelectView != null) {
                senderSelectView.setVisibility(isVisible ? VISIBLE : GONE);
                senderSelectView.setTranslationX(endX);
            }
            float translationX = isVisible ? endX : 0;
            emojiButton.setTranslationX(translationX);
            messageTextTranslationX = translationX;
            updateMessageTextParams();
            if (senderSelectView != null) {
                senderSelectView.setAlpha(endAlpha);
                senderSelectView.setTag(null);
            }
        }
    }

    public boolean onBotWebViewBackPressed() {
        return false;
    }

    public boolean hasBotWebView() {
        return botMenuButtonType == BotMenuButtonType.WEB_VIEW;
    }

    private void updateBotButton(boolean animated) {
        if (!isChat) {
            return;
        }
        if (parentFragment != null && !parentFragment.openAnimationEnded) {
            animated = false;
        }
        boolean hasBotWebView = hasBotWebView();
        boolean canShowBotsMenu = botMenuButtonType != BotMenuButtonType.NO_BUTTON && dialog_id > 0;
        boolean wasVisible = botButton != null && botButton.getVisibility() == VISIBLE;
        if (hasBotWebView || hasBotCommands || hasQuickReplies || botReplyMarkup != null) {
            if (botReplyMarkup != null) {
                if (isPopupShowing() && currentPopupContentType == POPUP_CONTENT_BOT_KEYBOARD && botReplyMarkup.is_persistent) {
                    if (botButton != null && botButton.getVisibility() != GONE) {
                        botButton.setVisibility(GONE);
                    }
                } else {
                    createBotButton();
                    if (botButton.getVisibility() != VISIBLE) {
                        botButton.setVisibility(VISIBLE);
                    }

                    botButtonDrawable.setIcon(R.drawable.input_bot2, true);
                    botButton.setContentDescription(getString("AccDescrBotKeyboard", R.string.AccDescrBotKeyboard));
                }
            } else {
                if (!canShowBotsMenu) {
                    createBotButton();
                    botButtonDrawable.setIcon(R.drawable.input_bot1, true);
                    botButton.setContentDescription(getString("AccDescrBotCommands", R.string.AccDescrBotCommands));
                    botButton.setVisibility(VISIBLE);
                } else if (botButton != null) {
                    botButton.setVisibility(GONE);
                }
            }
        } else if (botButton != null) {
            botButton.setVisibility(GONE);
        }
        if (canShowBotsMenu) {
            createBotCommandsMenuButton();
        }
        boolean changed = (botButton != null && botButton.getVisibility() == VISIBLE) != wasVisible;
        if (botCommandsMenuButton != null) {
            boolean wasWebView = botCommandsMenuButton.isWebView;
            botCommandsMenuButton.setWebView(botMenuButtonType == BotMenuButtonType.WEB_VIEW);
            boolean textChanged = botCommandsMenuButton.setMenuText(botMenuButtonType == BotMenuButtonType.COMMANDS ? getString(R.string.BotsMenuTitle) : botMenuWebViewTitle);
            AndroidUtilities.updateViewVisibilityAnimated(botCommandsMenuButton, canShowBotsMenu, 0.5f, animated);
            changed = changed || textChanged || wasWebView != botCommandsMenuButton.isWebView;
        }
        if (changed && animated) {
            beginDelayedTransition();

            boolean show = botButton != null && botButton.getVisibility() == VISIBLE;
            if (show != wasVisible && botButton != null) {
                botButton.setVisibility(VISIBLE);
                if (show) {
                    botButton.setAlpha(0f);
                    botButton.setScaleX(0.1f);
                    botButton.setScaleY(0.1f);
                } else if (!show) {
                    botButton.setAlpha(1f);
                    botButton.setScaleX(1f);
                    botButton.setScaleY(1f);
                }
                AndroidUtilities.updateViewVisibilityAnimated(botButton, show, 0.1f, true, 1f, true, a -> {
                    if (scheduledButton != null) {
                        scheduledButton.setTranslationX(scheduledButton.getTranslationX());
                    }
                });
            }
        }
        updateFieldRight(botButton != null && botButton.getVisibility() == VISIBLE && TextUtils.isEmpty(messageEditText == null ? "" : AndroidUtilities.getTrimmedString(messageEditText.getTextToUse())) ? 2 : lastAttachVisible);
    }

    public boolean isRtlText() {
        try {
            return messageEditText != null && messageEditText.getLayout().getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT;
        } catch (Throwable ignore) {

        }
        return false;
    }

    public void updateBotWebView(boolean animated) {
        if (botMenuButtonType != BotMenuButtonType.NO_BUTTON && dialog_id > 0) {
            createBotCommandsMenuButton();
        }
        if (botCommandsMenuButton != null) {
            botCommandsMenuButton.setWebView(hasBotWebView());
        }
        updateBotButton(animated);
    }

    public void setBotsCount(int count, boolean hasCommands, boolean hasQuickReplies, boolean animated) {
        botCount = count;
        if (hasBotCommands != hasCommands || this.hasQuickReplies != hasQuickReplies) {
            hasBotCommands = hasCommands;
            this.hasQuickReplies = hasQuickReplies;
            updateBotButton(animated);
        }
    }

    public void setButtons(MessageObject messageObject) {
        setButtons(messageObject, true);
    }

    public void setButtons(MessageObject messageObject, boolean openKeyboard) {
        setButtons(messageObject, true, openKeyboard);
    }

    public void setButtons(MessageObject messageObject, boolean openBotKeyboard, boolean openKeyboard) {
        if (replyingMessageObject != null && replyingMessageObject == botButtonsMessageObject && replyingMessageObject != messageObject) {
            botMessageObject = messageObject;
            return;
        }
        if (botButtonsMessageObject != null && botButtonsMessageObject == messageObject || botButtonsMessageObject == null && messageObject == null) {
            return;
        }
        if (botKeyboardView == null) {
            botKeyboardView = new BotKeyboardView(parentActivity, resourcesProvider) {
                @Override
                public void setTranslationY(float translationY) {
                    super.setTranslationY(translationY);
                    if (panelAnimation != null && animatingContentType == 1) {
                        delegate.bottomPanelTranslationYChanged(translationY);
                    }
                }
            };
            botKeyboardView.setVisibility(GONE);
            botKeyboardViewVisible = false;
            botKeyboardView.setDelegate(button -> {
                boolean replyingIsTopicStarter = replyingMessageObject != null && parentFragment != null && parentFragment.isTopic && parentFragment.getTopicId() == replyingMessageObject.getId();
                MessageObject object = replyingMessageObject != null && !replyingIsTopicStarter || BotForumHelper.isBotForum(currentAccount, dialog_id) ? replyingMessageObject : (DialogObject.isChatDialog(dialog_id) ? botButtonsMessageObject : null);
                boolean open = didPressedBotButton(button, object, replyingMessageObject != null && !replyingIsTopicStarter ? replyingMessageObject : botButtonsMessageObject);
                if (replyingMessageObject != null && !replyingIsTopicStarter) {
                    openKeyboardInternal();
                    setButtons(botMessageObject, false);
                } else if (botButtonsMessageObject != null && botButtonsMessageObject.messageOwner.reply_markup.single_use) {
                    if (open) {
                        openKeyboardInternal();
                    } else {
                        showPopup(0, POPUP_CONTENT_EMOJI_KEYBOARD);
                    }
                    SharedPreferences preferences = MessagesController.getMainSettings(currentAccount);
                    preferences.edit().putInt("answered_" + getTopicKeyString(), botButtonsMessageObject.getId()).commit();
                }
                if (delegate != null) {
                    delegate.onMessageSend(null, true, 0, 0, 0);
                }
            });
            viewParentForEmojiView.addView(botKeyboardView);
        }
        botButtonsMessageObject = messageObject;
        botReplyMarkup = messageObject != null && messageObject.messageOwner.reply_markup instanceof TLRPC.TL_replyKeyboardMarkup ? (TLRPC.TL_replyKeyboardMarkup) messageObject.messageOwner.reply_markup : null;

        botKeyboardView.setPanelHeight(AndroidUtilities.displaySize.x > AndroidUtilities.displaySize.y ? keyboardHeightLand : keyboardHeight);

        if (botReplyMarkup != null) {
            SharedPreferences preferences = MessagesController.getMainSettings(currentAccount);
            boolean showPopup = true;
            if (botButtonsMessageObject != replyingMessageObject) {
                if (messageObject != null && (
                        botReplyMarkup.single_use && preferences.getInt("answered_" + getTopicKeyString(), 0) == messageObject.getId() ||
                        !botReplyMarkup.is_persistent && preferences.getInt("closed_botkeyboard_" + getTopicKeyString(), 0) == messageObject.getId()
                )) {
                    showPopup = false;
                }
            }
            if (!openBotKeyboard) {
                showPopup = false;
            }
            botKeyboardView.setButtons(botReplyMarkup);
            if (showPopup && (messageEditText == null || messageEditText.length() == 0) && !isPopupShowing()) {
                showPopup(1, POPUP_CONTENT_BOT_KEYBOARD);
            }
        } else {
            if (isPopupShowing() && currentPopupContentType == POPUP_CONTENT_BOT_KEYBOARD) {
                if (openKeyboard) {
                    clearBotButtonsOnKeyboardOpen = true;
                    openKeyboardInternal();
                } else {
                    showPopup(0, POPUP_CONTENT_BOT_KEYBOARD);
                }
            }
        }
        updateBotButton(true);
    }

    public boolean didPressedBotButton(final TL_keyboard.KeyboardButtonProto button, final MessageObject replyMessageObject, final MessageObject messageObject) {
        return didPressedBotButton(button, replyMessageObject, messageObject, null);
    }

    public boolean didPressedBotButton(final TL_keyboard.KeyboardButtonProto button, final MessageObject replyMessageObject, final MessageObject messageObject, final Browser.Progress progress) {
        if (button == null || messageObject == null) {
            return false;
        }
        if (parentFragment != null && parentFragment.getChatMode() == ChatActivity.MODE_QUICK_REPLIES) return false;

        final TL_keyboard.TL_inlineButtonTypeCopy buttonTypeCopy = TLKeyboardHelper.getType(button, TL_keyboard.TL_inlineButtonTypeCopy.class);
        final TL_keyboard.TL_inlineButtonTypeUserProfile buttonTypeUserProfile = TLKeyboardHelper.getType(button, TL_keyboard.TL_inlineButtonTypeUserProfile.class);
        final TL_keyboard.TL_buttonTypeRequestPeer buttonTypeRequestPeer = TLKeyboardHelper.getType(button, TL_keyboard.TL_buttonTypeRequestPeer.class);
        final TL_keyboard.TL_inlineButtonTypeSwitchInline buttonTypeSwitchInline = TLKeyboardHelper.getType(button, TL_keyboard.TL_inlineButtonTypeSwitchInline.class);
        final TL_keyboard.TL_inlineButtonTypeUrl buttonTypeUrl = TLKeyboardHelper.getType(button, TL_keyboard.TL_inlineButtonTypeUrl.class);

        if (buttonTypeCopy != null) {
            AndroidUtilities.addToClipboard(buttonTypeCopy.copy_text);
            BulletinFactory.of(parentFragment).createCopyBulletin(LocaleController.formatString(R.string.ExactTextCopied, buttonTypeCopy.copy_text)).show(true);
        } else if (button instanceof TL_keyboard.TL_keyboardButton && ((TL_keyboard.TL_keyboardButton) button).type instanceof TL_keyboard.TL_buttonTypeDefault) {
            final TL_keyboard.TL_keyboardButton keyboardButton = (TL_keyboard.TL_keyboardButton) button;
            SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(keyboardButton.text, dialog_id, replyMessageObject, getThreadMessage(), null, false, null, null, null, true, 0, 0, null, false);
            params.sendMessageChatArguments = parentFragment != null ? parentFragment.getMessageChatSendParams() : null;
            params.effect_id = effectId;
            sendButton.setEffect(effectId = 0);
            SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
        } else if (buttonTypeUrl != null) {
            if (Browser.urlMustNotHaveConfirmation(buttonTypeUrl.url)) {
                Browser.openUrl(parentActivity, Uri.parse(buttonTypeUrl.url), true, true, progress);
            } else {
                AlertsCreator.showOpenUrlAlert(parentFragment, buttonTypeUrl.url, false, true, true, progress, resourcesProvider);
            }
        } else if (TLKeyboardHelper.isType(button, TL_keyboard.TL_buttonTypeRequestPhone.class)) {
            parentFragment.shareMyContact(2, messageObject);
        } else if (TLKeyboardHelper.isType(button, TL_keyboard.TL_buttonTypeRequestPoll.class)) {
            final TL_keyboard.TL_buttonTypeRequestPoll typeRequestPoll = TLKeyboardHelper.getType(button, TL_keyboard.TL_buttonTypeRequestPoll.class);
            parentFragment.openPollCreate((typeRequestPoll.flags & 1) != 0 ? typeRequestPoll.quiz : null);
            return false;
        } else if (TLKeyboardHelper.isButtonWebView(button)) {
            long botId = messageObject.messageOwner.via_bot_id != 0 ? messageObject.messageOwner.via_bot_id : messageObject.messageOwner.from_id.user_id;
            TLRPC.User user = MessagesController.getInstance(currentAccount).getUser(botId);
            Runnable onRequestWebView = new Runnable() {
                @Override
                public void run() {
                    if (sizeNotifierLayout.measureKeyboardHeight() > dp(20) || isPopupShowing()) {
                        hidePopup(false);
                        AndroidUtilities.hideKeyboard(ChatActivityEnterView.this);
                        AndroidUtilities.runOnUIThread(this, 150);
                        return;
                    }

                    if (parentFragment == null) {
                        return;
                    }

                    final WebViewRequestProps props = WebViewRequestProps.of(currentAccount, messageObject.messageOwner.dialog_id, botId, button.getText(), button.getUrl(),
                            TLKeyboardHelper.isType(button, TL_keyboard.TL_buttonTypeSimpleWebView.class) ? BotWebViewAttachedSheet.TYPE_SIMPLE_WEB_VIEW_BUTTON : BotWebViewAttachedSheet.TYPE_WEB_VIEW_BUTTON,
                            replyMessageObject != null ? replyMessageObject.messageOwner.id : 0, parentFragment == null ? 0L : parentFragment.getSendMonoForumPeerId(), false, null, false, null, null, 0, false, false);
                    if (LaunchActivity.instance != null && LaunchActivity.instance.getBottomSheetTabs() != null && LaunchActivity.instance.getBottomSheetTabs().tryReopenTab(props) != null) {
                        if (botCommandsMenuButton != null) {
                            botCommandsMenuButton.setOpened(false);
                        }
                        return;
                    }
                    final String restriction_reason = user == null ? null : MessagesController.getInstance(currentAccount).getRestrictionReason(user.restriction_reason);
                    if (!TextUtils.isEmpty(restriction_reason)) {
                        MessagesController.getInstance(currentAccount).showCantOpenAlert(parentFragment, restriction_reason);
                        return;
                    }
                    BotWebViewSheet webViewSheet = new BotWebViewSheet(getContext(), resourcesProvider);
                    webViewSheet.setParentActivity(parentActivity);
                    webViewSheet.requestWebView(parentFragment, props);
                    webViewSheet.show();
                }
            };
            if (SharedPrefsHelper.isWebViewConfirmShown(currentAccount, botId) || MessagesController.getInstance(currentAccount).whitelistedBots.contains(botId)) {
                onRequestWebView.run();
            } else {
                AlertsCreator.createBotLaunchAlert(parentFragment, MessagesController.getInstance(currentAccount).getUser(dialog_id), () -> {
                    onRequestWebView.run();
                    SharedPrefsHelper.setWebViewConfirmShown(currentAccount, botId, true);
                }, null);
            }
        } else if (TLKeyboardHelper.isType(button, TL_keyboard.TL_buttonTypeRequestGeoLocation.class)) {
            AlertDialog.Builder builder = new AlertDialog.Builder(parentActivity);
            builder.setTitle(getString("ShareYouLocationTitle", R.string.ShareYouLocationTitle));
            builder.setMessage(getString("ShareYouLocationInfo", R.string.ShareYouLocationInfo));
            builder.setPositiveButton(getString("OK", R.string.OK), (dialogInterface, i) -> {
                if (Build.VERSION.SDK_INT >= 23 && parentActivity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                    parentActivity.requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION}, 2);
                    pendingMessageObject = messageObject;
                    pendingLocationButton = button;
                    return;
                }
                SendMessagesHelper.getInstance(currentAccount).sendCurrentLocation(messageObject, button);
            });
            builder.setNegativeButton(getString("Cancel", R.string.Cancel), null);
            parentFragment.showDialog(builder.create());
        } else if (TLKeyboardHelper.isType(button, TL_keyboard.TL_inlineButtonTypeCallback.class) || TLKeyboardHelper.isType(button, TL_keyboard.TL_inlineButtonTypeGame.class) || TLKeyboardHelper.isType(button, TL_keyboard.TL_inlineButtonTypeBuy.class) || TLKeyboardHelper.isType(button, TL_keyboard.TL_inlineButtonTypeUrlAuth.class)) {
            SendMessagesHelper.getInstance(currentAccount).sendCallback(true, messageObject, button, parentFragment);
        } else if (buttonTypeSwitchInline != null) {
            if (parentFragment.processSwitchButton(buttonTypeSwitchInline)) {
                return true;
            }
            if (buttonTypeSwitchInline.same_peer) {
                long uid = messageObject.messageOwner.from_id.user_id;
                if (messageObject.messageOwner.via_bot_id != 0) {
                    uid = messageObject.messageOwner.via_bot_id;
                }
                TLRPC.User user = accountInstance.getMessagesController().getUser(uid);
                if (user == null) {
                    return true;
                }
                setFieldText("@" + UserObject.getPublicUsername(user) + " " + buttonTypeSwitchInline.query);
            } else {
                Bundle args = new Bundle();
                args.putBoolean("onlySelect", true);
                args.putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_BOT_SHARE);

                if ((buttonTypeSwitchInline.flags & 2) != 0) {
                    args.putBoolean("allowGroups", false);
                    args.putBoolean("allowMegagroups", false);
                    args.putBoolean("allowLegacyGroups", false);
                    args.putBoolean("allowUsers", false);
                    args.putBoolean("allowChannels", false);
                    args.putBoolean("allowBots", false);
                    for (TLRPC.InlineQueryPeerType peerType : buttonTypeSwitchInline.peer_types) {
                        if (peerType instanceof TLRPC.TL_inlineQueryPeerTypePM) {
                            args.putBoolean("allowUsers", true);
                        } else if (peerType instanceof TLRPC.TL_inlineQueryPeerTypeBotPM) {
                            args.putBoolean("allowBots", true);
                        } else if (peerType instanceof TLRPC.TL_inlineQueryPeerTypeBroadcast) {
                            args.putBoolean("allowChannels", true);
                        } else if (peerType instanceof TLRPC.TL_inlineQueryPeerTypeChat) {
                            args.putBoolean("allowLegacyGroups", true);
                        } else if (peerType instanceof TLRPC.TL_inlineQueryPeerTypeMegagroup) {
                            args.putBoolean("allowMegagroups", true);
                        }
                    }
                }

                DialogsActivity fragment = new DialogsActivity(args);
                fragment.setDelegate((fragment1, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
                    long uid = messageObject.messageOwner.from_id.user_id;
                    if (messageObject.messageOwner.via_bot_id != 0) {
                        uid = messageObject.messageOwner.via_bot_id;
                    }
                    TLRPC.User user = accountInstance.getMessagesController().getUser(uid);
                    if (user == null) {
                        fragment1.finishFragment();
                        return true;
                    }
                    long did = dids.get(0).dialogId;
                    MediaDataController.getInstance(currentAccount).saveDraft(did, 0, "@" + UserObject.getPublicUsername(user) + " " + buttonTypeSwitchInline.query, null, null, true, 0);
                    if (did != dialog_id) {
                        if (!DialogObject.isEncryptedDialog(did)) {
                            Bundle args1 = new Bundle();
                            if (DialogObject.isUserDialog(did)) {
                                args1.putLong("user_id", did);
                            } else {
                                args1.putLong("chat_id", -did);
                            }
                            if (!accountInstance.getMessagesController().checkCanOpenChat(args1, fragment1)) {
                                return true;
                            }
                            ChatActivity chatActivity = new ChatActivity(args1);
                            if (parentFragment.presentFragment(chatActivity, true)) {
                                if (!AndroidUtilities.isTablet()) {
                                    parentFragment.removeSelfFromStack();
                                }
                            } else {
                                fragment1.finishFragment();
                            }
                        } else {
                            fragment1.finishFragment();
                        }
                    } else {
                        fragment1.finishFragment();
                    }
                    return true;
                });
                parentFragment.presentFragment(fragment);
            }
        } else if (buttonTypeUserProfile != null) {
            if (MessagesController.getInstance(currentAccount).getUser(buttonTypeUserProfile.user_id) != null) {
                Bundle args = new Bundle();
                args.putLong("user_id", buttonTypeUserProfile.user_id);
                ProfileActivity fragment = new ProfileActivity(args);
                parentFragment.presentFragment(fragment);
            }
        } else if (buttonTypeRequestPeer != null) {
            if (buttonTypeRequestPeer.peer_type != null && messageObject != null && messageObject.messageOwner != null) {
                if (buttonTypeRequestPeer.peer_type instanceof TLRPC.TL_requestPeerTypeCreateBot) {
                    TLRPC.User bot;
                    if (getParentFragment() != null) {
                        bot = getParentFragment().getCurrentUser();
                    } else {
                        bot = MessagesController.getInstance(currentAccount).getUser(dialog_id);
                    }
                    if (bot == null) {
                        return false;
                    }
                    CreateBotAlert.show(getContext(), currentAccount, bot, (TLRPC.TL_requestPeerTypeCreateBot) buttonTypeRequestPeer.peer_type, false, newBot -> {
                        if (newBot != null) {
                            final TLRPC.TL_messages_sendBotRequestedPeer req = new TLRPC.TL_messages_sendBotRequestedPeer();
                            req.peer = MessagesController.getInstance(currentAccount).getInputPeer(messageObject.messageOwner.peer_id);
                            req.flags |= TLObject.FLAG_0;
                            req.msg_id = messageObject.getId();
                            req.button_id = buttonTypeRequestPeer.button_id;
                            req.requested_peers.add(MessagesController.getInputPeer(newBot));
                            ConnectionsManager.getInstance(currentAccount).sendRequest(req, null);

                            final long managerId = bot.id;
                            final Bundle args = new Bundle();
                            args.putLong("user_id", newBot.id);
                            final ChatActivity chatActivity = new ChatActivity(args) {
                                private boolean shownToast;
                                @Override
                                public void onBecomeFullyVisible() {
                                    super.onBecomeFullyVisible();
                                    if (!shownToast) {
                                        shownToast = true;
                                        BulletinFactory.of(this).createSimpleBulletin(
                                                R.raw.contact_check,
                                                formatString(R.string.CreateManagedBotCreatedTitle, UserObject.getUserName(newBot)),
                                                AndroidUtilities.replaceSingleTag(
                                                    formatString(R.string.CreateManagedBotCreatedText, UserObject.getUserName(bot)),
                                                    () -> presentFragment(ChatActivity.of(managerId))
                                                )
                                        ).show();
                                    }
                                }
                            };
                            if (parentFragment != null)
                                parentFragment.presentFragment(chatActivity);
                        }
                    }, resourcesProvider, null, false);
                    return false;
                }
                if (buttonTypeRequestPeer.peer_type instanceof TLRPC.TL_requestPeerTypeUser && buttonTypeRequestPeer.max_quantity > 1) {
                    TLRPC.TL_requestPeerTypeUser peer_type = (TLRPC.TL_requestPeerTypeUser) buttonTypeRequestPeer.peer_type;
                    MultiContactsSelectorBottomSheet.open(peer_type.bot, peer_type.premium, buttonTypeRequestPeer.max_quantity, ids -> {
                        if (ids != null && !ids.isEmpty()) {
                            TLRPC.TL_messages_sendBotRequestedPeer req = new TLRPC.TL_messages_sendBotRequestedPeer();
                            req.peer = MessagesController.getInstance(currentAccount).getInputPeer(messageObject.messageOwner.peer_id);
                            req.flags |= TLObject.FLAG_0;
                            req.msg_id = messageObject.getId();
                            req.button_id = buttonTypeRequestPeer.button_id;
                            for (Long id : ids) {
                                req.requested_peers.add(MessagesController.getInstance(currentAccount).getInputPeer(id));
                            }
                            ConnectionsManager.getInstance(currentAccount).sendRequest(req, null);
                        }
                    });
                    return false;
                }
                Bundle args = new Bundle();
                args.putBoolean("onlySelect", true);
                args.putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_BOT_REQUEST_PEER);
                if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.from_id instanceof TLRPC.TL_peerUser) {
                    args.putLong("requestPeerBotId", messageObject.messageOwner.from_id.user_id);
                }
                try {
                    SerializedData buffer = new SerializedData(buttonTypeRequestPeer.peer_type.getObjectSize());
                    buttonTypeRequestPeer.peer_type.serializeToStream(buffer);
                    args.putByteArray("requestPeerType", buffer.toByteArray());
                    buffer.cleanup();
                } catch (Exception e) {
                    FileLog.e(e);
                }
                DialogsActivity fragment = new DialogsActivity(args);
                fragment.setDelegate((dialogFragment, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
                    if (dids != null && !dids.isEmpty()) {
                        TLRPC.TL_messages_sendBotRequestedPeer req = new TLRPC.TL_messages_sendBotRequestedPeer();
                        req.peer = MessagesController.getInstance(currentAccount).getInputPeer(messageObject.messageOwner.peer_id);
                        req.flags |= TLObject.FLAG_0;
                        req.msg_id = messageObject.getId();
                        req.button_id = buttonTypeRequestPeer.button_id;
                        HashSet<Long> dialogIds = new HashSet<>();
                        for (MessagesStorage.TopicKey key : dids) {
                            dialogIds.add(key.dialogId);
                        }
                        for (long did : dialogIds) {
                            req.requested_peers.add(MessagesController.getInstance(currentAccount).getInputPeer(did));
                        }
                        ConnectionsManager.getInstance(currentAccount).sendRequest(req, null);
                    }
                    dialogFragment.finishFragment();
                    return true;
                });
                parentFragment.presentFragment(fragment);
                return false;
            } else {
                FileLog.e("button.peer_type is null");
            }
        }
        return true;
    }

    public boolean isPopupView(View view) {
        return view == botKeyboardView || view == emojiView;
    }

    public int getPopupViewHeight(View view) {
        if (view == botKeyboardView && botKeyboardView != null) {
            return botKeyboardView.getKeyboardHeight();
        }
        return -1;
    }

    public boolean isRecordCircle(View view) {
        return view == recordCircle;
    }

    public SizeNotifierFrameLayout getSizeNotifierLayout() {
        return sizeNotifierLayout;
    }

    private EditTextBoldCursor mOverrideEditTextView;

    public void overrideEditTextView(EditTextBoldCursor editText) {
        mOverrideEditTextView = editText;
    }

    protected void createEmojiView() {
        if (emojiView != null && emojiView.currentAccount != UserConfig.selectedAccount) {
            viewParentForEmojiView.removeView(emojiView);
            emojiView = null;
        }
        if (emojiView != null) {
            return;
        }
        emojiView = new EmojiView(parentFragment, allowAnimatedEmoji, true, true, getContext(), true, info, sizeNotifierLayout, shouldDrawBackground, resourcesProvider, emojiViewFrozen, windowInsetsInAppController != null) {
            @Override
            public void setTranslationY(float translationY) {
                super.setTranslationY(translationY);
                if (panelAnimation != null && animatingContentType == 0) {
                    delegate.bottomPanelTranslationYChanged(translationY);
                }
            }
        };
        emojiView.shouldDrawStickerSettings = true;
        if (!shouldDrawBackground) {
            emojiView.updateColors();
        }
        emojiView.setAllow(allowStickers, allowGifs, true);
        emojiView.setVisibility(GONE);
        emojiView.setShowing(false);
        if (windowInsetsInAppController != null) {
            emojiView.shouldLightenBackground = false;
            emojiView.setShouldDrawBackground(false);
            emojiView.isNewHeightControl = true;
        }
        emojiView.setDelegate(new EmojiView.EmojiViewDelegate() {

            @Override
            public boolean isUserSelf() {
                return dialog_id == UserConfig.getInstance(currentAccount).getClientUserId();
            }

            @Override
            public boolean onBackspace() {
                final EditTextBoldCursor messageEditText = mOverrideEditTextView != null ?
                    mOverrideEditTextView : ChatActivityEnterView.this.messageEditText;

                if (messageEditText == null || messageEditText.length() == 0) {
                    return false;
                }
                messageEditText.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL));
                return true;
            }

            @Override
            public void onEmojiSelected(String symbol) {
                final EditTextBoldCursor messageEditText = mOverrideEditTextView != null ?
                    mOverrideEditTextView : ChatActivityEnterView.this.messageEditText;

                if (messageEditText == null) {
                    return;
                }
                int i = messageEditText.getSelectionEnd();
                if (i < 0) {
                    i = 0;
                }
                try {
                    innerTextChange = 2;
                    CharSequence localCharSequence = Emoji.replaceEmoji(symbol, messageEditText.getPaint().getFontMetricsInt(), false, null);
                    messageEditText.setText(messageEditText.getText().insert(i, localCharSequence));
                    int j = i + localCharSequence.length();
                    messageEditText.setSelection(j, j);
                } catch (Exception e) {
                    FileLog.e(e);
                } finally {
                    innerTextChange = 0;
                }
            }

            public void onCustomEmojiSelected(long documentId, TLRPC.Document document,  String emoticon, boolean isRecent) {
                final EditTextBoldCursor messageEditText = mOverrideEditTextView != null ?
                    mOverrideEditTextView : ChatActivityEnterView.this.messageEditText;

                AndroidUtilities.runOnUIThread(() -> {
                    if (messageEditText == null) {
                        return;
                    }
                    int i = messageEditText.getSelectionEnd();
                    if (i < 0) {
                        i = 0;
                    }
                    try {
                        innerTextChange = 2;
                        SpannableString emoji = new SpannableString(emoticon == null ? "\uD83D\uDE00" : emoticon);
                        AnimatedEmojiSpan span;
                        if (document != null) {
                            span = new AnimatedEmojiSpan(document, messageEditText.getPaint().getFontMetricsInt());
                        } else {
                            span = new AnimatedEmojiSpan(documentId, messageEditText.getPaint().getFontMetricsInt());
                        }
                        if (!isRecent) {
                            span.fromEmojiKeyboard = true;
                        }
                        span.cacheType = AnimatedEmojiDrawable.getCacheTypeForEnterView();
                        emoji.setSpan(span, 0, emoji.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        messageEditText.setText(messageEditText.getText().insert(i, emoji));
                        messageEditText.setSelection(i + emoji.length(), i + emoji.length());
                    } catch (Exception e) {
                        FileLog.e(e);
                    } finally {
                        innerTextChange = 0;
                    }
                });
            }

            @Override
            public void onAnimatedEmojiUnlockClick() {
                BaseFragment fragment = parentFragment;
                if (fragment == null) {
                    fragment = getLastFragment();
                }
                BottomSheet alert = new PremiumFeatureBottomSheet(fragment, PremiumPreviewFragment.PREMIUM_FEATURE_ANIMATED_EMOJI, false);
                if (fragment != null) {
                    fragment.showDialog(alert);
                } else {
                    alert.show();
                }
            }

            @Override
            public void onStickerSelected(View view, TLRPC.Document sticker, String query, Object parent, MessageObject.SendAnimationData sendAnimationData, boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
                if (isLiveComment) return;
                if (trendingStickersAlert != null) {
                    trendingStickersAlert.dismiss();
                    trendingStickersAlert = null;
                }
                if (slowModeTimer > 0 && !isInScheduleMode()) {
                    if (delegate != null) {
                        delegate.onUpdateSlowModeButton(view != null ? view : slowModeButton, true, slowModeButton.getText());
                    }
                    return;
                }
                if (stickersExpanded) {
                    if (searchingType != 0) {
                        setSearchingTypeInternal(0, true);
                        emojiView.closeSearch(true, MessageObject.getStickerSetId(sticker));
                        emojiView.hideSearchKeyboard();
                    }
                    setStickersExpanded(false, true, false);
                }
                ChatActivityEnterView.this.onStickerSelected(sticker, query, parent, sendAnimationData, false, notify, scheduleDate, 0);
                if (DialogObject.isEncryptedDialog(dialog_id) && MessageObject.isGifDocument(sticker)) {
                    accountInstance.getMessagesController().saveGif(parent, sticker);
                }
            }

            @Override
            public void onStickersSettingsClick() {
                if (parentFragment != null) {
                    parentFragment.presentFragment(new StickersActivity(MediaDataController.TYPE_IMAGE, null));
                }
            }

            @Override
            public void onEmojiSettingsClick(ArrayList<TLRPC.TL_messages_stickerSet> frozenEmojiPacks) {
                if (parentFragment != null) {
                    parentFragment.presentFragment(new StickersActivity(MediaDataController.TYPE_EMOJIPACKS, frozenEmojiPacks));
                }
            }

            @Override
            public boolean canAddCaptionToGif(TLRPC.Document document) {
                return true;
            }

            @Override
            public void onGifSelectedForAddCaption(View view, Object gif, String query, Object parent, boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
                if (parentFragment == null) {
                    return;
                }

                PhotoViewer.getInstance().setParentActivity(parentFragment, parentFragment.themeDelegate);
                File file = null;
                if (gif instanceof TLRPC.Document) {
                    file = FileLoader.getInstance(currentAccount).getPathToAttach((TLRPC.Document) gif);
                }
                if (file == null) {
                    return;
                }
                File file2 = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), file.getName());
                if (!file.exists()) {
                    if (file2.exists()) {
                        file = file2;
                    } else {
                        //TODO photo not downloaded yet
                        return;
                    }
                }

                final ArrayList<Object> photos = new ArrayList<>();
                final MediaController.PhotoEntry entry = new MediaController.PhotoEntry(
                    0, 0, 0,
                    file.getAbsolutePath(),
                    0, false,
                    0, 0, 0
                );
                entry.caption = null;
                entry.isVideo = true;
                photos.add(entry);

                PhotoViewer.getInstance().openPhotoForSelect(photos, 0, PhotoViewer.SELECT_TYPE_GIF, false, new PhotoViewer.PhotoViewerProvider() {
                    @Override
                    public PhotoViewer.PlaceProviderObject getPlaceForPhoto(MessageObject messageObject, TLRPC.FileLocation fileLocation, int index, boolean needPreview, boolean closing) {
                        return null;
                    }

                    @Override
                    public ImageReceiver.BitmapHolder getThumbForPhoto(MessageObject messageObject, TLRPC.FileLocation fileLocation, int index) {
                        return null;
                    }

                    @Override
                    public void willSwitchFromPhoto(MessageObject messageObject, TLRPC.FileLocation fileLocation, int index) {

                    }

                    @Override
                    public void willHidePhotoViewer() {

                    }

                    @Override
                    public boolean isPhotoChecked(int index) {
                        return false;
                    }

                    @Override
                    public int setPhotoChecked(int index, VideoEditedInfo videoEditedInfo) {
                        return 0;
                    }

                    @Override
                    public int setPhotoUnchecked(Object photoEntry) {
                        return 0;
                    }

                    @Override
                    public boolean cancelButtonPressed() {
                        return false;
                    }

                    @Override
                    public void needAddMorePhotos() {

                    }

                    @Override
                    public void sendButtonPressed(int index, VideoEditedInfo videoEditedInfo, boolean notify, int scheduleDate, int scheduleRepeatPeriod, boolean forceDocument) {
                        onGifSelected(view, gif, query, parent, notify, scheduleDate, scheduleRepeatPeriod, entry, isCaptionAbove);
                    }

                    @Override
                    public void replaceButtonPressed(int index, VideoEditedInfo videoEditedInfo) {

                    }

                    @Override
                    public boolean canEdit(int index) {
                        return false;
                    }

                    @Override
                    public boolean canReplace(int index) {
                        return false;
                    }

                    @Override
                    public int getSelectedCount() {
                        return 0;
                    }

                    @Override
                    public void updatePhotoAtIndex(int index) {

                    }

                    @Override
                    public boolean allowSendingSubmenu() {
                        return true;
                    }



                    @Override
                    public boolean scaleToFill() {
                        return false;
                    }

                    @Override
                    public ArrayList<Object> getSelectedPhotosOrder() {
                        return null;
                    }

                    @Override
                    public HashMap<Object, Object> getSelectedPhotos() {
                        return null;
                    }

                    @Override
                    public boolean canScrollAway() {
                        return false;
                    }

                    @Override
                    public int getPhotoIndex(int index) {
                        return 0;
                    }

                    @Override
                    public void deleteImageAtIndex(int index) {

                    }

                    @Override
                    public String getDeleteMessageString() {
                        return "";
                    }

                    @Override
                    public boolean canCaptureMorePhotos() {
                        return false;
                    }

                    @Override
                    public void openPhotoForEdit(String file, String thumb, boolean isVideo) {

                    }

                    @Override
                    public int getTotalImageCount() {
                        return 0;
                    }

                    @Override
                    public boolean loadMore() {
                        return false;
                    }

                    @Override
                    public CharSequence getTitleFor(int index) {
                        return null;
                    }

                    @Override
                    public CharSequence getSubtitleFor(int index) {
                        return null;
                    }

                    @Override
                    public MessageObject getEditingMessageObject() {
                        return null;
                    }

                    @Override
                    public void onCaptionChanged(CharSequence caption) {

                    }

                    @Override
                    public boolean closeKeyboard() {
                        return false;
                    }

                    @Override
                    public boolean validateGroupId(long groupId) {
                        return false;
                    }

                    @Override
                    public void onApplyCaption(CharSequence caption) {

                    }

                    @Override
                    public void onOpen() {
                        PhotoViewer.getInstance().openKeyboard();
                    }

                    @Override
                    public void onClose() {

                    }



                    private boolean isCaptionAbove;

                    @Override
                    public boolean allowCaption() {
                        return true;
                    }

                    @Override
                    public boolean canMoveCaptionAbove() {
                        return true;
                    }

                    @Override
                    public void moveCaptionAbove(boolean above) {
                        isCaptionAbove = above;
                    }

                    @Override
                    public boolean isCaptionAbove() {
                        return isCaptionAbove;
                    }
                }, parentFragment);
            }

            @Override
            public void onGifSelected(View view, Object gif, String query, Object parent, boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
                onGifSelected(view, gif, query, parent, notify, scheduleDate, scheduleRepeatPeriod, null, false);
            }

            public void onGifSelected(View view, Object gif, String query, Object parent, boolean notify, int scheduleDate, int scheduleRepeatPeriod, MediaController.PhotoEntry entry, boolean invertMedia) {
                if (replyingQuote != null && parentFragment != null && replyingQuote.outdated) {
                    parentFragment.showQuoteMessageUpdate();
                    return;
                }
                if (isInScheduleMode() && scheduleDate == 0) {
                    AlertsCreator.createScheduleDatePickerDialog(parentActivity, parentFragment.getDialogId(), (n, s, r) -> onGifSelected(view, gif, query, parent, n, s, r, entry, invertMedia), resourcesProvider);
                } else {
                    if (slowModeTimer > 0 && !isInScheduleMode()) {
                        if (delegate != null) {
                            delegate.onUpdateSlowModeButton(view != null ? view : slowModeButton, true, slowModeButton.getText());
                        }
                        return;
                    }
                    AlertsCreator.ensurePaidMessageConfirmation(currentAccount, dialog_id, 1, stars -> {
                        Runnable runnable = () -> {
                            if (stickersExpanded) {
                                if (searchingType != 0) {
                                    emojiView.hideSearchKeyboard();
                                }
                                setStickersExpanded(false, true, false);
                            }
                            TL_stories.StoryItem storyItem = delegate != null ? delegate.getReplyToStory() : null;
                            if (gif instanceof TLRPC.Document) {
                                TLRPC.Document document = (TLRPC.Document) gif;
                                boolean applyEdit = false;

                                final VideoEditedInfo videoEditedInfo = entry != null ? entry.editedInfo : null;
                                if (videoEditedInfo != null && entry != null) {
                                    videoEditedInfo.roundVideo = true;
                                    applyEdit = videoEditedInfo.needConvert();
                                    videoEditedInfo.roundVideo = false;
                                    videoEditedInfo.muted = true;
                                }
                                if (applyEdit) {
                                    ArrayList<SendMessagesHelper.SendingMediaInfo> photos = new ArrayList<>();
                                    SendMessagesHelper.SendingMediaInfo info = new SendMessagesHelper.SendingMediaInfo();
                                    if (!entry.isVideo && entry.imagePath != null) {
                                        info.path = entry.imagePath;
                                        if (entry.isHighQuality()) {
                                            info.originalPhotoEntry = entry.clone();
                                        }
                                    } else if (entry.path != null) {
                                        info.path = entry.path;
                                    }
                                    info.thumbPath = entry.thumbPath;
                                    info.coverPath = entry.coverPath;
                                    info.coverPhoto = entry.coverPhoto;
                                    info.isLivePhoto = entry.isLivePhoto();
                                    info.isVideo = entry.isVideo;
                                    info.discardLivePhoto = entry.isUnalivePhoto();
                                    info.livePhotoVideoOffset = entry.livePhotoVideoOffset;
                                    info.livePhotoTimestampUs = entry.livePhotoTimestampUs;
                                    info.caption = entry.caption != null ? entry.caption.toString() : null;
                                    info.entities = entry.entities;
                                    info.masks = entry.stickers;
                                    info.ttl = entry.ttl;
                                    info.videoEditedInfo = entry.editedInfo;
                                    info.canDeleteAfter = entry.canDeleteAfter;
                                    info.updateStickersOrder = SendMessagesHelper.checkUpdateStickersOrder(entry.caption);
                                    info.hasMediaSpoilers = entry.hasSpoiler;
                                    info.stars = entry.starsAmount;
                                    info.highQuality = entry.isHighQuality();
                                    photos.add(info);
                                    entry.reset();

                                    SendMessagesHelper.prepareSendingMedia(AccountInstance.getInstance(currentAccount), photos, dialog_id, replyingMessageObject, getThreadMessage(), null, replyingQuote, false, false, editingMessageObject, notify, scheduleDate, scheduleRepeatPeriod, 0, false, null, parentFragment != null ? parentFragment.getMessageChatSendParams() : null, effectId, invertMedia, stars, getSendMonoForumPeerId(),  getSendMessageSuggestionParams());
                                } else {
                                    SendMessagesHelper.getInstance(currentAccount).sendSticker(document, query, dialog_id, entry != null ? entry.caption : null, videoEditedInfo, replyingMessageObject, getThreadMessage(), storyItem, replyingQuote, null, notify, scheduleDate, scheduleRepeatPeriod, false, parent, parentFragment != null ? parentFragment.getMessageChatSendParams() : null, stars, getSendMonoForumPeerId(), getSendMessageSuggestionParams(), invertMedia);
                                    MediaDataController.getInstance(currentAccount).addRecentGif(document, (int) (System.currentTimeMillis() / 1000), true);
                                    if (DialogObject.isEncryptedDialog(dialog_id)) {
                                        accountInstance.getMessagesController().saveGif(parent, document);
                                    }
                                }
                            } else if (gif instanceof TLRPC.BotInlineResult) {
                                TLRPC.BotInlineResult result = (TLRPC.BotInlineResult) gif;

                                if (result.document != null) {
                                    MediaDataController.getInstance(currentAccount).addRecentGif(result.document, (int) (System.currentTimeMillis() / 1000), false);
                                    if (DialogObject.isEncryptedDialog(dialog_id)) {
                                        accountInstance.getMessagesController().saveGif(parent, result.document);
                                    }
                                }

                                TLRPC.User bot = (TLRPC.User) parent;

                                HashMap<String, String> params = new HashMap<>();
                                params.put("id", result.id);
                                params.put("query_id", "" + result.query_id);
                                params.put("force_gif", "1");

                                if (storyItem == null) {
                                    SendMessagesHelper.prepareSendingBotContextResult(parentFragment, accountInstance, result, params, dialog_id, replyingMessageObject, getThreadMessage(), null, replyingQuote, notify, scheduleDate, 0, parentFragment != null ? parentFragment.getMessageChatSendParams() : null, stars, getSendMonoForumPeerId());
                                } else {
                                    SendMessagesHelper.getInstance(currentAccount).sendSticker(result.document, query, dialog_id, replyingMessageObject, getThreadMessage(), storyItem, replyingQuote, null, notify, scheduleDate, scheduleRepeatPeriod, false, parent, parentFragment != null ? parentFragment.getMessageChatSendParams() : null, stars, getSendMonoForumPeerId(), getSendMessageSuggestionParams());
                                }
                                if (searchingType != 0) {
                                    setSearchingTypeInternal(0, true);
                                    emojiView.closeSearch(true);
                                    emojiView.hideSearchKeyboard();
                                }
                            }
                            if (delegate != null) {
                                delegate.onMessageSend(null, notify, scheduleDate, 0, 0);
                            }
                        };
                        if (!showConfirmAlert(runnable)) {
                            runnable.run();
                        }
                    });
                }
            }

            @Override
            public void onTabOpened(int type) {
                delegate.onEmojiViewTabChanged();
                delegate.onStickersTab(type == 3);
                post(updateExpandabilityRunnable);
            }

            @Override
            public void onClearEmojiRecent() {
                if (parentFragment == null || parentActivity == null) {
                    return;
                }
                AlertDialog.Builder builder = new AlertDialog.Builder(parentActivity, resourcesProvider);
                builder.setTitle(getString(R.string.ClearRecentEmojiTitle));
                builder.setMessage(getString(R.string.ClearRecentEmojiText));
                builder.setPositiveButton(getString(R.string.ClearButton), (dialogInterface, i) -> emojiView.clearRecentEmoji());
                builder.setNegativeButton(getString(R.string.Cancel), null);
                parentFragment.showDialog(builder.create());
            }

            @Override
            public void onShowStickerSet(TLRPC.StickerSet stickerSet, TLRPC.InputStickerSet inputStickerSet, boolean edit) {
                if (trendingStickersAlert != null && !trendingStickersAlert.isDismissed()) {
                    trendingStickersAlert.getLayout().showStickerSet(stickerSet, inputStickerSet);
                    return;
                }
                BaseFragment fragment = parentFragment;
                if (fragment == null) {
                    fragment = getLastFragment();
                }
                if (fragment == null || parentActivity == null) {
                    return;
                }
                if (stickerSet != null) {
                    inputStickerSet = new TLRPC.TL_inputStickerSetID();
                    inputStickerSet.access_hash = stickerSet.access_hash;
                    inputStickerSet.id = stickerSet.id;
                }
                StickersAlert alert = new StickersAlert(parentActivity, fragment, inputStickerSet, null, ChatActivityEnterView.this, resourcesProvider, false);
                fragment.showDialog(alert);
                if (edit) {
                    alert.enableEditMode();
                }
            }

            @Override
            public void onStickerSetAdd(TLRPC.StickerSetCovered stickerSet) {
                MediaDataController.getInstance(currentAccount).toggleStickerSet(parentActivity, stickerSet, 2, parentFragment, false, false);
            }

            @Override
            public void onStickerSetRemove(TLRPC.StickerSetCovered stickerSet) {
                MediaDataController.getInstance(currentAccount).toggleStickerSet(parentActivity, stickerSet, 0, parentFragment, false, false);
            }

            @Override
            public void onStickersGroupClick(long chatId) {
                if (parentFragment != null) {
                    if (AndroidUtilities.isTablet()) {
                        hidePopup(false);
                    }
                    GroupStickersActivity fragment = new GroupStickersActivity(chatId);
                    fragment.setInfo(info);
                    parentFragment.presentFragment(fragment);
                }
            }

            @Override
            public void onSearchOpenClose(int type) {
                setSearchingTypeInternal(type, true);
                if (type != 0) {
                    setStickersExpanded(true, true, false, type == 1);
                }
                if (emojiTabOpen && searchingType == 2) {
                    checkStickresExpandHeight();
                }
            }

            @Override
            public boolean isSearchOpened() {
                return searchingType != 0;
            }

            @Override
            public boolean isExpanded() {
                return stickersExpanded;
            }

            @Override
            public boolean canSchedule() {
                return parentFragment != null && parentFragment.canScheduleMessage();
            }

            @Override
            public boolean isInScheduleMode() {
                return parentFragment != null && parentFragment.isInScheduleMode();
            }

            @Override
            public long getDialogId() {
                return dialog_id;
            }

            @Override
            public int getThreadId() {
                return getThreadMessageId();
            }

            @Override
            public void showTrendingStickersAlert(TrendingStickersLayout layout) {
                BaseFragment fragment = parentFragment;
                if (fragment == null) {
                    fragment = getLastFragment();
                }
                if (fragment != null) {
                    trendingStickersAlert = new TrendingStickersAlert(getContext(), fragment, layout, resourcesProvider) {
                        @Override
                        public void dismiss() {
                            super.dismiss();
                            if (trendingStickersAlert == this) {
                                trendingStickersAlert = null;
                            }
                            if (ChatActivityEnterView.this.delegate != null) {
                                ChatActivityEnterView.this.delegate.onTrendingStickersShowed(false);
                            }
                        }
                    };
                    if (ChatActivityEnterView.this.delegate != null) {
                        ChatActivityEnterView.this.delegate.onTrendingStickersShowed(true);
                    }
                    fragment.showDialog(trendingStickersAlert);
                }
            }

            @Override
            public void invalidateEnterView() {
                invalidate();
            }

            @Override
            public float getProgressToSearchOpened() {
                return searchToOpenProgress;
            }
        });
        emojiView.setDragListener(new EmojiView.DragListener() {

            boolean wasExpanded;
            int initialOffset;

            @Override
            public void onDragStart() {
                if (!allowDragging()) {
                    return;
                }
                if (stickersExpansionAnim != null) {
                    stickersExpansionAnim.cancel();
                }
                stickersDragging = true;
                wasExpanded = stickersExpanded;
                stickersExpanded = true;
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.stopAllHeavyOperations, 1);
                stickersExpandedHeight = sizeNotifierLayout.getHeight()
                    - AndroidUtilities.statusBarHeight
                    - AndroidUtilities.navigationBarHeight
                    - dp(6)
                    - ActionBar.getCurrentActionBarHeight()
                    - getHeight();
                if (searchingType == 2) {
                    stickersExpandedHeight = Math.min(stickersExpandedHeight, dp(175) + (AndroidUtilities.displaySize.x > AndroidUtilities.displaySize.y ? keyboardHeightLand : keyboardHeight));
                }
                if (windowInsetsInAppController == null) {
                    emojiView.getLayoutParams().height = stickersExpandedHeight;
                }
                emojiView.setLayerType(LAYER_TYPE_HARDWARE, null);
                sizeNotifierLayout.requestLayout();
                if (shouldDrawBackground) {
                    sizeNotifierLayout.setForeground(new ScrimDrawable());
                }
                initialOffset = (int) getTranslationY();
                if (delegate != null) {
                    delegate.onStickersExpandedChange();
                }
            }

            @Override
            public void onDragEnd(float velocity) {
                if (!allowDragging()) {
                    return;
                }
                stickersDragging = false;
                if ((wasExpanded && velocity >= dp(200)) || (!wasExpanded && velocity <= dp(-200)) || (wasExpanded && stickersExpansionProgress <= 0.6f) || (!wasExpanded && stickersExpansionProgress >= 0.4f)) {
                    setStickersExpanded(!wasExpanded, true, true);
                } else {
                    setStickersExpanded(wasExpanded, true, true);
                }
            }

            @Override
            public void onDragCancel() {
                if (!stickersTabOpen) {
                    return;
                }
                stickersDragging = false;
                setStickersExpanded(wasExpanded, true, false);
            }

            @Override
            public void onDrag(int offset) {
                if (!allowDragging()) {
                    return;
                }
                int origHeight = AndroidUtilities.displaySize.x > AndroidUtilities.displaySize.y ? keyboardHeightLand : keyboardHeight;
                offset += initialOffset;
                offset = Math.max(Math.min(offset, 0), -(stickersExpandedHeight - origHeight));
                if (windowInsetsInAppController == null) {
                    emojiView.setTranslationY(offset);
                    setTranslationY(offset);
                }
                stickersExpansionProgress = (float) offset / (-(stickersExpandedHeight - origHeight));
                sizeNotifierLayout.invalidate();
            }

            private boolean allowDragging() {
                return stickersTabOpen && !(!stickersExpanded && messageEditText != null && messageEditText.length() > 0) && emojiView.areThereAnyStickers() && !waitingForKeyboardOpen;
            }
        });
        if (emojiView != null) {
            emojiView.setStickersBanned(!sendPlainEnabled, !stickersEnabled, -dialog_id);
        }
        attachEmojiView();
        checkChannelRights();
    }

    @Override
    public void onStickerSelected(TLRPC.Document sticker, String query, Object parent, MessageObject.SendAnimationData sendAnimationData, boolean clearsInputField, boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
        if (isLiveComment) return;
        if (replyingQuote != null && parentFragment != null && replyingQuote.outdated) {
            parentFragment.showQuoteMessageUpdate();
            return;
        }
        if (isInScheduleMode() && scheduleDate == 0) {
            AlertsCreator.createScheduleDatePickerDialog(parentActivity, parentFragment.getDialogId(), (n, s, r) -> onStickerSelected(sticker, query, parent, sendAnimationData, clearsInputField, n, s, r), resourcesProvider);
        } else {
            AlertsCreator.ensurePaidMessageConfirmation(currentAccount, dialog_id, 1, stars -> {
                final Runnable runnable = () -> {
                    if (slowModeTimer > 0 && !isInScheduleMode()) {
                        if (delegate != null) {
                            delegate.onUpdateSlowModeButton(slowModeButton, true, slowModeButton.getText());
                        }
                        return;
                    }
                    if (searchingType != 0) {
                        setSearchingTypeInternal(0, true);
                        emojiView.closeSearch(true);
                        emojiView.hideSearchKeyboard();
                    }
                    setStickersExpanded(false, true, false);
                    final TL_stories.StoryItem storyItem = delegate != null ? delegate.getReplyToStory() : null;
                    SendMessagesHelper.getInstance(currentAccount).sendSticker(sticker, query, dialog_id, replyingMessageObject, getThreadMessage(), storyItem, replyingQuote, sendAnimationData, notify, scheduleDate, scheduleRepeatPeriod, parent instanceof TLRPC.TL_messages_stickerSet, parent, parentFragment != null ? parentFragment.getMessageChatSendParams() : null, stars, getSendMonoForumPeerId(), getSendMessageSuggestionParams());
                    if (delegate != null) {
                        delegate.onMessageSend(null, true, scheduleDate, 0, 0);
                    }
                    if (clearsInputField) {
                        setFieldText("");
                    }
                    MediaDataController.getInstance(currentAccount).addRecentSticker(MediaDataController.TYPE_IMAGE, parent, sticker, (int) (System.currentTimeMillis() / 1000), false);
                };
                if (!showConfirmAlert(runnable)) {
                    runnable.run();
                }
            });
        }
    }

    @Override
    public boolean canSchedule() {
        return parentFragment != null && parentFragment.canScheduleMessage();
    }

    @Override
    public boolean isInScheduleMode() {
        return parentFragment != null && parentFragment.isInScheduleMode();
    }

    private boolean isEditingBusinessLink() {
        return editingBusinessLink != null;
    }

    public void addStickerToRecent(TLRPC.Document sticker) {
        createEmojiView();
        emojiView.addRecentSticker(sticker);
    }

    public void hideEmojiView() {
        if (!emojiViewVisible && emojiView != null && emojiView.getVisibility() != GONE) {
            viewParentForEmojiView.removeView(emojiView);
            emojiView.setVisibility(GONE);
            emojiView.setShowing(false);
        }
    }

    public void showEmojiView() {
        showPopup(1, POPUP_CONTENT_EMOJI_KEYBOARD);
    }

    private void showPopup(int show, int contentType) {
        showPopup(show, contentType, true, true);
    }

    private void showPopup(int show, int contentType, boolean allowAnimation) {
        showPopup(show, contentType, allowAnimation, true);
    }

    private void showPopup(int show, int contentType, boolean allowAnimation, boolean waitKeyboard) {
        if (show == 2) {
            return;
        }
        if (show == 1) {
            if (contentType == 0) {
                if (parentActivity == null && emojiView == null) {
                    return;
                }
                createEmojiView();
            }

            View currentView = null;
            boolean anotherPanelWasVisible = false;
            boolean samePannelWasVisible = false;
            int previousHeight = 0;
            if (contentType == POPUP_CONTENT_EMOJI_KEYBOARD) {
                attachEmojiView();
                samePannelWasVisible = emojiViewVisible && emojiView.getVisibility() == View.VISIBLE;
                emojiView.setVisibility(VISIBLE);
                emojiViewVisible = true;
                if (botKeyboardView != null && botKeyboardView.getVisibility() != GONE) {
                    botKeyboardView.setVisibility(GONE);
                    botKeyboardViewVisible = false;
                    anotherPanelWasVisible = true;
                    previousHeight = botKeyboardView.getMeasuredHeight();
                }
                emojiView.setShowing(true);
                currentView = emojiView;
                animatingContentType = 0;
            } else if (contentType == POPUP_CONTENT_BOT_KEYBOARD) {
                samePannelWasVisible = botKeyboardViewVisible && botKeyboardView.getVisibility() == View.VISIBLE;
                botKeyboardViewVisible = true;
                if (emojiView != null && emojiView.getVisibility() != GONE) {
                    viewParentForEmojiView.removeView(emojiView);
                    emojiView.setVisibility(GONE);
                    emojiView.setShowing(false);
                    emojiViewVisible = false;
                    anotherPanelWasVisible = true;
                    previousHeight = emojiView.getMeasuredHeight();
                }
                botKeyboardView.setVisibility(VISIBLE);
                currentView = botKeyboardView;
                animatingContentType = POPUP_CONTENT_BOT_KEYBOARD;
                MessagesController.getMainSettings(currentAccount).edit().remove("closed_botkeyboard_" + getTopicKeyString()).apply();
            }
            currentPopupContentType = contentType;

            if (keyboardHeight <= 0) {
                keyboardHeight = MessagesController.getGlobalEmojiSettings().getInt("kbd_height", dp(200));
            }
            if (keyboardHeightLand <= 0) {
                keyboardHeightLand = MessagesController.getGlobalEmojiSettings().getInt("kbd_height_land3", dp(200));
            }
            int currentHeight = AndroidUtilities.displaySize.x > AndroidUtilities.displaySize.y ? keyboardHeightLand : keyboardHeight;
            if (parentFragment != null && parentFragment.getParentLayout() != null) {
                currentHeight -= parentFragment.getParentLayout().getBottomTabsHeight(false);
            }
            /*if (!samePannelWasVisible && !anotherPanelWasVisible) {
                currentHeight = 0;
            } else */
            if (contentType == POPUP_CONTENT_BOT_KEYBOARD) {
                currentHeight = Math.min(botKeyboardView.getKeyboardHeight(), currentHeight);
            }
            if (botKeyboardView != null) {
                botKeyboardView.setPanelHeight(currentHeight);
            }
            if (currentView != null) {
                if (windowInsetsInAppController == null) {
                    FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) currentView.getLayoutParams();
                    layoutParams.height = currentHeight;
                    currentView.setLayoutParams(layoutParams);
                }
            }
            if (!AndroidUtilities.isInMultiwindow) {
                AndroidUtilities.hideKeyboard(messageEditText);
            }
            if (sizeNotifierLayout != null) {
                emojiPadding = currentHeight;
                sizeNotifierLayout.requestLayout();
                setEmojiButtonImage(true, true);
                updateBotButton(true);
                onWindowSizeChanged();
                if (smoothKeyboard && !keyboardVisible && currentHeight != previousHeight && allowAnimation) {
                    Runnable onAnimationEndRunnuble = () -> {
                        if (delegate != null) {
                            delegate.bottomPanelTranslationYChanged(0);
                        }
                        requestLayout();
                    };
                    if (overrideKeyboardAnimation) {
                        this.animationEndRunnable = onAnimationEndRunnuble;
                    } else {
                        panelAnimation = new AnimatorSet();
                        if (windowInsetsInAppController != null) {
                            panelAnimation.playTogether(ObjectAnimator.ofFloat(currentHeight - previousHeight, 0));
                        } else {
                            currentView.setTranslationY(currentHeight - previousHeight);
                            panelAnimation.playTogether(ObjectAnimator.ofFloat(currentView, View.TRANSLATION_Y, currentHeight - previousHeight, 0));
                        }
                        panelAnimation.setInterpolator(AdjustPanLayoutHelper.keyboardInterpolator);
                        panelAnimation.setDuration(AdjustPanLayoutHelper.keyboardDuration);
                        panelAnimation.addListener(new AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                panelAnimation = null;
                                notificationsLocker.unlock();
                                onAnimationEndRunnuble.run();
                            }
                        });
                        AndroidUtilities.runOnUIThread(runEmojiPanelAnimation, 50);
                        notificationsLocker.lock();
                    }
                    requestLayout();
                }
            }
            if (windowInsetsInAppController != null) {
                windowInsetsInAppController.requestInAppKeyboardHeightIncludeNavbar(currentHeight);
            }
        } else {
            if (emojiButton != null) {
                setEmojiButtonImage(false, true);
            }
            currentPopupContentType = -1;
            if (emojiView != null) {
                if (show != 2 || AndroidUtilities.usingHardwareInput || AndroidUtilities.isInMultiwindow) {
                    if (smoothKeyboard && !keyboardVisible && !stickersExpanded) {
                        if (emojiViewVisible = true) {
                            animatingContentType = 0;
                        }
                        emojiView.setShowing(false);
                        Runnable animationEndRunnable = () -> {
                            if (show == 0) {
                                emojiPadding = 0;
                            }
                            panelAnimation = null;
                            if (emojiView != null) {
                                if (windowInsetsInAppController == null) {
                                    emojiView.setTranslationY(0);
                                }
                                emojiView.setVisibility(GONE);
                                viewParentForEmojiView.removeView(emojiView);
                                if (removeEmojiViewAfterAnimation) {
                                    removeEmojiViewAfterAnimation = false;
                                    emojiView = null;
                                }
                            }
                            if (delegate != null) {
                                delegate.bottomPanelTranslationYChanged(0);
                            }
                            requestLayout();
                        };
                        if (!overrideKeyboardAnimation) {
                            panelAnimation = new AnimatorSet();
                            if (windowInsetsInAppController != null) {
                                panelAnimation.playTogether(
                                    ObjectAnimator.ofFloat(emojiView.getMeasuredHeight()),
                                    ObjectAnimator.ofFloat(0, 1));
                            } else {
                                panelAnimation.playTogether(ObjectAnimator.ofFloat(emojiView, View.TRANSLATION_Y, emojiView.getMeasuredHeight()));
                            }
                            panelAnimation.setInterpolator(AdjustPanLayoutHelper.keyboardInterpolator);
                            panelAnimation.setDuration(AdjustPanLayoutHelper.keyboardDuration);
                            notificationsLocker.lock();
                            panelAnimation.addListener(new AnimatorListenerAdapter() {
                                @Override
                                public void onAnimationEnd(Animator animation) {
                                    animationEndRunnable.run();
                                    notificationsLocker.unlock();
                                }
                            });
                        } else {
                            this.animationEndRunnable = animationEndRunnable;
                        }
                        AndroidUtilities.runOnUIThread(runEmojiPanelAnimation, 50);
                        requestLayout();
                    } else {
                        if (delegate != null) {
                            delegate.bottomPanelTranslationYChanged(0);
                        }
                        emojiPadding = 0;
                        viewParentForEmojiView.removeView(emojiView);
                        emojiView.setVisibility(GONE);
                        emojiView.setShowing(false);
                    }
                } else {
                    removeEmojiViewAfterAnimation = false;
                    if (delegate != null) {
                        delegate.bottomPanelTranslationYChanged(0);
                    }
                    viewParentForEmojiView.removeView(emojiView);
                    emojiView = null;
                }
                emojiViewVisible = false;
            }
            if (botKeyboardView != null && botKeyboardView.getVisibility() == View.VISIBLE) {
                if (show != 2 || AndroidUtilities.usingHardwareInput || AndroidUtilities.isInMultiwindow) {
                    if (smoothKeyboard && !keyboardVisible) {
                        if (botKeyboardViewVisible) {
                            animatingContentType = 1;
                        }

                        panelAnimation = new AnimatorSet();
                        if (windowInsetsInAppController != null) {
                            panelAnimation.playTogether(ObjectAnimator.ofFloat(botKeyboardView.getMeasuredHeight()));
                        } else {
                            panelAnimation.playTogether(ObjectAnimator.ofFloat(botKeyboardView, View.TRANSLATION_Y, botKeyboardView.getMeasuredHeight()));
                        }
                        panelAnimation.setInterpolator(AdjustPanLayoutHelper.keyboardInterpolator);
                        panelAnimation.setDuration(AdjustPanLayoutHelper.keyboardDuration);
                        panelAnimation.addListener(new AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (show == 0) {
                                    emojiPadding = 0;
                                }
                                panelAnimation = null;
                                botKeyboardView.setTranslationY(0);
                                botKeyboardView.setVisibility(GONE);
                                notificationsLocker.unlock();
                                if (delegate != null) {
                                    delegate.bottomPanelTranslationYChanged(0);
                                }
                                requestLayout();
                            }
                        });
                        notificationsLocker.lock();
                        AndroidUtilities.runOnUIThread(runEmojiPanelAnimation, 50);
                        requestLayout();
                    } else {
                        if (!waitingForKeyboardOpen) {
                            botKeyboardView.setVisibility(GONE);
                        }
                    }
                }
                botKeyboardViewVisible = false;
            }
            if (contentType == POPUP_CONTENT_BOT_KEYBOARD && botButtonsMessageObject != null) {
                MessagesController.getMainSettings(currentAccount).edit().putInt("closed_botkeyboard_" + getTopicKeyString(), botButtonsMessageObject.getId()).apply();
            }
            updateBotButton(true);

            if (windowInsetsInAppController != null) {
                windowInsetsInAppController.resetInAppKeyboardHeight(waitKeyboard);
            }
        }

        if (stickersTabOpen || emojiTabOpen) {
            checkSendButton(true);
        }
        if (stickersExpanded && show != 1) {
            setStickersExpanded(false, false, false);
        }
        updateFieldHint(false);
        checkBotMenu();
    }

    private void attachEmojiView() {
        if (emojiView.getParent() == null) {
            if (windowInsetsInAppController == null) {
                viewParentForEmojiView.addView(emojiView);
            } else {
                viewParentForEmojiView.addView(emojiView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            }
        }
    }

    private String getTopicKeyString() {
        if (parentFragment != null && parentFragment.isTopic) {
            return dialog_id + "_" + parentFragment.getTopicId();
        }
        return "" + dialog_id;
    }

    private ItemOptions formatOptions;

    private void updateFormatButton(boolean animated) {
        if (emojiButton == null) {
            return;
        }
        final boolean show = parentFragment != null && messageEditText != null && messageEditText.getSelectionEnd() != messageEditText.getSelectionStart();
        emojiButton.setFormatMode(show, animated);
        if (!show && formatOptions != null) {
            formatOptions.dismiss();
            formatOptions = null;
        }
    }

    private void toggleFormatOptions() {
        if (formatOptions != null) {
            formatOptions.dismiss();
            formatOptions = null;
            return;
        }
        if (messageEditText == null || parentFragment == null) {
            return;
        }
        messageEditText.hideActionMode();
        final ItemOptions options = ItemOptions.makeOptions(sizeNotifierLayout != null ? sizeNotifierLayout : this, resourcesProvider, emojiButton, false, false, true);
        options.setMaxHeight(dp(280));
        ChatActivity.fillActionModeMenu(new MenuToItemOptions(options, messageEditText), parentFragment.getCurrentEncryptedChat(), true, true);
        options.forceTop(true);
        options.setOnDismiss(() -> {
            if (formatOptions == options) {
                formatOptions = null;
            }
        });
        formatOptions = options;
        options.show();
    }

    private void setEmojiButtonImage(boolean byOpen, boolean animated) {
        if (emojiButton == null) {
            return;
        }
        boolean showingRecordInterface = recordInterfaceState == 1 || (recordedAudioPanel != null && recordedAudioPanel.getVisibility() == View.VISIBLE);
        if (showingRecordInterface) {
            emojiButtonAlpha = emojiButtonScale = 0f;
            updateEmojiButtonParams();
            animated = false;
        }
        ChatActivityEnterViewAnimatedIconView.State nextIcon;
        if (byOpen && currentPopupContentType == 0) {
            if (!sendPlainEnabled) {
                return;
            }
            nextIcon = ChatActivityEnterViewAnimatedIconView.State.KEYBOARD;
        } else {
            int currentPage;
            if (emojiView == null) {
                currentPage = MessagesController.getGlobalEmojiSettings().getInt("selected_page", 0);
            } else {
                currentPage = emojiView.getCurrentPage();
            }
            if (currentPage == 0 || !allowStickers && !allowGifs) {
                nextIcon = ChatActivityEnterViewAnimatedIconView.State.SMILE;
            } else if (messageEditText != null && !TextUtils.isEmpty(messageEditText.getText())) {
                nextIcon = ChatActivityEnterViewAnimatedIconView.State.SMILE;
            } else {
                if (currentPage == 1) {
                    nextIcon = ChatActivityEnterViewAnimatedIconView.State.STICKER;
                } else {
                    nextIcon = ChatActivityEnterViewAnimatedIconView.State.GIF;
                }
            }
        }
        if (!sendPlainEnabled && nextIcon == ChatActivityEnterViewAnimatedIconView.State.SMILE) {
            nextIcon = ChatActivityEnterViewAnimatedIconView.State.GIF;
        } else if (!stickersEnabled && nextIcon != ChatActivityEnterViewAnimatedIconView.State.SMILE) {
            nextIcon = ChatActivityEnterViewAnimatedIconView.State.SMILE;
        }

        emojiButton.setState(nextIcon, animated);
        onEmojiIconChanged(nextIcon);
    }

    protected void onEmojiIconChanged(ChatActivityEnterViewAnimatedIconView.State currentIcon) {
        if (currentIcon == ChatActivityEnterViewAnimatedIconView.State.GIF && emojiView == null) {
            MediaDataController.getInstance(currentAccount).loadRecents(MediaDataController.TYPE_IMAGE, true, true, false);
            final ArrayList<String> gifSearchEmojies = MessagesController.getInstance(currentAccount).gifSearchEmojies;
            for (int i = 0, N = Math.min(10, gifSearchEmojies.size()); i < N; i++) {
                Emoji.preloadEmoji(gifSearchEmojies.get(i));
            }
        }
    }

    public boolean hidePopup(boolean byBackButton) {
        return hidePopup(byBackButton, false);
    }

    public boolean hidePopup(boolean byBackButton, boolean forceAnimate) {
        return hidePopup(byBackButton, forceAnimate, true);
    }

    public boolean hidePopup(boolean byBackButton, boolean forceAnimate, boolean waitKeyboardOpen) {
        if (isPopupShowing()) {
            if (currentPopupContentType == POPUP_CONTENT_BOT_KEYBOARD && botReplyMarkup != null && byBackButton && botButtonsMessageObject != null) {
                if (botReplyMarkup.is_persistent) {
                    return false;
                }
                MessagesController.getMainSettings(currentAccount).edit().putInt("closed_botkeyboard_" + getTopicKeyString(), botButtonsMessageObject.getId()).apply();
            }
            if (byBackButton && searchingType != 0 || forceAnimate) {
                setSearchingTypeInternal(0, true);
                if (emojiView != null) {
                    emojiView.closeSearch(true);
                }
                if (messageEditText != null) {
                    messageEditText.requestFocus();
                }
                setStickersExpanded(false, true, false);
                if (emojiTabOpen) {
                    checkSendButton(true);
                }
            } else {
                if (searchingType != 0) {
                    setSearchingTypeInternal(0, false);
                    emojiView.closeSearch(false);
                    if (messageEditText != null) {
                        messageEditText.requestFocus();
                    }
                } else if (stickersExpanded) {
                    setStickersExpanded(false, true, false);
                } else {
                    showPopup(0, POPUP_CONTENT_EMOJI_KEYBOARD, true, waitKeyboardOpen && !byBackButton);
                }
            }
            return true;
        }
        return false;
    }

    private void setSearchingTypeInternal(int searchingType, boolean animated) {
        boolean showSearchingNew = searchingType != 0;
        boolean showSearchingOld = this.searchingType != 0;
        if (showSearchingNew != showSearchingOld) {
            if (searchAnimator != null) {
                searchAnimator.removeAllListeners();
                searchAnimator.cancel();
            }
            if (!animated) {
                searchToOpenProgress = showSearchingNew ? 1f : 0f;
                if (emojiView != null) {
                    emojiView.searchProgressChanged();
                }
            } else {
                searchAnimator = ValueAnimator.ofFloat(searchToOpenProgress, showSearchingNew ? 1f : 0f);
                searchAnimator.addUpdateListener(valueAnimator -> {
                    searchToOpenProgress = (float) valueAnimator.getAnimatedValue();
                    if (emojiView != null) {
                        emojiView.searchProgressChanged();
                    }
                });
                searchAnimator.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        searchToOpenProgress = showSearchingNew ? 1f : 0f;
                        if (emojiView != null) {
                            emojiView.searchProgressChanged();
                        }
                    }
                });
                searchAnimator.setDuration(220);
                searchAnimator.setInterpolator(CubicBezierInterpolator.DEFAULT);
                searchAnimator.start();
            }
        }

        this.searchingType = searchingType;
    }

    public boolean isCurrentPageEmoji() {
        return emojiView != null && emojiView.getCurrentPage() == 0;
    }

    public void openKeyboardInternal() {
        if (hasBotWebView() && botCommandsMenuIsShowing() || BaseFragment.hasSheets(parentFragment)) {
            return;
        }
        showPopup(AndroidUtilities.usingHardwareInput || AndroidUtilities.isInMultiwindow || parentFragment != null && parentFragment.isInBubbleMode() || isPaused ? 0 : 2, POPUP_CONTENT_EMOJI_KEYBOARD);
        if (delegate != null) {
            delegate.onKeyboardRequested();
        }
        if (messageEditText != null) {
            messageEditText.requestFocus();
        }
        AndroidUtilities.showKeyboard(messageEditText);
        if (isPaused) {
            showKeyboardOnResume = true;
        } else if (!AndroidUtilities.usingHardwareInput && !keyboardVisible && !AndroidUtilities.isInMultiwindow && (parentFragment == null || !parentFragment.isInBubbleMode())) {
            waitingForKeyboardOpen = true;
            if (emojiView != null) {
                emojiView.onTouchEvent(MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, 0, 0, 0));
            }
            AndroidUtilities.cancelRunOnUIThread(openKeyboardRunnable);
            AndroidUtilities.runOnUIThread(openKeyboardRunnable, 100);
        }
    }

    public boolean isEditingMessage() {
        return editingMessageObject != null;
    }

    public MessageObject getEditingMessageObject() {
        return editingMessageObject;
    }

    public boolean isEditingCaption() {
        return editingCaption;
    }

    public boolean hasAudioToSend() {
        return audioToSendMessageObject != null || videoToSendMessageObject != null;
    }

    public void openKeyboard() {
        if (hasBotWebView() && botCommandsMenuIsShowing() || BaseFragment.hasSheets(parentFragment)) {
            return;
        }
        if (delegate != null) {
            delegate.onKeyboardRequested();
        }
        if (messageEditText != null && !AndroidUtilities.showKeyboard(messageEditText)) {
            messageEditText.clearFocus();
            messageEditText.requestFocus();
        }
    }

    public void closeKeyboard() {
        AndroidUtilities.hideKeyboard(messageEditText);
    }

    public boolean isPopupShowing() {
        return emojiViewVisible || botKeyboardViewVisible;
    }

    public boolean canHidePopupByBackButton() {
        if (!isPopupShowing()) {
            return false;
        }
        return !(currentPopupContentType == POPUP_CONTENT_BOT_KEYBOARD && botReplyMarkup != null && botReplyMarkup.is_persistent && botButtonsMessageObject != null);
    }

    public boolean closeCreationLinkDialog(boolean invoked) {
        return messageEditText != null && messageEditText.closeCreationLinkDialog(invoked);
    }

    public boolean isKeyboardVisible() {
        return keyboardVisible;
    }

    public boolean isWaitingForKeyboard() {
        return waitingForKeyboardOpen;
    }

    public void addRecentGif(TLRPC.Document searchImage) {
        MediaDataController.getInstance(currentAccount).addRecentGif(searchImage, (int) (System.currentTimeMillis() / 1000), true);
        if (emojiView != null) {
            emojiView.addRecentGif(searchImage);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w != oldw && stickersExpanded) {
            setSearchingTypeInternal(0, false);
            emojiView.closeSearch(false);
            setStickersExpanded(false, false, false);
        }
        if (videoTimelineView != null) {
            videoTimelineView.clearFrames();
        }
    }

    public boolean isStickersExpanded() {
        return stickersExpanded;
    }

    @Override
    public void onSizeChanged(int height, boolean isWidthGreater) {
        if (searchingType != 0) {
            lastSizeChangeValue1 = height;
            lastSizeChangeValue2 = isWidthGreater;
            keyboardVisible = height > 0;
            checkBotMenu();
            return;
        }
        if (height > dp(50) && keyboardVisible && !AndroidUtilities.isInMultiwindow) {
            if (isWidthGreater) {
                keyboardHeightLand = height;
                MessagesController.getGlobalEmojiSettings().edit().putInt("kbd_height_land3", keyboardHeightLand).commit();
            } else {
                keyboardHeight = height;
                MessagesController.getGlobalEmojiSettings().edit().putInt("kbd_height", keyboardHeight).commit();
            }
        }

        if (keyboardVisible) {
            if (emojiViewVisible && emojiView == null) {
                emojiViewVisible = false;
            }
        }

        if (isPopupShowing()) {
            int newHeight = isWidthGreater ? keyboardHeightLand : keyboardHeight;
            if (parentFragment != null && parentFragment.getParentLayout() != null) {
                newHeight -= parentFragment.getParentLayout().getBottomTabsHeight(false);
            }
            if (currentPopupContentType == POPUP_CONTENT_BOT_KEYBOARD && !botKeyboardView.isFullSize()) {
                newHeight = Math.min(botKeyboardView.getKeyboardHeight(), newHeight);
            }

            View currentView = null;
            if (currentPopupContentType == 0) {
                currentView = emojiView;
            } else if (currentPopupContentType == POPUP_CONTENT_BOT_KEYBOARD) {
                currentView = botKeyboardView;
            }
            if (botKeyboardView != null) {
                botKeyboardView.setPanelHeight(newHeight);
                if (windowInsetsInAppController != null && newHeight > 0 && currentPopupContentType == POPUP_CONTENT_BOT_KEYBOARD) {
                    windowInsetsInAppController.requestInAppKeyboardHeightIncludeNavbar(newHeight);
                }
            }

            if (currentView != null) {
                FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) currentView.getLayoutParams();

                final boolean needRebuild = !closeAnimationInProgress && !stickersExpanded
                    && ((layoutParams.width != AndroidUtilities.displaySize.x || layoutParams.height != newHeight) &&
                        (windowInsetsInAppController == null || layoutParams.width != LayoutHelper.MATCH_PARENT || layoutParams.height != LayoutHelper.MATCH_PARENT));

                if (needRebuild) {
                    if (windowInsetsInAppController == null) {
                        layoutParams.width = AndroidUtilities.displaySize.x;
                        layoutParams.height = newHeight;
                        currentView.setLayoutParams(layoutParams);
                    }
                    if (sizeNotifierLayout != null) {
                        int oldHeight = emojiPadding;
                        emojiPadding = layoutParams.height;
                        sizeNotifierLayout.requestLayout();
                        onWindowSizeChanged();
                        if (smoothKeyboard && !keyboardVisible && oldHeight != emojiPadding && pannelAnimationEnabled()) {
                            panelAnimation = new AnimatorSet();
                            if (windowInsetsInAppController != null) {
                                panelAnimation.playTogether(ObjectAnimator.ofFloat(emojiPadding - oldHeight, 0));
                            } else {
                                panelAnimation.playTogether(ObjectAnimator.ofFloat(currentView, View.TRANSLATION_Y, emojiPadding - oldHeight, 0));
                            }
                            panelAnimation.setInterpolator(AdjustPanLayoutHelper.keyboardInterpolator);
                            panelAnimation.setDuration(AdjustPanLayoutHelper.keyboardDuration);
                            panelAnimation.addListener(new AnimatorListenerAdapter() {
                                @Override
                                public void onAnimationEnd(Animator animation) {
                                    panelAnimation = null;
                                    if (delegate != null) {
                                        delegate.bottomPanelTranslationYChanged(0);
                                    }
                                    requestLayout();
                                    notificationsLocker.unlock();
                                }
                            });
                            AndroidUtilities.runOnUIThread(runEmojiPanelAnimation, 50);
                            notificationsLocker.lock();
                            requestLayout();
                        }
                    }
                }
            }
        }

        if (lastSizeChangeValue1 == height && lastSizeChangeValue2 == isWidthGreater) {
            onWindowSizeChanged();
            return;
        }
        lastSizeChangeValue1 = height;
        lastSizeChangeValue2 = isWidthGreater;

        boolean oldValue = keyboardVisible;
        keyboardVisible = height > 0;
        checkBotMenu();
        if (keyboardVisible && isPopupShowing() && stickersExpansionAnim == null) {
            showPopup(0, currentPopupContentType);
        } else if (!keyboardVisible && !isPopupShowing() && botButtonsMessageObject != null && replyingMessageObject != botButtonsMessageObject && (!hasBotWebView() && !botCommandsMenuIsShowing() && !BaseFragment.hasSheets(parentFragment)) && (messageEditText == null || TextUtils.isEmpty(messageEditText.getText())) && botReplyMarkup != null && !botReplyMarkup.rows.isEmpty()) {
            if (sizeNotifierLayout.adjustPanLayoutHelper.animationInProgress()) {
                sizeNotifierLayout.adjustPanLayoutHelper.stopTransition();
            } else {
                sizeNotifierLayout.adjustPanLayoutHelper.ignoreOnce();
            }
            showPopup(1, POPUP_CONTENT_BOT_KEYBOARD, false);
        }
        if (emojiPadding != 0 && !keyboardVisible && keyboardVisible != oldValue && !isPopupShowing()) {
            emojiPadding = 0;
            sizeNotifierLayout.requestLayout();
        }
        if (keyboardVisible && waitingForKeyboardOpen) {
            waitingForKeyboardOpen = false;
            if (clearBotButtonsOnKeyboardOpen) {
                clearBotButtonsOnKeyboardOpen = false;
                botKeyboardView.setButtons(botReplyMarkup);
            }

            AndroidUtilities.cancelRunOnUIThread(openKeyboardRunnable);
        }
        onWindowSizeChanged();
    }

    public void checkReactionsButton(boolean visible) {
        AndroidUtilities.updateViewVisibilityAnimated(reactionsButton, visible, 0.1f, true);
    }

    public int getEmojiPadding() {
        return emojiPadding;
    }

    public int getVisibleEmojiPadding() {
        return emojiViewVisible ? emojiPadding : 0;
    }

    private MessageObject getThreadMessage() {
        return parentFragment != null ? parentFragment.getThreadMessage() : null;
    }

    private int getThreadMessageId() {
        return parentFragment != null && parentFragment.getThreadMessage() != null ? parentFragment.getThreadMessage().getId() : 0;
    }

    @SuppressWarnings("unchecked")
    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.aiChatStyleUpdated) { // [AI-ALWAYS] set here, on another device or reverted after an error
            if (account == currentAccount && args.length > 0 && (long) args[0] == aiDialogId()) updateAiAlways();
            return;
        }
        if (id == NotificationCenter.emojiLoaded) {
            if (emojiView != null) {
                emojiView.invalidateViews();
            }
            if (botKeyboardView != null) {
                botKeyboardView.invalidateViews();
            }
            if (messageEditText != null) {
                messageEditText.postInvalidate();
                messageEditText.invalidateForce();
            }
        } else if (id == NotificationCenter.recordProgressChanged) {
            int guid = (Integer) args[0];
            if (guid != recordingGuid) {
                return;
            }

            if (recordInterfaceState != 0 && !wasSendTyping && !isInScheduleMode()) {
                wasSendTyping = true;
                accountInstance.getMessagesController().sendTyping(dialog_id, getThreadMessageId(), isInVideoMode() ? 7 : 1, 0);
            }

            if (recordCircle != null) {
                recordCircle.setAmplitude((Double) args[1]);
            }
        } else if (id == NotificationCenter.closeChats) {
            if (messageEditText != null && messageEditText.isFocused()) {
                AndroidUtilities.hideKeyboard(messageEditText);
            }
        } else if (id == NotificationCenter.recordStartError || id == NotificationCenter.recordStopped) {
            int guid = (Integer) args[0];
            if (guid != recordingGuid) {
                return;
            }
            if (recordingAudioVideo) {
                recordingAudioVideo = false;
                if (id == NotificationCenter.recordStopped) {
                    Integer reason = (Integer) args[1];
                    int state;
                    if (reason == 4) {
                        state = RECORD_STATE_CANCEL_BY_TIME;
                    } else if (isInVideoMode() && reason == 5) {
                        state = RECORD_STATE_SENDING;
                    } else {
                        if (reason == 0) {
                            state = RECORD_STATE_CANCEL_BY_GESTURE;
                        } else if (reason == 6) {
                            state = RECORD_STATE_CANCEL;
                        } else {
                            state = RECORD_STATE_PREPARING;
                        }
                    }
                    if (state != RECORD_STATE_PREPARING) {
                        updateRecordInterface(state, true);
                    }
                } else {
                    updateRecordInterface(RECORD_STATE_CANCEL, true);
                }
            }
        } else if (id == NotificationCenter.recordStarted) {
            int guid = (Integer) args[0];
            if (guid != recordingGuid) {
                return;
            }
            boolean audio = (Boolean) args[1];
            isInVideoMode = !audio;
            if (audioVideoSendButton != null) {
                audioVideoSendButton.setState(audio ? ChatActivityEnterViewAnimatedIconView.State.VOICE : ChatActivityEnterViewAnimatedIconView.State.VIDEO, true);
            }
            if (!recordingAudioVideo) {
                recordingAudioVideo = true;
                updateRecordInterface(RECORD_STATE_ENTER, true);
            } else if (recordCircle != null) {
                recordCircle.showWaves(true, true);
            }
            if (recordTimerView != null) {
                recordTimerView.start(millisecondsRecorded);
            }
            if (recordDot != null) {
                recordDot.enterAnimation = false;
            }
        } else if (id == NotificationCenter.recordPaused) {
            recordingAudioVideo = false;
            audioToSend = null;
            videoToSendMessageObject = null;
        } else if (id == NotificationCenter.recordResumed) {
            audioToSend = null;
            videoToSendMessageObject = null;
            if (recordTimerView != null) {
                recordTimerView.start(millisecondsRecorded);
            }
            checkSendButton(true);
            recordingAudioVideo = true;
            updateRecordInterface(RECORD_STATE_ENTER, true);
        } else if (id == NotificationCenter.audioDidSent) {
            int guid = (Integer) args[0];
            if (guid != recordingGuid) {
                return;
            }
            millisecondsRecorded = 0;
            Object audio = args[1];
            if (audio instanceof VideoEditedInfo) {
                videoToSendMessageObject = (VideoEditedInfo) audio;

                audioToSendPath = (String) args[2];
                ArrayList<Bitmap> keyframes = (ArrayList<Bitmap>) args[3];
                millisecondsRecorded = videoToSendMessageObject.estimatedDuration;

                if (videoTimelineView != null) {
                    videoTimelineView.setVideoPath(audioToSendPath);
                    videoTimelineView.setKeyframes(keyframes);
                    videoTimelineView.setVisibility(VISIBLE);
                    videoTimelineView.setMinProgressDiff(1000.0f / videoToSendMessageObject.estimatedDuration);
                    isRecordingStateChanged();
                }
                updateRecordInterface(RECORD_STATE_PREPARING, true);
                checkSendButton(false);
            } else {
                audioToSend = (TLRPC.TL_document) args[1];
                audioToSendPath = (String) args[2];
                boolean fromDraft = args.length >= 4 && (boolean) args[3];
                float left = args.length >= 5 ? (float) args[4] : 0.0f;
                float right = args.length >= 6 ? (float) args[5] : 1.0f;
                if (audioToSend != null) {
                    createRecordAudioPanel();
                    if (recordedAudioPanel == null) {
                        return;
                    }

                    TLRPC.TL_message message = new TLRPC.TL_message();
                    message.out = true;
                    message.id = 0;
                    message.peer_id = new TLRPC.TL_peerUser();
                    message.from_id = new TLRPC.TL_peerUser();
                    message.peer_id.user_id = message.from_id.user_id = UserConfig.getInstance(currentAccount).getClientUserId();
                    message.date = (int) (System.currentTimeMillis() / 1000);
                    message.message = "";
                    message.attachPath = audioToSendPath;
                    message.media = new TLRPC.TL_messageMediaDocument();
                    message.media.flags |= 3;
                    message.media.document = audioToSend;
                    message.flags |= TLRPC.MESSAGE_FLAG_HAS_MEDIA | TLRPC.MESSAGE_FLAG_HAS_FROM_ID;
                    audioToSendMessageObject = new MessageObject(UserConfig.selectedAccount, message, false, true);

                    recordedAudioPanel.setAlpha(1.0f);
                    recordedAudioPanel.setVisibility(VISIBLE);
                    recordDeleteImageView.setVisibility(VISIBLE);
                    recordDeleteImageView.setAlpha(0f);
                    recordDeleteImageView.setScaleY(0f);
                    recordDeleteImageView.setScaleX(0f);
                    double duration = 0;
                    for (int a = 0; a < audioToSend.attributes.size(); a++) {
                        TLRPC.DocumentAttribute attribute = audioToSend.attributes.get(a);
                        if (attribute instanceof TLRPC.TL_documentAttributeAudio) {
                            duration = attribute.duration;
                            break;
                        }
                    }

                    byte[] waveform = null;
                    for (int a = 0; a < audioToSend.attributes.size(); a++) {
                        TLRPC.DocumentAttribute attribute = audioToSend.attributes.get(a);
                        if (attribute instanceof TLRPC.TL_documentAttributeAudio) {
                            if (attribute.waveform == null || attribute.waveform.length == 0) {
                                attribute.waveform = MediaController.getWaveform(audioToSendPath);
                            }
                            waveform = attribute.waveform;
                            break;
                        }
                    }
                    if (fromDraft && attachButton != null) {
                        attachButton.setAlpha(attachButtonAlpha = 0f);
                        attachButton.setScaleX(0);
                        attachButton.setScaleY(0);
                    }
                    millisecondsRecorded = (long) (duration * 1000L);
                    audioTimelineView.init(audioToSendPath, duration, waveform, left, right);
                    checkSendButton(false);
                    if (fromDraft) {
                        createRecordCircle();
                        createRecordPanel();
                        createRecordAudioPanel();
                        recordInterfaceState = 1;
                        recordCircle.resetLockTranslation(false);
                        recordControlsCircleScale.set(recordCircle, 1f);
                        if (controlsView != null) {
                            controlsView.setVisibility(VISIBLE);
                            controlsView.setAlpha(1f);
                        }
                    }
                    updateRecordInterface(RECORD_STATE_PREPARING, !fromDraft);
                    if (fromDraft && org.telegram.ui.VoiceLive.VoiceLive.isFieldMode()) {
                        // [VOICE-FIELD-KEEP] user 11-14: back in the chat the draft's bar popped in (it loads a moment after
                        // the chat opens, unanimated) — it now fades / rises in, and the field's text comes up on the same frame
                        // user 11-14: no entrance either way (the field rose from below, the islands came from above) — the bar,
                        // the field and its islands are simply there, on the same frame
                        if (!destroyed && audioToSend != null) ensureVoiceLive().sync();
                    }
                } else {
                    if (delegate != null) {
                        delegate.onMessageSend(null, true, 0, 0, 0);
                    }
                }
            }
        } else if (id == NotificationCenter.audioRouteChanged) {
            if (parentActivity != null) {
                boolean frontSpeaker = (Boolean) args[0];
                parentActivity.setVolumeControlStream(frontSpeaker ? AudioManager.STREAM_VOICE_CALL : AudioManager.USE_DEFAULT_STREAM_TYPE);
            }
        } else if (id == NotificationCenter.messagePlayingProgressDidChanged) {
            Integer mid = (Integer) args[0];
            if (audioToSendMessageObject != null && MediaController.getInstance().isPlayingMessage(audioToSendMessageObject)) {
                MessageObject player = MediaController.getInstance().getPlayingMessageObject();
                audioToSendMessageObject.audioProgress = player.audioProgress;
                audioToSendMessageObject.audioProgressSec = player.audioProgressSec;
//                if (!recordedAudioSeekBar.isDragging()) {
//                    recordedAudioSeekBar.setProgress(audioToSendMessageObject.audioProgress);
//                }
            }
        } else if (id == NotificationCenter.featuredStickersDidLoad) {
            if (emojiButton != null) {
                emojiButton.invalidate();
            }
        } else if (id == NotificationCenter.messageReceivedByServer2) {
            Boolean scheduled = (Boolean) args[6];
            if (scheduled) {
                return;
            }
            long did = (Long) args[3];
            Integer newMsgId = (Integer) args[1];
            if (did == dialog_id && info != null && info.slowmode_seconds != 0 && !MessageObject.isEphemeralMessageId(newMsgId)) {
                TLRPC.Chat chat = accountInstance.getMessagesController().getChat(info.id);
                if (chat != null && !ChatObject.hasAdminRights(chat) && !ChatObject.isIgnoredChatRestrictionsForBoosters(chat)) {
                    info.slowmode_next_send_date = ConnectionsManager.getInstance(currentAccount).getCurrentTime() + info.slowmode_seconds;
                    info.flags |= 262144;
                    setSlowModeTimer(info.slowmode_next_send_date);
                }
            }
        } else if (id == NotificationCenter.sendingMessagesChanged) {
            if (info != null) {
                updateSlowModeText();
            }
        } else if (id == NotificationCenter.audioRecordTooShort) {
            audioToSend = null;
            videoToSendMessageObject = null;
            updateRecordInterface(RECORD_STATE_CANCEL_BY_TIME, true);
        } else if (id == NotificationCenter.updateBotMenuButton) {
            long botId = (long) args[0];
            TL_bots.BotMenuButton botMenuButton = (TL_bots.BotMenuButton) args[1];

            if (botId == dialog_id) {
                if (botMenuButton instanceof TL_bots.TL_botMenuButton) {
                    TL_bots.TL_botMenuButton webViewButton = (TL_bots.TL_botMenuButton) botMenuButton;
                    botMenuWebViewTitle = webViewButton.text;
                    botMenuWebViewUrl = webViewButton.url;
                    botMenuButtonType = BotMenuButtonType.WEB_VIEW;
                } else if (hasBotCommands || hasQuickReplies) {
                    botMenuButtonType = BotMenuButtonType.COMMANDS;
                } else {
                    botMenuButtonType = BotMenuButtonType.NO_BUTTON;
                }

                updateBotButton(false);
            }
        } else if (id == NotificationCenter.didUpdatePremiumGiftFieldIcon) {
            updateGiftButton(true);
        } else if (id == NotificationCenter.currentUserPremiumStatusChanged) {
            if (richDraftActive && sendButton != null) {
                sendButton.setLocked(!UserConfig.getInstance(currentAccount).isPremium());
            }
        }
    }

    public void onRequestPermissionsResultFragment(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == 2) {
            if (pendingLocationButton != null) {
                if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    SendMessagesHelper.getInstance(currentAccount).sendCurrentLocation(pendingMessageObject, pendingLocationButton);
                }
                pendingLocationButton = null;
                pendingMessageObject = null;
            }
        }
    }

    public void checkStickresExpandHeight() {
        if (emojiView == null) {
            return;
        }
        final int origHeight = AndroidUtilities.displaySize.x > AndroidUtilities.displaySize.y ? keyboardHeightLand : keyboardHeight;
        int newHeight = originalViewHeight
            - AndroidUtilities.statusBarHeight
            - AndroidUtilities.navigationBarHeight
            - dp(6)
            - ActionBar.getCurrentActionBarHeight()
            - getHeight();
        if (searchingType == 2) {
            newHeight = Math.min(newHeight, dp(175) + origHeight);
        }
        int currentHeight = emojiView.getLayoutParams().height;
        if (currentHeight == newHeight) {
            return;
        }
        if (stickersExpansionAnim != null) {
            stickersExpansionAnim.cancel();
            stickersExpansionAnim = null;
        }
        stickersExpandedHeight = newHeight;
        if (currentHeight > newHeight) {
            Runnable animationEndRunnable = () -> {
                if (emojiView != null) {
                    if (windowInsetsInAppController == null) {
                        emojiView.getLayoutParams().height = stickersExpandedHeight;
                    }
                    emojiView.setLayerType(LAYER_TYPE_NONE, null);
                }
            };
            emojiView.setLayerType(LAYER_TYPE_HARDWARE, null);
            if (overrideKeyboardAnimation) {
                this.animationEndRunnable = animationEndRunnable;
            } else {
                AnimatorSet anims = new AnimatorSet();
                if (windowInsetsInAppController != null) {
                    anims.playTogether(
                            ObjectAnimator.ofInt(-(stickersExpandedHeight - origHeight)),
                            ObjectAnimator.ofInt(-(stickersExpandedHeight - origHeight))
                    );
                } else {
                    anims.playTogether(
                            ObjectAnimator.ofInt(this, roundedTranslationYProperty, -(stickersExpandedHeight - origHeight)),
                            ObjectAnimator.ofInt(emojiView, roundedTranslationYProperty, -(stickersExpandedHeight - origHeight))
                    );
                    ((ObjectAnimator) anims.getChildAnimations().get(0)).addUpdateListener(animation -> sizeNotifierLayout.invalidate());

                }
                anims.setDuration(300);
                anims.setInterpolator(CubicBezierInterpolator.DEFAULT);
                anims.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        stickersExpansionAnim = null;
                        animationEndRunnable.run();
                    }
                });
                stickersExpansionAnim = anims;
                anims.start();
            }
        } else {
            if (windowInsetsInAppController == null) {
                emojiView.getLayoutParams().height = stickersExpandedHeight;
            }
            sizeNotifierLayout.requestLayout();
            int start = 0, end = 0;
            if (messageEditText != null) {
                start = messageEditText.getSelectionStart();
                end = messageEditText.getSelectionEnd();
                messageEditText.setText(messageEditText.getText()); // dismiss action mode, if any
                messageEditText.setSelection(start, end);
            }
            AnimatorSet anims = new AnimatorSet();
            if (windowInsetsInAppController != null) {
                anims.playTogether(
                        ObjectAnimator.ofInt(-(stickersExpandedHeight - origHeight)),
                        ObjectAnimator.ofInt(-(stickersExpandedHeight - origHeight))
                );
            } else {
                anims.playTogether(
                        ObjectAnimator.ofInt(this, roundedTranslationYProperty, -(stickersExpandedHeight - origHeight)),
                        ObjectAnimator.ofInt(emojiView, roundedTranslationYProperty, -(stickersExpandedHeight - origHeight))
                );
                ((ObjectAnimator) anims.getChildAnimations().get(0)).addUpdateListener(animation -> sizeNotifierLayout.invalidate());
            }
            anims.setDuration(300);
            anims.setInterpolator(CubicBezierInterpolator.DEFAULT);
            anims.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    stickersExpansionAnim = null;
                    emojiView.setLayerType(LAYER_TYPE_NONE, null);
                }
            });
            stickersExpansionAnim = anims;
            emojiView.setLayerType(LAYER_TYPE_HARDWARE, null);
            anims.start();
        }

        if (windowInsetsInAppController != null) {
            windowInsetsInAppController.requestInAppKeyboardHeightIncludeNavbar(newHeight);
        }
    }

    public void setStickersExpanded(boolean expanded, boolean animated, boolean byDrag) {
        setStickersExpanded(expanded, animated, byDrag, true);
    }
    public void setStickersExpanded(boolean expanded, boolean animated, boolean byDrag, boolean stopAllHeavy) {
        if (adjustPanLayoutHelper != null && adjustPanLayoutHelper.animationInProgress() || waitingForKeyboardOpenAfterAnimation) {
            return;
        }
        if (emojiView == null || !byDrag && stickersExpanded == expanded) {
            return;
        }
        stickersExpanded = expanded;
        if (delegate != null) {
            delegate.onStickersExpandedChange();
        }
        final int origHeight = AndroidUtilities.displaySize.x > AndroidUtilities.displaySize.y ? keyboardHeightLand : keyboardHeight;
        if (stickersExpansionAnim != null) {
            stickersExpansionAnim.cancel();
            stickersExpansionAnim = null;
        }
        if (stickersExpanded) {
            if (stopAllHeavy) {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.stopAllHeavyOperations, 1);
            }
            originalViewHeight = sizeNotifierLayout.getHeight();
            stickersExpandedHeight = originalViewHeight
                - AndroidUtilities.statusBarHeight
                - AndroidUtilities.navigationBarHeight
                - dp(6)
                - ActionBar.getCurrentActionBarHeight()
                - getHeight();
            if (searchingType == 2) {
                stickersExpandedHeight = Math.min(stickersExpandedHeight, dp(175) + origHeight);
            }
            if (windowInsetsInAppController == null) {
                emojiView.getLayoutParams().height = stickersExpandedHeight;
            }
            sizeNotifierLayout.requestLayout();
            if (shouldDrawBackground) {
                sizeNotifierLayout.setForeground(new ScrimDrawable());
            }
            int start = 0, end = 0;
            if (messageEditText != null) {
                start = messageEditText.getSelectionStart();
                end = messageEditText.getSelectionEnd();
                messageEditText.setText(messageEditText.getText()); // dismiss action mode, if any
                messageEditText.setSelection(start, end);
            }
            if (animated) {
                AnimatorSet anims = new AnimatorSet();
                if (windowInsetsInAppController != null) {
                    anims.playTogether(
                            ObjectAnimator.ofInt(-(stickersExpandedHeight - origHeight)),
                            ObjectAnimator.ofInt(-(stickersExpandedHeight - origHeight)),
                            ObjectAnimator.ofFloat(stickersArrow, "animationProgress", 1)
                    );
                } else {
                    anims.playTogether(
                            ObjectAnimator.ofInt(this, roundedTranslationYProperty, -(stickersExpandedHeight - origHeight)),
                            ObjectAnimator.ofInt(emojiView, roundedTranslationYProperty, -(stickersExpandedHeight - origHeight)),
                            ObjectAnimator.ofFloat(stickersArrow, "animationProgress", 1)
                    );
                }
                anims.setDuration(300);
                anims.setInterpolator(CubicBezierInterpolator.DEFAULT);
                if (windowInsetsInAppController == null) {
                    ((ObjectAnimator) anims.getChildAnimations().get(0)).addUpdateListener(animation -> {
                        stickersExpansionProgress = Math.abs(getTranslationY() / (-(stickersExpandedHeight - origHeight)));
                        sizeNotifierLayout.invalidate();
                    });
                }

                anims.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        stickersExpansionAnim = null;
                        emojiView.setLayerType(LAYER_TYPE_NONE, null);
                        notificationsLocker.unlock();
                    }
                });
                stickersExpansionAnim = anims;
                emojiView.setLayerType(LAYER_TYPE_HARDWARE, null);
                notificationsLocker.lock();
                stickersExpansionProgress = 0f;
                sizeNotifierLayout.invalidate();
                anims.start();
            } else {
                stickersExpansionProgress = 1;
                if (windowInsetsInAppController == null) {
                    setTranslationY(-(stickersExpandedHeight - origHeight));
                    emojiView.setTranslationY(-(stickersExpandedHeight - origHeight));
                }
                if (stickersArrow != null) {
                    stickersArrow.setAnimationProgress(1);
                }
            }

            if (windowInsetsInAppController != null) {
                windowInsetsInAppController.requestInAppKeyboardHeightIncludeNavbar(stickersExpandedHeight);
            }

        } else {
            if (stopAllHeavy) {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.startAllHeavyOperations, 1);
            }
            if (animated) {
                closeAnimationInProgress = true;
                AnimatorSet anims = new AnimatorSet();
                if (windowInsetsInAppController != null) {
                    anims.playTogether(
                            ObjectAnimator.ofInt(0),
                            ObjectAnimator.ofInt(0),
                            ObjectAnimator.ofFloat(stickersArrow, "animationProgress", 0)
                    );
                } else {
                    anims.playTogether(
                            ObjectAnimator.ofInt(this, roundedTranslationYProperty, 0),
                            ObjectAnimator.ofInt(emojiView, roundedTranslationYProperty, 0),
                            ObjectAnimator.ofFloat(stickersArrow, "animationProgress", 0)
                    );
                }
                anims.setDuration(300);
                anims.setInterpolator(CubicBezierInterpolator.DEFAULT);
                if (windowInsetsInAppController == null) {
                    ((ObjectAnimator) anims.getChildAnimations().get(0)).addUpdateListener(animation -> {
                        stickersExpansionProgress = getTranslationY() / (-(stickersExpandedHeight - origHeight));
                        sizeNotifierLayout.invalidate();
                    });
                }
                anims.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        closeAnimationInProgress = false;
                        stickersExpansionAnim = null;
                        if (emojiView != null) {
                            if (windowInsetsInAppController == null) {
                                emojiView.getLayoutParams().height = origHeight;
                            }
                            emojiView.setLayerType(LAYER_TYPE_NONE, null);
                        }
                        if (sizeNotifierLayout != null) {
                            sizeNotifierLayout.requestLayout();
                            sizeNotifierLayout.setForeground(null);
                            sizeNotifierLayout.setWillNotDraw(false);
                        }
                        if (keyboardVisible && isPopupShowing()) {
                            showPopup(0, currentPopupContentType);
                        }
                        if (onEmojiSearchClosed != null) {
                            onEmojiSearchClosed.run();
                            onEmojiSearchClosed = null;
                        }
                        notificationsLocker.unlock();
                    }
                });
                stickersExpansionProgress = 1f;
                sizeNotifierLayout.invalidate();
                stickersExpansionAnim = anims;
                emojiView.setLayerType(LAYER_TYPE_HARDWARE, null);
                notificationsLocker.lock();
                anims.start();
            } else {
                stickersExpansionProgress = 0;
                if (windowInsetsInAppController == null) {
                    setTranslationY(0);
                    emojiView.setTranslationY(0);
                    emojiView.getLayoutParams().height = origHeight;
                }
                sizeNotifierLayout.requestLayout();
                sizeNotifierLayout.setForeground(null);
                sizeNotifierLayout.setWillNotDraw(false);
                if (stickersArrow != null) {
                    stickersArrow.setAnimationProgress(0);
                }
            }

            if (windowInsetsInAppController != null) {
                windowInsetsInAppController.requestInAppKeyboardHeightIncludeNavbar(origHeight);
            }
        }
        if (expandStickersButton != null) {
            if (stickersExpanded) {
                expandStickersButton.setContentDescription(getString("AccDescrCollapsePanel", R.string.AccDescrCollapsePanel));
            } else {
                expandStickersButton.setContentDescription(getString("AccDescrExpandPanel", R.string.AccDescrExpandPanel));
            }
        }
    }

    public boolean swipeToBackEnabled() {
        if (recordingAudioVideo) {
            return false;
        }
        if (isInVideoMode() && recordedAudioPanel != null && recordedAudioPanel.getVisibility() == View.VISIBLE) {
            return false;
        }
        if (hasBotWebView() && botCommandsMenuButton.isOpened() || BaseFragment.hasSheets(parentFragment)) {
            return false;
        }
        return true;
    }

    public int getHeightWithTopView() {
        int h = getMeasuredHeight();
        if (topView != null && topView.getVisibility() == View.VISIBLE) {
            h -= (1f - getTopViewEnterProgress()) * topView.getLayoutParams().height;
        }
        return h;
    }

    public void setAdjustPanLayoutHelper(AdjustPanLayoutHelper adjustPanLayoutHelper) {
        this.adjustPanLayoutHelper = adjustPanLayoutHelper;
    }

    public AdjustPanLayoutHelper getAdjustPanLayoutHelper() {
        return adjustPanLayoutHelper;
    }

    public boolean panelAnimationInProgress() {
        return panelAnimation != null;
    }

    public float getTopViewTranslation() {
        if (topView == null || topView.getVisibility() == View.GONE) {
            return 0;
        }
        return topView.getTranslationY();
    }

    public int getAnimatedTop() {
        return animatedTop;
    }

    public void checkAnimation() {

    }

    private class ScrimDrawable extends Drawable {

        private Paint paint;

        public ScrimDrawable() {
            paint = new Paint();
            paint.setColor(0);
        }

        @Override
        public void draw(Canvas canvas) {
            if (emojiView == null) {
                return;
            }
            paint.setAlpha(Math.round(102 * stickersExpansionProgress));
            canvas.drawRect(0, 0, getWidth(), emojiView.getY() - getHeight() + Theme.chat_composeShadowDrawable.getIntrinsicHeight() + (messageEditText == null ? 0 : messageEditText.getOffsetY()), paint);
        }

        @Override
        public void setAlpha(int alpha) {

        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {

        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSPARENT;
        }
    }

    private class SlideTextView extends View {

        TextPaint grayPaint;
        TextPaint bluePaint;

        Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        String slideToCancelString;
        String cancelString;

        float slideToCancelWidth;
        float cancelWidth;
        float cancelToProgress;
        float slideProgress;

        float slideToAlpha;
        float cancelAlpha;

        float xOffset = 0;
        boolean moveForward;
        long lastUpdateTime;

        int cancelCharOffset;

        Path arrowPath = new Path();

        StaticLayout slideToLayout;
        StaticLayout cancelLayout;

        private boolean pressed;
        private boolean externalFrameClock;
        public Rect cancelRect = new Rect();

        void setExternalFrameClock(boolean enabled) {
            externalFrameClock = enabled;
            lastUpdateTime = System.currentTimeMillis();
            invalidate();
        }

        void onExternalFrame() {
            if (externalFrameClock && cancelToProgress != 1f) invalidate();
        }

        Drawable selectableBackground;
        private int lastSize;

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_CANCEL || event.getAction() == MotionEvent.ACTION_UP) {
                setPressed(false);
            }
            if (cancelToProgress == 0 || !isEnabled()) {
                return false;
            }
            int x = (int) event.getX();
            int y = (int) event.getY();
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                pressed = cancelRect.contains(x, y);
                if (pressed) {
                    selectableBackground.setHotspot(x, y);
                    setPressed(true);
                }
                return pressed;
            } else if (pressed) {
                if (event.getAction() == MotionEvent.ACTION_MOVE && !cancelRect.contains(x, y)) {
                    setPressed(false);
                    return false;
                }
                if (event.getAction() == MotionEvent.ACTION_UP && cancelRect.contains(x, y)) {
                    onCancelButtonPressed();
                }
                return true;
            }
            return pressed;
        }

        public void onCancelButtonPressed() {
            if (hasRecordVideo && isInVideoMode()) {
                CameraController.getInstance().cancelOnInitRunnable(onFinishInitCameraRunnable);
                delegate.needStartRecordVideo(5, true, 0, 0, voiceOnce ? 0x7FFFFFFF : 0, effectId, 0);
                sendButton.setEffect(effectId = 0);
            } else {
                delegate.needStartRecordAudio(0);
                MediaController.getInstance().stopRecording(0, false, 0, voiceOnce, 0);
            }
            audioToSend = null;
            audioToSendMessageObject = null;
            videoToSendMessageObject = null;
            millisecondsRecorded = 0;
            recordingAudioVideo = false;
            MediaDataController.getInstance(currentAccount).pushDraftVoiceMessage(dialog_id, parentFragment != null && parentFragment.isTopic ? parentFragment.getTopicId() : 0, null);
            updateRecordInterface(RECORD_STATE_CANCEL, true);
            checkSendButton(true);
        }


        boolean smallSize;

        public SlideTextView(@NonNull Context context) {
            super(context);
            smallSize = AndroidUtilities.displaySize.x <= dp(320);
            grayPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            grayPaint.setTextSize(dp(smallSize ? 13 : 15));

            bluePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            bluePaint.setTextSize(dp(15));

            bluePaint.setTypeface(AndroidUtilities.bold());

            arrowPaint.setColor(getThemedColor(Theme.key_glass_defaultIcon));
            arrowPaint.setStyle(Paint.Style.STROKE);
            arrowPaint.setStrokeWidth(dpf2(smallSize ? 1f : 1.6f));
            arrowPaint.setStrokeCap(Paint.Cap.ROUND);
            arrowPaint.setStrokeJoin(Paint.Join.ROUND);

            slideToCancelString = getString(R.string.SlideToCancel2);

            // sentence case from the langpack ("Cancel"), no forced caps
            cancelString = getString("Cancel", R.string.Cancel);

            cancelCharOffset = slideToCancelString.toLowerCase().indexOf(cancelString.toLowerCase());

            updateColors();
        }

        public void updateColors() {
            grayPaint.setColor(getThemedColor(Theme.key_chat_recordTime));
            bluePaint.setColor(getThemedColor(Theme.key_chat_recordVoiceCancel));
            slideToAlpha = grayPaint.getAlpha();
            cancelAlpha = bluePaint.getAlpha();
            selectableBackground = Theme.createSimpleSelectorCircleDrawable(dp(60), 0, ColorUtils.setAlphaComponent(getThemedColor(Theme.key_chat_recordVoiceCancel), 26));
            selectableBackground.setCallback(this);
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            selectableBackground.setState(getDrawableState());
        }

        @Override
        public boolean verifyDrawable(Drawable drawable) {
            return selectableBackground == drawable || super.verifyDrawable(drawable);
        }

        @Override
        public void jumpDrawablesToCurrentState() {
            super.jumpDrawablesToCurrentState();
            if (selectableBackground != null) {
                selectableBackground.jumpToCurrentState();
            }
        }

        @SuppressLint("DrawAllocation")
        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            int currentSize = getMeasuredHeight() + (getMeasuredWidth() << 16);
            if (lastSize != currentSize) {
                lastSize = currentSize;
                slideToCancelWidth = grayPaint.measureText(slideToCancelString);
                cancelWidth = bluePaint.measureText(cancelString);
                lastUpdateTime = System.currentTimeMillis();

                int heightHalf = getMeasuredHeight() >> 1;
                arrowPath.reset();
                if (smallSize) {
                    arrowPath.setLastPoint(dpf2(2.5f), heightHalf - dpf2(3.12f));
                    arrowPath.lineTo(0, heightHalf);
                    arrowPath.lineTo(dpf2(2.5f), heightHalf + dpf2(3.12f));
                } else {
                    arrowPath.setLastPoint(dpf2(4f), heightHalf - dpf2(5f));
                    arrowPath.lineTo(0, heightHalf);
                    arrowPath.lineTo(dpf2(4f), heightHalf + dpf2(5f));
                }

                slideToLayout = new StaticLayout(slideToCancelString, grayPaint, (int) slideToCancelWidth, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
                cancelLayout = new StaticLayout(cancelString, bluePaint, (int) cancelWidth, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (slideToLayout == null || cancelLayout == null || recordCircle == null) {
                return;
            }
            int w = cancelLayout.getWidth() + dp(16);

            // [DICTATION] Dark: same grey as the lock icon (one tone for the whole hold state); Light unchanged
            final boolean darkUi = AndroidUtilities.computePerceivedBrightness(getThemedColor(Theme.key_windowBackgroundWhite)) < .5f;
            final int slideColor = darkUi && controlsView != null ? controlsView.lockPaint.getColor() : getThemedColor(Theme.key_chat_recordTime);
            grayPaint.setColor(slideColor);
            // keep the colour's own alpha (the lock grey is a translucent white in Dark — overriding it gave pure white)
            grayPaint.setAlpha((int) (Color.alpha(slideColor) * (1f - cancelToProgress) * slideProgress));
            bluePaint.setAlpha((int) (cancelAlpha * cancelToProgress));
            arrowPaint.setColor(grayPaint.getColor());

            if (smallSize) {
                xOffset = dp(16);
            } else {
                long dt = (System.currentTimeMillis() - lastUpdateTime);
                lastUpdateTime = System.currentTimeMillis();
                if (cancelToProgress == 0 && slideProgress > 0.8f) {
                    // [DICTATION] one shared clock for all three hold hints (^ to lock, ↖ to →A, ‹ to cancel): every
                    // arrow moves toward its target on the same frames — same 2 s triangle wave as the pills' chevrons
                    final float tw = (System.currentTimeMillis() % 2000L) / 2000f;
                    final float wave = tw < .5f ? -1f + 4f * tw : 3f - 4f * tw;
                    xOffset = -dp(6) * wave;
                }
            }

            boolean enableTransition = cancelCharOffset >= 0;

            int slideX = (int) ((getMeasuredWidth() - slideToCancelWidth) / 2) + dp(5);
            int cancelX = (int) ((getMeasuredWidth() - cancelWidth) / 2);
            float offset = enableTransition ? slideToLayout.getPrimaryHorizontal(cancelCharOffset) : 0;
            float cancelDiff = enableTransition ? slideX + offset - cancelX : 0;
            float x = slideX + xOffset * (1f - cancelToProgress) * slideProgress - cancelDiff * cancelToProgress + dp(16);

            float offsetY = enableTransition ? 0 : cancelToProgress * dp(12);

            if (cancelToProgress != 1) {
                int slideDelta = (int) (-getMeasuredWidth() / 4 * (1f - slideProgress) + recordCircle.getTranslationX() * 0.3f);
                canvas.save();
                canvas.clipRect((recordTimerView == null ? 0 : recordTimerView.getLeftProperty()) + dp(4), 0, getMeasuredWidth(), getMeasuredHeight());
                canvas.save();
                canvas.translate((int) x - (smallSize ? dp(7) : dp(10)) + slideDelta, offsetY);
                canvas.drawPath(arrowPath, arrowPaint);
                canvas.restore();

                canvas.save();
                canvas.translate((int) x + slideDelta, (getMeasuredHeight() - slideToLayout.getHeight()) / 2f + offsetY);
                slideToLayout.draw(canvas);
                canvas.restore();
                canvas.restore();
            }

            float xi;
            float yi = (getMeasuredHeight() - cancelLayout.getHeight()) / 2f;
            if (!enableTransition) {
                yi -= (dp(12) - offsetY);
            }
            if (enableTransition) {
                // x carries the slide text's +16dp; drop it as the label settles so "Cancel" ends exactly centred
                xi = x + offset - dp(16) * cancelToProgress;
            } else {
                xi = cancelX;
            }
            cancelRect.set((int) xi, (int) yi, (int) (xi + cancelLayout.getWidth()), (int) (yi + cancelLayout.getHeight()));
            cancelRect.inset(-dp(16), -dp(16));
            if (cancelToProgress > 0) {
                selectableBackground.setBounds(
                        getMeasuredWidth() / 2 - w, getMeasuredHeight() / 2 - w,
                        getMeasuredWidth() / 2 + w, getMeasuredHeight() / 2 + w
                );
                selectableBackground.draw(canvas);

                canvas.save();
                canvas.translate(xi, yi);
                cancelLayout.draw(canvas);
                canvas.restore();
            } else {
                setPressed(false);
            }

            if (cancelToProgress != 1 && !externalFrameClock) {
                invalidate();
            }
        }

        @Keep
        public void setCancelToProgress(float cancelToProgress) {
            this.cancelToProgress = cancelToProgress;
        }

        @Keep
        public float getSlideToCancelWidth() {
            return slideToCancelWidth;
        }

        public void setSlideX(float v) {
            slideProgress = v;
        }
    }

    public class TimerView extends View {
        boolean isRunning;
        boolean stoppedInternal;
        String oldString;
        long startTime;
        long stopTime;
        long lastSendTypingTime;
        long externalElapsedMs;
        long lastDrawRealtimeMs;
        boolean externalFrameClock;

        SpannableStringBuilder replaceIn = new SpannableStringBuilder();
        SpannableStringBuilder replaceOut = new SpannableStringBuilder();
        SpannableStringBuilder replaceStable = new SpannableStringBuilder();

        StaticLayout inLayout;
        StaticLayout outLayout;

        float replaceTransition;

        TextPaint textPaint;
        final float replaceDistance = dp(15);
        float left;

        public TimerView(Context context) {
            super(context);
        }

        public void start(long milliseconds) {
            isRunning = true;
            startTime = System.currentTimeMillis() - milliseconds;
            externalElapsedMs = milliseconds;
            lastSendTypingTime = startTime;
            invalidate();
        }

        void setExternalFrameClock(boolean enabled) {
            externalFrameClock = enabled;
            lastDrawRealtimeMs = SystemClock.elapsedRealtime();
            invalidate();
        }

        void onExternalFrame(long durationMs) {
            if (!externalFrameClock) return;
            externalElapsedMs = durationMs;
            invalidate();
        }

        public void stop() {
            if (isRunning) {
                isRunning = false;
                if (startTime > 0) {
                    stopTime = System.currentTimeMillis();
                }
                invalidate();
            }
            lastSendTypingTime = 0;
        }

        @SuppressLint("DrawAllocation")
        @Override
        protected void onDraw(Canvas canvas) {
            if (textPaint == null) {
                textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                textPaint.setTextSize(dp(14));
                textPaint.setTypeface(AndroidUtilities.bold());
                textPaint.setFontFeatureSettings("tnum");
                textPaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            }
            long currentTimeMillis = System.currentTimeMillis();
            long t = isRunning
                    ? externalFrameClock ? externalElapsedMs : currentTimeMillis - startTime
                    : stopTime - startTime;
            long time = t / 1000;
            int ms = (int) (t % 1000L) / 10;

            if (isInVideoMode()) {
                if (t >= 59500 && !stoppedInternal) {
                    startedDraggingX = -1;
                    delegate.needStartRecordVideo(3, true, 0, 0, voiceOnce ? 0x7FFFFFFF : 0, effectId, 0);
                    sendButton.setEffect(effectId = 0);
                    stoppedInternal = true;
                }
            }

            if (isRunning && currentTimeMillis > lastSendTypingTime + 5000) {
                lastSendTypingTime = currentTimeMillis;
                MessagesController.getInstance(currentAccount).sendTyping(dialog_id, getThreadMessageId(), isInVideoMode() ? 7 : 1, 0);
            }

            String newString = AndroidUtilities.formatTimerDurationFast((int) time, ms);
            if (newString.length() >= 3 && oldString != null && oldString.length() >= 3 && newString.length() == oldString.length() && newString.charAt(newString.length() - 3) != oldString.charAt(newString.length() - 3)) {
                int n = newString.length();

                replaceIn.clear();
                replaceOut.clear();
                replaceStable.clear();
                replaceIn.append(newString);
                replaceOut.append(oldString);
                replaceStable.append(newString);

                int inLast = -1;
                int inCount = 0;
                int outLast = -1;
                int outCount = 0;


                for (int i = 0; i < n - 1; i++) {
                    if (oldString.charAt(i) != newString.charAt(i)) {
                        if (outCount == 0) {
                            outLast = i;
                        }
                        outCount++;

                        if (inCount != 0) {
                            EmptyStubSpan span = new EmptyStubSpan();
                            if (i == n - 2) {
                                inCount++;
                            }
                            replaceIn.setSpan(span, inLast, inLast + inCount, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                            replaceOut.setSpan(span, inLast, inLast + inCount, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                            inCount = 0;
                        }
                    } else {
                        if (inCount == 0) {
                            inLast = i;
                        }
                        inCount++;
                        if (outCount != 0) {
                            replaceStable.setSpan(new EmptyStubSpan(), outLast, outLast + outCount, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                            outCount = 0;
                        }
                    }
                }

                if (inCount != 0) {
                    EmptyStubSpan span = new EmptyStubSpan();
                    replaceIn.setSpan(span, inLast, inLast + inCount + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    replaceOut.setSpan(span, inLast, inLast + inCount + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                if (outCount != 0) {
                    replaceStable.setSpan(new EmptyStubSpan(), outLast, outLast + outCount, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                }

                inLayout = new StaticLayout(replaceIn, textPaint, getMeasuredWidth(), Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
                outLayout = new StaticLayout(replaceOut, textPaint, getMeasuredWidth(), Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);

                replaceTransition = 1f;
            } else {
                if (replaceStable == null) {
                    replaceStable = new SpannableStringBuilder(newString);
                }
                if (replaceStable.length() == 0 || replaceStable.length() != newString.length()) {
                    replaceStable.clear();
                    replaceStable.append(newString);
                } else {
                    replaceStable.replace(replaceStable.length() - 1, replaceStable.length(), newString, newString.length() - 1 - (newString.length() - replaceStable.length()), newString.length());
                }
            }

            long drawRealtimeMs = SystemClock.elapsedRealtime();
            long drawDeltaMs = lastDrawRealtimeMs == 0L
                    ? 16L
                    : Math.min(50L, drawRealtimeMs - lastDrawRealtimeMs);
            lastDrawRealtimeMs = drawRealtimeMs;
            if (replaceTransition != 0) {
                replaceTransition -= drawDeltaMs / 116f;
                if (replaceTransition < 0f) {
                    replaceTransition = 0f;
                }
            }

            float y = getMeasuredHeight() / 2;
            float x = 0;

            if (replaceTransition == 0) {
                replaceStable.clearSpans();
                StaticLayout staticLayout = new StaticLayout(replaceStable, textPaint, getMeasuredWidth(), Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
                canvas.save();
                canvas.translate(x, y - staticLayout.getHeight() / 2f);
                staticLayout.draw(canvas);
                canvas.restore();
                left = x + staticLayout.getLineWidth(0);
            } else {
                if (inLayout != null) {
                    canvas.save();
                    textPaint.setAlpha((int) (255 * (1f - replaceTransition)));
                    canvas.translate(x, y - inLayout.getHeight() / 2f - (replaceDistance * replaceTransition));
                    inLayout.draw(canvas);
                    canvas.restore();
                }

                if (outLayout != null) {
                    canvas.save();
                    textPaint.setAlpha((int) (255 * replaceTransition));
                    canvas.translate(x, y - outLayout.getHeight() / 2f + (replaceDistance * (1f - replaceTransition)));
                    outLayout.draw(canvas);
                    canvas.restore();
                }

                canvas.save();
                textPaint.setAlpha(255);
                StaticLayout staticLayout = new StaticLayout(replaceStable, textPaint, getMeasuredWidth(), Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
                canvas.translate(x, y - staticLayout.getHeight() / 2f);
                staticLayout.draw(canvas);
                canvas.restore();
                left = x + staticLayout.getLineWidth(0);
            }

            oldString = newString;

            if ((isRunning || replaceTransition != 0) && !externalFrameClock) {
                invalidate();
            }
        }

        public void updateColors() {
            if (textPaint != null) {
                textPaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            }
        }

        public float getLeftProperty() {
            return left;
        }

        public void reset() {
            isRunning = false;
            stopTime = startTime = 0;
            externalElapsedMs = 0;
            lastDrawRealtimeMs = 0;
            stoppedInternal = false;
        }
    }

    protected boolean pannelAnimationEnabled() {
        return true;
    }

    @Nullable
    public RecordCircle getRecordCircle() {
        return recordCircle;
    }

    int botCommandLastPosition = -1;
    int botCommandLastTop;

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int wasHeight = textFieldContainer.getMeasuredHeight();
        if (botCommandsMenuButton != null && botCommandsMenuButton.getTag() != null) {
            botCommandsMenuButton.measure(widthMeasureSpec, heightMeasureSpec);
            ((MarginLayoutParams) emojiButton.getLayoutParams()).leftMargin = dp(10) + (botCommandsMenuButton == null ? 0 : botCommandsMenuButton.getMeasuredWidth());
            if (deleteRichDraftButton != null) {
                ((MarginLayoutParams) deleteRichDraftButton.getLayoutParams()).leftMargin = dp(10) + (botCommandsMenuButton == null ? 0 : botCommandsMenuButton.getMeasuredWidth());
            }
            if (messageEditText != null) {
                ((MarginLayoutParams) messageEditText.getLayoutParams()).leftMargin = dp(57) + (botCommandsMenuButton == null ? 0 : botCommandsMenuButton.getMeasuredWidth());
            }
            if (richDraftPreview != null) {
                ((MarginLayoutParams) richDraftPreview.getLayoutParams()).leftMargin = dp(57) + (botCommandsMenuButton == null ? 0 : botCommandsMenuButton.getMeasuredWidth());
            }
        } else if (senderSelectView != null && senderSelectView.getVisibility() == View.VISIBLE) {
            int width = senderSelectView.getLayoutParams().width, height = senderSelectView.getLayoutParams().height;
            senderSelectView.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
            ((MarginLayoutParams) emojiButton.getLayoutParams()).leftMargin = dp(7) + width;
            if (deleteRichDraftButton != null) {
                ((MarginLayoutParams) deleteRichDraftButton.getLayoutParams()).leftMargin = dp(7) + width;
            }
            if (messageEditText != null) {
                ((MarginLayoutParams) messageEditText.getLayoutParams()).leftMargin = dp(54) + width;
            }
            if (richDraftPreview != null) {
                ((MarginLayoutParams) richDraftPreview.getLayoutParams()).leftMargin = dp(54) + width;
            }
        } else {
            ((MarginLayoutParams) emojiButton.getLayoutParams()).leftMargin = dp(3);
            if (deleteRichDraftButton != null) {
                ((MarginLayoutParams) deleteRichDraftButton.getLayoutParams()).leftMargin = dp(3);
            }
            if (messageEditText != null) {
                ((MarginLayoutParams) messageEditText.getLayoutParams()).leftMargin = dp(50);
            }
            if (richDraftPreview != null) {
                ((MarginLayoutParams) richDraftPreview.getLayoutParams()).leftMargin = dp(50);
            }
        }
        updateBotCommandsMenuContainerTopPadding();
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);

        if (botWebViewButton != null) {
            if (botCommandsMenuButton != null) {
                botWebViewButton.setMeasuredButtonWidth(botCommandsMenuButton.getMeasuredWidth());
            }
            botWebViewButton.getLayoutParams().height = getMeasuredHeight() - dp(2);
            measureChild(botWebViewButton, widthMeasureSpec, heightMeasureSpec);
        }
//        if (botWebViewMenuContainer != null) {
//            MarginLayoutParams params = (MarginLayoutParams) botWebViewMenuContainer.getLayoutParams();
//            params.bottomMargin = messageEditText == null ? 0 : messageEditText.getMeasuredHeight();
//            measureChild(botWebViewMenuContainer, widthMeasureSpec, heightMeasureSpec);
//        }

        checkUi_IslandTotalHeight();
        checkUi_TopViewVisibility();

        if (wasHeight > 0 && textFieldContainer.getMeasuredHeight() != wasHeight) {
            for (int i = 0; i < 2; ++i) {
                final View view = i == 0 ? aiButton : richButton;
                view.setTranslationY(view.getTranslationY() + textFieldContainer.getMeasuredHeight() - wasHeight);
                view.animate()
                    .translationY(0)
                    .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).setDuration(420)
                    .start();
            }
            if (aiHint != null) {
                aiHint.setTranslationY(aiHint.getTranslationY() + textFieldContainer.getMeasuredHeight() - wasHeight);
                aiHint.animate()
                    .translationY(0)
                    .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).setDuration(420)
                    .start();
            }
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (botCommandLastPosition != -1 && botCommandsMenuContainer != null) {
            LinearLayoutManager layoutManager = (LinearLayoutManager) botCommandsMenuContainer.listView.getLayoutManager();
            if (layoutManager != null) {
                layoutManager.scrollToPositionWithOffset(botCommandLastPosition, botCommandLastTop);
            }
            botCommandLastPosition = -1;
        }
    }

    private void beginDelayedTransition() {
        animationParamsX.put(emojiButton, emojiButton.getX());
        if (messageEditText != null) {
            animationParamsX.put(messageEditText, messageEditText.getX());
        }
    }

    private LongSparseArray<TL_bots.BotInfo> lastBotInfo;

    public void setBotInfo(LongSparseArray<TL_bots.BotInfo> botInfo) {
        setBotInfo(botInfo, true);
    }

    public void setBotInfo(LongSparseArray<TL_bots.BotInfo> botInfo, boolean animate) {
        lastBotInfo = botInfo;

        if (botInfo.size() == 1 && botInfo.valueAt(0).user_id == dialog_id) {
            TL_bots.BotInfo info = botInfo.valueAt(0);
            TL_bots.BotMenuButton menuButton = info.menu_button;
            if (menuButton instanceof TL_bots.TL_botMenuButton) {
                TL_bots.TL_botMenuButton webViewButton = (TL_bots.TL_botMenuButton) menuButton;
                botMenuWebViewTitle = webViewButton.text;
                botMenuWebViewUrl = webViewButton.url;
                botMenuButtonType = BotMenuButtonType.WEB_VIEW;
            } else if (!info.commands.isEmpty()) {
                botMenuButtonType = BotMenuButtonType.COMMANDS;
            } else {
                botMenuButtonType = BotMenuButtonType.NO_BUTTON;
            }
        } else {
            botMenuButtonType = BotMenuButtonType.NO_BUTTON;
        }

        if (botCommandsAdapter != null) {
            botCommandsAdapter.setBotInfo(botInfo);
        }

        updateBotButton(animate);
        checkIsEphemeralMessage(animate);
    }

    public boolean botCommandsMenuIsShowing() {
        return botCommandsMenuButton != null && botCommandsMenuButton.isOpened();
    }

    public void hideBotCommands() {
        if (botCommandsMenuButton != null) {
            botCommandsMenuButton.setOpened(false);
        }

        if (hasBotWebView()) {
//            if (botWebViewMenuContainer != null) {
//                botWebViewMenuContainer.dismiss();
//            }
        } else {
            if (botCommandsMenuContainer != null) {
                botCommandsMenuContainer.dismiss();
            }
        }
    }

    public void setTextTransitionIsRunning(boolean b) {
        textTransitionIsRunning = b;
        sendButtonContainer.invalidate();
    }

    public float getTopViewHeight() {
        if (topView != null && topView.getVisibility() == View.VISIBLE) {
            return topView.getLayoutParams().height;
        }
        return 0;
    }

    public void runEmojiPanelAnimation() {
        AndroidUtilities.cancelRunOnUIThread(runEmojiPanelAnimation);
        runEmojiPanelAnimation.run();
    }

    public Drawable getStickersArrowDrawable() {
        return stickersArrow;
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (emojiView == null || emojiView.getVisibility() != View.VISIBLE || emojiView.getStickersExpandOffset() == 0) {
            super.dispatchDraw(canvas);
            if (newVoiceActive && audioTimelineView != null && audioTimelineView.getTrimProgress() > 0) {
                getLocationInWindow(nvLocHost);
                drawNewVoiceTrimBubble(this, canvas, nvLocHost[0], nvLocHost[1], nvLocHost[1], 100000);
            }
        } else {
            canvas.save();
            canvas.clipRect(0, dp(2), getMeasuredWidth(), getMeasuredHeight());
            canvas.translate(0, -emojiView.getStickersExpandOffset());
            super.dispatchDraw(canvas);
            canvas.restore();
        }
    }

    private int getThemedColor(int key) {
        if (resourcesProvider != null) {
            return resourcesProvider.getColor(key);
        }
        return Theme.getColor(key);
    }

    private Paint getThemedPaint(String paintKey) {
        Paint paint = resourcesProvider != null ? resourcesProvider.getPaint(paintKey) : null;
        return paint != null ? paint : Theme.getThemePaint(paintKey);
    }

    public void setHorizontalPadding(float leftPadding, float rightPadding, float progress, boolean allowShare) {
        leftPadding *= (1f - progress);
        rightPadding *= (1f - progress);
        float s = 0.5f + 0.5f * progress;
        emojiButtonPaddingScale = s;
        emojiButtonPaddingAlpha = progress;
        updateEmojiButtonParams();
        emojiButton.setTranslationX(-leftPadding);
        messageTextPaddingTranslationX = -leftPadding - (messageEditText == null ? 0 : dp(40) + (senderSelectView != null && senderSelectView.getVisibility() == View.VISIBLE ? dp(18) : 0)) * (1f - progress);
        if (recordDeleteImageView != null) {
            recordDeleteImageView.setTranslationX(-leftPadding);
        }
        if (recordCircle != null) {
            recordCircle.setTranslationX(rightPadding);
        }
        if (controlsView != null) {
            controlsView.setTranslationX(rightPadding);
        }
        if (recordTimeContainer != null) {
            recordTimeContainer.setTranslationX(-leftPadding);
        }
//        if (recordedAudioPlayButton != null) {
//            recordedAudioPlayButton.setTranslationX(-leftPadding);
//        }
//        if (recordedAudioTimeTextView != null) {
//            recordedAudioTimeTextView.setTranslationX(leftPadding);
//        }
        sendButtonContainer.setTranslationX(rightPadding);
        sendButtonContainerBaseAlpha = progress; // [DICTATION]
        sendButtonContainer.setAlpha(progress * (1f - dictationButtonsHidden));
        if (suggestButton != null) {
            suggestButton.setAlpha(suggestButton.getScaleX() > 0.7f ? progress : 0);
        }
        sendButtonEnabled = allowShare ? progress == 1f : true;
        attachLayoutPaddingTranslationX = rightPadding;
        attachLayoutPaddingAlpha = progress;
        updateAttachLayoutParams();
        updateMessageTextParams();
        float newPadding = leftPadding * (1f - progress);

        if (horizontalPadding != newPadding) {
            horizontalPadding = newPadding;
//            if (seekBarWaveform != null && recordedAudioSeekBar != null) {
//                recordedAudioSeekBar.setTranslationX(horizontalPadding);
//                recordedAudioSeekBar.invalidate();
//                seekBarWaveform.setSize((int) (recordedAudioSeekBar.getMeasuredWidth() - horizontalPadding * 2), recordedAudioSeekBar.getMeasuredHeight());
//            }
//            if (recordedAudioBackground != null) {
//                recordedAudioBackground.invalidate();
//            }
            if (audioTimelineView != null) {
                audioTimelineView.setTranslationX(horizontalPadding);
                audioTimelineView.invalidate();
            }
        }
        if (messageEditText != null) {
            float scale = lerp(0.88f, 1f, progress);
            messageEditText.setPivotX(0);
            messageEditText.setPivotY(messageEditText.getMeasuredHeight() / 2f);
            messageEditText.setScaleX(scale);
            messageEditText.setScaleY(scale);
            messageEditText.setHintRightOffset(lerp(dp(60), 0, progress));
        }
    }

    private void updateMessageTextParams() {
        if (messageEditText != null) {
            messageEditText.setTranslationX(messageTextPaddingTranslationX + messageTextTranslationX);
        }
    }

    private void updateAttachLayoutParams() {
        updateAttachButtonTranslationX();
        if (attachLayout != null) {
            attachLayout.setTranslationX(attachLayoutPaddingTranslationX + attachLayoutTranslationX);
            attachLayout.setAlpha(attachLayoutAlpha * attachLayoutPaddingAlpha);
            attachLayout.setVisibility(attachLayout.getAlpha() > 0 ? View.VISIBLE : View.GONE);
            if (attachButton != null && isStories) {
                attachButton.setAlpha(attachButtonAlpha * attachLayoutPaddingAlpha);
            }
        }
        if (scheduledButton != null) {
            scheduledButton.setTranslationX(scheduledButton.getTranslationX());
        }
    }

    private boolean isSendButtonEnabled() {
        return sendButtonEnabled && streamingState != BotForumHelper.SteamingSendButtonState.BLOCKING;
    }

    private void updateAttachButtonTranslationX() {
        if (attachButton == null) return;
        attachButton.setTranslationX(attachLayoutPaddingTranslationX + attachLayoutTranslationX + (sendButton != null ? (
            -Math.max(0, sendButton.width() - dp(DEFAULT_HEIGHT + 12)) * sendButton.getAlpha()
        ) : 0));
    }

    private void updateEmojiButtonParams() {
        final float emojiHidden = dictationButtonsHidden * (1f - dictationEmojiShown); // [DICTATION]
        final float dictScale = emojiHidden > 0f ? lerp(1f, .6f, emojiHidden) : 1f; // ✕ ↔ smiley cross-morph: from 60 %
        emojiButton.setScaleX(emojiButtonPaddingScale * emojiButtonScale * dictScale);
        emojiButton.setScaleY(emojiButtonPaddingScale * emojiButtonScale * dictScale);
        emojiButton.setAlpha(emojiButtonPaddingAlpha * emojiButtonAlpha * (1f - emojiHidden));
    }

    public void setOverrideHint(CharSequence overrideHint) {
        setOverrideHint(overrideHint, false);
    }

    public void setOverrideHint(CharSequence overrideHint, boolean animated) {
        this.overrideHint = overrideHint;
        this.overrideHint2 = null;
        updateFieldHint(animated);
    }

    public void setOverrideHint(CharSequence overrideHint, CharSequence overrideHint2, boolean animated) {
        this.overrideHint = overrideHint;
        this.overrideHint2 = overrideHint2;
        updateFieldHint(animated);
    }

    public void setOverrideKeyboardAnimation(boolean overrideKeyboardAnimation) {
        this.overrideKeyboardAnimation = overrideKeyboardAnimation;
    }

    public void onOverrideAnimationEnd() {
        if (animationEndRunnable != null) {
            animationEndRunnable.run();
            animationEndRunnable = null;
        }
    }

    public int getStickersExpandedHeight() {
        return stickersExpandedHeight;
    }

    public void reset() {
        setStickersExpanded(false, true, false);
        showPopup(0, POPUP_CONTENT_EMOJI_KEYBOARD, false);
        if (getEditField() != null) {
            if (!TextUtils.isEmpty(getEditField().getText())) {
                getEditField().setText("");
            }
        }
        recordingAudioVideo = false;
        if (audioVideoSendButton != null) {
            audioVideoSendButton.setVisibility(View.VISIBLE);
        }
        recordIsCanceled = true;
        isRecordingStateChanged();
        cancelRecordInterfaceInternal();
        hideRecordedAudioPanelInternal();
        if (controlsView != null) {
            controlsView.setVisibility(GONE);
        }
        if (recordCircle != null) {
            recordCircle.setSendButtonInvisible();
        }
    }

    public enum BotMenuButtonType {
        NO_BUTTON,
        COMMANDS,
        WEB_VIEW
    }

    public void freezeEmojiView(boolean freeze) {
        emojiViewFrozen = freeze;
        if (emojiView != null) {
            emojiView.freeze(freeze);
        }
    }

    @SuppressLint("ViewConstructor")
    public static class SendButton extends View implements ItemOptions.ScrimView {
        private boolean iconDimmed;
        private final AnimatedFloat iconDimT = new AnimatedFloat(this, 0, 260, CubicBezierInterpolator.EASE_OUT_QUINT);

        public void setIconDimmed(boolean dimmed) {
            if (iconDimmed != dimmed) {
                iconDimmed = dimmed;
                invalidate();
            }
        }

        public static final float INFINITE_LOADING = -3f;

        public final Theme.ResourcesProvider resourcesProvider;

        public int resId;

        private Drawable drawable;
        private Drawable inactiveDrawable;
        private Drawable drawableInverse;
        private final AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable emojiDrawable;
        private float ephemeralFactor;
        private float sameWidthFactor;

        private long starsPrice;
        private int messagesCount;
        private boolean hidePrice;
        private final AnimatedTextView.AnimatedTextDrawable priceText;
        private final AnimatedFloat animatedPriceVisible = new AnimatedFloat(this, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);

        public boolean center;

        private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public SendButton(Context context, int resId, Theme.ResourcesProvider resourcesProvider) {
            this(context, resId, resourcesProvider, false);
        }

        public void setEphemeralFactor(float factor) {
            if (ephemeralFactor != factor) {
                ephemeralFactor = factor;
                invalidate();
            }
        }

        public void setSameWidthFactor(float factor) {
            if (sameWidthFactor != factor) {
                sameWidthFactor = factor;
                invalidate();
            }
        }

        private boolean isNewDesignSendButton;

        public SendButton(Context context, int resId, Theme.ResourcesProvider resourcesProvider, boolean isNewDesignSendButton) {
            super(context);

            this.resId = resId;
            this.resourcesProvider = resourcesProvider;
            this.isNewDesignSendButton = isNewDesignSendButton;

            priceText = new AnimatedTextView.AnimatedTextDrawable();
            priceText.setTextSize(dp(15));
            priceText.setTypeface(AndroidUtilities.bold());
            priceText.setTextColor(0xFFFFFFFF);
            priceText.setGravity(Gravity.LEFT);
            priceText.setCallback(this);
            priceText.setOverrideFullWidth(AndroidUtilities.displaySize.x);

            drawable = context.getResources().getDrawable(resId).mutate();
            inactiveDrawable = context.getResources().getDrawable(resId).mutate();
            drawableInverse = context.getResources().getDrawable(resId).mutate();
            emojiDrawable = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(this, dp(14));

            loadingPaint.setStyle(Paint.Style.STROKE);
            loadingPaint.setStrokeWidth(dp(2));
            loadingPaint.setStrokeJoin(Paint.Join.ROUND);
            loadingPaint.setStrokeCap(Paint.Cap.ROUND);

            count.setCallback(this);
            count.setTextColor(0xFFFFFFFF);
            count.setTextSize(dp(12));
            count.setTypeface(AndroidUtilities.bold());
            count.setGravity(Gravity.CENTER);
        }

        private boolean locked;
        private Drawable lockIcon;
        private int lockIconColor;
        public void setLocked(boolean locked) {
            if (this.locked == locked) return;
            this.locked = locked;
            invalidate();
        }

        public void setResourceId(int resId) {
            if (this.resId != resId) {
                this.resId = resId;
                drawable = getContext().getResources().getDrawable(resId).mutate();
                inactiveDrawable = getContext().getResources().getDrawable(resId).mutate();
                drawableInverse = getContext().getResources().getDrawable(resId).mutate();
                invalidate();
            }
        }

        private int circleWidth = -1, circleHeight = -1;
        public void setCircleSize(int size) {
            this.circleWidth = size;
            this.circleHeight = size;
        }

        public void setCircleSize(int width, int height) {
            this.circleWidth = width;
            this.circleHeight = height;
        }

        public int getCircleWidth() {
            if (circleWidth >= 0)
                return circleWidth;
            return getMeasuredHeight() - dp(8);
        }

        public int getCircleHeight() {
            if (circleHeight >= 0)
                return circleHeight;
            return getMeasuredHeight() - dp(8);
        }

        @Override
        public void getBounds(RectF bounds) {
            final float w = getCircleWidth();
            final float h = getCircleHeight();
            final float right = getMeasuredWidth() - dp(4) - circlePadX;
            final float bottom = getMeasuredHeight() - dp(4) - circlePadY;
            bounds.set(right - w, bottom - h, right, bottom);
        }

        private int scrimViewBackgroundColor;
        private final Paint scrimViewBackgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public void setScrimViewBackgroundColor(int color) {
            scrimViewBackgroundColor = color;
            scrimViewBackgroundPaint.setColor(color);
        }

        @Override
        public void drawScrim(Canvas canvas, float progress) {
            if (scrimViewBackgroundColor != 0) {
                scrimViewBackgroundPaint.setColor(scrimViewBackgroundColor);
                scrimViewBackgroundPaint.setAlpha((int) (Color.alpha(scrimViewBackgroundColor) * progress));

                final float openProgress = open.get();
                final float priceProgress = animatedPriceVisible.get();

                final float right, cy, h;
                if (newCounterPos) {
                    right = lerp(getMeasuredWidth() - getMeasuredHeight() / 2.0f, getMeasuredWidth() - dp(4), openProgress) - circlePadX;
                    h = getCircleHeight() * openProgress;
                    cy = getMeasuredHeight() - circlePadY - dp(4) - h / 2f;
                } else {
                    right = lerp(
                            lerp(getMeasuredWidth() - getMeasuredHeight() / 2.0f, getMeasuredWidth() - dp(4), openProgress) - circlePadX,
                            getMeasuredWidth() - dp(9),
                            priceProgress);
                    cy = lerp(
                            getMeasuredHeight() - circlePadY - dp(4) - getCircleHeight() / 2f,
                            getMeasuredHeight() - dp(24),
                            priceProgress);
                    h = lerp(getCircleHeight(), dp(32), priceProgress) * openProgress;
                }
                final float w = lerp(getCircleWidth(), dp(isNewDesignSendButton ? (10 + 10) : (11 + 11)) + priceText.getCurrentWidth(), priceProgress) * openProgress;

                if (openProgress > 0 && w > 0 && h > 0) {
                    AndroidUtilities.rectTmp.set(right - w, cy - h / 2f, right, cy + h / 2f);
                    AndroidUtilities.rectTmp.inset(-dp(4), -dp(4));
                    final float r = Math.min(w, h) / 2f + dp(4);
                    canvas.drawRoundRect(AndroidUtilities.rectTmp, r, r, scrimViewBackgroundPaint);
                }

                final float countScale = count.isNotEmpty() * (1.0f - priceProgress);
                if (countScale > 0) {
                    final float sz = Math.max(dp(9) + count.getCurrentWidth(), dp(18));
                    final float _cx, _cy;
                    if (newCounterPos) {
                        _cx = right - dp(50f);
                        _cy = cy - getCircleHeight() / 2f + sz / 2f;
                    } else {
                        _cx = getMeasuredWidth() - circlePadX - sz / 2f;
                        _cy = getMeasuredHeight() - circlePadY - sz / 2f;
                    }
                    canvas.drawCircle(_cx, _cy, (sz / 2f + dp(2)) * countScale * countBounceScale, scrimViewBackgroundPaint);
                }
            }
            draw(canvas);
        }

        private float circlePadX, circlePadY;
        public void setCirclePadding(float x, float y) {
            circlePadX = x;
            circlePadY = y;
        }

        private final ColoredImageSpan[] spans = new ColoredImageSpan[1];
        public void setStarsPrice(long price, int count) {
            setStarsPrice(price, count, true);
        }
        public void setStarsPrice(long price, int count, boolean animated) {
            if (starsPrice == price && messagesCount == count) return;
            starsPrice = price;
            messagesCount = count;
            if (price > 0) {
                priceText.setText(StarsIntroActivity.replaceStars("⭐️" + LocaleController.formatNumber(price * Math.max(1, messagesCount), ','), spans), animated);
            } else {
                priceText.setText("", animated);
            }
            if (!animated) {
                animatedPriceVisible.force(starsPrice > 0);
            } else {
                invalidate();
            }
        }

        @Override
        protected boolean verifyDrawable(@NonNull Drawable who) {
            return who == count || who == emojiDrawable || who == priceText || super.verifyDrawable(who);
        }

        public void setEffect(long effectId) {
            TLRPC.TL_availableEffect effect = MessagesController.getInstance(UserConfig.selectedAccount).getEffect(effectId);
            setEmoji(effect != null ? Emoji.getEmojiDrawable(effect.emoticon) : null);
        }

        public void setEmoji(Drawable drawable) {
            emojiDrawable.set(drawable, true);
        }

        public boolean isOpen() {
            return starsPrice > 0;
        }

        public boolean isInScheduleMode() {
            return false;
        }

        public boolean isInactive() {
            return false;
        }

        public boolean shouldDrawBackground() {
            return false;
        }

        public int getFillColor() {
            return Theme.getColor(Theme.key_chat_messagePanelSend, resourcesProvider);
        }

        public final AnimatedFloat open = new AnimatedFloat(this, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
        public final ButtonBounce bounce = new ButtonBounce(this);

        private boolean infiniteLoading;
        private final FastOutSlowInInterpolator loadingInterpolator = new FastOutSlowInInterpolator();

        private boolean loadingShown;
        private float loadingProgress;
        private final AnimatedFloat loadingAnimatedShown = new AnimatedFloat(this, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final AnimatedFloat loadingAnimatedProgress = new AnimatedFloat(this, 0, 500, CubicBezierInterpolator.EASE_OUT_QUINT);

        private final Path path = new Path();
        private final Paint loadingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final AnimatedTextView.AnimatedTextDrawable count = new AnimatedTextView.AnimatedTextDrawable(true, true, true);
        private float countBounceScale = 1f;

        /** [AI-ALWAYS] sparkles / rewriting wave on the resting circle (null = off) */
        public AiAlways.SendFx aiFx;
        ChatActivityEnterView aiOwner; // [VOICE-SEND-SPARKLE] asked whether this send is a plain voice / video note
        public float restCx, restCy, restR; // [DICTATION]
        public int restIconL, restIconT;
        public boolean restValid;

        private final AnimatedFloat appear = new AnimatedFloat(this, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
        public void appear() {
            appear.force(0);
            invalidate();
        }

        @Override
        public void setPressed(boolean pressed) {
            super.setPressed(pressed);
            bounce.setPressed(pressed);
        }

        private Drawable ephemeralOutlineDrawable;

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final int saved = canvas.save();

            if (!isNewDesignSendButton) {
                canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), 0xFF, Canvas.ALL_SAVE_FLAG);
            }
            updateColors();
            checkBackgroundRect();
            final boolean aiFxOn = aiFx != null && isNewDesignSendButton && starsPrice <= 0 && Math.abs(backgroundRect.width() - backgroundRect.height()) < 1 // [AI-ALWAYS]
                && (aiOwner == null || !aiOwner.isPlainMediaSend()); // [VOICE-SEND-SPARKLE] no AI sparkles on a plain voice / video note
            if (!aiFxOn && aiFx != null && aiOwner != null && aiOwner.aiPlainMediaUptime != 0) { // [VOICE-SEND-SPARKLE] back after the grace
                final long left = AI_PLAIN_MEDIA_GRACE - (SystemClock.uptimeMillis() - aiOwner.aiPlainMediaUptime);
                if (left > 0) postInvalidateDelayed(left + 16);
            }
            if (aiFxOn) aiFx.drawGlow(canvas, backgroundRect, backgroundPaint.getColor());
            if (isNewDesignSendButton) {
                canvas.drawRoundRect(backgroundRect, dp(RADIUS), dp(RADIUS), backgroundPaint);
            }
            if (aiFxOn) aiFx.drawUnder(canvas, backgroundRect, backgroundPaint.getColor());

            final boolean inactive = isInactive();
            final Drawable drawable = inactive ? this.inactiveDrawable : this.drawable;

            int x, y;
            if (isNewDesignSendButton) {
                x = Math.round(backgroundRect.right - backgroundRect.height() / 2f - drawable.getIntrinsicWidth() / 2f);
                y = Math.round(backgroundRect.top + backgroundRect.height() / 2f - drawable.getIntrinsicHeight() / 2f);
            } else {
                x = getMeasuredWidth() - getMeasuredHeight() / 2 - drawable.getIntrinsicWidth() / 2;
                y = (getMeasuredHeight() - drawable.getIntrinsicHeight()) / 2;
                if (center) {

                } else if (isInScheduleMode()) {
                    y -= dp(1);
                } else {
                    x += dp(2);
                }
            }

            final float loadingShown = this.loadingAnimatedShown.set(this.loadingShown);

            final float openProgress = open.set(isOpen());
            final float priceProgress = animatedPriceVisible.set(starsPrice > 0 && !hidePrice) * (1f - ephemeralFactor);
            final float appear = this.appear.set(1);
            if (openProgress < 1) {
                canvas.save();
                canvas.translate(-dp(24) * (1f - appear), dp(24) * (1f - appear));
                final float s = lerp(0.35f, 1.0f, appear);
                canvas.scale(s, s, x + drawable.getIntrinsicWidth() / 2f, y + drawable.getIntrinsicHeight() / 2f);
                canvas.rotate(60 * (1f - appear), x + drawable.getIntrinsicWidth() / 2f, y + drawable.getIntrinsicHeight() / 2f);
                if (aiFxOn) { // [AI-ALWAYS] the plane bobs / sways while the rewrite wave runs (0 at rest)
                    canvas.translate(0, aiFx.planeDy());
                    canvas.rotate(aiFx.planeRot(), x + drawable.getIntrinsicWidth() / 2f, y + drawable.getIntrinsicHeight() / 2f);
                }
                drawable.setBounds(x, y, x + drawable.getIntrinsicWidth(), y + drawable.getIntrinsicHeight());
                drawable.setAlpha((int) (0xFF * (1.0f - priceProgress) * lerp(1f, 0.6f, iconDimT.set(iconDimmed))));
                drawable.draw(canvas);
                canvas.restore();
            }
            if (aiFxOn && openProgress < 1) aiFx.drawOver(canvas, backgroundRect, drawableColor, backgroundPaint.getColor()); // [AI-ALWAYS]
            final float right, cy, h;
            if (newCounterPos) {
                right = lerp(getMeasuredWidth() - getMeasuredHeight() / 2.0f, getMeasuredWidth() - dp(4), openProgress) - circlePadX;
                h = getCircleHeight() * openProgress;
                cy = getMeasuredHeight() - circlePadY - dp(4) - h / 2f;
            } else {
                right = lerp(
                    lerp(getMeasuredWidth() - getMeasuredHeight() / 2.0f, getMeasuredWidth() - dp(4), openProgress) - circlePadX,
                    getMeasuredWidth() - dp(9),
                    priceProgress);
                cy = lerp(
                    getMeasuredHeight() - circlePadY - dp(4) - getCircleHeight() / 2f,
                    getMeasuredHeight() - dp(24),
                    priceProgress);
                h = lerp(getCircleHeight(), dp(32), priceProgress) * openProgress;
            }

            final float wn = lerp(getCircleWidth(), dp(isNewDesignSendButton ? (10 + 10) : (11 + 11)) + priceText.getCurrentWidth(), priceProgress);
            final float w = lerp(wn, h, sameWidthFactor) * openProgress;
            final float wOffset = wn - w;

            setPivotX(right - w / 2.0f);
            setPivotY(cy);

            final float eS = lerp(1, 0.79f, ephemeralFactor);
            if (openProgress > 0) {
                canvas.save();
                path.rewind();
                final float r = Math.min(w, h) / 2.0f;
                AndroidUtilities.rectTmp.set(right - w, cy - h / 2.0f, right, cy + h / 2.0f);
                path.addRoundRect(AndroidUtilities.rectTmp, r, r, Path.Direction.CW);

                final float bCX = AndroidUtilities.rectTmp.centerX();
                final float bCY = AndroidUtilities.rectTmp.centerY();

                if (ephemeralFactor > 0) {
                    if (ephemeralOutlineDrawable == null) {
                        ephemeralOutlineDrawable = getContext().getResources().getDrawable(R.drawable.send_outline);
                    }
                    ephemeralOutlineDrawable.setColorFilter(backgroundPaint.getColor(), PorterDuff.Mode.MULTIPLY);
                    DrawableUtils.setBounds(ephemeralOutlineDrawable, bCX, bCY, Gravity.CENTER);
                    DrawableUtils.drawWithScale(canvas, ephemeralOutlineDrawable, ephemeralFactor);
                }

                canvas.scale(eS, eS, bCX, bCY);

                if (blurredBackgroundDrawable != null) {
                    AndroidUtilities.rectTmp.round(AndroidUtilities.rectTmp2);
                    AndroidUtilities.rectTmp2.inset(-dp(7), -dp(7));
                    blurredBackgroundDrawable.setBounds(AndroidUtilities.rectTmp2);
                    blurredBackgroundDrawable.draw(canvas);
                }

                if (!isNewDesignSendButton) {
                    canvas.drawPath(path, backgroundPaint);
                }
                canvas.clipPath(path);
                if (loadingShown > 0) {
                    loadingPaint.setColor(0xFFFFFFFF);
                    loadingPaint.setAlpha((int) (0xFF * loadingShown));
                    final float R = dp(8.66f);
                    AndroidUtilities.rectTmp.set(right - w / 2.0f - R, cy - R, right - w / 2.0f + R, cy + R);
                    if (infiniteLoading) {
                        final long t = System.currentTimeMillis() % 5400L;
                        float segment0 = Math.max(0, 1520 * t / 5400f - 20);
                        float segment1 = 1520 * t / 5400f;
                        for (int i = 0; i < 4; ++i) {
                            segment1 += loadingInterpolator.getInterpolation((t - i * 1350) / 667f) * 250;
                            segment0 += loadingInterpolator.getInterpolation((t - (667 + i * 1350)) / 667f) * 250;
                        }
                        canvas.drawArc(AndroidUtilities.rectTmp, segment0, segment1 - segment0, false, loadingPaint);
                    } else {
                        float startAngle = -90f;
                        startAngle += (System.currentTimeMillis() % 3000L / 1000f * 120f) % 360f;
                        canvas.drawArc(AndroidUtilities.rectTmp, startAngle, 360 * loadingAnimatedProgress.set(this.loadingProgress), false, loadingPaint);
                    }
                    canvas.save();
                    final float s = AndroidUtilities.lerp(1f, .6f, loadingShown);
                    canvas.scale(s, s, right - w / 2.0f, cy);
                    invalidate();
                }
                if (priceProgress > 0) {
                    if (newCounterPos) {
                        priceText.setBounds(right - priceText.getAnimateToWidth() - dp(11), cy - h / 2, right - dp(11), cy + h / 2);
                    } else if (isNewDesignSendButton) {
                        priceText.setBounds(backgroundRect.left + dp(10), backgroundRect.top, backgroundRect.right, backgroundRect.bottom);
                    } else {
                        priceText.setBounds(getMeasuredWidth() - priceText.getAnimateToWidth() - dp(9 + 11), getMeasuredHeight() - dp(48), getMeasuredWidth() - dp(9 + 11), getMeasuredHeight());
                    }
                    priceText.setAlpha((int) (0xFF * priceProgress * (1.0f - loadingShown)));
                    priceText.draw(canvas);
                }
                drawableInverse.setAlpha((int) (0xFF * (1f - loadingShown) * (1f - priceProgress)));
                if (circleWidth > 0) {
                    drawableInverse.setBounds((int) (right - w / 2.0f - drawableInverse.getIntrinsicWidth() / 2.0f), (int) (cy - drawableInverse.getIntrinsicHeight() / 2.0f), (int) (right - w / 2.0f + drawableInverse.getIntrinsicWidth() / 2.0f), (int) (cy + drawableInverse.getIntrinsicHeight() / 2.0f));
                } else {
                    drawableInverse.setBounds(x, y, x + drawable.getIntrinsicWidth(), y + drawable.getIntrinsicHeight());
                }
                // [DICTATION] the resting circle + icon, so morphs ending on this button can land on it to the pixel
                if (openProgress >= 1f && priceProgress <= 0f && loadingShown <= 0f && w > 0) {
                    restCx = right - w / 2.0f;
                    restCy = cy;
                    restR = h / 2f;
                    restIconL = drawableInverse.getBounds().left;
                    restIconT = drawableInverse.getBounds().top;
                    restValid = true;
                }
                drawableInverse.draw(canvas);
                if (loadingShown > 0) {
                    canvas.restore();
                }
                canvas.restore();
            }

            final float countScale = count.isNotEmpty() * (1.0f - priceProgress);
            // when locked, the badge cut-out is drawn in draw() so it can punch through the View background too
            if (!locked) {
                final float sz = Math.max(dp(9) + count.getCurrentWidth(), dp(18));
                final float _cx, _cy, o;
                if (newCounterPos) {
                    _cx = right - dp(50f) + wOffset;
                    _cy = cy - getCircleHeight() / 2f + sz / 2f;
                    o = dp(0.66f);
                } else {
                    _cx = getMeasuredWidth() - circlePadX - sz / 2f;
                    _cy = getMeasuredHeight() - circlePadY - sz / 2f;
                    o = 0;
                }

                count.setBounds((int) (_cx - sz / 2f), (int) (_cy - sz / 2f - o), (int) (_cx + sz / 2f), (int) (_cy + sz / 2f - o));
                if (countScale > 0) {
                    final float eS2 = lerp(1, 0.85f, ephemeralFactor);
                    canvas.save();
                    canvas.scale(eS2, eS2, _cx, _cy);
                    if (!isNewDesignSendButton) {
                        canvas.drawCircle(_cx, _cy, (sz / 2f + dp(2)) * countScale * countBounceScale, Theme.PAINT_CLEAR);
                        canvas.drawCircle(_cx, _cy, sz / 2f * countScale * countBounceScale, backgroundPaint);
                    }
                    count.setAlpha((int) (0xFF * countScale));
                    count.draw(canvas);
                    canvas.restore();
                }
            }

            if (countScale < 1) {
                final int r = dp(8);
                final int _cx = (int) lerp(getMeasuredWidth() - getCircleWidth() / 2.0f - circlePadX + dp(12), right - dp(2), priceProgress);
                final int _cy = (int) lerp(getMeasuredHeight() - getCircleHeight() / 2.0f - circlePadY + dp(10), getMeasuredHeight() - dp(12), priceProgress);

                emojiDrawable.setBounds(_cx - r, _cy - r, _cx + r, _cy + r);
                emojiDrawable.setAlpha((int) (0xFF * (1.0f - countScale)));
                emojiDrawable.draw(canvas);
            }

            if (!isNewDesignSendButton) {
                canvas.restore();
            }

            canvas.restoreToCount(saved);
            super.onDraw(canvas);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (!locked) {
                super.draw(canvas);
                return;
            }
            canvas.saveLayerAlpha(-dp(6), -dp(6), getWidth(), getHeight(), 0xFF, Canvas.ALL_SAVE_FLAG);
            super.draw(canvas);

            final float sz = dp(18);
            final float _cx = backgroundRect.left + sz / 2f - dp(6);
            final float _cy = backgroundRect.top + sz / 2f - dp(6);
            canvas.drawCircle(_cx, _cy, sz / 2f + dp(2), Theme.PAINT_CLEAR);
            canvas.drawCircle(_cx, _cy, sz / 2f, backgroundPaint);
            if (lockIcon == null) {
                lockIcon = getContext().getResources().getDrawable(R.drawable.mini_switch_lock).mutate();
                lockIcon.setColorFilter(new PorterDuffColorFilter(lockIconColor = drawableColor, PorterDuff.Mode.SRC_IN));
            }
            if (lockIconColor != drawableColor) {
                lockIcon.setColorFilter(new PorterDuffColorFilter(lockIconColor = drawableColor, PorterDuff.Mode.SRC_IN));
            }
            lockIcon.setBounds((int) (_cx - dp(8)), (int) (_cy - dp(8)), (int) (_cx + dp(8)), (int) (_cy + dp(8)));
            lockIcon.draw(canvas);

            canvas.restore();
        }

        private BlurredBackgroundDrawable blurredBackgroundDrawable;

        public void setBlurredBackgroundDrawable(BlurredBackgroundDrawable blurredBackgroundDrawable) {
            this.blurredBackgroundDrawable = blurredBackgroundDrawable;
            this.blurredBackgroundDrawable.setRadius(dp(22));
            this.blurredBackgroundDrawable.setPadding(dp(4));
        }

        public boolean newCounterPos;

        public int width() {
            return width(getMeasuredHeight());
        }

        public int width(int h) {
            final float openProgress = isOpen() ? 1.0f : 0.0f;
            final float priceProgress = starsPrice > 0 ? 1.0f : 0.0f;
            return (int) lerp(circlePadX + getCircleWidth() + circlePadX, dp(9 + 9) + dp(isNewDesignSendButton ? (10 + 10) : (11 + 11)) + priceText.getAnimateToWidth(), priceProgress * openProgress);
        }

        public int height() {
            return this.height(getMeasuredHeight());
        }

        public int height(int h) {
            final float priceProgress = starsPrice > 0 ? 1.0f : 0.0f;
            return (int) lerp(circlePadY + getCircleHeight() + circlePadY, dp(32), priceProgress);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (getAlpha() <= 0f) { // for accessibility
                return false;
            }
            if (event.getAction() == MotionEvent.ACTION_DOWN && (event.getX() < getWidth() - width() || event.getY() < getHeight() - height())) {
                return false;
            }
            return super.onTouchEvent(event);
        }

        private int drawableColor, inactiveDrawableColor, drawableInverseColor;

        public void updateColors() {
            int color = isNewDesignSendButton ? Color.WHITE : Theme.getColor(Theme.key_chat_messagePanelSend, resourcesProvider);
            int c = Theme.getColor(Theme.key_glass_defaultIcon, resourcesProvider);
            int inverseColor = Theme.getColor(Theme.key_chat_messagePanelVoicePressed, resourcesProvider);
            if (color != drawableColor || c != inactiveDrawableColor || inverseColor != drawableInverseColor) {
                drawableColor = color;
                inactiveDrawableColor = c;
                drawableInverseColor = inverseColor;
                drawable.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
                inactiveDrawable.setColorFilter(new PorterDuffColorFilter(Color.argb(0xb4, Color.red(c), Color.green(c), Color.blue(c)), PorterDuff.Mode.SRC_IN));
                drawableInverse.setColorFilter(new PorterDuffColorFilter(inverseColor, PorterDuff.Mode.SRC_IN));
            }
            if (isNewDesignSendButton) {
                backgroundPaint.setColor(Theme.getColor(Theme.key_chat_messagePanelSend, resourcesProvider));
            } else if (shouldDrawBackground()) {
                backgroundPaint.setColor(getFillColor());
            } else {
                backgroundPaint.setColor(ColorUtils.setAlphaComponent(Color.WHITE, 75));
            }
        }

        public void setLoading(boolean shown, float progress) {
            if (loadingShown == shown && (!shown || Math.abs(loadingProgress - progress) < 0.01f) && infiniteLoading == Math.abs(progress - INFINITE_LOADING) < 0.01f)
                return;
            infiniteLoading = Math.abs(progress - INFINITE_LOADING) < 0.01f;
            if (!loadingShown && shown) {
                loadingAnimatedProgress.set(0, true);
            }
            loadingAnimatedShown.setDelay(shown && loadingAnimatedShown.get() >= 1f ? 650 : 0);
            loadingShown = shown;
            loadingProgress = !shown ? 1f : progress;
            invalidate();
        }

        public void setCount(int count, boolean animated) {
            this.count.setText(count <= 0 ? "" : "" + count, animated);
            invalidate();
        }

        public void copyTo(SendButton btn) {
            btn.isNewDesignSendButton = isNewDesignSendButton;
            btn.newCounterPos = newCounterPos;
            btn.count.setText(this.count.getText(), false);
            btn.countBounceScale = countBounceScale;
            btn.setEmoji(emojiDrawable.getDrawable());
            btn.setStarsPrice(starsPrice, messagesCount);
            btn.open.force(open.get());
            btn.animatedPriceVisible.force(animatedPriceVisible.get());
            btn.setCircleSize(circleWidth, circleHeight);
            btn.setCirclePadding(circlePadX, circlePadY);
        }

        private ValueAnimator bounceCountAnimator;
        public void bounceCount() {
            if (bounceCountAnimator != null) {
                bounceCountAnimator.cancel();
            }
            bounceCountAnimator = ValueAnimator.ofFloat(.9f, 1f);
            bounceCountAnimator.addUpdateListener(anm -> {
                countBounceScale = (float) anm.getAnimatedValue();
            });
            bounceCountAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    countBounceScale = 1f;
                }
            });
            bounceCountAnimator.setDuration(180);
            bounceCountAnimator.setInterpolator(new OvershootInterpolator());
            bounceCountAnimator.start();
        }

        /* * */

        private final RectF backgroundRect = new RectF();
        private static final int RADIUS = 19;

        private void checkBackgroundRect() {
            final float margin = dpf2(3);
            final float height = dpf2(38);
            final float width = lerp(
                Math.max(height, dpf2(10 + 10) + priceText.getCurrentWidth()),
                height, sameWidthFactor);
            backgroundRect.set(
                    getMeasuredWidth() - width - margin,
                    getMeasuredHeight() - height - margin,
                    getMeasuredWidth() - margin,
                    getMeasuredHeight() - margin
            );
        }
    }

    private final Paint gradientPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final LinearGradient clipGradient = new LinearGradient(0, 0, 0, 16, new int[] { 0xffffffff, 0x00ffffff }, new float[] { 0, 1 }, Shader.TileMode.CLAMP);
    private final Matrix clipMatrix = new Matrix();
    private final AnimatedFloat topGradientAlpha = new AnimatedFloat(this, 0, 280, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat bottomGradientAlpha = new AnimatedFloat(this, 0, 280, CubicBezierInterpolator.EASE_OUT_QUINT);
    {
        gradientPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        gradientPaint.setShader(clipGradient);
    }

    public boolean drawMessageEditText(Canvas canvas, Utilities.Callback0Return<Boolean> drawChild) {
        float topAlpha = topGradientAlpha.set(messageEditText.canScrollVertically(-1));
        float bottomAlpha = bottomGradientAlpha.set(messageEditText.canScrollVertically(1));
        if (topAlpha <= 0 && bottomAlpha <= 0) {
            return drawChild.run();
        }
        canvas.saveLayerAlpha(0, 0, messageEditText.getX() + messageEditText.getMeasuredWidth() + dp(5), messageEditText.getY() + messageEditText.getMeasuredHeight() + dp(2), 0xFF, Canvas.ALL_SAVE_FLAG);
        final boolean result = drawChild.run();
        canvas.save();

        if (topAlpha > 0) {
            AndroidUtilities.rectTmp.set(
                    messageEditText.getX() - dp(5),
                    messageEditText.getY() + animatedTop - 1,
                    messageEditText.getX() + messageEditText.getMeasuredWidth() + dp(5),
                    messageEditText.getY() + animatedTop + dp(13)
            );
            clipMatrix.reset();
            clipMatrix.postScale(1f, AndroidUtilities.rectTmp.height() / 16f);
            clipMatrix.postTranslate(AndroidUtilities.rectTmp.left, AndroidUtilities.rectTmp.top);
            clipGradient.setLocalMatrix(clipMatrix);
            gradientPaint.setAlpha((int) (0xFF * topAlpha));
            canvas.drawRect(AndroidUtilities.rectTmp, gradientPaint);
        }

        if (bottomAlpha > 0) {
            AndroidUtilities.rectTmp.set(
                    messageEditText.getX() - dp(5),
                    messageEditText.getY() + messageEditText.getMeasuredHeight() - dp(13 + 2),
                    messageEditText.getX() + messageEditText.getMeasuredWidth() + dp(5),
                    messageEditText.getY() + messageEditText.getMeasuredHeight() + dp(2) + 1
            );
            clipMatrix.reset();
            clipMatrix.postScale(1f, AndroidUtilities.rectTmp.height() / 16f);
            clipMatrix.postRotate(180);
            clipMatrix.postTranslate(AndroidUtilities.rectTmp.left, AndroidUtilities.rectTmp.bottom);
            clipGradient.setLocalMatrix(clipMatrix);
            gradientPaint.setAlpha((int) (0xFF * bottomAlpha));
            canvas.drawRect(AndroidUtilities.rectTmp, gradientPaint);
        }

        canvas.restore();
        canvas.restore();
        return result;
    }

    public TLRPC.TL_textWithEntities getTextWithEntities() {
        final TLRPC.TL_textWithEntities text = new TLRPC.TL_textWithEntities();
        final CharSequence[] message = new CharSequence[]{ new SpannableStringBuilder(getEditText()) };
        text.entities = MediaDataController.getInstance(UserConfig.selectedAccount).getEntities(message, true);
        text.text = message[0].toString();
        return text;
    }
    
    private WindowInsetsInAppController windowInsetsInAppController;

    public void setInAppInsetsController(WindowInsetsInAppController inAppInsetsController) {
        this.windowInsetsInAppController = inAppInsetsController;
    }

    private ChatActivitySideControlsButtonsLayout sideButtons;
    public void setSideButtonsForAttach(ChatActivitySideControlsButtonsLayout sideButtons) {
        if (this.sideButtons == sideButtons) {
            return;
        }
        if (this.sideButtons != null) {
            this.sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, false, true);
        }
        this.sideButtons = sideButtons;
        if (attachButton == null || attachLayout == null || attachLayout.getVisibility() == VISIBLE) {
            return;
        }
        // the attach layout is hidden by the text: move its button into (or out of) the input
        final boolean captionNearAttach = sideButtons != null && isCaptionNearAttach();
        final boolean inInput = sideButtons != null && !captionNearAttach;
        if (sideButtons != null) {
            sideButtons.showButton(ChatActivitySideControlsButtonsLayout.BUTTON_ATTACH, captionNearAttach && !voiceLiveClipActive(), true);
        }
        if (attachButtonAnimator != null) {
            attachButtonAnimator.cancel();
        }
        attachButtonAnimator = attachButton.animate()
            .alpha(attachButtonAlpha = inInput ? 1.0f : 0.0f)
            .scaleX(inInput ? 1.0f : 0.5f)
            .scaleY(inInput ? 1.0f : 0.5f)
            .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
            .setDuration(320);
        attachButtonAnimator.start();
    }

    private boolean isCaptionNearAttach() {
        return messageEditText != null && (!TextUtils.isEmpty(messageEditText.getCaption()) || messageEditText.isNearRightCaption(dp(DEFAULT_HEIGHT))) || LocaleController.isRTL;
    }

    public boolean isInTopViewVisibilityAnimating() {
        return animatorTopViewVisibility.isAnimating();
    }

    private static final int ANIMATOR_ID_INPUT_FIELD_HEIGHT = 0;
    private static final int ANIMATOR_ID_TOP_VIEW_VISIBILITY = 1;
    private static final int ANIMATOR_ID_BLOCKED_BY_BOT_TYPING = 2;
    private static final int ANIMATOR_ID_EPHEMERAL_MESSAGE_VISIBILITY = 3;

    private final FactorAnimator animatorInputFieldHeight = new FactorAnimator(ANIMATOR_ID_INPUT_FIELD_HEIGHT, this, ChatListItemAnimator.DEFAULT_INTERPOLATOR, ChatListItemAnimator.DEFAULT_DURATION);
    private final BoolAnimator animatorTopViewVisibility = new BoolAnimator(ANIMATOR_ID_TOP_VIEW_VISIBILITY, this, ChatListItemAnimator.DEFAULT_INTERPOLATOR, ChatListItemAnimator.DEFAULT_DURATION);
    private final BoolAnimator animatorIsBlockedByStreaming = new BoolAnimator(ANIMATOR_ID_BLOCKED_BY_BOT_TYPING, this, CubicBezierInterpolator.EASE_OUT_QUINT, 320);
    private final BoolAnimator animatorEphemeralMessageVisibility = new BoolAnimator(ANIMATOR_ID_EPHEMERAL_MESSAGE_VISIBILITY, this, CubicBezierInterpolator.EASE_OUT_QUINT, 320);

    @Override
    public void onFactorChanged(int id, float factor, float fraction, FactorAnimator callee) {
        // todo: notificationsLocker.lock(); notificationsLocker.unlock();

        if (id == ANIMATOR_ID_INPUT_FIELD_HEIGHT) {
            onNewVoiceIslandHeight(factor);
            checkUi_IslandTotalHeight();
            checkUi_TopViewVisibility();
        } else if (id == ANIMATOR_ID_TOP_VIEW_VISIBILITY) {
            checkUi_IslandTotalHeight();
            checkUi_TopViewVisibility();
        } else if (id == ANIMATOR_ID_BLOCKED_BY_BOT_TYPING) {
            sendButtonBlockedByTypingView.setAlpha(factor);
            sendButtonBlockedByTypingView.setScaleX(lerp(0.5f, 1, factor));
            sendButtonBlockedByTypingView.setScaleY(lerp(0.5f, 1, factor));
            sendButtonBlockedByTypingView.setVisibility(factor > 0 ? View.VISIBLE : View.INVISIBLE);
        } else if (id == ANIMATOR_ID_EPHEMERAL_MESSAGE_VISIBILITY) {
            sendButtonContainer.setScaleX(lerp(1, 0.79f, factor));
            sendButtonContainer.setScaleY(lerp(1, 0.79f, factor));
            sendOutlineView.setScaleX(lerp(0.79f, 1, factor));
            sendOutlineView.setScaleY(lerp(0.79f, 1, factor));
            sendOutlineView.setVisibility(factor > 0 ? View.VISIBLE : View.GONE);
            sendOutlineView.setAlpha(factor);
            if (sendButton != null) {
                sendButton.setSameWidthFactor(factor);
            }
        }

        invalidate();
    }

    private void checkUi_TopViewVisibility() {
        final float visibility = animatorTopViewVisibility.getFloatValue();

        if (topView != null) {
            final float y = getMeasuredHeight() - animatorInputFieldHeight.getFactor();

            topView.setTranslationY(y - topView.getMeasuredHeight() * visibility);
            topView.setVisibility(visibility > 0 ? VISIBLE : GONE);
        }

        resizeForTopView(visibility > 0);
    }



    private float calculateIslandTotalHeight(boolean target) {
        final float fieldHeight = target ?
            animatorInputFieldHeight.getToFactor():
            animatorInputFieldHeight.getFactor();

        final float topViewVisibility = target ?
            (animatorTopViewVisibility.getValue() ? 1 : 0):
            animatorTopViewVisibility.getFloatValue();

        return fieldHeight + (topView != null ? topView.getMeasuredHeight() : 0) * topViewVisibility;
    }


    private float currentIslandTotalHeight;
    private float currentIslandTotalHeightTarget;

    private void checkUi_IslandTotalHeight() {
        currentIslandTotalHeightTarget = calculateIslandTotalHeight(true);

        final float newIslandTotalHeight = calculateIslandTotalHeight(false);
        if (currentIslandTotalHeight != newIslandTotalHeight) {
            currentIslandTotalHeight = newIslandTotalHeight;
            onChangedIslandTotalHeight(newIslandTotalHeight);
        }
    }

    public float getIslandTotalHeight(boolean target) {
        return target ?
            currentIslandTotalHeightTarget:
            currentIslandTotalHeight;
    }

    protected void onChangedIslandTotalHeight(float newTotalHeight) {

    }

    private boolean isLiveComment;
    public void setLiveComment(boolean isLiveComment, boolean isAdmin) {
        if (this.isLiveComment == isLiveComment) return;
        this.isLiveComment = isLiveComment;
        attachButton.setVisibility(isLiveComment ? View.GONE : View.VISIBLE);
        if (isLiveComment) {
            AndroidUtilities.removeFromParent(notifyButton);
        }
        if (isLiveComment) {
            audioVideoSendButton.setVisibility(View.GONE);
        } else {
            reset();
        }
        if (!isLiveComment) {
            currentLimit = -1;
            if (captionLimitView != null) {
                captionLimitView.setVisibility(View.GONE);
            }
        }
        updateFieldRight(lastAttachVisible);
        checkSendButton(false);
    }

    public static void disableNewLines(EditText editText) {
        InputFilter noNewLinesFilter = (source, start, end, dest, dstart, dend) -> {
            for (int i = start; i < end; i++) {
                char c = source.charAt(i);
                if (c == '\n' || c == '\r') {
                    StringBuilder result = new StringBuilder(end - start);
                    for (int j = start; j < end; j++) {
                        char ch = source.charAt(j);
                        if (ch != '\n' && ch != '\r') {
                            result.append(ch);
                        }
                    }
                    return result;
                }
            }
            return null;
        };

        InputFilter[] oldFilters = editText.getFilters();
        if (oldFilters == null) {
            editText.setFilters(new InputFilter[] {noNewLinesFilter});
            return;
        }

        InputFilter[] newFilters = Arrays.copyOf(oldFilters, oldFilters.length + 1);
        newFilters[oldFilters.length] = noNewLinesFilter;
        editText.setFilters(newFilters);
    }
}
