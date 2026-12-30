// [VOICE-FIELD] The second live-transcript look (user 11-13, from the "dictation-night-3" demo): while a locked voice records,
// the speech grows in a glass field right above the recording bar — the dictation's listening glow around it, new words
// arriving in the accent and settling. Paused (the usual preview with trim / listen / send / resume): the glow goes, a round
// checkbox appears in the field (on: the voice is sent with this text as its transcription), an "✦ Enhance" pill above it
// (the text is restyled in place) and, right of it, the "Send" pill that sends the text instead of the voice. Trimming the audio highlights the words that fall outside the
// kept range; on release they leave the field. Resuming the recording continues the same text.
package org.telegram.ui.VoiceLive;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.BackgroundColorSpan;
import android.text.style.CharacterStyle;
import android.text.style.UpdateAppearance;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AiButtonDrawable;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.chat.ChatInputViewsContainer;
import org.telegram.ui.Dictation.DictationController;
import org.telegram.ui.Dictation.DictationGlow;

import java.util.List;

@SuppressLint("ViewConstructor")
public class VoiceFieldOverlay extends View {

    private static final float NIGHT_STROKE = .70f, NIGHT_GLOW = .60f, NIGHT_SATURATION = .85f;

    public interface Delegate {
        /** the field's frame in this view's coordinates: left / right / bottom (top is ours); false = not placeable now */
        boolean getFieldFrame(RectF out, boolean paused);
        /** [VOICE-FIELD-EDIT] while the text is edited in place: the edit view's content height, else -1 */
        default float getEditContentHeight() { return -1; }
        /** [VOICE-FIELD-EDIT] the text area of the field this frame (the edit view goes there) */
        default void onTextArea(float left, float top, float right, float bottom) {}
        /** [VOICE-FIELD-SCRIM] the chat's scrim darkness (0..1 black) the field matches; the editable text gets it too */
        default float getScrimDim() { return 0f; }
        default void onTextDim(float dim) {}
        /** [VOICE-FIELD-SAVE] the text's opacity (35 % while the checkbox is off): for the edit view, which draws it then */
        default void onTextAlpha(float a) {}
        /** [VOICE-FIELD] paused: the line above the field (the Enhance pill's centre, this view's y) the mic rises to,
         *  {@code k} 0..1 how far (follows the pause); NaN = back in its place */
        default void onMicLine(float centerY, float k) {}
        /** [VF-MIC-LEAVE] the pills on the mic line fade with the field's exit (1 = shown) */
        default void onMicFade(float a) {}
        /** the ⌃ of the Enhance pill: the AI styles menu */
        default void onStylesMenu() {}
        /** [VOICE-FIELD-STYLE] ↶: back to the text before the style */
        default void onRevert() {}
        /** a long press on the paused Send pill: the composer's send preview (effects, schedule, silent) */
        default void onSendLongPress() {}
        /** the message effect picked for the next send (its emoji on the send button, as the composer's), or null */
        default android.graphics.drawable.Drawable getEffectEmoji() { return null; }
        /** [VOICE-FIELD-LANG] "(⚙) (🌐 English ⌃) (💬 Send)" while listening (the engine's languages), else no pill */
        default boolean hasLanguagePill() { return false; }
        /** the Enhance pill over the paused field (secret chats: none) */
        default boolean hasEnhance() { return true; }
        default void onLanguageClick() {}
        default void onSpeechSettingsClick() {}
        /** the island glyphs' colour (↶ as the mic), 0 = the label colour; plus = added onto the glass */
        default int getIconColor() { return 0; }
        default boolean isIconPlus() { return false; }
        /** the composer island's glass for {@code owner}, or null (a plain fill is drawn then) */
        BlurredBackgroundDrawable createGlass(View owner);
        /** [VOICE-FIELD-COVER] the message actions menu / a dialog or sheet is up over the chat: the field steps back */
        default boolean isCovered() { return false; }
        float getTextSize();
        void onSendText();
        /** [VOICE-FIELD-SAVE] the paused field's checkbox: the voice goes with the text as its transcription */
        default boolean isSaveText() { return true; }
        /** no checkbox at all (secret chats, listen-once voices) */
        default boolean canSaveText() { return true; }
        default void onSaveTextToggle() {}
        void onEnhance();
        /** a tap on the paused field's text: into the composer to edit */
        void onFieldTap();
        void onHidden();
    }

    private static final long FADE_MS = 360, TINT_MS = 1500, STAGGER_MS = 40, CROSS_MS = 220;
    private static final int MAX_LINES = 6;

    private final Delegate delegate;
    private final Theme.ResourcesProvider rp;
    private final DictationGlow glow = new DictationGlow();
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint hintPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint emptyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private int emptyBaseA = 255;
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG), rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint caretPaint = new Paint(Paint.ANTI_ALIAS_FLAG), sendPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix fadeMatrix = new Matrix();
    private LinearGradient fadeShader;
    private final AiButtonDrawable aiIcon;
    private BlurredBackgroundDrawable fieldGlass, pillGlass;
    private float fieldGlassRad = -1, pillGlassRad = -1;

    private boolean dark;
    private int textColor, accent, highlight, hintBaseA = 255;

    // state
    private boolean shown, listening, paused, trimming;
    private float level, levelSmooth;
    private float visT, pausedT, listenT, pressSend, pressPill, pressField;
    private int pressed = -1; // 0 the checkbox, 1 Enhance, 2 field, 8 Send
    private long lastFrame, shownAt;

    // geometry (eased)
    private final RectF frame = new RectF(), field = new RectF(), pill = new RectF(), send = new RectF(), tmp = new RectF();
    private boolean haveFrame;
    private float curL, curR, curB, curH, scroll;
    private float maxTextH = -1;
    /** [VF-EDIT-NO-BOUNCE] the most text the field shows without scrolling (MAX_LINES lines), -1 before the first frame */
    public float getMaxTextHeight() { return maxTextH; }
    private float curPadR, wFromL, wFromR, wFromPad, wToL, wToR, wToPad;
    private long wStart;
    private float recTextW = -1;
    private long pausedChangedAt;
    // user 11-13: the height always animates (one eased tween per change, never a jump), the text rides the field's top
    private float hFrom, hTo = -1;
    private long hStart;
    private static final long GROW_MS = 320;
    // user 11-13: the text can be scrolled by hand; NaN = following the newest line
    private float manualScroll = Float.NaN, dragStartY, dragStartScroll, maxScroll;
    private boolean dragging;
    private final int touchSlop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
    // "Listening…" in the dictation's drifting palette (user 11-13: the grey one read as untinted)
    private LinearGradient hintGrad;
    private final Matrix hintMatrix = new Matrix();

    // text
    private String shownText = "";
    private StaticLayout layout, oldLayout, hintLayout, emptyLayout;
    private float sendT, checkT;
    private int checkOffColor; // the unchecked ring: the panel's hint grey, opaque
    private final Paint checkRing = new Paint(Paint.ANTI_ALIAS_FLAG), checkMark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path checkPath = new android.graphics.Path(), checkDrawn = new android.graphics.Path();
    private final android.graphics.PathMeasure checkMeasure = new android.graphics.PathMeasure();
    private static final float SEND_R = AndroidUtilities.dp(19), SEND_IN = AndroidUtilities.dp(3);
    private static final float SAVE_OFF_TEXT_A = .35f; // the text while the checkbox is off
    private static final float CHECK_OFF_RING_A = .5f; // the unchecked ring's grey, subtle
    private float oldLayoutAlpha;
    private long crossStart;
    private int layoutWidth;
    private float pendH = -1; // [VOICE-FIELD-H-SETTLE]
    private long pendAt;
    private CharSequence content = "";
    private final java.util.ArrayList<Fade> fades = new java.util.ArrayList<>();
    private boolean oldOnTop; // [TM-SETTLE] same text, only its colours changed: the old copy fades out ON TOP
    private int[] cutRanges = new int[0]; // pairs [start, end) of highlighted (to be cut) words in shownText
    // user 11-14: the to-be-cut words: a softly rounded background per line run, the words paler
    private final java.util.ArrayList<RectF> cutRects = new java.util.ArrayList<>();
    private static int cutText;
    private static final float CUT_DIM = 1f, CUT_PAD_X = AndroidUtilities.dp(3), CUT_PAD_Y = AndroidUtilities.dpf2(.5f), CUT_R = AndroidUtilities.dp(6);
    private final Paint cutPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float cutBgT;
    private boolean cutBgOn = true;

    private static final class DimSpan extends CharacterStyle implements UpdateAppearance {
        @Override
        public void updateDrawState(TextPaint tp) {
            final int a = tp.getAlpha();
            tp.setColor(cutText);
            tp.setAlpha((int) (a * CUT_DIM));
        }
    }

    public VoiceFieldOverlay(Context context, Theme.ResourcesProvider rp, Delegate delegate) {
        super(context);
        this.rp = rp;
        this.delegate = delegate;
        aiIcon = new AiButtonDrawable(context);
        aiIcon.setCallback(this);
        labelPaint.setTextSize(dp(15));
        labelPaint.setTypeface(AndroidUtilities.bold());
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(dpf2(.66f));
        fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        updateColors();
    }

    @Override
    protected boolean verifyDrawable(@NonNull Drawable who) {
        return who == aiIcon || super.verifyDrawable(who);
    }

    private float langPillAlpha = 1f;
    private float pillAlpha = 1f;

    /** [MENU-FROM-ANCHOR] the Enhance pill's own alpha while its styles menu morphs out of it */
    public void setPillAlpha(float a) {
        if (pillAlpha == a) return;
        pillAlpha = a;
        invalidate();
    }

    /** [VOICE-FIELD-LANG-MORPH] the language pill's own alpha: the morph menu fades it as it grows out of it (and back) */
    public void setLanguagePillAlpha(float alpha) {
        if (langPillAlpha == alpha) return;
        langPillAlpha = alpha;
        invalidate();
    }

    private boolean langMenuUp;

    /** [MENU-ONE-GLASS] the language menu is the pill now: the field stops drawing it (no glass / content under the menu) */
    public void setLanguageMenuUp(boolean up) {
        if (langMenuUp == up) return;
        langMenuUp = up;
        invalidate();
    }

    /** [MENU-ONE-GLASS] the pill's label + chevron, for the menu to draw on its glass while it folds in / out */
    public void drawLanguagePillContent(Canvas canvas, float a) {
        if (langRect.isEmpty() || a <= 0f) return;
        drawLangContent(canvas, langRect, a);
    }

    private int wallpaperSig;
    private int themeSendSig;

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateColors(); // [VOICE-FIELD-WALLPAPER] measured where the chat's wallpaper is reachable
    }

    /** [VOICE-FIELD-WALLPAPER] a chat theme / wallpaper changed while the field lives: colours again (cheap check per show) */
    private void checkThemeColors() {
        final int send = Theme.getColor(Theme.key_chat_messagePanelSend, rp);
        if (send != themeSendSig) {
            themeSendSig = send;
            updateColors();
        }
    }

    public void updateColors() {
        final int white = Theme.getColor(Theme.key_windowBackgroundWhite, rp);
        dark = DictationGlow.isDark(white);
        glow.setDark(dark);
        final int sendColor = Theme.getColor(Theme.key_chat_messagePanelSend, rp) | 0xFF000000;
        DictationGlow.setNightAccent(sendColor);
        // [VOICE-FIELD-WALLPAPER] user 11-24: the glow follows the chat's background (a pink theme kept a green glow): the
        // wallpaper's average, measured like the dictation's; the stock green only until it can be measured
        final int wpAvg = org.telegram.ui.Dictation.DictationController.measureWallpaperAverage(this);
        glow.setDayPalette(wpAvg != 0 ? wpAvg : 0xFF9DB88A, sendColor);
        wallpaperSig = wpAvg;
        textColor = Theme.getColor(Theme.key_chat_messagePanelText, rp) | 0xFF000000;
        // user 11-13: Night — the full-screen look's lighter blue (the send accent + 12 % white, with its soft glow), not the
        // contrast-pushed near-white tone; Day keeps the readable tone
        accent = dark ? ColorUtils.blendARGB(sendColor, 0xFFFFFFFF, .12f)
            : DictationController.readableTone(sendColor, white, dark);
        tintGlowR = dark ? dp(7) : 0;
        // user 11-14: the to-be-cut mark lighter and clearer — the theme's light accent (the new words' tone), not the
        // send colour half-transparent over the dark glass (it read murky); the pale words lean to the same accent
        // user 11-14: the words to be cut in the new words' accent (softer than the white text), the mark = that accent
        // with a little alpha
        highlight = Theme.multAlpha(accent, dark ? .18f : .14f);
        cutText = accent;
        textPaint.setColor(textColor);
        hintPaint.setColor(Theme.getColor(Theme.key_chat_messagePanelHint, rp));
        hintBaseA = android.graphics.Color.alpha(hintPaint.getColor());
        checkOffColor = Theme.getColor(Theme.key_chat_messagePanelHint, rp) | 0xFF000000;
        labelPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp));
        aiIcon.setColorFilter(new PorterDuffColorFilter(labelPaint.getColor(), PorterDuff.Mode.SRC_IN));
        sendPaint.setColor(sendColor);
        caretPaint.setColor(accent);
        fillPaint.setColor(dark ? 0xD9262A31 : 0xEBFFFFFF);
        rimPaint.setColor(dark ? 0x26FFFFFF : 0x14000000);
        if (fieldGlass != null) fieldGlass.updateColors();
        if (pillGlass != null) pillGlass.updateColors();
        hintLayout = null;
        hintGrad = null;
        shimmer = null;
        shimmerSweep = null;
        gem = null;
        detectHue = null;
        hintPaint.setShader(null);
        invalidate();
    }

    // ---------------------------------------------------------------- state

    public void show() {
        if (fieldGlass == null) {
            fieldGlass = delegate.createGlass(this);
            pillGlass = delegate.createGlass(this);
        }
        if (!shown) {
            shown = true;
            shownAt = SystemClock.uptimeMillis();
            haveFrame = false;
            glow.resetParticles();
            rbCancel();
            tmActive = false;
            rbDust.clear();
            // a new voice: nothing styled yet — only Enhance (the ↶ of an earlier voice must not carry over)
            revertShown = false;
            revertT = 0f;
            languageName = languageShort = languageShown = null;
            placeholder = null;
            if (fitHint == null) fitHint = new org.telegram.ui.Dictation.FitHintText(this, hintPaint.getTextSize());
            fitHint.setText(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextListening), false);
            hintLayout = null;
            langT = 0f;
            busy = false;
            busyT = 0f;
            sendBusyV = 0f;
            rbPending = false;
            // a send preview of the previous voice may have left them hidden (sent from it: never shown back)
            previewTextHidden = false;
            previewSendHidden = false;
        }
        setVisibility(VISIBLE);
        invalidate();
    }

    /** [VOICE-FIELD-KEEP] back in the chat with the paused voice: everything simply there from the first frame (user
     *  11-14: the field rose from below while the islands came from above — no entrance at all instead) */
    public void showNow() {
        show();
        visT = 1f;
        pausedT = paused ? 1f : 0f;
        sendT = paused && delegate.canSaveText() ? 1f : 0f;
        checkT = delegate.isSaveText() ? 1f : 0f;
        listenT = 0f;
        hTo = -1;
        invalidate();
    }

    public void hide() {
        if (!shown) return;
        shown = false;
        pressed = -1;
        invalidate();
    }

    public boolean isShown2() {
        return shown;
    }

    public void setListening(boolean on) {
        listening = on;
        invalidate();
    }

    public void setPaused(boolean on) {
        if (paused != on) pausedChangedAt = SystemClock.uptimeMillis();
        paused = on;
        invalidate();
    }

    public void setLevel(float l) {
        level = Math.max(0, Math.min(1, l));
    }

    /**
     * The words to show: all of them while {@code trimming} (those with {@code cut[i]} highlighted), else only the kept
     * ones. Appended words fade in; anything else (a trim landing, a revision) cross-fades.
     */
    public void setWords(List<String> words, boolean[] cut, boolean trimming) {
        wasTrimming = this.trimming;
        this.trimming = trimming;
        final StringBuilder b = new StringBuilder();
        final java.util.ArrayList<Integer> ranges = new java.util.ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            final boolean c = cut != null && i < cut.length && cut[i];
            if (c && !trimming) continue;
            if (b.length() > 0) b.append(' ');
            final int s = b.length();
            b.append(words.get(i));
            if (c) {
                if (!ranges.isEmpty() && ranges.get(ranges.size() - 1) >= s - 1) {
                    ranges.set(ranges.size() - 1, b.length()); // joins the previous cut word (the space too)
                } else {
                    ranges.add(s);
                    ranges.add(b.length());
                }
            }
        }
        final int[] r = new int[ranges.size()];
        for (int i = 0; i < r.length; i++) r[i] = ranges.get(i);
        setContent(b.toString(), r);
    }

    private static int marked(int[] r) {
        int n = 0;
        for (int i = 0; i + 1 < r.length; i += 2) n += Math.max(0, r[i + 1] - r[i]);
        return n;
    }

    private void setContent(String full, int[] cuts) {
        final boolean sameCuts = java.util.Arrays.equals(cuts, cutRanges);
        // the mark shows only while words are being marked for the cut (handle moving in), never on words coming back
        if (marked(cuts) > marked(cutRanges) && full.length() <= shownText.length()) cutBgOn = true;
        else if (full.length() > shownText.length()) cutBgOn = false;
        if (full.equals(shownText) && sameCuts) {
            if (rbPending && layout != null) { // a style that changed nothing: the wave still runs (as the first VTT)
                rbPending = false;
                rbBegin(layout, layout);
                invalidate();
            }
            return;
        }
        final long now = SystemClock.uptimeMillis();
        final String old = shownText;
        final boolean unmarking = full.equals(old) && marked(cuts) < marked(cutRanges) && layout != null && !tmActive;
        cutRanges = cuts;
        if (rbPending && !old.isEmpty() && !full.equals(old) && layout != null) {
            // [VOICE-FIELD-STYLE] a style / ↶ landed: the first VTT's rebuild (old text → stardust → new text in one sweep)
            rbPending = false;
            fades.clear();
            oldLayout = null;
            cutRanges = cuts;
            shownText = full;
            final StaticLayout ol = layout;
            rebuild();
            rbBegin(ol, layout);
            invalidate();
            return;
        } else if (full.equals(old)) {
            // only the highlighted (to be cut) words changed: same text, no fades
            if (unmarking) { // [TM-SETTLE] user 11-25: returned words flipped pale-blue → black in one frame: they settle
                oldLayout = layout;
                oldOnTop = true;
                crossStart = now;
            }
        } else if (full.startsWith(old) || old.isEmpty()) {
            // appended (or the recogniser revised its last words): new words fade in, the rest stays put
            final float revisedFrom = 1f;
            int prefix = 0;
            final int max = Math.min(old.length(), full.length());
            while (prefix < max && old.charAt(prefix) == full.charAt(prefix)) prefix++;
            for (int i = fades.size() - 1; i >= 0; i--) {
                final Fade f = fades.get(i);
                if (f.start >= prefix || now - f.startTime > TINT_MS + 50) fades.remove(i);
                else if (f.end > prefix) f.end = prefix;
            }
            int i = prefix, k = 0;
            // back to the start of the word the change landed in
            while (i > 0 && !Character.isWhitespace(full.charAt(Math.min(i, full.length()) - 1))) i--;
            while (i < full.length()) {
                int j = i;
                while (j < full.length() && Character.isWhitespace(full.charAt(j))) j++;
                while (j < full.length() && !Character.isWhitespace(full.charAt(j))) j++;
                final Fade f = new Fade();
                f.start = i;
                f.end = j;
                f.from = i < old.length() ? revisedFrom : 0f; // a revised word on screen never fades in again
                f.startTime = now + Math.min(k, 5) * STAGGER_MS;
                fades.add(f);
                i = j;
                k++;
            }
        } else if (!listening && paused && layout != null && !full.isEmpty() && tmBegin(old, full)) {
            // user 11-14: a trim landed — the cut words crumble into stardust, the kept ones glide to their new places
            // (undone: the kept glide, the returning ones fade in where they belong)
            fades.clear();
            oldLayout = null;
            cutRanges = cuts;
            shownText = full;
            rebuild();
            tmPlaceNew();
            invalidate();
            return;
        } else if (commonWordPrefix(old, full) > 0 || commonWordPrefix(old.toLowerCase(), full.toLowerCase()) > 0) { // [VTT-NO-FLICKER] a case change at the start isn't a rewrite
            // user 11-14: the recogniser rewrote words already on screen (mid-recording, or its final on pause): the
            // unchanged start stays put, only the rewritten words refresh (a soft dip + the accent) — no whole-text cross-fade
            // appended (or the recogniser revised its last words): new words fade in, the rest stays put
            // [VTT-NO-FLICKER] user 11-24: revised words dipped to 35 % and faded back in — read as text vanishing for a
            // moment; a rewritten word now only softens to 80 % (the accent still marks it)
            final float revisedFrom = .8f;
            int prefix = 0;
            final int max = Math.min(old.length(), full.length());
            while (prefix < max && Character.toLowerCase(old.charAt(prefix)) == Character.toLowerCase(full.charAt(prefix))) prefix++;
            // a letter that only changed case keeps its place in the prefix, but its word refreshes like a revision
            int exact = 0;
            while (exact < prefix && old.charAt(exact) == full.charAt(exact)) exact++;
            prefix = exact;
            for (int i = fades.size() - 1; i >= 0; i--) {
                final Fade f = fades.get(i);
                if (f.start >= prefix || now - f.startTime > TINT_MS + 50) fades.remove(i);
                else if (f.end > prefix) f.end = prefix;
            }
            int i = prefix, k = 0;
            // back to the start of the word the change landed in
            while (i > 0 && !Character.isWhitespace(full.charAt(Math.min(i, full.length()) - 1))) i--;
            while (i < full.length()) {
                int j = i;
                while (j < full.length() && Character.isWhitespace(full.charAt(j))) j++;
                while (j < full.length() && !Character.isWhitespace(full.charAt(j))) j++;
                final Fade f = new Fade();
                f.start = i;
                f.end = j;
                f.from = i < old.length() ? revisedFrom : 0f; // a revised word on screen never fades in again
                f.startTime = now + Math.min(k, 5) * STAGGER_MS;
                fades.add(f);
                i = j;
                k++;
            }
        } else {
            // anything else (e.g. language switch): old text fades out before the new one fades in (no overlapping text)
            fades.clear();
            oldLayout = layout;
            oldOnTop = false;
            crossStart = now;
        }
        shownText = full;
        rebuild();
        invalidate();
    }

    /** chars of the common start, cut back to a word boundary (0 = nothing in common) */
    private static int commonWordPrefix(String old, String full) {
        int p = 0;
        final int max = Math.min(old.length(), full.length());
        while (p < max && old.charAt(p) == full.charAt(p)) p++;
        while (p > 0 && !Character.isWhitespace(full.charAt(p - 1))) p--;
        return p;
    }

    private static boolean isRevisionOfTail(String old, String full) {
        // the recogniser re-wrote some of its last words: the common prefix covers most of the old text
        int prefix = 0;
        final int max = Math.min(old.length(), full.length());
        while (prefix < max && old.charAt(prefix) == full.charAt(prefix)) prefix++;
        return old.length() - prefix <= 24;
    }

    public String getShownText() {
        return shownText;
    }

    // ---------------------------------------------------------------- text

    private static final class Fade {
        int start, end;
        long startTime;
        float from;
    }

    private static long frameNow;
    private static int tintAccent, tintText;
    private static float tintGlowR;

    private static final class FadeSpan extends CharacterStyle implements UpdateAppearance {
        final Fade f;

        FadeSpan(Fade f) {
            this.f = f;
        }

        @Override
        public void updateDrawState(TextPaint tp) {
            final float p = (frameNow - f.startTime) / (float) FADE_MS;
            final float a = p <= 0 ? f.from : p >= 1 ? 1f : f.from + (1f - f.from) * (1f - (float) Math.pow(1f - p, 3));
            final float q = Math.max(0, Math.min(1, ((frameNow - f.startTime) / (float) TINT_MS - .2f) / .8f));
            final float t = q * q * (3 - 2 * q);
            final int baseA = tp.getAlpha();
            tp.setColor(ColorUtils.blendARGB(tintAccent, tintText, t));
            tp.setAlpha((int) (baseA * a));
            if (tintGlowR > 0 && t < 1f) tp.setShadowLayer(tintGlowR, 0, 0, Theme.multAlpha(tintAccent, .55f * (1f - t) * a)); // as full-screen
        }
    }

    private void rebuild() {
        if (layoutWidth <= 0) return;
        if (shownText.isEmpty()) {
            layout = null;
            return;
        }
        final SpannableString s = new SpannableString(shownText);
        for (Fade f : fades) {
            if (f.end > f.start && f.end <= s.length()) s.setSpan(new FadeSpan(f), f.start, f.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        // the to-be-cut colour goes on LAST: a word still carrying its arrival tint (FadeSpan) turned white over the mark
        for (int i = 0; i + 1 < cutRanges.length; i += 2) {
            final int a = Math.max(0, cutRanges[i]), b = Math.min(s.length(), cutRanges[i + 1]);
            if (b > a) s.setSpan(new DimSpan(), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        layout = build(s, textPaint);
        cutRects.clear();
        for (int i = 0; i + 1 < cutRanges.length; i += 2) {
            final int a = Math.max(0, cutRanges[i]), b = Math.min(s.length(), cutRanges[i + 1]);
            if (b <= a) continue;
            final int l0 = layout.getLineForOffset(a), l1 = layout.getLineForOffset(b);
            for (int l = l0; l <= l1; l++) {
                final float left = l == l0 ? layout.getPrimaryHorizontal(a) : layout.getLineLeft(l);
                float right = l == l1 ? layout.getPrimaryHorizontal(b) : layout.getLineRight(l);
                if (l == l1 && b > 0 && b == layout.getLineStart(l)) continue; // ends exactly at a line start
                if (right - left < 1) continue;
                cutRects.add(new RectF(left - CUT_PAD_X, layout.getLineTop(l) + CUT_PAD_Y, right + CUT_PAD_X, layout.getLineBottom(l) - CUT_PAD_Y));
            }
        }
    }

    private StaticLayout build(CharSequence s, TextPaint p) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), p, Math.max(1, layoutWidth))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0, 1f)
            .setIncludePad(false)
            .build();
    }

    /** the dictation's "Listening…" colours: a muted pastel gradient drifting with the flow (Night), the placeholder grey
     *  with a light palette tint (Day) */
    private void updateHintShader() {
        if (hintGrad == null) {
            final int[] pal = glow.getDayPalette();
            final int base = (dark ? DictationGlow.nightHued(Theme.getColor(Theme.key_chat_messagePanelHint, rp)) : Theme.getColor(Theme.key_chat_messagePanelHint, rp)) | 0xFF000000;
            final int a = dark ? DictationGlow.nightTint(0xFF8FB4FF) : ColorUtils.blendARGB(pal[0], pal[4], .55f),
                b = dark ? DictationGlow.nightTint(0xFF8EE6F2) : ColorUtils.blendARGB(pal[1], pal[4], .55f),
                c = dark ? DictationGlow.nightTint(0xFFB49CFF) : ColorUtils.blendARGB(pal[2], pal[4], .55f);
            final int[] cs;
            if (dark) {
                // user 11-14: calmer — two close blues of the theme's hue (no cyan / violet carnival in a short word)
                final int blue = DictationGlow.nightTint(0xFF8FB4FF), light = DictationGlow.nightTint(0xFFA9C8FF);
                // user 11-14: a bit less bright — a lighter touch of the blues over the hint grey
                // user 11-25: a little more colour in Night (blue 40 → 58 %, light 30 → 45 %)
                cs = new int[]{ColorUtils.blendARGB(base, blue, .58f), ColorUtils.blendARGB(base, light, .45f), ColorUtils.blendARGB(base, blue, .58f), ColorUtils.blendARGB(base, light, .45f)};
            } else {
                final int hint = Theme.getColor(Theme.key_chat_messagePanelHint, rp);
                final int ha = android.graphics.Color.alpha(hint);
                cs = new int[]{a, b, c, a};
                for (int i = 0; i < 4; i++) cs[i] = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(hint | 0xFF000000, cs[i], .12f), ha);
            }
            hintGrad = new LinearGradient(0, 0, 1, 0, cs, null, Shader.TileMode.MIRROR);
            hintPaint.setShader(hintGrad);
            hintPaint.setColor(0xFFFFFFFF);
            // [VOICE-FIELD-HINT] user 11-16: "Listening…" was near-opaque white — the hint tones (the shader's colours,
            // still drifting) at 58 %, as the hint text on the glass; Night and Day
            hintBaseA = Math.round(255 * .58f);
        }
        final float w = dark ? dp(260) : dp(160);
        hintMatrix.setScale(w, 1);
        hintMatrix.postTranslate((SystemClock.uptimeMillis() % 6000L) / 6000f * 2f * w, 0);
        hintGrad.setLocalMatrix(hintMatrix);
    }

    private boolean fadesRunning() {
        final long now = SystemClock.uptimeMillis();
        for (Fade f : fades) if (now - f.startTime < TINT_MS + 20) return true;
        return false;
    }

    // ---------------------------------------------------------------- draw

    private static float approach(float cur, float target, float dt, float tau) {
        return cur + (target - cur) * (1f - (float) Math.exp(-dt / tau));
    }

    private boolean frameMovedB;
    private float drawnDim;
    private final Paint dimLayerPaint = new Paint();

    @Override
    public void draw(@NonNull Canvas canvas) { // [VOICE-FIELD-SCRIM] the whole field darkens like the chat under the scrim
        final float dim = Math.max(0f, Math.min(1f, delegate != null ? delegate.getScrimDim() : 0f));
        drawnDim = dim;
        if (delegate != null) delegate.onTextDim(dim);
        if (dim <= .002f) {
            super.draw(canvas);
            return;
        }
        final int save = canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
        super.draw(canvas);
        canvas.drawColor(android.graphics.Color.argb(Math.round(255 * dim), 0, 0, 0), android.graphics.PorterDuff.Mode.SRC_ATOP);
        canvas.restoreToCount(save);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        checkThemeColors(); // [VOICE-FIELD-WALLPAPER]
        final long now = SystemClock.uptimeMillis();
        final float dt = lastFrame == 0 ? .016f : Math.min(.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        frameNow = now;
        tintAccent = accent;
        tintText = textColor;

        visT = shown ? Math.min(1f, visT + dt / .30f) : Math.max(0f, visT - dt / .26f); // user 11-25: 170 → 260 ms (a delete read abrupt; the cancel's linger came from the late start, fixed at the tap)
        if (!shown && visT <= 0f) {
            delegate.onMicLine(Float.NaN, 0);
            lastFrame = 0;
            haveFrame = false;
            // never removed while the parent is drawing (a null child in the traversal crashed): next frame
            post(() -> {
                if (!shown && visT <= 0f) delegate.onHidden();
            });
            return;
        }
        pausedT = paused ? Math.min(1f, pausedT + dt / .32f) : Math.max(0f, pausedT - dt / .2f);
        listenT = approach(listenT, listening && shown ? 1f : 0f, dt, .14f);
        final float lvT = busy ? .55f : level; // thinking: a steady, livelier flow (as the first VTT)
        levelSmooth = approach(levelSmooth, lvT, dt, lvT > levelSmooth ? .12f : .40f);
        pressSend = approach(pressSend, pressed == 0 ? 1f : 0f, dt, .05f);
        pressPill = approach(pressPill, pressed == 1 || pressed == 4 ? 1f : 0f, dt, .05f);
        pressRevert = approach(pressRevert, pressed == 5 ? 1f : 0f, dt, .05f);
        pressField = approach(pressField, pressed == 2 ? 1f : 0f, dt, .05f);

        // ---- geometry
        final boolean editingNow0 = delegate.getEditContentHeight() >= 0;
        final float padTarget = dp(16) + (paused && (editingNow0 || !shownText.isEmpty()) && delegate.canSaveText() ? SEND_IN + 2 * SEND_R + dp(8) - dp(16) : 0);
        if (delegate.getFieldFrame(frame, paused)) {
            if (!haveFrame) {
                curL = wToL = frame.left;
                curR = wToR = frame.right;
                curB = frame.bottom;
                curPadR = wToPad = padTarget;
                wStart = 0;
            }
            // user 11-14: the sides and the send button's room change in ONE resize (one tween, one curve) — they eased
            // separately (width ~200 ms, button room 320 ms) and the text re-wrapped twice
            if (Math.abs(frame.left - wToL) > 1 || Math.abs(frame.right - wToR) > 1 || Math.abs(padTarget - wToPad) > 1) {
                wFromL = curL;
                wFromR = curR;
                wFromPad = curPadR;
                wToL = frame.left;
                wToR = frame.right;
                wToPad = padTarget;
                wStart = now;
            }
            final float wk = wStart == 0 ? 1f : Math.min(1f, (now - wStart) / (float) GROW_MS);
            final float we = 1f - (float) Math.pow(1f - wk, 3);
            curL = wFromL + (wToL - wFromL) * we;
            curR = wFromR + (wToR - wFromR) * we;
            curPadR = wFromPad + (wToPad - wFromPad) * we;
            if (wk >= 1f) {
                curL = wToL;
                curR = wToR;
                curPadR = wToPad;
            }
            // [FIELD-B-LOCK] user 11-25: the keyboard lifts the bar / send button at once, the field eased after them (~70 ms
            // behind): its bottom IS the bar's top every frame; while the bar moves the field keeps redrawing
            frameMovedB = Math.abs(frame.bottom - curB) > .5f;
            curB = frame.bottom;
        } else if (!haveFrame) {
            postInvalidateOnAnimation();
            return;
        }
        final float tsz = delegate.getTextSize();
        if (Math.abs(textPaint.getTextSize() - tsz) > .5f) {
            textPaint.setTextSize(tsz);
            hintPaint.setTextSize(tsz);
            hintLayout = null;
            layoutWidth = 0;
        }
        // user 11-14: the send button is the composer's size (40 dp, 4 dp from the edge), the field the composer's height
        final boolean editingNow = delegate.getEditContentHeight() >= 0;
        final boolean hasText = editingNow || !shownText.isEmpty();
        // user 11-14: the composer's own island — 44 dp, a full pill, the line centred; the send button 40 dp, 2 dp in
        // the button's room and the width follow the eased frame, so the text re-wraps as the field changes size (a
        // re-wrap to the final width at once made the field jump: user 11-14)
        final float pe = pausedT * pausedT * (3 - 2 * pausedT);
        final float padL = dp(16), padR = curPadR;
        // user 11-14: the text keeps its recording width when paused (the widened field's right part is the send
        // button's room anyway) — no re-wrap on pause / resume; narrower only if the paused room is really smaller
        final float tgtW = wToR - wToL - padL - wToPad;
        // user 11-14: on resume the first frames still carry the paused (wide) frame — taking it as the recording width
        // re-wrapped the text into long lines for a moment. The recording width is learnt only from a settled frame.
        final boolean settled = wStart == 0 || now - wStart >= GROW_MS;
        if (!paused && settled && now - pausedChangedAt > 250) recTextW = tgtW;
        final int wantW = (int) Math.max(dp(40), recTextW > 0 ? Math.min(recTextW, tgtW + (paused ? 0 : dp(400))) : tgtW);
        if (Math.abs(wantW - layoutWidth) > 1) {
            layoutWidth = wantW;
            hintLayout = null;
            rebuild();
        }
        if (hintLayout == null) {
            // always "Listening…" (one line: the field's height comes from it); a placeholder of its own is fitHint
            hintLayout = build(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextListening), hintPaint);
            // user 11-14: a trim that keeps only silence; less saturated than "Listening…" (the hint grey, a touch of hue)
            final int hint = Theme.getColor(Theme.key_chat_messagePanelHint, rp);
            emptyPaint.setTextSize(hintPaint.getTextSize());
            emptyPaint.setColor(dark ? ColorUtils.blendARGB(DictationGlow.nightHued(hint) | 0xFF000000, DictationGlow.nightTint(0xFF8FB4FF), .30f) : hint);
            emptyBaseA = android.graphics.Color.alpha(emptyPaint.getColor());
            emptyLayout = build(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextNoText), emptyPaint);
        }
        final float lineH = hintLayout.getHeight();
        maxTextH = lineH * MAX_LINES;
        final float padV = Math.max(dp(6), (dp(44) - lineH) / 2f);
        final float editH = delegate.getEditContentHeight();
        final float textH = editH >= 0 ? Math.max(lineH, editH) : layout != null ? layout.getHeight() : lineH;
        final float visibleH = Math.min(textH, lineH * MAX_LINES);
        final float targetH = Math.max(dp(44), visibleH + padV * 2);
        if (!haveFrame || hTo < 0) {
            curH = hFrom = hTo = targetH;
            pendH = -1;
        } else if (Math.abs(targetH - hTo) > .5f) {
            // [VOICE-FIELD-H-SETTLE] user 11-24: a trim taking 2 lines → 1 jerked the field an extra time — the target height
            // flickered through an in-between value for a frame or two (cut words gone, the layout rebuilt) and every
            // change restarted the ease from zero. A new height is taken once it has held for ~2 frames (the rebuild's
            // own sweep still drives it at once)
            if (Math.abs(targetH - pendH) > .5f) {
                pendH = targetH;
                pendAt = now;
            }
            if (rbActive || tmActive || now - pendAt >= 34) {
                hFrom = curH;
                hTo = targetH;
                hStart = rbActive ? Math.max(now, rbStart) : tmActive ? tmStart : now; // with the rebuild's sweep, not before
                hByTm = !rbActive && tmActive; // [VOICE-FIELD-H-SYNC] the trim's kept words and the edge share one curve
                pendH = -1;
            }
        } else {
            pendH = -1;
        }
        if (hTo >= 0) {
            final long gms = rbActive ? rbMs : GROW_MS;
            final float k = Math.max(0f, Math.min(1f, (now - hStart) / (float) gms));
            final float e;
            if (hByTm) { // user 11-25: the text moved on the trim's curve, the edge on its own — they drifted apart
                final float tt = (now - hStart) / 1000f;
                e = TM_CURVE.getInterpolation(Math.max(0f, Math.min(1f, (tt - TM_MOVE_DELAY) / TM_MOVE)));
                if (tt >= TM_MOVE_DELAY + TM_MOVE) hByTm = false;
            } else {
                e = rbActive ? REBUILD_CURVE.getInterpolation(k) : 1f - (float) Math.pow(1f - k, 3);
            }
            curH = hFrom + (hTo - hFrom) * e;
        }
        haveFrame = true;
        maxScroll = Math.max(0, textH - visibleH);
        if (!Float.isNaN(manualScroll) && !dragging && manualScroll >= maxScroll - dp(4)) manualScroll = Float.NaN; // back at the end: follow again
        final float targetScroll = Float.isNaN(manualScroll) ? maxScroll : Math.max(0, Math.min(maxScroll, manualScroll));
        scroll = dragging ? targetScroll : approach(scroll, targetScroll, dt, .12f);

        field.set(curL, curB - curH, curR, curB);
        final float rad = Math.min(dp(ChatInputViewsContainer.INPUT_BUBBLE_RADIUS), curH / 2f);

        // ---- enter / exit: rises a little out of the bar, scales about its bottom-left
        final float ev = visT * visT * (3 - 2 * visT);
        // [VOICE-FIELD-COVER] user 11-16: the message menu opened while recording showed under the row's islands — the
        // field and its row fade out (fast) while a menu / dialog / sheet is over the chat, and back after
        coverT = approach(coverT, shown && delegate.isCovered() ? 1f : 0f, dt, .04f);
        // user 11-25: no hiding under the message menu (it hid / popped back abruptly): the field stays, darkened like the chat
        final float alpha = shown ? ev : ev * ev;
        canvas.save();
        final float sc = (.94f + .06f * ev) * (1f - .015f * pressField);
        if (shown) {
            canvas.translate(0, dp(10) * (1f - ev));
            canvas.scale(sc, sc, field.left + dp(24), field.bottom);
        } else {
            // leaving: it folds down into the bar (height first), slightly narrower — quick, no lingering ghost
            canvas.scale(.92f + .08f * ev, .35f + .65f * ev, field.centerX(), field.bottom);
        }

        // 1. glass
        if (fieldGlass != null) {
            if (Math.abs(fieldGlassRad - rad) > .5f) {
                fieldGlassRad = rad;
                fieldGlass.setRadius(rad);
            }
            fieldGlass.setBounds((int) field.left, (int) field.top, (int) field.right, (int) field.bottom);
            fieldGlass.setAlpha((int) (255 * alpha));
            fieldGlass.draw(canvas);
        } else {
            fillPaint.setAlpha((int) ((dark ? 0xD9 : 0xEB) * alpha));
            canvas.drawRoundRect(field, rad, rad, fillPaint);
            rimPaint.setAlpha((int) ((dark ? 0x26 : 0x14) * alpha));
            canvas.drawRoundRect(field, rad, rad, rimPaint);
        }

        // 2. the listening glow (the dictation's own), fading out when paused
        // [VOICE-FIELD-STYLE] restyling in place: the dictation's "Enhancing…" sweep runs through the field
        busyT = approach(busyT, busy ? 1f : 0f, dt, .12f);
        if (rbActive || rbTail) {
            // as the first VTT: held through the sweep, then melting from ~87 % of it on, one soft 580 ms curve
            final long fadeFrom = rbStart + (long) (rbMs * .87f);
            final float k = Math.max(0f, Math.min(1f, (now - fadeFrom) / 580f));
            rbGlowT = now < fadeFrom ? Math.max(rbGlowT, Math.min(1f, rbGlowT + dt / .12f)) : Math.min(rbGlowT, 1f - APPLY_FADE.getInterpolation(k));
            if (k >= 1f) {
                rbGlowT = 0f;
                rbTail = false;
            }
        } else {
            rbGlowT = approach(rbGlowT, 0f, dt, .18f);
        }
        // user 11-14: no dip between "Enhancing…" and the rebuild (the busy glow faded before the rebuild's rose): the
        // rebuild takes the busy glow over at the same strength
        final float glowK = Math.max(listenT, .85f * Math.max(busyT, rbGlowT)) * alpha; // ×.85 as the first VTT's busy / rebuild
        // user 11-14: as the first VTT — thinking has no band (the glow alone), the rebuild's band runs the moment the
        // result lands (a slow 1.4 s busy band read as a slower wave)
        float sweep = -1f;
        // [VOICE-FIELD-RIM-STILL] Day: no band along the field while Enhance / a style runs (it read as the outline glinting)
        final boolean dayStill = !dark && listenT < .5f;
        if (dayStill) {
            rbTail = false;
        } else if (rbActive) {
            sweep = rbSweep(now); // the band IS the rebuild's front (as the first VTT)
            rbTail = true;
        } else if (rbTail) {
            sweep = 1f; // parked past the right edge while the glow fades
        }
        if (glowK > .002f) {
            // Night: the field's calmer rim / glow / saturation than the dictation's (70 % stroke, 60 % glow, 85 % saturation)
            glow.setNightTune(NIGHT_STROKE, NIGHT_GLOW, NIGHT_SATURATION);
            // [VOICE-FIELD-RIM-STILL] user 11-24: Day — during Enhance / a style the band ran bright along the outline (a glint);
            // the rim stays as it is: its bright part fades out as the enhance glow rises (listening keeps it)
            glow.dayRimK = 1f - Math.max(busyT, rbGlowT) * (1f - listenT);
            glow.draw(canvas, field, rad, glowK, sweep, levelSmooth);
        }

        // 3. text (scrolls inside the field, its top edge fading); edited in place: the edit view draws it
        // the edit view wraps at the same width as the drawn text (no re-wrap entering / leaving the edit)
        delegate.onTextArea(field.left + padL, field.top + padV, Math.min(field.right - padR, field.left + padL + layoutWidth), field.bottom - padV);
        // [VOICE-FIELD-SAVE] the checkbox's state (drawn in 4.), here: the text follows it
        final boolean canSave = delegate.canSaveText();
        final boolean saveOn = delegate.isSaveText();
        sendT = approach(sendT, paused && hasText && canSave ? 1f : 0f, dt, .06f);
        checkT = approach(checkT, saveOn ? 1f : 0f, dt, .05f);
        // user 12-15: unchecked, the whole recognised text at 35 % (it won't go with the voice); the edit view too
        final float textA = 1f - (1f - SAVE_OFF_TEXT_A) * Math.min(1f, sendT) * (1f - checkT * checkT * (3 - 2 * checkT));
        delegate.onTextAlpha(textA);
        if (!editingNow && !previewTextHidden) {
        final int saveOffLayer = textA < .995f
                ? canvas.saveLayerAlpha(field.left, field.top, field.right, field.bottom, (int) (255 * textA), Canvas.ALL_SAVE_FLAG)
                : -1;
        canvas.save();
        canvas.clipRect(field.left, field.top + dp(2), field.right, field.bottom - dp(2));
        final float below = maxScroll - scroll; // scrolled up by hand: lines hidden under the bottom edge
        final boolean fadeTop = scroll > 1 || below > 1;
        int sc2 = -1;
        if (fadeTop) sc2 = canvas.saveLayer(field.left, field.top, field.right, field.bottom, null);
        // the text hangs from the field's top: as the field grows the lines rise with its edge and the new one is
        // uncovered at the bottom (anchored to the bottom, every new line made the old ones jump up a line)
        final float tx = field.left + padL, ty = field.top + padV - scroll;
        rbLastTx = tx;
        rbLastTy = ty;
        rbLastScroll = scroll;
        rbLastVisH = visibleH;
        final float crossK = oldLayout != null ? Math.min(1f, (now - crossStart) / (float) CROSS_MS) : 1f;
        if (oldLayout != null && crossK >= 1f) {
            oldLayout = null;
            oldOnTop = false;
        }
        final boolean sequentialCross = oldLayout != null && !oldOnTop;
        if (sequentialCross && crossK < .5f) {
            final float outA = alpha * (1f - crossK * 2f);
            if (outA > .005f) {
                final int oldSave = canvas.saveLayerAlpha(field.left, field.top, field.right, field.bottom, (int) (255 * outA), Canvas.ALL_SAVE_FLAG);
                canvas.translate(tx, field.top + padV - Math.max(0, oldLayout.getHeight() - lineH * MAX_LINES));
                textPaint.setAlpha(255);
                oldLayout.draw(canvas);
                canvas.restoreToCount(oldSave);
            }
        }
        if (layout != null && tmActive) {
            // [VOICE-FIELD-H-SYNC] the words glide to where they END (the field's final top), as the edge does
            tmDraw(canvas, now, tx, hTo >= 0 ? curB - hTo + padV - targetScroll : ty, alpha);
        } else if (layout != null && rbActive) {
            rbDraw(canvas, now, tx, ty, alpha, field.top + padV, visibleH);
        } else if (layout != null && (!sequentialCross || crossK >= .5f)) {
            final float inA = sequentialCross ? alpha * Math.min(1f, (crossK - .5f) * 2f) : alpha;
            if (inA > .005f) {
                final int inSave = sequentialCross && inA < alpha
                        ? canvas.saveLayerAlpha(field.left, field.top, field.right, field.bottom, (int) (255 * inA), Canvas.ALL_SAVE_FLAG)
                        : canvas.save();
                canvas.translate(tx, ty);
                shimmerOn(now);
                cutBgT = cutRects.isEmpty() ? 0f : approach(cutBgT, cutBgOn ? 1f : 0f, dt, .10f);
                if (!cutRects.isEmpty()) {
                    cutPaint.setColor(highlight);
                    cutPaint.setAlpha((int) (android.graphics.Color.alpha(highlight) * inA * cutBgT));
                    for (RectF r : cutRects) canvas.drawRoundRect(r, CUT_R, CUT_R, cutPaint);
                }
                textPaint.setAlpha(sequentialCross ? 255 : (int) (255 * alpha));
                layout.draw(canvas);
                if (oldLayout != null && oldOnTop && oldLayout.getText().length() == layout.getText().length()) {
                    final float settle = crossK * crossK * (3 - 2 * crossK);
                    textPaint.setAlpha((int) (255 * alpha * (1f - settle)));
                    oldLayout.draw(canvas); // same glyphs, the old colours over the new ones, fading
                    textPaint.setAlpha((int) (255 * alpha));
                }
                shimmerOff();
                canvas.restoreToCount(inSave);
            }
        } else if (layout == null) {
            // listening: "Listening…"; paused with nothing left (a trim kept only silence): "No text recognized", as pale
            updateHintShader();
            // "Listening…" / "Downloading models… 20 / 30 MB": one AnimatedTextDrawable so transitions cascade
            if (pausedT < 1f) {
                if (fitHint == null) {
                    fitHint = new org.telegram.ui.Dictation.FitHintText(this, hintPaint.getTextSize());
                    fitHint.setText(placeholder != null ? placeholder : org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextListening), false);
                }
                fitHint.shown();
                fitHint.draw(canvas, tx + dp(4), tx + layoutWidth, field.top + padV + lineH / 2f, hintPaint.getTextSize(),
                    hintPaint.getColor() | 0xFF000000, hintPaint.getShader(), (int) (hintBaseA * alpha * (1f - pausedT)));
            }
            if (pausedT > 0f && emptyLayout != null) {
                emptyPaint.setAlpha((int) (emptyBaseA * alpha * pausedT * (dark ? .8f : 1f)));
                canvas.save();
                canvas.translate(tx + dp(4), field.top + padV);
                emptyLayout.draw(canvas);
                canvas.restore();
            }
        }
        textPaint.setAlpha(255);
        // caret while listening: at the text's end (before "Listening…")
        if (listenT > .01f && layout != null) { // user 11-14: no caret before the text starts (just "Listening…")
            final float blink = .5f + .5f * (float) Math.cos((now - shownAt) / 530f * Math.PI);
            final float ca = Math.min(1f, blink * 1.6f) * listenT * alpha;
            float cx, cTop, cBot;
            if (layout != null) {
                final int last = layout.getLineCount() - 1;
                cx = tx + layout.getLineRight(last) + dp(2);
                cTop = ty + layout.getLineTop(last) + dp(2);
                cBot = ty + layout.getLineBottom(last) - dp(2);
                if (cx > field.right - dp(10)) cx = field.right - dp(10);
            } else {
                cx = tx + dp(1);
                cTop = field.bottom - padV - lineH + dp(2);
                cBot = field.bottom - padV - dp(2);
            }
            caretPaint.setAlpha((int) (255 * ca));
            canvas.drawRoundRect(cx, cTop, cx + dpf2(2f), cBot, dp(1), dp(1), caretPaint);
        }
        if (fadeTop) {
            if (fadeShader == null) {
                fadeShader = new LinearGradient(0, 0, 0, 1, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP);
                fadePaint.setShader(fadeShader);
            }
            final float fh = dp(18);
            fadeMatrix.setScale(1, fh);
            fadeMatrix.postTranslate(0, field.top + dp(2));
            fadeShader.setLocalMatrix(fadeMatrix);
            if (scroll > 1) {
                fadePaint.setAlpha((int) (255 * Math.min(1f, scroll / dp(8))));
                canvas.drawRect(field.left, field.top, field.right, field.top + dp(2) + fh, fadePaint);
            }
            if (below > 1) { // user 11-13: the bottom edge dissolves too while scrolled up, no hard cut
                fadeMatrix.setScale(1, -fh);
                fadeMatrix.postTranslate(0, field.bottom - dp(2));
                fadeShader.setLocalMatrix(fadeMatrix);
                fadePaint.setAlpha((int) (255 * Math.min(1f, below / dp(8))));
                canvas.drawRect(field.left, field.bottom - dp(2) - fh, field.right, field.bottom, fadePaint);
            }
            canvas.restoreToCount(sc2);
        }
        canvas.restore();
        if (saveOffLayer >= 0) canvas.restoreToCount(saveOffLayer);
        }
        if (rbDust.isAlive()) {
            rbDust.draw(canvas, alpha);
        }

        // the busy look of the send button: in with "Enhancing…", out on the rebuild's clock
        if (rbActive && rbFromBusy) {
            final float tt = (now - rbStart) / 1000f;
            sendBusyV = 1f - Math.max(0f, Math.min(1f, (tt - rbTextStart) / Math.max(.12f, rbTextEnd - rbTextStart)));
        } else {
            if (busy && sendBusyV < .01f) spinStart = now;
            sendBusyV = approach(sendBusyV, busy ? 1f : 0f, dt, .09f);
        }
        // 4. [VOICE-FIELD-SAVE] paused: a round checkbox in the field's bottom-right corner, where the send-as-text button was
        // (gone when no text is left) — on: the voice is sent with this text as its transcription. Send (the text alone)
        // is the pill beside Enhance now.
        if (pausedT > 0f && sendT > .01f) {
            final float pt0 = Math.min(pausedT, sendT);
            final float pt = pt0 * pt0 * (3 - 2 * pt0);
            // the checkbox is the old send button's circle (38 dp, 3 dp inside the field's bottom corner)
            final float r = SEND_R, cr = r;
            // at the field's bottom corner: it stays by the last line as the text grows
            final float cx = field.right - SEND_IN - r, cy = field.bottom - SEND_IN - r;
            send.set(cx - r, cy - r, cx + r, cy + r);
            final float s = (.6f + .4f * pt) * (1f - .08f * pressSend);
            canvas.save();
            canvas.scale(s, s, cx, cy);
            final float bv = sendBusyV;
            final float ce = checkT * checkT * (3 - 2 * checkT);
            final float ca = pt * alpha * (1f - bv);
            if (ce < 1f) { // off: its outline stays (it is still there)
                // user 12-15: off reads as off — a thin, subtle grey ring (the panel's hint grey at half: the hint paint's
                // own alpha is faded out with "Listening…"), as CheckBoxBase's unchecked ring (1.2 dp), not the send
                // colour's thick one
                checkRing.setStyle(Paint.Style.STROKE);
                checkRing.setStrokeWidth(dpf2(1.2f));
                checkRing.setColor(checkOffColor);
                checkRing.setAlpha((int) (255 * CHECK_OFF_RING_A * ca * (1f - ce)));
                canvas.drawCircle(cx, cy, cr - dpf2(.6f), checkRing);
            }
            if (ce > 0f) { // on: the send colour, a white ✓ drawn in
                sendPaint.setAlpha((int) (255 * ca * ce));
                canvas.drawCircle(cx, cy, cr * (.5f + .5f * ce), sendPaint);
                if (checkPath.isEmpty()) {
                    checkPath.moveTo(-dpf2(4.6f), dpf2(.4f));
                    checkPath.lineTo(-dpf2(1.5f), dpf2(3.4f));
                    checkPath.lineTo(dpf2(4.8f), -dpf2(3.1f));
                    checkMeasure.setPath(checkPath, false);
                    checkMark.setStyle(Paint.Style.STROKE);
                    checkMark.setStrokeWidth(dpf2(1.9f));
                    checkMark.setStrokeCap(Paint.Cap.ROUND);
                    checkMark.setStrokeJoin(Paint.Join.ROUND);
                    checkMark.setColor(0xFFFFFFFF);
                }
                checkDrawn.rewind();
                checkMeasure.getSegment(0, checkMeasure.getLength() * Math.max(0f, Math.min(1f, (checkT - .3f) / .7f)), checkDrawn, true);
                checkMark.setAlpha((int) (255 * ca));
                canvas.save();
                canvas.translate(cx, cy);
                canvas.scale(1.45f, 1.45f);
                canvas.drawPath(checkDrawn, checkMark);
                canvas.restore();
            }
            // [VOICE-FIELD-STYLE] thinking: the first VTT's gem (the glow's palette flowing) + a spinner in the checkbox's
            // place; back to the checkbox while the rebuild's front crosses the text
            if (bv > .01f) {
                drawGem(canvas, cx, cy, r, bv * pt * alpha, now);
                drawSpinner(canvas, cx, cy, bv * pt * alpha, bv, now);
            }
            canvas.restore();
        } else {
            send.setEmpty();
        }
        canvas.restore();

        // 5. paused: "✦ Enhance" above the field (a liquid drop growing out of the field's corner, as the dictation's)
        if (pausedT > 0f) delegate.onMicLine(field.top - dp(8) - dp(18), pe);
        else delegate.onMicLine(Float.NaN, 0);
        // [VF-MIC-LEAVE] user 11-25: on a delete / cancel from pause the "1" / mic pills dropped to their home line at once
        // (over a multi-line field: a long fall) — they stay on the line and fade with the field's fold
        delegate.onMicFade(shown ? 1f : ev * ev);
        pillMorph = false; // [PILL-MORPH] set by drawPill for this frame
        if (pausedT > 0f && hasText && !pillHidden && delegate.hasEnhance()) {
            drawPill(canvas, alpha * pillAlpha); // [MENU-FROM-ANCHOR] fades into the styles menu growing out of it
            drawRevert(canvas, alpha);
        } else {
            pill.setEmpty();
        }
        // [VOICE-FIELD-LANG] listening: the language pill above the field; paused: beside Enhance (above it if no room)
        langT = approach(langT, shown && delegate.hasLanguagePill() ? 1f : 0f, dt, .10f);
        pressLang = approach(pressLang, pressed == 6 ? 1f : 0f, dt, .05f);
        pressGear = approach(pressGear, pressed == 7 ? 1f : 0f, dt, .05f);
        pressSendText = approach(pressSendText, pressed == 8 ? 1f : 0f, dt, .05f);
        if (langT > .01f) {
            drawLangPill(canvas, alpha * langT, dt, hasText);
            org.telegram.ui.Dictation.DictationOverlay.drawDetectedPill(canvas, detected, field.left + dp(2), field.top - dp(8) - dp(36) - dp(8), labelPaint.getColor(), dark, alpha * langT);
        } else {
            langRect.setEmpty();
            gearRect.setEmpty();
            sendTextRect.setEmpty();
            sendTextT = 0f;
        }

        final boolean animating = visT < 1f || !shown || listenT > .01f || pausedT > 0f && pausedT < 1f || fadesRunning() || oldLayout != null
            || Math.abs(sendT - (paused && hasText && canSave ? 1f : 0f)) > .01f || Math.abs(checkT - (saveOn ? 1f : 0f)) > .01f || editingNow || busyT > .01f || rbActive || rbTail || tmActive || rbGlowT > .01f || sendBusyV > .01f || rbDust.isAlive()
            || !cutRects.isEmpty() && Math.abs(cutBgT - (cutBgOn ? 1f : 0f)) > .01f
            || Math.abs(langT - (shown && delegate.hasLanguagePill() ? 1f : 0f)) > .01f || pressLang > .01f || pressGear > .01f || pressSendText > .01f
            || langT > .01f && Math.abs(sendTextT - (hasText ? 1f : 0f)) > .01f
            || Math.abs(coverT - (shown && delegate.isCovered() ? 1f : 0f)) > .01f // [VOICE-FIELD-COVER]
            || frameMovedB
            || Math.abs(drawnDim - delegate.getScrimDim()) > .002f || drawnDim > 0f && delegate.isCovered() // [VOICE-FIELD-SCRIM]
            || Math.abs(curH - targetH) > .5f || Math.abs(scroll - targetScroll) > .5f || Math.abs(curL - frame.left) > .5f
            || Math.abs(curR - frame.right) > .5f || Math.abs(curB - frame.bottom) > .5f || pressSend > .01f || pressPill > .01f || pressField > .01f || pressed >= 0;
        if (animating) {
            postInvalidateOnAnimation();
        } else {
            lastFrame = 0;
            // the frame can still move with the composer (keyboard, preview islands): check now and then
            postInvalidateDelayed(120);
        }
    }

    /** the Enhance pill's full width */
    private float enhanceWidth() {
        return enhanceWidth(busy);
    }

    private float enhanceWidth(boolean busy) {
        // user 11-14: "✦ Enhance | ⌃" from the start (the ⌃ opens the styles menu), as the dictation's island
        return dp(12) + dp(24) + dp(6) + labelPaint.measureText(busy ? org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextEnhancing) : org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextEnhance)) + dp(12) + dp(1) + dp(8) + dp(14) + dp(10);
    }

    private void drawPill(Canvas canvas, float alpha) {
        final float v = pausedT;
        final float h = dp(36);
        final String label = busy ? org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextEnhancing) : org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextEnhance);
        final float w = enhanceWidth();
        // user 11-14: Enhance comes to the right of the language pill (which stays put), above it if the row doesn't fit
        // beside the risen mic
        float left = field.left + dp(2), bottom = field.top - dp(8);
        if (delegate.hasLanguagePill()) {
            // user 11-17: Enhance takes the row right after ⚙ (the language pill hides once paused) whenever it fits as
            // it is now (↶ only while offered); else the row above. A change of fit glides there instead of jumping.
            final float rowLeft = left + GEAR_W + dp(8);
            // [SEND-PILL-STAYS] Send stays beside Enhance once paused: the row must take it too
            final float need = enhanceWidth() + (revertShown && !busy ? dp(6) + dp(36) : 0) + dp(8) + sendPillWidth();
            final boolean row = rowLeft + need <= field.right - dp(56);
            final float tLeft = row ? rowLeft : left, tDy = row ? 0 : h + dp(8);
            if (Float.isNaN(enhLeft)) {
                enhLeft = tLeft;
                enhDy = tDy;
            } else if (!paused) {
                // [ENH-LEAVE-IN-PLACE] user 11-25: on resume the field narrows (the pause pills come back) and Enhance glided
                // off to the left: leaving, it stays where it is
            } else {
                enhLeft = approach(enhLeft, tLeft, .016f, .07f);
                enhDy = approach(enhDy, tDy, .016f, .07f);
                if (Math.abs(enhLeft - tLeft) > .5f || Math.abs(enhDy - tDy) > .5f) postInvalidateOnAnimation();
            }
            if (pausedT < .01f) enhLeft = Float.NaN; // placed fresh on the next pause
            left = Float.isNaN(enhLeft) ? tLeft : enhLeft;
            bottom -= Float.isNaN(enhLeft) ? tDy : enhDy;
        }
        pill.set(left, bottom - h, left + w, bottom);
        // [PILL-MORPH] user 11-25: Enhance and the language pill share the row's spot — one glass that changes its width,
        // only the content cross-fades (two islands fading out / in read as blinks)
        if (delegate.hasLanguagePill() && !langHidden && !langMenuUp && Math.abs(pill.left - (field.left + dp(2) + GEAR_W + dp(8))) < 1f
            && Math.abs(bottom - (field.top - dp(8))) < 1f) {
            pillMorph = true;
            final float k = v * v * (3f - 2f * v);
            morphRect.set(pill.left, pill.top, pill.left + langWidth() + (w - langWidth()) * k, pill.bottom);
            final float s0 = 1f - .04f * pressPill;
            canvas.save();
            canvas.scale(s0, s0, pill.left + dp(18), pill.bottom);
            drawIsland(canvas, pillGlass != null ? pillGlass : (pillGlass = delegate.createGlass(this)), morphRect, alpha);
            final float ca = Math.max(0f, Math.min(1f, (v - .35f) / .55f));
            if (ca > 0f) {
                canvas.save();
                morphClip.rewind();
                morphClip.addRoundRect(morphRect, morphRect.height() / 2f, morphRect.height() / 2f, android.graphics.Path.Direction.CW);
                canvas.clipPath(morphClip);
                drawEnhanceContent(canvas, label, alpha * ca * ca * (3f - 2f * ca));
                canvas.restore();
            }
            canvas.restore();
            return;
        }
        final float ew = 1f - (float) Math.pow(1f - v, 3);
        final float eh = Math.min(1f, v / .55f);
        float hh = h * (.62f + .38f * (1f - (1f - eh) * (1f - eh)) + .07f * (float) Math.sin(Math.PI * Math.min(1f, v / .8f)) * (1f - v));
        float ww = Math.max(hh, h * .62f + (pill.width() - h * .62f) * ew);
        float glassA = Math.min(1f, v * 3f) * alpha;
        float contentA = Math.max(0f, Math.min(1f, (v - .62f) / .38f)) * alpha;
        if (!paused) { // [ENH-LEAVE-IN-PLACE] leaving: full size, fading with a light shrink about its centre (the language
            // pill comes in at the same place) — it used to fold into its left end
            hh = h;
            ww = pill.width();
            final float k = v * v * (3f - 2f * v);
            glassA = k * alpha;
            contentA = k * alpha;
            final float sh = .9f + .1f * k;
            final float cxp = pill.centerX(), cyp = pill.centerY();
            ww *= sh;
            hh *= sh;
            tmp.set(cxp - ww / 2f, cyp - hh / 2f, cxp + ww / 2f, cyp + hh / 2f);
        } else {
            tmp.set(pill.left, pill.bottom - hh, pill.left + ww, pill.bottom);
        }
        final float s = 1f - .04f * pressPill;
        canvas.save();
        canvas.scale(s, s, pill.left + dp(18), pill.bottom);
        final float rad = tmp.height() / 2f;
        if (pillGlass != null) {
            if (Math.abs(pillGlassRad - rad) > .5f) {
                pillGlassRad = rad;
                pillGlass.setRadius(rad);
            }
            pillGlass.setBounds((int) tmp.left, (int) tmp.top, (int) tmp.right, (int) tmp.bottom);
            pillGlass.setAlpha((int) (255 * glassA));
            pillGlass.draw(canvas);
        } else {
            fillPaint.setAlpha((int) ((dark ? 0xD9 : 0xEB) * glassA));
            canvas.drawRoundRect(tmp, rad, rad, fillPaint);
            rimPaint.setAlpha((int) ((dark ? 0x26 : 0x14) * glassA));
            canvas.drawRoundRect(tmp, rad, rad, rimPaint);
        }
        if (contentA > 0f) drawEnhanceContent(canvas, label, contentA);
        canvas.restore();
    }

    private boolean pillMorph;
    private final RectF morphRect = new RectF();
    private final android.graphics.Path morphClip = new android.graphics.Path();

    private void drawEnhanceContent(Canvas canvas, String label, float contentA) {
        final float cy = pill.centerY();
        float x = pill.left + dp(12);
        aiIcon.setBounds((int) x, (int) (cy - dp(12)), (int) x + dp(24), (int) (cy + dp(12)));
        aiIcon.setAlpha((int) (255 * contentA));
        aiIcon.draw(canvas);
        x += dp(24) + dp(6);
        final int la = labelPaint.getAlpha();
        labelPaint.setAlpha((int) (255 * contentA));
        final Paint.FontMetrics fm = labelPaint.getFontMetrics();
        canvas.drawText(label, x, cy - (fm.ascent + fm.descent) / 2f, labelPaint);
        labelPaint.setAlpha(la);
        drawChevronPart(canvas, pill, contentA);
    }

    private final android.graphics.Path chevronPath = new android.graphics.Path();
    private final Paint chevronPaint = new Paint(Paint.ANTI_ALIAS_FLAG), dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float chevronX; // the ⌃ part starts here (hit test)

    /** the divider + ⌃ at the pill's right end (the dictation island's look) */
    private void drawChevronPart(Canvas canvas, RectF p, float a) {
        if (chevronPath.isEmpty()) {
            chevronPath.moveTo(-dpf2(3.8f), dpf2(1.9f));
            chevronPath.lineTo(0, -dpf2(1.9f));
            chevronPath.lineTo(dpf2(3.8f), dpf2(1.9f));
            chevronPaint.setStyle(Paint.Style.STROKE);
            chevronPaint.setStrokeWidth(dpf2(1.75f));
            chevronPaint.setStrokeCap(Paint.Cap.ROUND);
            chevronPaint.setStrokeJoin(Paint.Join.ROUND);
        }
        final float dx = p.right - dp(10) - dp(14) - dp(8) - dp(1);
        chevronX = dx;
        dividerPaint.setColor(Theme.multAlpha(labelPaint.getColor(), .14f * a));
        canvas.drawRect(dx, p.centerY() - dp(10), dx + dp(1), p.centerY() + dp(10), dividerPaint);
        chevronPaint.setColor(labelPaint.getColor());
        chevronPaint.setAlpha((int) (255 * a));
        canvas.save();
        canvas.translate(p.right - dp(10) - dp(7), p.centerY());
        canvas.drawPath(chevronPath, chevronPaint);
        canvas.restore();
    }

    private boolean pillHidden;
    private float enhLeft = Float.NaN, enhDy;

    private float sendPillWidth() {
        return dp(12) + dp(22) + dp(8) + labelPaint.measureText(org.telegram.messenger.LocaleController.getString(R.string.Send)) + dp(16);
    }

    // ---- [VOICE-FIELD-LANG] "(⚙) (🌐 English ⌃) (💬 Send)": a round settings button, the language pill and Send (the
    // text as a message), each its own glass island; paused: "(⚙) (✦ Enhance ⌃) (↶) (💬 Send)"
    private final String DETECTING = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextDetecting);
    private String languageName, placeholder;
    private org.telegram.ui.Dictation.FitHintText fitHint;
    // [ASR-VARIANTS] the name without its variant ("Узбекский (кириллица)" → "Узбекский"), and the one drawn: the short one
    // when the full one and Send don't fit in the field's width
    private String languageShort, languageShown;
    private float langT, pressLang, pressGear, pressSendText, sendTextT, langLabelW, languageKnownT;
    private boolean langHidden;
    private final RectF langRect = new RectF(), gearRect = new RectF(), sendTextRect = new RectF();
    private Drawable globeIcon, gearIcon, sendTextIcon;
    private final int GEAR_W = dp(36);
    private LinearGradient detectGlint, detectHue;
    private final Matrix detectHueM = new Matrix();
    private final TextPaint detectHuePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix detectM = new Matrix();
    private final TextPaint detectGlintPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private BlurredBackgroundDrawable langGlass, gearGlass, sendTextGlass;

    private String[] detected; // debugging: tinylid's last verdict, a pill above the row of ⚙ and the language

    public void setDetected(String[] lines) {
        detected = lines;
        invalidate();
    }

    /** the language heard, or null: "Detecting…" */
    public void setLanguage(CharSequence name) {
        languageName = name == null ? null : name.toString();
        final int v = languageName != null && languageName.endsWith(")") ? languageName.lastIndexOf(" (") : -1;
        languageShort = v > 0 ? languageName.substring(0, v) : null;
        languageShown = languageName;
        invalidate();
    }

    /** "Listening…", or a placeholder of its own ("Downloading model… 20 / 30 MB"); null = "Listening…" */
    public void setPlaceholder(String text) {
        if (java.util.Objects.equals(text, placeholder)) return;
        placeholder = text;
        final String shownText = text != null ? text : org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextListening);
        if (fitHint == null) {
            fitHint = new org.telegram.ui.Dictation.FitHintText(this, hintPaint.getTextSize());
            fitHint.setText(shownText, false);
        } else {
            fitHint.setText(shownText, true);
        }
        invalidate();
    }

    public void getLanguagePillRect(RectF out) {
        out.set(langRect);
    }

    public void setLanguagePillHidden(boolean hidden) {
        langHidden = hidden;
        invalidate();
    }

    private float langWidth() {
        final float lw = langLabelW > 0 ? langLabelW : labelPaint.measureText(languageShown != null ? languageShown : DETECTING);
        return dp(12) + dp(18) + dp(6) + lw + dp(8) + dp(8) + dp(13);
    }

    private void drawLangPill(Canvas canvas, float a, float dt, boolean hasText) {
        languageKnownT = approach(languageKnownT, languageName != null ? 1f : 0f, dt, .09f);
        languageShown = languageName;
        if (languageShort != null) { // [ASR-VARIANTS] the variant goes when the pill and Send don't fit beside ⚙
            final float room = field.right - (field.left + dp(2) + GEAR_W + dp(8))
                - (!paused && hasText ? dp(8) + dp(12) + dp(22) + dp(8) + labelPaint.measureText(org.telegram.messenger.LocaleController.getString(R.string.Send)) + dp(16) : 0);
            if (dp(12) + dp(18) + dp(6) + labelPaint.measureText(languageName) + dp(8) + dp(8) + dp(13) > room) languageShown = languageShort;
        }
        final String label = languageShown != null ? languageShown : DETECTING;
        final float lw = labelPaint.measureText(label);
        langLabelW = langLabelW <= 0 ? lw : approach(langLabelW, lw, dt, .11f);
        final float h = dp(36);
        final float bottom = field.top - dp(8);
        final float e = langT * langT * (3 - 2 * langT);
        final int fg = labelPaint.getColor();
        // (⚙)
        final float gl = field.left + dp(2);
        gearRect.set(gl, bottom - h, gl + GEAR_W, bottom);
        if (gearGlass == null) gearGlass = delegate.createGlass(this);
        canvas.save();
        canvas.translate(0, dp(6) * (1f - e));
        float sc = (.9f + .1f * e) * (1f - .06f * pressGear);
        canvas.scale(sc, sc, gearRect.centerX(), gearRect.centerY());
        drawIsland(canvas, gearGlass, gearRect, a);
        if (gearIcon == null) gearIcon = getContext().getResources().getDrawable(R.drawable.msg_settings).mutate();
        gearIcon.setColorFilter(new PorterDuffColorFilter(fg, PorterDuff.Mode.SRC_IN));
        gearIcon.setAlpha((int) (255 * a));
        final int gx = (int) gearRect.centerX(), gy = (int) gearRect.centerY();
        final int gs = dp(18.5f); // user 11-16: the gear a touch smaller in its island (was 22 dp)
        gearIcon.setBounds(Math.round(gx - gs / 2f), Math.round(gy - gs / 2f), Math.round(gx - gs / 2f) + gs, Math.round(gy - gs / 2f) + gs);
        // [VTT-GEAR-WEIGHT] user 11-24: the 24 dp bitmap shrunk to 18.5 dp read thinner than its neighbours — ~0.1 dp bolder
        // outline: the glyph drawn shifted by ±0.05 dp on each axis (a tiny dilation), no size change
        final float gd = org.telegram.messenger.AndroidUtilities.dpf2(0.05f);
        for (int gi = 0; gi < 4; gi++) {
            canvas.save();
            canvas.translate(gi == 0 ? -gd : gi == 1 ? gd : 0, gi == 2 ? -gd : gi == 3 ? gd : 0);
            gearIcon.draw(canvas);
            canvas.restore();
        }
        canvas.restore();
        // (🌐 English ⌃)
        final float left = gearRect.right + dp(8);
        final float langRight = left + langWidth(); // Send's anchor: langRect itself is emptied below once paused
        langRect.set(left, bottom - h, langRight, bottom);
        // [SEND-PILL-PLACE] user 11-25: Send's place from the language pill's own geometry, even while that pill is still
        // hidden (on resume it rose at ⚙ and jumped right as the language pill came in)
        // [PILL-MORPH] while the shared pill changes its width Send rides its right edge (it overlapped the wider Enhance)
        final float sendAfter = langHidden ? gearRect.right : pillMorph ? Math.max(langRight, morphRect.right) : langRight;
        // user 11-17: paused (done) — the language pill goes, Enhance takes the row after ⚙
        final float lv = Math.max(0f, 1f - pausedT * 2f);
        if (lv < .01f && !langHidden) langRect.setEmpty();
        if (pillMorph && !langHidden) { // [PILL-MORPH] the shared glass is drawn by Enhance; only the language content here
            final float lc = Math.max(0f, 1f - pausedT / .5f);
            if (lc > 0f) {
                canvas.save();
                canvas.clipPath(morphClip);
                drawLangContent(canvas, langRect, a * lc * lc * (3f - 2f * lc));
                canvas.restore();
            }
        } else if (!langHidden && lv >= .01f) {
            final float a0 = a;
            a *= lv;
            if (langGlass == null) langGlass = delegate.createGlass(this);
            canvas.save();
            canvas.translate(0, dp(6) * (1f - e));
            sc = (.9f + .1f * e) * (1f - .04f * pressLang);
            canvas.scale(sc, sc, langRect.left + dp(18), langRect.bottom);
            // [MENU-ONE-GLASS] while its menu is up the menu draws this pill (glass + content) as its own first state
            if (!langMenuUp) {
                drawIsland(canvas, langGlass, langRect, a);
                drawLangContent(canvas, langRect, a);
            }
            canvas.restore();
            a = a0;
        }
        // (💬 Send): some text — it goes as a message right away. [SEND-PILL-STAYS] It stays once the recording is paused,
        // right of Enhance (and its ↶): the field's own button is the transcription checkbox now
        sendTextT = approach(sendTextT, hasText ? 1f : 0f, dt, .06f); // user 11-25: a little quicker
        if (sendTextT > .01f && !previewSendHidden) {
            final String send = org.telegram.messenger.LocaleController.getString(R.string.Send);
            // anchored to the pill's place, not langRect: emptied mid-pause, it threw the still fading Send to the
            // screen's left edge, over ⚙ (both flickered)
            float sl = sendAfter + dp(8), sb = bottom;
            if (pausedT > 0f) {
                if (!pill.isEmpty()) {
                    sendPausedL = pill.right + (dp(6) + dp(36)) * revertT + dp(8);
                    sendPausedB = pill.bottom;
                } else if (!pillHidden || Float.isNaN(sendPausedL)) { // no Enhance (secret chats): right after ⚙
                    sendPausedL = gearRect.right + dp(8);
                    sendPausedB = bottom;
                }
                final float pk = pausedT * pausedT * (3f - 2f * pausedT);
                sl += (sendPausedL - sl) * pk;
                sb += (sendPausedB - sb) * pk;
            } else {
                sendPausedL = Float.NaN;
            }
            sendTextRect.set(sl, sb - h, sl + sendPillWidth(), sb);
            if (sendTextGlass == null) sendTextGlass = delegate.createGlass(this);
            final float se = sendTextT * sendTextT * (3 - 2 * sendTextT), sa = a * sendTextT;
            canvas.save();
            sc = (.6f + .4f * se) * (1f - .04f * pressSendText); // user 11-25: scales in / out more
            canvas.scale(sc, sc, sendTextRect.left, sendTextRect.centerY());
            drawIsland(canvas, sendTextGlass, sendTextRect, sa);
            if (sendTextIcon == null) sendTextIcon = getContext().getResources().getDrawable(R.drawable.voice_field_send_text).mutate();
            sendTextIcon.setColorFilter(new PorterDuffColorFilter(fg, PorterDuff.Mode.SRC_IN));
            sendTextIcon.setAlpha((int) (255 * sa));
            final int ix = (int) (sendTextRect.left + dp(12)), iy = (int) (sendTextRect.centerY() - dp(11));
            sendTextIcon.setBounds(ix, iy, ix + dp(22), iy + dp(22));
            sendTextIcon.draw(canvas);
            final int la = labelPaint.getAlpha();
            labelPaint.setAlpha((int) (255 * sa));
            final Paint.FontMetrics fm = labelPaint.getFontMetrics();
            canvas.drawText(send, sendTextRect.left + dp(12) + dp(22) + dp(8), sendTextRect.centerY() - (fm.ascent + fm.descent) / 2f, labelPaint);
            labelPaint.setAlpha(la);
            canvas.restore();
        } else if (!previewSendHidden) {
            sendTextRect.setEmpty();
        }
    }

    private float sendPausedL = Float.NaN, sendPausedB;

    /** a glass island (or the plain fill without glass) */
    private void drawIsland(Canvas canvas, BlurredBackgroundDrawable glass, RectF r, float a) {
        final float rad = r.height() / 2f;
        if (glass != null) {
            glass.setRadius(rad);
            glass.setBounds((int) r.left, (int) r.top, (int) r.right, (int) r.bottom);
            glass.setAlpha((int) (255 * a));
            glass.draw(canvas);
        } else {
            fillPaint.setAlpha((int) ((dark ? 0xD9 : 0xEB) * a));
            canvas.drawRoundRect(r, rad, rad, fillPaint);
        }
    }

    private void drawLangContent(Canvas canvas, RectF r, float a) {
        if (globeIcon == null) {
            globeIcon = getContext().getResources().getDrawable(R.drawable.msg_language).mutate();
        }
        final int fg = labelPaint.getColor();
        final float cy = r.centerY();
        globeIcon.setColorFilter(new PorterDuffColorFilter(fg, PorterDuff.Mode.SRC_IN));
        globeIcon.setAlpha((int) (255 * a));
        final int gl = (int) (r.left + dp(12)), gt = (int) (cy - dp(9));
        globeIcon.setBounds(gl, gt, gl + dp(18), gt + dp(18));
        globeIcon.draw(canvas);
        final float mainR = r.right;
        final float chevCx = mainR - dp(13) - dp(4);
        canvas.save();
        canvas.clipRect(r.left, r.top, chevCx - dp(8), r.bottom);
        final int la = labelPaint.getAlpha();
        final float tx0 = r.left + dp(12) + dp(18) + dp(6);
        // user 11-14: "Detecting…" isn't just faded — a soft light glint runs through it now and then
        final boolean glint = languageName == null && languageKnownT < .99f;
        if (glint) {
            if (detectGlint == null) {
                detectGlint = new LinearGradient(0, 0, 1, 0, new int[]{0x00FFFFFF, 0xFFFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
                detectGlintPaint.setTypeface(labelPaint.getTypeface());
            }
            detectGlintPaint.setTextSize(labelPaint.getTextSize());
            final float w = labelPaint.measureText(DETECTING), band = dp(36);
            final float ph = (SystemClock.uptimeMillis() % 2200L) / 1100f; // a pass in 1.1 s, then a 1.1 s rest
            final float x = tx0 - band + (w + band * 2) * Math.min(1f, ph);
            detectM.setScale(band, 1);
            detectM.postTranslate(x - band / 2f, 0);
            detectGlint.setLocalMatrix(detectM);
            postInvalidateOnAnimation();
        }
        final Paint.FontMetrics fm = labelPaint.getFontMetrics();
        final float ty0 = cy - (fm.ascent + fm.descent) / 2f;
        if (glint && dark) {
            // user 11-14: Night — "Detecting…" in the dictation's soft drifting hues (as "Listening…"), not a plain fade
            if (detectHue == null) {
                final int base = labelPaint.getColor() | 0xFF000000;
                // calmer (as "Listening…"): two close blues of the theme's hue
                final int c1 = ColorUtils.blendARGB(base, DictationGlow.nightTint(0xFF8FB4FF), .40f), c2 = ColorUtils.blendARGB(base, DictationGlow.nightTint(0xFFA9C8FF), .28f);
                detectHue = new LinearGradient(0, 0, 1, 0, new int[]{c1, c2, c1}, null, Shader.TileMode.MIRROR);
            }
            final float hw = dp(200);
            detectHueM.setScale(hw, 1);
            detectHueM.postTranslate(tx0 + (SystemClock.uptimeMillis() % 6000L) / 6000f * 2f * hw, 0);
            detectHue.setLocalMatrix(detectHueM);
            detectHuePaint.setTypeface(labelPaint.getTypeface());
            detectHuePaint.setTextSize(labelPaint.getTextSize());
            detectHuePaint.setShader(detectHue);
            detectHuePaint.setAlpha((int) (255 * a * .62f * (1f - languageKnownT)));
            canvas.drawText(DETECTING, tx0, ty0, detectHuePaint);
            if (languageKnownT > .01f && languageName != null) {
                labelPaint.setAlpha((int) (255 * a * languageKnownT));
                canvas.drawText(languageShown, tx0, ty0, labelPaint);
            }
        } else {
            labelPaint.setAlpha((int) (255 * a * (.5f + .5f * languageKnownT)));
            canvas.drawText(languageShown != null ? languageShown : DETECTING, tx0, ty0, labelPaint);
        }
        if (glint && (SystemClock.uptimeMillis() % 2200L) < 1100L) {
            detectGlintPaint.setShader(detectGlint);
            detectGlintPaint.setAlpha((int) (255 * a * .55f * (1f - languageKnownT)));
            canvas.drawText(DETECTING, tx0, ty0, detectGlintPaint);
        }
        labelPaint.setAlpha(la);
        canvas.restore();
        if (chevronPath.isEmpty()) {
            chevronPath.moveTo(-dpf2(3.8f), dpf2(1.9f));
            chevronPath.lineTo(0, -dpf2(1.9f));
            chevronPath.lineTo(dpf2(3.8f), dpf2(1.9f));
            chevronPaint.setStyle(Paint.Style.STROKE);
            chevronPaint.setStrokeWidth(dpf2(1.75f));
            chevronPaint.setStrokeCap(Paint.Cap.ROUND);
            chevronPaint.setStrokeJoin(Paint.Join.ROUND);
        }
        chevronPaint.setColor(fg);
        chevronPaint.setAlpha((int) (255 * a));
        canvas.save();
        canvas.translate(chevCx, cy);
        canvas.drawPath(chevronPath, chevronPaint);
        canvas.restore();
    }

    /** the language pill's content as a view (a menu morphing out of it draws it) */
    public View createLanguagePillContent() {
        return new View(getContext()) {
            @Override
            protected void onDraw(@NonNull Canvas c) {
                drawLangContent(c, new RectF(0, 0, getWidth(), getHeight()), 1f);
            }
        };
    }

    // ---- [VOICE-FIELD-STYLE] the send button's busy look (DictationControlsView's gem + spinner)
    private float sendBusyV;
    private long spinStart;
    private LinearGradient gem;
    private android.graphics.RadialGradient gemSheen;
    private LinearGradient gemRim;
    private final Paint gemPaint = new Paint(Paint.ANTI_ALIAS_FLAG), gemSheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG),
        gemRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG), spinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix gemM = new Matrix();
    private final RectF spinRect = new RectF();

    private void drawGem(Canvas canvas, float cx, float cy, float r, float a, long now) {
        if (!dark) return; // Day: the plain send blue (as the first VTT)
        if (gem == null) {
            final int ga = DictationGlow.nightTint(0xFF2F7BFF), gb = DictationGlow.nightTint(0xFF8E5BFF), c = DictationGlow.nightTint(0xFF2FB8FF);
            gem = new LinearGradient(-1, 0, 1, 0, new int[]{gb, c, ga}, null, Shader.TileMode.MIRROR);
            gemPaint.setShader(gem);
            gemSheen = new android.graphics.RadialGradient(0, 0, 1, new int[]{0x2EFFFFFF, 0x1FFFFFFF, 0x0DFFFFFF, 0x00FFFFFF}, new float[]{0f, .35f, .7f, 1f}, Shader.TileMode.CLAMP);
            gemSheenPaint.setShader(gemSheen);
            gemRim = new LinearGradient(0, -1, 0, 1, new int[]{0x40FFFFFF, 0x0AFFFFFF, 0x14FFFFFF}, new float[]{0f, .6f, 1f}, Shader.TileMode.CLAMP);
            gemRimPaint.setShader(gemRim);
            gemRimPaint.setStyle(Paint.Style.STROKE);
        }
        final float u = (now % 5000L) / 5000f * 4f;
        gemM.setTranslate(u, 0);
        gemM.postScale(r * 2.6f, r * 2.6f);
        gemM.postRotate(35f);
        gemM.postTranslate(cx, cy);
        gem.setLocalMatrix(gemM);
        gemPaint.setAlpha((int) (255 * a));
        canvas.drawCircle(cx, cy, r, gemPaint);
        final float drift = r * .06f * (float) Math.sin((now % 5000L) / 5000f * Math.PI * 2);
        gemM.setScale(r * 1.35f, r * .62f);
        gemM.postTranslate(cx + drift, cy - r * .62f);
        gemSheen.setLocalMatrix(gemM);
        gemSheenPaint.setAlpha((int) (255 * a));
        canvas.drawCircle(cx, cy, r, gemSheenPaint);
        gemM.setScale(r, r);
        gemM.postTranslate(cx, cy);
        gemRim.setLocalMatrix(gemM);
        gemRimPaint.setStrokeWidth(Math.max(1f, dpf2(.8f)));
        gemRimPaint.setAlpha((int) (255 * a));
        canvas.drawCircle(cx, cy, r - dpf2(.4f), gemRimPaint);
    }

    private static float smooth01(float x) {
        return x * x * (3f - 2f * x);
    }

    /** the thin indeterminate arc: a steady rotation + a cumulative grow / shrink, seamless across cycles */
    private void drawSpinner(Canvas canvas, float cx, float cy, float a, float v, long now) {
        spinPaint.setStyle(Paint.Style.STROKE);
        spinPaint.setStrokeCap(Paint.Cap.ROUND);
        spinPaint.setStrokeWidth(dpf2(2f));
        spinPaint.setColor(0xFFFFFFFF);
        spinPaint.setAlpha((int) (255 * a));
        final float sr = dpf2(8.5f) * (.7f + .3f * v);
        spinRect.set(cx - sr, cy - sr, cx + sr, cy + sr);
        final long el = now - spinStart;
        final long cyc = el / 1400L;
        final float ph = (el % 1400L) / 1400f;
        final float headK = smooth01(Math.min(1f, ph * 2f)), tailK = smooth01(Math.max(0f, ph * 2f - 1f));
        final float base = (el % 6000L) / 6000f * 360f * 5f;
        final float tail = (cyc % 18) * 220f + tailK * 220f, head = (cyc % 18) * 220f + headK * 220f;
        canvas.drawArc(spinRect, (base + tail) % 360f, 30f + head - tail, false, spinPaint);
    }

    // ---- [VOICE-FIELD-STYLE]
    private boolean busy, revertShown;
    private long busyStart;
    private float busyT, revertT, pressRevert;
    private final RectF revert = new RectF();
    private Drawable revertIcon;
    private BlurredBackgroundDrawable revertGlass;
    private Paint plusPaint;

    public void setBusy(boolean b) {
        if (busy == b) return;
        busy = b;
        if (b) busyStart = SystemClock.uptimeMillis();
        invalidate();
    }

    public void setRevertShown(boolean b) {
        revertShown = b;
        invalidate();
    }

    /** the round ↶ right of the Enhance pill (the dictation island's) */
    private void drawRevert(Canvas canvas, float alpha) {
        revertT = approach(revertT, revertShown && !busy ? 1f : 0f, .016f, .06f);
        if (revertT < .01f) {
            revert.setEmpty();
            return;
        }
        if (revertIcon == null) {
            revertIcon = getContext().getResources().getDrawable(R.drawable.chats_undo).mutate();
            revertGlass = delegate.createGlass(this);
            if (revertGlass != null) revertGlass.setRadius(dp(18));
        }
        final float h = dp(36);
        revert.set(pill.right + dp(6), pill.top, pill.right + dp(6) + h, pill.top + h);
        final float pv = Math.max(0f, Math.min(1f, (pausedT - .62f) / .38f)); // with the pill's content (resume: out first)
        final float a = revertT * alpha * pv;
        if (a < .01f) return;
        final float sc = (.7f + .3f * revertT * pv) * (1f - .06f * pressRevert);
        canvas.save();
        canvas.scale(sc, sc, revert.centerX(), revert.centerY());
        if (revertGlass != null) {
            revertGlass.setBounds((int) revert.left, (int) revert.top, (int) revert.right, (int) revert.bottom);
            revertGlass.setAlpha((int) (255 * a));
            revertGlass.draw(canvas);
        } else {
            fillPaint.setAlpha((int) ((dark ? 0xD9 : 0xEB) * a));
            canvas.drawRoundRect(revert, h / 2, h / 2, fillPaint);
        }
        // user 11-14: ↶ in the mic's own colour / recipe (Night: the vibrant white added onto the glass), not the label white
        final int ic = delegate.getIconColor();
        final int col = ic != 0 ? ic : labelPaint.getColor();
        revertIcon.setColorFilter(new PorterDuffColorFilter(col | 0xFF000000, PorterDuff.Mode.SRC_IN));
        final int is = dp(24);
        revertIcon.setBounds((int) (revert.centerX() - is / 2f), (int) (revert.centerY() - is / 2f), (int) (revert.centerX() + is / 2f), (int) (revert.centerY() + is / 2f));
        revertIcon.setAlpha((int) (android.graphics.Color.alpha(col) * a));
        int psc = -1;
        if (ic != 0 && delegate.isIconPlus() && android.os.Build.VERSION.SDK_INT >= 29) {
            if (plusPaint == null) {
                plusPaint = new Paint();
                plusPaint.setBlendMode(android.graphics.BlendMode.PLUS);
            }
            psc = canvas.saveLayer(revert.left, revert.top, revert.right, revert.bottom, plusPaint);
        }
        revertIcon.draw(canvas);
        if (psc >= 0) canvas.restoreToCount(psc);
        canvas.restore();
        if (revertT > .01f && revertT < .99f) postInvalidateOnAnimation();
    }

    /** [TRIM-BUBBLE-FIELD] the field's bottom in window coordinates while it's shown (NaN otherwise) */
    public float getFieldBottomInWindow() {
        if (getVisibility() != VISIBLE || getAlpha() < .05f || field.isEmpty() || getParent() == null) return Float.NaN;
        final int[] loc = new int[2];
        getLocationInWindow(loc);
        return loc[1] + field.bottom;
    }

    public void getPillRect(RectF out) {
        out.set(pill);
    }

    /** the styles menu morphs out of the pill: its own glass / content hide meanwhile */
    public void setPillHidden(boolean hidden) {
        pillHidden = hidden;
        invalidate();
    }

    /** the pill's content as a view (the menu draws it while morphing) */
    public View createPillContent() {
        return new View(getContext()) {
            @Override
            protected void onDraw(@NonNull Canvas c) {
                final RectF r = new RectF(0, 0, getWidth(), getHeight());
                final float cy = r.centerY();
                float x = dp(12);
                aiIcon.setBounds((int) x, (int) (cy - dp(12)), (int) x + dp(24), (int) (cy + dp(12)));
                aiIcon.setAlpha(255);
                aiIcon.draw(c);
                x += dp(24) + dp(6);
                labelPaint.setAlpha(255);
                final Paint.FontMetrics fm = labelPaint.getFontMetrics();
                c.drawText(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextEnhance), x, cy - (fm.ascent + fm.descent) / 2f, labelPaint);
                drawChevronPart(c, r, 1f);
            }
        };
    }

    // ---------------------------------------------------------------- [VOICE-FIELD] the trim landing
    // user 11-14: the words a trim cuts off no longer just vanish — on release they crumble into stardust (word by word,
    // left to right, the highlight fading with them) while the kept words glide from their old places to the new
    // layout's; the field's height eases on its usual tween meanwhile.

    private boolean wasTrimming, tmActive, tmRemoval, hByTm;
    private long tmStart;
    private static final float TM_CRUMBLE = .26f, TM_MOVE_DELAY = .08f, TM_MOVE = .40f, TM_WIPE = .12f;
    private static final float TM_ADD_DELAY = .14f, TM_LAND = .26f, TM_TINT = .45f;
    private float tmEnd;
    private float[] tmAddS = new float[0];
    private int tmAddN, tmAddP;
    private float tmOldTx, tmOldTy, tmOldScroll, tmOldVisH;
    private final java.util.ArrayList<TmWord> tmWords = new java.util.ArrayList<>();
    private final Paint tmHighlight = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmRect = new RectF();
    private final org.telegram.ui.Components.CubicBezierInterpolator TM_CURVE = org.telegram.ui.Components.CubicBezierInterpolator.EASE_OUT_QUINT;

    private static final class TmWord {
        String w;
        boolean cut, added;
        float ox, oy, oTop, oBot, nx, ny, delay, ww, segEnd;
        boolean rev; // the end of the text: wiped right → left
        float cx = Float.NaN, cy = Float.NaN; // where it was drawn last (absolute): a morph interrupted continues from here
        int line, nst;
        boolean newCut;
    }

    /** the old text's words with their places (and the cut ones' dust), false = no morph possible (then a cross-fade) */
    private static java.util.ArrayList<int[]> tokens(String t) {
        final java.util.ArrayList<int[]> out = new java.util.ArrayList<>();
        int i = 0;
        while (i < t.length()) {
            while (i < t.length() && Character.isWhitespace(t.charAt(i))) i++;
            if (i >= t.length()) break;
            int j = i;
            while (j < t.length() && !Character.isWhitespace(t.charAt(j))) j++;
            out.add(new int[]{i, j});
            i = j;
        }
        return out;
    }

    /** a token-level morph from {@code old} to {@code full}: words only removed (a trim) or only added back (undone) */
    private boolean tmBegin(String old, String full) {
        final StaticLayout ol = layout;
        // a morph still running: the words continue from where they are drawn now (not from their final places — a jump)
        java.util.ArrayList<float[]> prev = null;
        if (tmActive) {
            prev = new java.util.ArrayList<>();
            for (TmWord w : tmWords) {
                if (tmRemoval && w.cut) continue;
                prev.add(new float[]{w.cx, w.cy});
            }
        }
        tmWords.clear();
        final java.util.ArrayList<int[]> ot = tokens(old), nt = tokens(full);
        if (ot.size() == nt.size() || ot.size() > 400 || nt.size() > 400) return false;
        final boolean removal = nt.size() < ot.size();
        final java.util.ArrayList<int[]> big = removal ? ot : nt, small = removal ? nt : ot;
        final String bigS = removal ? old : full, smallS = removal ? full : old;
        // greedy: small must be a subsequence of big
        final boolean[] extra = new boolean[big.size()];
        int k = 0;
        for (int i = 0; i < big.size(); i++) {
            final int[] bt = big.get(i);
            if (k < small.size()) {
                final int[] st = small.get(k);
                if (bigS.regionMatches(bt[0], smallS, st[0], st[1] - st[0]) && bt[1] - bt[0] == st[1] - st[0]) {
                    k++;
                    continue;
                }
            }
            extra[i] = true;
        }
        if (k != small.size()) return false;
        tmRemoval = removal;
        int cutCount = 0;
        for (int i = 0; i < big.size(); i++) {
            final int[] bt = big.get(i);
            final TmWord w = new TmWord();
            w.w = bigS.substring(bt[0], bt[1]);
            w.cut = extra[i];
            w.added = !removal && extra[i];
            if (removal) {
                final int line = ol.getLineForOffset(bt[0]);
                w.ox = ol.getPrimaryHorizontal(bt[0]);
                w.oy = ol.getLineBaseline(line);
                w.oTop = ol.getLineTop(line);
                w.oBot = ol.getLineBottom(line);
                fromPrev(w, prev, i);
            }
            if (w.cut) cutCount++;
            tmWords.add(w);
        }
        if (!removal) {
            // old places of the kept ones (the words of the old text, in order)
            int j = 0;
            for (TmWord w : tmWords) {
                if (w.added) continue;
                final int[] st = ot.get(j);
                final int line = ol.getLineForOffset(st[0]);
                w.ox = ol.getPrimaryHorizontal(st[0]);
                w.oy = ol.getLineBaseline(line);
                fromPrev(w, prev, j);
                j++;
            }
            tmOldTx = rbLastTx;
            tmOldTy = rbLastTy;
            tmStart = SystemClock.uptimeMillis();
            tmActive = true;
            return true;
        }
        tmOldTx = rbLastTx;
        tmOldTy = rbLastTy;
        tmOldScroll = rbLastScroll;
        tmOldVisH = Math.max(1, rbLastVisH);
        // the cut words' glyphs only (the kept ones transparent, no highlight) → dust, each word crumbling left → right
        final SpannableString only = new SpannableString(old);
        int n = 0;
        order(true, 0f, .16f);
        // each cut word's segment: the word + the space to the next cut word on its line (the background has no gaps)
        for (int q = 0; q < tmWords.size(); q++) {
            final TmWord w = tmWords.get(q);
            w.ww = textPaint.measureText(w.w);
            w.line = (int) w.oTop;
            w.segEnd = w.ox + w.ww;
            if (!w.cut) continue;
            final TmWord nx = q + 1 < tmWords.size() ? tmWords.get(q + 1) : null;
            if (nx != null && nx.cut && Math.abs(nx.oTop - w.oTop) < 1) w.segEnd = nx.ox;
        }
        rbDust.clear();
        rbDust.setDark(dark);
        rbDust.tones = DictationGlow.themeTones(dark);
        rbDust.lift = dp(10);
        int pos = 0;
        for (TmWord w : tmWords) {
            final int st = old.indexOf(w.w, pos);
            pos = st + w.w.length();
            if (!w.cut) only.setSpan(new android.text.style.ForegroundColorSpan(0), st, pos, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        textPaint.setAlpha(255);
        final StaticLayout cl = build(only, textPaint);
        android.graphics.Bitmap b = null;
        try {
            b = android.graphics.Bitmap.createBitmap(cl.getWidth() + dp(4), Math.max(1, cl.getHeight()), android.graphics.Bitmap.Config.ARGB_8888);
            cl.draw(new Canvas(b));
            final int bw = b.getWidth(), bh = b.getHeight();
            final int[] px = new int[bw * bh];
            b.getPixels(px, 0, bw, 0, 0, bw, bh);
            final int step = Math.max(1, Math.round(AndroidUtilities.density * .8f));
            int cand = 0;
            for (int y = 0; y < bh; y += step) for (int x = 0; x < bw; x += step) if ((px[y * bw + x] >>> 24) > 90) cand++;
            final float keep = cand > 1400 ? 1400f / cand : 1f;
            final float dp1 = AndroidUtilities.density;
            for (int y = 0; y < bh; y += step) {
                if (y < tmOldScroll - step || y > tmOldScroll + tmOldVisH + step) continue;
                for (int x = 0; x < bw; x += step) {
                    if ((px[y * bw + x] >>> 24) <= 90 || rbDust.rand() > keep) continue;
                    final TmWord w = wordAt(x, y);
                    final float wd = w != null ? w.delay : 0f;
                    float within = w != null ? Math.max(0f, Math.min(1f, (x - w.ox) / Math.max(1f, w.segEnd - w.ox))) : 0f;
                    if (w != null && w.rev) within = 1f - within;
                    rbDust.spawn(tmOldTx + x + (rbDust.rand() - .5f) * step, tmOldTy + y + (rbDust.rand() - .5f) * step,
                        (8f + 30f * rbDust.rand()) * dp1, -(10f + 26f * rbDust.rand()) * dp1, .32f + .34f * rbDust.rand(), wd + within * TM_WIPE);
                }
            }
            // the rounded background crumbles too (finer, sparser grains, the same front)
            final float bs = dp(3);
            for (TmWord w : tmWords) {
                if (!w.cut) continue;
                final float top = w.oTop + CUT_PAD_Y, bot = w.oBot - CUT_PAD_Y;
                if (bot < tmOldScroll || top > tmOldScroll + tmOldVisH) continue;
                final float l = w.ox - (isRunStart(w) ? CUT_PAD_X : 0), r = w.segEnd + (isRunEnd(w) ? CUT_PAD_X : 0);
                for (float y = top + bs / 2; y < bot; y += bs) {
                    for (float x = l + bs / 2; x < r; x += bs) {
                        if (rbDust.rand() > .5f) continue;
                        float within = Math.max(0f, Math.min(1f, (x - w.ox) / Math.max(1f, w.segEnd - w.ox)));
                        if (w.rev) within = 1f - within;
                        rbDust.spawn(tmOldTx + x + (rbDust.rand() - .5f) * bs, tmOldTy + y + (rbDust.rand() - .5f) * bs,
                            (6f + 22f * rbDust.rand()) * dp1, -(8f + 20f * rbDust.rand()) * dp1, .26f + .3f * rbDust.rand(), w.delay + within * TM_WIPE);
                    }
                }
            }
        } catch (Throwable ignore) {
        } finally {
            if (b != null) b.recycle();
        }
        tmStart = SystemClock.uptimeMillis();
        tmActive = true;
        return true;
    }

    /** the old place from the interrupted morph's current drawing (absolute → this morph's old frame) */
    private void fromPrev(TmWord w, java.util.ArrayList<float[]> prev, int j) {
        if (prev == null || j >= prev.size()) return;
        final float[] p = prev.get(j);
        if (Float.isNaN(p[0])) return;
        final float dy = (p[1] - rbLastTy) - w.oy;
        w.ox = p[0] - rbLastTx;
        w.oy += dy;
        w.oTop += dy;
        w.oBot += dy;
    }

    /**
     * user 11-14: the words go one by one from the OUTER edge — a cut / returned start from its first word on, a cut /
     * returned end from its last word back; words hidden by the scroll take no time in the sequence.
     */
    private void order(boolean cutSide, float base, float spread) {
        int firstKept = -1, lastKept = -1;
        for (int i = 0; i < tmWords.size(); i++) {
            final TmWord w = tmWords.get(i);
            if (!(cutSide ? w.cut : w.added)) {
                if (firstKept < 0) firstKept = i;
                lastKept = i;
            }
        }
        final java.util.ArrayList<TmWord> seq = new java.util.ArrayList<>();
        for (int i = 0; i < tmWords.size(); i++) {
            final TmWord w = tmWords.get(i);
            if ((cutSide ? w.cut : w.added) && (lastKept < 0 || i < lastKept)) seq.add(w);
        }
        for (int i = tmWords.size() - 1; i > lastKept && lastKept >= 0; i--) { // the end, backwards
            tmWords.get(i).rev = true;
            seq.add(tmWords.get(i));
        }
        int vis = 0;
        for (TmWord w : seq) if (tmVisible(w, cutSide)) vis++;
        int n = 0;
        for (TmWord w : seq) {
            w.delay = base + (n / (float) Math.max(1, vis)) * spread;
            if (tmVisible(w, cutSide)) n++;
        }
    }

    private boolean tmVisible(TmWord w, boolean old) {
        final float top = old ? w.oTop : w.ny - dp(14), bot = old ? w.oBot : w.ny + dp(4);
        return bot >= rbLastScroll - dp(2) && top <= rbLastScroll + Math.max(1, rbLastVisH) + dp(2);
    }

    private boolean isRunStart(TmWord w) {
        final int i = tmWords.indexOf(w);
        final TmWord p = i > 0 ? tmWords.get(i - 1) : null;
        return p == null || !p.cut || Math.abs(p.oTop - w.oTop) >= 1;
    }

    private boolean isRunEnd(TmWord w) {
        final int i = tmWords.indexOf(w);
        final TmWord nx = i + 1 < tmWords.size() ? tmWords.get(i + 1) : null;
        return nx == null || !nx.cut || Math.abs(nx.oTop - w.oTop) >= 1;
    }

    /** where the wipe front is in this cut word's segment (layout x) */
    private float tmFront(TmWord w, float t) {
        final float k = Math.max(0f, Math.min(1f, (t - w.delay) / TM_WIPE));
        return w.ox + (w.segEnd - w.ox) * k;
    }

    /** what is left of a cut word's segment at t: [0] left, [1] right (layout x); empty when left ≥ right */
    private void tmRemain(TmWord w, float t, float[] out) {
        final float k = Math.max(0f, Math.min(1f, (t - w.delay) / TM_WIPE));
        final float seg = w.segEnd - w.ox;
        if (w.rev) {
            out[0] = w.ox;
            out[1] = w.segEnd - seg * k;
        } else {
            out[0] = w.ox + seg * k;
            out[1] = w.segEnd;
        }
    }

    private final float[] tmRem = new float[2];
    private final android.graphics.Path tmRunPath = new android.graphics.Path();

    private TmWord wordAt(float x, float y) {
        TmWord best = null;
        for (TmWord w : tmWords) {
            if (!w.cut || y < w.oTop || y > w.oBot) continue;
            if (x >= w.ox - dp(2) && (best == null || w.ox > best.ox)) best = w;
        }
        return best;
    }

    /** the kept words' places in the new layout (same order) */
    private void tmPlaceNew() {
        if (layout == null) {
            tmActive = false;
            return;
        }
        final String t = shownText;
        int pos = 0;
        for (TmWord w : tmWords) {
            if (w.cut && tmRemoval) continue;
            final int st = t.indexOf(w.w, pos);
            if (st < 0) {
                tmActive = false;
                return;
            }
            pos = st + w.w.length();
            final int line = layout.getLineForOffset(st);
            w.nx = layout.getPrimaryHorizontal(st);
            w.ny = layout.getLineBaseline(line);
            w.nst = st;
            w.ww = textPaint.measureText(w.w);
            w.newCut = false;
            for (int k = 0; k + 1 < cutRanges.length; k += 2) if (st >= cutRanges[k] && st < cutRanges[k + 1]) w.newCut = true;
        }
        tmEnd = TM_MOVE_DELAY + TM_MOVE;
        tmAddN = tmAddP = 0;
        if (tmRemoval) return;
        // user 11-14: the range widened again — the returning words gather out of stardust around them (the trim's
        // crumble in reverse): grains fly in, the word emerges left → right behind them, accent-tinted then settling
        int addCount = 0;
        for (TmWord w : tmWords) if (w.added) addCount++;
        int n = 0;
        final SpannableString only = new SpannableString(t);
        order(false, TM_ADD_DELAY, .16f);
        for (TmWord w : tmWords) {
            if (w.added) {
                tmEnd = Math.max(tmEnd, w.delay + TM_LAND + TM_WIPE + TM_TINT);
            } else {
                only.setSpan(new android.text.style.ForegroundColorSpan(0), w.nst, w.nst + w.w.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        rbDust.clear();
        rbDust.setDark(dark);
        rbDust.tones = DictationGlow.themeTones(dark);
        rbDust.lift = 0;
        textPaint.setAlpha(255);
        final StaticLayout cl = build(only, textPaint);
        android.graphics.Bitmap b = null;
        try {
            b = android.graphics.Bitmap.createBitmap(cl.getWidth() + dp(4), Math.max(1, cl.getHeight()), android.graphics.Bitmap.Config.ARGB_8888);
            cl.draw(new Canvas(b));
            final int bw = b.getWidth(), bh = b.getHeight();
            final int[] px = new int[bw * bh];
            b.getPixels(px, 0, bw, 0, 0, bw, bh);
            final int step = Math.max(1, Math.round(AndroidUtilities.density * .8f));
            int cand = 0;
            for (int y = 0; y < bh; y += step) for (int x = 0; x < bw; x += step) if ((px[y * bw + x] >>> 24) > 90) cand++;
            final float keep = cand > 1300 ? 1300f / cand : 1f;
            if (tmAddS.length < Math.min(cand, 1340) * 3) tmAddS = new float[Math.min(cand, 1340) * 3];
            for (int y = 0; y < bh; y += step) {
                for (int x = 0; x < bw; x += step) {
                    if ((px[y * bw + x] >>> 24) <= 90 || rbDust.rand() > keep || (tmAddN + 1) * 3 > tmAddS.length) continue;
                    TmWord w = null;
                    for (TmWord c : tmWords) {
                        if (!c.added || y < layout.getLineTop(layout.getLineForOffset(c.nst)) || y > layout.getLineBottom(layout.getLineForOffset(c.nst))) continue;
                        if (x >= c.nx - dp(2) && (w == null || c.nx > w.nx)) w = c;
                    }
                    if (w == null) continue;
                    float within = Math.max(0f, Math.min(1f, (x - w.nx) / Math.max(1f, w.ww)));
                    if (w.rev) within = 1f - within;
                    tmAddS[tmAddN * 3] = x;
                    tmAddS[tmAddN * 3 + 1] = y;
                    tmAddS[tmAddN * 3 + 2] = w.delay + within * TM_WIPE;
                    tmAddN++;
                }
            }
            // by time of arrival
            final float[] fs = tmAddS;
            final Integer[] idx = new Integer[tmAddN];
            for (int i = 0; i < tmAddN; i++) idx[i] = i;
            java.util.Arrays.sort(idx, (p1, p2) -> Float.compare(fs[p1 * 3 + 2], fs[p2 * 3 + 2]));
            final float[] c = java.util.Arrays.copyOf(fs, tmAddN * 3);
            for (int i = 0; i < tmAddN; i++) {
                final int j = idx[i];
                fs[i * 3] = c[j * 3];
                fs[i * 3 + 1] = c[j * 3 + 1];
                fs[i * 3 + 2] = c[j * 3 + 2];
            }
        } catch (Throwable ignore) {
        } finally {
            if (b != null) b.recycle();
        }
    }

    private void tmDraw(Canvas canvas, long now, float tx, float ty, float alpha) {
        final float t = (now - tmStart) / 1000f;
        final float mk = TM_CURVE.getInterpolation(Math.max(0f, Math.min(1f, (t - TM_MOVE_DELAY) / TM_MOVE)));
        textPaint.setColor(textColor);
        if (false && !tmRemoval && !cutRects.isEmpty()) { // user 11-14: returning words come back without a mark
            // widening while still dragging: the returning words are still marked — their rounded background gathers in too
            final float ha = Math.max(0f, Math.min(1f, (t - TM_ADD_DELAY - TM_LAND * .5f) / .3f));
            cutPaint.setColor(highlight);
            cutPaint.setAlpha((int) (android.graphics.Color.alpha(highlight) * ha * alpha));
            canvas.save();
            canvas.translate(tx, ty);
            for (RectF r : cutRects) canvas.drawRoundRect(r, CUT_R, CUT_R, cutPaint);
            canvas.restore();
        }
        for (TmWord w : tmWords) {
            if (w.added) {
                // emerges left → right as its grains land (they started TM_LAND earlier), tinted, settling to the text
                final float k = Math.max(0f, Math.min(1f, (t - w.delay - TM_LAND) / TM_WIPE));
                if (k <= 0f) continue;
                final float soft = dp(10);
                final float fx = w.nx + (w.ww + soft) * k;
                final float fl = w.rev ? w.nx + w.ww - (w.ww + soft) * k : w.nx - dp(4); // the end returns right → left
                final float q = Math.max(0f, Math.min(1f, (t - w.delay - TM_LAND - TM_WIPE) / TM_TINT));
                textPaint.setColor(ColorUtils.blendARGB(accent, w.newCut ? cutText : textColor, q * q * (3 - 2 * q)));
                textPaint.setAlpha((int) (255 * alpha * (w.newCut ? CUT_DIM : 1f)));
                canvas.save();
                canvas.clipRect(tx + fl, ty + w.ny - dp(40), w.rev ? tx + w.nx + w.ww + dp(4) : tx + fx, ty + w.ny + dp(20));
                canvas.drawText(w.w, tx + w.nx, ty + w.ny, textPaint);
                canvas.restore();
                textPaint.setColor(textColor);
                w.cx = tx + w.nx;
                w.cy = ty + w.ny;
                continue;
            }
            if (w.cut) {
                // the run's rounded background, drawn once from its first word: from the wipe front to the run's end
                if (isRunStart(w)) {
                    final int i0 = tmWords.indexOf(w);
                    int i1 = i0;
                    while (!isRunEnd(tmWords.get(i1))) i1++;
                    final TmWord last = tmWords.get(i1);
                    final float top = tmOldTy + w.oTop + CUT_PAD_Y, bot = tmOldTy + w.oBot - CUT_PAD_Y;
                    tmRect.set(tmOldTx + w.ox - CUT_PAD_X, top, tmOldTx + last.segEnd + CUT_PAD_X, bot);
                    tmRunPath.rewind();
                    tmRunPath.addRoundRect(tmRect, CUT_R, CUT_R, android.graphics.Path.Direction.CW);
                    canvas.save();
                    canvas.clipPath(tmRunPath);
                    tmHighlight.setColor(highlight);
                    tmHighlight.setAlpha((int) (android.graphics.Color.alpha(highlight) * alpha));
                    for (int q = i0; q <= i1; q++) {
                        final TmWord c = tmWords.get(q);
                        tmRemain(c, t, tmRem);
                        if (tmRem[1] - tmRem[0] < .5f) continue;
                        final float l = tmRem[0] <= c.ox + .5f && q == i0 ? tmRem[0] - CUT_PAD_X : tmRem[0];
                        final float r = tmRem[1] >= c.segEnd - .5f && q == i1 ? tmRem[1] + CUT_PAD_X : tmRem[1];
                        canvas.drawRect(tmOldTx + l, top, tmOldTx + r, bot, tmHighlight);
                    }
                    canvas.restore();
                }
                // the pale word, eaten by the same front
                tmRemain(w, t, tmRem);
                final float rl = Math.max(tmRem[0], w.ox - dp(4)), rr = Math.min(tmRem[1], w.ox + w.ww + dp(4));
                if (rr - rl < .5f) continue;
                canvas.save();
                canvas.clipRect(tmOldTx + (tmRem[0] <= w.ox + .5f ? w.ox - dp(4) : tmRem[0]), tmOldTy + w.oTop - dp(4),
                    tmOldTx + (tmRem[1] >= w.segEnd - .5f ? w.ox + w.ww + dp(4) : tmRem[1]), tmOldTy + w.oBot + dp(4));
                textPaint.setColor(cutText);
                textPaint.setAlpha((int) (255 * CUT_DIM * alpha));
                canvas.drawText(w.w, tmOldTx + w.ox, tmOldTy + w.oy, textPaint);
                textPaint.setColor(textColor);
                canvas.restore();
            } else {
                final float ox = tmOldTx + w.ox, oy = tmOldTy + w.oy, nx = tx + w.nx, ny = ty + w.ny;
                final boolean pale = !tmRemoval && w.newCut;
                textPaint.setColor(pale ? cutText : textColor);
                final float baseA = 255 * alpha * (pale ? CUT_DIM : 1f);
                if (Math.abs(ny - oy) > textPaint.getTextSize() * 1.9f) {
                    // [TM-FAR-FADE] user 11-25: a word more than ~1.5 lines away (scrolled out above, or many lines up) glided
                    // across the crumbling ones — a pile-up at the top. It fades out in place and in at its new place
                    final float outA = Math.max(0f, 1f - mk * 2.2f), inA = Math.max(0f, Math.min(1f, (mk - .25f) / .55f));
                    if (outA > 0f) {
                        textPaint.setAlpha((int) (baseA * outA));
                        canvas.drawText(w.w, ox, oy, textPaint);
                    }
                    if (inA > 0f) {
                        textPaint.setAlpha((int) (baseA * inA));
                        canvas.drawText(w.w, nx, ny, textPaint);
                    }
                    textPaint.setColor(textColor);
                    w.cx = nx;
                    w.cy = ny;
                } else {
                    final float x = ox + (nx - ox) * mk;
                    final float y = oy + (ny - oy) * mk;
                    textPaint.setAlpha((int) baseA);
                    canvas.drawText(w.w, x, y, textPaint);
                    textPaint.setColor(textColor);
                    w.cx = x;
                    w.cy = y;
                }
            }
        }
        textPaint.setAlpha(255);
        final float dp1 = AndroidUtilities.density;
        while (tmAddP < tmAddN && tmAddS[tmAddP * 3 + 2] <= t) {
            final int o = tmAddP * 3;
            tmAddP++;
            final float qx = tx + tmAddS[o], qy = ty + tmAddS[o + 1];
            if (qy < field.top || qy > field.bottom) continue; // hidden by the scroll: no dust
            final double ang = rbDust.rand() * Math.PI * 2;
            final float rad = (8f + 18f * rbDust.rand()) * dp1;
            rbDust.spawnConverge(qx + (float) Math.cos(ang) * rad, qy + (float) Math.sin(ang) * rad * .7f, qx, qy, TM_LAND * (.8f + .4f * rbDust.rand()), 0f);
        }
        if (t >= tmEnd) {
            tmActive = false;
            tmWords.clear();
            rbDust.lift = dp(10);
        }
    }

    // ---------------------------------------------------------------- [VOICE-FIELD-STYLE] the rebuild
    // user 11-14: a style landing plays the first VTT's rebuild (DictationRebuild, ported to this view's own layouts): one
    // diagonal sweep (the glow's band, top leads) — ahead of it the old text, at the front it crumbles into stardust that
    // converges onto the new glyphs emerging just behind it (palette-tinted, settling to the text colour). The field's
    // height follows on the same clock and curve.

    private static final long BUSY_PASS_MS = 1400;
    private static final org.telegram.ui.Components.CubicBezierInterpolator APPLY_FADE = new org.telegram.ui.Components.CubicBezierInterpolator(.3, 0, .2, 1);
    private static final org.telegram.ui.Components.CubicBezierInterpolator REBUILD_CURVE = org.telegram.ui.Dictation.DictationRebuild.CURVE;
    private static final float RB_LAG = .06f, RB_SLOPE = .9f;
    private final org.telegram.ui.Components.Stardust rbDust = new org.telegram.ui.Components.Stardust(2200);
    private boolean rbPending, rbActive, rbTail;
    private long rbStart, rbMs = 900;
    private float rbGlowT, rbF0, rbF1, rbOldTx, rbOldTy, rbOldScroll, rbOldVisH;
    private float rbLastTx, rbLastTy, rbLastScroll, rbLastVisH;
    private android.graphics.Bitmap rbOldBmp;
    private float[] rbOldS = new float[0], rbNewS = new float[0];
    private int rbOldN, rbNewN, rbOldP, rbNewP;
    private float rbFracX, rbFracY, rbTextStart, rbTextEnd;
    private boolean rbFromBusy;
    private final Paint rbBmpPaint = new Paint(), rbMaskPaint = new Paint(), rbTintPaint = new Paint();
    private LinearGradient rbMaskUp, rbMaskDown, rbTintGrad;
    private final Matrix rbM = new Matrix();

    // ---- "Enhancing…": soft colour light drifting through the glyphs (DictationTextAnimator's organic shimmer)
    private LinearGradient shimmer, shimmerSweep;
    private static final boolean shimmerSweepAlways = true; // [VOICE-FIELD-SHIMMER-SWEEP]
    private final Matrix shimmerM = new Matrix();

    private void shimmerOn(long now) {
        if (!busy) return;
        if (shimmer == null) {
            // [VOICE-FIELD-SHIMMER-ACCENT] user 11-24: Day — a brighter coloured accent while Enhance loads, in the theme's
            // own accent (a deeper and a lighter tone of it) instead of fixed blue / teal at 75 %
            final int mid = dark ? DictationGlow.nightTint(0xFF5B8CFF) : accent | 0xFF000000;
            final int end = dark ? DictationGlow.nightTint(0xFFA27CFF) : ColorUtils.blendARGB(accent | 0xFF000000, 0xFFFFFFFF, .30f);
            final float k = dark ? .6f : .95f;
            final int a = ColorUtils.blendARGB(textColor, mid, k), b = ColorUtils.blendARGB(textColor, end, k);
            shimmer = new LinearGradient(0, 0, dp(150), 0, new int[]{textColor, a, ColorUtils.blendARGB(a, b, .5f), b, textColor},
                new float[]{0f, .3f, .5f, .7f, 1f}, Shader.TileMode.MIRROR);
        }
        final float sec = (now - busyStart) / 1000f;
        if (shimmerSweepAlways) { // both themes (user 11-24: Night still looked random)
            // [VOICE-FIELD-SHIMMER-SWEEP] user 11-24: Day — the accent read as random patches (a rotating, wandering
            // gradient); now one even progress wave: a single accent band sweeps left → right across the whole text,
            // slightly tilted, and starts again (1.4 s per pass)
            if (shimmerSweep == null) {
                final int a = dark ? DictationGlow.nightTint(0xFF5B8CFF) : accent | 0xFF000000;
                final int b = dark ? DictationGlow.nightTint(0xFFA27CFF) : ColorUtils.blendARGB(a, 0xFFFFFFFF, .30f);
                shimmerSweep = new LinearGradient(0, 0, dp(140), 0, new int[]{textColor, a, b, a, textColor},
                    new float[]{0f, .3f, .5f, .7f, 1f}, Shader.TileMode.CLAMP);
            }
            final float w = Math.max(dp(140), layoutWidth);
            final float pass = (sec % 1.4f) / 1.4f;
            final float e = pass * pass * (3f - 2f * pass);
            shimmerM.reset();
            shimmerM.setRotate(12f);
            shimmerM.postTranslate(-dp(140) + (w + dp(140)) * e, 0);
            shimmerSweep.setLocalMatrix(shimmerM);
            textPaint.setShader(shimmerSweep);
            return;
        }
        final float ang = 28f * (float) Math.sin(sec * .45f) + 12f * (float) Math.sin(sec * .23f + 1.3f);
        shimmerM.reset();
        shimmerM.setRotate(ang);
        shimmerM.postTranslate(dp(46) * sec, dp(10) * (float) Math.sin(sec * .7f));
        shimmer.setLocalMatrix(shimmerM);
        textPaint.setShader(shimmer);
    }

    private void shimmerOff() {
        textPaint.setShader(null);
    }

    /** the next text change is a style / ↶ landing: play the rebuild instead of the cross-fade */
    public void setRebuildNext(boolean on) {
        rbPending = on;
    }

    private void rbCancel() {
        rbActive = false;
        if (rbOldBmp != null) {
            rbOldBmp.recycle();
            rbOldBmp = null;
        }
    }

    private void rbBegin(StaticLayout ol, StaticLayout nl) {
        rbCancel();
        if (ol == null || nl == null || !haveFrame || ol.getWidth() <= 0 || ol.getHeight() <= 0) return;
        if (rbMaskUp == null) {
            rbMaskUp = new LinearGradient(0, 0, 1, 0, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP);
            rbMaskDown = new LinearGradient(0, 0, 1, 0, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP);
            rbTintGrad = new LinearGradient(0, 0, 1, 0, 0x00FFFFFF, 0xFFFFFFFF, Shader.TileMode.CLAMP);
            rbMaskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            rbTintPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        }
        rbTintPaint.setColorFilter(new PorterDuffColorFilter(DictationGlow.nightTint(dark ? 0xFF8FB6FF : 0xFF1593A8), PorterDuff.Mode.SRC_IN));
        rbOldTx = rbLastTx;
        rbOldTy = rbLastTy;
        rbOldScroll = rbLastScroll;
        rbOldVisH = Math.max(1, rbLastVisH);
        try {
            rbOldBmp = android.graphics.Bitmap.createBitmap(ol.getWidth() + dp(4), ol.getHeight() + 2, android.graphics.Bitmap.Config.ARGB_8888);
        } catch (Throwable e) {
            return;
        }
        textPaint.setAlpha(255);
        // user 11-14: the snapshot sits on the pixel grid exactly as the live text did (a fractional origin + bitmap
        // filtering nudged it a hair the moment the rebuild began); the thinking shimmer stays on the old glyphs
        rbFracX = rbOldTx - (float) Math.floor(rbOldTx);
        rbFracY = rbOldTy - (float) Math.floor(rbOldTy);
        final Canvas oc = new Canvas(rbOldBmp);
        oc.translate(rbFracX, rbFracY);
        shimmerOn(SystemClock.uptimeMillis());
        ol.draw(oc);
        shimmerOff();
        rbFromBusy = busy;
        rbOldN = rbSample(rbOldBmp, 1100, true);
        android.graphics.Bitmap b = null;
        rbNewN = 0;
        try {
            b = android.graphics.Bitmap.createBitmap(nl.getWidth() + dp(4), Math.max(1, nl.getHeight()), android.graphics.Bitmap.Config.ARGB_8888);
            nl.draw(new Canvas(b));
            rbNewN = rbSample(b, 1000, false);
        } catch (Throwable ignore) {
        } finally {
            if (b != null) b.recycle();
        }
        // the glow band's path (−0.35 … 1.35 of the field's width at its centre line), in layout coordinates
        final float w = field.width(), cy = field.centerY() - rbOldTy;
        rbF0 = field.left - .35f * w - rbOldTx + RB_SLOPE * cy;
        rbF1 = field.left + 1.35f * w - rbOldTx + RB_SLOPE * cy;
        rbMs = org.telegram.ui.Dictation.DictationRebuild.durationFor(ol.getLineCount(), nl.getLineCount());
        // the send button leaves its busy look while the front crosses the text (as the first VTT's endBusy)
        rbTextStart = rbTimeTo(RB_SLOPE * rbOldScroll);
        rbTextEnd = Math.max(rbTextStart + .12f, rbTimeTo(ol.getWidth() + RB_SLOPE * (rbOldScroll + rbOldVisH)) + RB_LAG);
        rbOldP = rbNewP = 0;
        rbDust.clear();
        rbDust.setDark(dark);
        rbDust.tones = DictationGlow.themeTones(dark);
        rbDust.lift = dp(10);
        final long now = SystemClock.uptimeMillis();
        rbStart = now;
        if (busyT > .05f) {
            // coming out of "Enhancing…": the busy band's NEXT pass is the rebuild (no jump of the band) — unless it has
            // barely entered (then it becomes the rebuild's front right away)
            rbGlowT = Math.max(rbGlowT, busyT);
        }
        rbActive = true;
    }

    private int rbSample(android.graphics.Bitmap b, int max, boolean old) {
        final int w = b.getWidth(), h = b.getHeight();
        final int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        final int step = Math.max(1, Math.round(AndroidUtilities.density * .8f));
        int cand = 0;
        for (int y = 0; y < h; y += step) {
            if (old && (y < rbOldScroll - step || y > rbOldScroll + rbOldVisH + step)) continue;
            for (int x = 0; x < w; x += step) if ((px[y * w + x] >>> 24) > 90) cand++;
        }
        final float keep = cand > max ? max / (float) cand : 1f;
        final int cap = Math.min(cand, max + 32) * 3;
        float[] s = old ? rbOldS : rbNewS;
        if (s.length < cap) s = new float[cap];
        int n = 0;
        for (int y = 0; y < h; y += step) {
            if (old && (y < rbOldScroll - step || y > rbOldScroll + rbOldVisH + step)) continue;
            for (int x = 0; x < w; x += step) {
                if ((px[y * w + x] >>> 24) <= 90) continue;
                if (rbDust.rand() > keep || (n + 1) * 3 > s.length) continue;
                final float fx = x + (rbDust.rand() - .5f) * step, fy = y + (rbDust.rand() - .5f) * step;
                s[n * 3] = fx;
                s[n * 3 + 1] = fy;
                s[n * 3 + 2] = fx + RB_SLOPE * fy;
                n++;
            }
        }
        final float[] fs = s;
        final Integer[] idx = new Integer[n];
        for (int i = 0; i < n; i++) idx[i] = i;
        java.util.Arrays.sort(idx, (a, c) -> Float.compare(fs[a * 3 + 2], fs[c * 3 + 2]));
        final float[] c = java.util.Arrays.copyOf(s, n * 3);
        for (int i = 0; i < n; i++) {
            final int j = idx[i];
            s[i * 3] = c[j * 3];
            s[i * 3 + 1] = c[j * 3 + 1];
            s[i * 3 + 2] = c[j * 3 + 2];
        }
        if (old) rbOldS = s; else rbNewS = s;
        return n;
    }

    /** seconds after the start at which the front reaches d */
    private float rbTimeTo(float d) {
        if (rbF1 <= rbF0) return 0;
        float lo = 0, hi = rbMs / 1000f;
        for (int i = 0; i < 24; i++) {
            final float mid = (lo + hi) / 2f;
            if (rbFrontAt(mid) < d) lo = mid; else hi = mid;
        }
        return Math.min(hi, rbMs / 1000f);
    }

    private float rbSweep(long now) {
        return REBUILD_CURVE.getInterpolation(Math.max(0f, Math.min(1f, (now - rbStart) / (float) rbMs)));
    }

    private float rbFrontAt(float seconds) {
        final float e = REBUILD_CURVE.getInterpolation(Math.max(0f, Math.min(1f, seconds * 1000f / (rbMs - RB_LAG * 1000f))));
        return rbF0 + (rbF1 - rbF0) * e;
    }

    private void rbPlace(LinearGradient g, float a, float b) {
        final float len = (float) Math.sqrt(1 + RB_SLOPE * RB_SLOPE);
        final float ux = 1f / len, uy = RB_SLOPE / len;
        final float ta = a / len, tb = b / len;
        rbM.reset();
        rbM.setScale(Math.max(.01f, tb - ta), 1);
        rbM.postRotate((float) Math.toDegrees(Math.atan2(uy, ux)));
        rbM.postTranslate(ta * ux, ta * uy);
        g.setLocalMatrix(rbM);
    }

    /** the new text behind the front, the old one ahead of it, the dust at it */
    private void rbDraw(Canvas canvas, long now, float tx, float ty, float alpha, float textTop, float visH) {
        final float t = (now - rbStart) / 1000f;
        final float front = rbFrontAt(t), reveal = rbFrontAt(t - RB_LAG);
        final float soft = dp(22);
        final float l = -dp(8), r = layout.getWidth() + dp(8), tp = -dp(40), bt = layout.getHeight() + dp(40);
        // new
        canvas.save();
        canvas.translate(tx, ty);
        final int sc = canvas.saveLayer(l, tp, r, bt, null);
        textPaint.setAlpha((int) (255 * alpha));
        layout.draw(canvas);
        rbPlace(rbTintGrad, reveal - dp(48), reveal);
        rbTintPaint.setShader(rbTintGrad);
        canvas.drawRect(l, tp, r, bt, rbTintPaint);
        rbPlace(rbMaskDown, reveal - soft, reveal);
        rbMaskPaint.setShader(rbMaskDown);
        canvas.drawRect(l, tp, r, bt, rbMaskPaint);
        canvas.restoreToCount(sc);
        canvas.restore();
        // old (where it was on screen, only its formerly visible rows)
        if (rbOldBmp != null && front - soft < rbF1) {
            canvas.save();
            canvas.translate(rbOldTx, rbOldTy);
            final float ow = Math.max(r, rbOldBmp.getWidth());
            final int s2 = canvas.saveLayer(l, rbOldScroll - dp(2), ow, rbOldScroll + rbOldVisH + dp(2), null);
            rbBmpPaint.setAlpha((int) (255 * alpha));
            canvas.drawBitmap(rbOldBmp, -rbFracX, -rbFracY, rbBmpPaint);
            rbPlace(rbMaskUp, front, front + soft);
            rbMaskPaint.setShader(rbMaskUp);
            canvas.drawRect(l, tp, ow, Math.max(bt, rbOldBmp.getHeight() + dp(40)), rbMaskPaint);
            canvas.restoreToCount(s2);
            canvas.restore();
        }
        // dust: the old glyphs crumble as the front passes; the dust converges onto each new glyph as it emerges
        final float dp1 = AndroidUtilities.density;
        final float left = Math.max(.05f, Math.min(rbMs, rbMs - (now - rbStart)) / 1000f);
        while (rbOldP < rbOldN && rbOldS[rbOldP * 3 + 2] <= front) {
            final int o = rbOldP * 3;
            rbDust.spawn(rbOldTx + rbOldS[o], rbOldTy + rbOldS[o + 1], (10f + 34f * rbDust.rand()) * dp1, -(6f + 20f * rbDust.rand()) * dp1, Math.min(left, .26f + .3f * rbDust.rand()), 0f);
            rbOldP++;
        }
        final float curScroll = textTop - ty;
        while (rbNewP < rbNewN && rbNewS[rbNewP * 3 + 2] <= front) {
            final int o = rbNewP * 3;
            rbNewP++;
            final float y = rbNewS[o + 1];
            if (y < curScroll - dp(2) || y > curScroll + visH + dp(2)) continue; // an off-screen row
            final float qx = tx + rbNewS[o], qy = ty + y;
            rbDust.spawnConverge(qx + (6f + 16f * rbDust.rand()) * dp1, qy + (rbDust.rand() - .5f) * 14f * dp1, qx, qy, Math.min(left, RB_LAG + .04f + .08f * rbDust.rand()), 0f);
        }
        if (t * 1000f >= rbMs) rbCancel();
    }

    // ---------------------------------------------------------------- touch

    private float coverT; // [VOICE-FIELD-COVER]

    private int hit(float x, float y) {
        if (!shown || visT < .6f || coverT > .3f) return -1;
        final float slop = dp(6);
        if (langT > .7f) {
            if (!gearRect.isEmpty() && x >= gearRect.left - slop && x < gearRect.right + dp(4) && y >= gearRect.top - slop && y <= gearRect.bottom + slop) return 7;
            if (!paused && !langRect.isEmpty() && !langHidden && x >= langRect.left - dp(4) && x < langRect.right + dp(4) && y >= langRect.top - slop && y <= langRect.bottom + slop) return 6;
            if (sendTextT > .7f && !busy && !previewSendHidden && !sendTextRect.isEmpty() && x >= sendTextRect.left - dp(4) && x <= sendTextRect.right + slop && y >= sendTextRect.top - slop && y <= sendTextRect.bottom + slop) return 8;
        }
        if (pausedT > .7f && sendT > .7f && !busy && !send.isEmpty() && x >= send.left - slop && x <= send.right + slop && y >= send.top - slop && y <= send.bottom + slop) return 0;
        if (!revert.isEmpty() && revertT > .7f && x >= revert.left - slop && x <= revert.right + slop && y >= revert.top - slop && y <= revert.bottom + slop) return 5;
        if (busy && !pill.isEmpty() && pill.contains(x, y)) return -1;
        if (pausedT > .7f && !pill.isEmpty() && x >= pill.left - slop && x <= pill.right + slop && y >= pill.top - slop && y <= pill.bottom + slop) return x >= chevronX ? 4 : 1;
        if (field.contains(x, y)) return 2;
        return -1;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = false;
                pressed = hit(e.getX(), e.getY());
                if (pressed < 0) return false;
                // user 11-13: the field's text scrolls by hand (the chat behind stays put)
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                dragStartY = e.getY();
                dragStartScroll = scroll;
                if (pressed == 2 && !paused) pressed = 3; // listening: a drag only (no tap action)
                if (pressed == 8 && paused) postDelayed(sendLongPress, android.view.ViewConfiguration.getLongPressTimeout());
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if ((pressed == 2 || pressed == 3 || dragging) && maxScroll > 0) {
                    final float dy = e.getY() - dragStartY;
                    if (!dragging && Math.abs(dy) > touchSlop) {
                        dragging = true;
                        dragStartY = e.getY();
                        dragStartScroll = scroll;
                        pressed = -1;
                    }
                    if (dragging) {
                        manualScroll = Math.max(0, Math.min(maxScroll, dragStartScroll - (e.getY() - dragStartY)));
                        invalidate();
                        return true;
                    }
                }
                if (pressed >= 0 && pressed != 3 && hit(e.getX(), e.getY()) != pressed) {
                    removeCallbacks(sendLongPress);
                    pressed = -1;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP: {
                removeCallbacks(sendLongPress);
                final int p = pressed == 3 ? 2 : pressed; // listening too: a tap edits in place
                pressed = -1;
                if (dragging) {
                    dragging = false;
                    invalidate();
                    return true;
                }
                invalidate();
                if (p >= 0 && hit(e.getX(), e.getY()) == p) {
                    performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    if (p == 0) delegate.onSaveTextToggle();
                    else if (p == 1) delegate.onEnhance();
                    else if (p == 4) delegate.onStylesMenu();
                    else if (p == 5) delegate.onRevert();
                    else if (p == 6) delegate.onLanguageClick();
                    else if (p == 7) delegate.onSpeechSettingsClick();
                    else if (p == 8) delegate.onSendText();
                    else delegate.onFieldTap();
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(sendLongPress);
                pressed = -1;
                dragging = false;
                invalidate();
                return true;
        }
        return false;
    }

    private final Runnable sendLongPress = this::onSendHeld;

    // ---- [VOICE-FIELD-SEND-PREVIEW] the send preview's text source and button anchor
    private boolean previewTextHidden, previewSendHidden;
    private final int[] locTmp = new int[2];

    public MessageSendPreviewSource createSendPreviewSource() {
        return new MessageSendPreviewSource();
    }

    public class MessageSendPreviewSource implements org.telegram.ui.MessageSendPreview.TextSource, org.telegram.ui.MessageSendPreview.SendAnchor {
        @Override
        public void getTextOrigin(float[] out) {
            getLocationOnScreen(locTmp);
            out[0] = locTmp[0] + rbLastTx;
            out[1] = locTmp[1] + rbLastTy;
            out[2] = locTmp[1] + field.top;
            out[3] = locTmp[1] + field.bottom;
        }
        @Override
        public float getTextSize() {
            return textPaint.getTextSize();
        }
        @Override
        public void setTextHidden(boolean hidden) {
            previewTextHidden = hidden;
            invalidate();
        }
        @Override
        public void drawText(Canvas canvas) {
            if (layout == null) return;
            final int a = textPaint.getAlpha();
            textPaint.setAlpha(255);
            layout.draw(canvas);
            textPaint.setAlpha(a);
        }
        private final int[] center = new int[2];
        private boolean haveCenter;

        @Override
        public void getCircleCenter(int[] out) {
            // measured while the button is drawn; once hidden (or the field leaves after the send) the last place stays
            if (!haveCenter || !previewSendHidden && isAttachedToWindow() && !sendTextRect.isEmpty()) {
                getLocationOnScreen(locTmp);
                center[0] = (int) (locTmp[0] + sendTextRect.centerX());
                center[1] = (int) (locTmp[1] + sendTextRect.centerY());
                haveCenter = true;
            }
            out[0] = center[0];
            out[1] = center[1];
        }
        @Override
        public void setHidden(boolean hidden) {
            previewSendHidden = hidden;
            invalidate();
        }
    }

    private void onSendHeld() {
        if (pressed != 8) return;
        pressed = -1; // the release that follows sends nothing
        invalidate();
        try {
            performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP, android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Exception ignore) {}
        delegate.onSendLongPress();
    }
}
