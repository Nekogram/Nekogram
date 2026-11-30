// [DICTATION] Enhance "rebuild": one continuous diagonal sweep (the same band as the glow, top leads) over the field —
// ahead of it the OLD text is intact; at the front it crumbles into fine iridescent stardust; the dust flies on and
// converges onto the NEW glyphs, which emerge ~60 ms behind the front (tinted in the palette, settling to the text
// colour). The composer's height animates between the old and new line count on the same clock and curve.
// Everything is drawn inside the EditText's own onDraw (same transform as the text: scroll + the height animation's
// offsetY), so old text, dust and new text can never drift apart or jump.
package org.telegram.ui.Dictation;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.os.SystemClock;
import android.text.Layout;
import android.widget.EditText;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.Stardust;

public class DictationRebuild {

    /** The front crosses the glow band's full path (−0.35 … 1.35 of the field width) in this time. */
    /** Default / bounds of the master duration (computed per apply from the line count, see {@link #durationFor}). */
    public static final long SWEEP_MS = 900, MIN_MS = 800, MAX_MS = 1200;
    private long sweepMs = SWEEP_MS;

    /** The master duration for an apply: 700 ms + 70 ms per line of the longer text, clamped to 0.8 … 1.2 s. */
    public static long durationFor(int oldLines, int newLines) {
        return Math.max(MIN_MS, Math.min(MAX_MS, 700 + 70L * Math.max(oldLines, newLines)));
    }

    public long getDuration() {
        return sweepMs;
    }

    /** Uptime at which EVERYTHING of this rebuild (sweep, reveal, dust, height) has ended, 0 when not started. */
    /** [AI-ALWAYS] Crossfade mode: revealed glyphs stay accent-blue this long, then fade to the text colour by SETTLE_END. */
    private static final float BLUE_HOLD = .12f, SETTLE_END = .28f, TAIL = .18f;

    /** Uptime at which the rebuild is fully over (incl. the blue settle tail in crossfade mode), 0 when not started. */
    public long doneUptime() {
        return start == 0 ? 0 : start + sweepMs + (crossfade ? (long) (TAIL * 1000) : 0);
    }

    public long endUptime() {
        return start == 0 ? 0 : start + sweepMs;
    }
    /** The sweep curve — also the composer height animation's curve (see DictationController#rebuildTo). */
    public static final CubicBezierInterpolator CURVE = new CubicBezierInterpolator(.42, 0, .22, 1);
    private static final float REVEAL_LAG = .06f;   // s: new glyphs emerge this long after the front passed (a thin dust-only seam)
    private static final float SLOPE = .9f;         // d = x + SLOPE·y (top leads, like the glow band)
    private static final int MAX_OLD = 1200, MAX_NEW = 1100;

    private final EditText et;
    private final Stardust dust = new Stardust(2600);
    private boolean active;
    private long start;
    private float f0, f1;                    // front (d) at sweep 0 and 1, layout coords
    private Bitmap oldBmp;
    private float[] oldS = new float[0], newS = new float[0]; // x, y, d triples sorted by d
    private int oldN, newN, oldP, newP;
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint maskPaint = new Paint(), tintPaint = new Paint();
    private final LinearGradient maskUp, maskDown, tintGrad;
    private final Matrix m = new Matrix();
    private int tint;
    private int oldScroll, visH;
    private float oldOriginWin, oldShift;
    private final int[] loc = new int[2];

    private float offsetY() {
        return et instanceof org.telegram.ui.Components.EditTextEffects ? ((org.telegram.ui.Components.EditTextEffects) et).getOffsetY() : 0f;
    }
    private float soft;

    // [AI-ALWAYS] crossfade mode (AI rewrite only; dictation keeps the dust-only seam): the new text is revealed right
    // at the front, overlapping the dissolving old text over a short band, so the field is never blank
    private boolean crossfade, anchorOnFirstFrame;
    private float crossHalf;
    private float revealLag = REVEAL_LAG;
    private int[] pxBuf; // reused pixel buffer for sampling (no 1 MB+ allocation per apply)

    /** Crossfade + clock anchored on the first drawn frame (a cold first frame can't eat the start of the sweep). */
    public void setCrossfade(boolean on) {
        crossfade = on;
        anchorOnFirstFrame = on;
        revealLag = on ? 0f : REVEAL_LAG;
        crossHalf = AndroidUtilities.dp(5); // [AI-ALWAYS] 10dp band (was 28): about one glyph, old words never read under the new text
    }

    /** Half width of the old/new overlap band (crossfade mode). */
    public float getCrossHalf() {
        return crossHalf;
    }

    /** The AI rewrite's master duration: 600 … 900 ms by line count. */
    public static long crossDurationFor(int oldLines, int newLines) {
        return Math.max(600, Math.min(900, 540 + 60L * Math.max(oldLines, newLines)));
    }

    /** Warm the cold paths (sampler buffer, dust draw) ahead of the first apply, so run 1 behaves like run N. */
    public void prewarm(int w, int h) {
        if (w <= 0 || h <= 0) return;
        final int need = (w + AndroidUtilities.dp(4)) * h;
        if (pxBuf == null || pxBuf.length < need) {
            try {
                pxBuf = new int[need];
            } catch (Throwable ignore) {
            }
        }
        try {
            final Bitmap b = Bitmap.createBitmap(AndroidUtilities.dp(24), AndroidUtilities.dp(12), Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(b);
            c.drawColor(0xFF000000);
            final int saveOldScroll = oldScroll, saveVisH = visH;
            oldScroll = 0;
            visH = b.getHeight();
            final int n = sample(b, 64, true);
            for (int i = 0; i < n; i++) dust.spawn(oldS[i * 3], oldS[i * 3 + 1], 1, -1, .05f, 0f);
            dust.draw(c, 1f);
            dust.clear();
            oldN = 0;
            oldScroll = saveOldScroll;
            visH = saveVisH;
            b.recycle();
        } catch (Throwable ignore) {
        }
    }

    public DictationRebuild(EditText et) {
        this.et = et;
        // unit gradients along +x (0 → 1); a matrix lays them along the band normal (1, SLOPE)
        maskUp = new LinearGradient(0, 0, 1, 0, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP);
        maskDown = new LinearGradient(0, 0, 1, 0, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP);
        tintGrad = new LinearGradient(0, 0, 1, 0, 0x00FFFFFF, 0xFFFFFFFF, Shader.TileMode.CLAMP);
        maskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        tintPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        soft = AndroidUtilities.dp(22);
    }

    public boolean isActive() {
        return active;
    }

    /** 0..1 eased sweep progress (also drives the glow band), or −1 when idle. */
    public float sweep() {
        if (!active) return -1f;
        if (start == 0) return 0f;
        return CURVE.getInterpolation(Math.min(1f, (SystemClock.uptimeMillis() - start) / (float) sweepMs));
    }

    private float frontAt(float seconds) {
        final float e = CURVE.getInterpolation(Math.max(0f, Math.min(1f, seconds * 1000f / (sweepMs - revealLag * 1000f))));
        return f0 + (f1 - f0) * e;
    }

    /**
     * Snapshot the CURRENT text (call right before the Editable is replaced). {@code band0/band1}: the front's d at
     * sweep 0 / 1 in layout coordinates (the glow band mapped into the field).
     */
    public boolean begin(float band0, float band1, boolean dark, int tintColor) {
        cancel();
        final Layout l = et.getLayout();
        if (l == null || l.getWidth() <= 0 || l.getHeight() <= 0) return false;
        try {
            oldBmp = Bitmap.createBitmap(l.getWidth() + AndroidUtilities.dp(4), l.getHeight(), Bitmap.Config.ARGB_8888);
        } catch (Throwable e) {
            return false;
        }
        drawLayout(l, new Canvas(oldBmp));
        // only the rows that were visible (the field may be scrolled) take part
        oldScroll = et.getScrollY();
        visH = Math.max(1, et.getHeight() - et.getTotalPaddingTop() - et.getTotalPaddingBottom());
        oldN = sample(oldBmp, MAX_OLD, true);
        et.getLocationInWindow(loc);
        oldOriginWin = loc[1] + et.getTotalPaddingTop() - oldScroll + offsetY();
        f0 = band0;
        f1 = band1;
        if (tint != tintColor || tintPaint.getColorFilter() == null) {
            tint = tintColor;
            tintPaint.setColorFilter(new android.graphics.PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN));
        }
        dust.clear();
        dust.setDark(dark);
        dust.tones = DictationGlow.themeTones(dark); // [DICT-NIGHT-HUE] the Enhance stardust in the theme's hues (both themes)
        dust.lift = AndroidUtilities.dp(10);
        return true;
    }

    /** The Editable now holds the new text: sample its glyphs for the converging dust, then start the clock. */
    public void afterReplace(long durationMs) {
        sweepMs = durationMs;
        final Layout l = et.getLayout();
        newN = 0;
        if (l != null && l.getWidth() > 0 && l.getHeight() > 0) {
            Bitmap b = null;
            try {
                b = Bitmap.createBitmap(l.getWidth() + AndroidUtilities.dp(4), l.getHeight(), Bitmap.Config.ARGB_8888);
                drawLayout(l, new Canvas(b));
                newN = sample(b, MAX_NEW, false);
            } catch (Throwable ignore) {
            } finally {
                if (b != null) b.recycle();
            }
        }
        oldP = newP = 0;
        // the master clock starts NOW (the apply frame); the composer's height animation is keyed to the same start and
        // end (ChatActivityEnterView reads endUptime()), so nothing depends on which traversal comes first
        start = SystemClock.uptimeMillis();
        startFired = false;
        active = true;
        et.invalidate();
    }

    /** ms after the start at which the front reaches d (layout coords); clamps to [0, sweepMs]. */
    public long timeToFront(float d) {
        if (f1 <= f0) return 0;
        float lo = 0, hi = sweepMs / 1000f;
        for (int i = 0; i < 24; i++) {
            final float mid = (lo + hi) / 2f;
            if (frontAt(mid) < d) lo = mid; else hi = mid;
        }
        return (long) (hi * 1000f);
    }

    /** The front enters the visible text … has crossed all of it (ms after the start). */
    public long textStartMs() {
        return timeToFront(SLOPE * oldScroll);
    }

    public long textEndMs() {
        final Layout l = et.getLayout();
        final float w = l != null ? l.getWidth() : 0;
        return timeToFront(w + SLOPE * (oldScroll + visH)) + (long) (revealLag * 1000);
    }

    public void cancel() {
        active = false;
        start = 0;
        if (oldBmp != null) {
            oldBmp.recycle();
            oldBmp = null;
        }
        dust.clear();
    }

    private void drawLayout(Layout l, Canvas c) {
        et.getPaint().setColor(et.getCurrentTextColor());
        l.draw(c);
    }

    /** Opaque glyph pixels on a fine grid → a capped, evenly thinned set of (x, y, d), sorted by d. */
    private int sample(Bitmap b, int max, boolean old) {
        final int w = b.getWidth(), h = b.getHeight();
        if (pxBuf == null || pxBuf.length < w * h) pxBuf = new int[w * h];
        final int[] px = pxBuf;
        b.getPixels(px, 0, w, 0, 0, w, h);
        final int step = Math.max(1, Math.round(AndroidUtilities.density * .8f));
        int cand = 0;
        for (int y = 0; y < h; y += step) for (int x = 0; x < w; x += step) if ((px[y * w + x] >>> 24) > 90) cand++;
        final float keep = cand > max ? max / (float) cand : 1f;
        float[] s = old ? oldS : newS;
        if (s.length < Math.min(cand, max + 32) * 3) s = new float[(Math.min(cand, max + 32)) * 3];
        int n = 0;
        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                if ((px[y * w + x] >>> 24) <= 90) continue;
                if (old && (y < oldScroll - step || y > oldScroll + visH + step)) continue;
                if (dust.rand() > keep || (n + 1) * 3 > s.length) continue;
                final float fx = x + (dust.rand() - .5f) * step, fy = y + (dust.rand() - .5f) * step;
                s[n * 3] = fx;
                s[n * 3 + 1] = fy;
                s[n * 3 + 2] = fx + SLOPE * fy;
                n++;
            }
        }
        sortByD(s, n);
        if (old) oldS = s; else newS = s;
        return n;
    }

    private static void sortByD(float[] s, int n) {
        // insertion sort on nearly-row-ordered data would be O(n²) for multi-line text → simple index sort
        final Integer[] idx = new Integer[n];
        for (int i = 0; i < n; i++) idx[i] = i;
        java.util.Arrays.sort(idx, (a, b) -> Float.compare(s[a * 3 + 2], s[b * 3 + 2]));
        final float[] c = java.util.Arrays.copyOf(s, n * 3);
        for (int i = 0; i < n; i++) {
            final int j = idx[i];
            s[i * 3] = c[j * 3];
            s[i * 3 + 1] = c[j * 3 + 1];
            s[i * 3 + 2] = c[j * 3 + 2];
        }
    }

    private Runnable onStart;

    /** Runs once, on the frame the rebuild's clock starts. */
    public void setOnStart(Runnable r) {
        onStart = r;
    }

    private boolean startFired;

    private float elapsed() {
        if (!startFired) {
            startFired = true;
            if (anchorOnFirstFrame) start = SystemClock.uptimeMillis();
            final Runnable r = onStart;
            onStart = null;
            if (r != null) r.run();
        }
        return (SystemClock.uptimeMillis() - start) / 1000f;
    }

    /** Lays a unit gradient along the band normal so that it goes 0 → 1 between d = a and d = b. */
    private void place(LinearGradient g, float a, float b) {
        final float len = (float) Math.sqrt(1 + SLOPE * SLOPE);
        final float ux = 1f / len, uy = SLOPE / len;
        // a point with d = a on the normal line through the origin: t·(ux, uy) with t = a / len
        final float ta = a / len, tb = b / len;
        m.reset();
        m.setScale(Math.max(.01f, tb - ta), 1);
        m.postRotate((float) Math.toDegrees(Math.atan2(uy, ux)));
        m.postTranslate(ta * ux, ta * uy);
        g.setLocalMatrix(m);
    }

    /** Before the EditText draws its (new) text: in layout-origin coords. Returns a save count for {@link #endNew}. */
    public int beginNew(Canvas c, float originX, float originY, int w, int h) {
        return c.saveLayer(originX - AndroidUtilities.dp(8), originY - AndroidUtilities.dp(40), originX + w + AndroidUtilities.dp(8), originY + h + AndroidUtilities.dp(40), null);
    }

    /** After the EditText drew the new text: tint near the reveal edge, hide everything ahead of it, then old text + dust. */
    public void endNew(Canvas c, int sc, float originX, float originY, int w, int h) {
        final float t = elapsed();
        final float front = frontAt(t);
        final float reveal = frontAt(t - revealLag);
        final float l = -AndroidUtilities.dp(8), tp = -AndroidUtilities.dp(40), r = w + AndroidUtilities.dp(8), b = h + AndroidUtilities.dp(40);
        c.save();
        c.translate(originX, originY);
        // palette tint on the freshly assembled glyphs, settling to the text colour ~48 dp behind the edge
        if (crossfade) {
            // each glyph: accent blue for BLUE_HOLD after the front revealed it, then fades to the text colour by
            // SETTLE_END (time-based, mapped through the front's own curve into d-space)
            final float a = frontAt(t - SETTLE_END), b2 = frontAt(t - BLUE_HOLD);
            place(tintGrad, a, Math.max(a + 1f, b2));
            // short tail after the sweep: whatever blue is left fades out with it (no pop at the hard end)
            final float over = t - sweepMs / 1000f;
            tintPaint.setAlpha(over <= 0f ? 255 : (int) (255 * Math.max(0f, 1f - over / TAIL)));
        } else {
            place(tintGrad, reveal - AndroidUtilities.dp(48), reveal);
        }
        tintPaint.setShader(tintGrad);
        c.drawRect(l, tp, r, b, tintPaint);
        // new text only behind the reveal edge (soft); crossfade: centred on the front, mirrored by the old mask
        if (crossfade) place(maskDown, front - crossHalf, front + crossHalf);
        else place(maskDown, reveal - soft, reveal);
        maskPaint.setShader(maskDown);
        c.drawRect(l, tp, r, b, maskPaint);
        c.restore();
        c.restoreToCount(sc);

        // the OLD text (and its dust) stays exactly where it was on screen: the composer's height animation moves the
        // new text with offsetY (which also absorbs the scroll change) — undo that drift for the old frame
        // computed from window positions every frame, so it doesn't matter when the height animation sets its offset
        et.getLocationInWindow(loc);
        oldShift = oldOriginWin - (loc[1] + et.getTotalPaddingTop() - et.getScrollY() + offsetY());
        c.save();
        c.translate(originX, originY + oldShift);
        // old text only ahead of the front (soft), only its formerly visible rows
        if (oldBmp != null && front - (crossfade ? crossHalf : soft) < f1) {
            final int s2 = c.saveLayer(l, oldScroll - AndroidUtilities.dp(2), Math.max(r, oldBmp.getWidth()), oldScroll + visH + AndroidUtilities.dp(2), null);
            c.drawBitmap(oldBmp, 0, 0, bmpPaint);
            if (crossfade) place(maskUp, front - crossHalf, front + crossHalf);
            else place(maskUp, front, front + soft);
            maskPaint.setShader(maskUp);
            c.drawRect(l, tp, Math.max(r, oldBmp.getWidth()), Math.max(b, oldBmp.getHeight() + AndroidUtilities.dp(40)), maskPaint);
            c.restoreToCount(s2);
        }
        spawn(front);
        dust.draw(c, 1f);
        c.restore();

        // hard end: everything (incl. dust) is over at start + sweepMs — the height animation ends on the same frame
        if (t * 1000f >= sweepMs + (crossfade ? TAIL * 1000f : 0f)) {
            cancel();
        } else {
            et.invalidate();
        }
    }

    private void spawn(float front) {
        final float dp1 = AndroidUtilities.density;
        // every grain must be gone by the master end: lifetimes are clamped to the time left
        final float left = Math.max(.05f, (sweepMs - (SystemClock.uptimeMillis() - start)) / 1000f);
        // old glyphs crumble as the front passes them
        while (oldP < oldN && oldS[oldP * 3 + 2] <= front) {
            final int o = oldP * 3;
            oldP++;
            if (crossfade) {
                // [AI-ALWAYS] old glyphs burst apart right at the front: sparser, faster, short-lived grains, so they
                // never hold the shape of the old words under the new text
                if (dust.rand() < .45f) continue;
                dust.spawn(oldS[o], oldS[o + 1], (26f + 60f * dust.rand()) * dp1, -(10f + 44f * dust.rand()) * dp1, Math.min(left, .12f + .14f * dust.rand()), 0f);
                continue;
            }
            dust.spawn(oldS[o], oldS[o + 1], (10f + 34f * dust.rand()) * dp1, -(6f + 20f * dust.rand()) * dp1, Math.min(left, .26f + .3f * dust.rand()), 0f);
        }
        // the dust converges onto each new glyph so that it lands as the glyph emerges
        while (newP < newN && newS[newP * 3 + 2] <= front) {
            final int o = newP * 3;
            final float qx = newS[o], qy = newS[o + 1] - oldShift; // into the old frame (the dust is drawn there)
            newP++;
            final float sy = et.getScrollY();
            if (newS[o + 1] < sy - AndroidUtilities.dp(2) || newS[o + 1] > sy + visH + AndroidUtilities.dp(2)) continue; // off-screen row
            dust.spawnConverge(qx + (6f + 16f * dust.rand()) * dp1, qy + (dust.rand() - .5f) * 14f * dp1, qx, qy, Math.min(left, revealLag + .04f + .08f * dust.rand()), 0f);
        }
    }
}
