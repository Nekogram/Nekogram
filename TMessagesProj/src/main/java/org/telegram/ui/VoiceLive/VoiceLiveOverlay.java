// [VOICE-LIVE] The live transcript layer of a locked voice recording, a child of the chat's content view placed right
// below the composer (the input island, the record button and the lock / pause controls stay sharp and live above it).
//
//   backdrop  everything below this view (wallpaper, messages, header) re-drawn into a ¼-scale RenderNode and blurred
//             (RenderEffect, 30 dp), then a frosted scrim (Day white 42 %, Night #101216 52 %) and a faint accent glow at
//             the top. Low Power glass / no hardware canvas: an opaque frosted scrim instead of the blur.
//   text      24 dp, left-aligned in a centred column (max 560 dp, 28 dp side margins) from just under the header; new
//             characters fade in (360 ms ease-out cubic, words staggered 45 ms); the visible height and the scroll follow
//             the text smoothly (exponential ease, τ 140 / 120 ms). Taller than the room above the island → it scrolls
//             (drag + fling), 28 dp edge fades; scrolling back to the end resumes following.
//   listening three accent bars right after the last word (gliding to it as the line grows), driven by the speech level
//             with a slow idle breath; they fold away when the recogniser ends.
//   island    a glass capsule (56 dp, r 28, 6 dp padding) under the text with two pills (44 dp, r 22, min 116 dp, equal
//             width): Edit (accent 12 % fill, accent label, pencil) and Send (accent fill, white label, plane). Disabled
//             while there is no text: label 60 %, fill kept. Press: scale 0.95, 160 ms ease-out quint.
//   motion    in:  backdrop 360 ms (.4,0,.2,1), blur radius grows with it; text 460 ms ease-out quint from +14 dp, delay
//                  60 ms; island 520 ms ease-out quint from +18 dp / scale .92, delay 120 ms.
//             out: text + island 200 ms ease-in, backdrop 300 ms after 40 ms; every value leaves from where it is.
package org.telegram.ui.VoiceLive;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.CharacterStyle;
import android.text.style.UpdateAppearance;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;

import java.util.ArrayList;

@SuppressLint("ViewConstructor")
public class VoiceLiveOverlay extends View {

    public interface Delegate {
        void onEditClick();
        void onSendClick();
        /** [VOICE-LIVE-AI] the arrow half of Edit: the AI styles menu, anchored to {@code anchor} (this view's coords) */
        void onEditMenuClick(RectF anchor);
        /** [VOICE-LIVE-REVIEW] ↶: back to the text before the style */
        default void onRevertClick() {}
        /** The input island's top in the parent's coordinates. */
        float getInputTop();
        /** the pause / mic pill's centre y in the parent's coordinates, or -1 */
        default float getPauseCenterY() { return -1; }
        /** [VOICE-LIVE-LANG] the language part of the top-left pill: the language menu */
        default void onLanguageClick() {}
        /** [VOICE-LIVE-LANG] the ⚙ of the top-left pill: the speech settings */
        default void onSettingsClick() {}
        /** The hide animation finished. */
        void onHidden();
    }

    private static final CubicBezierInterpolator BACK_CURVE = new CubicBezierInterpolator(.4, 0, .2, 1);
    private static final CubicBezierInterpolator QUINT = CubicBezierInterpolator.EASE_OUT_QUINT;
    private static final CubicBezierInterpolator OUT_CURVE = new CubicBezierInterpolator(.4, 0, 1, 1);
    private static final float SCALE = .25f;       // backdrop render scale
    private static final float BLUR_DP = 30;
    private static final long FADE_MS = 360, STAGGER_MS = 45;
    // [VOICE-LIVE-TINT] user 11-13: the newest words arrive in the accent with a soft glow and settle into the text colour
    private static final long TINT_MS = 1900; // user 11-13: the newest words a bit bluer for longer
    private static int tintAccent, tintText;
    private static float tintGlow;

    private final Delegate delegate;
    private final Theme.ResourcesProvider rp;
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint placeholderPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scrimPaint = new Paint();
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int fillColor, shadowColor, shadowAlphaSet = -1;
    private int glowKey;
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    // user 11-13: an eased, softer fade — the text stays faintly visible right at the edge (erased to ~86 %, not 100 %)
    private final LinearGradient fadeShader = new LinearGradient(0, 0, 0, 1,
        new int[] { 0xDC000000, 0xC0000000, 0x80000000, 0x38000000, 0x0C000000, 0x00000000 },
        new float[] { 0f, .18f, .42f, .66f, .86f, 1f }, Shader.TileMode.CLAMP);
    private final Matrix fadeMatrix = new Matrix();
    private final Drawable editIcon, sendIcon;
    private final String editLabel, sendLabel;
    private String styleLabel; // [VOICE-LIVE-REVIEW] user 11-13: the chosen style's name replaces "Edit" (with a spinner while it works)

    public void setStyleLabel(String title) {
        styleLabel = title;
        invalidate();
    }

    private String pillLabel() {
        return editLabel; // user 11-13: "Edit" stays; the chosen style shows as its icon after the divider
    }

    private Drawable styleIcon;

    /** the chosen style's icon (emoji / Ai glyph), drawn after the divider instead of the ⌃; null = the ⌃ */
    public void setStyleIcon(Drawable d) {
        if (styleIcon instanceof org.telegram.ui.Components.AnimatedEmojiDrawable) ((org.telegram.ui.Components.AnimatedEmojiDrawable) styleIcon).removeView(this);
        styleIcon = d;
        if (d instanceof org.telegram.ui.Components.AnimatedEmojiDrawable) ((org.telegram.ui.Components.AnimatedEmojiDrawable) d).addView(this);
        invalidate();
    }
    private final String LISTENING = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextListening);
    private String placeholder = LISTENING;
    private String customPlaceholder;
    private org.telegram.ui.Dictation.FitHintText fitHint;

    /** [VOICE-LIVE-LANG] the text shown before any words; null: "Listening…" (e.g. "Downloading model… 20 / 30 MB") */
    public void setPlaceholder(String text) {
        if (java.util.Objects.equals(text, customPlaceholder)) return;
        customPlaceholder = text;
        final String shownText = text != null ? text : LISTENING;
        if (fitHint == null) {
            fitHint = new org.telegram.ui.Dictation.FitHintText(this, placeholderPaint.getTextSize());
            fitHint.setText(shownText, false);
        } else {
            fitHint.setText(shownText, true);
        }
        invalidate();
    }

    // [VOICE-LIVE-LANG] the language pill "🌐 English | ⚙" at the top left, as on voice-to-text: the language heard
    // ("Detecting…" at half alpha until it's known; tap: the language menu) and the speech settings
    private final String DETECTING = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextDetecting);
    private String languageName;
    private float languageKnownT, langLabelW;
    private final RectF langRect = new RectF(), langMainRect = new RectF(), gearRect = new RectF();
    private Drawable globeIcon, gearIcon;
    private boolean langHidden;

    private String[] detected; // debugging: tinylid's last verdict, a pill above the language pill

    public void setDetected(String[] lines) {
        detected = lines;
        invalidate();
    }

    /** the language's name, or null: "Detecting…" */
    public void setLanguage(CharSequence name) {
        languageName = name == null ? null : name.toString();
        if (vText < .01f) { // not on screen yet: shown as it is, no half-alpha fade / width glide
            languageKnownT = languageName != null ? 1f : 0f;
            langLabelW = 0;
        }
        invalidate();
    }
    private LinearGradient listenGrad;
    private int listenGradAccent;
    private boolean listenGradDark, vibrantDark;
    private Paint vibrantPaint;
    private Object listenNodeObj;

    /** user 11-13: "Listening…" reads one even colour — the frost behind it blurred much wider again (a dark left and a
     *  bright bubble on the right no longer make the first letters far darker) */
    @androidx.annotation.RequiresApi(31)
    private android.graphics.RenderNode listenNode(android.graphics.RenderNode src) {
        android.graphics.RenderNode n = (android.graphics.RenderNode) listenNodeObj;
        if (n == null) {
            listenNodeObj = n = new android.graphics.RenderNode("VoiceLiveListen");
            n.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(dp(90) * SCALE, dp(24) * SCALE, Shader.TileMode.CLAMP));
        }
        n.setPosition(0, 0, src.getWidth(), src.getHeight());
        final android.graphics.RecordingCanvas rc = n.beginRecording(src.getWidth(), src.getHeight());
        try {
            rc.drawRenderNode(src);
        } finally {
            n.endRecording();
        }
        return n;
    }
    private boolean barsInMask;
    private final Matrix listenMatrix = new Matrix();

    private Object backdrop; // android.graphics.RenderNode (API 29+), kept untyped for older class loaders
    private float lastBlur = -1;
    private long lastRecord;

    private boolean dark;
    private int textColor, accent = 0xFF3A8FE5;
    private boolean blurOk;

    // text
    private String shownText = "";
    private StaticLayout layout, placeholderLayout;
    private int layoutWidth;
    private final ArrayList<Fade> fades = new ArrayList<>();

    // lifecycle clock
    private boolean showing, hideDone;
    private long shownAt, hiddenAt, lastFrame;
    private float hideBack0, hideText0, hideIsland0;
    private float vBack, vText, vIsland;

    // layout state (smoothed)
    private boolean snap = true;
    private float viewport, scroll, flingV, viewportMax, followMax, topGoal = -1, topCur = -1, oldOriginY, pillsY = -1;
    private boolean snapText, pillsDocked, review;
    private float probeStep, probeLine1;

    public void setReview(boolean r) {
        // user 11-13: nothing moves between the pick and the restyle wave (the review line / late words shifted it)
        holdForRestyle = r;
        invalidate();
    }

    private boolean holdForRestyle;
    private float lastLineTop = -1;
    private long lastTextChange, pillsAt;
    private float pillsT;
    private static final android.view.animation.Interpolator PILLS_IN = new android.view.animation.OvershootInterpolator(1.3f);
    private boolean follow = true;
    private float indX, indY;
    private float levelTarget, level;
    private boolean listening = true;
    private float listeningT = 1f, hasTextT;
    private int topInWindow = -1;

    // geometry of the last frame (hit tests)
    private final RectF textRect = new RectF(), island = new RectF(), editRect = new RectF(), sendRect = new RectF();
    private final RectF editMainRect = new RectF(), menuRect = new RectF(); // [VOICE-LIVE-AI] Edit | ⌄
    private float islandDy, islandScale = 1f;

    // touch
    private int pressed = -1;
    private final float[] pressT = new float[6]; // edit, send, ⌄, ↶, language, ⚙
    private final RectF revertRect = new RectF();
    private float revertK;
    private Drawable revertIcon;
    private float downX, downY, lastY;
    private boolean dragging, scrolling;
    private VelocityTracker velocity;
    private final int touchSlop;

    public VoiceLiveOverlay(Context context, Theme.ResourcesProvider rp, Delegate delegate) {
        super(context);
        this.rp = rp;
        this.delegate = delegate;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        textPaint.setTextSize(dp(21)); // user 11-13: 24 → 22 → 21
        placeholderPaint.setTextSize(dp(21));
        labelPaint.setTextSize(dp(14)); // user 11-13: compact pills, 14, no icons
        labelPaint.setTypeface(AndroidUtilities.bold());
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(dpf2(.66f));
        fadePaint.setShader(fadeShader);
        fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        editIcon = context.getResources().getDrawable(R.drawable.msg_edit).mutate();
        sendIcon = context.getResources().getDrawable(R.drawable.send_plane_24).mutate();
        editLabel = org.telegram.messenger.LocaleController.getString(R.string.Edit);
        sendLabel = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextSendAsText); // user 11-13: clearer than "Send" next to a voice being recorded
        setVisibility(GONE);
    }

    // ---------------------------------------------------------------- api

    public void setAccent(int color) {
        accent = color | 0xFF000000;
    }

    public void show() {
        updateColors();
        shownText = "";
        stableLen = -1;
        layout = null;
        fades.clear();
        follow = true;
        flingV = 0;
        scroll = 0;
        viewportMax = 0;
        followMax = 0;
        topGoal = topCur = -1;
        pillsY = -1;
        pillsDocked = false;
        styleLabel = null;
        setStyleIcon(null);
        review = false;
        holdForRestyle = false;
        pendingText = null;
        editHidden = false;
        busy = false;
        oldLayout = null;
        dust.clear();
        textPaint.setShader(null);
        pillsAt = 0;
        pillsT = 0;
        snap = true;
        level = levelTarget = 0;
        listening = true;
        listeningT = 1f;
        hasTextT = 0;
        pressed = -1;
        java.util.Arrays.fill(pressT, 0);
        languageName = null;
        languageKnownT = 0;
        langLabelW = 0;
        langHidden = false;
        langRect.setEmpty();
        customPlaceholder = null;
        if (fitHint == null) fitHint = new org.telegram.ui.Dictation.FitHintText(this, placeholderPaint.getTextSize());
        fitHint.setText(LISTENING, false);
        showing = true;
        flying = false;
        shownAt = SystemClock.uptimeMillis();
        lastFrame = 0;
        lastRecord = 0;
        setVisibility(VISIBLE);
        invalidate();
    }

    /** [VOICE-LIVE-LANG] the transcript starts over (a language switch waiting for its model): the placeholder again,
     *  laid out as at the start; the next words arrive fresh */
    public void restartText() {
        if (editHidden) pendingText = null;
        shownText = "";
        stableLen = -1;
        layout = null;
        fades.clear();
        follow = true;
        flingV = 0;
        scroll = 0;
        viewportMax = 0;
        followMax = 0;
        topGoal = topCur = -1;
        pillsY = -1;
        pillsDocked = false;
        pillsAt = 0;
        pillsT = 0;
        snap = true;
        listening = true;
        invalidate();
    }

    public void hide() {
        if (flying) return; // [VOICE-LIVE-FLY] the flight ends the layer by itself
        if (!showing) {
            if (getVisibility() != VISIBLE) delegate.onHidden();
            return;
        }
        showing = false;
        hideDone = false;
        hiddenAt = SystemClock.uptimeMillis();
        hideBack0 = vBack;
        hideText0 = vText;
        hideIsland0 = vIsland;
        pressed = -1;
        invalidate();
    }

    public void setLevel(float l) {
        levelTarget = Math.max(0, Math.min(1, l));
    }

    public void setListening(boolean on) {
        listening = on;
        invalidate();
    }

    private String pendingText;

    public void setText(String full) {
        setText(full, -1);
    }

    // [VOICE-LIVE-STABLE] the text up to here is final (tinyasr's committed words + the second pass's); the streaming
    // tail after it may still change and is drawn at half the text colour. -1: all of it is final
    private int stableLen = -1;

    public void setText(String full, int stable) {
        if (full == null) full = "";
        final int st = stable < 0 || stable >= full.length() ? -1 : stable;
        if (st != stableLen) {
            stableLen = st;
            if (full.equals(shownText) && !editHidden) {
                rebuildText();
                invalidate();
            }
        }
        if (editHidden) {
            // user 11-13: while the styles menu is open the layout holds still (the text kept growing under it and the
            // pills moved away from where the menu folds back to); the latest text lands when it closes
            pendingText = full;
            return;
        }
        if (full.equals(shownText)) return;
        final long now = SystemClock.uptimeMillis();
        final String old = shownText;
        int prefix = 0;
        final int max = Math.min(old.length(), full.length());
        while (prefix < max && old.charAt(prefix) == full.charAt(prefix)) prefix++;
        // user 11-13: a revision that re-flows the last line made those (already visible) words fade in again from
        // half alpha and blue — a one-frame blink of the line above. Revised words that were on screen keep their own
        // clock (or count as settled), only truly new words arrive.
        final ArrayList<Fade> before = new ArrayList<>(fades);
        // fades that start past the common prefix are replaced; finished ones are dropped
        for (int i = fades.size() - 1; i >= 0; i--) {
            final Fade f = fades.get(i);
            if (f.start >= prefix || now - f.startTime > TINT_MS + 50) {
                fades.remove(i);
            } else if (f.end > prefix) {
                f.end = prefix;
            }
        }
        // the new tail: word by word, staggered; characters that were already visible (a revision) start half-faded
        int i = prefix, k = 0;
        boolean tailChanged = false;
        while (i < full.length()) {
            int j = i;
            while (j < full.length() && Character.isWhitespace(full.charAt(j))) j++;
            while (j < full.length() && !Character.isWhitespace(full.charAt(j))) j++;
            final Fade f = new Fade();
            f.start = i;
            f.end = j;
            f.startTime = rebuildWave ? now + 200 + k * 28L : now + Math.min(k, 5) * STAGGER_MS; // [VOICE-LIVE-REVIEW] a wave
            f.from = 0f;
            if (!rebuildWave && i < old.length()) { // this spot was already on screen
                f.from = 1f; // never fades in again (no blink)
                // user 11-13: once a word has changed, every word after it counts as fresh too — no white islands
                // between blue ones when the recogniser re-writes the middle of the tail
                if (!tailChanged && !sameWord(old, full, i, j)) tailChanged = true;
                if (!tailChanged) {
                    // the same word, only re-flowed / re-punctuated: it keeps its own clock (or stays settled)
                    long t0 = now - TINT_MS - 100;
                    for (Fade o : before) if (o.start <= i && i < Math.max(o.end, o.start + 1)) { t0 = o.startTime; break; }
                    f.startTime = t0;
                } else {
                    // user 11-13: a word the recogniser changed is the newest one — it turns blue (the previous one
                    // stayed blue while the actual last word came in white)
                    f.startTime = now;
                }
            }
            fades.add(f);
            i = j;
            k++;
        }
        shownText = full;
        lastTextChange = now;
        rebuildText();
        invalidate();
    }

    // ---------------------------------------------------------------- text

    /** the word at [i, j) of {@code full} reads the same in {@code old} at that place (case / punctuation aside) */
    private static boolean sameWord(String old, String full, int i, int j) {
        int oj = i;
        while (oj < old.length() && Character.isWhitespace(old.charAt(oj))) oj++;
        while (oj < old.length() && !Character.isWhitespace(old.charAt(oj))) oj++;
        return norm(old.substring(i, oj)).equals(norm(full.substring(i, j)));
    }

    private static String norm(String w) {
        final StringBuilder b = new StringBuilder(w.length());
        for (int k = 0; k < w.length(); k++) {
            final char c = w.charAt(k);
            if (Character.isLetterOrDigit(c)) b.append(Character.toLowerCase(c));
        }
        return b.toString();
    }

    private static final class Fade {
        int start, end;
        long startTime;
        float from;
    }

    private static long frameNow;

    private static final class FadeSpan extends CharacterStyle implements UpdateAppearance {
        final Fade f;

        FadeSpan(Fade f) {
            this.f = f;
        }

        @Override
        public void updateDrawState(TextPaint tp) {
            final float p = (frameNow - f.startTime) / (float) FADE_MS;
            final float a;
            if (p <= 0) a = f.from;
            else if (p >= 1) a = 1f;
            else a = f.from + (1f - f.from) * (1f - (float) Math.pow(1f - p, 3));
            // accent → text colour, eased, over TINT_MS; a soft accent glow fades with it
            final float q = clamp01(((frameNow - f.startTime) / (float) TINT_MS - .2f) / .8f); // full blue for the first 20 %
            final float t = q * q * (3 - 2 * q);
            final int baseA = tp.getAlpha();
            tp.setColor(androidx.core.graphics.ColorUtils.blendARGB(tintAccent, tintText, t));
            tp.setAlpha((int) (baseA * a));
            if (t < 1f) tp.setShadowLayer(tintGlow, 0, 0, Theme.multAlpha(tintAccent, .55f * (1f - t) * a));
        }
    }

    /** [VOICE-LIVE-STABLE] words still being recognised: the text colour at 50 %, no accent / glow yet */
    private static final class InProgressSpan extends CharacterStyle implements UpdateAppearance {
        @Override
        public void updateDrawState(TextPaint tp) {
            final int a = tp.getAlpha();
            tp.setColor(tintText);
            tp.setAlpha(a / 2);
            tp.clearShadowLayer();
        }
    }

    private void rebuildText() {
        if (layoutWidth <= 0) return;
        if (shownText.isEmpty()) {
            layout = null;
            return;
        }
        final SpannableString s = new SpannableString(shownText);
        for (Fade f : fades) {
            if (f.end > f.start && f.end <= s.length()) {
                // a higher priority: applied before the in-progress span below, which then halves the colour
                s.setSpan(new FadeSpan(f), f.start, f.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE | (1 << Spanned.SPAN_PRIORITY_SHIFT));
            }
        }
        if (stableLen >= 0 && stableLen < s.length()) {
            s.setSpan(new InProgressSpan(), stableLen, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        layout = buildLayout(s, textPaint);
    }

    private StaticLayout buildLayout(CharSequence s, TextPaint paint) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), paint, layoutWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(dp(4), 1f)
            .setIncludePad(false)
            .build();
    }

    private void updateColors() {
        final int white = Theme.getColor(Theme.key_windowBackgroundWhite, rp);
        dark = AndroidUtilities.computePerceivedBrightness(white) < .5f;
        textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp) | 0xFF000000;
        textPaint.setColor(textColor);
        tintText = textColor;
        // a lighter accent at night so the arriving words read on the dark frost; the chat's own accent by day
        tintAccent = dark ? androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFFFFFFFF, .12f) // user 11-13: bluer
            : androidx.core.graphics.ColorUtils.blendARGB(accent, textColor, .32f); // user 11-13: day — a deeper blue (the mid-fade tone), the bright one sat badly on the grey-green wallpaper
        tintGlow = dp(7);
        placeholderPaint.setColor(Theme.multAlpha(textColor, dark ? .42f : .36f));
        blurOk = Build.VERSION.SDK_INT >= 31 && org.telegram.messenger.SharedConfig.getDevicePerformanceClass() != org.telegram.messenger.SharedConfig.PERFORMANCE_CLASS_LOW;
        fillColor = dark ? 0xE6262A31 : 0xE0E9ECF0; // day: a grey frost so the white pills read on it
        shadowColor = dark ? 0x66000000 : 0x24000000;
        shadowAlphaSet = -1;
        glowKey = 0;
        rimPaint.setColor(dark ? 0 : 0x14000000); // user 11-13: no light rim at night
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        final int lw = (int) (columnWidth(w) - dp(28));
        if (lw != layoutWidth && lw > 0) {
            layoutWidth = lw;
            probeStep = probeLine1 = 0;
            placeholderLayout = buildLayout(placeholder, placeholderPaint);
            rebuildText();
        }
        topInWindow = -1;
        if (getParent() instanceof View) { // self-check: the layer must cover the whole chat (top 0, the parent's height)
            final View p = (View) getParent();
            org.telegram.messenger.FileLog.d("VoiceLive: overlay bounds top=" + getTop() + " h=" + h + " parent h=" + p.getHeight()
                + (getTop() != 0 || h != p.getHeight() ? "  ← NOT full-screen: a strip stays unblurred" : " (full-screen ok)"));
        }
    }

    private static float columnLeft(int w) {
        return Math.max(dp(28), (w - dp(560)) / 2f);
    }

    private static float columnWidth(int w) {
        return w - 2 * columnLeft(w);
    }

    // ---------------------------------------------------------------- drawing

    private static float clamp01(float v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    private static float ease(float v, float dt, float target, float tau) {
        return v + (target - v) * (1f - (float) Math.exp(-dt / tau));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        final long now = SystemClock.uptimeMillis();
        final float dt = lastFrame == 0 ? 16 : Math.max(1, Math.min(48, now - lastFrame));
        lastFrame = now;
        frameNow = now;
        final int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        // lifecycle values
        final float textDy;
        final boolean animatingLifecycle;
        if (flying) {
            // [VOICE-LIVE-FLY] the transcript flies into the message field; the frost and the island leave under it
            final float p = clamp01((now - flyStart) / (float) FLY_MS);
            vBack = hideBack0 * (1f - BACK_CURVE.getInterpolation(clamp01(p * 1.15f)));
            vIsland = hideIsland0 * (1f - OUT_CURVE.getInterpolation(clamp01(p * 3.5f)));
            islandDy = dp(8) * clamp01(p * 3.5f);
            vText = 1f;
            textDy = 0;
            animatingLifecycle = true;
            if (p >= 1f) {
                vBack = vText = vIsland = 0;
                if (!hideDone) {
                    hideDone = true;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (showing) return;
                        flying = false;
                        setVisibility(GONE);
                        releaseBackdrop();
                        delegate.onHidden();
                    });
                }
                return;
            }
        } else if (showing) {
            final long t = now - shownAt;
            vBack = BACK_CURVE.getInterpolation(clamp01(t / 360f));
            vText = QUINT.getInterpolation(clamp01((t - 60) / 460f));
            vIsland = QUINT.getInterpolation(clamp01((t - 120) / 520f));
            textDy = (1f - vText) * dp(14);
            islandDy = (1f - vIsland) * dp(18);
            animatingLifecycle = t < 700;
        } else {
            final long t = now - hiddenAt;
            final float fast = OUT_CURVE.getInterpolation(clamp01(t / 200f));
            final float back = BACK_CURVE.getInterpolation(clamp01((t - 40) / 300f));
            vBack = hideBack0 * (1f - back);
            vText = hideText0 * (1f - fast);
            vIsland = hideIsland0 * (1f - fast);
            textDy = -dp(6) * fast;
            islandDy = dp(6) * fast;
            animatingLifecycle = true;
            if (t >= 340) {
                vBack = vText = vIsland = 0;
                if (!hideDone) {
                    hideDone = true;
                    // never detach while the parent is drawing its children
                    AndroidUtilities.runOnUIThread(() -> {
                        if (showing) return;
                        setVisibility(GONE);
                        releaseBackdrop();
                        delegate.onHidden();
                    });
                }
                return;
            }
        }
        islandScale = lerp(.92f, 1f, vIsland);

        // ---- backdrop
        if (vBack > 0.001f) drawBackdrop(canvas, vBack, animatingLifecycle, now);

        // ---- layout
        if (topInWindow < 0) {
            final int[] loc = new int[2];
            getLocationInWindow(loc);
            topInWindow = loc[1];
        }
        final float colLeft = columnLeft(w);
        final float islandH = dp(36), gap = dp(16); // user 11-13: two separate pills under the text
        final float bottomLimit = Math.min(h, delegate.getInputTop() - getTop()) - dp(18);
        final boolean hasText = layout != null && !shownText.trim().isEmpty();
        hasTextT = ease(hasTextT, dt, hasText ? 1f : 0f, 60);
        final Layout content = hasText ? layout : placeholderLayout;
        final float contentH = content != null ? content.getHeight() : dp(30);
        // user 11-13: the text starts lower (about a third down the free room), and the whole block rises as it grows —
        // only when it no longer fits there; up to just under the status bar, then it scrolls. Never moves back down.
        final float langTop = Math.max(0, AndroidUtilities.statusBarHeight - topInWindow) + dp(8);
        final float topMin = langTop + dp(36) + dp(12); // [VOICE-LIVE-LANG] under the language pill
        final float room = Math.max(0, bottomLimit - islandH - gap - topMin);
        final float topRest = Math.max(topMin, topMin + room * .3f - dp(36)); // user 11-13: higher again
        // user 11-13: the block starts rising early — once the text's bottom passes ~58 % of the screen, each new line lifts
        // it (the pills ride along under it), up to the header; only then the text scrolls
        // user 11-13: first the text grows down until the pills reach their bottom line (level with the island button on
        // the right), only then the block starts rising (it used to rise from ~58 % with the pills hanging mid-screen)
        // user 11-13: in review (paused, preview) the pills sit level with the real mic pill on the right (with the keyboard
        // up its line differs from the predicted one); while recording, the predicted line where it will be
        final float pauseCyNow = delegate.getPauseCenterY() - getTop();
        float pillsLineTop = (review && pauseCyNow > 0 ? pauseCyNow : Math.min(h, delegate.getInputTop() - getTop()) - dp(42)) - islandH / 2f;
        // between the pick and the restyle the composer turns into the preview (its top moves): hold the line meanwhile
        if (holdForRestyle && !review && lastLineTop > 0) pillsLineTop = lastLineTop;
        lastLineTop = pillsLineTop;
        final float textBottomCap = Math.min(bottomLimit - islandH - gap, pillsLineTop - gap);
        // user 11-13: the resting top sits on the line grid that ends exactly at the cap, so the pills land on their line
        // together with a whole new line (once) — not a few px short and then nudged by the next line
        // the real line step of the laid-out text (the font-metrics estimate was a few px off: the pills nudged 5–10 px)
        // measured once on a probe layout (the same paint / spacing): constant from the first frame — the grid used to
        // shift when the first real 2-line layout replaced the estimate (the block floated on the first lines)
        if (probeStep <= 0 && layoutWidth > 0) {
            final StaticLayout two = buildLayout("A\nA", textPaint), one = buildLayout("A", textPaint);
            probeStep = two.getLineTop(1) - two.getLineTop(0);
            probeLine1 = one.getHeight();
        }
        final float lineStep = probeStep > 0 ? probeStep : textPaint.getFontMetrics(null) + dp(4);
        final float line1 = probeLine1 > 0 ? probeLine1 : textPaint.getFontMetrics(null);
        float topGrid = topRest;
        if (lineStep > 0 && textBottomCap - line1 > topRest) {
            final int k = (int) Math.floor((textBottomCap - line1 - topRest) / lineStep);
            topGrid = textBottomCap - line1 - k * lineStep; // ≥ topRest by less than one line
        }
        // docked pills (they reached the mic's line) stay there: a restyled, shorter text then sits right above them
        final float topWanted = pillsDocked ? Math.max(topMin, textBottomCap - contentH)
            : Math.max(topMin, Math.min(topGrid, textBottomCap - contentH));
        topGoal = topGoal < 0 ? topWanted : Math.min(topGoal, topWanted);
        topCur = snap || snapText || topCur < 0 ? topGoal : ease(topCur, dt, topGoal, 160);
        final float top = topCur;
        // against the block's TARGET top: with the eased top the room looked short for a moment while the block rose →
        // a scroll of a line or two that then came back (the first lines dipped under the top fade and returned)
        final float maxViewport = Math.max(dp(64), textBottomCap - topGoal); // the text never runs under the pills' line
        // user 11-13: no jumping while recognising — the viewport never shrinks within a session (a revision that drops a
        // line used to pull everything up and back); the text only moves when it starts scrolling
        viewportMax = Math.max(viewportMax, Math.min(contentH, maxViewport));
        final float viewportTarget = viewportMax;
        if (snap || snapText) viewport = viewportTarget;
        else viewport = ease(viewport, dt, viewportTarget, 140);
        final float maxScroll = Math.max(0, contentH - viewport);
        // user 11-13: no up-and-back while recognising — the follow position never goes back down by more than a line
        // when a revision drops a line (a blank line at the bottom is filled by the next words); it only ever moves up
        final float lineH = textPaint.getTextSize() * 1.35f;
        // measured against the viewport's TARGET (the eased viewport lags while growing: that lag isn't a scroll — it left
        // the first line hidden for good), and held only briefly after a change (≤ 900 ms), then it settles
        final float maxScrollTarget = Math.max(0, contentH - viewportTarget);
        final boolean fresh = now - lastTextChange < 900;
        followMax = follow && fresh ? Math.max(maxScrollTarget, Math.min(followMax, maxScrollTarget + lineH)) : maxScrollTarget;
        final float scrollLimit = Math.max(maxScroll, followMax);
        if (follow) {
            scroll = snap || snapText ? followMax : ease(scroll, dt, followMax, 160);
        } else if (!scrolling) {
            if (Math.abs(flingV) > .01f) {
                scroll += flingV * dt;
                flingV *= (float) Math.exp(-dt / 325f);
                if (Math.abs(flingV) <= .01f) flingV = 0;
            }
            if (scroll >= maxScroll - dp(6) && flingV >= 0) {
                follow = true;
                flingV = 0;
            }
        }
        scroll = Math.max(0, Math.min(scrollLimit, scroll));
        textRect.set(colLeft - dp(12), top - dp(8), colLeft + columnWidth(w) + dp(12), top + viewport + dp(8));

        // ---- text
        if (flying && layout != null) {
            drawFlight(canvas, colLeft, top, now);
        } else if (vText > 0.001f && content != null) {
            if (oldLayout != null || !dust.isEmpty()) {
                // [VOICE-LIVE-REVIEW] the old text dissolves where it was; the new one already sits at its final place
                canvas.save();
                canvas.translate(colLeft, oldOriginY);
                if (oldLayout != null) drawOldText(canvas, now);
                drawDust(canvas, now);
                canvas.restore();
            }
            // user 11-13: once the text scrolls, the lines going up stay visible up to the very top of the screen, fading
            // out there (they were cut hard at the status bar's height)
            final float clipTop = scroll > .5f ? -getTop() : top - dp(4);
            final int layer = canvas.saveLayerAlpha(textRect.left, Math.min(textRect.top, clipTop) + textDy, textRect.right, textRect.bottom + textDy, (int) (255 * vText));
            canvas.translate(0, textDy);
            canvas.save();
            canvas.clipRect(textRect.left, clipTop, textRect.right, top + Math.max(viewport, viewportMax) + dp(6)); // no half line while growing
            canvas.translate(colLeft, top - scroll);
            if (hasTextT < .999f && placeholderLayout != null) {
                // user 11-13: "Listening…" is cut out of the frosted chat itself — the blurred backdrop seen through the
                // letters, lifted (brighter by night / deeper by day) and more saturated: its colour always belongs to
                // what's behind instead of a fixed gradient laid over it
                final float pa = (dark ? .9f : .85f) * (1f - hasTextT);
                if (fitHint == null) {
                    fitHint = new org.telegram.ui.Dictation.FitHintText(this, placeholderPaint.getTextSize());
                    fitHint.setText(customPlaceholder != null ? customPlaceholder : LISTENING, false);
                }
                fitHint.shown();
                if (backdrop != null && Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated()) {
                    final int mask = canvas.saveLayer(-colLeft, scroll - top - textDy, getWidth() - colLeft, scroll - top - textDy + getHeight(), null);
                    placeholderPaint.setShader(null);
                    fitHint.draw(canvas, 0, layoutWidth, placeholderLayout.getHeight() / 2f,
                        placeholderPaint.getTextSize(), 0xFFFFFFFF, null, (int) (255 * pa));
                    if (vibrantPaint == null || vibrantDark != dark) {
                        vibrantDark = dark;
                        final android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
                        cm.setSaturation(2.2f);
                        final float k = dark ? 1.45f : .5f, o = dark ? 72f : -4f; // flatter: dark spots lift more
                        final android.graphics.ColorMatrix lift = new android.graphics.ColorMatrix(new float[] {
                            k, 0, 0, 0, o,  0, k, 0, 0, o,  0, 0, k, 0, o,  0, 0, 0, 1, 0 });
                        cm.postConcat(lift);
                        vibrantPaint = new Paint();
                        vibrantPaint.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
                        vibrantPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
                    }
                    final int tint = canvas.saveLayer(-colLeft, scroll - top - textDy, getWidth() - colLeft, scroll - top - textDy + getHeight(), vibrantPaint);
                    canvas.save();
                    canvas.translate(-colLeft, scroll - top - textDy);
                    canvas.scale(1f / SCALE, 1f / SCALE);
                    canvas.drawRenderNode(listenNode((android.graphics.RenderNode) backdrop));
                    canvas.restore();
                    canvas.restoreToCount(tint);
                    canvas.restoreToCount(mask);
                } else {
                    placeholderPaint.setShader(null);
                    final float fallbackA = (dark ? .42f : .36f) * (1f - hasTextT);
                    fitHint.draw(canvas, 0, layoutWidth, placeholderLayout.getHeight() / 2f,
                        placeholderPaint.getTextSize(), textColor | 0xFF000000, null, (int) (255 * fallbackA));
                }
            }
            // (the old text and its dust are drawn at their own place below, outside this clip)
            if (busy) applyShimmer(now);
            if (layout != null) layout.draw(canvas);
            if (busy) textPaint.setShader(null);

            if (hasText) drawIndicator(canvas, layout, dt, now); // user 11-13: no bars during "Listening…", blue after the text
            canvas.restore();
            // edge fades of the scrolled text
            if (scroll > .5f) {
                final float k = Math.min(1f, scroll / dp(40));
                drawFade(canvas, textRect.left, clipTop, textRect.right, top + dp(30), false, k);
            }
            if (!follow && maxScroll - scroll > .5f) { // user 11-13: never while following — it blinked the new line
                final float k = Math.min(1f, (maxScroll - scroll) / dp(28));
                drawFade(canvas, textRect.left, top + viewport - dp(28), textRect.right, top + viewport + dp(6), true, k);
            }
            canvas.restoreToCount(layer);
        }

        // ---- island
        // user 11-13: the pills sit under the text with a gap (the viewport only grows, so they only ever move down)
        // user 11-13: at the bottom the pills sit level with the pause / mic pill on the right; they glide when the text
        // re-forms (restyle), never jump
        // user 11-13: the line of the island button on the right once recording stops (the mic over the preview) — also
        // while recording, where the pause pill sits higher; measured on the device: 42 dp above the composer's top
        final float pillsMax = pillsLineTop;
        // user 11-13: once the pills reach their bottom line they stay put there (they floated with the text's easing)
        float pillsTarget = Math.min(top + viewport + gap, pillsMax);
        if (pillsTarget >= pillsMax - dp(1)) pillsDocked = true;
        if (pillsDocked) pillsTarget = pillsMax;
        // (during a restyle they move with the new text — quicker, so they arrive as it forms, not after)
        final boolean rebuilding = oldLayout != null || now - rebuildStart < 600;
        // user 11-13: in step with the text — the same eased top / viewport, no own easing (a separate ease made them
        // drift a pixel or two against the text); only a restyle (the text snaps) glides them
        pillsY = pillsY < 0 || snap ? pillsTarget : rebuilding ? ease(pillsY, dt, pillsTarget, 90) : pillsTarget;
        snapText = false;
        drawIsland(canvas, w, pillsY, islandH, dt, hasText);
        // right over the text ("Listening…"), rising with the block, up to the header
        drawLanguagePill(canvas, colLeft - dp(2), Math.max(langTop, top - dp(12) - dp(36)), dt);

        snap = false;
        invalidate(); // the bars breathe and the backdrop follows the chat: every frame while shown
    }

    // ---------------------------------------------------------------- [VOICE-LIVE-FLY]

    private static final long FLY_MS = 620;
    private static final CubicBezierInterpolator FLY_CURVE = new CubicBezierInterpolator(.3, 0, .1, 1);
    private boolean flying;
    private long flyStart;
    private final RectF flyField = new RectF();
    private float flyScale = 1f;

    /** Stops listening and flies the visible transcript into {@code field} (root coordinates); returns when the field
     *  should take the real text (the flying copy cross-fades into it). */
    public long flyTo(RectF field, float fieldTextSize) {
        if (!showing || layout == null || shownText.trim().isEmpty()) {
            hide();
            return 0;
        }
        showing = false;
        flying = true;
        hideDone = false;
        flyStart = SystemClock.uptimeMillis();
        flyField.set(field);
        flyScale = fieldTextSize / textPaint.getTextSize();
        hideBack0 = vBack;
        hideIsland0 = vIsland;
        pressed = -1;
        follow = false;
        flingV = 0;
        try { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); } catch (Throwable ignore) {}
        invalidate();
        return (long) (FLY_MS * .74f);
    }

    /** [VOICE-LIVE-AI] what the styles menu's glass blurs: this layer's frosted chat (menu = root coordinates) */
    public void drawMenuBackdrop(Canvas canvas) {
        if (getVisibility() != VISIBLE) return;
        canvas.save();
        canvas.translate(getLeft(), getTop());
        drawBackdrop(canvas, Math.max(vBack, .001f), false, SystemClock.uptimeMillis());
        canvas.restore();
    }

    private void drawFlight(Canvas canvas, float colLeft, float top, long now) {
        final float p = clamp01((now - flyStart) / (float) FLY_MS);
        final float e = FLY_CURVE.getInterpolation(p);
        // the visible block's bottom-left glides onto the field's text area, shrinking to the field's size on a small arc
        final float s = lerp(1f, flyScale, e);
        final float x = lerp(colLeft, flyField.left, e);
        final float b = lerp(top + viewport, flyField.bottom, e) - dp(26) * (float) Math.sin(Math.PI * e);
        final float alpha = p < .74f ? 1f : 1f - (p - .74f) / .26f;
        final float glow = (float) Math.sin(Math.PI * Math.min(1f, p * 1.15f));
        final int layer = canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), (int) (255 * clamp01(alpha)));
        canvas.translate(x, b);
        canvas.scale(s, s);
        canvas.translate(0, -viewport);
        canvas.clipRect(-dp(8), -dp(6), layoutWidth + dp(24), viewport + dp(8));
        canvas.translate(0, -scroll);
        // a blue light runs through the words while they fly
        final int base = textPaint.getColor();
        textPaint.setColor(androidx.core.graphics.ColorUtils.blendARGB(textColor, tintAccent, .6f * glow));
        textPaint.setShadowLayer(dp(10), 0, 0, Theme.multAlpha(tintAccent, .75f * glow));
        layout.draw(canvas);
        textPaint.clearShadowLayer();
        textPaint.setColor(base);
        canvas.restoreToCount(layer);
    }

    // ---------------------------------------------------------------- [VOICE-LIVE-REVIEW] restyle in place

    private boolean busy, rebuildWave;
    private long busyStart, rebuildStart;
    private StaticLayout oldLayout;
    private final ArrayList<float[]> dust = new ArrayList<>(); // x, y, vx, vy, born, life, colour, size
    private final Paint dustPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint eraser = new Paint();
    private static final long REBUILD_SWEEP = 520;

    /** The AI is working on the text: a light runs through the words. */
    public void setBusy(boolean b) {
        if (busy == b) return;
        busy = b;
        busyStart = SystemClock.uptimeMillis();
        if (!b) textPaint.setShader(null);
        invalidate();
    }

    private void applyShimmer(long now) {
        final float band = Math.max(dp(140), layoutWidth * .45f);
        final float x = -band + ((now - busyStart) % 1300) / 1300f * (layoutWidth + 2 * band);
        textPaint.setShader(new LinearGradient(x, 0, x + band, 0,
            new int[] { textColor, Theme.multAlpha(tintAccent, 1f), textColor }, new float[] { 0f, .5f, 1f }, Shader.TileMode.CLAMP));
    }

    /** The restyled text replaces the old one: the old words break into accent stardust along a left → right sweep,
     *  the new ones form word by word behind it (the voice-to-text rebuild, drawn in this layer). */
    public void rebuildTo(String newText) {
        if (newText == null) return;
        final long now = SystemClock.uptimeMillis();
        oldLayout = layout;
        rebuildStart = now;
        if (holdForRestyle) review = true; // the pills move to the mic's line together with the new text
        // user 11-13: the new text goes straight to its final place (as if it had been dictated so) — no shift
        // afterwards; the old one dissolves at its own place; the pills glide to their new spot
        oldOriginY = (topCur < 0 ? 0 : topCur) - scroll;
        topGoal = topCur = -1;
        viewportMax = 0;
        followMax = 0;
        follow = true;
        flingV = 0;
        snapText = true; // (docked pills stay on the mic's line; the new text is placed right above them)
        if (oldLayout != null) {
            final java.util.Random r = new java.util.Random();
            final int[] tones = {
                tintAccent, androidx.core.graphics.ColorUtils.blendARGB(tintAccent, 0xFFFFFFFF, .45f),
                androidx.core.graphics.ColorUtils.blendARGB(tintAccent, 0xFF5FE0FF, .5f), 0xFFFFFFFF };
            for (int i = 0; i < oldLayout.getLineCount(); i++) {
                final float l = oldLayout.getLineLeft(i), rr = oldLayout.getLineRight(i);
                final float t = oldLayout.getLineTop(i), b = oldLayout.getLineBottom(i);
                final int n = (int) Math.min(140, (rr - l) / dp(2.6f));
                for (int k = 0; k < n; k++) {
                    final float x = l + r.nextFloat() * (rr - l);
                    final float y = t + (b - t) * (.2f + .6f * r.nextFloat());
                    final float born = now + (x / Math.max(1, layoutWidth)) * REBUILD_SWEEP;
                    // user 11-13: finer dust
                    dust.add(new float[] { x, y, (r.nextFloat() - .5f) * dp(36) / 1000f, -(dp(10) + r.nextFloat() * dp(34)) / 1000f,
                        born, 480 + r.nextFloat() * 380, tones[r.nextInt(tones.length)], dpf2(.45f) + r.nextFloat() * dpf2(.75f) });
                }
            }
        }
        // the new text forms as a wave (word by word), starting under the sweep
        shownText = "";
        fades.clear();
        rebuildWave = true;
        setText(newText);
        rebuildWave = false;
        // user 11-13: no empty moment — each new word forms right as the sweep passes its place (the old one dissolves
        // there at the same instant), one continuous wave over the whole text
        if (layout != null) {
            for (Fade f : fades) {
                if (f.start >= shownText.length()) continue;
                // a word forms once the sweep has fully passed it (its right end + the eraser's soft band): the old
                // and the new words never overlap
                final float xe = layout.getPrimaryHorizontal(Math.max(f.start, Math.min(f.end, shownText.length()) - 1)) + dp(60);
                f.startTime = now + (long) (clamp01(xe / Math.max(1, layoutWidth + dp(120))) * REBUILD_SWEEP) + 60;
                f.from = 0f;
            }
        }
        invalidate();
    }

    private void drawOldText(Canvas canvas, long now) {
        final float p = clamp01((now - rebuildStart) / (float) REBUILD_SWEEP);
        if (p >= 1f) {
            oldLayout = null;
            return;
        }
        final float band = dp(60);
        final float sx = -band + p * (layoutWidth + 2 * band);
        final int l = canvas.saveLayer(-dp(10), -dp(10), layoutWidth + dp(30), oldLayout.getHeight() + dp(10), null);
        oldLayout.draw(canvas);
        eraser.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        eraser.setShader(new LinearGradient(sx - band, 0, sx + band, 0, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP));
        canvas.drawRect(-dp(10), -dp(10), layoutWidth + dp(30), oldLayout.getHeight() + dp(10), eraser);
        canvas.restoreToCount(l);
    }

    private void drawDust(Canvas canvas, long now) {
        for (int i = dust.size() - 1; i >= 0; i--) {
            final float[] d = dust.get(i);
            final float age = now - d[4];
            if (age < 0) continue;
            if (age > d[5]) { dust.remove(i); continue; }
            final float q = age / d[5];
            final float a = q < .15f ? q / .15f : 1f - (q - .15f) / .85f;
            dustPaint.setColor((int) d[6]);
            dustPaint.setAlpha((int) (255 * clamp01(a)));
            canvas.drawCircle(d[0] + d[2] * age, d[1] + d[3] * age, d[7] * (1f - .4f * q), dustPaint);
        }
    }

    private void drawFade(Canvas canvas, float l, float t, float r, float b, boolean bottom, float k) {
        fadeMatrix.reset();
        if (bottom) {
            fadeMatrix.setScale(1, -(b - t));
            fadeMatrix.postTranslate(0, b);
        } else {
            fadeMatrix.setScale(1, b - t);
            fadeMatrix.postTranslate(0, t);
        }
        fadeShader.setLocalMatrix(fadeMatrix);
        fadePaint.setAlpha((int) (255 * k));
        canvas.drawRect(l, t, r, b, fadePaint);
    }

    private void drawIndicator(Canvas canvas, Layout l, float dt, long now) {
        drawIndicator(canvas, l, dt, now, tintAccent, 1f);
    }

    private void drawIndicator(Canvas canvas, Layout l, float dt, long now, int color, float alphaK) {
        listeningT = ease(listeningT, dt, listening ? 1f : 0f, 80);
        if (l == null || listeningT < .01f) return;
        final int line = l.getLineCount() - 1;
        final float tx = l.getLineRight(line) + dp(10);
        final float ty = l.getLineBaseline(line) - textPaint.getTextSize() * .34f;
        // user 11-13: the bars jump to the end of the text in one frame (gliding behind the words looked busy)
        indX = tx;
        indY = ty;
        level = ease(level, dt, levelTarget, levelTarget > level ? 60 : 220);
        final float bw = dpf2(2.2f), bg = dpf2(2f); // user 11-13: a small accent indicator, smaller again
        final float sec = now / 1000f;
        barPaint.setColor(color);
        barPaint.setAlpha((int) (Color.alpha(color) * listeningT * alphaK));
        for (int i = 0; i < 3; i++) {
            final float osc = .5f + .5f * (float) Math.sin(sec * 2 * Math.PI * 1.6 + i * 1.9);
            final float idle = .16f + .10f * (float) Math.sin(sec * 2 * Math.PI * .7 + i * 1.3);
            final float e = clamp01(idle + level * (.45f + .55f * osc));
            final float bh = lerp(dp(2.5f), dp(10.5f), e) * lerp(.4f, 1f, listeningT);
            final float x = indX + i * (bw + bg);
            AndroidUtilities.rectTmp.set(x, indY - bh / 2f, x + bw, indY + bh / 2f);
            canvas.drawRoundRect(AndroidUtilities.rectTmp, bw / 2f, bw / 2f, barPaint);
        }
    }

    private final android.graphics.Path chevronPath = new android.graphics.Path();
    private final Paint chevronStroke = new Paint(Paint.ANTI_ALIAS_FLAG);

    private void drawIsland(Canvas canvas, int w, float islandTop, float islandH, float dt, boolean enabled) {
        for (int i = 0; i < pressT.length; i++) pressT[i] = ease(pressT[i], dt, pressed == i ? 1f : 0f, pressed == i ? 40 : 70);
        revertK = ease(revertK, dt, styleIcon != null && !busy ? 1f : 0f, 90);
        // user 11-13: two separate glass pills, left under the text — [Edit | ⌄] (⌄ = AI styles) and [Send as text]
        final float editW = labelPaint.measureText(pillLabel()), sendW = labelPaint.measureText(sendLabel);
        // user 11-13: the Enhance pill's metrics — label, 12, divider 1 × 18, 8, ⌃ 14, 10
        final float left = columnLeft(w) - dp(2), menuW = dp(1) + dp(8) + dp(14) + dp(10) + (styleIcon != null ? dp(4) : 0); // user 11-13: a couple of px left; a style's icon gets a bit more room on its right
        // user 11-13: the pill's width glides ("Edit" → "Viking ⟳" → "Viking"): the ⌃ and the divider used to jump = a blink
        final float editMainW = dp(14) + editW + dp(12);
        editMainWAnim = editMainWAnim <= 0 ? editMainW : ease(editMainWAnim, dt, editMainW, 110);
        editMainRect.set(left, islandTop, left + editMainWAnim, islandTop + islandH);
        menuRect.set(editMainRect.right, islandTop, editMainRect.right + menuW, islandTop + islandH);
        editRect.set(editMainRect.left, islandTop, menuRect.right, islandTop + islandH);
        // user 11-13: once a style is applied, a round ↶ (back to the text before it) comes in between, as on voice-to-text
        final float rvW = islandH * revertK;
        revertRect.set(editRect.right + dp(8), islandTop, editRect.right + dp(8) + islandH, islandTop + islandH);
        final float sendL = editRect.right + dp(8) + (rvW + dp(8)) * revertK;
        sendRect.set(sendL, islandTop, sendL + sendW + dp(32), islandTop + islandH);
        island.set(editRect.left, islandTop, sendRect.right, islandTop + islandH);
        if (vIsland <= 0.001f) return;
        // user 11-13: no pills before there's text; with the first words they open from 60 % with a soft overshoot
        if (enabled && pillsAt == 0) pillsAt = SystemClock.uptimeMillis();
        final float pt = pillsAt == 0 ? 0f : clamp01((SystemClock.uptimeMillis() - pillsAt) / 460f);
        pillsT = flying || !showing ? pillsT : PILLS_IN.getInterpolation(pt);
        if (pillsT <= .001f) return;
        final float alpha = (showing ? clamp01(vIsland * 1.6f) : vIsland) * clamp01(pillsT * 1.8f);
        final float contentA = alpha * lerp(.6f, 1f, hasTextT);
        canvas.save();
        canvas.translate(0, islandDy);
        final float ps = islandScale * lerp(.6f, 1f, pillsT);
        canvas.scale(ps, ps, island.left, island.centerY());
        curPillScale = ps;
        final int fg = dark ? 0xFFFFFFFF : textColor;
        // Edit | ⌄ — user 11-13: a press scales the whole pill, its label and ⌃ with it
        final float pe = Math.max(pressT[0], pressT[2]);
        if (editHidden) {
            // user 11-13: the menu draws the pill's glass; its label / ⌃ come back right away as the menu folds in
            final float k = clamp01(1f - editMenuK / .35f);
            if (k > 0.01f) drawEditContent(canvas, editRect, fg, contentA * k);
        } else {
            canvas.save();
            final float se = 1f - .05f * pe;
            canvas.scale(se, se, editRect.centerX(), editRect.centerY());
            drawGlassPill(canvas, editRect, pe, alpha, se);
            drawEditContent(canvas, editRect, fg, contentA);
            canvas.restore();
        }
        if (revertK > 0.01f) {
            canvas.save();
            final float rs = (1f - .05f * pressT[3]) * lerp(.6f, 1f, revertK);
            canvas.scale(rs, rs, revertRect.centerX(), revertRect.centerY());
            drawGlassPill(canvas, revertRect, pressT[3], alpha * revertK, rs);
            if (revertIcon == null) revertIcon = getContext().getResources().getDrawable(R.drawable.chats_undo).mutate();
            revertIcon.setColorFilter(new PorterDuffColorFilter(fg, PorterDuff.Mode.SRC_IN));
            revertIcon.setAlpha((int) (255 * contentA * revertK));
            final int is = dp(22);
            revertIcon.setBounds((int) (revertRect.centerX() - is / 2f), (int) (revertRect.centerY() - is / 2f), (int) (revertRect.centerX() + is / 2f), (int) (revertRect.centerY() + is / 2f));
            revertIcon.draw(canvas);
            canvas.restore();
        }
        // Send as text — while the menu grows out of Edit, it steps aside (its rim peeked at the menu's edge)
        // fully back well before the menu ends (no light pop when it hands over), gone only while the menu is wide
        // (no fade after all: a half-transparent dark pill showed the lighter frost through it — a light blink)
        final float sendK = 1f;
        if (sendK > 0.01f) {
        canvas.save();
        final float ss = 1f - .05f * pressT[1];
        canvas.scale(ss, ss, sendRect.centerX(), sendRect.centerY());
        drawGlassPill(canvas, sendRect, pressT[1], alpha * sendK, ss);
        drawLabel(canvas, sendLabel, sendRect.left + dp(16), sendRect.centerY(), fg, contentA * sendK); // user 11-13: no blue label
        canvas.restore();
        }
        canvas.restore();
    }

    // ---------------------------------------------------------------- [VOICE-LIVE-LANG] the language pill

    private final RectF island0 = new RectF();

    private void drawLanguagePill(Canvas canvas, float left, float top, float dt) {
        languageKnownT = ease(languageKnownT, dt, languageName != null ? 1f : 0f, 90);
        final String label = languageName != null ? languageName : DETECTING;
        final float lw = labelPaint.measureText(label);
        langLabelW = langLabelW <= 0 ? lw : ease(langLabelW, dt, lw, 110);
        // the voice-to-text pill's metrics: 10, 🌐 20, 6, label, 12, divider 1, 8, ⚙ 20, 9
        final float h = dp(36);
        final float divX = left + dp(10) + dp(20) + dp(6) + langLabelW + dp(12);
        langRect.set(left, top, divX + dp(1) + dp(8) + dp(20) + dp(9), top + h);
        langMainRect.set(left, top, divX, top + h);
        gearRect.set(divX, top, langRect.right, top + h);
        final float alpha = vText;
        if (alpha <= 0.001f) return;
        final int fg = dark ? 0xFFFFFFFF : textColor;
        org.telegram.ui.Dictation.DictationOverlay.drawDetectedPill(canvas, detected, left, top - dp(8), fg, dark, alpha);
        final float press = Math.max(pressT[4], pressT[5]);
        canvas.save();
        canvas.translate(0, -dp(6) * (1f - vText));
        if (langHidden) {
            // the language menu draws the pill's glass while it's open
            drawLanguageContent(canvas, langRect, fg, alpha);
        } else {
            final float ps = 1f - .04f * press;
            canvas.scale(ps, ps, langRect.centerX(), langRect.centerY());
            final float s0 = curPillScale, dy0 = islandDy;
            island0.set(island);
            curPillScale = 1f;
            islandDy = 0;
            island.set(langRect);
            drawGlassPill(canvas, langRect, press, alpha, ps);
            curPillScale = s0;
            islandDy = dy0;
            island.set(island0);
            drawLanguageContent(canvas, langRect, fg, alpha);
        }
        canvas.restore();
    }

    /** "🌐 English | ⚙" inside {@code r} */
    private void drawLanguageContent(Canvas canvas, RectF r, int fg, float a) {
        if (globeIcon == null) {
            globeIcon = getContext().getResources().getDrawable(R.drawable.msg_language).mutate();
            gearIcon = getContext().getResources().getDrawable(R.drawable.msg_settings).mutate();
        }
        final float cy = r.centerY();
        globeIcon.setColorFilter(new PorterDuffColorFilter(fg, PorterDuff.Mode.SRC_IN));
        globeIcon.setAlpha((int) (255 * a));
        final int gl = (int) (r.left + dp(10)), gt = (int) (cy - dp(10));
        globeIcon.setBounds(gl, gt, gl + dp(20), gt + dp(20));
        globeIcon.draw(canvas);
        final float divX = r.right - dp(9) - dp(20) - dp(8) - dp(1);
        canvas.save();
        canvas.clipRect(r.left, r.top, divX - dp(4), r.bottom); // never under the ⚙ while the pill re-sizes
        drawLabel(canvas, languageName != null ? languageName : DETECTING, r.left + dp(10) + dp(20) + dp(6), cy, fg, a * lerp(.5f, 1f, languageKnownT));
        canvas.restore();
        pillPaint.setColor(fg);
        pillPaint.setAlpha((int) (255 * .14f * a));
        canvas.drawRect(divX, cy - dp(9), divX + dpf2(1), cy + dp(9), pillPaint);
        gearIcon.setColorFilter(new PorterDuffColorFilter(fg, PorterDuff.Mode.SRC_IN));
        gearIcon.setAlpha((int) (255 * a));
        final int gx = (int) (r.right - dp(9) - dp(10)), gy = (int) cy;
        gearIcon.setBounds(gx - dp(10), gy - dp(10), gx + dp(10), gy + dp(10));
        gearIcon.draw(canvas);
    }

    /** the language pill's glass in this view's coordinates */
    public void getLanguagePillRect(RectF out) {
        out.set(langRect);
    }

    /** while the language menu grows out of it, the menu draws the pill: this layer leaves out its glass */
    public void setLanguagePillHidden(boolean hidden) {
        langHidden = hidden;
        invalidate();
    }

    /** the language pill's content as a view (the menu draws it while it morphs); laid over the pill, itself invisible */
    public View createLanguagePillContent() {
        return new View(getContext()) {
            @Override
            protected void onDraw(@NonNull Canvas canvas) {
                AndroidUtilities.rectTmp.set(0, 0, getWidth(), getHeight());
                drawLanguageContent(canvas, AndroidUtilities.rectTmp, dark ? 0xFFFFFFFF : textColor, 1f);
            }
        };
    }

    private int hitLanguage(float x, float y) {
        if (vText < .7f || langRect.isEmpty() || langHidden) return -1;
        final float slop = dp(4);
        if (y < langRect.top - slop || y > langRect.bottom + slop || x < langRect.left - slop || x > langRect.right + slop) return -1;
        return x >= gearRect.left - dp(4) ? 5 : 4;
    }

    private final Paint glassLight = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassReflect = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** one glass pill in the Enhance island's recipe (user 11-13): a translucent glass fill over the frost, a soft
     *  shadow, a light inner rim at the top and a faint accent reflection along the bottom; press: scale .95 + tint */
    private void drawGlassPill(Canvas canvas, RectF r, float press, float alpha, float s) {
        canvas.save();
        final float rad = r.height() / 2f;
        // user 11-13: the header islands' recipe — night: the page-tinted island glass + its top / bottom light rim and
        // accent rings, no wide shadow; day: white with a hairline and a barely-there contact shadow
        if (dark) {
            fillPaint.clearShadowLayer();
            // user 11-13: colour like the round pause / once pills — the chat behind is seen through the pill as its own
            // blur with the saturation lifted (vibrancy), under a light island tint; not the grey frost
            if (backdrop != null && Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated()) {
                if (pillVibrant == null) {
                    final android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
                    cm.setSaturation(1.7f); // user 11-13: a touch less tint
                    final float k = .95f; // user 11-13: not lighter than the round pills on the right (+2 %, +1 %, +1 %)
                    cm.postConcat(new android.graphics.ColorMatrix(new float[] { k, 0, 0, 0, 0, 0, k, 0, 0, 0, 0, 0, k, 0, 0, 0, 0, 0, 1, 0 }));
                    pillVibrant = new Paint();
                    pillVibrant.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
                }
                pillVibrant.setAlpha((int) (255 * alpha));
                canvas.save();
                clipPill.rewind();
                clipPill.addRoundRect(r, rad, rad, android.graphics.Path.Direction.CW);
                canvas.clipPath(clipPill);
                // undo the pill's own transforms (press scale, the row's scale, its dy) → screen space for the backdrop
                canvas.scale(1f / s, 1f / s, r.centerX(), r.centerY());
                canvas.scale(1f / curPillScale, 1f / curPillScale, island.left, island.centerY());
                canvas.translate(0, -islandDy);
                final int l = canvas.saveLayer(0, 0, getWidth(), getHeight(), pillVibrant);
                canvas.scale(1f / SCALE, 1f / SCALE);
                canvas.drawRenderNode((android.graphics.RenderNode) backdrop);
                canvas.restoreToCount(l);
                canvas.restore();
            }
            fillPaint.setColor(Theme.multAlpha(0xFF262A31, .55f * alpha));
            canvas.drawRoundRect(r, rad, rad, fillPaint);
            glassLight.setShader(null);
            glassLight.setStyle(Paint.Style.STROKE);
            glassLight.setStrokeWidth(dpf2(.66f));
            glassLight.setColor(Theme.multAlpha(0xFFFFFFFF, .12f * alpha));
            AndroidUtilities.rectTmp.set(r);
            AndroidUtilities.rectTmp.inset(dpf2(.33f), dpf2(.33f));
            canvas.drawRoundRect(AndroidUtilities.rectTmp, rad, rad, glassLight);
            // user 11-13: a darker outline along the round sides (as on the other islands), fading out to top / bottom
            sideRim.setStyle(Paint.Style.STROKE);
            sideRim.setStrokeWidth(dpf2(1f));
            final int dk = Theme.multAlpha(0xFF000000, .19f * alpha); // user 11-13: was .42 — too much, then .22
            sideRim.setShader(new LinearGradient(r.left, 0, r.right, 0, new int[] { dk, dk & 0x00FFFFFF, dk & 0x00FFFFFF, dk },
                new float[] { 0f, Math.min(.45f, rad / r.width() * 1.1f), Math.max(.55f, 1f - rad / r.width() * 1.1f), 1f }, Shader.TileMode.CLAMP));
            AndroidUtilities.rectTmp.set(r);
            AndroidUtilities.rectTmp.inset(-dpf2(.5f), -dpf2(.5f));
            canvas.drawRoundRect(AndroidUtilities.rectTmp, rad + dpf2(.5f), rad + dpf2(.5f), sideRim);
        } else {
            // user 11-13: day — the message field's glass: the frosted chat seen through (a little lifted), a white
            // veil, a light highlight along the top and a hairline; no shadow (it looked dirty)
            fillPaint.clearShadowLayer();
            if (backdrop != null && Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated()) {
                if (pillVibrantDay == null) {
                    final android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
                    cm.setSaturation(1.3f);
                    final float k = 1.04f;
                    cm.postConcat(new android.graphics.ColorMatrix(new float[] { k, 0, 0, 0, 14, 0, k, 0, 0, 14, 0, 0, k, 0, 14, 0, 0, 0, 1, 0 }));
                    pillVibrantDay = new Paint();
                    pillVibrantDay.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
                }
                pillVibrantDay.setAlpha((int) (255 * alpha));
                canvas.save();
                clipPill.rewind();
                clipPill.addRoundRect(r, rad, rad, android.graphics.Path.Direction.CW);
                canvas.clipPath(clipPill);
                canvas.scale(1f / s, 1f / s, r.centerX(), r.centerY());
                canvas.scale(1f / curPillScale, 1f / curPillScale, island.left, island.centerY());
                canvas.translate(0, -islandDy);
                final int l = canvas.saveLayer(0, 0, getWidth(), getHeight(), pillVibrantDay);
                canvas.scale(1f / SCALE, 1f / SCALE);
                canvas.drawRenderNode((android.graphics.RenderNode) backdrop);
                canvas.restoreToCount(l);
                canvas.restore();
            }
            fillPaint.setColor(Theme.multAlpha(0xFFFFFFFF, .62f * alpha));
            canvas.drawRoundRect(r, rad, rad, fillPaint);
            glassLight.setStyle(Paint.Style.STROKE);
            glassLight.setStrokeWidth(dpf2(1f));
            glassLight.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                new int[] { Theme.multAlpha(0xFFFFFFFF, .95f * alpha), Theme.multAlpha(0xFFFFFFFF, .25f * alpha), Theme.multAlpha(0xFFFFFFFF, .55f * alpha) },
                new float[] { 0f, .5f, 1f }, Shader.TileMode.CLAMP));
            AndroidUtilities.rectTmp.set(r);
            AndroidUtilities.rectTmp.inset(dpf2(.5f), dpf2(.5f));
            canvas.drawRoundRect(AndroidUtilities.rectTmp, rad, rad, glassLight);
            glassLight.setShader(null);
            glassLight.setStrokeWidth(dpf2(.66f));
            glassLight.setColor(Theme.multAlpha(0xFF000000, .07f * alpha));
            AndroidUtilities.rectTmp.set(r);
            AndroidUtilities.rectTmp.inset(-dpf2(.33f), -dpf2(.33f));
            canvas.drawRoundRect(AndroidUtilities.rectTmp, rad + dpf2(.33f), rad + dpf2(.33f), glassLight);
        }
        if (press > .01f) {
            pillPaint.setColor(dark ? 0xFFFFFFFF : 0xFF000000);
            pillPaint.setAlpha((int) (255 * .08f * press * alpha));
            canvas.drawRoundRect(r, rad, rad, pillPaint);
        }
        canvas.restore();
    }

    private final android.graphics.Path clipPill = new android.graphics.Path();
    private final Paint sideRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spinnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float spinnerW, editMainWAnim;
    private boolean editHidden;

    /** "Edit" + divider + ⌃ inside {@code r} (the Enhance pill's metrics) */
    private void drawEditContent(Canvas canvas, RectF r, int fg, float a) {
        drawLabel(canvas, pillLabel(), r.left + dp(14), r.centerY(), fg, a);
        if (false) {
            final float sx = 0, sy = 0, sr = 0;
            spinnerPaint.setStyle(Paint.Style.STROKE);
            spinnerPaint.setStrokeWidth(dpf2(1.75f));
            spinnerPaint.setStrokeCap(Paint.Cap.ROUND);
            spinnerPaint.setColor(fg);
            spinnerPaint.setAlpha((int) (255 * a * .9f));
            final float ang = (SystemClock.uptimeMillis() % 900) / 900f * 360f;
            AndroidUtilities.rectTmp.set(sx - sr, sy - sr, sx + sr, sy + sr);
            canvas.drawArc(AndroidUtilities.rectTmp, ang, 270, false, spinnerPaint);
        }
        final float cy = r.centerY(), divX = r.right - (dp(1) + dp(8) + dp(14) + dp(10));
        pillPaint.setColor(fg);
        pillPaint.setAlpha((int) (255 * .14f * a));
        canvas.drawRect(divX, cy - dp(9), divX + dpf2(1), cy + dp(9), pillPaint);
        if (chevronPath.isEmpty()) {
            chevronPath.moveTo(-dpf2(3.8f), dpf2(3.8f));
            chevronPath.lineTo(0, 0);
            chevronPath.lineTo(dpf2(3.8f), dpf2(3.8f));
        }
        chevronStroke.setStyle(Paint.Style.STROKE);
        chevronStroke.setStrokeWidth(dpf2(1.75f));
        chevronStroke.setStrokeCap(Paint.Cap.ROUND);
        chevronStroke.setStrokeJoin(Paint.Join.ROUND);
        chevronStroke.setColor(fg);
        chevronStroke.setAlpha((int) (255 * a));
        final float slotX = divX + dp(1) + dp(8) + dp(7);
        if (busy) {
            // the AI is working: a small spinner in the slot
            final float sr = dp(6.5f);
            spinnerPaint.setStyle(Paint.Style.STROKE);
            spinnerPaint.setStrokeWidth(dpf2(1.75f));
            spinnerPaint.setStrokeCap(Paint.Cap.ROUND);
            spinnerPaint.setColor(fg);
            spinnerPaint.setAlpha((int) (255 * a * .9f));
            final float ang = (SystemClock.uptimeMillis() % 900) / 900f * 360f;
            AndroidUtilities.rectTmp.set(slotX - sr, cy - sr, slotX + sr, cy + sr);
            canvas.drawArc(AndroidUtilities.rectTmp, ang, 270, false, spinnerPaint);
        } else if (styleIcon != null) {
            final int is = dp(20);
            styleIcon.setBounds((int) (slotX - is / 2f), (int) (cy - is / 2f), (int) (slotX + is / 2f), (int) (cy + is / 2f));
            styleIcon.setAlpha((int) (255 * a));
            styleIcon.draw(canvas);
        } else {
            canvas.save();
            canvas.translate(slotX, cy - dpf2(1.9f) - dpf2(.4f));
            canvas.drawPath(chevronPath, chevronStroke);
            canvas.restore();
        }
    }

    // ---------------------------------------------------------------- [VOICE-LIVE-AI] the ⋮-menu morph out of Edit

    /** the Edit pill's glass in this view's coordinates (as drawn: the row's scale and dy applied) */
    public void getEditPillRect(RectF out) {
        final float k = curPillScale, cy = island.centerY();
        out.set(island.left + (editRect.left - island.left) * k, cy + (editRect.top - cy) * k + islandDy,
            island.left + (editRect.right - island.left) * k, cy + (editRect.bottom - cy) * k + islandDy);
    }

    /** while the menu grows out of it, the menu draws the pill: this layer leaves it out */
    public void setEditPillHidden(boolean hidden) {
        editHidden = hidden;
        if (!hidden) {
            editMenuK = 0;
            if (holdForRestyle) pendingText = null; // a style was picked: the layout stays as it is until the new text
            if (pendingText != null) {
                final String t = pendingText;
                pendingText = null;
                setText(t);
            }
        }
        invalidate();
    }

    private float editMenuK;

    /** the menu's morph progress (0 = the pill, 1 = open) */
    public void setEditMenuProgress(float k) {
        editMenuK = k;
        invalidate();
    }

    /** the pill's content as a view (the menu draws it while it morphs); laid over the pill, itself invisible */
    public View createEditPillContent() {
        return new View(getContext()) {
            @Override
            protected void onDraw(@NonNull Canvas canvas) {
                AndroidUtilities.rectTmp.set(0, 0, getWidth(), getHeight());
                drawEditContent(canvas, AndroidUtilities.rectTmp, dark ? 0xFFFFFFFF : textColor, 1f);
            }
        };
    }
    private Paint pillVibrant, pillVibrantDay;
    private float curPillScale = 1f;

    private void drawLabel(Canvas canvas, String label, float x, float cy, int color, float a) {
        labelPaint.setColor(color);
        labelPaint.setAlpha((int) (255 * a));
        final Paint.FontMetrics fm = labelPaint.getFontMetrics();
        canvas.drawText(label, x, cy - (fm.ascent + fm.descent) / 2f, labelPaint);
    }

    private void drawPill(Canvas canvas, RectF r, float press, int fill, int fg, Drawable icon, String label, float contentW, float alpha, float contentA) {
        canvas.save();
        final float s = 1f - .05f * press;
        canvas.scale(s, s, r.centerX(), r.centerY());
        pillPaint.setColor(fill);
        pillPaint.setAlpha((int) (android.graphics.Color.alpha(fill) * alpha));
        final float rad = r.height() / 2f;
        canvas.drawRoundRect(r, rad, rad, pillPaint);
        if (press > .01f) {
            pillPaint.setColor(dark ? 0xFFFFFFFF : 0xFF000000);
            pillPaint.setAlpha((int) (255 * .08f * press * alpha));
            canvas.drawRoundRect(r, rad, rad, pillPaint);
        }
        float x = r.centerX() - contentW / 2f;
        final float cy = r.centerY();
        final int ca = (int) (255 * contentA);
        if (icon != null) {
            icon.setColorFilter(new PorterDuffColorFilter(fg, PorterDuff.Mode.SRC_IN));
            icon.setAlpha(ca);
            icon.setBounds((int) x, (int) (cy - dp(10)), (int) x + dp(20), (int) (cy + dp(10)));
            icon.draw(canvas);
            x += dp(20) + dp(6);
        }
        labelPaint.setColor(fg);
        labelPaint.setAlpha(ca);
        final Paint.FontMetrics fm = labelPaint.getFontMetrics();
        canvas.drawText(label, x, cy - (fm.ascent + fm.descent) / 2f, labelPaint);
        canvas.restore();
    }

    // ---------------------------------------------------------------- backdrop

    private void drawBackdrop(Canvas canvas, float a, boolean animating, long now) {
        final int w = getWidth(), h = getHeight();
        final boolean blur = blurOk && canvas.isHardwareAccelerated() && Build.VERSION.SDK_INT >= 31;
        if (blur) {
            drawBlurred(canvas, a, animating, now);
        }
        // frosted scrim (opaque without the blur)
        final int scrim = dark ? (blur ? 0x8A101216 : 0xEE101216) : (blur ? 0x6BF7F8FA : 0xEEF7F8FA);
        scrimPaint.setColor(scrim);
        scrimPaint.setAlpha((int) (android.graphics.Color.alpha(scrim) * a));
        canvas.drawRect(0, 0, w, h, scrimPaint);
        // a faint glow of the chat's accent behind the text
        final float cx = w / 2f, cy = AndroidUtilities.statusBarHeight + dp(80), r = Math.max(w, dp(200)) * .95f;
        final int key = ((int) (a * 64) * 31 + w) * 31 + accent + (dark ? 1 : 0);
        if (key != glowKey) { // rebuilt only while the layer fades
            glowKey = key;
            glowPaint.setShader(new RadialGradient(cx, cy, r, Theme.multAlpha(accent, (dark ? .16f : .10f) * a), 0, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0, 0, w, Math.min(h, cy + r), glowPaint);
    }

    @androidx.annotation.RequiresApi(31)
    private void drawBlurred(Canvas canvas, float a, boolean animating, long now) {
        final int w = getWidth(), h = getHeight();
        android.graphics.RenderNode node = (android.graphics.RenderNode) backdrop;
        if (node == null) {
            backdrop = node = new android.graphics.RenderNode("VoiceLiveBackdrop");
            lastBlur = -1;
            lastRecord = 0;
        }
        final int bw = Math.max(1, (int) Math.ceil(w * SCALE)), bh = Math.max(1, (int) Math.ceil(h * SCALE));
        // re-recorded every frame while the layer moves, then 10× a second: under a 30 dp blur nothing finer shows
        if (animating || lastRecord == 0 || now - lastRecord >= 100 || node.getWidth() != bw || node.getHeight() != bh) {
            lastRecord = now;
            node.setPosition(0, 0, bw, bh);
            final android.graphics.RecordingCanvas rc = node.beginRecording(bw, bh);
            try {
                rc.scale(SCALE, SCALE);
                drawBelow(rc);
            } finally {
                node.endRecording();
            }
        }
        final float r = dp(BLUR_DP) * SCALE * (.35f + .65f * a);
        if (Math.abs(r - lastBlur) > .25f) {
            lastBlur = r;
            node.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP));
        }
        node.setAlpha(a);
        canvas.save();
        canvas.scale(1f / SCALE, 1f / SCALE);
        canvas.drawRenderNode(node);
        canvas.restore();
    }

    /** Everything the parent draws below this view, in this view's coordinates. */
    private void drawBelow(Canvas c) {
        if (!(getParent() instanceof ViewGroup)) return;
        final ViewGroup parent = (ViewGroup) getParent();
        final int index = parent.indexOfChild(this);
        c.save();
        c.translate(-getLeft(), -getTop());
        for (int i = 0; i < index; i++) {
            final View child = parent.getChildAt(i);
            if (child == null || child.getVisibility() != VISIBLE || child.getAlpha() <= .01f || child.getWidth() <= 0 || child.getHeight() <= 0) continue;
            if (child instanceof SurfaceView) continue;
            final int sc = c.save();
            c.translate(child.getLeft(), child.getTop());
            final Matrix m = child.getMatrix();
            if (!m.isIdentity()) c.concat(m);
            if (child.getAlpha() < .99f) {
                c.saveLayerAlpha(0, 0, child.getWidth(), child.getHeight(), (int) (255 * child.getAlpha()));
            }
            try {
                child.draw(c);
            } catch (Throwable e) {
                org.telegram.messenger.FileLog.e(e);
            }
            c.restoreToCount(sc);
        }
        c.restore();
    }

    private void releaseBackdrop() {
        if (Build.VERSION.SDK_INT >= 29 && backdrop != null) {
            ((android.graphics.RenderNode) backdrop).discardDisplayList();
        }
        backdrop = null;
        lastBlur = -1;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        releaseBackdrop();
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
    }

    // ---------------------------------------------------------------- touch

    private int hit(float x, float y) {
        if (vIsland < .7f || pillsT < .7f) return -1;
        final float slop = dp(4);
        y -= islandDy;
        // pills in screen space (scaled about the left edge of the row)
        final RectF[] rs = { editMainRect, sendRect, menuRect, revertRect };
        for (int i = 0; i < 4; i++) {
            if (i == 3 && revertK < .7f) continue;
            final RectF r = rs[i];
            final float l = island.left + (r.left - island.left) * islandScale, rr = island.left + (r.right - island.left) * islandScale;
            final float t = island.centerY() + (r.top - island.centerY()) * islandScale, b = island.centerY() + (r.bottom - island.centerY()) * islandScale;
            if (x >= l - (i == 2 ? 0 : slop) && x <= rr + (i == 0 ? 0 : slop) && y >= t - slop && y <= b + slop) return i;
        }
        return -1;
    }

    private int hitAny(float x, float y) {
        final int l = hitLanguage(x, y);
        return l >= 0 ? l : hit(x, y);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!showing) return false;
        final float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                downX = x;
                downY = lastY = y;
                scrolling = false;
                final boolean enabled = !shownText.trim().isEmpty();
                pressed = hitLanguage(x, y);
                if (pressed < 0) pressed = enabled ? hit(x, y) : -1;
                dragging = pressed < 0 && textRect.contains(x, y);
                if (dragging) {
                    if (velocity == null) velocity = VelocityTracker.obtain();
                    velocity.clear();
                    velocity.addMovement(e);
                    flingV = 0;
                }
                invalidate();
                return true; // the blurred chat below takes no touches
            }
            case MotionEvent.ACTION_MOVE: {
                if (pressed >= 0 && hitAny(x, y) != pressed && Math.hypot(x - downX, y - downY) > touchSlop) {
                    pressed = -1;
                }
                if (dragging) {
                    velocity.addMovement(e);
                    if (!scrolling && Math.abs(y - downY) > touchSlop) {
                        scrolling = true;
                        follow = false;
                        lastY = y;
                    }
                    if (scrolling) {
                        scroll -= y - lastY;
                        lastY = y;
                    }
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP: {
                final int p = pressed;
                pressed = -1;
                if (p >= 0 && hitAny(x, y) == p) {
                    try {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                    } catch (Exception ignore) {}
                    // after this frame: the press is seen to release before the layer leaves
                    post(() -> {
                        if (!showing) return;
                        if (p == 0) delegate.onEditClick();
                        else if (p == 1) delegate.onSendClick();
                        else if (p == 3) delegate.onRevertClick();
                        else if (p == 4) delegate.onLanguageClick();
                        else if (p == 5) delegate.onSettingsClick();
                        else delegate.onEditMenuClick(new RectF(editRect.left, editRect.top + islandDy, editRect.right, editRect.bottom + islandDy));
                    });
                }
                if (dragging && scrolling && velocity != null) {
                    velocity.addMovement(e);
                    velocity.computeCurrentVelocity(1);
                    flingV = -velocity.getYVelocity();
                }
                dragging = scrolling = false;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                pressed = -1;
                dragging = scrolling = false;
                invalidate();
                return true;
        }
        return true;
    }
}
