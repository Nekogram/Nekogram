package org.telegram.utils.file.pkpass;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.text.TextUtils;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.Writer;
import com.google.zxing.aztec.AztecWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.oned.Code128Writer;
import com.google.zxing.pdf417.PDF417Writer;
import com.google.zxing.qrcode.QRCodeWriter;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.FileLog;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.Calendar;
import java.util.Currency;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads an untrusted .pkpass archive.
 * Nothing is extracted to disk: only whitelisted entries are read into memory, every size is capped,
 * and an archive with two entries of the same name is rejected (otherwise the hashed copy and the shown copy may differ).
 */
public class PkPassParser {

    /** compressed .pkpass size; larger files are shown as plain documents, decided before download by document.size */
    public static final long MAX_ARCHIVE_SIZE = 2 * 1024 * 1024;
    private static final long MAX_INFLATED_TOTAL = 16 * 1024 * 1024;
    private static final int MAX_ENTRIES = 512;
    private static final int MAX_PASS_JSON = 512 * 1024;
    private static final int MAX_MANIFEST = 128 * 1024;
    private static final int MAX_STRINGS = 256 * 1024;
    private static final int MAX_IMAGE = 2 * 1024 * 1024;
    private static final int MAX_JSON_DEPTH = 32;
    private static final int MAX_FIELDS = 16;
    private static final int MAX_TEXT = 512;
    private static final int MAX_BARCODE_MESSAGE = 2048;
    private static final int MAX_BARCODE_MODULES = 1024;
    private static final int MAX_STRINGS_KEY = 4096;
    private static final int MAX_STRINGS_VALUE = 8192;
    private static final int MAX_STRINGS_PAIRS = 2048;
    private static final int MAX_BITMAP_PIXELS = 4096 * 4096;

    private static final Pattern IMAGE_NAME = Pattern.compile("^(?:([A-Za-z0-9_-]{1,24})\\.lproj/)?(icon|logo|strip|thumbnail|background|footer)(@[23]x)?\\.png$");
    private static final Pattern STRINGS_NAME = Pattern.compile("^([A-Za-z0-9_-]{1,24})\\.lproj/pass\\.strings$");
    private static final Pattern ISO_DATE = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})(?:[T ](\\d{2}):(\\d{2})(?::(\\d{2}))?(?:\\.\\d{1,9})?)?\\s*(Z|[+-]\\d{2}(?::?\\d{2})?)?$");
    private static final Pattern RGB = Pattern.compile("^rgba?\\(\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*(?:,\\s*[0-9.]+\\s*)?\\)$");

    public static class PkPassException extends Exception {
        public PkPassException(String message) {
            super(message);
        }
    }

    private final String lang;
    private final float density;
    private final HashMap<String, byte[]> files = new HashMap<>();
    private final HashMap<String, String> strings = new HashMap<>();

    private PkPassParser(String lang, float density) {
        this.lang = lang == null ? "en" : lang.toLowerCase(Locale.ROOT);
        this.density = density;
    }

    /**
     * @param lang     preferred language code for *.lproj, e.g. "ru"
     * @param density  screen density, picks @2x/@3x images
     */
    public static PkPass parse(File file, String lang, float density) throws PkPassException {
        if (file == null || !file.isFile()) {
            throw new PkPassException("no file");
        }
        if (file.length() > MAX_ARCHIVE_SIZE) {
            throw new PkPassException("archive too large");
        }
        PkPassParser parser = new PkPassParser(lang, density);
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            parser.readArchive(in);
        } catch (IOException e) {
            throw new PkPassException("bad archive: " + e.getMessage());
        }
        return parser.build();
    }

    // region archive

    private boolean isWantedLproj(String dir) {
        if (dir == null) {
            return true;
        }
        String d = dir.toLowerCase(Locale.ROOT).replace('_', '-');
        return d.equals(lang) || d.startsWith(lang + "-") || d.equals("en") || d.startsWith("en-") || d.equals("base");
    }

    private void readArchive(InputStream raw) throws IOException, PkPassException {
        ZipInputStream zip = new ZipInputStream(raw);
        HashSet<String> names = new HashSet<>();
        byte[] buffer = new byte[16 * 1024];
        long inflated = 0;
        int count = 0;
        ZipEntry entry;
        while ((entry = zip.getNextEntry()) != null) {
            if (++count > MAX_ENTRIES) {
                throw new PkPassException("too many entries");
            }
            final String name = entry.getName();
            if (!names.add(name)) {
                throw new PkPassException("duplicate entry");
            }
            int limit = 0;
            if (!entry.isDirectory()) {
                if ("pass.json".equals(name)) {
                    limit = MAX_PASS_JSON;
                } else if ("manifest.json".equals(name)) {
                    limit = MAX_MANIFEST;
                } else {
                    Matcher m = IMAGE_NAME.matcher(name);
                    if (m.matches()) {
                        if (isWantedLproj(m.group(1))) {
                            limit = MAX_IMAGE;
                        }
                    } else {
                        m = STRINGS_NAME.matcher(name);
                        if (m.matches() && isWantedLproj(m.group(1))) {
                            limit = MAX_STRINGS;
                        }
                    }
                }
            }
            ByteArrayOutputStream out = limit > 0 ? new ByteArrayOutputStream() : null;
            int entrySize = 0;
            int read;
            while ((read = zip.read(buffer)) > 0) {
                inflated += read;
                if (inflated > MAX_INFLATED_TOTAL) {
                    throw new PkPassException("inflated size limit");
                }
                if (out != null) {
                    entrySize += read;
                    if (entrySize > limit) {
                        throw new PkPassException("entry too large: " + name);
                    }
                    out.write(buffer, 0, read);
                }
            }
            if (out != null) {
                files.put(name, out.toByteArray());
            }
        }
    }

    private boolean checkManifest() {
        byte[] manifestBytes = files.get("manifest.json");
        if (manifestBytes == null) {
            return false;
        }
        try {
            JSONObject manifest = parseJson(manifestBytes);
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                if ("manifest.json".equals(e.getKey())) {
                    continue;
                }
                String expected = manifest.optString(e.getKey(), null);
                if (expected == null) {
                    return false;
                }
                sha1.reset();
                if (!expected.equalsIgnoreCase(hex(sha1.digest(e.getValue())))) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    // endregion

    // region json

    /** org.json is recursive: reject deep nesting before parsing instead of overflowing the stack */
    private static JSONObject parseJson(byte[] bytes) throws Exception {
        String s = new String(bytes, StandardCharsets.UTF_8);
        if (s.length() > 0 && s.charAt(0) == '\uFEFF') {
            s = s.substring(1);
        }
        int depth = 0;
        boolean inString = false;
        for (int i = 0, n = s.length(); i < n; i++) {
            char c = s.charAt(i);
            if (inString) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
            } else if (c == '"') {
                inString = true;
            } else if (c == '{' || c == '[') {
                if (++depth > MAX_JSON_DEPTH) {
                    throw new PkPassException("json too deep");
                }
            } else if (c == '}' || c == ']') {
                depth--;
            }
        }
        return new JSONObject(s);
    }

    private String text(JSONObject o, String key) {
        Object v = o.opt(key);
        if (v instanceof String) {
            return clip(localize((String) v));
        } else if (v instanceof Number) {
            return clip(String.valueOf(v));
        }
        return null;
    }

    private static String clip(String s) {
        if (s == null) {
            return null;
        }
        return s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) : s;
    }

    // endregion

    // region strings

    private void loadStrings() {
        String chosen = null;
        int chosenRank = Integer.MAX_VALUE;
        for (String name : files.keySet()) {
            Matcher m = STRINGS_NAME.matcher(name);
            if (!m.matches()) {
                continue;
            }
            String d = m.group(1).toLowerCase(Locale.ROOT).replace('_', '-');
            int rank = d.equals(lang) ? 0 : d.startsWith(lang + "-") ? 1 : d.equals("en") ? 2 : d.startsWith("en-") ? 3 : 4;
            if (rank < chosenRank) {
                chosenRank = rank;
                chosen = name;
            }
        }
        if (chosen == null) {
            return;
        }
        parseStrings(decodeStrings(files.get(chosen)));
    }

    /**
     * "key" = "value"; pairs with comments, in one pass. Regular expressions are not used here:
     * on a file with unterminated comments or quotes their backtracking is quadratic.
     */
    private void parseStrings(String s) {
        final int n = s.length();
        final StringBuilder key = new StringBuilder();
        final StringBuilder value = new StringBuilder();
        int i = 0;
        while (i < n && strings.size() < MAX_STRINGS_PAIRS) {
            char c = s.charAt(i);
            if (c == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
                int end = s.indexOf("*/", i + 2);
                if (end < 0) {
                    return;
                }
                i = end + 2;
            } else if (c == '/' && i + 1 < n && s.charAt(i + 1) == '/') {
                int end = s.indexOf('\n', i + 2);
                if (end < 0) {
                    return;
                }
                i = end + 1;
            } else if (c == '"') {
                i = readQuoted(s, i, key, MAX_STRINGS_KEY);
                if (i < 0) {
                    return;
                }
                i = skipSpaces(s, i);
                if (i >= n || s.charAt(i) != '=') {
                    continue;
                }
                i = skipSpaces(s, i + 1);
                if (i >= n || s.charAt(i) != '"') {
                    continue;
                }
                i = readQuoted(s, i, value, MAX_STRINGS_VALUE);
                if (i < 0) {
                    return;
                }
                strings.put(key.toString(), value.toString());
            } else {
                i++;
            }
        }
    }

    private static int skipSpaces(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
            i++;
        }
        return i;
    }

    /** reads the quoted string starting at the quote at i, unescaped into out; returns the index after the closing quote, -1 if unterminated or too long */
    private static int readQuoted(String s, int i, StringBuilder out, int max) {
        out.setLength(0);
        final int n = s.length();
        i++;
        while (i < n) {
            char c = s.charAt(i++);
            if (c == '"') {
                return i;
            }
            if (out.length() >= max) {
                return -1;
            }
            if (c != '\\' || i >= n) {
                out.append(c);
                continue;
            }
            char e = s.charAt(i++);
            switch (e) {
                case 'n': out.append('\n'); break;
                case 't': out.append('\t'); break;
                case 'r': out.append('\r'); break;
                case 'U':
                case 'u':
                    if (i + 4 <= n) {
                        int code = parseHex4(s, i);
                        if (code >= 0) {
                            out.append((char) code);
                            i += 4;
                            break;
                        }
                    }
                    out.append(e);
                    break;
                default: out.append(e);
            }
        }
        return -1;
    }

    private static int parseHex4(String s, int i) {
        int v = 0;
        for (int k = 0; k < 4; k++) {
            int d = Character.digit(s.charAt(i + k), 16);
            if (d < 0) {
                return -1;
            }
            v = (v << 4) | d;
        }
        return v;
    }

    private static String decodeStrings(byte[] b) {
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE) {
            return new String(b, 2, b.length - 2, Charset.forName("UTF-16LE"));
        }
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF) {
            return new String(b, 2, b.length - 2, Charset.forName("UTF-16BE"));
        }
        if (b.length >= 2 && b[1] == 0) {
            return new String(b, Charset.forName("UTF-16LE"));
        }
        if (b.length >= 2 && b[0] == 0) {
            return new String(b, Charset.forName("UTF-16BE"));
        }
        String s = new String(b, StandardCharsets.UTF_8);
        return s.length() > 0 && s.charAt(0) == '\uFEFF' ? s.substring(1) : s;
    }

    private String localize(String s) {
        if (s == null) {
            return null;
        }
        String l = strings.get(s);
        return l != null ? l : s;
    }

    // endregion

    private PkPass build() throws PkPassException {
        byte[] passBytes = files.get("pass.json");
        if (passBytes == null) {
            throw new PkPassException("no pass.json");
        }
        loadStrings();
        JSONObject json;
        try {
            json = parseJson(passBytes);
        } catch (PkPassException e) {
            throw e;
        } catch (Exception e) {
            throw new PkPassException("bad pass.json");
        }

        PkPass pass = new PkPass();
        pass.manifestValid = checkManifest();
        pass.organizationName = text(json, "organizationName");
        pass.description = text(json, "description");
        pass.logoText = text(json, "logoText");
        pass.voided = json.optBoolean("voided", false);

        pass.backgroundColor = parseColor(json.optString("backgroundColor", null), 0xFFFFFFFF);
        pass.foregroundColor = parseColor(json.optString("foregroundColor", null), 0xFF000000);
        pass.labelColor = parseColor(json.optString("labelColor", null), (pass.foregroundColor & 0x00FFFFFF) | 0x99000000);

        JSONObject structure = null;
        final String[] styleKeys = {"boardingPass", "eventTicket", "coupon", "storeCard", "generic"};
        final int[] styles = {PkPass.STYLE_BOARDING, PkPass.STYLE_EVENT, PkPass.STYLE_COUPON, PkPass.STYLE_STORE, PkPass.STYLE_GENERIC};
        for (int i = 0; i < styleKeys.length; i++) {
            structure = json.optJSONObject(styleKeys[i]);
            if (structure != null) {
                pass.style = styles[i];
                break;
            }
        }
        if (structure == null) {
            throw new PkPassException("no pass style");
        }
        pass.transitType = structure.optString("transitType", null);
        pass.headerFields = fields(structure.optJSONArray("headerFields"));
        pass.primaryFields = fields(structure.optJSONArray("primaryFields"));
        pass.secondaryFields = fields(structure.optJSONArray("secondaryFields"));
        pass.auxiliaryFields = fields(structure.optJSONArray("auxiliaryFields"));
        pass.backFields = fields(structure.optJSONArray("backFields"));

        pass.icon = image("icon", 160);
        pass.logo = image("logo", 480);
        pass.strip = image("strip", 1200);
        pass.thumbnail = image("thumbnail", 360);
        pass.background = image("background", 480);
        pass.footer = image("footer", 1200);

        readBarcode(json, pass);
        files.clear();
        return pass;
    }

    private PkPass.Field[] fields(JSONArray array) {
        if (array == null) {
            return new PkPass.Field[0];
        }
        int n = Math.min(array.length(), MAX_FIELDS);
        PkPass.Field[] result = new PkPass.Field[n];
        int k = 0;
        for (int i = 0; i < n; i++) {
            JSONObject o = array.optJSONObject(i);
            if (o == null) {
                continue;
            }
            PkPass.Field f = new PkPass.Field();
            f.key = clip(o.optString("key", ""));
            f.label = text(o, "label");
            f.value = formatValue(o);
            String align = o.optString("textAlignment", "");
            f.align = "PKTextAlignmentLeft".equals(align) ? PkPass.ALIGN_LEFT
                : "PKTextAlignmentCenter".equals(align) ? PkPass.ALIGN_CENTER
                : "PKTextAlignmentRight".equals(align) ? PkPass.ALIGN_RIGHT
                : PkPass.ALIGN_NATURAL;
            if (f.value == null && f.label == null) {
                continue;
            }
            result[k++] = f;
        }
        if (k != n) {
            PkPass.Field[] trimmed = new PkPass.Field[k];
            System.arraycopy(result, 0, trimmed, 0, k);
            return trimmed;
        }
        return result;
    }

    private String formatValue(JSONObject o) {
        Object v = o.opt("value");
        String dateStyle = o.optString("dateStyle", null);
        String timeStyle = o.optString("timeStyle", null);
        if (v instanceof String && (dateStyle != null || timeStyle != null)) {
            String formatted = formatDate((String) v, dateStyle, timeStyle, o.optBoolean("ignoresTimeZone", false));
            if (formatted != null) {
                return formatted;
            }
        }
        if (v instanceof Number) {
            String currency = o.optString("currencyCode", null);
            try {
                if (currency != null) {
                    NumberFormat nf = NumberFormat.getCurrencyInstance();
                    nf.setCurrency(Currency.getInstance(currency));
                    return nf.format(((Number) v).doubleValue());
                }
                String numberStyle = o.optString("numberStyle", "");
                if ("PKNumberStylePercent".equals(numberStyle)) {
                    return NumberFormat.getPercentInstance().format(((Number) v).doubleValue());
                }
                return NumberFormat.getInstance().format(((Number) v).doubleValue());
            } catch (Exception ignore) {
            }
        }
        return text(o, "value");
    }

    private static int dateFormatStyle(String style) {
        if (style == null) {
            return -1;
        }
        switch (style) {
            case "PKDateStyleShort": return DateFormat.SHORT;
            case "PKDateStyleMedium": return DateFormat.MEDIUM;
            case "PKDateStyleLong": return DateFormat.LONG;
            case "PKDateStyleFull": return DateFormat.FULL;
            default: return -1;
        }
    }

    private static String formatDate(String value, String dateStyle, String timeStyle, boolean ignoresTimeZone) {
        Matcher m = ISO_DATE.matcher(value.trim());
        if (!m.matches()) {
            return null;
        }
        TimeZone zone = TimeZone.getTimeZone("UTC");
        String tz = m.group(7);
        if (tz != null && !"Z".equals(tz)) {
            String digits = tz.replace(":", "");
            int hours = Integer.parseInt(digits.substring(1, 3));
            int minutes = digits.length() >= 5 ? Integer.parseInt(digits.substring(3, 5)) : 0;
            int offset = (hours * 60 + minutes) * 60_000 * (digits.charAt(0) == '-' ? -1 : 1);
            zone = new java.util.SimpleTimeZone(offset, "pass");
        }
        Calendar c = Calendar.getInstance(zone);
        c.clear();
        c.set(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)) - 1, Integer.parseInt(m.group(3)),
            m.group(4) != null ? Integer.parseInt(m.group(4)) : 0,
            m.group(5) != null ? Integer.parseInt(m.group(5)) : 0,
            m.group(6) != null ? Integer.parseInt(m.group(6)) : 0);

        int ds = dateFormatStyle(dateStyle);
        int ts = m.group(4) != null ? dateFormatStyle(timeStyle) : -1;
        DateFormat format;
        if (ds >= 0 && ts >= 0) {
            format = DateFormat.getDateTimeInstance(ds, ts);
        } else if (ds >= 0) {
            format = DateFormat.getDateInstance(ds);
        } else if (ts >= 0) {
            format = DateFormat.getTimeInstance(ts);
        } else {
            return null;
        }
        // without a zone in the string the wall time is shown as is, like ignoresTimeZone
        format.setTimeZone(ignoresTimeZone || tz == null ? zone : TimeZone.getDefault());
        return format.format(c.getTime());
    }

    private static int parseColor(String s, int def) {
        if (TextUtils.isEmpty(s)) {
            return def;
        }
        s = s.trim();
        Matcher m = RGB.matcher(s);
        if (m.matches()) {
            return Color.rgb(
                Math.min(255, Integer.parseInt(m.group(1))),
                Math.min(255, Integer.parseInt(m.group(2))),
                Math.min(255, Integer.parseInt(m.group(3))));
        }
        if (s.startsWith("#") && (s.length() == 7 || s.length() == 4)) {
            try {
                if (s.length() == 4) {
                    s = "#" + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2) + s.charAt(3) + s.charAt(3);
                }
                return 0xFF000000 | Integer.parseInt(s.substring(1), 16);
            } catch (NumberFormatException ignore) {
            }
        }
        return def;
    }

    // region images

    private byte[] findImage(String base) {
        final String[] suffixes = density >= 2.5f ? new String[]{"@3x", "@2x", ""} : density >= 1.5f ? new String[]{"@2x", "@3x", ""} : new String[]{"", "@2x", "@3x"};
        String localizedDir = null;
        int localizedRank = Integer.MAX_VALUE;
        for (String name : files.keySet()) {
            Matcher m = IMAGE_NAME.matcher(name);
            if (!m.matches() || m.group(1) == null || !base.equals(m.group(2))) {
                continue;
            }
            String d = m.group(1).toLowerCase(Locale.ROOT).replace('_', '-');
            int rank = d.equals(lang) ? 0 : d.startsWith(lang + "-") ? 1 : d.equals("en") ? 2 : d.startsWith("en-") ? 3 : 4;
            if (rank < localizedRank) {
                localizedRank = rank;
                localizedDir = m.group(1);
            }
        }
        for (String suffix : suffixes) {
            if (localizedDir != null) {
                byte[] b = files.get(localizedDir + ".lproj/" + base + suffix + ".png");
                if (b != null) {
                    return b;
                }
            }
        }
        for (String suffix : suffixes) {
            byte[] b = files.get(base + suffix + ".png");
            if (b != null) {
                return b;
            }
        }
        return null;
    }

    private Bitmap image(String base, int maxSide) {
        byte[] data = findImage(base);
        if (data == null) {
            return null;
        }
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, options);
            int w = options.outWidth, h = options.outHeight;
            if (w <= 0 || h <= 0 || (long) w * h > MAX_BITMAP_PIXELS) {
                return null;
            }
            int sample = 1;
            while (Math.max(w, h) / (sample * 2) >= maxSide) {
                sample *= 2;
            }
            options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, options);
            if (bitmap == null) {
                return null;
            }
            // the power-of-two sample leaves up to twice the limit: scale down to it exactly
            int side = Math.max(bitmap.getWidth(), bitmap.getHeight());
            if (side > maxSide) {
                float k = maxSide / (float) side;
                Bitmap scaled = Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(bitmap.getWidth() * k)), Math.max(1, Math.round(bitmap.getHeight() * k)), true);
                if (scaled != bitmap) {
                    bitmap.recycle();
                }
                bitmap = scaled;
            }
            return bitmap;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    // endregion

    // region barcode

    private static void readBarcode(JSONObject json, PkPass pass) {
        JSONObject barcode = null;
        JSONArray barcodes = json.optJSONArray("barcodes");
        if (barcodes != null) {
            for (int i = 0; i < Math.min(barcodes.length(), 8) && barcode == null; i++) {
                JSONObject b = barcodes.optJSONObject(i);
                if (b != null && barcodeFormat(b.optString("format", "")) != PkPass.BARCODE_NONE) {
                    barcode = b;
                }
            }
        }
        if (barcode == null) {
            barcode = json.optJSONObject("barcode");
        }
        if (barcode == null) {
            return;
        }
        int format = barcodeFormat(barcode.optString("format", ""));
        String message = barcode.optString("message", null);
        if (format == PkPass.BARCODE_NONE || TextUtils.isEmpty(message) || message.length() > MAX_BARCODE_MESSAGE) {
            return;
        }
        String encoding = barcode.optString("messageEncoding", "iso-8859-1");
        try {
            if (!Charset.isSupported(encoding)) {
                encoding = "ISO-8859-1";
            }
        } catch (Exception e) {
            encoding = "ISO-8859-1";
        }
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.MARGIN, 0);
        hints.put(EncodeHintType.CHARACTER_SET, encoding);
        Writer writer;
        BarcodeFormat zxingFormat;
        switch (format) {
            case PkPass.BARCODE_QR:
                writer = new QRCodeWriter();
                zxingFormat = BarcodeFormat.QR_CODE;
                hints.put(EncodeHintType.ERROR_CORRECTION, "M");
                break;
            case PkPass.BARCODE_PDF417:
                writer = new PDF417Writer();
                zxingFormat = BarcodeFormat.PDF_417;
                break;
            case PkPass.BARCODE_AZTEC:
                writer = new AztecWriter();
                zxingFormat = BarcodeFormat.AZTEC;
                break;
            default:
                writer = new Code128Writer();
                zxingFormat = BarcodeFormat.CODE_128;
                hints.remove(EncodeHintType.CHARACTER_SET);
                break;
        }
        try {
            BitMatrix matrix = writer.encode(message, zxingFormat, 0, 0, hints);
            int w = matrix.getWidth(), h = matrix.getHeight();
            if (w <= 0 || h <= 0 || w > MAX_BARCODE_MODULES || h > MAX_BARCODE_MODULES) {
                return;
            }
            // one byte per module: a mask drawn with the paint's color
            Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8);
            final int stride = bitmap.getRowBytes();
            byte[] pixels = new byte[stride * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (matrix.get(x, y)) {
                        pixels[y * stride + x] = (byte) 0xFF;
                    }
                }
            }
            bitmap.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(pixels));
            pass.barcode = bitmap;
            pass.barcodeFormat = format;
            pass.barcodeAltText = clip(barcode.optString("altText", null));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static int barcodeFormat(String format) {
        switch (format) {
            case "PKBarcodeFormatQR": return PkPass.BARCODE_QR;
            case "PKBarcodeFormatPDF417": return PkPass.BARCODE_PDF417;
            case "PKBarcodeFormatAztec": return PkPass.BARCODE_AZTEC;
            case "PKBarcodeFormatCode128": return PkPass.BARCODE_CODE128;
            default: return PkPass.BARCODE_NONE;
        }
    }

    // endregion
}
