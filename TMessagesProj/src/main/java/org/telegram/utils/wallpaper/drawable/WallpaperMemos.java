package org.telegram.utils.wallpaper.drawable;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import androidx.annotation.Nullable;

import org.telegram.messenger.Utilities;
import org.telegram.utils.wallpaper.WallpaperGiftPatternPosition;

import java.lang.ref.WeakReference;
import java.util.List;

/**
 * CPU work derived from the drawable's inputs. Every get() checks its inputs (bitmap instance,
 * generation id, colors) and recomputes only when they changed, so a renderer switch on the fly
 * costs nothing that was already computed.
 */
final class WallpaperMemos {

    private WallpaperMemos() {
    }

    /**
     * The bitmap a memo was computed from. Changed when it is another instance (or the recorded one was
     * collected), when its pixels changed (generation id), or before anything was recorded. Held weakly.
     */
    private static final class Source {
        private WeakReference<Bitmap> bitmap;
        private int generation;
        private boolean recorded;

        boolean changed(@Nullable Bitmap b) {
            return !recorded || (bitmap != null ? bitmap.get() : null) != b || generationOf(b) != generation;
        }

        void set(@Nullable Bitmap b) {
            bitmap = b != null ? new WeakReference<>(b) : null;
            generation = generationOf(b);
            recorded = true;
        }

        private static int generationOf(@Nullable Bitmap b) {
            return b != null && !b.isRecycled() ? b.getGenerationId() : 0;
        }
    }

    /** Gradient through the soft light of a color, as the AGSL and ComposeShader paths sample it. */
    static final class SoftLight {
        private final Source source = new Source();
        private int lastColor;
        private Bitmap result;

        Bitmap get(Bitmap gradient, int color) {
            if (result == null || source.changed(gradient) || color != lastColor) {
                if (result == null || result.getWidth() != gradient.getWidth() || result.getHeight() != gradient.getHeight()) {
                    result = Bitmap.createBitmap(gradient.getWidth(), gradient.getHeight(), Bitmap.Config.ARGB_8888);
                }
                Utilities.applySoftLight(gradient, result, color);
                source.set(gradient);
                lastColor = color;
            }
            return result;
        }
    }

    /** Soft light of one color: the same native function over a one pixel bitmap. */
    static final class SoftLightSolid {
        private Bitmap in, out;
        private int lastBase, lastColor, result;
        private boolean valid;

        int get(int base, int color) {
            if (!valid || base != lastBase || color != lastColor) {
                if (in == null) {
                    in = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
                    out = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
                }
                in.setPixel(0, 0, base);
                Utilities.applySoftLight(in, out, color);
                result = out.getPixel(0, 0) | 0xff000000;
                lastBase = base;
                lastColor = color;
                valid = true;
            }
            return result;
        }
    }

    /** Gradient multiplied by the pattern strength: the first pass of a dark wallpaper on old devices. */
    static final class Darkened {
        private final Source source = new Source();
        private int lastK = -1;
        private Bitmap result;

        Bitmap get(Bitmap gradient, float k) {
            final int ki = Math.round(k * 65535);
            if (result == null || source.changed(gradient) || ki != lastK) {
                final int w = gradient.getWidth(), h = gradient.getHeight();
                if (result == null || result.getWidth() != w || result.getHeight() != h) {
                    result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    result.setHasAlpha(false);
                }
                Utilities.applyMultiply(gradient, result, k);
                source.set(gradient);
                lastK = ki;
            }
            return result;
        }

        /** The same rounding as the native applyMultiply. */
        static int darken(int c, float k) {
            return Color.rgb(
                (int) Math.floor(Color.red(c) * k + 0.5f),
                (int) Math.floor(Color.green(c) * k + 0.5f),
                (int) Math.floor(Color.blue(c) * k + 0.5f));
        }
    }

    /**
     * The pattern as ALPHA_8 with the gift silhouettes drawn in. An ALPHA_8 pattern without gifts is
     * returned as is.
     */
    static final class PatternMask {
        private final Source pattern = new Source();
        private final Source gift = new Source();
        private List<WallpaperGiftPatternPosition> lastPositions;
        private int lastGiftIndex = Integer.MIN_VALUE;
        private Bitmap result;
        private Canvas canvas;
        private Paint giftPaint;

        Bitmap get(Bitmap patternBitmap, @Nullable Bitmap giftBitmap, @Nullable List<WallpaperGiftPatternPosition> positions, int giftIndex) {
            final boolean withGifts = giftBitmap != null && positions != null;
            if (!withGifts && patternBitmap.getConfig() == Bitmap.Config.ALPHA_8) {
                return patternBitmap;
            }
            if (result != null
                && !pattern.changed(patternBitmap)
                && !gift.changed(withGifts ? giftBitmap : null)
                && lastPositions == positions
                && lastGiftIndex == giftIndex) {
                return result;
            }
            final int w = patternBitmap.getWidth(), h = patternBitmap.getHeight();
            if (result == null || result.getWidth() != w || result.getHeight() != h) {
                result = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8);
                canvas = new Canvas(result);
            }
            result.eraseColor(0);
            canvas.drawBitmap(patternBitmap, 0, 0, null);
            if (withGifts) {
                if (giftPaint == null) {
                    giftPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                    giftPaint.setAlpha(204); // 80%
                }
                for (int a = 0; a < positions.size(); a++) {
                    if (a == giftIndex) {
                        continue;
                    }
                    final WallpaperGiftPatternPosition r = positions.get(a);
                    canvas.save();
                    canvas.concat(r.matrix);
                    canvas.drawBitmap(giftBitmap, null, r.rect, giftPaint);
                    canvas.restore();
                }
            }
            pattern.set(patternBitmap);
            gift.set(withGifts ? giftBitmap : null);
            lastPositions = positions;
            lastGiftIndex = giftIndex;
            return result;
        }
    }

    /** 255 - alpha of an ALPHA_8 mask: drawn in black over the darkened gradient of a dark wallpaper. */
    static final class InvertedMask {
        private final Source source = new Source();
        private Bitmap result;

        Bitmap get(Bitmap mask) {
            if (result == null || source.changed(mask)) {
                final int w = mask.getWidth(), h = mask.getHeight();
                if (result == null || result.getWidth() != w || result.getHeight() != h) {
                    result = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8);
                }
                Utilities.applyAlphaInvert(mask, result, 255);
                source.set(mask);
            }
            return result;
        }

    }

    /** Pixel color of a uniform gradient, read back so it equals what the gradient bitmap holds. */
    static final class SolidColor {
        private final Source source = new Source();
        private int color;

        int get(Bitmap gradient) {
            if (source.changed(gradient)) {
                color = gradient.getPixel(gradient.getWidth() / 2, gradient.getHeight() / 2) | 0xff000000;
                source.set(gradient);
            }
            return color;
        }
    }
}
