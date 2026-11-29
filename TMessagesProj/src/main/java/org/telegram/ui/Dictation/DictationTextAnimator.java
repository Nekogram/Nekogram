// [DICTATION] "Forming" text, the user's direction (pass 2):
//  1. character cascade — each newly recognised character scales up from 60 % and fades in, the characters of one
//     partial one after another (22 ms apart). Drawn inside the word's REAL advance (ReplacementSpan sized by the real text, one span per
//     word fragment so line breaking stays word-based) → no width jitter, no re-wrap. A revised word doesn't pop again.
//  2. new words are in the accent blue and ease to the normal text colour over ~750 ms. No glow/blur.
//  3. [DICT-DRAFT] streaming words tinyasr may still revise are drawn at 50 % and ease to full once its second pass
//     confirms them.
// Works on the composer's Editable; active spans are re-set each frame so the EditText redraws just their block.
//
// "Enhancing…": a ShimmerSpan tints the text with soft drifting colour light (the glow's palette), always keeping the
// text more contrasty than the field; the rebuild (DictationRebuild) then takes the tinted glyphs over in one sweep.
package org.telegram.ui.Dictation;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.os.SystemClock;
import android.text.Editable;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.CharacterStyle;
import android.text.style.ReplacementSpan;
import android.text.style.UpdateAppearance;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;

public class DictationTextAnimator {

    public static final long WORD_DURATION = 750;   // blue → text colour, after the word resolved
    private static final long POP_DURATION = 320, POP_STAGGER = 22; // per character
    private static final float DRAFT_ALPHA = .5f;
    private static final long SETTLE_DURATION = 300;
    private static final float POP_FROM_SCALE = .6f;

    public interface WordListener {
        /** A word started forming at [start, end) of the Editable. */
        void onWordBorn(int start, int end);
    }

    /** Appearance-only span: accent blue from birth until {@code start}, then eases to the base colour. */
    public static class FormingSpan extends CharacterStyle implements UpdateAppearance {
        final long start;
        long appear; // 0 = visible at once (live text); else fades in from this moment (AI rewrite)
        int accent, base;
        boolean announced;

        FormingSpan(long start, int accent, int base) {
            this.start = start;
            this.accent = accent;
            this.base = base;
        }

        float progress(long now) {
            return Math.max(0f, Math.min(1f, (now - start) / (float) WORD_DURATION));
        }

        @Override
        public void updateDrawState(TextPaint tp) {
            final long now = SystemClock.uptimeMillis();
            final float c = easeInOut(progress(now));
            final int color = ColorUtils.blendARGB(accent, base, c);
            tp.setColor(color);
            if (appear > 0) {
                final float a = easeOut(Math.max(0f, Math.min(1f, (now - appear) / 220f)));
                tp.setAlpha((int) (android.graphics.Color.alpha(color) * a));
            }
        }
    }

    /** [DICT-DRAFT] streaming text at {@link #DRAFT_ALPHA}; once {@code settle} is set it eases to full. Kept last among
     *  the spans (re-added after new ones) so it scales the alpha FormingSpan's colour set. */
    public static class DraftSpan extends CharacterStyle implements UpdateAppearance {
        long settle; // 0 = still a draft

        float alpha(long now) {
            if (settle == 0) return DRAFT_ALPHA;
            return DRAFT_ALPHA + (1f - DRAFT_ALPHA) * easeInOut(Math.max(0f, Math.min(1f, (now - settle) / (float) SETTLE_DURATION)));
        }

        boolean done(long now) {
            return settle != 0 && now >= settle + SETTLE_DURATION;
        }

        @Override
        public void updateDrawState(TextPaint tp) {
            final int a0 = tp.getAlpha();
            tp.setAlpha((int) (a0 * alpha(SystemClock.uptimeMillis())));
        }
    }

    /** [DICT-DRAFT] the draft alpha over {@code text}[i] (PopSpan draws its own run, CharacterStyles don't reach it). */
    static float draftAlpha(CharSequence text, int i, long now) {
        if (!(text instanceof Spanned)) return 1f;
        float a = 1f;
        for (DraftSpan d : ((Spanned) text).getSpans(i, i + 1, DraftSpan.class)) a *= d.alpha(now);
        return a;
    }

    /** One new word fragment [start, end): its characters scale up from {@link #POP_FROM_SCALE} and fade in, the first
     *  from {@code appear}, each next {@link #POP_STAGGER} later. Size = the real text's advance, so nothing moves. */
    public static class PopSpan extends ReplacementSpan {
        final long appear;
        final int color;

        /** {@code color}: TextLine doesn't apply CharacterStyle spans to a ReplacementSpan's run, so the word is coloured
         *  explicitly (the accent blue it forms in). */
        PopSpan(long appear, int color) {
            this.appear = appear;
            this.color = color;
        }

        int length;

        boolean done(long now) {
            return now >= appear + Math.max(0, length - 1) * POP_STAGGER + POP_DURATION;
        }

        @Override
        public int getSize(@NonNull android.graphics.Paint paint, CharSequence text, int start, int end, android.graphics.Paint.FontMetricsInt fm) {
            if (fm != null) paint.getFontMetricsInt(fm);
            return Math.round(paint.measureText(text, start, end));
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, @NonNull android.graphics.Paint paint) {
            final long now = SystemClock.uptimeMillis();
            final int color0 = paint.getColor();
            final float cy = y - paint.getTextSize() * .35f;
            paint.setColor(color);
            int i = start;
            while (i < end) {
                // one grapheme at a time (a surrogate pair / combining mark stays with its base)
                int n = i + Character.charCount(Character.codePointAt(text, i));
                while (n < end && Character.getType(text.charAt(n)) == Character.NON_SPACING_MARK) n++;
                final float t = Math.max(0f, Math.min(1f, (now - appear - (i - start) * POP_STAGGER) / (float) POP_DURATION));
                if (t > 0f) {
                    final float cx = x + paint.measureText(text, start, i);
                    final float w = paint.measureText(text, i, n);
                    final float sc = POP_FROM_SCALE + (1f - POP_FROM_SCALE) * easeOutBack(t);
                    paint.setAlpha((int) (android.graphics.Color.alpha(color) * easeOut(Math.min(1f, t * 1.6f)) * draftAlpha(text, i, now)));
                    canvas.save();
                    canvas.scale(sc, sc, cx + w / 2f, cy);
                    canvas.drawText(text, i, n, cx, y, paint);
                    canvas.restore();
                }
                i = n;
            }
            paint.setColor(color0);
        }
    }

    /** The "Enhancing…" band through the letters. One shared gradient, moved with a matrix — no per-frame allocation. */
    public static class ShimmerSpan extends CharacterStyle implements UpdateAppearance {
        final DictationTextAnimator owner;

        ShimmerSpan(DictationTextAnimator owner) {
            this.owner = owner;
        }

        @Override
        public void updateDrawState(TextPaint tp) {
            if (owner.shimmerShader == null || owner.shimmerAmount <= 0f) return;
            tp.setShader(owner.shimmerShader);
            tp.setColor(0xFFFFFFFF);
        }
    }

    static float easeOut(float t) {
        final float u = 1f - t;
        return 1f - u * u * u;
    }

    static float easeOutBack(float t) {
        final float c = 1.4f, u = t - 1f;
        return 1f + (c + 1f) * u * u * u + c * u * u;
    }

    static float easeInOut(float t) {
        return t < .5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    private final TextView editText; // an EditText, or a TextView holding an Editable (BufferType.EDITABLE)
    private int accent, base, shimmerMid, shimmerEnd;
    private float tintK = .5f;
    private boolean ticking;
    private WordListener wordListener;
    private DraftSpan draft; // [DICT-DRAFT] over the streaming tail, null = all final

    // shimmer state
    private ShimmerSpan shimmerSpan;
    LinearGradient shimmerShader;
    private final Matrix shimmerMatrix = new Matrix();
    float shimmerAmount;

    public DictationTextAnimator(TextView editText) {
        this.editText = editText;
    }

    public void setWordListener(WordListener l) {
        wordListener = l;
    }

    public void setColors(int accent, int base, boolean dark) {
        this.accent = accent;
        this.base = base;
        // the glow's palette through the glyphs: Night blue → violet, Day blue → sea green (sea glass)
        this.shimmerMid = DictationGlow.nightTint(dark ? 0xFF5B8CFF : 0xFF1565C8); // [DICT-NIGHT-HUE] (Day too: an orange theme's Enhancing isn't teal)
        this.shimmerEnd = DictationGlow.nightTint(dark ? 0xFFA27CFF : 0xFF0E8C84);
        this.tintK = dark ? .6f : .75f; // Dark: the tint over white stays light; Light: over near-black stays dark
        shimmerShader = null;
    }

    private void ensureShimmerShader() {
        if (shimmerShader != null) return;
        final float w = AndroidUtilities.dp(150);
        final int a = ColorUtils.blendARGB(base, shimmerMid, tintK), b = ColorUtils.blendARGB(base, shimmerEnd, tintK);
        shimmerShader = new LinearGradient(0, 0, w, 0,
            new int[]{base, a, ColorUtils.blendARGB(a, b, .5f), b, base},
            new float[]{0f, .3f, .5f, .7f, 1f}, Shader.TileMode.MIRROR);
    }

    /**
     * Replace the dictated region [regionStart, end) with {@code next}. The longest common prefix stays untouched; only the
     * changed tail is replaced, and its new words cascade in.
     */
    public void setRegionText(int regionStart, String next) {
        setRegionText(regionStart, next, -1);
    }

    /** {@code stable}: the first chars of {@code next} that are final, the rest is drawn as a draft (-1 = all final). */
    public void setRegionText(int regionStart, String next, int stable) {
        final Editable e = editText.getEditableText();
        if (e == null) return;
        regionStart = Math.max(0, Math.min(regionStart, e.length()));
        final String cur = e.subSequence(regionStart, e.length()).toString();
        if (cur.equals(next)) {
            setDraftFrom(e, stable < 0 ? e.length() : regionStart + stable);
            return;
        }
        int p = 0;
        final int max = Math.min(cur.length(), next.length());
        while (p < max && cur.charAt(p) == next.charAt(p)) p++;
        final String add = next.substring(p);
        // words the change replaces are revisions; any beyond them are new speech (a partial usually replaces just the
        // previous one's trailing punctuation, e.g. "Let's." → "Let's do this way.")
        final int revised = letterWords(cur.substring(p));
        // the IME may still hold a composing region over the last word; editing under it lets the keyboard re-commit its
        // stale buffer later (a stray letter after the final period, e.g. "problem.p") → drop composing spans first
        android.view.inputmethod.BaseInputConnection.removeComposingSpans(e);
        final boolean append = regionStart + p == e.length();
        if (append) {
            e.append(add);
        } else {
            e.replace(regionStart + p, e.length(), add);
        }
        // fresh speech pops in; a revision is just quietly recoloured blue
        markLive(e, regionStart + p, regionStart + p + add.length(), append ? 0 : revised);
        setDraftFrom(e, stable < 0 ? e.length() : regionStart + stable);
        if (editText instanceof EditText) ((EditText) editText).setSelection(e.length());
        tick();
    }

    /** [DICT-DRAFT] all streaming text is final: it eases to full. */
    public void settleDraft() {
        final Editable e = editText.getEditableText();
        if (e != null) setDraftFrom(e, e.length());
    }

    /** [DICT-DRAFT] [from, end) is the draft; what the draft held before {@code from} settles to full. */
    private void setDraftFrom(Editable e, int from) {
        final int end = e.length();
        from = Math.max(0, Math.min(from, end));
        final long now = SystemClock.uptimeMillis();
        if (draft != null) {
            final int ds = e.getSpanStart(draft);
            if (ds >= 0 && ds < from) {
                final DraftSpan settled = new DraftSpan();
                settled.settle = now;
                e.setSpan(settled, ds, from, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            e.removeSpan(draft);
            draft = null;
        }
        // re-added after this update's FormingSpans: the draft alpha applies over their colour
        for (DraftSpan d : e.getSpans(0, end, DraftSpan.class)) {
            final int st = e.getSpanStart(d), en = e.getSpanEnd(d);
            e.removeSpan(d);
            if (en > st) e.setSpan(d, st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (from < end) {
            draft = new DraftSpan();
            e.setSpan(draft, from, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        tick();
    }

    /** The changed tail, word by word: the first {@code revised} words (with letters) only recolour, the characters after
     *  them pop in {@link #POP_STAGGER} apart. */
    private void markLive(Editable e, int from, int to, int revised) {
        final long now = SystemClock.uptimeMillis();
        int k = 0, w = 0;
        int i = from;
        while (i < to) {
            while (i < to && Character.isWhitespace(e.charAt(i))) i++;
            if (i >= to) break;
            int j = i;
            while (j < to && !Character.isWhitespace(e.charAt(j))) j++;
            final boolean isRevision = w < revised;
            if (hasLetter(e, i, j)) w++;
            addWord(e, i, j, isRevision ? 0 : now + k * POP_STAGGER, now);
            if (!isRevision) k += j - i;
            i = j;
        }
    }

    private static boolean hasLetter(CharSequence s, int from, int to) {
        for (int i = from; i < to; i++) {
            if (Character.isLetterOrDigit(s.charAt(i))) return true;
        }
        return false;
    }

    private static int letterWords(String s) {
        int n = 0;
        for (String w : s.trim().split("\\s+")) {
            if (hasLetter(w, 0, w.length())) n++;
        }
        return n;
    }

    /** Re-form the whole text of [from, to) word by word (AI result / reset): each word fades in blue, {@code stagger}
     *  apart, then settles to the text colour. Calm — no cipher here. */
    public void formRange(int from, int to, long stagger) {
        final Editable e = editText.getEditableText();
        if (e == null) return;
        final long now = SystemClock.uptimeMillis();
        int i = from, k = 0;
        while (i < to) {
            while (i < to && Character.isWhitespace(e.charAt(i))) i++;
            if (i >= to) break;
            int j = i;
            while (j < to && !Character.isWhitespace(e.charAt(j))) j++;
            final FormingSpan span = new FormingSpan(now + k * stagger + 260, accent, base);
            span.appear = now + k * stagger;
            e.setSpan(span, i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            k++;
            i = j;
        }
        tick();
    }

    private void addWord(Editable e, int i, int j, long appear, long now) {
        // the whole word (it may have started before i) turns blue again and settles to the text colour
        int ws = i, we = j;
        while (ws > 0 && !Character.isWhitespace(e.charAt(ws - 1))) ws--;
        while (we < e.length() && !Character.isWhitespace(e.charAt(we))) we++;
        for (FormingSpan old : e.getSpans(ws, we, FormingSpan.class)) {
            if (e.getSpanStart(old) < we && e.getSpanEnd(old) > ws) e.removeSpan(old);
        }
        if (appear > 0) {
            final PopSpan pop = new PopSpan(appear, accent);
            pop.length = j - i;
            e.setSpan(pop, i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        e.setSpan(new FormingSpan(Math.max(now, appear), accent, base), ws, we, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    public boolean isAnimating() {
        final Editable e = editText.getEditableText();
        return e != null && e.getSpans(0, e.length(), FormingSpan.class).length > 0;
    }

    public void clear() {
        final Editable e = editText.getEditableText();
        if (e == null) return;
        for (FormingSpan s : e.getSpans(0, e.length(), FormingSpan.class)) {
            e.removeSpan(s);
        }
        for (PopSpan s : e.getSpans(0, e.length(), PopSpan.class)) {
            e.removeSpan(s);
        }
        for (DraftSpan s : e.getSpans(0, e.length(), DraftSpan.class)) {
            e.removeSpan(s);
        }
        draft = null;
    }

    // ---------------------------------------------------------------- shimmer

    public void setShimmer(boolean on) {
        final Editable e = editText.getEditableText();
        if (e == null) return;
        if (on) {
            ensureShimmerShader();
            if (shimmerSpan == null) shimmerSpan = new ShimmerSpan(this);
            shimmerAmount = 1f;
            e.setSpan(shimmerSpan, 0, e.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            tick();
        } else if (shimmerSpan != null) {
            shimmerAmount = 0f;
            e.removeSpan(shimmerSpan);
        }
    }

    /**
     * "Thinking": soft colour light drifting through the glyphs — a mirrored multi-stop gradient (base / tint A / base /
     * tint B, ~150 dp period) whose angle sways and which drifts slowly; one shader, moved with a matrix. The tints are
     * mixes with the text colour, so the text stays brighter (Dark) / darker (Light) than the field at all times.
     */
    public void setOrganic(float seconds) {
        if (shimmerShader == null) return;
        final float ang = 28f * (float) Math.sin(seconds * .45f) + 12f * (float) Math.sin(seconds * .23f + 1.3f);
        shimmerMatrix.reset();
        shimmerMatrix.setRotate(ang);
        shimmerMatrix.postTranslate(AndroidUtilities.dp(46) * seconds, AndroidUtilities.dp(10) * (float) Math.sin(seconds * .7f));
        shimmerShader.setLocalMatrix(shimmerMatrix);
    }

    private void tick() {
        if (ticking) return;
        ticking = true;
        editText.postOnAnimation(frame);
    }

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            final Editable e = editText.getEditableText();
            if (e == null) {
                ticking = false;
                return;
            }
            final long now = SystemClock.uptimeMillis();
            boolean any = false;
            for (PopSpan s : e.getSpans(0, e.length(), PopSpan.class)) {
                final int st = e.getSpanStart(s), en = e.getSpanEnd(s);
                if (st < 0 || en <= st || s.done(now)) {
                    e.removeSpan(s);
                } else {
                    e.setSpan(s, st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    any = true;
                }
            }
            final FormingSpan[] spans = e.getSpans(0, e.length(), FormingSpan.class);
            for (FormingSpan s : spans) {
                final int st = e.getSpanStart(s), en = e.getSpanEnd(s);
                if (st < 0 || en <= st) {
                    e.removeSpan(s);
                    continue;
                }
                if (s.progress(now) >= 1f) {
                    e.removeSpan(s);
                } else {
                    if (now >= (s.appear > 0 ? s.appear : s.start) - 16) {
                        if (!s.announced) {
                            s.announced = true;
                            if (wordListener != null) wordListener.onWordBorn(st, en);
                        }
                        // same range again → SpanWatcher → the TextView invalidates this block's display list
                        e.setSpan(s, st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    any = true;
                }
            }
            for (DraftSpan s : e.getSpans(0, e.length(), DraftSpan.class)) {
                if (s.settle == 0) continue;
                final int st = e.getSpanStart(s), en = e.getSpanEnd(s);
                if (st < 0 || en <= st || s.done(now)) {
                    e.removeSpan(s);
                } else {
                    e.setSpan(s, st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    any = true;
                }
            }
            if (shimmerSpan != null && shimmerAmount > 0f) {
                final int st = e.getSpanStart(shimmerSpan);
                if (st >= 0) {
                    e.setSpan(shimmerSpan, 0, e.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
                    any = true;
                }
            }
            if (any) {
                editText.postOnAnimation(this);
            } else {
                ticking = false;
            }
        }
    };
}
