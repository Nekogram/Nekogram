package org.telegram.utils.file.pkpass;

import android.graphics.Bitmap;

/**
 * Parsed Apple Wallet pass (.pkpass). Immutable after {@link PkPassParser} returns it.
 * Only what the chat preview draws is kept; back fields are kept for a future viewer.
 */
public class PkPass {

    public static final int STYLE_GENERIC = 0;
    public static final int STYLE_BOARDING = 1;
    public static final int STYLE_EVENT = 2;
    public static final int STYLE_COUPON = 3;
    public static final int STYLE_STORE = 4;

    public static final int BARCODE_NONE = 0;
    public static final int BARCODE_QR = 1;
    public static final int BARCODE_PDF417 = 2;
    public static final int BARCODE_AZTEC = 3;
    public static final int BARCODE_CODE128 = 4;

    public static final int ALIGN_NATURAL = 0;
    public static final int ALIGN_LEFT = 1;
    public static final int ALIGN_CENTER = 2;
    public static final int ALIGN_RIGHT = 3;

    public static class Field {
        public String key;
        public String label;
        public String value;
        public int align;
    }

    public int style;
    public String transitType;

    public int backgroundColor;
    public int foregroundColor;
    public int labelColor;

    public String organizationName;
    public String description;
    public String logoText;
    public boolean voided;
    /** false when manifest.json is missing or a hash does not match: the pass was changed after signing */
    public boolean manifestValid;

    public Field[] headerFields;
    public Field[] primaryFields;
    public Field[] secondaryFields;
    public Field[] auxiliaryFields;
    public Field[] backFields;

    public Bitmap icon;
    public Bitmap logo;
    public Bitmap strip;
    public Bitmap thumbnail;
    public Bitmap background;
    public Bitmap footer;

    public int barcodeFormat;
    /** one pixel per module, black on transparent */
    public Bitmap barcode;
    public String barcodeAltText;
}
