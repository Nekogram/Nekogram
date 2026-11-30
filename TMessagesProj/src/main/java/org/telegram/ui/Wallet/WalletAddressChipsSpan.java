package org.telegram.ui.Wallet;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ReplacementSpan;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.Theme;

/**
 * A shortened wallet address in the transactions list as three grey chips of monospace text (designs
 * "Money · Transactions", "OfferTransactions · Wallet"): the head, the middle with its inner characters faded out,
 * and the tail. The span covers the whole shortened text ("UQDy…Jb7d"), so copying and accessibility still read it.
 */
public class WalletAddressChipsSpan extends ReplacementSpan {

    private static final int MIDDLE_CHARS = 2;
    private static Typeface typeface;

    private final String head, middleLeft, middleRight, tail;
    private final Theme.ResourcesProvider resourcesProvider;
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private LinearGradient fade;
    private float fadeX;
    private int fadeColor;

    private WalletAddressChipsSpan(String head, String middleLeft, String middleRight, String tail, Theme.ResourcesProvider resourcesProvider) {
        this.head = head;
        this.middleLeft = middleLeft;
        this.middleRight = middleRight;
        this.tail = tail;
        this.resourcesProvider = resourcesProvider;
        textPaint.setTypeface(getTypeface());
    }

    /**
     * The chips for {@code formatted}, the address as {@link TransactionCell.SmartWalletAddressFormatter} shortened it;
     * the plain text when it is not a head…tail shortening of {@code address}.
     */
    public static CharSequence of(String address, String formatted, Theme.ResourcesProvider resourcesProvider) {
        if (address == null || formatted == null) return formatted;
        final int dots = formatted.indexOf('…');
        if (dots <= 0 || dots >= formatted.length() - 1) return formatted;
        final String head = formatted.substring(0, dots), tail = formatted.substring(dots + 1);
        final int n = address.length();
        if (!address.startsWith(head) || !address.endsWith(tail) || n < head.length() + tail.length() + MIDDLE_CHARS * 2) {
            return formatted;
        }
        final String left = address.substring(head.length(), head.length() + MIDDLE_CHARS);
        final String right = address.substring(n - tail.length() - MIDDLE_CHARS, n - tail.length());
        final SpannableString text = new SpannableString(formatted);
        text.setSpan(new WalletAddressChipsSpan(head, left, right, tail, resourcesProvider), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    public static boolean isChips(CharSequence text) {
        return text instanceof Spanned && ((Spanned) text).getSpans(0, text.length(), WalletAddressChipsSpan.class).length > 0;
    }

    private static Typeface getTypeface() {
        if (typeface == null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                typeface = new Typeface.Builder(ApplicationLoader.applicationContext.getAssets(), "fonts/rmono_var.ttf")
                    .setFontVariationSettings("'wght' 500")
                    .setWeight(500)
                    .build();
            } else {
                typeface = AndroidUtilities.getTypeface("fonts/rmono.ttf");
            }
        }
        return typeface;
    }

    private static float chipHeight() {
        return dp(21);
    }

    private static float padding() {
        return dp(5);
    }

    private static float gap() {
        return dp(3);
    }

    private float middleGap() {
        return textPaint.measureText(" ") * .3f;
    }

    private float middleWidth() {
        return textPaint.measureText(middleLeft) + middleGap() + textPaint.measureText(middleRight);
    }

    private void prepare(Paint paint) {
        textPaint.setTextSize(paint.getTextSize() * .95f);
    }

    @Override
    public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
        prepare(paint);
        if (fm != null) {
            final Paint.FontMetricsInt m = textPaint.getFontMetricsInt();
            final float center = (m.ascent + m.descent) / 2f;
            fm.ascent = fm.top = (int) Math.floor(center - chipHeight() / 2f);
            fm.descent = fm.bottom = (int) Math.ceil(center + chipHeight() / 2f);
            fm.leading = 0;
        }
        final float p = padding() * 2;
        return (int) Math.ceil(textPaint.measureText(head) + p + middleWidth() + p + textPaint.measureText(tail) + p + gap() * 2);
    }

    @Override
    public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, @NonNull Paint paint) {
        prepare(paint);
        final int color = paint.getColor();
        textPaint.setColor(color);
        chipPaint.setColor(Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider));
        final Paint.FontMetricsInt m = textPaint.getFontMetricsInt();
        final float center = y + (m.ascent + m.descent) / 2f;
        final float r = dp(6), h = chipHeight(), p = padding();

        float left = x;
        // head
        final float headWidth = textPaint.measureText(head);
        rect.set(left, center - h / 2f, left + headWidth + p * 2, center + h / 2f);
        canvas.drawRoundRect(rect, r, r, chipPaint);
        canvas.drawText(head, left + p, y, textPaint);
        left = rect.right + gap();

        // middle: the inner characters fade into the gap between the two halves
        final float middleWidth = middleWidth();
        rect.set(left, center - h / 2f, left + middleWidth + p * 2, center + h / 2f);
        canvas.drawRoundRect(rect, r, r, chipPaint);
        final float textX = left + p;
        if (fade == null || fadeX != textX || fadeColor != color) {
            final float charWidth = textPaint.measureText("0");
            // the outer characters solid, the inner ones fading out almost completely towards the gap
            final float solid = Math.max(0, Math.min(.4f, charWidth / middleWidth));
            final float clear = Math.min(.49f, solid + (.5f - solid) * .75f);
            final int faded = Theme.multAlpha(color, 0f);
            fade = new LinearGradient(textX, 0, textX + middleWidth, 0,
                new int[] { color, color, faded, faded, color, color },
                new float[] { 0, solid, clear, 1f - clear, 1f - solid, 1 },
                Shader.TileMode.CLAMP);
            fadeX = textX;
            fadeColor = color;
        }
        textPaint.setShader(fade);
        canvas.drawText(middleLeft, textX, y, textPaint);
        canvas.drawText(middleRight, textX + middleWidth - textPaint.measureText(middleRight), y, textPaint);
        textPaint.setShader(null);
        left = rect.right + gap();

        // tail
        final float tailWidth = textPaint.measureText(tail);
        rect.set(left, center - h / 2f, left + tailWidth + p * 2, center + h / 2f);
        canvas.drawRoundRect(rect, r, r, chipPaint);
        canvas.drawText(tail, left + p, y, textPaint);
    }
}
