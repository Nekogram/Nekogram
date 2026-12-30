package org.telegram.ui.Stars;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;

import org.telegram.messenger.ImageReceiver;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AnimatedEmojiDrawable;

/**
 * A unique gift's symbol (its pattern) for the stars in its drop: the white silhouette at 64, 32 and 16 px in a row, 2 px
 * apart (118 x 64), each level filtered down from the one before.
 */
final class ProfileGiftSymbol {

    private static final int[][] LEVELS = {{0, 64}, {66, 32}, {100, 16}};

    private final AnimatedEmojiDrawable drawable;
    private Bitmap atlas;

    ProfileGiftSymbol(int account, TLRPC.Document document) {
        drawable = AnimatedEmojiDrawable.make(account, AnimatedEmojiDrawable.CACHE_TYPE_ALERT_PREVIEW_STATIC, document);
    }

    void attach(View view) {
        drawable.addView(view);
    }

    void detach(View view) {
        drawable.removeView(view);
    }

    /** The atlas once the symbol has loaded, else null. */
    Bitmap atlas() {
        if (atlas != null) {
            return atlas;
        }
        final ImageReceiver receiver = drawable.getImageReceiver();
        Bitmap bitmap = receiver == null ? null : receiver.getBitmap();
        if (bitmap == null || bitmap.isRecycled()) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.getConfig() == Bitmap.Config.HARDWARE) {
            bitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false);
            if (bitmap == null) {
                return null;
            }
        }
        final Bitmap result = Bitmap.createBitmap(118, 64, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(result);
        final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        paint.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
        final Rect src = new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight());
        final Rect dst = new Rect();
        for (int[] level : LEVELS) {
            dst.set(level[0], 0, level[0] + level[1], level[1]);
            canvas.drawBitmap(bitmap, src, dst, paint);
            bitmap = Bitmap.createBitmap(result, level[0], 0, level[1], level[1]);
            src.set(0, 0, level[1], level[1]);
            paint.setColorFilter(null);
        }
        atlas = result;
        return atlas;
    }
}
