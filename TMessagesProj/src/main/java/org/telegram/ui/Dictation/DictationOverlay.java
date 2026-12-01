// [DICTATION] Floating layer above the chat (child of the chat's content view): hosts the AI styles island that floats over
// the input island once dictation is done — the language pill "English | ⚙" (the language menu | the speech settings),
// the glass pill "✦A Enhance ⌃" + a round ↶
// reset button — and the "All Styles"
// glass morph menu that grows out of the pill. Touches outside the island fall through to the chat.
package org.telegram.ui.Dictation;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AiButtonDrawable;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;

public class DictationOverlay extends FrameLayout {

    public interface Delegate {
        void onIslandMain();
        void onIslandMenu(View anchor);
        void onIslandReset();
        /** The ⚙ of the language pill: the speech recognition settings. */
        void onIslandSettings();
        /** The language of the language pill: its menu, from {@code anchor}. */
        void onIslandLanguage(View anchor);
        /** The input island's visible rect in window coordinates; false when unknown. */
        boolean getBubbleRectInWindow(RectF out);
    }

    private static final CubicBezierInterpolator SPRINGY = new CubicBezierInterpolator(.34, 1.32, .5, 1);

    private final Delegate delegate;
    private final Theme.ResourcesProvider rp;
    public final View anchorView; // the pill's rect — the morph menu grows out of it
    public final View languageAnchorView; // the language pill's language part — its menu opens from it
    private final AiButtonDrawable aiIcon;
    private final Drawable chevron, revertIcon, settingsIcon, globeIcon;
    private final AnimatedTextView.AnimatedTextDrawable label;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shimmerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path chevronPath = new android.graphics.Path();
    private BlurredBackgroundDrawable pillGlass, revertGlass, settingsGlass, gearGlass;

    private final RectF bubble = new RectF();
    private final RectF pill = new RectF(), revert = new RectF(), settings = new RectF(), menuHit = new RectF(), gearHit = new RectF();
    private final int[] loc = new int[2];

    private boolean islandShown, revertShown, busy;
    // entrance: the whole pill scales 0.85 → 1 + fades in as ONE unit, 240 ms ease-out, no overshoot (an overshoot made
    // the label settle visibly at the end)
    private final AnimatedFloat islandT = new AnimatedFloat(this, 0, 280, new CubicBezierInterpolator(0, 0, 1, 1)); // linear: shaped below
    private final AnimatedFloat islandOutT = new AnimatedFloat(this, 0, 240, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat revertT = new AnimatedFloat(this, 0, 460, SPRINGY);
    private final AnimatedFloat widthT = new AnimatedFloat(this, 0, 260, CubicBezierInterpolator.EASE_OUT); // = the label's change
    private final AnimatedFloat pressMainT = new AnimatedFloat(this, 0, 160, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat pressRevertT = new AnimatedFloat(this, 0, 160, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat pressSettingsT = new AnimatedFloat(this, 0, 160, CubicBezierInterpolator.EASE_OUT_QUINT);
    private int pressed = -1; // 0 main, 1 chevron, 2 revert, 3 settings, 4 language
    private boolean islandTapWhileMenu;
    private boolean dark;
    private int textColor, iconColor;

    public DictationOverlay(Context context, Theme.ResourcesProvider rp, Delegate delegate) {
        super(context);
        this.delegate = delegate;
        this.rp = rp;
        setWillNotDraw(false);
        setClipChildren(false);
        anchorView = new View(context);
        addView(anchorView, new LayoutParams(dp(10), dp(10)));
        languageAnchorView = new View(context);
        addView(languageAnchorView, new LayoutParams(dp(10), dp(10)));
        aiIcon = new AiButtonDrawable(context);
        aiIcon.setCallback(this);
        chevron = context.getResources().getDrawable(R.drawable.arrow_more).mutate();
        revertIcon = context.getResources().getDrawable(R.drawable.chats_undo).mutate(); // = Figma "Icon / Tabs / tabs_undo"
        settingsIcon = context.getResources().getDrawable(R.drawable.msg_settings).mutate();
        globeIcon = context.getResources().getDrawable(R.drawable.msg_language).mutate();
        // letter-level diff: the common prefix stays put ("Enhanc|ing" → "Enhanc|e": only the tail changes) — a whole-word
        // swap cross-faded two full strings on top of each other (ghosted double text)
        label = new AnimatedTextView.AnimatedTextDrawable(false, false, false);
        label.setAnimationProperties(.33f, 0, 260, CubicBezierInterpolator.EASE_OUT);
        label.sequentialFade = true;
        label.setTextSize(dp(15));
        label.setTypeface(AndroidUtilities.bold());
        label.setCallback(this);
        label.setText(DictationAi.ENHANCE.title(), false);
        languageLabel = new AnimatedTextView.AnimatedTextDrawable(false, false, false);
        languageLabel.setAnimationProperties(.33f, 0, 260, CubicBezierInterpolator.EASE_OUT);
        languageLabel.setTextSize(dp(15));
        languageLabel.setTypeface(AndroidUtilities.bold());
        languageLabel.setCallback(this);
        languageLabel.setText(DETECTING, false);
        iconStroke.setStyle(Paint.Style.STROKE);
        iconStroke.setStrokeWidth(dpf2(1.75f));
        iconStroke.setStrokeCap(Paint.Cap.ROUND);
        iconStroke.setStrokeJoin(Paint.Join.ROUND);
        // ⌃: tip at (0,0)
        // standard ~90° app chevron (arms at 45°), 7.6 dp wide
        chevronPath.moveTo(-dpf2(3.8f), dpf2(3.8f));
        chevronPath.lineTo(0, 0);
        chevronPath.lineTo(dpf2(3.8f), dpf2(3.8f));
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(dpf2(.66f));
        updateColors();
    }

    /** 0..1: the speech light-wave is passing near — the reflections brighten. */
    public float reflectBoost;
    /** The border's current glow intensity (0 = outline off → no reflection). */
    public float reflectK;

    public void setGlass(BlurredBackgroundDrawable pillGlass, BlurredBackgroundDrawable revertGlass, BlurredBackgroundDrawable settingsGlass) {
        this.pillGlass = pillGlass;
        this.revertGlass = revertGlass;
        this.settingsGlass = settingsGlass;
        if (pillGlass != null) pillGlass.setRadius(dp(18));
        if (revertGlass != null) revertGlass.setRadius(dp(18));
        if (settingsGlass != null) settingsGlass.setRadius(dp(18));
    }

    /** [DICT-ROW] the ⚙ island's own glass: one glass per island (sharing the language pill's merged the two shapes) */
    public void setGearGlass(BlurredBackgroundDrawable gearGlass) {
        this.gearGlass = gearGlass;
        if (gearGlass != null) gearGlass.setRadius(dp(18));
    }

    public void updateColors() {
        final int white = Theme.getColor(Theme.key_windowBackgroundWhite, rp);
        dark = AndroidUtilities.computePerceivedBrightness(white) < .5f;
        textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp);
        iconColor = textColor; // resting island content = plain theme text colour (black in Light, white in Dark)
        label.setTextColor(textColor);
        languageLabel.setTextColor(textColor);
        aiIcon.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
        chevron.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
        // the ✦Ai glyph renders at ~62 % of the icon colour; ⌃ and ↶ match it so the three read as one icon set
        iconStroke.setColor(iconColor); // ⌃ = the label colour (black in Light, white in Dark)
        revertIcon.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
        settingsIcon.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
        globeIcon.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
        fillPaint.setColor(dark ? 0xD9262A31 : 0xEBFFFFFF);
        rimPaint.setColor(dark ? 0x26FFFFFF : 0x14000000);
        dividerPaint.setColor(Theme.multAlpha(textColor, .14f));
        shadowPaint.setColor(0x01000000);
        shadowPaint.setShadowLayer(dp(8), 0, dp(2), dark ? 0x55000000 : 0x22000000);
        if (pillGlass != null) pillGlass.updateColors();
        if (revertGlass != null) revertGlass.updateColors();
        if (settingsGlass != null) settingsGlass.updateColors();
        if (gearGlass != null) gearGlass.updateColors();
        invalidate();
    }

    private boolean snapWidth;
    private final RectF dropRect = new RectF();
    private float pillGlassRad = -1;
    private final android.graphics.Path dropClip = new android.graphics.Path();

    public void setIsland(boolean shown) {
        if (islandShown == shown) return;
        islandShown = shown;
        if (shown) {
            islandOutT.force(0);
            islandT.force(0);
            snapWidth = true; // the pill enters at its final width: only the scale moves, never the layout
            AndroidUtilities.runOnUIThread(aiIcon::animate, 160);
        }
        invalidate();
    }

    public boolean isIslandShown() {
        return islandShown;
    }

    private boolean stopMode;
    private final AnimatedFloat stopModeT = new AnimatedFloat(this, 0, 300, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final Paint stopIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Listening: the island is "■ Stop"; after stopping it becomes the Enhance island (icon cross-change, label swap,
     *  width animates, divider + chevron fade in). One continuous island lifecycle. */
    public void setStopMode(boolean stop) {
        if (stopMode == stop) return;
        stopMode = stop;
        if (!islandShown) stopModeT.force(stop ? 1 : 0);
        if (!stop) AndroidUtilities.runOnUIThread(aiIcon::animate, 120);
        invalidate();
    }

    public void setRevert(boolean shown) {
        if (revertShown == shown) return;
        revertShown = shown;
        invalidate();
    }

    private long busySince;

    private final AnimatedFloat dotsT = new AnimatedFloat(this, 0, 260, CubicBezierInterpolator.EASE_OUT);

    public void setLabel(CharSequence text, boolean busy) {
        if (busy && !this.busy) busySince = SystemClock.uptimeMillis();
        this.busy = busy;
        // "…" is drawn as three softly pulsing dots of its own, not as part of the word
        String t = text == null ? "" : text.toString();
        if (t.endsWith("…")) t = t.substring(0, t.length() - 1);
        else if (t.endsWith("...")) t = t.substring(0, t.length() - 3);
        label.setText(t, true);
        invalidate();
    }

    @Override
    protected boolean verifyDrawable(@NonNull Drawable who) {
        return who == aiIcon || who == label || who == languageLabel || super.verifyDrawable(who);
    }

    private boolean updateBubble() {
        if (!delegate.getBubbleRectInWindow(bubble)) return false;
        getLocationInWindow(loc);
        bubble.offset(-loc[0], -loc[1]);
        return true;
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        final float in = islandT.set(islandShown);
        final float out = islandOutT.set(!islandShown);
        float vis = islandShown ? in : (1f - out) * Math.min(1f, in);
        if (!islandShown && out >= 1f) {
            islandT.force(0);
            vis = 0;
        }
        final float sv = settingsT.set(settingsShown);
        // [DICT-ROW] "(⚙) (🌐 English ⌃)": the language pill alone (the ⚙ is its own round island, as the voice field's)
        final float languageW = dp(12) + dp(18) + dp(6) + languageLabel.getAnimateToWidth() + dp(8) + dp(8) + dp(13); // = VoiceFieldOverlay.langWidth()
        if (snapSettingsWidth) {
            snapSettingsWidth = false;
            settingsWidthT.force(languageW);
        }
        settingsW = settingsWidthT.set(languageW);
        final boolean bubbleKnown = (vis > 0f || sv > 0f) && updateBubble();
        if (vis > 0f && bubbleKnown) {
            drawIsland(canvas, vis, islandShown);
        } else {
            pill.setEmpty();
            revert.setEmpty();
        }
        if (sv > 0f && bubbleKnown) {
            drawSettings(canvas, sv);
            drawDetected(canvas, Math.max(0f, Math.min(1f, sv * 1.5f)));
        } else {
            settings.setEmpty();
        }
        super.dispatchDraw(canvas);
    }

    private void drawIsland(Canvas canvas, float vis, boolean entering) {
        final float h = dp(36);
        final float dots = dotsT.set(busy);
        // the pill's width has ONE animator (widthT, same 260 ms ease-out as the label tail): its target is the label's
        // final width + the dots' final room, so the background, ⌃ and ↶ move together with no chase / snap
        final float textW = label.getAnimateToWidth() + dp(16) * (busy ? 1f : 0f);
        final float stopV = stopModeT.set(stopMode);
        final float targetW = dp(12) + dp(24) + dp(6) + textW + dp(12) + (1f - (stopMode ? 1f : 0f)) * (dp(1) + dp(8) + dp(14) + dp(10)) + (stopMode ? dp(4) : 0);
        if (snapWidth) {
            snapWidth = false;
            widthT.force(targetW);
        }
        final float w = widthT.set(targetW);
        final float left = bubble.left + dp(2) + (settingsShown ? GEAR_W + ROW_GAP + settingsW + ROW_GAP : 0); // right of ⚙ and the language pill
        final float bottom = bubble.top - dp(8);
        pill.set(left, bottom - h, left + w, bottom);

        // the menu's anchor follows the pill (layout only when the rect really changed)
        if (Math.abs(anchorView.getLeft() - pill.left) > 1 || Math.abs(anchorView.getTop() - pill.top) > 1
                || Math.abs(anchorView.getWidth() - pill.width()) > 1 || anchorView.getHeight() != (int) h) {
            anchorView.layout((int) pill.left, (int) pill.top, (int) pill.right, (int) pill.bottom);
        }
        // the menu now opens ABOVE the island: the island never fades (its anchor view is only a rect for the morph)
        final float anchorAlpha = 1f;
        final float menuT = menuOpenT.set(currentMenu != null && !currentMenu.isClosing());

        // enter / exit: the whole pill scales 0.85 ↔ 1 about its bottom-left (where it lifts off the input) + fades
        // entrance = a liquid DROP: a small round blob at the anchor (bottom-left) swells and stretches sideways into the
        // pill with a soft gooey settle of its height; the contents fade in once the shape is ~70 % formed and are drawn
        // at their FINAL positions (never scaled), so the label can't shift. Exit: a quick scale-down fade.
        final float press = pressMainT.set(pressed == 0 || pressed == 1);
        final float glassA, alpha, s;
        if (entering && vis < 1f) {
            final float v = Math.max(0f, vis);
            final float ew = 1f - (float) Math.pow(1f - v, 3);                         // width: ease-out cubic
            final float eh = Math.min(1f, v / .55f);
            final float hh = h * (.62f + .38f * (1f - (1f - eh) * (1f - eh)) + .07f * (float) Math.sin(Math.PI * Math.min(1f, v / .8f)) * (1f - v)); // gooey height
            final float ww = Math.max(hh, lerp(h * .62f, pill.width(), ew));
            dropRect.set(pill.left, pill.bottom - hh, pill.left + ww, pill.bottom);
            glassA = Math.min(1f, v * 3f) * anchorAlpha;
            alpha = Math.max(0f, Math.min(1f, (v - .62f) / .38f)) * anchorAlpha;
            s = 1f;
        } else {
            dropRect.set(pill);
            s = entering ? 1f : lerp(.85f, 1f, vis);
            glassA = alpha = Math.min(1f, vis) * anchorAlpha;
        }

        canvas.save();
        canvas.scale(s * (1f - .04f * press), s * (1f - .04f * press), pill.left + dp(18), pill.bottom);
        if (entering && vis < 1f && dropRect.width() > 0) {
            drawGlass(canvas, pillGlass, dropRect, glassA);
            GlassLight.drawReflection(canvas, dropRect.left, dropRect.top, dropRect.right, dropRect.bottom, dropRect.height() / 2f, dark, glassA * reflectK, reflectBoost);
            dropClip.rewind();
            dropClip.addRoundRect(dropRect, dropRect.height() / 2f, dropRect.height() / 2f, android.graphics.Path.Direction.CW);
            canvas.clipPath(dropClip); // contents never outside the forming drop
        } else {
            drawGlass(canvas, pillGlass, pill, glassA);
            GlassLight.drawReflection(canvas, pill.left, pill.top, pill.right, pill.bottom, pill.height() / 2f, dark, glassA * reflectK, reflectBoost);
        }
        if (alpha > 0) {
            float x = pill.left + dp(12);
            final float cy = pill.centerY();
            final int a = (int) (255 * alpha);
            if (stopV < 1f) {
                aiIcon.setAlpha((int) (a * (1f - stopV)));
                canvas.save();
                final float is = lerp(1f, .6f, stopV);
                canvas.scale(is, is, x + dp(12), cy);
                aiIcon.setBounds((int) x, (int) (cy - dp(12)), (int) (x + dp(24)), (int) (cy + dp(12)));
                aiIcon.draw(canvas);
                canvas.restore();
            }
            if (stopV > 0f) {
                // ■ stop: a 10 dp rounded square in the label colour, scaling in as the ✦Ai scales out
                stopIconPaint.setColor(textColor);
                stopIconPaint.setAlpha((int) (a * stopV));
                final float hs = dpf2(5f) * lerp(.6f, 1f, stopV);
                AndroidUtilities.rectTmp.set(x + dp(12) - hs, cy - hs, x + dp(12) + hs, cy + hs);
                canvas.drawRoundRect(AndroidUtilities.rectTmp, dpf2(2.2f), dpf2(2.2f), stopIconPaint);
            }
            x += dp(24) + dp(6);
            label.setAlpha(a);
            label.setBounds((int) x, (int) (cy - dp(12)), (int) (x + dp(240)), (int) (cy + dp(12))); // wide: never ellipsize mid-morph
            if (label.getPaint().getShader() != null) { // the label never shimmers: plain theme text colour
                label.getPaint().setShader(null);
            }
            canvas.save();
            canvas.clipRect(x - dp(2), pill.top, stopMode ? pill.right - dp(6) : pill.right - dp(10) - dp(14) - dp(8) - dp(1) - dp(4), pill.bottom); // never under the chevron while the pill re-sizes
            label.draw(canvas);
            if (dots > 0.01f) {
                // … : three dots pulsing one after another (calm, 1.2 s cycle)
                final float bx = x + label.getCurrentWidth() + dp(3);
                final long now = SystemClock.uptimeMillis();
                dotPaint.setColor(textColor);
                for (int i = 0; i < 3; i++) {
                    final float ph = (float) Math.sin(((now - busySince) / 1200f - i * 0.18f) * Math.PI * 2);
                    final float da = 0.35f + 0.65f * Math.max(0f, ph);
                    dotPaint.setAlpha((int) (a * dots * da));
                    canvas.drawCircle(bx + i * dp(4.5f), cy + dp(4.5f), dpf2(1.4f), dotPaint);
                }
                invalidate();
            }
            canvas.restore();
            x = pill.right - dp(10) - dp(14) - dp(8) - dp(1);
            dividerPaint.setAlpha((int) (Theme.multAlpha(textColor, .14f) >>> 24 & 0xFF) );
            final int da = dividerPaint.getAlpha();
            dividerPaint.setAlpha((int) (da * alpha * (1f - stopV)));
            canvas.drawRect(x, cy - dp(9), x + dpf2(1), cy + dp(9), dividerPaint);
            dividerPaint.setAlpha(da);
            if (stopMode) menuHit.setEmpty(); else menuHit.set(x - dp(4), pill.top, pill.right, pill.bottom);
            // ⌃ in the island's icon system: 1.75 dp stroke, ~9 dp wide, optically centred (its mass sits low → +0.5 dp up)
            final float chx = pill.right - dp(10) - dp(7);
            iconStroke.setAlpha((int) (a * (1f - stopV)));
            canvas.save();
            // no flip (the user: the rotation was too much) — the menu opening carries the motion; the ⌃ only nudges
            // 1 dp up towards the menu while it's open
            canvas.translate(chx, cy - dpf2(1.9f) - dpf2(0.4f) - dpf2(1f) * menuT); // centred on its height, nudged up for the open bottom
            canvas.drawPath(chevronPath, iconStroke);
            canvas.restore();
        }
        canvas.restore();

        // ↶ reset: its own small glass circle right of the pill, pops in after a style is applied
        final float rv = revertT.set(revertShown) * vis;
        if (rv > 0.01f) {
            final float pr = pressRevertT.set(pressed == 2);
            revert.set(pill.right + dp(6), pill.top, pill.right + dp(6) + h, pill.bottom);
            final float rs = lerp(.4f, 1f, rv) * (1f - .08f * pr);
            canvas.save();
            // (no vertical offset)
            canvas.scale(rs, rs, revert.centerX(), revert.centerY());
            final float ra = Math.min(1f, rv * 1.5f) * anchorAlpha;
            drawGlass(canvas, revertGlass, revert, ra);
            GlassLight.drawReflection(canvas, revert.left, revert.top, revert.right, revert.bottom, revert.height() / 2f, dark, ra * reflectK, reflectBoost);
            // undo (tabs_undo) at the ✦Ai icon's 24 dp box and colour
            final int cx = (int) revert.centerX(), cy = (int) revert.centerY();
            revertIcon.setBounds(cx - dp(12), cy - dp(12), cx + dp(12), cy + dp(12));
            revertIcon.setAlpha((int) (255 * ra));
            revertIcon.draw(canvas);
            canvas.restore();
        } else {
            revert.setEmpty();
        }
    }

    // the language pill "🌐 English | ⚙": the language heard ("Detecting…" at half alpha until it's known; tap: the language
    // menu) and the speech settings — a glass pill of the Enhance pill's height at the island's start, shown while
    // listening already (where the Enhance pill isn't yet), then left of it

    private final String DETECTING = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextDetecting);
    private final AnimatedTextView.AnimatedTextDrawable languageLabel;
    private boolean settingsShown, snapSettingsWidth = true, languageKnown;
    private float settingsW;
    private final AnimatedFloat settingsT = new AnimatedFloat(this, 0, 380, SPRINGY);
    private final AnimatedFloat settingsWidthT = new AnimatedFloat(this, 0, 260, CubicBezierInterpolator.EASE_OUT); // = the label's change
    private final AnimatedFloat languageKnownT = new AnimatedFloat(this, 0, 260, CubicBezierInterpolator.EASE_OUT);

    public void setSettings(boolean shown) {
        if (settingsShown == shown) return;
        settingsShown = shown;
        if (shown && settingsT.get() <= 0f) snapSettingsWidth = true;
        invalidate();
    }

    // debugging (betas, "Show Detected Languages"): tinylid's last verdict as a plain pill above the row
    private String[] detected;

    /** tinylid's verdict, a line each (the speech heard, then the languages); null: no pill. */
    public void setDetected(String[] lines) {
        detected = lines;
        invalidate();
    }

    private void drawDetected(Canvas canvas, float alpha) {
        drawDetectedPill(canvas, detected, bubble.left + dp(2), bubble.top - dp(8) - dp(36) - dp(8), textColor, dark, alpha);
    }

    private static TextPaint detectedText;
    private static Paint detectedFill;
    private static final RectF detectedBox = new RectF();

    /** The debugging pill (also over the voice recording's transcript): {@code lines} in monospace on a plain rounded
     *  plate with its left bottom corner at ({@code left}, {@code bottom}). */
    public static void drawDetectedPill(Canvas canvas, String[] lines, float left, float bottom, int textColor, boolean dark, float alpha) {
        if (lines == null || lines.length == 0 || alpha <= 0f) return;
        if (detectedText == null) {
            detectedText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            detectedText.setTypeface(Typeface.MONOSPACE);
            detectedFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        }
        detectedText.setTextSize(dp(12));
        detectedText.setColor(textColor);
        detectedText.setAlpha((int) (255 * alpha));
        float w = 0;
        for (String line : lines) w = Math.max(w, detectedText.measureText(line));
        final float lineH = dp(16), padH = dp(12), padV = dp(8), rad = dp(14);
        detectedBox.set(left, bottom - padV * 2 - lineH * lines.length, left + padH * 2 + w, bottom);
        detectedFill.setStyle(Paint.Style.FILL);
        detectedFill.setColor(dark ? 0xF0262A31 : 0xF5FFFFFF);
        detectedFill.setAlpha((int) (detectedFill.getAlpha() * alpha));
        canvas.drawRoundRect(detectedBox, rad, rad, detectedFill);
        detectedFill.setStyle(Paint.Style.STROKE);
        detectedFill.setStrokeWidth(dpf2(.66f));
        detectedFill.setColor(dark ? 0x26FFFFFF : 0x14000000);
        detectedFill.setAlpha((int) (detectedFill.getAlpha() * alpha));
        canvas.drawRoundRect(detectedBox, rad, rad, detectedFill);
        for (int i = 0; i < lines.length; i++) {
            canvas.drawText(lines[i], detectedBox.left + padH, detectedBox.top + padV + lineH * i + dp(12), detectedText);
        }
    }

    /** The language's name, or null: "Detecting…". */
    public void setLanguage(CharSequence name) {
        final boolean known = name != null;
        final boolean animated = settingsShown && settingsT.get() > 0f;
        if (!animated) {
            languageKnownT.force(known);
            snapSettingsWidth = true;
        }
        languageKnown = known;
        languageLabel.setText(known ? name : DETECTING, animated);
        invalidate();
    }

    // the voice recording's row (VoiceFieldOverlay.drawLangPill), copied as it is: a 36 dp round ⚙ island with an 18.5 dp
    // gear, 8 dp, then the language pill (12 · 🌐 18 · 6 · name · 8 · ⌃ 8 · 13)
    private static final float GEAR_W = AndroidUtilities.dp(36), ROW_GAP = AndroidUtilities.dp(8);

    /** [DICT-ROW] the round ⚙ island (the speech settings), then the language pill "🌐 English ⌃" (the language menu) —
     *  two islands as in the voice recording's row, each pressing / scaling on its own */
    private void drawSettings(Canvas canvas, float sv) {
        final float h = dp(36);
        final float bottom = bubble.top - dp(8), top = bottom - h;
        gearHit.set(bubble.left + dp(2), top, bubble.left + dp(2) + GEAR_W, bottom);
        settings.set(gearHit.right + ROW_GAP, top, gearHit.right + ROW_GAP + settingsW, bottom);
        if (Math.abs(languageAnchorView.getLeft() - settings.left) > 1 || Math.abs(languageAnchorView.getTop() - settings.top) > 1
                || Math.abs(languageAnchorView.getRight() - settings.right) > 1 || languageAnchorView.getHeight() != (int) h) {
            languageAnchorView.layout((int) settings.left, (int) settings.top, (int) settings.right, (int) settings.bottom);
        }
        // enter as the voice row's islands: rise 6 dp, scale .9 → 1, fade
        final float e = Math.max(0f, Math.min(1f, sv));
        final float ee = e * e * (3 - 2 * e);
        final float sa = Math.max(0f, Math.min(1f, sv * 1.5f));
        // (⚙)
        final float pg = pressSettingsT.set(pressed == 3);
        canvas.save();
        canvas.translate(0, dp(6) * (1f - ee));
        float sc = (.9f + .1f * ee) * (1f - .06f * pg);
        canvas.scale(sc, sc, gearHit.centerX(), gearHit.centerY());
        drawGlass(canvas, gearGlass, gearHit, sa);
        GlassLight.drawReflection(canvas, gearHit.left, gearHit.top, gearHit.right, gearHit.bottom, h / 2f, dark, sa * reflectK, reflectBoost);
        final int gx = (int) gearHit.centerX(), gy = (int) gearHit.centerY(), gs = dp(18.5f);
        settingsIcon.setBounds(Math.round(gx - gs / 2f), Math.round(gy - gs / 2f), Math.round(gx - gs / 2f) + gs, Math.round(gy - gs / 2f) + gs);
        settingsIcon.setAlpha((int) (255 * sa));
        settingsIcon.draw(canvas);
        canvas.restore();
        // (🌐 English ⌃)
        final float pl = pressLanguageT.set(pressed == 4);
        canvas.save();
        canvas.translate(0, dp(6) * (1f - ee));
        sc = (.9f + .1f * ee) * (1f - .04f * pl);
        canvas.scale(sc, sc, settings.left + dp(18), settings.bottom);
        drawGlass(canvas, settingsGlass, settings, sa);
        GlassLight.drawReflection(canvas, settings.left, settings.top, settings.right, settings.bottom, h / 2f, dark, sa * reflectK, reflectBoost);
        final float cy = settings.centerY();
        final int gl = (int) (settings.left + dp(12)), gt = (int) (cy - dp(9));
        globeIcon.setBounds(gl, gt, gl + dp(18), gt + dp(18));
        globeIcon.setAlpha((int) (255 * sa));
        globeIcon.draw(canvas);
        final float chevCx = settings.right - dp(13) - dp(4);
        final float x = settings.left + dp(12) + dp(18) + dp(6);
        languageLabel.setAlpha((int) (255 * sa * lerp(.5f, 1f, languageKnownT.set(languageKnown))));
        final float ty = cy - dpf2(1); // the line box centres the caps ~1 dp below the icons' centre
        languageLabel.setBounds((int) x, (int) (ty - dp(12)), (int) (x + dp(240)), (int) (ty + dp(12)));
        canvas.save();
        canvas.clipRect(settings.left, settings.top, chevCx - dp(8), settings.bottom);
        languageLabel.draw(canvas);
        canvas.restore();
        // ⌃ centred on its own height at (chevCx, cy) — the path's tip is at its top
        final int ia = iconStroke.getAlpha();
        iconStroke.setAlpha((int) (ia * sa));
        canvas.save();
        canvas.translate(chevCx, cy - dpf2(1.9f));
        canvas.drawPath(chevronPath, iconStroke);
        canvas.restore();
        iconStroke.setAlpha(ia);
        canvas.restore();
    }

    private final AnimatedFloat pressLanguageT = new AnimatedFloat(this, 0, 160, CubicBezierInterpolator.EASE_OUT_QUINT);

    private void drawGlass(Canvas canvas, BlurredBackgroundDrawable glass, RectF r, float alpha) {
        if (alpha <= 0) return;
        final float rad = r.height() / 2f;
        if (glass != null) {
            if (glass == pillGlass && Math.abs(pillGlassRad - rad) > .5f) { // the drop's height changes while it forms
                pillGlassRad = rad;
                glass.setRadius(rad);
            }
            glass.setBounds((int) r.left, (int) r.top, (int) r.right, (int) r.bottom);
            glass.setAlpha((int) (255 * alpha));
            glass.draw(canvas);
        } else {
            shadowPaint.setAlpha((int) (255 * alpha));
            canvas.drawRoundRect(r, rad, rad, shadowPaint);
            final int fa = fillPaint.getAlpha();
            fillPaint.setAlpha((int) (fa * alpha));
            canvas.drawRoundRect(r, rad, rad, fillPaint);
            fillPaint.setAlpha(fa);
            final int ra = rimPaint.getAlpha();
            rimPaint.setAlpha((int) (ra * alpha));
            canvas.drawRoundRect(r, rad, rad, rimPaint);
            rimPaint.setAlpha(ra);
        }
    }

    private int hit(float x, float y) {
        final float slop = dp(4);
        if (settingsShown && settingsT.get() > .7f && !settings.isEmpty() && y >= settings.top - slop && y <= settings.bottom + slop) {
            if (x >= gearHit.left - slop && x < gearHit.right + ROW_GAP / 2) return 3; // (⚙)
            if (x >= settings.left - ROW_GAP / 2 && x <= settings.right + slop) return 4; // (🌐 English ⌃)
        }
        if (!islandShown || islandT.get() < .7f) return -1;
        if (!revert.isEmpty() && x >= revert.left - slop && x <= revert.right + slop && y >= revert.top - slop && y <= revert.bottom + slop) return 2;
        if (pill.isEmpty() || y < pill.top - slop || y > pill.bottom + slop || x < pill.left - slop || x > pill.right + slop) return -1;
        return !menuHit.isEmpty() && menuHit.contains(x, Math.max(pill.top, Math.min(pill.bottom - 1, y))) ? 1 : 0;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        // the morph menu (a child that fills us) gets everything while it's open — except a tap on the island itself
        // (its ⌄ chevron or label), which folds the menu back
        if (currentMenu != null) {
            final int am = ev.getActionMasked();
            if (am == MotionEvent.ACTION_DOWN && !pill.isEmpty()) {
                AndroidUtilities.rectTmp.set(pill);
                AndroidUtilities.rectTmp.inset(-dp(4), -dp(4));
                islandTapWhileMenu = AndroidUtilities.rectTmp.contains(ev.getX(), ev.getY());
            }
            if (islandTapWhileMenu) {
                if (am == MotionEvent.ACTION_UP) {
                    islandTapWhileMenu = false;
                    closeMenu();
                } else if (am == MotionEvent.ACTION_CANCEL) {
                    islandTapWhileMenu = false;
                }
                return true;
            }
            return super.dispatchTouchEvent(ev);
        }
        final int a = ev.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            pressed = hit(ev.getX(), ev.getY());
            invalidate();
            return pressed >= 0;
        }
        if (pressed < 0) return false;
        if (a == MotionEvent.ACTION_UP) {
            final int p = pressed;
            pressed = -1;
            invalidate();
            if (hit(ev.getX(), ev.getY()) == p) {
                try {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                } catch (Exception ignore) {}
                if (p == 0) delegate.onIslandMain();
                else if (p == 1) delegate.onIslandMenu(anchorView);
                else if (p == 3) delegate.onIslandSettings();
                else if (p == 4) delegate.onIslandLanguage(languageAnchorView);
                else delegate.onIslandReset();
            }
        } else if (a == MotionEvent.ACTION_CANCEL) {
            pressed = -1;
            invalidate();
        }
        return true;
    }

    /** Keeps redrawing while the input island moves (keyboard, height animation) so the pill stays glued to it. */
    public void tick() {
        if (islandShown || islandT.get() > 0 || settingsShown || settingsT.get() > 0) invalidate();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        for (int i = 0; i < getChildCount(); i++) {
            final View c = getChildAt(i);
            if (c == anchorView || c == languageAnchorView) continue;
            c.layout(0, 0, right - left, bottom - top);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    private org.telegram.ui.Gifts.GiftMarketMorphMenu currentMenu;
    private final AnimatedFloat menuOpenT = new AnimatedFloat(this, 0, 300, CubicBezierInterpolator.EASE_OUT_QUINT);

    public void addMenu(org.telegram.ui.Gifts.GiftMarketMorphMenu menu) {
        currentMenu = menu;
        addView(menu, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        invalidate();
    }

    @Override
    public void onViewRemoved(View child) {
        super.onViewRemoved(child);
        if (child == currentMenu) {
            currentMenu = null;
            invalidate();
        }
    }

    /** Closes the styles menu if open (Back, a new dictation, sending). */
    public boolean closeMenu() {
        if (currentMenu == null || currentMenu.isClosing()) return false;
        currentMenu.close(null);
        invalidate();
        return true;
    }
}
