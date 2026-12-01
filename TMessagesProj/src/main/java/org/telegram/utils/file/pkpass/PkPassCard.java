package org.telegram.utils.file.pkpass;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;

/**
 * Draws a parsed pkpass as a card: logo and header fields, primary fields (over the strip, with the
 * transit arrow for boarding passes), secondary and auxiliary rows, footer and the barcode.
 * Not a View: the owner calls {@link #measure} on layout and {@link #draw} with its own offset.
 */
public class PkPassCard {

    private static class TextItem {
        StaticLayout layout;
        float x, y;
        boolean label;
    }

    private static class ImageItem {
        Bitmap bitmap;
        final RectF rect = new RectF();
    }

    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint valuePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint primaryPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint logoPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint altPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint barcodePaint = new Paint();
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowPath = new Path();
    private final Matrix shaderMatrix = new Matrix();
    private final RectF rect = new RectF();
    private final RectF tmpRect = new RectF();
    private final Rect src = new Rect();

    private final ArrayList<TextItem> texts = new ArrayList<>();
    private final ArrayList<ImageItem> images = new ArrayList<>();
    private final RectF barcodeBox = new RectF();
    private final RectF barcodeRect = new RectF();
    private final RectF stripRect = new RectF();
    private TextItem altText;
    private boolean hasArrow;
    private float arrowCx, arrowCy;

    private PkPass pass;
    private BitmapShader backgroundShader;
    private int width;
    private int height;

    public PkPassCard() {
        labelPaint.setTextSize(dp(10.5f));
        labelPaint.setTypeface(AndroidUtilities.bold());
        valuePaint.setTextSize(dp(15));
        primaryPaint.setTextSize(dp(22));
        logoPaint.setTextSize(dp(16));
        logoPaint.setTypeface(AndroidUtilities.bold());
        altPaint.setTextSize(dp(12));
        altPaint.setColor(0xFF000000);
        barcodePaint.setFilterBitmap(false);
        arrowPaint.setStyle(Paint.Style.STROKE);
        arrowPaint.setStrokeWidth(dp(2));
        arrowPaint.setStrokeCap(Paint.Cap.ROUND);
        arrowPaint.setStrokeJoin(Paint.Join.ROUND);
    }

    public PkPass getPass() {
        return pass;
    }

    public int getHeight() {
        return height;
    }

    public int getWidth() {
        return width;
    }

    // region layout

    private TextItem addText(CharSequence text, TextPaint paint, int maxWidth, float x, float y, Layout.Alignment align, boolean label, boolean natural) {
        if (TextUtils.isEmpty(text) || maxWidth <= 0) {
            return null;
        }
        CharSequence s = TextUtils.ellipsize(text.toString().replace('\n', ' '), paint, maxWidth, TextUtils.TruncateAt.END);
        int w = natural ? Math.min(maxWidth, (int) Math.ceil(paint.measureText(s, 0, s.length()))) : maxWidth;
        TextItem item = new TextItem();
        item.layout = new StaticLayout(s, paint, Math.max(1, w), align, 1f, 0f, false);
        item.x = x;
        item.y = y;
        item.label = label;
        texts.add(item);
        return item;
    }

    private static float lineHeight(TextPaint paint) {
        Paint.FontMetrics fm = paint.getFontMetrics();
        return fm.descent - fm.ascent;
    }

    private ImageItem addImage(Bitmap bitmap, float left, float top, float w, float h) {
        ImageItem item = new ImageItem();
        item.bitmap = bitmap;
        item.rect.set(left, top, left + w, top + h);
        images.add(item);
        return item;
    }

    /** height of the placeholder (Wallet-like 5:7), the place taken before the file is downloaded and parsed */
    public static int placeholderHeight(int width) {
        return Math.round(width * 7f / 5f);
    }

    /** lays out the pass for the given width in px, returns the height the content needs */
    public int measure(PkPass pass, int width) {
        if (this.pass == pass && this.width == width) {
            return height;
        }
        this.pass = pass;
        this.width = width;
        backgroundShader = pass.background != null ? new BitmapShader(pass.background, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) : null;
        height = layout();
        return height;
    }

    private int layout() {
        texts.clear();
        images.clear();
        altText = null;
        hasArrow = false;
        stripRect.setEmpty();
        barcodeBox.setEmpty();

        final int pad = dp(12);
        final int contentWidth = width - pad * 2;
        float y = pad;

        // header: logo + logoText on the left, header fields from the right
        float headerHeight = 0;
        float rightEdge = width - pad;
        final float labelH = lineHeight(labelPaint);
        final float valueH = lineHeight(valuePaint);
        final PkPass.Field[] header = pass.headerFields;
        final float logoMaxH = dp(28);
        float logoW = 0, logoH = 0;
        if (pass.logo != null) {
            float aspect = pass.logo.getWidth() / (float) pass.logo.getHeight();
            logoH = logoMaxH;
            logoW = logoH * aspect;
            if (logoW > contentWidth * 0.5f) {
                logoW = contentWidth * 0.5f;
                logoH = logoW / aspect;
            }
        }
        // header fields get what the logo side does not need, at least a quarter of the card each
        float leftNatural = logoW + (pass.logoText != null ? (logoW > 0 ? dp(8) : 0) + logoPaint.measureText(pass.logoText) : 0);
        final int headerCount = Math.min(2, header.length);
        final float headerFieldMax = headerCount == 0 ? 0 : Math.max(contentWidth / 4f, (contentWidth - Math.min(leftNatural, contentWidth * 0.5f) - dp(12) * headerCount) / headerCount);
        for (int i = header.length - 1; i >= 0 && i >= header.length - 2; i--) {
            PkPass.Field f = header[i];
            int maxW = (int) headerFieldMax;
            float w = Math.max(f.label != null ? labelPaint.measureText(f.label) : 0, f.value != null ? valuePaint.measureText(f.value) : 0);
            w = Math.min(maxW, (float) Math.ceil(w));
            float left = rightEdge - w;
            addText(f.label, labelPaint, (int) w, left, y, Layout.Alignment.ALIGN_OPPOSITE, true, false);
            addText(f.value, valuePaint, (int) w, left, y + labelH, Layout.Alignment.ALIGN_OPPOSITE, false, false);
            headerHeight = Math.max(headerHeight, labelH + valueH);
            rightEdge = left - dp(12);
        }
        float left = pad;
        if (pass.logo != null) {
            float aspect = logoW / logoH;
            float w = logoW, h = logoH;
            float maxW = Math.max(dp(40), rightEdge - left);
            if (w > maxW) {
                w = maxW;
                h = w / aspect;
            }
            float top = y + (Math.max(headerHeight, logoMaxH) - h) / 2f;
            addImage(pass.logo, left, top, w, h);
            left += w + dp(8);
            headerHeight = Math.max(headerHeight, h);
        }
        if (pass.logoText != null) {
            float h = lineHeight(logoPaint);
            headerHeight = Math.max(headerHeight, h);
            addText(pass.logoText, logoPaint, (int) (rightEdge - left), left, y + (headerHeight - h) / 2f, Layout.Alignment.ALIGN_NORMAL, false, true);
        }
        y += headerHeight + dp(12);

        // primary
        final PkPass.Field[] primary = pass.primaryFields;
        final boolean overStrip = pass.strip != null && (pass.style == PkPass.STYLE_EVENT || pass.style == PkPass.STYLE_COUPON || pass.style == PkPass.STYLE_STORE);
        final boolean boardingPrimary = !overStrip && pass.style == PkPass.STYLE_BOARDING && primary.length >= 2;
        float primaryMaxW = boardingPrimary ? (contentWidth - dp(48)) / 2f : contentWidth;
        if (!overStrip && !boardingPrimary && pass.thumbnail != null) {
            primaryMaxW -= dp(74);
        }
        fitPrimary(primary, boardingPrimary ? 2 : 1, primaryMaxW);
        final float primaryLabelH = lineHeight(labelPaint);
        final float primaryValueH = lineHeight(primaryPaint);
        if (overStrip) {
            float aspect = pass.strip.getHeight() / (float) pass.strip.getWidth();
            float h = Math.min(width * aspect, dp(150));
            stripRect.set(0, y, width, y + h);
            float py = y + Math.max(dp(8), h - primaryLabelH - primaryValueH - dp(10));
            if (primary.length > 0) {
                PkPass.Field f = primary[0];
                addText(f.label, labelPaint, contentWidth, pad, py, Layout.Alignment.ALIGN_NORMAL, true, false);
                addText(f.value, primaryPaint, contentWidth, pad, py + primaryLabelH, Layout.Alignment.ALIGN_NORMAL, false, false);
            }
            y += h + dp(10);
        } else if (boardingPrimary) {
            int half = (contentWidth - dp(48)) / 2;
            PkPass.Field from = primary[0], to = primary[1];
            addText(from.label, labelPaint, half, pad, y, Layout.Alignment.ALIGN_NORMAL, true, false);
            addText(from.value, primaryPaint, half, pad, y + primaryLabelH, Layout.Alignment.ALIGN_NORMAL, false, false);
            addText(to.label, labelPaint, half, width - pad - half, y, Layout.Alignment.ALIGN_OPPOSITE, true, false);
            addText(to.value, primaryPaint, half, width - pad - half, y + primaryLabelH, Layout.Alignment.ALIGN_OPPOSITE, false, false);
            hasArrow = true;
            arrowCx = width / 2f;
            arrowCy = y + primaryLabelH + primaryValueH / 2f;
            y += primaryLabelH + primaryValueH + dp(12);
        } else if (primary.length > 0) {
            float textWidth = contentWidth;
            float blockH = primaryLabelH + primaryValueH;
            if (pass.thumbnail != null) {
                float tAspect = pass.thumbnail.getWidth() / (float) pass.thumbnail.getHeight();
                float th = dp(64);
                float tw = Math.min(dp(64), th * tAspect);
                th = tw / tAspect;
                addImage(pass.thumbnail, width - pad - tw, y, tw, th);
                textWidth -= tw + dp(10);
                blockH = Math.max(blockH, th);
            }
            PkPass.Field f = primary[0];
            addText(f.label, labelPaint, (int) textWidth, pad, y, Layout.Alignment.ALIGN_NORMAL, true, false);
            addText(f.value, primaryPaint, (int) textWidth, pad, y + primaryLabelH, Layout.Alignment.ALIGN_NORMAL, false, false);
            y += blockH + dp(12);
        }

        // secondary and auxiliary rows
        y = layoutRow(pass.secondaryFields, y, pad, contentWidth, labelH, valueH);
        y = layoutRow(pass.auxiliaryFields, y, pad, contentWidth, labelH, valueH);

        if (pass.footer != null) {
            float aspect = pass.footer.getHeight() / (float) pass.footer.getWidth();
            float w = Math.min(contentWidth, dp(286));
            float h = Math.min(w * aspect, dp(24));
            w = h / aspect;
            addImage(pass.footer, (width - w) / 2f, y, w, h);
            y += h + dp(10);
        }

        // barcode on a white plate
        if (pass.barcode != null) {
            final int inner = dp(8);
            float bw, bh;
            int mw = pass.barcode.getWidth(), mh = pass.barcode.getHeight();
            if (pass.barcodeFormat == PkPass.BARCODE_QR || pass.barcodeFormat == PkPass.BARCODE_AZTEC) {
                bw = bh = Math.min(dp(150), contentWidth * 0.6f);
            } else if (pass.barcodeFormat == PkPass.BARCODE_PDF417) {
                bw = Math.min(contentWidth - inner * 2, dp(260));
                bh = Math.min(dp(90), bw * mh / (float) mw);
            } else {
                bw = Math.min(contentWidth - inner * 2, dp(260));
                bh = dp(56);
            }
            // whole pixels per module keep the code sharp
            float scaleX = Math.max(1, (float) Math.floor(bw / mw));
            if (pass.barcodeFormat != PkPass.BARCODE_CODE128 && pass.barcodeFormat != PkPass.BARCODE_PDF417) {
                bw = bh = mw * scaleX;
            } else if (mw * scaleX <= contentWidth - inner * 2) {
                bw = mw * scaleX;
            }
            float boxW = bw + inner * 2;
            float boxH = bh + inner * 2;
            float altH = 0;
            if (!TextUtils.isEmpty(pass.barcodeAltText)) {
                altH = lineHeight(altPaint) + dp(2);
                boxW = Math.max(boxW, Math.min(contentWidth, altPaint.measureText(pass.barcodeAltText) + inner * 2));
            }
            boxH += altH;
            float boxLeft = (width - boxW) / 2f;
            float boxTop = y;
            barcodeBox.set(boxLeft, boxTop, boxLeft + boxW, boxTop + boxH);
            barcodeRect.set((width - bw) / 2f, boxTop + inner, (width + bw) / 2f, boxTop + inner + bh);
            if (altH > 0) {
                altText = addText(pass.barcodeAltText, altPaint, (int) (boxW - inner * 2), boxLeft + inner, barcodeRect.bottom + dp(2), Layout.Alignment.ALIGN_CENTER, false, false);
                texts.remove(altText);
            }
            y += boxH + pad;
        } else {
            y += pad - dp(12);
        }
        return (int) Math.ceil(y);
    }

    /** Wallet shrinks long primary values instead of cutting them; below the minimum they are ellipsized */
    private void fitPrimary(PkPass.Field[] primary, int count, float maxWidth) {
        float size = dp(22);
        final float min = dp(15);
        primaryPaint.setTextSize(size);
        for (int i = 0; i < Math.min(count, primary.length); i++) {
            String value = primary[i].value;
            if (value == null) {
                continue;
            }
            float w = primaryPaint.measureText(value);
            if (w > maxWidth) {
                size = Math.min(size, Math.max(min, (float) Math.floor(size * maxWidth / w)));
            }
        }
        primaryPaint.setTextSize(size);
    }

    private float layoutRow(PkPass.Field[] fields, float y, int pad, int contentWidth, float labelH, float valueH) {
        int n = Math.min(fields.length, 4);
        if (n == 0) {
            return y;
        }
        // columns take their natural width, the free space goes between them (first at the left edge, last at the right);
        // when the row does not fit, every column shrinks in proportion
        final int gap = dp(10);
        float[] widths = new float[n];
        float sum = 0;
        for (int i = 0; i < n; i++) {
            PkPass.Field f = fields[i];
            widths[i] = (float) Math.ceil(Math.max(f.label != null ? labelPaint.measureText(f.label) : 0, f.value != null ? valuePaint.measureText(f.value) : 0));
            sum += widths[i];
        }
        float available = contentWidth - gap * (n - 1);
        float space = gap;
        if (sum > available) {
            float k = available / sum;
            for (int i = 0; i < n; i++) {
                widths[i] = (float) Math.floor(widths[i] * k);
            }
        } else if (n > 1) {
            space = gap + (available - sum) / (n - 1);
        }
        float x = pad;
        for (int i = 0; i < n; i++) {
            PkPass.Field f = fields[i];
            int column = (int) widths[i];
            if (n == 1) {
                column = contentWidth;
            }
            Layout.Alignment align;
            if (f.align == PkPass.ALIGN_LEFT) {
                align = Layout.Alignment.ALIGN_NORMAL;
            } else if (f.align == PkPass.ALIGN_RIGHT) {
                align = Layout.Alignment.ALIGN_OPPOSITE;
            } else if (f.align == PkPass.ALIGN_CENTER) {
                align = Layout.Alignment.ALIGN_CENTER;
            } else if (n > 1 && i == n - 1) {
                align = Layout.Alignment.ALIGN_OPPOSITE;
            } else if (n > 2 && i > 0) {
                align = Layout.Alignment.ALIGN_CENTER;
            } else {
                align = Layout.Alignment.ALIGN_NORMAL;
            }
            addText(f.label, labelPaint, column, x, y, align, true, false);
            addText(f.value, valuePaint, column, x, y + labelH, align, false, false);
            x += widths[i] + space;
        }
        return y + labelH + valueH + dp(12);
    }

    // endregion

    private static Paint placeholderPaint;
    private static final RectF placeholderRect = new RectF();

    /** skeleton of a card shown until the file is downloaded and parsed; same size as the card */
    public static void drawPlaceholder(Canvas canvas, float x, float y, int width, int height, RectF fill, int color, float alpha) {
        if (placeholderPaint == null) {
            placeholderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        }
        final Paint p = placeholderPaint;
        p.setColor(Theme.multAlpha(color, 0.08f * alpha));
        canvas.drawRect(fill, p);

        final int pad = dp(12);
        final float r = dp(4);
        final int contentWidth = width - pad * 2;
        p.setColor(Theme.multAlpha(color, 0.18f * alpha));
        // logo and a header field
        bar(canvas, x + pad, y + pad + dp(6), dp(96), dp(16), r);
        bar(canvas, x + width - pad - dp(36), y + pad + dp(2), dp(36), dp(8), r);
        bar(canvas, x + width - pad - dp(56), y + pad + dp(16), dp(56), dp(12), r);
        // primary field
        float py = y + pad + dp(52);
        bar(canvas, x + pad, py, dp(72), dp(8), r);
        bar(canvas, x + pad, py + dp(14), contentWidth * 0.7f, dp(18), r);
        // a row of three fields
        float ry = py + dp(50);
        float[] xs = {x + pad, x + width / 2f - dp(28), x + width - pad - dp(48)};
        for (float fx : xs) {
            bar(canvas, fx, ry, dp(36), dp(8), r);
            bar(canvas, fx, ry + dp(14), dp(48), dp(12), r);
        }
        // barcode plate at the bottom, where the card puts it
        float side = Math.min(dp(150), contentWidth * 0.6f) + dp(16);
        float top = y + height - pad - side;
        if (top > ry + dp(40)) {
            p.setColor(Theme.multAlpha(color, 0.12f * alpha));
            placeholderRect.set(x + (width - side) / 2f, top, x + (width + side) / 2f, top + side);
            canvas.drawRoundRect(placeholderRect, dp(6), dp(6), p);
        }
    }

    private static void bar(Canvas canvas, float left, float top, float w, float h, float r) {
        placeholderRect.set(left, top, left + w, top + h);
        canvas.drawRoundRect(placeholderRect, r, r, placeholderPaint);
    }

    /** x, y: content origin; fill: the bubble part to paint with the pass background, in the same coordinates as x, y */
    public void draw(Canvas canvas, float x, float y, RectF fill, float alpha) {
        if (pass == null) {
            return;
        }
        final int a = (int) (0xFF * alpha);
        canvas.save();
        canvas.translate(x, y);
        // fill in card coordinates: it may be wider than the content and start above it (bubble top)
        rect.set(fill.left - x, fill.top - y, fill.right - x, fill.bottom - y);

        fillPaint.setColor(pass.backgroundColor);
        fillPaint.setAlpha(a);
        canvas.drawRect(rect, fillPaint);

        if (backgroundShader != null) {
            Bitmap bg = pass.background;
            float scale = Math.max(rect.width() / bg.getWidth(), rect.height() / bg.getHeight());
            shaderMatrix.setScale(scale, scale);
            shaderMatrix.postTranslate(rect.left + (rect.width() - bg.getWidth() * scale) / 2f, rect.top + (rect.height() - bg.getHeight() * scale) / 2f);
            backgroundShader.setLocalMatrix(shaderMatrix);
            bitmapPaint.setShader(backgroundShader);
            bitmapPaint.setAlpha(a);
            canvas.drawRect(rect, bitmapPaint);
            bitmapPaint.setShader(null);
        }

        if (!stripRect.isEmpty()) {
            tmpRect.set(rect.left, stripRect.top, rect.right, stripRect.bottom);
            src.set(0, 0, pass.strip.getWidth(), pass.strip.getHeight());
            // crop the strip to the drawn aspect instead of squeezing it
            float dstAspect = tmpRect.height() / tmpRect.width();
            int srcH = (int) Math.min(src.height(), src.width() * dstAspect);
            src.top = (src.height() - srcH) / 2;
            src.bottom = src.top + srcH;
            bitmapPaint.setAlpha(a);
            canvas.drawBitmap(pass.strip, src, tmpRect, bitmapPaint);
        }

        bitmapPaint.setAlpha(a);
        for (int i = 0; i < images.size(); i++) {
            ImageItem item = images.get(i);
            canvas.drawBitmap(item.bitmap, null, item.rect, bitmapPaint);
        }

        labelPaint.setColor(pass.labelColor);
        valuePaint.setColor(pass.foregroundColor);
        primaryPaint.setColor(pass.foregroundColor);
        logoPaint.setColor(pass.foregroundColor);
        labelPaint.setAlpha((int) (labelPaint.getAlpha() * alpha));
        valuePaint.setAlpha(a);
        primaryPaint.setAlpha(a);
        logoPaint.setAlpha(a);
        for (int i = 0; i < texts.size(); i++) {
            TextItem item = texts.get(i);
            canvas.save();
            canvas.translate(item.x, item.y);
            item.layout.draw(canvas);
            canvas.restore();
        }

        if (hasArrow) {
            arrowPaint.setColor(pass.foregroundColor);
            arrowPaint.setAlpha(a);
            float half = dp(12);
            arrowPath.rewind();
            arrowPath.moveTo(arrowCx - half, arrowCy);
            arrowPath.lineTo(arrowCx + half, arrowCy);
            arrowPath.moveTo(arrowCx + half - dp(6), arrowCy - dp(6));
            arrowPath.lineTo(arrowCx + half, arrowCy);
            arrowPath.lineTo(arrowCx + half - dp(6), arrowCy + dp(6));
            canvas.drawPath(arrowPath, arrowPaint);
        }

        if (!barcodeBox.isEmpty()) {
            fillPaint.setColor(0xFFFFFFFF);
            fillPaint.setAlpha(a);
            canvas.drawRoundRect(barcodeBox, dp(6), dp(6), fillPaint);
            barcodePaint.setAlpha(a);
            canvas.drawBitmap(pass.barcode, null, barcodeRect, barcodePaint);
            if (altText != null) {
                altPaint.setAlpha(a);
                canvas.save();
                canvas.translate(altText.x, altText.y);
                altText.layout.draw(canvas);
                canvas.restore();
            }
        }

        canvas.restore();
    }
}
