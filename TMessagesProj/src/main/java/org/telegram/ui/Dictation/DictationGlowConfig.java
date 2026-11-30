// [DICTATION] Day-theme glow constructor: the persisted config + the palette resolver (OKLCH). Dark is not affected.
// Palette = 3 anchor colours (+ a light highlight) for the field glow, built either from the wallpaper's average colour
// (Adaptive: Contrast = hues offset away from the wallpaper hue, Harmony = analogous but deeper / more saturated) or from
// a fixed preset family. All stops share one perceptual lightness. Resolved only when something changes.
package org.telegram.ui.Dictation;

import android.content.SharedPreferences;
import android.graphics.Color;

import org.json.JSONObject;
import org.telegram.messenger.MessagesController;

import java.util.ArrayList;

public final class DictationGlowConfig {

    public static final int PRESET_ADAPTIVE = 0, PRESET_OCEAN = 1, PRESET_AURORA = 2, PRESET_SUNSET = 3, PRESET_ACCENT = 4;
    public static final String[] PRESET_NAMES = {"Adaptive", "Ocean", "Aurora", "Sunset", "Accent"};

    // continuous parameters
    public static final int HUE_OFFSET = 0, CHROMA = 1, LIGHTNESS = 2, HALO_WIDTH = 3, HALO_STRENGTH = 4, LIFT = 5,
        RIM_WIDTH = 6, RIM_BRIGHTNESS = 7, SPEED = 8, HALO_SPREAD = 9, BUTTON_LEAN = 10, ICON_TINT = 11, COUNT = 12;
    public static final String[] NAMES = {"Rim hue offset", "Chroma", "Halo lightness", "Halo width", "Halo strength", "White lift",
        "Rim width", "Rim brightness", "Wave speed", "Halo hue spread", "Button lean", "Icon tint"};
    static final String[] KEYS = {"hue", "chroma", "light", "haloW", "haloS", "lift", "rimW", "rimB", "speed", "spread", "buttonLean", "iconTint"};
    public static final float[] MIN = {0f, 0.08f, 0.55f, 0.5f, 0f, 0f, 0.5f, 0f, 0.2f, 0f, 0f, 0f};
    public static final float[] MAX = {180f, 0.32f, 0.95f, 2.0f, 2.0f, 1.0f, 2.5f, 2.0f, 2.5f, 90f, 0.5f, 1f};
    // Adaptive v2 defaults: a luminous, gamut-edge halo near the wallpaper hue (lighter than it), a deep rim of the same
    // family for definition, a fair white lift so the same-hue halo separates from the background
    public static final float[] DEF = {150f, 0.26f, 0.82f, 1.0f, 1.1f, 0.6f, 1.0f, 1.15f, 1.0f, 40f, 0f, 0.25f}; // Button lean 0: Light gem = the stock send blue

    /** Rim hue: 0 = contrast (wallpaper hue + offset), 1 = harmony deep (wallpaper hue, deep & saturated), 2 = accent. */
    public static final String[] RIM_MODES = {"Rim: contrast", "Rim: deep", "Rim: accent"};
    private static int rimMode = 1;
    public static int getRimMode() { load(); return rimMode; }
    public static void setRimMode(int m) {
        load();
        if (rimMode == m) return;
        rimMode = m;
        prefs().edit().putInt(P + "rimMode", m).apply();
        notifyChanged();
    }

    private static boolean loaded;
    private static int preset;
    private static boolean contrast = true;
    private static final float[] v = new float[COUNT];
    private static final String P = "dict_glow_day2_"; // v2 keys (Adaptive v2 defaults for everyone)

    public interface Listener {
        void onGlowConfigChanged();
    }

    private static final ArrayList<Listener> listeners = new ArrayList<>();

    private DictationGlowConfig() {}

    private static SharedPreferences prefs() {
        return MessagesController.getGlobalMainSettings();
    }

    public static void load() {
        if (loaded) return;
        loaded = true;
        final SharedPreferences p = prefs();
        preset = p.getInt(P + "preset", PRESET_ADAPTIVE);
        contrast = p.getBoolean(P + "contrast", true);
        rimMode = p.getInt(P + "rimMode", 1);
        for (int i = 0; i < COUNT; i++) v[i] = p.getFloat(P + KEYS[i], DEF[i]);
    }

    public static int getPreset() { load(); return preset; }
    public static boolean isContrast() { load(); return contrast; }
    public static float get(int i) { load(); return v[i]; }

    public static void setPreset(int p) {
        load();
        if (preset == p) return;
        preset = p;
        prefs().edit().putInt(P + "preset", p).apply();
        notifyChanged();
    }

    public static void setContrast(boolean c) {
        load();
        if (contrast == c) return;
        contrast = c;
        prefs().edit().putBoolean(P + "contrast", c).apply();
        notifyChanged();
    }

    public static void set(int i, float value, boolean persist) {
        load();
        v[i] = Math.max(MIN[i], Math.min(MAX[i], value));
        if (persist) prefs().edit().putFloat(P + KEYS[i], v[i]).apply();
        notifyChanged();
    }

    public static void reset() {
        load();
        preset = PRESET_ADAPTIVE;
        contrast = true;
        rimMode = 1;
        System.arraycopy(DEF, 0, v, 0, COUNT);
        final SharedPreferences.Editor e = prefs().edit().putInt(P + "preset", preset).putBoolean(P + "contrast", contrast).putInt(P + "rimMode", rimMode);
        for (int i = 0; i < COUNT; i++) e.putFloat(P + KEYS[i], v[i]);
        e.apply();
        notifyChanged();
    }

    public static String toJson() {
        load();
        try {
            final JSONObject o = new JSONObject();
            o.put("dictationGlowDay", 1);
            o.put("preset", PRESET_NAMES[preset]);
            o.put("mode", contrast ? "contrast" : "harmony");
            o.put("rim", rimMode == 0 ? "contrast" : rimMode == 2 ? "accent" : "deep");
            for (int i = 0; i < COUNT; i++) o.put(KEYS[i], Math.round(v[i] * 1000) / 1000.0);
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    public static boolean paste(String json) {
        load();
        if (json == null) return false;
        try {
            final JSONObject o = new JSONObject(json.trim());
            if (!o.has("dictationGlowDay")) return false;
            final String pr = o.optString("preset", PRESET_NAMES[preset]);
            for (int i = 0; i < PRESET_NAMES.length; i++) if (PRESET_NAMES[i].equalsIgnoreCase(pr)) preset = i;
            contrast = !"harmony".equals(o.optString("mode", contrast ? "contrast" : "harmony"));
            final String rm = o.optString("rim", null);
            if (rm != null) rimMode = "contrast".equals(rm) ? 0 : "accent".equals(rm) ? 2 : 1;
            for (int i = 0; i < COUNT; i++) if (o.has(KEYS[i])) v[i] = Math.max(MIN[i], Math.min(MAX[i], (float) o.getDouble(KEYS[i])));
            final SharedPreferences.Editor e = prefs().edit().putInt(P + "preset", preset).putBoolean(P + "contrast", contrast).putInt(P + "rimMode", rimMode);
            for (int i = 0; i < COUNT; i++) e.putFloat(P + KEYS[i], v[i]);
            e.apply();
            notifyChanged();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    public static void removeListener(Listener l) { listeners.remove(l); }

    private static void notifyChanged() {
        for (int i = 0; i < listeners.size(); i++) listeners.get(i).onGlowConfigChanged();
    }

    // ---------------------------------------------------------------- palette (OKLCH)

    /**
     * Resolves the Day palette into {@code out} (4 ARGB: anchors A, B, C + a light highlight). {@code wallpaper} = the
     * average colour behind the composer, {@code accent} = the app accent.
     */
    public static void resolve(int wallpaper, int accent, int[] out) {
        load();
        final float L = v[LIGHTNESS], C = v[CHROMA];
        final float[] wl = toOklab(wallpaper);
        final float wL = wl[0];
        final float hw = oklchHue(wallpaper), ha = oklchHue(accent);
        final boolean neutral = (float) Math.hypot(wl[1], wl[2]) < .035f;
        float h0, h1, h2;
        float haloL = L;
        switch (preset) {
            case PRESET_OCEAN: h0 = 230; h1 = 200; h2 = 255; break;
            case PRESET_AURORA: h0 = 160; h1 = 285; h2 = 205; break;
            case PRESET_SUNSET: h0 = 30; h1 = 350; h2 = 60; break;
            case PRESET_ACCENT: h0 = ha; h1 = ha - 28; h2 = ha + 28; break;
            default: {
                // Adaptive v2 — HALO: harmony hues around the wallpaper hue (toward yellow-green and mint on green),
                // clearly LIGHTER than the wallpaper (ΔL ≥ .16) and at the gamut edge → it glows instead of tinting.
                // A background with hardly any colour of its own (compact mode's near-white, plain themes) has no
                // meaningful hue — a faint warm cast would turn into a saturated yellow — so the accent family leads.
                final float sp = v[HALO_SPREAD];
                final float hh = neutral ? ha : hw;
                h0 = hh; h1 = hh - sp * .7f; h2 = hh + sp * .6f;
                // [DICT-GREENER] user 11-11: the default read too minty — mint / teal hues (≈150…200°) lean toward a cleaner green
                h0 = greener(h0); h1 = greener(h1); h2 = greener(h2);
                haloL = Math.max(L, Math.min(.95f, wL + .16f));
            }
        }
        out[0] = calm(haloL, C, h0);
        out[1] = calm(haloL, C, h1);
        out[2] = calm(haloL, C, h2);
        out[3] = oklch(Math.min(0.98f, haloL + 0.12f), C * 0.5f, h0);
        // RIM: the crisp definition colour
        final float rimHue;
        final float rimL, rimC;
        if (preset != PRESET_ADAPTIVE) {
            rimHue = h0; rimL = Math.min(.62f, haloL - .1f); rimC = C;
        } else if (neutral) {
            rimHue = ha; rimL = .55f; rimC = .2f;
        } else if (rimMode == 0) {
            rimHue = hw + v[HUE_OFFSET]; rimL = .55f; rimC = .2f;
        } else if (rimMode == 2) {
            rimHue = ha; rimL = .55f; rimC = .2f;
        } else {
            rimHue = hw; rimL = Math.max(.42f, Math.min(.58f, wL - .12f)); rimC = .24f; // deep & saturated, same family
        }
        out[4] = oklch(rimL, rimC, rimHue);
        // BUTTON (send / gem): always the accent blue family, clamped to teal…blue — it may lean slightly toward the
        // wallpaper hue ("Button lean"), but never into lime / yellow
        // base = the accent blue, clamped to 205…235°; the flow only drifts a little toward green-teal (gentle accent)
        float hb = ha + (hueDelta(ha, hw)) * v[BUTTON_LEAN];
        hb = Math.max(205f, Math.min(235f, hb));
        out[5] = oklch(.62f, .16f, hb - 12f); // slight teal side
        out[6] = oklch(.58f, .18f, hb + 4f);  // blue (dominant)
    }

    /** [DICT-CALM-YELLOW] user 11-11: the lemon yellow / lime of the halo glared — hues in the yellow…lime band get a calmer
     *  chroma, lean a little toward green and sit a touch lower; every other hue as resolved */
    private static int calm(float L, float C, float h) {
        final float hh = ((h % 360) + 360) % 360;
        final float k = hh < 70 || hh > 135 ? 0f : hh < 85 ? (hh - 70) / 15f : hh > 120 ? (135 - hh) / 15f : 1f; // 0..1 in the band
        if (k <= 0f) return oklch(L, C, h);
        return oklch(L - .04f * k, C * (1f - .4f * k), h + 12f * k);
    }

    private static float greener(float h) {
        final float hh = ((h % 360) + 360) % 360;
        final float k = hh < 145 || hh > 205 ? 0f : hh < 160 ? (hh - 145) / 15f : hh > 190 ? (205 - hh) / 15f : 1f;
        return h - 14f * k;
    }

    private static float hueDelta(float from, float to) {
        float d = ((to - from) % 360 + 540) % 360 - 180;
        return d;
    }

    private static float oklchHue(int c) {
        final float[] lab = toOklab(c);
        final float h = (float) Math.toDegrees(Math.atan2(lab[2], lab[1]));
        return h < 0 ? h + 360 : h;
    }

    static float[] toOklab(int c) {
        final double r = lin(Color.red(c) / 255.0), g = lin(Color.green(c) / 255.0), b = lin(Color.blue(c) / 255.0);
        final double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
        final double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
        final double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
        return new float[]{
            (float) (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s),
            (float) (1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s),
            (float) (0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s)};
    }

    /** OKLCH → sRGB, reducing chroma until it fits the gamut. */
    static int oklch(float L, float C, float hDeg) {
        final double h = Math.toRadians(((hDeg % 360) + 360) % 360);
        double c = C;
        for (int it = 0; it < 24; it++) {
            final double a = c * Math.cos(h), b = c * Math.sin(h);
            final double l_ = L + 0.3963377774 * a + 0.2158037573 * b;
            final double m_ = L - 0.1055613458 * a - 0.0638541728 * b;
            final double s_ = L - 0.0894841775 * a - 1.2914855480 * b;
            final double l = l_ * l_ * l_, m = m_ * m_ * m_, s = s_ * s_ * s_;
            final double r = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s;
            final double g = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s;
            final double bl = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s;
            if (r >= -0.001 && r <= 1.001 && g >= -0.001 && g <= 1.001 && bl >= -0.001 && bl <= 1.001) {
                return Color.rgb(enc(r), enc(g), enc(bl));
            }
            c *= 0.9;
        }
        final int gray = enc(L * L * L);
        return Color.rgb(gray, gray, gray);
    }

    private static double lin(double x) {
        return x <= 0.04045 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4);
    }

    private static int enc(double x) {
        x = Math.max(0, Math.min(1, x));
        final double y = x <= 0.0031308 ? 12.92 * x : 1.055 * Math.pow(x, 1 / 2.4) - 0.055;
        return (int) Math.round(y * 255);
    }
}
