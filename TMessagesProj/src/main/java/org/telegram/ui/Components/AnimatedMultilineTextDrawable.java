package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.animation.TimeInterpolator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.Layout;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ReplacementSpan;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Multiline text drawable that animates word-level diffs between layouts, similar to
 * {@link AnimatedTextView.AnimatedTextDrawable} but supporting wrapped multiline {@link StaticLayout}s.
 * Unchanged words stay visible (gliding smoothly if reflow shifts their position), newly added words
 * fade/slide/scale in with a subtle cascade, and removed/revised words fade/slide out.
 */
public class AnimatedMultilineTextDrawable extends Drawable {

    private final TextPaint ownPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private TextPaint externalPaint;

    private StaticLayout currentLayout;
    private float currentLayoutXOffset;
    private CharSequence currentText;
    private int maxWidth;

    private final ArrayList<Part> currentParts = new ArrayList<>();
    private final ArrayList<ExitingPart> exitingParts = new ArrayList<>();

    private final Path tmpPath = new Path();
    private final RectF tmpRect = new RectF();

    private long animateDuration = 260;
    private long animateDelay = 0;
    private long charStagger = 14;
    private long maxBatchWave = 300;
    private float moveAmplitude = 0.18f;
    private float scaleAmplitude = 0.18f;
    private boolean moveDown = false;
    private TimeInterpolator animateInterpolator = CubicBezierInterpolator.EASE_OUT_QUINT;

    private int alpha = 255;

    private static final int MAX_LCS_CELLS = 250000;

    private static class CharPart {
        final RectF rect;
        final float targetX;
        final float targetY;
        final float fromY;
        final float fromScale;
        final long startTime;
        final long duration;

        CharPart(RectF rect, float layoutXOffset, float moveDelta, float scaleAmplitude, long startTime, long duration) {
            this.rect = rect;
            this.targetX = layoutXOffset + rect.left;
            this.targetY = rect.top;
            this.fromY = this.targetY + moveDelta;
            this.fromScale = 1f - scaleAmplitude;
            this.startTime = startTime;
            this.duration = duration;
        }

        float rawProgress(long now) {
            if (duration <= 0) return 1f;
            if (now <= startTime) return 0f;
            if (now >= startTime + duration) return 1f;
            return (now - startTime) / (float) duration;
        }
    }

    private static class Part {
        final String key;
        final Class<?> replacementSpanClass;
        final int line;
        final int segStart;
        final int segEnd;
        final RectF rect;
        final boolean hasSpan;

        float targetX;
        float targetY;
        float fromX;
        float fromY;
        float fromAlpha;
        float fromScale;
        long startTime;
        long duration;
        long endTime;
        CharPart[] charParts;

        Part(String key, Class<?> replacementSpanClass, int line, int segStart, int segEnd, RectF rect, boolean hasSpan, float layoutXOffset) {
            this.key = key;
            this.replacementSpanClass = replacementSpanClass;
            this.line = line;
            this.segStart = segStart;
            this.segEnd = segEnd;
            this.rect = rect;
            this.hasSpan = hasSpan;
            this.targetX = layoutXOffset + rect.left;
            this.targetY = rect.top;
            this.fromX = targetX;
            this.fromY = targetY;
            this.fromAlpha = 1f;
            this.fromScale = 1f;
        }

        boolean matches(Part other) {
            if (replacementSpanClass != null || other.replacementSpanClass != null) {
                if (replacementSpanClass != other.replacementSpanClass) {
                    return false;
                }
                // Replacement spans like LoadingPointsSpan match by span type + text
                return key.equals(other.key);
            }
            return key.equals(other.key);
        }

        boolean isAnimating(long now) {
            if (charParts != null) {
                return now < endTime;
            }
            return duration > 0 && now < startTime + duration;
        }

        float rawProgress(long now) {
            if (charParts != null) {
                final long total = endTime - startTime;
                if (total <= 0) return 1f;
                if (now <= startTime) return 0f;
                if (now >= endTime) return 1f;
                return (now - startTime) / (float) total;
            }
            if (duration <= 0) return 1f;
            if (now <= startTime) return 0f;
            if (now >= startTime + duration) return 1f;
            return (now - startTime) / (float) duration;
        }
    }

    private static class ExitingPart {
        final StaticLayout layout;
        final float layoutXOffset;
        final int line;
        final RectF rect;
        final boolean hasSpan;
        final float fromX;
        final float fromY;
        final float toY;
        final float fromAlpha;
        final float fromScale;
        final long startTime;
        final long duration;

        ExitingPart(StaticLayout layout, float layoutXOffset, int line, RectF rect, boolean hasSpan,
                    float fromX, float fromY, float toY, float fromAlpha, float fromScale,
                    long startTime, long duration) {
            this.layout = layout;
            this.layoutXOffset = layoutXOffset;
            this.line = line;
            this.rect = rect;
            this.hasSpan = hasSpan;
            this.fromX = fromX;
            this.fromY = fromY;
            this.toY = toY;
            this.fromAlpha = fromAlpha;
            this.fromScale = fromScale;
            this.startTime = startTime;
            this.duration = duration;
        }
    }

    public AnimatedMultilineTextDrawable() {
        ownPaint.setTextSize(dp(16));
    }

    public void setTextPaint(TextPaint paint) {
        this.externalPaint = paint;
    }

    public TextPaint getPaint() {
        return externalPaint != null ? externalPaint : ownPaint;
    }

    public void setTextSize(float textSizePx) {
        ownPaint.setTextSize(textSizePx);
    }

    public void setTextColor(int color) {
        ownPaint.setColor(color);
        invalidateSelf();
    }

    public void setTypeface(Typeface typeface) {
        ownPaint.setTypeface(typeface);
    }

    public void setMaxWidth(int maxWidth) {
        this.maxWidth = maxWidth;
    }

    public void setAnimationProperties(float moveAmplitude, long startDelay, long duration, TimeInterpolator interpolator) {
        this.moveAmplitude = moveAmplitude;
        this.animateDelay = startDelay;
        this.animateDuration = duration;
        this.animateInterpolator = interpolator;
    }

    public void setScaleProperty(float scaleAmplitude) {
        this.scaleAmplitude = scaleAmplitude;
    }

    public void setCharWave(long charStaggerMs, long maxBatchWaveMs) {
        this.charStagger = charStaggerMs;
        this.maxBatchWave = maxBatchWaveMs;
    }

    public void setMoveDown(boolean moveDown) {
        this.moveDown = moveDown;
    }

    public StaticLayout getLayout() {
        return currentLayout;
    }

    public CharSequence getText() {
        return currentText;
    }

    public float getWidth() {
        return currentLayout != null ? currentLayout.getWidth() : 0;
    }

    public float getHeight() {
        return currentLayout != null ? currentLayout.getHeight() : 0;
    }

    public void reset() {
        currentLayout = null;
        currentLayoutXOffset = 0;
        currentText = null;
        currentParts.clear();
        exitingParts.clear();
    }

    public void cancelAnimation() {
        exitingParts.clear();
        for (int i = 0; i < currentParts.size(); i++) {
            Part p = currentParts.get(i);
            p.fromX = p.targetX;
            p.fromY = p.targetY;
            p.fromAlpha = 1f;
            p.fromScale = 1f;
            p.startTime = 0;
            p.duration = 0;
            p.endTime = 0;
            p.charParts = null;
        }
        invalidateSelf();
    }

    public boolean isAnimating() {
        if (!exitingParts.isEmpty()) {
            return true;
        }
        final long now = SystemClock.uptimeMillis();
        for (int i = 0; i < currentParts.size(); i++) {
            if (currentParts.get(i).isAnimating(now)) {
                return true;
            }
        }
        return false;
    }

    public void setText(CharSequence text, boolean animated) {
        setText(text, maxWidth, animated);
    }

    public void setText(CharSequence text, int width, boolean animated) {
        if (text == null) {
            text = "";
        }
        if (width <= 0) {
            width = Math.min(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y);
        }
        StaticLayout layout = makeLayout(text, getPaint(), width);
        setLayout(layout, 0f, animated);
    }

    public void setLayout(@Nullable StaticLayout layout, float layoutXOffset, boolean animated) {
        if (layout == null) {
            reset();
            invalidateSelf();
            return;
        }
        final CharSequence newText = layout.getText();
        if (currentLayout != null &&
                TextUtils.equals(currentText, newText) &&
                currentLayout.getWidth() == layout.getWidth() &&
                Math.abs(currentLayoutXOffset - layoutXOffset) < 0.5f &&
                !hasDifferentReplacementSpans(currentText, newText)) {
            currentLayout = layout;
            currentText = newText;
            currentLayoutXOffset = layoutXOffset;
            return;
        }

        final long now = SystemClock.uptimeMillis();
        final ArrayList<Part> newParts = tokenize(layout, layoutXOffset);

        if (!animated) {
            currentLayout = layout;
            currentLayoutXOffset = layoutXOffset;
            currentText = newText;
            currentParts.clear();
            currentParts.addAll(newParts);
            exitingParts.clear();
            invalidateSelf();
            return;
        }

        final StaticLayout oldLayout = currentLayout;
        final float oldLayoutXOffset = currentLayoutXOffset;
        final ArrayList<Part> oldParts = new ArrayList<>(currentParts);

        final int oldN = oldParts.size();
        final int newN = newParts.size();
        final int[] oldToNew = new int[oldN];
        final int[] newToOld = new int[newN];
        Arrays.fill(oldToNew, -1);
        Arrays.fill(newToOld, -1);

        if (oldN > 0 && newN > 0) {
            diffParts(oldParts, newParts, oldToNew, newToOld);
        }

        final float textSize = layout.getPaint().getTextSize();
        final float moveDelta = textSize * moveAmplitude * (moveDown ? -1f : 1f);

        // Count total newly added wave units (graphemes for LTR, whole words for RTL cursive scripts & spans)
        int totalAddedUnits = 0;
        for (int j = 0; j < newN; j++) {
            if (newToOld[j] < 0) {
                final Part np = newParts.get(j);
                if (np.replacementSpanClass != null || isRtlRange(newText, np.segStart, np.segEnd)) {
                    totalAddedUnits++;
                } else {
                    totalAddedUnits += countGraphemes(newText, np.segStart, np.segEnd);
                }
            }
        }
        final float effectiveCharStagger = totalAddedUnits > 1
                ? Math.min((float) charStagger, maxBatchWave / (float) (totalAddedUnits - 1))
                : 0f;

        final long exitDuration = Math.max(110, (long) (animateDuration * 0.45f));
        final boolean hasRevisedOldWords;
        {
            boolean revised = false;
            if (oldLayout != null) {
                for (int i = 0; i < oldN; i++) {
                    if (oldToNew[i] < 0 && oldParts.get(i).replacementSpanClass == null) {
                        revised = true;
                        break;
                    }
                }
            }
            hasRevisedOldWords = revised;
        }
        final long newTailDelay = hasRevisedOldWords ? (long) (exitDuration * 0.7f) : 0L;

        // Chain the new wave after the last still-pending character/word of the kept prefix
        // so consecutive chunks flow as one continuous wave instead of starting out of order.
        long lastKeptWaveStart = now;
        for (int j = 0; j < newN; j++) {
            final int oi = newToOld[j];
            if (oi < 0) continue;
            final Part op = oldParts.get(oi);
            if (!op.isAnimating(now)) continue;
            final long opLastStart = op.charParts != null && op.charParts.length > 0
                    ? op.charParts[op.charParts.length - 1].startTime
                    : op.startTime;
            if (opLastStart > lastKeptWaveStart) {
                lastKeptWaveStart = opLastStart;
            }
        }
        long newWaveBaseTime = now + animateDelay + newTailDelay;
        if (lastKeptWaveStart > now) {
            final long chainedStart = lastKeptWaveStart + Math.max(1L, Math.round(effectiveCharStagger));
            newWaveBaseTime = Math.max(newWaveBaseTime, Math.min(chainedStart, now + maxBatchWave + 150L));
        }

        int addedCharCursor = 0;
        for (int j = 0; j < newN; j++) {
            final Part np = newParts.get(j);
            final int oi = newToOld[j];
            if (oi >= 0) {
                final Part op = oldParts.get(oi);
                final boolean sameLine = op.line == np.line;
                final boolean moved = Math.abs(np.targetX - op.targetX) > 0.5f || Math.abs(np.targetY - op.targetY) > 0.5f;
                if (!moved) {
                    if (op.isAnimating(now)) {
                        // Preserve ongoing animation (including character wave) seamlessly without snapping
                        np.fromX = op.fromX;
                        np.fromY = op.fromY;
                        np.fromAlpha = op.fromAlpha;
                        np.fromScale = op.fromScale;
                        np.startTime = op.startTime;
                        np.duration = op.duration;
                        np.endTime = op.endTime;
                        np.charParts = op.charParts;
                    }
                    // else already settled at target
                } else if (sameLine && np.replacementSpanClass == null) {
                    // Smooth horizontal glide on the same line
                    final float p = interpolate(op.rawProgress(now));
                    np.fromX = lerp(op.fromX, op.targetX, p);
                    np.fromY = lerp(op.fromY, op.targetY, p);
                    np.fromAlpha = lerp(op.fromAlpha, 1f, p);
                    np.fromScale = lerp(op.fromScale, 1f, p);
                    np.startTime = now + animateDelay;
                    np.duration = animateDuration;
                    np.endTime = np.startTime + np.duration;
                } else {
                    // Word wrapped to a different line (or moved ReplacementSpan like loading dots):
                    // crossfade cleanly in place instead of flying across the text
                    if (oldLayout != null) {
                        final float p = interpolate(op.rawProgress(now));
                        final float visAlpha = lerp(op.fromAlpha, 1f, p);
                        if (visAlpha > 0.01f) {
                            final float visX = lerp(op.fromX, op.targetX, p);
                            final float visY = lerp(op.fromY, op.targetY, p);
                            final float visScale = lerp(op.fromScale, 1f, p);
                            exitingParts.add(new ExitingPart(
                                    oldLayout, oldLayoutXOffset, op.line, op.rect, op.hasSpan,
                                    visX, visY, visY, visAlpha, visScale,
                                    now + animateDelay, exitDuration
                            ));
                        }
                    }
                    np.fromX = np.targetX;
                    np.fromY = np.targetY;
                    np.fromAlpha = 0f;
                    np.fromScale = 1f;
                    // together with the fade out: a whole paragraph may move this way, it shouldn't blink
                    np.startTime = now + animateDelay;
                    np.duration = animateDuration;
                    np.endTime = np.startTime + np.duration;
                }
            } else {
                if (np.replacementSpanClass == null && np.segEnd - np.segStart > 1 && !isRtlRange(newText, np.segStart, np.segEnd)) {
                    final CharPart[] chars = buildCharParts(
                            layout, newText, np.line, np.segStart, np.segEnd, layoutXOffset,
                            moveDelta, scaleAmplitude, newWaveBaseTime, addedCharCursor,
                            effectiveCharStagger, animateDuration
                    );
                    if (chars != null && chars.length > 0) {
                        np.charParts = chars;
                        np.startTime = chars[0].startTime;
                        np.endTime = chars[chars.length - 1].startTime + chars[chars.length - 1].duration;
                        np.duration = np.endTime - np.startTime;
                        np.fromAlpha = 0f;
                        addedCharCursor += chars.length;
                        continue;
                    }
                }
                np.fromX = np.targetX;
                np.fromY = np.targetY + moveDelta;
                np.fromAlpha = 0f;
                np.fromScale = 1f - scaleAmplitude;
                np.startTime = newWaveBaseTime + Math.round(addedCharCursor * effectiveCharStagger);
                np.duration = animateDuration;
                np.endTime = np.startTime + np.duration;
                addedCharCursor++;
            }
        }

        // Spawn exiting parts for removed/revised words (fade out cleanly in place, no drift onto other lines)
        if (oldLayout != null) {
            for (int i = 0; i < oldN; i++) {
                if (oldToNew[i] >= 0) continue;
                final Part op = oldParts.get(i);
                final float p = interpolate(op.rawProgress(now));
                final float visAlpha = lerp(op.fromAlpha, 1f, p);
                if (visAlpha <= 0.01f) continue;
                final float visX = lerp(op.fromX, op.targetX, p);
                final float visY = lerp(op.fromY, op.targetY, p);
                final float visScale = lerp(op.fromScale, 1f, p);
                exitingParts.add(new ExitingPart(
                        oldLayout, oldLayoutXOffset, op.line, op.rect, op.hasSpan,
                        visX, visY, visY, visAlpha, visScale,
                        now + animateDelay, exitDuration
                ));
            }
        }

        currentLayout = layout;
        currentLayoutXOffset = layoutXOffset;
        currentText = newText;
        currentParts.clear();
        currentParts.addAll(newParts);
        invalidateSelf();
    }

    private static boolean hasDifferentReplacementSpans(CharSequence a, CharSequence b) {
        final boolean aSpanned = a instanceof Spanned;
        final boolean bSpanned = b instanceof Spanned;
        if (!aSpanned && !bSpanned) return false;
        final ReplacementSpan[] spansA = aSpanned ? ((Spanned) a).getSpans(0, a.length(), ReplacementSpan.class) : null;
        final ReplacementSpan[] spansB = bSpanned ? ((Spanned) b).getSpans(0, b.length(), ReplacementSpan.class) : null;
        final int countA = spansA != null ? spansA.length : 0;
        final int countB = spansB != null ? spansB.length : 0;
        if (countA != countB) return true;
        for (int i = 0; i < countA; i++) {
            if (spansA[i].getClass() != spansB[i].getClass()) return true;
            if (((Spanned) a).getSpanStart(spansA[i]) != ((Spanned) b).getSpanStart(spansB[i])) return true;
            if (((Spanned) a).getSpanEnd(spansA[i]) != ((Spanned) b).getSpanEnd(spansB[i])) return true;
        }
        return false;
    }

    private void diffParts(List<Part> oldParts, List<Part> newParts, int[] oldToNew, int[] newToOld) {
        final int oldN = oldParts.size();
        final int newN = newParts.size();

        int prefix = 0;
        final int minN = Math.min(oldN, newN);
        while (prefix < minN && oldParts.get(prefix).matches(newParts.get(prefix))) {
            oldToNew[prefix] = prefix;
            newToOld[prefix] = prefix;
            prefix++;
        }
        int suffix = 0;
        while (suffix < minN - prefix && oldParts.get(oldN - 1 - suffix).matches(newParts.get(newN - 1 - suffix))) {
            oldToNew[oldN - 1 - suffix] = newN - 1 - suffix;
            newToOld[newN - 1 - suffix] = oldN - 1 - suffix;
            suffix++;
        }

        // A revised word (a comma added, a word corrected) must not take the unchanged text after it away with it:
        // the words between the common prefix and suffix are matched by their longest common subsequence
        final int n = oldN - prefix - suffix, m = newN - prefix - suffix;
        if (n <= 0 || m <= 0 || (long) n * m > MAX_LCS_CELLS) {
            return;
        }
        final int[][] lcs = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            final Part op = oldParts.get(prefix + i);
            for (int j = m - 1; j >= 0; j--) {
                lcs[i][j] = op.matches(newParts.get(prefix + j)) ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        for (int i = 0, j = 0; i < n && j < m; ) {
            if (oldParts.get(prefix + i).matches(newParts.get(prefix + j))) {
                oldToNew[prefix + i] = prefix + j;
                newToOld[prefix + j] = prefix + i;
                i++;
                j++;
            } else if (lcs[i + 1][j] >= lcs[i][j + 1]) {
                i++;
            } else {
                j++;
            }
        }
    }

    private ArrayList<Part> tokenize(StaticLayout layout, float layoutXOffset) {
        final ArrayList<Part> parts = new ArrayList<>();
        final CharSequence text = layout.getText();
        final int len = text.length();
        if (len == 0) {
            return parts;
        }

        final Spanned spanned = text instanceof Spanned ? (Spanned) text : null;
        final List<int[]> spanRanges;
        final List<Class<?>> spanClasses;
        if (spanned != null) {
            final ReplacementSpan[] replacementSpans = spanned.getSpans(0, len, ReplacementSpan.class);
            if (replacementSpans != null && replacementSpans.length > 0) {
                Arrays.sort(replacementSpans, (a, b) -> Integer.compare(spanned.getSpanStart(a), spanned.getSpanStart(b)));
                spanRanges = new ArrayList<>(replacementSpans.length);
                spanClasses = new ArrayList<>(replacementSpans.length);
                for (ReplacementSpan span : replacementSpans) {
                    int s = spanned.getSpanStart(span);
                    int e = spanned.getSpanEnd(span);
                    if (s >= 0 && e > s) {
                        spanRanges.add(new int[]{s, e});
                        spanClasses.add(span.getClass());
                    }
                }
            } else {
                spanRanges = Collections.emptyList();
                spanClasses = Collections.emptyList();
            }
        } else {
            spanRanges = Collections.emptyList();
            spanClasses = Collections.emptyList();
        }

        int spanIdx = 0;
        int i = 0;
        while (i < len) {
            while (spanIdx < spanRanges.size() && spanRanges.get(spanIdx)[1] <= i) {
                spanIdx++;
            }
            if (spanIdx < spanRanges.size() && spanRanges.get(spanIdx)[0] == i) {
                final int s = spanRanges.get(spanIdx)[0];
                final int e = spanRanges.get(spanIdx)[1];
                final Class<?> spanClass = spanClasses.get(spanIdx);
                addTokenParts(parts, layout, text, s, e, spanClass, true, layoutXOffset);
                i = e;
                spanIdx++;
                continue;
            }
            if (Character.isWhitespace(text.charAt(i))) {
                i++;
                continue;
            }
            final int start = i;
            final int firstCp = Character.codePointAt(text, i);
            if (Character.isIdeographic(firstCp) || isSeparablePunctuation(firstCp)) {
                i += Character.charCount(firstCp);
            } else {
                final int nextSpanStart = spanIdx < spanRanges.size() ? spanRanges.get(spanIdx)[0] : len;
                while (i < nextSpanStart && !Character.isWhitespace(text.charAt(i))) {
                    final int cp = Character.codePointAt(text, i);
                    if (i > start && (Character.isIdeographic(cp) || isSeparablePunctuation(cp))) {
                        break;
                    }
                    i += Character.charCount(cp);
                }
            }
            if (i > start) {
                final boolean hasSpan = spanned != null && spanned.getSpans(start, i, Object.class).length > 0;
                addTokenParts(parts, layout, text, start, i, null, hasSpan, layoutXOffset);
            }
        }
        return parts;
    }

    private void addTokenParts(ArrayList<Part> out, StaticLayout layout, CharSequence text,
                               int start, int end, Class<?> replacementSpanClass,
                               boolean hasSpan, float layoutXOffset) {
        final int startLine = layout.getLineForOffset(start);
        final int endLine = layout.getLineForOffset(Math.max(start, end - 1));
        for (int line = startLine; line <= endLine; line++) {
            final int segStart = Math.max(start, layout.getLineStart(line));
            final int segEnd = Math.min(end, layout.getLineEnd(line));
            if (segEnd <= segStart) continue;

            tmpPath.reset();
            layout.getSelectionPath(segStart, segEnd, tmpPath);
            tmpPath.computeBounds(tmpRect, true);
            if (tmpRect.width() <= 0 || tmpRect.height() <= 0) {
                final float h1 = layout.getPrimaryHorizontal(segStart);
                final float h2 = segEnd >= layout.getLineEnd(line)
                        ? layout.getLineRight(line)
                        : layout.getPrimaryHorizontal(segEnd);
                tmpRect.set(
                        Math.min(h1, h2),
                        layout.getLineTop(line),
                        Math.max(h1, h2),
                        layout.getLineBottom(line)
                );
            }
            if (tmpRect.width() <= 0 || tmpRect.height() <= 0) {
                continue;
            }
            final RectF rect = new RectF(
                    (float) Math.floor(tmpRect.left),
                    layout.getLineTop(line),
                    (float) Math.ceil(tmpRect.right),
                    layout.getLineBottom(line)
            );
            final String key = text.subSequence(segStart, segEnd).toString();
            out.add(new Part(key, replacementSpanClass, line, segStart, segEnd, rect, hasSpan, layoutXOffset));
        }
    }

    private static boolean isSeparablePunctuation(int cp) {
        switch (cp) {
            case '.':
            case ',':
            case '!':
            case '?':
            case ':':
            case ';':
            case '\u2026': // …
            case '\u060C': // ،
            case '\u061B': // ؛
            case '\u061F': // ؟
            case '\u3002': // 。
            case '\uFF0C': // ，
            case '\u00AB': // «
            case '\u00BB': // »
                return true;
            default:
                return false;
        }
    }

    private static boolean isRtlRange(CharSequence text, int start, int end) {
        for (int i = start; i < end; ) {
            final int cp = Character.codePointAt(text, i);
            final byte dir = Character.getDirectionality(cp);
            if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) {
                return true;
            }
            i += Character.charCount(cp);
        }
        return false;
    }

    private static int countGraphemes(CharSequence text, int start, int end) {
        int count = 0;
        int i = start;
        while (i < end) {
            i += Character.charCount(Character.codePointAt(text, i));
            while (i < end && Character.getType(text.charAt(i)) == Character.NON_SPACING_MARK) {
                i++;
            }
            count++;
        }
        return count;
    }

    private CharPart[] buildCharParts(StaticLayout layout, CharSequence text, int line,
                                      int segStart, int segEnd, float layoutXOffset,
                                      float moveDelta, float scaleAmplitude,
                                      long baseTime, int startCursor, float staggerMs, long duration) {
        final ArrayList<CharPart> list = new ArrayList<>(segEnd - segStart);
        final float lineTop = layout.getLineTop(line);
        final float lineBottom = layout.getLineBottom(line);
        int cursor = startCursor;
        int i = segStart;
        while (i < segEnd) {
            int next = i + Character.charCount(Character.codePointAt(text, i));
            while (next < segEnd && Character.getType(text.charAt(next)) == Character.NON_SPACING_MARK) {
                next++;
            }
            tmpPath.reset();
            layout.getSelectionPath(i, next, tmpPath);
            tmpPath.computeBounds(tmpRect, true);
            if (tmpRect.width() <= 0 || tmpRect.height() <= 0) {
                final float h1 = layout.getPrimaryHorizontal(i);
                final float h2 = next >= layout.getLineEnd(line)
                        ? layout.getLineRight(line)
                        : layout.getPrimaryHorizontal(next);
                tmpRect.set(Math.min(h1, h2), lineTop, Math.max(h1, h2), lineBottom);
            }
            if (tmpRect.width() > 0 && tmpRect.height() > 0) {
                final float left = i == segStart ? (float) Math.floor(tmpRect.left) : tmpRect.left;
                final float right = next == segEnd ? (float) Math.ceil(tmpRect.right) : tmpRect.right;
                final RectF rect = new RectF(left, lineTop, right, lineBottom);
                final long startTime = baseTime + Math.round(cursor * staggerMs);
                list.add(new CharPart(rect, layoutXOffset, moveDelta, scaleAmplitude, startTime, duration));
                cursor++;
            }
            i = next;
        }
        return list.isEmpty() ? null : list.toArray(new CharPart[0]);
    }

    private float interpolate(float progress) {
        if (progress <= 0f) return 0f;
        if (progress >= 1f) return 1f;
        return animateInterpolator == null ? progress : animateInterpolator.getInterpolation(progress);
    }

    private static float snapScale(float scale) {
        return Math.abs(1f - scale) < 0.001f ? 1f : scale;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        if (currentLayout == null) {
            return;
        }
        final long now = SystemClock.uptimeMillis();

        // Check if anything is currently animating
        boolean anyCurrentAnimating = false;
        int firstAnimatingLine = currentLayout.getLineCount();
        for (int i = 0; i < currentParts.size(); i++) {
            final Part part = currentParts.get(i);
            if (part.isAnimating(now)) {
                anyCurrentAnimating = true;
                if (part.line < firstAnimatingLine) {
                    firstAnimatingLine = part.line;
                }
            }
        }

        if (!anyCurrentAnimating && exitingParts.isEmpty()) {
            drawFullLayout(canvas, currentLayout, currentLayoutXOffset, alpha);
            return;
        }

        // Draw exiting parts and prune finished ones
        for (int i = exitingParts.size() - 1; i >= 0; i--) {
            final ExitingPart ep = exitingParts.get(i);
            if (now >= ep.startTime + ep.duration) {
                exitingParts.remove(i);
                continue;
            }
            final float raw = ep.duration > 0 ? Math.max(0f, Math.min(1f, (now - ep.startTime) / (float) ep.duration)) : 1f;
            final float p = interpolate(raw);
            final float a = ep.fromAlpha * (1f - p);
            if (a <= 0.005f) continue;
            final float y = lerp(ep.fromY, ep.toY, p);
            final float sc = snapScale(lerp(ep.fromScale, 1f - scaleAmplitude, p));
            drawPartRegion(canvas, ep.layout, ep.layoutXOffset, ep.rect, ep.line, ep.fromX, y, sc, a, ep.hasSpan);
        }

        // Fast-path: draw all completely settled leading lines in a single clipped layout.draw()
        if (firstAnimatingLine > 0) {
            final int lastSettledLine = Math.min(firstAnimatingLine, currentLayout.getLineCount()) - 1;
            canvas.save();
            canvas.translate(currentLayoutXOffset, 0);
            final float clipBottom = lastSettledLine == currentLayout.getLineCount() - 1
                    ? currentLayout.getHeight() + dp(4)
                    : currentLayout.getLineBottom(lastSettledLine);
            canvas.clipRect(-dp(4), -dp(4), currentLayout.getWidth() + dp(4), clipBottom);
            drawLayoutWithAlpha(canvas, currentLayout, alpha);
            canvas.restore();
        }

        // Draw parts on lines >= firstAnimatingLine individually
        for (int i = 0; i < currentParts.size(); i++) {
            final Part part = currentParts.get(i);
            if (part.line < firstAnimatingLine) {
                continue;
            }
            if (!part.isAnimating(now)) {
                drawPartRegion(canvas, currentLayout, currentLayoutXOffset, part.rect, part.line,
                        part.targetX, part.targetY, 1f, 1f, part.hasSpan);
            } else if (part.charParts != null) {
                for (int c = 0; c < part.charParts.length; c++) {
                    final CharPart cp = part.charParts[c];
                    final float raw = cp.rawProgress(now);
                    if (raw <= 0f) {
                        continue;
                    }
                    if (raw >= 1f) {
                        drawPartRegion(canvas, currentLayout, currentLayoutXOffset, cp.rect, part.line,
                                cp.targetX, cp.targetY, 1f, 1f, part.hasSpan);
                    } else {
                        final float p = interpolate(raw);
                        if (p <= 0.005f) continue;
                        final float y = lerp(cp.fromY, cp.targetY, p);
                        final float sc = snapScale(lerp(cp.fromScale, 1f, p));
                        drawPartRegion(canvas, currentLayout, currentLayoutXOffset, cp.rect, part.line,
                                cp.targetX, y, sc, p, part.hasSpan);
                    }
                }
            } else {
                final float raw = part.rawProgress(now);
                if (raw <= 0f && part.fromAlpha <= 0.005f) {
                    continue;
                }
                final float p = interpolate(raw);
                final float a = lerp(part.fromAlpha, 1f, p);
                if (a <= 0.005f) continue;
                final float x = lerp(part.fromX, part.targetX, p);
                final float y = lerp(part.fromY, part.targetY, p);
                final float sc = snapScale(lerp(part.fromScale, 1f, p));
                drawPartRegion(canvas, currentLayout, currentLayoutXOffset, part.rect, part.line,
                        x, y, sc, a, part.hasSpan);
            }
        }

        if (anyCurrentAnimating || !exitingParts.isEmpty()) {
            invalidateSelf();
        }
    }

    private void drawFullLayout(Canvas canvas, StaticLayout layout, float layoutXOffset, int drawAlpha) {
        if (drawAlpha <= 0) return;
        canvas.save();
        canvas.translate(layoutXOffset, 0);
        drawLayoutWithAlpha(canvas, layout, drawAlpha);
        canvas.restore();
    }

    private void drawLayoutWithAlpha(Canvas canvas, StaticLayout layout, int drawAlpha) {
        if (drawAlpha >= 255) {
            layout.draw(canvas);
        } else {
            final TextPaint paint = layout.getPaint();
            final int oldAlpha = paint.getAlpha();
            paint.setAlpha((oldAlpha * drawAlpha) / 255);
            layout.draw(canvas);
            paint.setAlpha(oldAlpha);
        }
    }

    private void drawPartRegion(Canvas canvas, StaticLayout layout, float layoutXOffset,
                                RectF rect, int line,
                                float drawX, float drawY, float scale, float partAlpha, boolean hasSpan) {
        final int drawAlpha = Math.max(0, Math.min(255, Math.round(this.alpha * partAlpha)));
        if (drawAlpha <= 0) return;

        final float dx = drawX - (layoutXOffset + rect.left);
        final float dy = drawY - rect.top;
        final float clipTop = line == 0 ? rect.top - dp(4) : rect.top;
        final float clipBottom = line == layout.getLineCount() - 1 ? rect.bottom + dp(4) : rect.bottom;

        canvas.save();
        canvas.translate(dx, dy);
        if (scale != 1f) {
            canvas.scale(scale, scale, layoutXOffset + rect.centerX(), rect.centerY());
        }
        canvas.translate(layoutXOffset, 0);
        canvas.clipRect(rect.left, clipTop, rect.right, clipBottom);
        if (drawAlpha < 255) {
            if (hasSpan) {
                final int save = canvas.saveLayerAlpha(rect.left, clipTop, rect.right, clipBottom, drawAlpha, Canvas.ALL_SAVE_FLAG);
                layout.draw(canvas);
                canvas.restoreToCount(save);
            } else {
                final TextPaint paint = layout.getPaint();
                final int oldAlpha = paint.getAlpha();
                paint.setAlpha((oldAlpha * drawAlpha) / 255);
                layout.draw(canvas);
                paint.setAlpha(oldAlpha);
            }
        } else {
            layout.draw(canvas);
        }
        canvas.restore();
    }

    private static StaticLayout makeLayout(CharSequence text, TextPaint paint, int width) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
                    .setBreakStrategy(StaticLayout.BREAK_STRATEGY_SIMPLE)
                    .setHyphenationFrequency(StaticLayout.HYPHENATION_FREQUENCY_NONE)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setIncludePad(false)
                    .build();
        } else {
            return new StaticLayout(text, paint, width, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = Math.max(0, Math.min(255, alpha));
    }

    @Override
    public int getAlpha() {
        return alpha;
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        ownPaint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
