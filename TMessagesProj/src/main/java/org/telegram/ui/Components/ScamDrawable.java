package org.telegram.ui.Components;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

public class ScamDrawable extends Drawable {

    private RectF rect = new RectF();
    private Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private int textWidth;
    private String text;
    private int currentType;
    int colorAlpha = 255;
    int alpha = 255;

    public ScamDrawable(int textSize, int type) {
        super();
        currentType = type;
        textPaint.setTextSize(AndroidUtilities.dp(textSize));
        textPaint.setTypeface(AndroidUtilities.bold());

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(AndroidUtilities.dp(1));

        text = getTextForType(type);
        textWidth = (int) Math.ceil(textPaint.measureText(text));
    }

    public void checkText() {
        String newText = getTextForType(currentType);
        if (!newText.equals(text)) {
            text = newText;
            textWidth = (int) Math.ceil(textPaint.measureText(text));
        }
    }

    public static final int TYPE_SCAM = 0;
    public static final int TYPE_FAKE = 1;
    public static final int TYPE_SPAM = 2;

    private static String getTextForType(int type) {
        switch (type) {
            case TYPE_SCAM:
                return LocaleController.getString(R.string.ScamMessage);
            case TYPE_SPAM:
                return LocaleController.getString(R.string.SpamBadge);
            default:
                return LocaleController.getString(R.string.FakeMessage);
        }
    }

    public int getType() {
        return currentType;
    }

    public void setColor(int color) {
        textPaint.setColor(color);
        paint.setColor(color);
        colorAlpha = Color.alpha(color);
    }

    @Override
    public void setAlpha(int alpha) {
        if (this.alpha != alpha) {
            int localAlpha = (int) (colorAlpha * (alpha / 255f));
            paint.setAlpha(localAlpha);
            textPaint.setAlpha(localAlpha);
        }
    }

    @Override
    public int getIntrinsicWidth() {
        return textWidth + AndroidUtilities.dp(5 * 2);
    }

    @Override
    public int getIntrinsicHeight() {
        return AndroidUtilities.dp(16);
    }

    @Override
    public void draw(Canvas canvas) {
        rect.set(getBounds());
        canvas.drawRoundRect(rect, AndroidUtilities.dp(2), AndroidUtilities.dp(2), paint);
        canvas.drawText(text, rect.left + AndroidUtilities.dp(5), rect.top + AndroidUtilities.dp(12), textPaint);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {

    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSPARENT;
    }
}
