// [DICTATION-PRIVACY] user 11-14: "Learn more ›" under on-device transcription — the standard info layer (as the archive /
// user rating ones): a mini demo on top (a voice waveform runs into a blue mic circle with waves, text comes out of it),
// a title, a line, three points on how it stays private, and "👌 Got it".
package org.telegram.ui.Dictation;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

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
        final BottomSheet[] sheet = new BottomSheet[1];
        final LinearLayout layout = new LinearLayout(context) {
            @Override
            protected void onMeasure(int w, int h) {
                super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(dp(400), MeasureSpec.getSize(w)), MeasureSpec.EXACTLY), h);
            }
        };
        layout.setOrientation(LinearLayout.VERTICAL);

        layout.addView(new Hero(context, rp), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 120, Gravity.CENTER_HORIZONTAL, 0, 16, 0, 10));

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

        // user 11-14: no "model" (a scary word) and nothing "living" on the phone
        layout.addView(hint(context, rp, R.drawable.msg2_devices, org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextPrivacyOnPhone),
            org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextPrivacyOnPhoneText)),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL, 32, 0, 32, 16));
        layout.addView(hint(context, rp, R.drawable.menu_privacy, org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextPrivacyNothingLeaves),
            org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextPrivacyNothingLeavesText)),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL, 32, 0, 32, 16));
        layout.addView(hint(context, rp, R.drawable.msg2_data, org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextPrivacyCompact),
            org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextPrivacyCompactText)),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL, 32, 0, 32, 16));

        final ButtonWithCounterView button = new ButtonWithCounterView(context, rp).setRound();
        final SpannableStringBuilder label = new SpannableStringBuilder("👌  Got it");
        final ColoredImageSpan finger = new ColoredImageSpan(R.drawable.filled_understood);
        label.setSpan(finger, 0, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        button.setText(label, false);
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
        final SpannableStringBuilder link = AndroidUtilities.replaceSingleTag(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextLearnMore), Theme.key_windowBackgroundWhiteBlueText4, 0, onClick);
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

    private static FrameLayout hint(Context context, Theme.ResourcesProvider rp, int icon, CharSequence title, CharSequence text) {
        final FrameLayout hint = new FrameLayout(context);
        final ImageView imageView = new ImageView(context);
        imageView.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_dialogTextBlack, rp), PorterDuff.Mode.SRC_IN));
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
    private static class Hero extends View {
        private final Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG), wave = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG),
            mask = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint words = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Drawable mic;
        private final int accent, textColor;
        private LinearGradient fade, tint;
        private int fadeW;
        private final String TEXT = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextPrivacyDemo) + " · ";
        private static final int DOTS = 96; // user 11-14: more of them, finer
        private final org.telegram.ui.Components.BlobDrawable big = new org.telegram.ui.Components.BlobDrawable(12), tiny = new org.telegram.ui.Components.BlobDrawable(11);
        private long lastMs;
        // dp / s (user 11-14: from 44 for both — the bars ×0.75, the words ×1.25)
        private static final float SPEED = 33, WORDS_SPEED = 55;

        Hero(Context context, Theme.ResourcesProvider rp) {
            super(context);
            accent = Theme.getColor(Theme.key_featuredStickers_addButton, rp);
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
            for (float x = inEdge - shift; x > -step; x -= step) {
                final float src = x - run; // where this bar is on the moving wave (continuous: no jumps)
                final float melt = Math.max(0f, Math.min(1f, (inEdge - x) / dp(34)));
                final float bh = (dp(6) + dp(30) * envelope(src)) * (.2f + .8f * melt * melt);
                bar.setAlpha((int) (255 * (.2f + .8f * melt)));
                // lensing: next to the circle the bars lean / curve along its edge — and break apart into pieces
                final float lean = (1f - melt) * (1f - melt) * dp(7);
                if (melt > .75f) {
                    canvas.drawLine(x - lean, cy - bh / 2f, x + lean * .35f, cy, bar);
                    canvas.drawLine(x + lean * .35f, cy, x - lean, cy + bh / 2f, bar);
                } else {
                    final float split = 1f - melt / .75f; // 0 → 1 towards the rim
                    final int pieces = 3;
                    final float seg = bh / pieces;
                    for (int j = 0; j < pieces; j++) {
                        final float y0 = cy - bh / 2f + seg * j, y1 = y0 + seg;
                        final float mid = (y0 + y1) / 2f;
                        final float spread = (mid - cy) * .6f * split; // the pieces drift apart vertically
                        final float half = seg * (1f - .7f * split) / 2f;
                        final float lx = x - lean * Math.abs(mid - cy) / Math.max(1f, bh / 2f);
                        canvas.drawLine(lx, mid + spread - half, lx, mid + spread + half, bar);
                    }
                }
            }
            // the words: forming out of the circle on the right, accent first, settling to the text colour
            if (tint == null || fadeW != w) {
                tint = new LinearGradient(outEdge, 0, outEdge + 1, 0, androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFFFFFFFF, .22f), androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFFFFFFFF, .22f), Shader.TileMode.CLAMP);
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
                tint = new LinearGradient(outEdge, 0, outEdge + 1, 0, androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFFFFFFFF, .22f), androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFFFFFFFF, .22f), Shader.TileMode.CLAMP);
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
                big.minRadius = r + dp(3);
                big.maxRadius = r + dp(3) + dp(10) * org.telegram.ui.Components.BlobDrawable.FORM_BIG_MAX;
                tiny.generateBlob();
                big.generateBlob();
                big.paint.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 0x30));
                tiny.paint.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 0x48));
            }
            final float amp = .25f + .6f * envelope(-run); // what the wave brings in right now
            big.setValue(amp, true);
            tiny.setValue(amp, false);
            big.updateAmplitude(dtMs);
            tiny.updateAmplitude(dtMs);
            big.update(big.amplitude, 1.01f);
            tiny.update(tiny.amplitude, 1.02f);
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
                    final float bx = inEdge - dp(6) - dp(26) * seed, by = cy + dir * (dp(3) + dp(13) * seed2);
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
                final float a = (float) Math.sin(Math.PI * p);
                // user 11-14: blue all the way (a lighter or deeper blue per grain), fine; now and then a glowing star
                dot.setColor(androidx.core.graphics.ColorUtils.blendARGB(accent, 0xFFFFFFFF, .12f + .25f * seed2));
                final boolean star = seed > .87f;
                final float sz = star ? dpf2(1.1f) : dpf2(.5f) + dpf2(.6f) * seed;
                if (star) {
                    final float twk = .6f + .4f * (float) Math.sin(t * 6f + i);
                    dot.setAlpha((int) (70 * a * twk));
                    canvas.drawCircle(px, py, sz * 3.2f, dot);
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
