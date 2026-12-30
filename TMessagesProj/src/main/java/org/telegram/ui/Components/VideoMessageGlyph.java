package org.telegram.ui.Components;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.core.graphics.PathParser;

import org.telegram.messenger.AndroidUtilities;

/**
 * Recorder island glyphs from the Telegram Android icon library (72-unit, 24 dp box): the flash
 * (media_photo_flash_on2; off = the same bolt cut by a slash that draws in), the camera flip (stream_flip; turns half a
 * turn on a tap). Drawn white; the islands tint them like the stock icons.
 */
public class VideoMessageGlyph extends Drawable {

    public static final int FLASH = 0, FLIP = 1;

    private static final String BOLT = "M45.4737521,9.28176851 L40.2252899,30.8671911 C40.1658663,31.1115837 40.3509794,31.3471003 40.6024926,31.3471003 L51.90594,31.3471003 C53.3889558,31.3471003 54.2274528,33.0484141 53.3240959,34.2245443 L30.9003754,63.4192218 C29.7132715,64.9647779 27.2611789,63.7661365 27.7515644,61.8800078 L33.5374274,39.626325 C33.6013547,39.3804471 33.4157776,39.1404511 33.1617252,39.1404511 L20.9048376,39.1404511 C19.5943764,39.1404511 18.8602556,37.6301795 19.6698034,36.5996743 L42.3300068,7.75461142 C43.5175657,6.24292112 45.9279399,7.41382392 45.4737521,9.28176851 Z";
    private static final String FLIP_ARROWS = "M11.4374365,30.1557504 C11.5687474,30.2580007 11.6868787,30.376132 11.789129,30.5074429 L18.4340347,39.0409007 C18.7757434,39.4797266 18.6970143,40.1124748 18.2581885,40.4541835 C18.0813421,40.5918917 17.863609,40.6666667 17.6394702,40.6666667 L12.451313,40.6667476 C14.3847151,51.9977357 24.0659438,60.6 35.7,60.6 C43.5299106,60.6 50.7133835,56.6792151 55.1004913,50.2267733 C55.8457597,49.1306523 57.3385008,48.8462301 58.4346218,49.5914985 C59.5307428,50.3367669 59.815165,51.829508 59.0698966,52.925629 C53.8017196,60.673924 45.1428312,65.4 35.7,65.4 C21.3969157,65.4 9.57731528,54.6461588 7.59308245,40.6666721 L2.76052982,40.6666667 C2.20435273,40.6666667 1.75348212,40.2157961 1.75348212,39.659619 C1.75348212,39.4354802 1.82825705,39.2177471 1.9659653,39.0409007 L8.61087097,30.5074429 C9.2942883,29.6297912 10.5597848,29.4723331 11.4374365,30.1557504 Z M35.7,7.6 C49.6601094,7.6 61.2544102,17.84429 63.6473127,31.3333499 L68.4394702,31.3333333 C68.663609,31.3333333 68.8813421,31.4081083 69.0581885,31.5458165 C69.4970143,31.8875252 69.5757434,32.5202734 69.2340347,32.9590993 L62.589129,41.4925571 C62.4868787,41.623868 62.3687474,41.7419993 62.2374365,41.8442496 C61.3597848,42.5276669 60.0942883,42.3702088 59.410871,41.4925571 L52.7659653,32.9590993 C52.6282571,32.7822529 52.5534821,32.5645198 52.5534821,32.340381 C52.5534821,31.7842039 53.0043527,31.3333333 53.5605298,31.3333333 L58.7564773,31.3329408 C56.439605,20.4998271 46.9891863,12.4 35.7,12.4 C27.6678961,12.4 20.3220453,16.5276385 15.9789856,23.2570259 C15.2602279,24.3707106 13.7747398,24.6908621 12.6610551,23.9721044 C11.5473704,23.2533467 11.2272189,21.7678586 11.9459766,20.6541739 C17.1605215,12.5744571 26.0134333,7.6 35.7,7.6 Z";
    // the off slash of media_photo_flash_off2: from (17, 15.5) to (55.5, 54.9), 4.4 wide, a 3-unit gap cut round it
    private static final float SLASH_X0 = 17.0f, SLASH_Y0 = 15.5f, SLASH_X1 = 55.5f, SLASH_Y1 = 54.9f;

    private final int type;
    private final Path path;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint slash = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gap = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** The slash and its gap fade in over the first fifth of the draw-in, then stay solid. */
    private static final float GAP_SOLID_K = 0.2f;
    private final Path gapLine = new Path(), gapArea = new Path(), cut = new Path();
    private float cutK = -1f;

    private float offK, offFrom, offTo;
    private long offStart;
    private float turn, turnFrom, turnTo;
    private long turnStart;
    private long popStart;
    private int alpha = 255;

    public VideoMessageGlyph(int type) {
        this.type = type;
        path = PathParser.createPathFromPathData(type == FLASH ? BOLT : FLIP_ARROWS);
        paint.setColor(0xFFFFFFFF);
        slash.setColor(0xFFFFFFFF);
        slash.setStyle(Paint.Style.STROKE);
        slash.setStrokeCap(Paint.Cap.ROUND);
        slash.setStrokeWidth(4.4f);
        gap.setStyle(Paint.Style.STROKE);
        gap.setStrokeCap(Paint.Cap.ROUND);
        gap.setStrokeWidth(4.4f + 6f);
        gap.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    /** Flash: the slash draws in (off) or out (on), with a small pop. */
    public void setOff(boolean off, boolean animated) {
        final float target = off ? 1f : 0f;
        if (offTo == target && (animated || offK == target)) return;
        offFrom = animated ? offK : target;
        offTo = target;
        offStart = SystemClock.uptimeMillis();
        if (!animated) offK = target;
        else popStart = offStart;
        invalidateSelf();
    }

    /** Flip: half a turn. */
    public void spin() {
        turnFrom = turn;
        turnTo = turnTo + 180f;
        turnStart = SystemClock.uptimeMillis();
        invalidateSelf();
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        final long now = SystemClock.uptimeMillis();
        boolean running = false;
        if (offK != offTo) {
            final float t = Math.min(1f, (now - offStart) / 260f);
            offK = offFrom + (offTo - offFrom) * CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(t);
            if (t >= 1f) offK = offTo;
            running = true;
        }
        if (turn != turnTo) {
            final float t = Math.min(1f, (now - turnStart) / 420f);
            turn = turnFrom + (turnTo - turnFrom) * CubicBezierInterpolator.EASE_OUT_BACK.getInterpolation(t);
            if (t >= 1f) turn = turnTo;
            running = true;
        }
        float pop = 1f;
        if (popStart != 0) {
            final float t = (now - popStart) / 300f;
            if (t < 1f) {
                pop = 1f + 0.12f * (float) Math.sin(Math.PI * t);
                running = true;
            } else {
                popStart = 0;
            }
        }
        final float cx = getBounds().exactCenterX(), cy = getBounds().exactCenterY();
        final float s = AndroidUtilities.dpf2(22) / 72f;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(s * pop, s * pop);
        canvas.rotate(turn);
        canvas.translate(-36f, -36f);
        paint.setAlpha(alpha);
        if (type == FLASH && offK >= GAP_SOLID_K) {
            // the gap at full strength: the bolt with the gap cut out as one path, not erased in an offscreen layer;
            // rebuilt only while the slash draws
            final float ex = SLASH_X0 + (SLASH_X1 - SLASH_X0) * offK, ey = SLASH_Y0 + (SLASH_Y1 - SLASH_Y0) * offK;
            if (cutK != offK) {
                cutK = offK;
                gapLine.rewind();
                gapLine.moveTo(SLASH_X0, SLASH_Y0);
                gapLine.lineTo(ex, ey);
                gap.getFillPath(gapLine, gapArea);
                cut.set(path);
                cut.op(gapArea, Path.Op.DIFFERENCE);
            }
            canvas.drawPath(cut, paint);
            slash.setAlpha(alpha);
            canvas.drawLine(SLASH_X0, SLASH_Y0, ex, ey, slash);
        } else if (type == FLASH && offK > 0.001f) {
            final int sc = canvas.saveLayer(0, 0, 72, 72, null);
            canvas.drawPath(path, paint);
            final float ex = SLASH_X0 + (SLASH_X1 - SLASH_X0) * offK, ey = SLASH_Y0 + (SLASH_Y1 - SLASH_Y0) * offK;
            gap.setAlpha((int) (255 * offK / GAP_SOLID_K));
            canvas.drawLine(SLASH_X0, SLASH_Y0, ex, ey, gap);
            slash.setAlpha((int) (alpha * offK / GAP_SOLID_K));
            canvas.drawLine(SLASH_X0, SLASH_Y0, ex, ey, slash);
            canvas.restoreToCount(sc);
        } else {
            canvas.drawPath(path, paint);
        }
        canvas.restore();
        animating = running;
        unscheduleSelf(frameFallback);
        if (!running) return;
        if (frameDriven) scheduleSelf(frameFallback, now + FRAME_FALLBACK_MS);
        else invalidateSelf();
    }

    // Beside a picture that redraws the window on its own frames, the glyph moves with those frames: stepping on
    // every vsync as well, it redraws the window between them. A picture that stops leaves it its own slow step.
    private boolean frameDriven, animating;
    private static final long FRAME_FALLBACK_MS = 50;
    private final Runnable frameFallback = this::invalidateSelf;

    public void setFrameDriven(boolean driven) {
        frameDriven = driven;
    }

    public void onFrame() {
        if (animating) invalidateSelf();
    }

    @Override
    public int getIntrinsicWidth() {
        return AndroidUtilities.dp(24);
    }

    @Override
    public int getIntrinsicHeight() {
        return AndroidUtilities.dp(24);
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        slash.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
