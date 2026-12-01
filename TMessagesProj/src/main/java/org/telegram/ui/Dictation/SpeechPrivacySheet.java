// [DICTATION-PRIVACY] user 11-14: "Learn more ›" under on-device transcription — the standard info layer (as the archive /
// user rating ones): a mini demo on top (a voice waveform runs into a blue mic circle with waves, text comes out of it),
// a title, a line, three points on how it stays private, and "👌 Got it".
package org.telegram.ui.Dictation;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.ui.Stars.StarGiftSheet.replaceUnderstood;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.LayoutHelper;

public class SpeechPrivacySheet {

    public static void show(Context context, Theme.ResourcesProvider rp) {
        show(context, rp, Theme.key_featuredStickers_addButton);
    }

    /** {@code accentKey}: the hero's and the icons' accent (the settings page passes its switch colour) */
    public static void show(Context context, Theme.ResourcesProvider rp, int accentKey) {
        final BottomSheet[] sheet = new BottomSheet[1];
        final LinearLayout layout = new LinearLayout(context) {
            @Override
            protected void onMeasure(int w, int h) {
                super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(dp(400), MeasureSpec.getSize(w)), MeasureSpec.EXACTLY), h);
            }
        };
        layout.setOrientation(LinearLayout.VERTICAL);

        layout.addView(new Hero(context, rp, accentKey), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 120, Gravity.CENTER_HORIZONTAL, 0, 16, 0, 10));

        final TextView title = new TextView(context);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        title.setTypeface(AndroidUtilities.bold());
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        title.setText(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextPrivacyTitle));
        layout.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 32, 0, 32, 9));

        final TextView subtitle = new TextView(context);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        subtitle.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, rp));
        subtitle.setGravity(Gravity.CENTER_HORIZONTAL);
        subtitle.setText(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextPrivacySubtitle)); // user 11-14: two balanced lines
        layout.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 32, 0, 32, 25));

        // [SPEECH-PRIVACY-IOS] user 11-25: the iOS sheet's three points, outline icons
        final int iconColor = Theme.getColor(Theme.key_dialogTextBlack, rp); // user 11-25: black (the text colour), 1.5 strokes
        layout.addView(hint(context, rp, R.drawable.speech_privacy_lock, iconColor, org.telegram.messenger.LocaleController.getString(R.string.SpeechToTextPrivacyFully),
            org.telegram.messenger.LocaleController.getString(R.string.SpeechToTextPrivacyFullyText)),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL, 32, 0, 32, 16));
        layout.addView(hint(context, rp, R.drawable.speech_privacy_cube, iconColor, org.telegram.messenger.LocaleController.getString(R.string.SpeechToTextPrivacyModels),
            org.telegram.messenger.LocaleController.getString(R.string.SpeechToTextPrivacyModelsText)),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL, 32, 0, 32, 16));
        layout.addView(hint(context, rp, R.drawable.speech_privacy_download, iconColor, org.telegram.messenger.LocaleController.getString(R.string.SpeechToTextPrivacyLanguages),
            org.telegram.messenger.LocaleController.getString(R.string.SpeechToTextPrivacyLanguagesText)),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL, 32, 0, 32, 16));

        final ButtonWithCounterView button = new ButtonWithCounterView(context, rp).setRound();
        button.setText(replaceUnderstood(getString(R.string.Understood)), false); // "👌 Understood" (as iOS)
        button.setOnClickListener(v -> {
            if (sheet[0] != null) sheet[0].dismiss();
        });
        layout.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 14, 18, 14, 0));

        final FrameLayout wrap = new FrameLayout(context);
        wrap.addView(layout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        sheet[0] = new BottomSheet.Builder(context, false, rp)
            .setCustomView(wrap, Gravity.TOP | Gravity.CENTER_HORIZONTAL)
            .show();
        sheet[0].fixNavigationBarKey(Theme.key_dialogBackground);
    }

    /** "Learn more ›" (the app's link + arrow), to append to a footer; {@code onClick} opens the sheet */
    public static CharSequence learnMore(Runnable onClick) {
        final SpannableStringBuilder link = AndroidUtilities.replaceSingleTag(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextLearnMoreLink), Theme.key_windowBackgroundWhiteBlueText4, 0, onClick); // "Learn More ›" (iOS)
        final SpannableString arrow = new SpannableString(">");
        final ColoredImageSpan span = new ColoredImageSpan(R.drawable.msg_arrowright);
        span.setColorKey(Theme.key_windowBackgroundWhiteBlueText4);
        span.setSize(dp(18));
        span.setWidth(dp(11));
        span.setTranslateX(-dp(5));
        arrow.setSpan(span, 0, arrow.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        final SpannableStringBuilder out = AndroidUtilities.replaceCharSequence(">", link, arrow);
        // the arrow is part of the link: the tap and its pressed highlight cover "Learn more ›" as one
        for (android.text.style.ClickableSpan cs : out.getSpans(0, out.length(), android.text.style.ClickableSpan.class)) {
            final int start = out.getSpanStart(cs), flags = out.getSpanFlags(cs);
            out.removeSpan(cs);
            out.setSpan(cs, start, out.length(), flags);
        }
        return out;
    }

    private static FrameLayout hint(Context context, Theme.ResourcesProvider rp, int icon, int iconColor, CharSequence title, CharSequence text) {
        final FrameLayout hint = new FrameLayout(context);
        final ImageView imageView = new ImageView(context);
        imageView.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
        imageView.setImageResource(icon);
        hint.addView(imageView, LayoutHelper.createFrame(24, 24, Gravity.LEFT | Gravity.TOP, 0, 8, 0, 0));
        final LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView t1 = new TextView(context);
        t1.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        t1.setTypeface(AndroidUtilities.bold());
        t1.setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(14));
        t1.setText(title);
        col.addView(t1, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2.6f, 0, 0));
        final TextView t2 = new TextView(context);
        t2.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, rp));
        t2.setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(14));
        t2.setText(text);
        col.addView(t2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2.6f, 0, 0));
        hint.addView(col, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.FILL_HORIZONTAL, 41, 0, 0, 0));
        return hint;
    }

    /** the mini demo: a smooth speech wave runs into the mic circle (waves ripple out of it), dissolving into particles
     *  that sweep around the circle and gather into words on the right — accent-blue as they form, settling to the text
     *  colour (as the voice field's new words); the ends fade out */
    public static class Hero extends View { // [SPEECH-SETTINGS-HERO] also on top of the speech settings page
        private final Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG), wave = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG),
            mask = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint words = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path barPath = new android.graphics.Path();
        private final Paint barStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Drawable mic;
        private final int accent, textColor;
        private final boolean dayHero; // [HERO-DAY]

        /** [HERO-DAY] the words: Night the accent a touch lighter; Day the accent deepened (it read pale on white) */
        private int wordsColor() {
            return dayHero ? androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFF000000, .18f)
                : androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFFFFFFFF, .22f);
        }
        private LinearGradient fade, tint;
        private int fadeW;
        private final String TEXT = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextPrivacyDemo) + " · ";
        private static final int DOTS = 96; // user 11-14: more of them, finer
        private final org.telegram.ui.Components.BlobDrawable big = new org.telegram.ui.Components.BlobDrawable(12, -1), tiny = new org.telegram.ui.Components.BlobDrawable(11, -1); // user 11-25: drawn in power saving too (low battery hid the waves)
        private long lastMs;
        // dp / s (user 11-14: from 44 for both — the bars ×0.75, the words ×1.25)
        private static final float SPEED = 36.3f, WORDS_SPEED = 55; // user 11-25: the bars 10 % faster (the words read faster)

        public Hero(Context context, Theme.ResourcesProvider rp) {
            this(context, rp, Theme.key_featuredStickers_addButton);
        }

        /** [SPEECH-SETTINGS-HERO] tinted with {@code accentKey} (the settings page: the switch's colour) */
        public Hero(Context context, Theme.ResourcesProvider rp, int accentKey) {
            super(context);
            accent = Theme.getColor(accentKey, rp);
            dayHero = AndroidUtilities.computePerceivedBrightness(Theme.getColor(Theme.key_windowBackgroundWhite, rp)) >= .5f;
            textColor = Theme.getColor(Theme.key_dialogTextBlack, rp);
            circle.setColor(accent);
            wave.setStyle(Paint.Style.STROKE);
            wave.setStrokeWidth(dpf2(1.6f));
            bar.setColor(accent);
            bar.setStrokeCap(Paint.Cap.ROUND);
            bar.setStrokeWidth(dpf2(3f));
            words.setTextSize(dp(17));
            mic = context.getResources().getDrawable(R.drawable.input_mic_pressed).mutate();
            mic.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
            mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        }

        /** a smooth speech envelope along the wave (a few slow sines, no jumps) */
        private static float envelope(float x) {
            final float a = .5f + .5f * (float) Math.sin(x * .021f);
            final float b = .5f + .5f * (float) Math.sin(x * .053f + 1.7f);
            final float c = .5f + .5f * (float) Math.sin(x * .113f + .4f);
            return .18f + .82f * (a * .45f + b * .35f + c * .20f);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final int w = getWidth(), h = getHeight();
            if (w <= 0) return;
            final float t = (SystemClock.uptimeMillis() % 1000000L) / 1000f;
            final float cx = w / 2f, cy = h / 2f, r = dp(36);
            final float run = t * dp(SPEED);
            final float inEdge = cx - r - dp(6), outEdge = cx + r + dp(10);
            final int sc = canvas.saveLayer(0, 0, w, h, null);
            // the voice: a smooth wave of bars gliding into the circle, melting away as it reaches it
            final float step = dp(6);
            final float shift = run % step;
            // [HERO-FLOW] user 11-25: the bars themselves travel RIGHT into the circle (they slid left while their pattern
            // ran right — the direction was unreadable)
            for (float x = inEdge - step + shift; x > -step; x -= step) {
                final float src = x - run; // where this bar is on the moving wave (continuous: no jumps)
                final float melt = Math.max(0f, Math.min(1f, (inEdge - x) / dp(34)));
                final float bh = (dp(5) + dp(24) * envelope(src)) * (.5f + .5f * melt); // [HERO-FLOW] still tall when it breaks
                bar.setAlpha((int) (255 * (.2f + .8f * melt)));
                // [HERO-FLOW] user 11-25: the bars stay straight up to the rim, then break into particles that split UP and
                // DOWN along the circle — the same arcs the orbiting particles fly (they used to bend into a ">" and
                // gather to the centre while the particles flew around: two opposite motions)
                if (melt > .35f) {
                    // [HERO-BEND] user 11-25 (as the iOS demo): nearing the waves a bar bends into an arc around the circle
                    final float q = Math.max(0f, Math.min(1f, 1f - (inEdge - x) / dp(30)));
                    final float bend = q * q * (3f - 2f * q);
                    if (bend < .01f) {
                        canvas.drawLine(x, cy - bh / 2f, x, cy + bh / 2f, bar);
                    } else {
                        final float R = Math.max(dp(8), cx - x);
                        barPath.rewind();
                        final int n = 8;
                        for (int i = 0; i <= n; i++) {
                            final float sv = (i / (float) n - .5f) * bh;
                            final float a = sv / R;
                            final float ax = cx - R * (float) Math.cos(a), ay = cy + R * (float) Math.sin(a);
                            final float px = x + (ax - x) * bend, py = cy + sv + (ay - cy - sv) * bend;
                            if (i == 0) barPath.moveTo(px, py); else barPath.lineTo(px, py);
                        }
                        barStroke.set(bar);
                        barStroke.setStyle(Paint.Style.STROKE);
                        barStroke.setStrokeCap(Paint.Cap.ROUND);
                        barStroke.setStrokeJoin(Paint.Join.ROUND);
                        canvas.drawPath(barPath, barStroke);
                    }
                } else {
                    final float split = 1f - melt / .35f; // 0 → 1 towards the rim
                    final float e = split * split * (3f - 2f * split);
                    final int pieces = 5;
                    final float baseA = bar.getAlpha();
                    final float dotR = Math.max(dpf2(.8f), bar.getStrokeWidth() / 2f * (1f - .5f * e));
                    for (int j = 0; j < pieces; j++) {
                        final float k = (j / (float) (pieces - 1)) * 2f - 1f; // -1 (top) … 1 (bottom)
                        final float side = Math.signum(k);
                        final float seedJ = (float) Math.sin((x - run) * .37f + j * 2.1f);
                        // outward along the circle: up for the top half, down for the bottom one, a little forward
                        final float py = cy + k * bh / 2f + side * e * (dp(10) + dp(6) * Math.abs(k)) + seedJ * dp(1.5f) * e;
                        final float px = x + e * dp(4) * (.6f + .4f * Math.abs(k));
                        final float pa = k == 0 ? (1f - e) : (1f - .6f * e); // the middle one fades first
                        bar.setAlpha((int) (baseA * pa));
                        canvas.drawCircle(px, py, dotR, bar);
                    }
                    bar.setAlpha((int) baseA);
                }
            }
            // the words: forming out of the circle on the right, accent first, settling to the text colour
            if (tint == null || fadeW != w) {
                tint = new LinearGradient(outEdge, 0, outEdge + 1, 0, wordsColor(), wordsColor(), Shader.TileMode.CLAMP);
                words.setShader(tint);
            }
            canvas.save();
            canvas.clipRect(outEdge, 0, w, h);
            final float tw = words.measureText(TEXT);
            final float base = cy - (words.ascent() + words.descent()) / 2f;
            final float wordsRun = t * dp(WORDS_SPEED);
            float tx = outEdge + dp(4) - (tw - wordsRun % tw);
            while (tx < w) {
                canvas.drawText(TEXT, tx, base, words);
                tx += tw;
            }
            canvas.restore();
            // the ends fade out
            if (fade == null || fadeW != w) {
                fadeW = w;
                fade = new LinearGradient(0, 0, w, 0, new int[]{0x00000000, 0xFF000000, 0xFF000000, 0x00000000}, new float[]{0f, .22f, .78f, 1f}, Shader.TileMode.CLAMP);
                mask.setShader(fade);
                tint = new LinearGradient(outEdge, 0, outEdge + 1, 0, wordsColor(), wordsColor(), Shader.TileMode.CLAMP);
                words.setShader(tint);
            }
            canvas.drawRect(0, 0, w, h, mask);
            canvas.restoreToCount(sc);
            // the voice recording's own two filled, slowly turning waves around the circle, breathing with the speech
            final long nowMs = SystemClock.uptimeMillis();
            final long dtMs = lastMs == 0 ? 16 : Math.min(64, nowMs - lastMs);
            lastMs = nowMs;
            if (big.minRadius == 0) {
                tiny.minRadius = r + dp(1);
                tiny.maxRadius = r + dp(1) + dp(12) * org.telegram.ui.Components.BlobDrawable.FORM_SMALL_MAX;
                // user 11-25: the outer wave a bit larger, apart from the inner one (they merged into one)
                big.minRadius = r + dp(7);
                big.maxRadius = r + dp(7) + dp(12) * org.telegram.ui.Components.BlobDrawable.FORM_BIG_MAX;
                tiny.generateBlob();
                big.generateBlob();
                // [HERO-DAY] user 11-25: Day — lighter waves around the circle
                big.paint.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(accent, dayHero ? 0x14 : 0x30));
                tiny.paint.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(accent, dayHero ? 0x20 : 0x48));
            }
            final float amp = .25f + .6f * envelope(-run); // what the wave brings in right now
            big.setValue(amp, true);
            tiny.setValue(amp, false);
            big.updateAmplitude(dtMs);
            tiny.updateAmplitude(dtMs);
            // user 11-25: calmer — the waves turned / morphed too fast and fussy (half the speed)
            big.update(big.amplitude, .5f);
            tiny.update(tiny.amplitude, .5f);
            canvas.save();
            float bs = org.telegram.ui.Components.BlobDrawable.SCALE_BIG_MIN + .5f * big.amplitude;
            canvas.scale(bs, bs, cx, cy);
            big.draw(cx, cy, canvas, big.paint);
            canvas.restore();
            canvas.save();
            bs = org.telegram.ui.Components.BlobDrawable.SCALE_SMALL_MIN + .5f * tiny.amplitude;
            canvas.scale(bs, bs, cx, cy);
            tiny.draw(cx, cy, canvas, tiny.paint);
            canvas.restore();
            // the voice turning into particles: they leave the wave at the circle's left, sweep over / under it and
            // gather into the words on the right (accent → the text colour on the way)
            for (int i = 0; i < DOTS; i++) {
                final float seed = (float) (Math.abs(Math.sin(i * 78.233) * 43758.5453) % 1.0);
                final float seed2 = (float) (Math.abs(Math.sin(i * 12.9898 + 4.1) * 43758.5453) % 1.0);
                final float life = 2.4f + 1.6f * seed; // each grain its own pace: no lock-step loop (slower)
                final float p = ((t + seed2 * 7f) / life) % 1f;
                final boolean over = seed2 > .5f;
                final float dir = over ? 1f : -1f;
                float px, py;
                if (p < .55f) {
                    // pulled in: an accretion spiral, slow far out, fast and tight near the rim
                    final float q = p / .55f, e = q * q;
                    final float ang = (float) Math.PI + dir * (.15f + 1.25f * e) * (float) Math.PI * (.6f + .4f * seed);
                    final float rad = r + dp(4) + (dp(34) + dp(18) * seed) * (1f - e);
                    final float sx = cx + (float) Math.cos(ang) * rad, sy = cy - (float) Math.sin(ang) * rad * (.62f + .2f * seed);
                    // born out of the breaking bars just left of the rim, then caught by the spiral
                    // [HERO-FLOW] born exactly where the bars break (the last ~12 dp before the rim, at a bar's height), so
                    // the bars → particles → orbit → words read as one stream
                    final float bx = inEdge - dp(2) - dp(10) * seed, by = cy + dir * (dp(2) + dp(12) * seed2);
                    final float c = Math.min(1f, q / .35f), cc = c * c * (3f - 2f * c);
                    px = bx + (sx - bx) * cc;
                    py = by + (sy - by) * cc;
                } else {
                    // thrown out on the right: an unwinding spiral that settles into the line of words
                    final float q = (p - .55f) / .45f, e = 1f - (1f - q) * (1f - q);
                    final float ang = dir * (1f - e) * .55f * (float) Math.PI;
                    final float rad = r + dp(3) + dp(16) * e;
                    px = cx + (float) Math.cos(ang) * rad;
                    py = cy - (float) Math.sin(ang) * rad * .7f;
                    final float k = q * q;
                    px += (outEdge + dp(8) + dp(26) * seed - px) * k;
                    py += (base - dp(6) + dp(4) * (seed2 - .5f) - py) * k;
                }
                // [HERO-FLOW] user 11-25: calmer where they pour into the words (down to half on the way to the text)
                final float a = (float) Math.sin(Math.PI * p) * (p < .55f ? 1f : 1f - .5f * ((p - .55f) / .45f));
                // user 11-14: blue all the way (a lighter or deeper blue per grain), fine; now and then a glowing star
                // [HERO-DAY] Day: crisp grains in the accent (a touch deeper per grain), no lightening / glow
                dot.setColor(dayHero ? androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFF000000, .15f * seed2)
                    : androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFFFFFFFF, .12f + .25f * seed2));
                final boolean star = seed > .87f;
                final float sz = star ? dpf2(1.1f) : dpf2(.5f) + dpf2(.6f) * seed;
                if (star) {
                    final float twk = .6f + .4f * (float) Math.sin(t * 6f + i);
                    if (!dayHero) { // [HERO-DAY] no soft halo in Day
                        dot.setAlpha((int) (70 * a * twk));
                        canvas.drawCircle(px, py, sz * 3.2f, dot);
                    }
                    dot.setAlpha((int) (255 * a * twk));
                    dot.setStrokeWidth(dpf2(.6f));
                    final float ray = sz * 3f * twk;
                    canvas.drawLine(px - ray, py, px + ray, py, dot);
                    canvas.drawLine(px, py - ray, px, py + ray, dot);
                }
                dot.setAlpha((int) (255 * a * (.45f + .55f * seed)));
                canvas.drawCircle(px, py, sz, dot);
            }
            canvas.drawCircle(cx, cy, r, circle);
            final int ms = dp(30);
            mic.setBounds((int) (cx - ms / 2f), (int) (cy - ms / 2f), (int) (cx + ms / 2f), (int) (cy + ms / 2f));
            mic.draw(canvas);
            invalidate();
        }
    }
}
