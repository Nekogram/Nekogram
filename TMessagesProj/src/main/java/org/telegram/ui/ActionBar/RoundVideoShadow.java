package org.telegram.ui.ActionBar;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Region;
import android.graphics.drawable.Drawable;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;

public class RoundVideoShadow extends Drawable {

    Paint paint;

    public RoundVideoShadow() {
        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShadowLayer(AndroidUtilities.dp(4), 0, 0, 0x5f000000);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        float cx = getBounds().centerX();
        float cy = getBounds().centerY();
        float r = (getBounds().width() - AndroidUtilities.dp(8)) / 2f;
        canvas.drawCircle(cx, cy - AndroidUtilities.dp(1), r, paint);
    }

    /**
     * Shadow of a shaped round: {@code silhouette} is its shape shrunk by 1dp, as the circle above.
     * Only the shadow outside it is drawn: the video's own mask can lag the silhouette by a frame,
     * and the fill must never show at its edges.
     */
    public void draw(@NonNull Canvas canvas, @NonNull Path silhouette) {
        canvas.save();
        if (Build.VERSION.SDK_INT >= 26) {
            canvas.clipOutPath(silhouette);
        } else {
            canvas.clipPath(silhouette, Region.Op.DIFFERENCE);
        }
        canvas.drawPath(silhouette, paint);
        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {

    }

    @Override
    public int getOpacity() {
        return 0;
    }
}
