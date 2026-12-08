package org.telegram.ui.Stars;

import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;

/** The bubble of a gift around the profile's avatar (AGSL, Android 13+): the only class that touches RuntimeShader. */
@RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
public final class GiftBubbleShader {

    private static String code;

    private GiftBubbleShader() {
    }

    /**
     * A paint of a bubble of the given radius and glow width (local units: the bubble's centre at 0, 0), or null when the
     * shader fails to compile.
     */
    @Nullable
    public static Paint createPaint(int centerColor, int edgeColor, float radius, float glow) {
        try {
            if (code == null) {
                code = AndroidUtilities.readRes(R.raw.gift_bubble);
            }
            final RuntimeShader shader = new RuntimeShader(code);
            shader.setFloatUniform("radius", radius);
            shader.setFloatUniform("glow", glow);
            shader.setColorUniform("centerColor", centerColor);
            shader.setColorUniform("edgeColor", edgeColor);
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setShader(shader);
            return paint;
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }
}
