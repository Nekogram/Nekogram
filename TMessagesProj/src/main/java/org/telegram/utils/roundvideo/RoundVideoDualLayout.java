package org.telegram.utils.roundvideo;

/**
 * Geometry of a video message with two cameras, shared by the recorder's live picture and the player, so a receiver
 * sees what the sender saw. Coordinates are normalised to the message's square (0..1, y down), radii to its side.
 *
 * <p>The other camera is a circle on the diagonal of a corner. Hidden, it waits small behind the main picture's edge
 * on the same diagonal. The swap moves both pictures along mirrored circular arcs at an even pace: the big one gives
 * up its size early, the small one takes it late, so half-way both are small and apart; the one growing turns from
 * the circle into the main shape, the other back into the circle, and their layers cross-fade in the middle.
 */
public final class RoundVideoDualLayout {

    public static final float PIP_RADIUS = 0.18f;
    /** Distance of the window's centre from the message's centre, along the corner's diagonal. */
    public static final float PIP_DISTANCE = 0.44f;
    public static final float PIP_HIDDEN_RADIUS = 0.02f;
    public static final float PIP_HIDDEN_DISTANCE = 0.30f;

    public static final int TOP_RIGHT = 0;
    public static final int BOTTOM_RIGHT = 1;
    public static final int BOTTOM_LEFT = 2;
    public static final int TOP_LEFT = 3;

    public static final long SWAP_DURATION_MS = 460;

    /** The window's shadow: a soft disc this much larger than the window and lower by this part of its radius. */
    public static final float SHADOW_SCALE = 1.10f;
    public static final float SHADOW_DROP = 0.06f;
    public static final float SHADOW_ALPHA = 0.24f;
    /** A hairline of light just inside the window's edge. */
    public static final float RIM_ALPHA = 0.17f;

    private static final float ARC_SWING_MAX = 0.18f;
    private static final float ARC_SIZE_POWER = 2.5f;
    private static final float LAYER_FADE_FROM = 0.36f;
    private static final float LAYER_FADE_TO = 0.64f;

    private RoundVideoDualLayout() {
    }

    public static float cornerX(int corner, float distance) {
        final float s = corner == TOP_RIGHT || corner == BOTTOM_RIGHT ? 1f : -1f;
        return 0.5f + s * distance * 0.70710677f;
    }

    public static float cornerY(int corner, float distance) {
        final float s = corner == BOTTOM_RIGHT || corner == BOTTOM_LEFT ? 1f : -1f;
        return 0.5f + s * distance * 0.70710677f;
    }

    public static int corner(boolean left, boolean bottom) {
        return left ? (bottom ? BOTTOM_LEFT : TOP_LEFT) : (bottom ? BOTTOM_RIGHT : TOP_RIGHT);
    }

    public static boolean isLeft(int corner) {
        return corner == BOTTOM_LEFT || corner == TOP_LEFT;
    }

    public static boolean isBottom(int corner) {
        return corner == BOTTOM_RIGHT || corner == BOTTOM_LEFT;
    }

    /**
     * The window shown {@code out} of the way (0 hidden, 1 out) towards its place (x, y): centre and radius into
     * {@code result}. Hidden, it sits on the same line from the centre, nearer to it.
     */
    public static void window(float x, float y, float out, float[] result) {
        final float hidden = PIP_HIDDEN_DISTANCE / PIP_DISTANCE;
        final float hx = 0.5f + (x - 0.5f) * hidden, hy = 0.5f + (y - 0.5f) * hidden;
        result[0] = hx + (x - hx) * out;
        result[1] = hy + (y - hy) * out;
        result[2] = PIP_HIDDEN_RADIUS + (PIP_RADIUS - PIP_HIDDEN_RADIUS) * out;
    }

    /** The swap's eased progress at {@code s} of its duration. */
    public static float swapEase(float s) {
        return RoundVideoTimeline.cubicBezier(s, 0.3f, 0f, 0.2f, 1f);
    }

    /**
     * Both pictures at swap position {@code k} (0: the first camera is the main picture, 1: the second one), the
     * window at (pipX, pipY) with radius {@code pipRadius}: centre and radius of the second camera's picture into
     * {@code grower}, of the first one's into {@code shrinker}.
     */
    public static void swap(float k, float pipX, float pipY, float pipRadius, float[] grower, float[] shrinker) {
        final float ux0 = pipX - 0.5f, uy0 = pipY - 0.5f, dist = (float) Math.hypot(ux0, uy0);
        final float ux = dist > 1e-4f ? ux0 / dist : 0.70710677f, uy = dist > 1e-4f ? uy0 / dist : -0.70710677f;
        final float sx = pipX >= 0.5f ? 1f : -1f, sy = pipY < 0.5f ? 1f : -1f;
        final float flip = -uy * sx + ux * sy >= 0f ? 1f : -1f;
        final float nx = -uy * flip, ny = ux * flip;
        final float pipScale = pipRadius / 0.5f;
        final float swing = Math.max(0.04f, Math.min(ARC_SWING_MAX, 0.42f * dist));
        final float n = (float) Math.pow(k, ARC_SIZE_POWER), m = (float) Math.pow(1f - k, ARC_SIZE_POWER);
        final float wall = (float) Math.pow(Math.sin(Math.PI * k), 2);
        final float side = (pipY - 0.5f) * nx - (pipX - 0.5f) * ny >= 0f ? 1f : -1f;
        arc(pipX, pipY, 0.5f, 0.5f, swing * side, k, (pipScale + (1f - pipScale) * n) / 2f, wall, grower);
        arc(0.5f, 0.5f, pipX, pipY, swing * side, k, (1f - (1f - pipScale) * (1f - m)) / 2f, wall, shrinker);
    }

    /**
     * How far the growing picture has gone under the shrinking one at swap position {@code k}: drawn first in front,
     * then its copy in front fades out over the shrinking one, which ends up on top.
     */
    public static float swapLayerFade(float k) {
        final float c = Math.max(0f, Math.min(1f, (k - LAYER_FADE_FROM) / (LAYER_FADE_TO - LAYER_FADE_FROM)));
        return c * c * (3f - 2f * c);
    }

    /**
     * A circle of radius {@code r} on the minor circular arc from (fx, fy) to (tx, ty) bowing by {@code sagitta}
     * (signed: + to the left of the way), at {@code p} of its length; {@code wall} of the way kept inside the square.
     */
    private static void arc(float fx, float fy, float tx, float ty, float sagitta, float p, float r, float wall, float[] out) {
        final float dx = tx - fx, dy = ty - fy, chord = (float) Math.hypot(dx, dy), h = Math.abs(sagitta);
        float x = fx + dx * p, y = fy + dy * p;
        if (chord > 1e-4f && h > 1e-4f) {
            final float radius = (chord * chord / 4f + h * h) / (2f * h);
            final float sg = sagitta > 0f ? 1f : -1f, lx = -dy / chord * sg, ly = dx / chord * sg;
            final float ox = (fx + tx) / 2f - lx * (radius - h), oy = (fy + ty) / 2f - ly * (radius - h);
            final float a0 = (float) Math.atan2(fy - oy, fx - ox);
            float d = (float) Math.atan2(ty - oy, tx - ox) - a0;
            if (d > Math.PI) {
                d -= 2f * (float) Math.PI;
            }
            if (d < -Math.PI) {
                d += 2f * (float) Math.PI;
            }
            final float a = a0 + d * p;
            x = ox + radius * (float) Math.cos(a);
            y = oy + radius * (float) Math.sin(a);
        }
        out[0] = x + (softClamp(x, r * SHADOW_SCALE, 1f - r * SHADOW_SCALE) - x) * wall;
        out[1] = y + (softClamp(y, r * 1.04f, 1f - r * 1.16f) - y) * wall;
        out[2] = r;
    }

    /** Keeps v in [lo, hi], easing into the walls without a kink. */
    private static float softClamp(float v, float lo, float hi) {
        if (hi < lo) {
            return (lo + hi) / 2f;
        }
        final float m = 0.06f;
        if (hi - lo < 2f * m) {
            return Math.max(lo, Math.min(hi, v));
        }
        if (v > hi - m) {
            return hi - m + m * (float) Math.tanh((v - (hi - m)) / m);
        }
        if (v < lo + m) {
            return lo + m - m * (float) Math.tanh(((lo + m) - v) / m);
        }
        return v;
    }
}
